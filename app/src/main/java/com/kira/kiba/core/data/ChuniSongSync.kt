package com.kira.kiba.core.data

import android.content.Context
import android.util.Log
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.kira.kiba.core.db.AppDataBase
import com.kira.kiba.core.db.entity.ChuniChartEntity
import com.kira.kiba.core.db.entity.ChuniSongEntity
import com.kira.kiba.core.model.ChuniDiffType
import com.kira.kiba.core.repository.ChuniSongWithChartRepository
import com.kira.kiba.core.utils.SpUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 中二节奏曲库同步（对标 [SongDataSync]）。
 *
 * ## 数据源：落雪 lxns（2026-12 起从水鱼切换）
 * 主源改为落雪公共曲库 `GET /api/v0/chunithm/song/list?notes=true`（无需 token，约 1.4 MB）：
 * - 覆盖 1484 首 vs 水鱼 1366 首，更新更及时（水鱼长期不更新新曲）；
 * - 一次请求即带全量字段：标题 / 艺术家 / 流派(已中文化) / BPM / 版本编码 /
 *   release_date / 每难度等级 / 定数(level_value) / 谱师(note_designer) /
 *   物量细分(notes) / 谱面版本(version)，无需再靠水鱼兜底；
 * - 曲目 id 与水鱼同源（标准曲 3..2895、World's End 8000+ 段完全一致），
 *   故成绩同步 `songId*10+level_index` 的匹配口径不变。
 *
 * 旧主源水鱼 `chunithmprober/music_data` 已废弃；[ChuniNotesSync] 保留为兜底增强
 * （本源已自带物量，正常情况下补不到东西，仅在落雪个别谱面缺数据时生效）。
 *
 * 与舞萌不同：中二节奏没有 update.json 版本号，全量 JSON 一次性拉取，
 * 故这里不做版本比较，直接「拉取 → 解析 → 入库」，版本字段复用 dataVersion 思路存最后同步时间。
 */
object ChuniSongSync {

    private const val TAG = "ChuniSongSync"

    /** 中二节奏全量歌曲数据（落雪 lxns song/list，公共 API 无需 token）。 */
    private const val MUSIC_DATA_URL =
        "https://maimai.lxns.net/api/v0/chunithm/song/list?notes=true"

    /** 落雪中二曲库原始响应缓存（上线日期补齐 / 离线复用）。 */
    private const val CACHE_FILE = "lxns_chuni_song.json"

    /** 常规浏览器 UA：部分站点会拒绝 OkHttp 默认 UA（okhttp/x.y）。 */
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    /** 阶段：正在下载曲库 JSON。 */
    const val STAGE_DOWNLOAD = 0

    /** 阶段：正在解析入库（Room 事务整体替换）。 */
    const val STAGE_IMPORT = 1

    /** 阶段：正在用落雪 lxns 兜底补齐谱面物量（主源已是落雪，正常无新增）。 */
    const val STAGE_NOTES = 2

    sealed class SyncState {
        data object Idle : SyncState()

        /**
         * @param stage 阶段，取 [STAGE_DOWNLOAD] / [STAGE_IMPORT] / [STAGE_NOTES]。
         * @param received 已下载字节（仅下载阶段有意义）。
         * @param total 总字节；<= 0 表示服务端没给长度（gzip 场景常见），UI 退化成不定态进度条。
         */
        data class Syncing(val stage: Int, val received: Long = 0L, val total: Long = 0L) :
            SyncState()

        data class Done(val count: Int) : SyncState()
        data class Failed(val message: String) : SyncState()
    }

    private val _state = MutableStateFlow<SyncState>(SyncState.Idle)
    val state: StateFlow<SyncState> = _state.asStateFlow()

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    /** 最后成功同步的版本标识（用当前日期串，便于展示「曲库版本」）。 */
    private const val KEY_CHUNI_DATA_VERSION = "chuni_data_version"

    fun getLocalVersion(): String = SpUtil.getChuniDataVersion()

    fun isEmpty(): Boolean = SpUtil.getChuniDataVersion().isBlank()

    /** 立即同步：下载落雪曲库 → 解析入库 → 兜底补物量 → 重算 Rating。重复调用由 [SyncState] 守门。 */
    suspend fun forceSync(context: Context) {
        if (_state.value is SyncState.Syncing) return
        _state.value = SyncState.Syncing(STAGE_DOWNLOAD)
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val json = downloadMusicData()
                runCatching { java.io.File(context.filesDir, CACHE_FILE).writeText(json, Charsets.UTF_8) }
                _state.value = SyncState.Syncing(STAGE_IMPORT)
                val (songs, charts) = parseMusicData(json)
                if (songs.isEmpty()) throw IllegalStateException("曲库数据为空或解析失败")
                val dao = AppDataBase.getInstance().chuniSongWithChartDao()
                // 谱面版本编码（当前 / 非当前版本判定依据）由落雪主源直接解析写入 chart.version。
                // 全量替换会清空 chuni_chart；若个别谱面落雪没给 version（chart.version<=0），
                // 保留上一轮已打过的标记兜底，避免 Rating 滑回 best30 均值口径、
                // Best 页「当前 TOP20」永远 0.00。正常谱面 version 来自新数据，不受影响。
                val previousVersions = dao.getChartVersions()
                    .associate { ChuniRating.chartKey(it.songId, it.difficultyIndex) to it.version }
                val chartsWithVersion = if (previousVersions.isEmpty()) {
                    charts
                } else {
                    charts.map { chart ->
                        val keep = previousVersions[ChuniRating.chartKey(chart.songId, chart.difficultyIndex)]
                        if (chart.version <= 0 && keep != null && keep > 0) {
                            chart.copy(version = keep)
                        } else {
                            chart
                        }
                    }
                }
                val ok = ChuniSongWithChartRepository.getInstance(dao)
                    .updateDatabase(songs, chartsWithVersion)
                if (!ok) throw IllegalStateException("曲库入库失败")
                val version = java.time.LocalDate.now().toString()
                SpUtil.setChuniDataVersion(version)
                // 落雪兜底补物量：主源已自带 notes 全量字段，正常无需补；此处仅针对
                // 落雪个别谱面缺数据时兜底（ChuniNotesSync 内部已吞异常，不影响同步）。
                _state.value = SyncState.Syncing(STAGE_NOTES)
                ChuniNotesSync.sync()
                // 版本标记补齐后重算 Rating / 两个枠：成绩往往早于曲库入库，
                // 同步时算好的缓存值会因为「当时还没有 version」而失真（当前 TOP20 均值 0.00）。
                runCatching { ChuniStats.computeAndPersist() }
                    .onFailure { Log.w(TAG, "recompute chuni rating failed", it) }
                songs.size
            }.getOrElse { e ->
                Log.w(TAG, "forceSync failed", e)
                _state.value = SyncState.Failed(e.message ?: "同步失败")
                return@withContext -1
            }
        }
        if (result >= 0) _state.value = SyncState.Done(result)
    }

    /**
     * 流式下载落雪曲库 JSON 并上报字节进度。
     *
     * 用 ByteArrayOutputStream 攒字符串（曲库约 1.4 MB）；gzip 场景下
     * contentLength 为 -1，此时 [SyncState.Syncing.total] 传 -1，UI 退化成不定态进度条。
     */
    private suspend fun downloadMusicData(): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(MUSIC_DATA_URL)
            .header("User-Agent", UA)
            .build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val body = resp.body ?: throw IllegalStateException("空响应")
            val total = body.contentLength()
            val buffer = ByteArray(64 * 1024)
            val out = java.io.ByteArrayOutputStream()
            var received = 0L
            body.byteStream().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    received += read
                    _state.value = SyncState.Syncing(STAGE_DOWNLOAD, received, total)
                }
            }
            out.toString("UTF-8")
        }
    }

    /**
     * 解析落雪 `song/list?notes=true` 响应。
     *
     * 顶层：songs[] / versions[]（{id,title,version}，version 数字→版本名）/ genres[]。
     * 每首歌：id / title / artist / genre(已中文) / bpm / version(数字) / release_date / difficulties[]。
     * 每难度：difficulty(0..4 标准, 5=World's End) / level / level_value(定数) /
     *   note_designer(谱师) / version / kanji(WE 汉字等级) / notes{total,tap,hold,slide,air,flick}。
     *
     * 映射要点（对齐水鱼旧口径，保证成绩 / Rating 不回归）：
     * - `from`（版本名）：versions 里 version 数字 → title，如 24500 → "CHUNITHM X-VERSE-X"；
     * - `combo`（满连击）= notes.total（落雪物量口径与水鱼 combo 100% 一致）；
     * - `ds` = level_value；`charter` = note_designer；谱面 version 直接写入供 Rating 分池；
     * - World's End：difficulty=5，等级取 `kanji`（水鱼是标题前缀汉字，落雪独立成字段），
     *   无定数（level_value=0，官方本就没有），归入 [ChuniDiffType.WORLD_END]。
     */
    private fun parseMusicData(json: String): Pair<List<ChuniSongEntity>, List<ChuniChartEntity>> {
        val root = runCatching { JsonParser.parseString(json) }.getOrNull()
        val obj = root?.takeIf { it.isJsonObject }?.asJsonObject ?: return emptyList<ChuniSongEntity>() to emptyList()

        // version 数字 → 版本名（用于 song.from，详情页「版本」字段）
        val versionNames = HashMap<Int, String>()
        obj.getAsJsonArray("versions")?.forEach { el ->
            if (el is JsonObject) {
                val code = el.get("version")?.takeIf { !it.isJsonNull }?.asInt
                val title = el.get("title")?.takeIf { !it.isJsonNull }?.asString
                if (code != null && title != null) versionNames[code] = title
            }
        }

        val array = obj.getAsJsonArray("songs") ?: return emptyList<ChuniSongEntity>() to emptyList()
        val songs = mutableListOf<ChuniSongEntity>()
        val charts = mutableListOf<ChuniChartEntity>()
        val worldEnd = ChuniDiffType.WORLD_END.ordinal

        for (elem in array) {
            if (elem !is JsonObject) continue
            val id = elem.get("id")?.takeIf { !it.isJsonNull }?.asInt ?: continue
            val title = elem.get("title")?.takeIf { !it.isJsonNull }?.asString ?: continue
            val artist = elem.get("artist")?.takeIf { !it.isJsonNull }?.asString ?: ""
            val genre = elem.get("genre")?.takeIf { !it.isJsonNull }?.asString ?: ""
            val bpm = elem.get("bpm")?.takeIf { !it.isJsonNull }?.asInt ?: 0
            val versionCode = elem.get("version")?.takeIf { !it.isJsonNull }?.asInt ?: 0
            val from = versionNames[versionCode] ?: ""
            val releaseDate = elem.get("release_date")
                ?.takeIf { !it.isJsonNull && it.isJsonPrimitive }
                ?.asString?.trim().orEmpty()
            songs.add(
                ChuniSongEntity(
                    id = id, title = title, titleKana = "",
                    artist = artist, imageUrl = "", genre = genre, bpm = bpm, from = from,
                    releaseDate = releaseDate,
                )
            )

            elem.getAsJsonArray("difficulties")?.forEach { dElem ->
                if (dElem !is JsonObject) return@forEach
                val diffIdx = dElem.get("difficulty")?.takeIf { !it.isJsonNull }?.asInt ?: return@forEach
                if (diffIdx !in 0..worldEnd) return@forEach
                val isWorldsEnd = diffIdx == worldEnd
                // World's End 的 level 是 "0"，汉字等级在 kanji 字段（如 止/戻/改）
                val normalLevel = dElem.get("level")?.takeIf { !it.isJsonNull }?.asString ?: ""
                val kanji = dElem.get("kanji")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                val level = if (isWorldsEnd) kanji.ifBlank { normalLevel } else normalLevel
                val ds = dElem.get("level_value")?.takeIf { !it.isJsonNull }?.asDouble ?: 0.0
                val charter = dElem.get("note_designer")?.takeIf { !it.isJsonNull }?.asString ?: ""
                val chartVersion = dElem.get("version")?.takeIf { !it.isJsonNull }?.asInt ?: versionCode
                val notes = dElem.getAsJsonObject("notes")
                val total = notes?.get("total")?.takeIf { !it.isJsonNull }?.asInt ?: 0
                charts.add(
                    ChuniChartEntity(
                        songId = id,
                        difficultyIndex = diffIdx,
                        difficulty = ChuniDiffType.fromIndex(diffIdx).label,
                        level = level,
                        levelLabel = null,
                        ds = ds,
                        charter = charter,
                        combo = total,
                        notesTap = notes?.get("tap")?.takeIf { !it.isJsonNull }?.asInt ?: 0,
                        notesHold = notes?.get("hold")?.takeIf { !it.isJsonNull }?.asInt ?: 0,
                        notesSlide = notes?.get("slide")?.takeIf { !it.isJsonNull }?.asInt ?: 0,
                        notesAir = notes?.get("air")?.takeIf { !it.isJsonNull }?.asInt ?: 0,
                        notesFlick = notes?.get("flick")?.takeIf { !it.isJsonNull }?.asInt ?: 0,
                        version = chartVersion,
                    )
                )
            }
        }
        return songs to charts
    }
    /**
     * 从落雪 `song/list` 原始响应解析「中二曲目 id → 上线日期（yyyy-MM-dd）」。
     * 每首歌的 release_date 在曲目顶层；缺失时尝试取首个有日期的难度。
     */
    internal fun parseReleaseDates(json: String): Map<Int, String> {
        val root = runCatching { JsonParser.parseString(json) }.getOrNull()
        val obj = root?.takeIf { it.isJsonObject }?.asJsonObject ?: return emptyMap()
        val array = obj.getAsJsonArray("songs") ?: return emptyMap()
        val result = HashMap<Int, String>(array.size())
        for (elem in array) {
            if (elem !is JsonObject) continue
            val id = elem.get("id")?.takeIf { !it.isJsonNull }?.asInt ?: continue
            var date = elem.get("release_date")
                ?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString?.trim().orEmpty()
            if (date.isBlank()) {
                val diffs = elem.getAsJsonArray("difficulties")
                val first = diffs?.firstOrNull { it is JsonObject && it.asJsonObject.get("release_date")?.let { d -> !d.isJsonNull && d.isJsonPrimitive } == true }
                    ?.asJsonObject
                date = first?.get("release_date")?.asString?.trim().orEmpty()
            }
            if (date.isNotBlank()) result[id] = date
        }
        return result
    }

    /**
     * 取中二曲库上线日期表：优先读同步时落盘的原始 JSON 缓存；
     * 缓存缺失时拉一次公共接口（不改 [state]，失败静默返回空表）。
     */
    suspend fun releaseDates(context: Context): Map<Int, String> = withContext(Dispatchers.IO) {
        val cache = java.io.File(context.filesDir, CACHE_FILE)
        val cached = runCatching {
            cache.takeIf { it.isFile && it.length() > 0L }?.readText(Charsets.UTF_8)
        }.getOrNull()
        val json = cached ?: runCatching {
            val request = Request.Builder()
                .url(MUSIC_DATA_URL)
                .header("User-Agent", UA)
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
        }.onFailure { Log.w(TAG, "fetch chuni release dates failed", it) }.getOrNull()
            ?.also { raw ->
                if (raw.isNotBlank()) runCatching { cache.writeText(raw, Charsets.UTF_8) }
            }
            ?: return@withContext emptyMap()
        runCatching { parseReleaseDates(json) }
            .onFailure { Log.w(TAG, "parse chuni release dates failed", it) }
            .getOrDefault(emptyMap())
    }

}
