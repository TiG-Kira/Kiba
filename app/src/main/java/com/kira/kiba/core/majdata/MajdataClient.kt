package com.kira.kiba.core.majdata

import android.util.Log
import com.kira.kiba.core.utils.SpUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Majdata.Net（https://majdata.net/）自制谱社区客户端。
 *
 * 协议要点（2026-11-30 抓包实证）：
 * - API base `/api3/api`，前端 SPA（Vue）走 JSON；**登录是 form-urlencoded**
 *   （JSON body 会 400 validation errors），成功 `{code:0,...}`，账密错误
 *   `{code:60003, message}`；会话凭 Cookie（ASP.NET session），经 CookieJar 持久化。
 * - 浏览 / 列表 / 详情 / 资源下载**全部无需鉴权**：`maichart/list`（sort/search/
 *   isRanking 参数）、`maichart/{id}/summary` 无鉴权；谱面文本 `maichart/{id}/
 *   chart?intent=download`（302 → CDN maidata.txt）、音频 `maichart/{id}/track`
 *   （302 → CDN track.mp3）、封面 `maichart/{id}/image[?fullImage=true]`、
 *   视频 `maichart/{id}/video` 同样 302 → cdn.majdata.net，播放器 / Glide 直接
 *   吃原始 URL 即可（重定向自动跟随）。
 * - 条目结构：`{id(uuid), title, artist, designer, description, levels[7]
 *   (E/B/A/EX/MAS/RM/宴, 空串=无该难度), uploader, timestamp, hash, tags,
 *   publicTags}`；用户 `{id, username, nickname, introduction, avatarId, joinDate}`。
 * - 用户维度：`account/profile?username=`、`account/recent?username=`（最近上传，
 *   结构同 maichart summary 数组）。
 *
 * 隐私：Majdata 密码仅存本机私有 SP；不落日志。
 */
object MajdataClient {

    private const val TAG = "MajdataClient"

    private const val BASE = "https://majdata.net/api3/api"
    private const val SP_USERNAME = "majdata_username"
    private const val SP_PASSWORD = "majdata_password"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    /** 会话 Cookie：进程内列表 + SP 持久化串（登录态跨启动）。 */
    private val memoryCookies = mutableListOf<Cookie>()
    private var persistedCookie: String = SpUtil.getMajdataCookie()

    private fun restoreCookies(host: String) {
        if (memoryCookies.isNotEmpty() || persistedCookie.isBlank()) return
        persistedCookie.split("; ").forEach { pair ->
            val i = pair.indexOf('=')
            if (i > 0) {
                runCatching {
                    Cookie.Builder()
                        .name(pair.substring(0, i))
                        .value(pair.substring(i + 1))
                        .domain(host).path("/").build()
                }.getOrNull()?.let(memoryCookies::add)
            }
        }
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .cookieJar(object : CookieJar {
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                if (cookies.isEmpty()) return
                synchronized(memoryCookies) {
                    cookies.forEach { fresh ->
                        memoryCookies.removeAll { it.name == fresh.name }
                        memoryCookies.add(fresh)
                    }
                }
                // 持久化会话 cookie（Majdata 的登录态就在 cookie 里）
                persistedCookie = synchronized(memoryCookies) {
                    memoryCookies.joinToString("; ") { "${it.name}=${it.value}" }
                }
                SpUtil.setMajdataCookie(persistedCookie)
            }

            override fun loadForRequest(url: HttpUrl): List<Cookie> =
                synchronized(memoryCookies) {
                    restoreCookies(url.host)
                    memoryCookies.filter { it.matches(url) }
                }
        })
        .build()

    // ── DTO ──

    /** 自制谱条目（列表 / 详情 / 用户上传共用）。 */
    @Serializable
    data class MajChartSummary(
        val id: String,
        val title: String = "",
        val artist: String = "",
        val designer: String = "",
        val description: String = "",
        /** 7 槽难度（E/B/A/EX/MAS/RM/宴），null/空串 = 无该难度（站点对无难度槽下发 null）。 */
        val levels: List<String?> = emptyList(),
        val uploader: String = "",
        val uploaderID: String? = null,
        val timestamp: String = "",
        val hash: String = "",
        val tags: List<String> = emptyList(),
        val publicTags: List<String> = emptyList(),
    )

    /** 用户公开资料。 */
    @Serializable
    data class MajProfile(
        val id: String = "",
        val username: String = "",
        val nickname: String? = null,
        val introduction: String? = null,
        val avatarId: String? = null,
        val joinDate: String = "",
    )

    /** 社区 API 业务错误（code != 0）。 */
    class MajException(val code: Int, message: String) : Exception(message)

    // ── 浏览（无鉴权） ──

    /** 自制谱列表。[sort] 见站点排序（默认最新）；[search] 非空时为标题/作者搜索。 */
    suspend fun list(sort: String = "latest", search: String? = null, ranking: Boolean = false): List<MajChartSummary> =
        withContext(Dispatchers.IO) {
            val url = "$BASE/maichart/list".toHttpUrl().newBuilder().apply {
                if (ranking) {
                    addQueryParameter("isRanking", "true")
                    addQueryParameter("sort", sort)
                } else if (!search.isNullOrBlank()) {
                    addQueryParameter("sort", "")
                    addQueryParameter("search", search)
                } else {
                    addQueryParameter("sort", sort)
                }
            }.build()
            val body = get(url.toString())
            runCatching { json.decodeFromString<List<MajChartSummary>>(body) }
                .getOrElse {
                    Log.w(TAG, "list 解析失败: ${it.message}")
                    emptyList()
                }
        }

    /** 谱面详情。 */
    suspend fun summary(chartId: String): MajChartSummary = withContext(Dispatchers.IO) {
        val body = get("$BASE/maichart/$chartId/summary")
        json.decodeFromString(body)
    }

    /** 用户公开资料。[username] 空 = 当前登录用户（需会话）。 */
    suspend fun profile(username: String? = null): MajProfile = withContext(Dispatchers.IO) {
        val suffix = username?.takeIf { it.isNotBlank() }?.let { "?username=$it" } ?: ""
        json.decodeFromString(get("$BASE/account/profile$suffix"))
    }

    /**
     * 某用户的最近上传（结构同列表条目）。
     *
     * ⚠️ 注意：站点 `account/recent` 端点返回的是 **maiscore 游玩成绩记录**
     * （字段 chartId / level / acc / difficulty，**无 id、无 levels**），并非上传谱面；
     * 按 [MajChartSummary] 解析必失败。保留此法仅供兼容调用方，UI 展示用户上传
     * 请改用 [uploads]。
     */
    suspend fun recent(username: String): List<MajChartSummary> = withContext(Dispatchers.IO) {
        runCatching {
            json.decodeFromString<List<MajChartSummary>>(
                get("$BASE/account/recent?username=${java.net.URLEncoder.encode(username, "UTF-8")}"),
            )
        }.getOrElse { emptyList() }
    }

    /**
     * 某用户上传的全部谱面（前端 SpacePage「已上传」页同款数据源）。
     *
     * 站点协议实证（2026-12-08 SpacePage chunk）：
     * - 端点 `maichart/list?sort=&page=<n>&search=uploader:<username>`，
     *   `search` 前缀 `uploader:` 限定作者，`urlencode` 后冒号变 %3A；
     * - `page` 从 0 起，每页 30 条，取到不足一页为止；前端还会按 id 去重
     *   （分页期间新上传可能让条目前移导致重复），这里照做。
     * - 返回的条目结构与 [MajChartSummary] 完全一致（id / title / levels / uploader …）。
     *
     * [sort] 传站点排序键（如 `timep` 按时间、`play` 按游玩），空串 = 默认排序。
     */
    suspend fun uploads(username: String, sort: String = ""): List<MajChartSummary> =
        withContext(Dispatchers.IO) {
            if (username.isBlank()) return@withContext emptyList()
            val search = "uploader:$username"
            val seen = LinkedHashSet<String>()
            val out = mutableListOf<MajChartSummary>()
            var page = 0
            val pageSize = 30
            while (page < 50) {
                val url = "$BASE/maichart/list".toHttpUrl().newBuilder()
                    .addQueryParameter("sort", sort)
                    .addQueryParameter("page", page.toString())
                    .addQueryParameter("search", search)
                    .build()
                val batch = runCatching {
                    json.decodeFromString<List<MajChartSummary>>(get(url.toString()))
                }.getOrElse {
                    Log.w(TAG, "uploads 第 $page 页解析失败: ${it.message}")
                    emptyList()
                }
                batch.forEach { chart ->
                    if (seen.add(chart.id)) out.add(chart)
                }
                // 不足一页 = 最后一页，正常收尾；解析失败（空批次）也停止避免死循环
                if (batch.size < pageSize) break
                page++
            }
            out
        }

    /** maidata.txt 谱面文本（302 → CDN，OkHttp 自动跟随）。 */
    suspend fun chartText(chartId: String): String = withContext(Dispatchers.IO) {
        get("$BASE/maichart/$chartId/chart?intent=download")
    }

    /** 音频直链（302 落地 CDN；播放器直接吃这个 URL，重定向自动跟随）。 */
    fun trackUrl(chartId: String): String = "$BASE/maichart/$chartId/track"

    /**
     * 流式下载音频（track，302 落地 CDN）到给定输出流。
     * 下载自制谱用：配合 [chartText] 一次拉齐 maidata.txt + mp3。
     */
    suspend fun downloadTrackAudio(chartId: String, output: java.io.OutputStream): Long =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(trackUrl(chartId))
                .header("User-Agent", "Mozilla/5.0 (Kiba)")
                .build()
            client.newCall(req).execute().use { resp ->
                check(resp.isSuccessful) { "音频下载失败：HTTP ${resp.code}" }
                resp.body!!.byteStream().use { input ->
                    input.copyTo(output)
                }
            }
        }

    /** 封面直链。[full] = 原图（否则压缩版）。 */
    fun imageUrl(chartId: String, full: Boolean = false): String =
        "$BASE/maichart/$chartId/image" + if (full) "?fullImage=true" else ""

    /** 用户头像直链（avatarId 来自 profile；前端 bundle 端点表实证 `/avatar/{id}`）。 */
    fun avatarUrl(avatarId: String): String = "$BASE/avatar/${java.net.URLEncoder.encode(avatarId, "UTF-8")}"

    // ── 账号（form-urlencoded + Cookie 会话） ──

    fun isLoggedIn(): Boolean = SpUtil.getMajdataUsername().isNotBlank()

    /**
     * 登录态单一事实源：login / logout 时更新，UI collectAsState 观察。
     * （修复：旧版 UI 用 remember 读一次 isLoggedIn，登录二级页返回后
     * 状态不刷新，出现「已登录但界面显示未登录 / 再按提示 already logged in」。）
     */
    private val _isLoggedIn = MutableStateFlow(isLoggedIn())
    val isLoggedInFlow: StateFlow<Boolean> = _isLoggedIn

    fun currentUsername(): String = SpUtil.getMajdataUsername()

    /**
     * 登录：成功把凭据与 cookie 落 SP；失败抛 [MajException]（message 透传服务端文案）。
     *
     * 协议（2026-12-08 前端 AuthModal chunk 实证，旧版登录 bug 的根因）：
     * - **密码先做 MD5 再提交**（前端 `i.set("password", H.md5(...))`）——发明文会
     *   与服务端存的 MD5 摘要不匹配，永远返回 60003「Username or password is incorrect」；
     * - 必须带 `rememberMe` 字段（前端始终 set，未勾选即 "false"）；
     * - 浏览器 FormData 实际是 multipart/form-data，这里对齐（urlencoded 服务端也收）。
     */
    suspend fun login(username: String, password: String): Unit = withContext(Dispatchers.IO) {
        val result = runCatching { doLogin(username, password) }
        // 「提示 ok 但 UI 未登录」的兜底：服务端登录应答偶发非 2xx / 纯文案 "ok"，
        // 会话 Cookie 却已生效。登录态最终以 Cookie 能否拉到用户资料为准——
        // 拉得到 = 已登录，直接用服务端返回的真实用户数据落库。
        sessionProfile()?.let { prof ->
            SpUtil.setMajdataUsername(prof.username.ifBlank { username })
            SpUtil.setMajdataPassword(password)
            _isLoggedIn.value = true
            return@withContext
        }
        // 服务端残留旧会话时返回 ok + "already logged in"：清 cookie 重登录一次
        val stale = result.exceptionOrNull()?.let { it as? MajException }
            ?.takeIf { it.code == 0 || it.code == -1 }
            ?.message?.contains("already logged in", ignoreCase = true) ?: false
        if (stale) {
            Log.i(TAG, "login: server session stale (already logged in), clearing cookies and retrying")
            synchronized(memoryCookies) { memoryCookies.clear() }
            persistedCookie = ""
            SpUtil.setMajdataCookie("")
            doLogin(username, password)
            // 重试后同样以 Cookie 会话拉到的用户数据为准
            val prof = sessionProfile()
            SpUtil.setMajdataUsername(prof?.username?.takeIf { it.isNotBlank() } ?: username)
            SpUtil.setMajdataPassword(password)
            _isLoggedIn.value = true
        } else {
            result.getOrThrow()
        }
    }

    /**
     * 用会话 Cookie 拉当前登录用户资料（无会话 / 请求失败返回 null）。
     * 登录态的最终判据：Cookie 有效 = 已登录，用户数据直接从服务端取。
     */
    suspend fun sessionProfile(): MajProfile? = withContext(Dispatchers.IO) {
        runCatching { profile(null) }.getOrNull()
            ?.takeIf { it.username.isNotBlank() || !it.nickname.isNullOrBlank() }
    }

    private suspend fun doLogin(username: String, password: String) = withContext(Dispatchers.IO) {
        val md5 = java.security.MessageDigest.getInstance("MD5")
            .digest(password.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val form = okhttp3.MultipartBody.Builder()
            .setType(okhttp3.MultipartBody.FORM)
            .addFormDataPart("username", username)
            .addFormDataPart("password", md5)
            .addFormDataPart("rememberMe", "false")
            .build()
        val resp = post("$BASE/account/Login", form)
        val code = resp.code
        val text = resp.body!!.string()
        val parsed = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
        val bizCode = parsed?.get("code")?.jsonPrimitive?.intOrNull ?: if (resp.isSuccessful) 0 else -1
        if (!resp.isSuccessful || bizCode != 0) {
            val msg = parsed?.get("message")?.jsonPrimitive?.contentOrNull ?: "HTTP $code"
            throw MajException(bizCode, msg)
        }
        // ok 但带 "already logged in"（本地无凭据却撞上服务端旧会话）也按 stale 处理
        if ((parsed?.get("message")?.jsonPrimitive?.contentOrNull ?: "")
                .contains("already logged in", ignoreCase = true)
        ) {
            throw MajException(0, "already logged in")
        }
        SpUtil.setMajdataUsername(username)
        SpUtil.setMajdataPassword(password)
        _isLoggedIn.value = true
        Unit
    }

    /** 登出：清服务端会话 + 本机凭据。失败也清本机（会话自然超时）。 */
    suspend fun logout(): Unit = withContext(Dispatchers.IO) {
        runCatching {
            post("$BASE/account/Logout", FormBody.Builder().build()).body?.string()
        }
        persistedCookie = ""
        SpUtil.clearMajdataCredentials()
        memoryCookies.clear()
        _isLoggedIn.value = false
        Unit
    }

    /**
     * 仅清本机会话 Cookie（不通知服务端）。
     *
     * 用途：处理服务端会话残留导致的「already logged in」类顽固问题——旧 Cookie 在
     * 服务端仍被认作已登录，重新登录被拒。此处把 SP 持久化串与进程内列表一并清空，
     * 下次请求即以未登录身份重新走登录流程；不调 Logout 接口（旧会话本身可能已坏）。
     */
    fun clearSession() {
        synchronized(memoryCookies) {
            memoryCookies.clear()
            persistedCookie = ""
        }
        SpUtil.setMajdataCookie("")
        _isLoggedIn.value = false
    }

    // ── 内部 ──

    private fun get(url: String): String {
        val req = Request.Builder().url(url)
            .header("User-Agent", "Kiba/1.0 (Android; MajdataClient)")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw MajException(resp.code, "HTTP ${resp.code}")
            return resp.body!!.string()
        }
    }

    private fun post(url: String, body: okhttp3.RequestBody): okhttp3.Response {
        val req = Request.Builder().url(url).post(body)
            .header("User-Agent", "Kiba/1.0 (Android; MajdataClient)")
            .build()
        return client.newCall(req).execute()
    }
}
