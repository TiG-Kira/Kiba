package com.kira.kiba.core.host

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Xml
import dalvik.system.DexClassLoader
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 插件包安装与动态加载（设置页「插件」入口）。
 *
 * 插件包格式（zip）：
 * - `plugin.xml`   清单：id / name / version / summary / entry（入口类全名）/ signature（可选）
 * - `classes.dex`  插件代码（自身代码；宿主已有的依赖走 compileOnly 由运行时提供）
 * - `lib/<abi>/`   插件自有 native 库（libarm64-v8a 下的 .so 文件，可选）
 * - `Readme.md`    开发者说明（宿主不解析）
 *
 * 信任分级：
 * - `<signature>` 为官方（Kira / Kira Studio）对
 *   `id|version|entry|sha256(classes.dex)` 的 SHA256withECDSA 签名且公钥校验通过
 *   → trusted 插件：开放全部挂接点与完整 HostServices。
 * - 无签名或验签失败 → 社区插件：数据流类挂接点不参与，HostServices 只注入只读裁剪版。
 *
 * 加载机制：解压到应用私有目录后，把 classes.dex 打成 zip 容器交给 [DexClassLoader]
 * （parent = 宿主 classloader，双亲委派使宿主类天然共享）；入口类必须无参构造且实现
 * [AppExtensions.Provider]。
 */
object PluginLoader {

    /** 安装失败（带可读原因，UI 直接展示）。 */
    class InstallException(message: String) : Exception(message)

    /**
     * 安装结果。同 id 导入已安装的插件 = **升级**（覆盖安装：旧 dex/so 目录被替换，
     * 插件的持久化数据（shared_prefs 等）不在安装目录内，天然保留——激活态、
     * 协议配置跨升级不丢）。
     */
    data class InstallResult(
        val info: AppExtensions.PluginInfo,
        /** true = 同 id 已存在旧版本，本次为覆盖升级（versionCode/目录已替换）。 */
        val upgraded: Boolean,
        /** 升级前的版本号（upgraded=false 时为 null）。 */
        val oldVersion: String?,
    )

    /**
     * 官方插件签名公钥（EC P-256，X.509 SubjectPublicKeyInfo，Base64）。
     * 由 tools/signing/gen_keys.py 生成官方密钥对后填入。
     * 空串 = 官方校验未配置（所有插件一律按社区插件对待）。
     */
    private const val OFFICIAL_PLUGIN_PUBKEY_B64 =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEnpsLDhuhVK972v3lHVXV6UY3/jJqfml4PJTZts5dUYZ5gNoG7k9wVxHhqUM3ZXkPVK1e2G3Sy8ZeTM2iE1kJAg=="

    /** 安装包解压总大小上限（防 zip 炸弹）。 */
    private const val MAX_UNZIP_BYTES = 256L * 1024 * 1024

    private class Manifest(
        val id: String,
        val name: String,
        val version: String,
        val summary: String,
        val entry: String,
        val signature: String,
    )

    private fun pluginsRoot(context: Context): File = File(context.filesDir, "plugins")

    /** 已加载插件的 id → DexClassLoader（崩溃归属用：栈帧类由哪个加载器定义 = 哪个插件）。 */
    internal val pluginLoaders = java.util.concurrent.ConcurrentHashMap<String, ClassLoader>()

    /**
     * 崩溃归属：沿 cause 链取异常类型与全部栈帧类名，凡能被某个插件加载器
     * **定义**（classLoader 恒等）的，判为该插件触发；无法归属返回 null。
     */
    internal fun crashedPluginId(t: Throwable): String? {
        val names = generateSequence<Throwable>(t) { it.cause.takeIf { c -> c !== it } }
            .flatMap { th -> sequenceOf(th.javaClass.name) + th.stackTrace.asSequence().map { it.className } }
            .toSet()
        for (name in names) {
            for ((id, cl) in pluginLoaders) {
                val defined = runCatching {
                    cl.loadClass(name).let { it.classLoader === cl }
                }.getOrDefault(false)
                if (defined) return id
            }
        }
        return null
    }

    // ==================== 安装 ====================

    /**
     * 从系统文件选择器返回的 [uri] 安装插件；同 id 已存在时执行**升级**
     * （覆盖安装，插件持久化数据保留）。成功返回 [InstallResult]（含升级语义），
     * 失败抛 [InstallException]（UI 层提示用户）。
     */
    fun install(context: Context, uri: Uri, app: Application): InstallResult {
        android.util.Log.i("KibaPluginLoader", "install from uri=$uri")
        val tmp = File(context.cacheDir, "plugin_install_${System.currentTimeMillis()}")
        try {
            extractZip(context, uri, tmp)
            android.util.Log.i("KibaPluginLoader", "extracted: ${tmp.listFiles()?.joinToString { "${it.name}(${it.length()})" }}")
            val root = locateRoot(tmp)
                ?: throw InstallException("安装失败：插件包内未找到 plugin.xml 清单文件")
            android.util.Log.i("KibaPluginLoader", "root=$root, classes.dex isFile=${File(root, "classes.dex").isFile}")
            val manifest = parseManifest(File(root, "plugin.xml"))
            if (!File(root, "classes.dex").isFile) {
                throw InstallException("安装失败：插件包缺少 classes.dex")
            }
            val trusted = verifyOfficial(root, manifest)
            // 覆盖安装：同 id 先注销旧实例并清空旧目录。
            // 升级语义：旧目录存在 = 升级（读旧版本号用于提示）——注意不能走
            // uninstall()（那会连插件目录一起删，这里只替换代码目录，SP 天然保留）。
            val dest = File(pluginsRoot(context), manifest.id)
            val upgraded = dest.isDirectory && dest.listFiles()?.isNotEmpty() == true
            val oldVersion = if (upgraded) {
                runCatching { parseManifest(File(dest, "plugin.xml")).version }.getOrNull()
            } else null
            AppExtensions.unregister(manifest.id)
            if (dest.exists()) dest.deleteRecursively()
            dest.mkdirs()
            copyDir(root, dest)
            loadAndRegister(context, dest, manifest, app, trusted)
            return InstallResult(
                info = AppExtensions.PluginInfo(
                    id = manifest.id,
                    name = manifest.name,
                    version = manifest.version,
                    summary = manifest.summary,
                    trusted = trusted,
                ),
                upgraded = upgraded,
                oldVersion = oldVersion,
            )
        } catch (e: InstallException) {
            throw e
        } catch (e: Exception) {
            throw InstallException("安装失败：${e.message ?: "插件包无法读取"}")
        } finally {
            tmp.deleteRecursively()
        }
    }

    /** 卸载插件（注销运行时实例 + 删除安装目录）。 */
    fun uninstall(context: Context, id: String) {
        AppExtensions.unregister(id)
        pluginLoaders.remove(id)
        File(pluginsRoot(context), id).deleteRecursively()
    }

    // ==================== 分享 ====================

    /**
     * 把已安装插件重新打包为可安装 zip（供系统分享窗口发送给好友）。
     *
     * 输出到 cacheDir/share（FileProvider cache-path 已覆盖），可直接经宿主「安装插件」
     * 页面导入：内容 = 安装目录内除宿主生成的 `plugin.zip`（DexClassLoader 容器）外的全部
     * 文件（plugin.xml / classes.dex / lib/<abi>/xxx.so / Readme.md 等）。
     */
    fun buildShareZip(context: Context, id: String): File {
        val dir = File(pluginsRoot(context), id)
        if (!dir.isDirectory) throw InstallException("分享失败：插件未安装")
        val manifest = parseManifest(File(dir, "plugin.xml"))
        val shareDir = File(context.cacheDir, "share").apply { mkdirs() }
        val safeId = manifest.id.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val safeVersion = manifest.version.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val out = File(shareDir, "Kiba_plugin_${safeId}_$safeVersion.zip")
        if (out.exists()) out.delete()
        try {
            ZipOutputStream(out.outputStream().buffered()).use { zip ->
                dir.walkTopDown()
                    .filter { it.isFile }
                    .sortedBy { it.relativeTo(dir).invariantSeparatorsPath }
                    .forEach { file ->
                        val rel = file.relativeTo(dir).invariantSeparatorsPath
                        // plugin.zip 是宿主加载时生成的 DexClassLoader 容器，安装包不需要它
                        if (rel == "plugin.zip") return@forEach
                        zip.putNextEntry(ZipEntry(rel))
                        file.inputStream().buffered().use { input -> input.copyTo(zip) }
                        zip.closeEntry()
                    }
            }
        } catch (e: Exception) {
            out.delete()
            throw InstallException("分享失败：${e.message ?: "插件打包异常"}")
        }
        return out
    }

    // ==================== 启动加载 ====================

    /** Application.onCreate 调用：批量加载已安装插件。单个损坏插件不影响其他插件。 */
    fun loadInstalled(app: Application) {
        val root = pluginsRoot(app)
        val dirs = root.listFiles { f -> f.isDirectory } ?: return
        for (dir in dirs) {
            try {
                val manifest = parseManifest(File(dir, "plugin.xml"))
                val trusted = verifyOfficial(dir, manifest)
                loadAndRegister(app, dir, manifest, app, trusted)
            } catch (_: Exception) {
                // 损坏插件跳过：宿主行为不变（app 侧可提供卸载入口）
            }
        }
    }

    // ==================== 加载 ====================

    private fun loadAndRegister(
        context: Context,
        dir: File,
        manifest: Manifest,
        app: Application,
        trusted: Boolean,
    ) {
        val dex = File(dir, "classes.dex")
        if (!dex.isFile) throw InstallException("安装失败：插件包缺少 classes.dex")
        // DexClassLoader 只保证支持 jar/apk/zip 容器；raw dex 路径在部分真机上打开失败
        // 且异常会被 DexPathList 静默吞掉（元素退化为 directory → 只报「找不到类」）。
        // 因此统一以 zip 容器加载：优先复用安装时落盘的 plugin.zip，老安装目录现场补建。
        val container = File(dir, "plugin.zip")
        if (!container.isFile || container.length() == 0L) {
            writeDexContainer(dex, container)
        }
        // W^X 保护（targetSdk 29+）：ART 拒绝打开可写位置的 dex 容器，加载前必须置只读
        container.setReadOnly()
        val optDir = File(context.codeCacheDir, "plugin_dexopt/${manifest.id}").apply { mkdirs() }
        val libDir = File(dir, "lib/${Build.SUPPORTED_ABIS[0]}")
        val loader = DexClassLoader(
            container.absolutePath,
            optDir.absolutePath,
            if (libDir.isDirectory) libDir.absolutePath else null,
            app.classLoader,
        )
        val cls = try {
            loader.loadClass(manifest.entry)
        } catch (e: Throwable) {
            val detail = e.cause?.let { "${it.javaClass.simpleName}: ${it.message ?: "无详情"}" }
                ?: "${e.javaClass.simpleName}: ${e.message ?: "无详情"}"
            throw InstallException("安装失败：入口类 ${manifest.entry} 无法加载（$detail）")
        }
        val provider = try {
            cls.getDeclaredConstructor().newInstance()
        } catch (e: Throwable) {
            // newInstance 可能抛 InvocationTargetException 包裹的初始化错误
            // （如宿主 R8 改名导致插件 dex 引用解析失败），必须透出真实原因
            val real = e.cause ?: e
            throw InstallException(
                "安装失败：入口类 ${manifest.entry} 初始化失败（${real.javaClass.simpleName}: ${real.message ?: "无详情"}）"
            )
        }
        if (provider !is AppExtensions.Provider) {
            throw InstallException("安装失败：入口类未实现 Provider 插件接口")
        }
        AppExtensions.register(provider, app, trusted)
        pluginLoaders[manifest.id] = loader
    }

    // ==================== 清单与签名 ====================

    private fun parseManifest(file: File): Manifest {
        if (!file.isFile) throw InstallException("安装失败：插件包内未找到 plugin.xml 清单文件")
        val parser = Xml.newPullParser()
        var id = ""
        var name = ""
        var version = ""
        var summary = ""
        var entry = ""
        var signature = ""
        try {
            file.inputStream().use { input ->
                parser.setInput(input, null)
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG) {
                        when (parser.name) {
                            "id" -> id = parser.nextText().trim()
                            "name" -> name = parser.nextText().trim()
                            "version" -> version = parser.nextText().trim()
                            "summary" -> summary = parser.nextText().trim()
                            "entry" -> entry = parser.nextText().trim()
                            "signature" -> signature = parser.nextText().trim()
                        }
                    }
                    event = parser.next()
                }
            }
        } catch (e: Exception) {
            throw InstallException("安装失败：plugin.xml 解析错误（${e.message ?: "格式无效"}）")
        }
        if (id.isBlank() || entry.isBlank() || name.isBlank()) {
            throw InstallException("安装失败：plugin.xml 缺少必填字段（id / name / entry）")
        }
        if (!id.matches(Regex("[A-Za-z0-9._-]+"))) {
            throw InstallException("安装失败：插件 id 只允许字母、数字、点、下划线与连字符")
        }
        return Manifest(id, name, version.ifBlank { "0.0.0" }, summary, entry, signature)
    }

    /** 官方签名校验（公钥未配置 / 无签名 / 验签失败 → false，一律按社区插件处理）。 */
    private fun verifyOfficial(root: File, manifest: Manifest): Boolean {
        if (OFFICIAL_PLUGIN_PUBKEY_B64.isBlank() || manifest.signature.isBlank()) {
            android.util.Log.e("KibaPluginLoader", "verify: pubBlank=${OFFICIAL_PLUGIN_PUBKEY_B64.isBlank()} sigBlank=${manifest.signature.isBlank()} v=${manifest.version}")
            return false
        }
        return try {
            val dexSha = MessageDigest.getInstance("SHA-256").digest(File(root, "classes.dex").readBytes())
                .joinToString("") { "%02x".format(it) }
            val canonical = "${manifest.id}|${manifest.version}|${manifest.entry}|$dexSha"
            val kf = KeyFactory.getInstance("EC")
            val pub = kf.generatePublic(X509EncodedKeySpec(Base64.decode(OFFICIAL_PLUGIN_PUBKEY_B64, Base64.DEFAULT)))
            val sig = Signature.getInstance("SHA256withECDSA")
            sig.initVerify(pub)
            sig.update(canonical.toByteArray(Charsets.UTF_8))
            val ok = sig.verify(Base64.decode(manifest.signature, Base64.DEFAULT))
            android.util.Log.e("KibaPluginLoader", "verify: v=${manifest.version} canonical=$canonical ok=$ok")
            ok
        } catch (e: Exception) {
            android.util.Log.e("KibaPluginLoader", "verify exception v=${manifest.version}", e)
            false
        }
    }

    // ==================== 包操作 ====================

    /** 解压 zip 到 [targetDir]；含 zip-slip 路径防护与解压总量上限。 */
    private fun extractZip(context: Context, uri: Uri, targetDir: File) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw InstallException("安装失败：无法读取所选文件")
        targetDir.mkdirs()
        var total = 0L
        input.use { raw ->
            ZipInputStream(raw.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    android.util.Log.i("KibaPluginLoader", "entry=[${entry.name}] dir=${entry.isDirectory} size=${entry.size}")
                    val out = File(targetDir, entry.name)
                    if (!out.canonicalPath.startsWith(targetDir.canonicalPath + File.separator) &&
                        out.canonicalPath != targetDir.canonicalPath
                    ) {
                        throw InstallException("安装失败：插件包包含非法路径（${entry.name}）")
                    }
                    if (entry.isDirectory) {
                        out.mkdirs()
                        continue
                    }
                    out.parentFile?.mkdirs()
                    java.io.FileOutputStream(out).use { fos ->
                        val buf = ByteArray(64 * 1024)
                        var n = zip.read(buf)
                        while (n > 0) {
                            total += n
                            if (total > MAX_UNZIP_BYTES) {
                                throw InstallException("安装失败：插件包体积超出限制")
                            }
                            fos.write(buf, 0, n)
                            n = zip.read(buf)
                        }
                    }
                }
            }
        }
    }

    /** plugin.xml 所在目录：包根，或唯一一级子目录（兼容打包工具包裹一层根目录的情况）。 */
    private fun locateRoot(tmp: File): File? {
        if (File(tmp, "plugin.xml").isFile) return tmp
        val children = tmp.listFiles { f -> f.isDirectory } ?: return null
        if (children.size == 1 && File(children[0], "plugin.xml").isFile) return children[0]
        return null
    }

    /** 把 classes.dex 打成 root 含 `classes.dex` 的 zip 容器（STORED 直读，ART 可直接 mmap）。 */
    private fun writeDexContainer(dex: File, out: File) {
        val bytes = dex.readBytes()
        val checksum = java.util.zip.CRC32().apply { update(bytes) }
        java.util.zip.ZipOutputStream(out.outputStream().buffered()).use { zip ->
            val entry = java.util.zip.ZipEntry("classes.dex").apply {
                method = java.util.zip.ZipEntry.STORED
                size = bytes.size.toLong()
                compressedSize = size
                crc = checksum.value
            }
            zip.putNextEntry(entry)
            zip.write(bytes)
            zip.closeEntry()
        }
    }

    private fun copyDir(src: File, dest: File) {
        if (src.isFile) {
            // dest 已是完整目标路径（递归时拼过 it.name），直接覆盖写入；
            // 不可再拼 src.name——copyTo 会 mkdirs 父目录，导致同名目录套文件
            src.copyTo(dest, overwrite = true)
            return
        }
        dest.mkdirs()
        src.listFiles()?.forEach { copyDir(it, File(dest, it.name)) }
    }
}
