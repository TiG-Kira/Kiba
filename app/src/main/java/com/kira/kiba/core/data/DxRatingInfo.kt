package com.kira.kiba.core.data

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.kira.kiba.core.model.DifficultyType
import com.kira.kiba.core.model.SongData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * dxrating.net 谱面附加信息 + 日服曲目快照（本地 assets）。
 *
 * 数据源：https://miruku.dxrating.net/api/v1/dxdata （REST API v1，免鉴权）。
 * 快照精简为 assets/kiba_dxdata.json，包含三部分：
 * - **songs**（旧）：按 songId 的 locked / dxId / 配置 tag，兼容既有 chartInfo/isLocked；
 * - **ver / cnVer**：日服版本序列 + 国服当前进度版本，用于「超前」动态边界；
 * - **dx**：日服全量曲目（标题/艺术家/封面 hash/标准版本/谱面/serverIds），
 *   用于「对应标准版本」「超前谱面」以及国服缺失曲目虚拟注入。
 *
 * ## songId 口径
 * 本地 songId = dxrating sheet.internalId：SD 原样、DX = SD + 10000、宴谱 ≥100000。
 *
 * ## 失败兜底
 * assets 读取 / 解析失败一律返回空结果，绝不阻断渲染。
 */
object DxRatingInfo {

    private const val TAG = "DxRatingInfo"
    private const val ASSET = "kiba_dxdata.json"
    /** 虚拟曲 id 基址：虚拟 id = VIRTUAL_ID_BASE + dxrating mainId，可逆（详情页据此反查）。 */
    const val VIRTUAL_ID_BASE = 2_000_000
    private var cache: Snapshot? = null
    private val gson = Gson()

    private val DIFF_KEYS = listOf("basic", "advanced", "expert", "master", "remaster")

    // ---------- 快照模型 ----------

    data class Snapshot(
        @SerializedName("v") val version: String = "",
        @SerializedName("songs") val songs: Map<String, SongEntry> = emptyMap(),
        @SerializedName("ver") val ver: List<String> = emptyList(),
        @SerializedName("cnVer") val cnVer: String = "",
        @SerializedName("dx") val dx: List<DxSong> = emptyList(),
    )

    data class SongEntry(
        @SerializedName("l") val locked: Int = 0,
        @SerializedName("g") val dxId: String = "",
        @SerializedName("t") val tags: Map<String, List<String>> = emptyMap(),
    )

    /** 日服曲目（供对应标准版本 / 超前判定 / 虚拟注入）。 */
    data class DxSong(
        @SerializedName("i") val mainId: Int = 0,
        @SerializedName("t") val title: String = "",
        @SerializedName("a") val artist: String = "",
        @SerializedName("b") val bpm: Int = 0,
        // 注意：快照 dx[].g 自 v4.2.20 起存的是 dsng_… 封面 id，不是流派。
        // 切勿让两个字段同时 @SerializedName("g")：Gson 会抛
        // "declares multiple JSON fields named g"，导致整个快照解析失败、超前曲全失效。
        // genre 不注解（快照已不含流派字段），保留字段仅为 buildVirtualSongs 的兜底引用。
        val genre: String = "",
        @SerializedName("m") val imageName: String = "",
        @SerializedName("g") val dxId: String = "",       // dsng_… 稳定 id，shama 封面用
        @SerializedName("v") val standardVersion: String = "",
        @SerializedName("o") val old: Int = 0,
        @SerializedName("l") val locked: Int = 0,
        @SerializedName("ids") val ids: List<Int> = emptyList(),
        @SerializedName("s") val sheets: List<DxSheet> = emptyList(),
    )

    data class DxSheet(
        @SerializedName("i") val internalId: Int = 0,
        @SerializedName("p") val platform: Int = 0,   // 0=STD 1=DX 2=utage
        @SerializedName("d") val difficulty: Int = 0, // 0-4
        @SerializedName("l") val level: String = "",
        @SerializedName("s") val ds: Double = 0.0,
        @SerializedName("n") val charter: String = "",
        @SerializedName("t") val noteTotal: Int = 0,
        @SerializedName("r") val serverIds: String = "", // CSV: jp,intl,usa,cn
    ) {
        fun servers(): Set<String> =
            if (serverIds.isBlank()) emptySet()
            else serverIds.split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }

    // ---------- tag 细分 ----------

    /**
     * 谱面 tag 细分（归类统一为「超前谱面」，此处仅决定 tag 文案）：
     * - [AHEAD]   超前：标准版本 ≥ 国服进度版本（国服尚未发布的日服新版）；
     * - [OVERSEAS] 非国服：标准版本 < 国服进度，但国际服有 (intl/usa) 而国服无；
     * - [JP_ONLY] 日限：标准版本 < 国服进度，仅日服 (jp) 独占；
     * - [NONE]    正常：国服已上线（或无有效信息）。
     */
    enum class TagKind(val label: String) {
        NONE(""),
        AHEAD("超前"),
        OVERSEAS("非国服"),
        JP_ONLY("日限"),
    }

    data class ChartInfo(
        val isLocked: Boolean,
        val tags: List<String>,
        val chartUrl: String?,
    )

    // ---------- 加载 ----------

    private suspend fun snapshot(context: Context): Snapshot = withContext(Dispatchers.IO) {
        cache?.let { return@withContext it }
        val loaded = try {
            context.assets.open(ASSET).use { input ->
                Gson().fromJson(input.reader(Charsets.UTF_8), Snapshot::class.java)
            }
        } catch (e: IOException) {
            Log.w(TAG, "snapshot asset read failed", e)
            null
        } catch (e: Exception) {
            // 曾被静默吞掉：@SerializedName 冲突 / 字段类型不符等会在这里暴露，
            // 一旦解析失败，超前曲注入会整段失效，故必须留日志。
            Log.e(TAG, "snapshot parse failed (advance charts will be empty)", e)
            null
        }
        val result = loaded ?: Snapshot()
        cache = result
        result
    }

    /** 清缓存（快照更新后调用）。 */
    fun clearCache() { cache = null }

    // ---------- 既有 API（保持兼容） ----------

    suspend fun chartInfo(context: Context, songId: Int, difficulty: DifficultyType): ChartInfo =
        withContext(Dispatchers.Default) {
            val snap = snapshot(context)
            val entry = snap.songs[songId.toString()]
                ?: return@withContext ChartInfo(false, emptyList(), null)
            val dkey = when (difficulty) {
                DifficultyType.BASIC -> DIFF_KEYS[0]
                DifficultyType.ADVANCED -> DIFF_KEYS[1]
                DifficultyType.EXPERT -> DIFF_KEYS[2]
                DifficultyType.MASTER -> DIFF_KEYS[3]
                DifficultyType.REMASTER -> DIFF_KEYS[4]
                else -> return@withContext ChartInfo(entry.locked == 1, emptyList(), null)
            }
            val tags = entry.tags[dkey].orEmpty()
            val url = if (entry.dxId.isNotBlank()) {
                "https://dxrating.net/songs/${entry.dxId}/${typeOf(songId)}/$dkey"
            } else null
            ChartInfo(entry.locked == 1, tags, url)
        }

    suspend fun isLocked(context: Context, songId: Int): Boolean = withContext(Dispatchers.Default) {
        runCatching { snapshot(context).songs[songId.toString()]?.locked == 1 }
            .getOrDefault(false)
    }

    private fun typeOf(songId: Int): String =
        if (songId in 10000 until 100000) "dx" else "std"

    // ---------- 新 API ----------

    /** 把本地 id 还原为 dxrating mainId：虚拟曲（>= base）减去基址，其余原样。 */
    private fun toDxMainId(songId: Int): Int =
        if (songId >= VIRTUAL_ID_BASE) songId - VIRTUAL_ID_BASE else songId

    /** 按任一 internalId 找日服曲目（本地 id 与 dxrating internalId 同源；虚拟曲先还原）。 */
    private suspend fun songById(context: Context, songId: Int): DxSong? = withContext(Dispatchers.Default) {
        val main = toDxMainId(songId)
        snapshot(context).dx.firstOrNull { main == it.mainId || main in it.ids }
    }

    /**
     * 对应标准版本：日服 [DxSong.standardVersion]。
     * FiNALE 及之前旧版（[DxSong.old]==1）返回 null——国服这些曲本就是标准版，不显示。
     */
    suspend fun standardVersion(context: Context, songId: Int): String? = withContext(Dispatchers.Default) {
        val s = songById(context, songId) ?: return@withContext null
        if (s.old == 1) null else s.standardVersion.ifBlank { null }
    }

    /** canonical 谱面页 URL（详情页「数据来源 Dxrating Net」跳转用）。 */
    suspend fun songPageUrl(context: Context, songId: Int): String? = withContext(Dispatchers.Default) {
        val snap = snapshot(context)
        val dxId = snap.songs[songId.toString()]?.dxId
        if (dxId.isNullOrBlank()) null else "https://dxrating.net/songs/$dxId"
    }

    /** 国服进度版本序号（版本序列中 [Snapshot.cnVer] 的位置；找不到时给最大值）。 */
    private suspend fun boundaryIndex(context: Context): Int = withContext(Dispatchers.Default) {
        val snap = snapshot(context)
        val idx = snap.ver.indexOf(snap.cnVer)
        if (idx >= 0) idx else snap.ver.size
    }

    /**
     * 谱面级 tag 判定（核心）。
     *
     * @param songId     本地曲目 id（= dxrating internalId）
     * @param difficulty 难度；用于定位谱面的 serverIds
     * @param localSongIds 国服曲库 id 集合；命中即「国服已有此曲」
     *
     * 逻辑（和国服数据库核对为准）：
     * 1. 该曲任一 internalId 在国服库 → 曲目已上线；再看该谱面 serverIds 是否含 cn：
     *    含 cn → [TagKind.NONE]；不含但版本已超进度 → 谱面级 [TagKind.AHEAD]（未来追加难度）。
     * 2. 国服库无此曲 → 比对标准版本与国服进度：
     *    标准版本序号 ≥ 进度序号 → [TagKind.AHEAD]（超前版本）；
     *    否则按 serverIds 细分 [TagKind.OVERSEAS] / [TagKind.JP_ONLY]。
     */
    suspend fun chartTagKind(
        context: Context,
        songId: Int,
        difficulty: DifficultyType,
        localSongIds: Set<Int>,
    ): TagKind = withContext(Dispatchers.Default) {
        val snap = snapshot(context)
        val song = songById(context, songId) ?: return@withContext TagKind.NONE
        val boundary = boundaryIndex(context)
        val verIdx = snap.ver.indexOf(song.standardVersion)
        val standardIsFuture = verIdx >= 0 && verIdx >= boundary

        // 定位谱面（按本地 songId + 难度；STD/DX 用 internalId 精确匹配）
        val sheet = song.sheets.firstOrNull { sh ->
            sh.internalId == songId && sh.difficulty == difficulty.ordinal.coerceAtMost(4)
        }
        val sheetServers = sheet?.servers() ?: emptySet()
        val sheetVerIdx = sheet?.let { snap.ver.indexOf(song.standardVersion) }
            ?: verIdx // 谱面版本沿用曲目标准版本（快照谱面级版本已归并）

        val online = song.ids.any { it in localSongIds }
        if (online) {
            // 曲目已上线：仅当谱面明确无 cn 且版本超前才打谱面级超前
            if (sheetServers.isNotEmpty() && "cn" !in sheetServers && sheetVerIdx >= boundary) {
                return@withContext TagKind.AHEAD
            }
            return@withContext TagKind.NONE
        }

        // 国服无此曲：标准版本 >= 进度 → 超前
        if (standardIsFuture) return@withContext TagKind.AHEAD
        // 否则按 serverIds 细分
        val servers = song.sheets.flatMap { it.servers() }.toSet()
        if (servers.any { it == "intl" || it == "usa" } && "cn" !in servers) {
            return@withContext TagKind.OVERSEAS
        }
        return@withContext TagKind.JP_ONLY
    }

    /**
     * 曲目级 tag（用于曲库卡片 / 分组）：取该曲所有谱面 tag 的「最高级」。
     * 超前 > 非国服 > 日限 > 正常。
     */
    suspend fun songTagKind(context: Context, song: DxSong, localSongIds: Set<Int>): TagKind =
        withContext(Dispatchers.Default) {
            val snap = snapshot(context)
            val boundary = boundaryIndex(context)
            val verIdx = snap.ver.indexOf(song.standardVersion)
            val online = song.ids.any { it in localSongIds }
            if (online) return@withContext TagKind.NONE
            if (verIdx >= 0 && verIdx >= boundary) return@withContext TagKind.AHEAD
            val servers = song.sheets.flatMap { it.servers() }.toSet()
            if (servers.any { it == "intl" || it == "usa" } && "cn" !in servers) {
                return@withContext TagKind.OVERSEAS
            }
            TagKind.JP_ONLY
        }

    /** 按本地 id（含虚拟曲）查曲目级 tag。查不到曲目返回 NONE。 */
    suspend fun songTagKindById(context: Context, songId: Int, localSongIds: Set<Int>): TagKind =
        withContext(Dispatchers.Default) {
            val song = songById(context, songId) ?: return@withContext TagKind.NONE
            songTagKind(context, song, localSongIds)
        }

    /**
     * 虚拟曲上线转换：虚拟 id（[VIRTUAL_ID_BASE] + mainId）与正式上线 id 不同。
     * 给定旧虚拟 id 与新曲库 id 集合，返回该曲已上线的正式 id；
     * 未上线（曲仍超前，新库会重新注入同虚拟 id）或非虚拟曲返回 null。
     */
    suspend fun resolveOnlineId(
        context: Context,
        virtualId: Int,
        newSongIds: Set<Int>,
    ): Int? = withContext(Dispatchers.Default) {
        if (virtualId < VIRTUAL_ID_BASE) return@withContext null
        val main = virtualId - VIRTUAL_ID_BASE
        val song = snapshot(context).dx.firstOrNull { it.mainId == main } ?: return@withContext null
        song.ids.firstOrNull { it in newSongIds }
    }

    /**
     * 构造国服缺失的「超前歌曲」虚拟曲目（SongData），供曲库注入。
     * 仅返回 tag != NONE 的日服曲目；id 用 [idBase] + 序号保证稳定且不与国服冲突。
     * @param idBase 虚拟 id 基址（调用方给一个远离国服 id 空间的值，如 2_000_000）
     */
    suspend fun buildVirtualSongs(
        context: Context,
        localSongIds: Set<Int>,
        idBase: Int = VIRTUAL_ID_BASE,
    ): List<SongData> = withContext(Dispatchers.Default) {
        val snap = snapshot(context)
        val boundary = boundaryIndex(context)
        val result = mutableListOf<SongData>()
        for (song in snap.dx) {
            if (song.ids.any { it in localSongIds }) continue
            val verIdx = snap.ver.indexOf(song.standardVersion)
            val servers = song.sheets.flatMap { it.servers() }.toSet()
            val kind = when {
                verIdx >= 0 && verIdx >= boundary -> TagKind.AHEAD
                servers.any { it == "intl" || it == "usa" } && "cn" !in servers -> TagKind.OVERSEAS
                else -> TagKind.JP_ONLY
            }
            // tag == NONE 的情况（标准版本小于进度但无任何 server 标注）也归日限，仍视为超前展示
            if (song.title.isBlank()) continue
            // 用 mainId 编码保证可逆：详情页 id - base 即得 dxrating mainId 反查标准版本/tag
            val virtualId = (idBase + song.mainId).toString()
            val stdSheets = song.sheets.filter { it.platform != 2 }
                .sortedBy { it.difficulty }
            if (stdSheets.isEmpty()) continue

            // 分组到「超前谱面」：from 用超前标记，version 用国服风格占位
            val from = "超前谱面"
            val genre = song.genre.ifBlank { "其他游戏" }
            val type = if (stdSheets.any { it.platform == 1 }) "DX" else "SD"
            val byDiff = stdSheets.associateBy { it.difficulty }
            // 「定数 0.0 且无任何物量」的档位视为不存在（典型：日服无 RE:MASTER 的曲子），
            // 不生成占位谱面。charts[i] 的难度必须等于 i（convertSongData 按 index 映射难度），
            // 因此仅当缺失档位全部位于尾部时压缩档位；中间缺失（极罕见）回退全 5 档占位。
            val valid = byDiff.filterValues { it.ds > 0.0 || it.noteTotal > 0 }
            val present = (0..4).filter { valid.containsKey(it) }
            val diffs = if (present == (0 until present.size).toList()) present else (0..4).toList()
            // SongData 的 BasicInfo/Chart 是 inner class，必须用 Gson 从 JSON 构造（与 songdata.json 同源）
            val dsList = diffs.map { valid[it]!!.ds }
            val levelList = diffs.map { valid[it]!!.level.ifBlank { "-" } }
            // notes 固定 5 元素：convertSongData 对 DX 类型访问 notes[4]，长度不足会越界崩溃。
            // 总数放首槽（TAP 位），其余 0；快照无分布数据（详见 ChartCard/NotesCard 的虚拟曲处理）。
            val chartsJson = diffs.map { d ->
                val sh = valid[d]!!
                val notes = listOf(sh.noteTotal, 0, 0, 0, 0)
                """{"charter":${gson.toJson(sh.charter)},"notes":$notes}"""
            }
            val json = """
                {
                  "basic_info": {
                    "artist": ${gson.toJson(song.artist)},
                    "bpm": ${song.bpm},
                    "from": ${gson.toJson(from)},
                    "genre": ${gson.toJson(genre)},
                    "catcode": "maimai",
                    "is_new": ${kind == TagKind.AHEAD},
                    "title": ${gson.toJson(song.title)},
                    "image_url": ${gson.toJson(
                        if (song.dxId.isNotBlank())
                            "https://shama.dxrating.net/images/cover/v3/${song.dxId}.jpg"
                        else song.imageName
                    )},
                    "version": "1",
                    "kanji": null, "comment": null, "buddy": null
                  },
                  "charts": [${chartsJson.joinToString(",")}],
                  "ds": $dsList,
                  "old_ds": [0.0,0.0,0.0,0.0,0.0],
                  "id": ${gson.toJson(virtualId)},
                  "level": ${gson.toJson(levelList)},
                  "title": ${gson.toJson(song.title)},
                  "title_kana": "",
                  "type": ${gson.toJson(type)},
                  "alias": []
                }
            """.trimIndent()
            val virtual = runCatching {
                Gson().fromJson(json, SongData::class.java)
            }.getOrNull()
            if (virtual != null) result.add(virtual)
        }
        result
    }
}
