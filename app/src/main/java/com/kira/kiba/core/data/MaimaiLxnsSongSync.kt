package com.kira.kiba.core.data

import android.content.Context
import android.util.Log
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.kira.kiba.core.network.LxnsApi
import com.kira.kiba.core.utils.SpUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 舞萌落雪国服曲库同步 —— 三源混合源的「落雪源」。
 *
 * ## 定位（为何不拿落雪当骨架）
 * 实测落雪 song/list 与水鱼 songdata.json **定数 100% 一致**（2260 档逐档对齐），
 * 曲目按本地 id 对齐后落雪几乎是水鱼子集；且落雪缺封面 URL / 宴谱表示特殊。
 * 因此曲库骨架继续用水鱼（保留封面 / 宴谱 / 版本分组），落雪承担三个职责：
 * 1. **更新检测源**：落雪国服库更新往往早于水鱼 update.json，指纹变化即联动曲库刷新；
 * 2. **别名源**：见 [MaimaiLxnsAliasSync]；
 * 3. **封面源**：见 CoverSources 的 assets2.lxns.net/jacket。
 *
 * 这就是「落雪 + 水鱼 + DX Rating 三重混合源，任一源国服库更新则曲库更新」的落地：
 * 水鱼提供骨架与版本号，落雪提供更新信号 / 别名 / 封面，DX Rating 提供别名 / 超前曲。
 *
 * ## 指纹口径
 * `曲目数 | 最高版本 code | 全部标准/DX 曲编号之和`——落雪无版本头与 ETag，
 * 用内容指纹近似「库是否有变化」。存于 SpUtil，仅在成功拉取后写回。
 */
object MaimaiLxnsSongSync {

    private const val TAG = "MaimaiLxnsSongSync"
    private const val PATH_SONG_LIST = "/maimai/song/list"
    private const val CACHE_FILE = "lxns_maimai_song.json"

    /** 落雪单曲最小信息（更新检测 / 未来新曲补充用）。 */
    data class LxnsSong(
        val id: Int,
        val title: String,
        val version: Int,
        val hasStandard: Boolean,
        val hasDx: Boolean,
        val releaseDate: String = "",
    )

    private fun cacheFile(context: Context): File = File(context.filesDir, CACHE_FILE)

    /**
     * 拉取落雪曲库 → 落盘缓存 + 更新指纹。
     * @return 指纹是否发生变化（true = 落雪库有更新，联动曲库刷新）。
     */
    suspend fun fetchAndCheckUpdate(context: Context): Boolean = withContext(Dispatchers.IO) {
        val raw = runCatching { LxnsApi.getPublic(PATH_SONG_LIST) }
            .onFailure { Log.w(TAG, "fetch song/list failed", it) }
            .getOrNull() ?: return@withContext false
        val songs = parse(raw)
        if (songs.isEmpty()) return@withContext false

        val fp = fingerprint(songs)
        // 缓存落盘（供封面/别名/未来新曲检测复用；失败不影响更新判定）
        runCatching { cacheFile(context).writeText(raw.toString(), Charsets.UTF_8) }
        val previous = SpUtil.getMaimaiLxnsFingerprint()
        when {
            previous.isBlank() -> {
                // 首次：只建立指纹基线，不视为「更新」（避免刚装就误报）
                SpUtil.setMaimaiLxnsFingerprint(fp)
                Log.i(TAG, "lxns fingerprint baseline: $fp (${songs.size} songs)")
                false
            }
            fp == previous -> false
            else -> {
                SpUtil.setMaimaiLxnsFingerprint(fp)
                Log.i(TAG, "lxns song library changed: $previous -> $fp (${songs.size} songs)")
                true
            }
        }
    }

    private fun parse(root: com.google.gson.JsonElement): List<LxnsSong> {
        val arr: JsonArray = root.takeIf { it.isJsonArray }?.asJsonArray
            ?: (root.takeIf { it.isJsonObject }?.asJsonObject?.get("songs")
                ?.takeIf { it.isJsonArray }?.asJsonArray)
            ?: return emptyList()
        val result = ArrayList<LxnsSong>(arr.size())
        for (el in arr) {
            val o = el.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val id = o.get("id")?.takeIf { !it.isJsonNull && it.isJsonPrimitive }
                ?.runCatching { asInt }?.getOrNull() ?: continue
            val title = o.get("title")?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString.orEmpty()
            val version = o.get("version")?.takeIf { !it.isJsonNull && it.isJsonPrimitive }
                ?.runCatching { asInt }?.getOrNull() ?: 0
            val diffs = o.getAsJsonObject("difficulties")
            val hasStd = diffs?.getAsJsonArray("standard")?.size()?.takeIf { it > 0 } != null
            val hasDx = diffs?.getAsJsonArray("dx")?.size()?.takeIf { it > 0 } != null
            val releaseDate = o.get("release_date")
                ?.takeIf { !it.isJsonNull && it.isJsonPrimitive }
                ?.asString?.trim().orEmpty()
            result.add(LxnsSong(id, title, version, hasStd, hasDx, releaseDate))
        }
        return result
    }

    /**
     * 从落雪 maimai/song/list 原始响应解析「落雪曲目 id → 上线日期（yyyy-MM-dd）」。
     * 落雪 id 为不含 DX 偏移的曲目 id（本地 DX id = 落雪 id + 10000），映射由调用方完成。
     */
    internal fun parseReleaseDates(root: JsonElement): Map<Int, String> =
        parse(root).mapNotNull { s ->
            s.releaseDate.takeIf { it.isNotBlank() }?.let { s.id to it }
        }.toMap()

    /**
     * 取落雪曲库的上线日期表：优先读本地缓存（[fetchAndCheckUpdate] 落盘），
     * 缓存不存在时拉一次公共曲库并写回缓存。失败返回空表（不阻断曲库导入）。
     */
    suspend fun releaseDates(context: Context): Map<Int, String> = withContext(Dispatchers.IO) {
        val cache = cacheFile(context)
        val cachedRoot = runCatching {
            cache.takeIf { it.isFile && it.length() > 0L }?.readText(Charsets.UTF_8)
                ?.let { JsonParser.parseString(it) }
        }.onFailure { Log.w(TAG, "parse cached song list failed", it) }.getOrNull()
        val root = cachedRoot ?: runCatching { LxnsApi.getPublic(PATH_SONG_LIST) }
            .onFailure { Log.w(TAG, "fetch release dates failed", it) }
            .getOrNull()
            ?.also { raw ->
                runCatching { cache.writeText(raw.toString(), Charsets.UTF_8) }
            }
            ?: return@withContext emptyMap()
        runCatching { parseReleaseDates(root) }
            .onFailure { Log.w(TAG, "parse release dates failed", it) }
            .getOrDefault(emptyMap())
    }

    internal fun fingerprint(songs: List<LxnsSong>): String {
        val maxVersion = songs.maxOf { it.version }
        var idSum = 0L
        for (s in songs) {
            // 宴谱（≥100000）不计入，避免落雪/水鱼宴谱表示差异造成假更新
            if (s.id >= 100000) continue
            idSum += s.id.toLong()
            if (s.hasDx) idSum += 10000L
        }
        return "${songs.size}|$maxVersion|$idSum"
    }
}
