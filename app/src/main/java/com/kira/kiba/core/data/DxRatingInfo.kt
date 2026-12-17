package com.kira.kiba.core.data

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.annotations.SerializedName
import com.kira.kiba.core.model.DifficultyType
import com.kira.kiba.core.model.SongData
import com.kira.kiba.core.utils.SpUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.Reader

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

    /**
     * dxrating 新曲（MAGiCAL 起在线 API 只给 `dsht_…` 稳定谱面 id、暂未分配 internalId）
     * 的合成 id 段。旧转换器遇到「无任何 internalId」的曲直接跳过 → 超前谱面组永远拿不到
     * 最新版本曲（2026-12-18 实测：MAGiCAL 54 首中 51 首因此丢失）。
     * 合成 mainId 落在 3,000,000+，经 [buildVirtualSongs] 再加 [VIRTUAL_ID_BASE] → 5,000,000+，
     * 远离国服 id 空间（≤ 百K）与原有虚拟 id 段，不与既有 id 冲突。
     */
    private const val SYNTHETIC_ID_BASE = 3_000_000
    private const val SYNTHETIC_ID_SPAN = 500_000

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
        // alias key 为 dxrating 的 dsng_… 稳定 id；经 dx[].g 映射到本地 id。
        @SerializedName("al") val aliases: Map<String, List<String>> = emptyMap(),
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
        /**
         * note 分布 [TAP, HOLD, SLIDE, TOUCH, BREAK]。
         * assets 内置快照无此字段（当时精简掉了）→ 空表 = 无分布数据，
         * 构造虚拟曲时退化为「总物量堆 TAP 位」；在线更新的快照带真实分布。
         */
        @SerializedName("nt") val noteDist: List<Int> = emptyList(),
    ) {
        fun servers(): Set<String> =
            if (serverIds.isBlank()) emptySet()
            else serverIds.split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }

    // ---------- tag 细分 ----------

    /**
     * 谱面 tag 细分（归类统一为「超前谱面」，此处仅决定 tag 文案）：
     * - [REMOVED]  下架曲：所有谱面的 serverIds 全空（该地区已无任何服务器提供，
     *   dxrating 表达「削除/下架」的方式）。优先级最高——下架曲不应被误判为日限；
     * - [AHEAD]    超前：标准版本 ≥ 国服进度版本（国服尚未发布的日服新版）；
     * - [OVERSEAS] 非国服：标准版本 < 国服进度，但国际服有 (intl/usa) 而国服无；
     * - [JP_ONLY] 日限：标准版本 < 国服进度，仅日服 (jp) 独占；
     * - [NONE]     正常：国服已上线（或无有效信息）。
     */
    enum class TagKind(val label: String) {
        NONE(""),
        REMOVED("下架曲"),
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

    /** 在线更新快照的本地文件（filesDir 优先于 assets；由 [checkSnapshotUpdate] 写入）。 */
    private fun snapshotFile(context: Context): File = File(context.filesDir, ASSET)

    private suspend fun snapshot(context: Context): Snapshot = withContext(Dispatchers.IO) {
        cache?.let { return@withContext it }
        val loaded = try {
            val file = snapshotFile(context)
            val source: Reader = if (file.exists() && file.length() > 0L) {
                file.reader(Charsets.UTF_8)
            } else {
                context.assets.open(ASSET).reader(Charsets.UTF_8)
            }
            source.use { Gson().fromJson(it, Snapshot::class.java) }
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

    /**
     * 为无 internalId 的 dxrating 新曲分配稳定合成 id：同一稳定 key（dsng 曲 id）恒定，
     * 与已占用 id 冲突时顺延。[used] 由调用方传入并就地登记，保证同批转换内不重号。
     * 暴露为 internal 供单元测试覆盖「MAGiCAL 曲无 internalId 仍可入快照」口径。
     */
    internal fun syntheticSongId(stableKey: String, used: MutableSet<Int>): Int {
        val hash = stableKey.hashCode() and 0x7fff_ffff
        var id = SYNTHETIC_ID_BASE + (hash % SYNTHETIC_ID_SPAN)
        while (id in used) id++
        used += id
        return id
    }

    /**
     * dxdata 曲目的本地 id 集合：优先取全部谱面的真实 internalId；
     * 没有任何 internalId（dxrating 最新曲常见）时回退到 [syntheticSongId]。
     * 纯函数（仅读 JsonObject），供单元测试覆盖 MAGiCAL 无 id 口径。
     */
    internal fun songIdsFromDxData(song: com.google.gson.JsonObject, used: MutableSet<Int>): List<Int> {
        val real = song.getAsJsonArray("sheets").mapNotNull { sh ->
            sh.asJsonObject.get("internalId")
                ?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asInt
        }.distinct()
        if (real.isNotEmpty()) return real
        val key = song.get("id")?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString
            ?: song.get("title")?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString
            ?: ""
        return listOf(syntheticSongId(key, used))
    }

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

    /**
     * 曲目所有谱面的 serverIds 并集（jp/intl/usa/cn）。
     * 空集 = 所有服务器都不再提供 = dxrating 口径的「下架曲」。
     */
    private fun allServers(song: DxSong): Set<String> =
        song.sheets.flatMap { it.servers() }.toSet()

    /**
     * 国服未上线曲的 tag 判定（统一口径，供 [songTagKind] / [buildVirtualSongs] 复用）。
     *
     * 优先级（下架曲最高，避免旧版下架曲被误判为日限）：
     * 1. 所有谱面 serverIds 全空 → [TagKind.REMOVED]（下架曲，地区显示「无任何地区提供」）；
     * 2. 标准版本序号 ≥ 国服进度 → [TagKind.AHEAD]（超前）；
     * 3. 服务器含 intl/usa 且不含 cn → [TagKind.OVERSEAS]（非国服）；
     * 4. 否则 → [TagKind.JP_ONLY]（日限，含无 server 标注但有版本的曲）。
     */
    private fun offlineTagKind(
        song: DxSong,
        verIdx: Int,
        boundary: Int,
    ): TagKind {
        if (allServers(song).isEmpty()) return TagKind.REMOVED
        if (verIdx >= 0 && verIdx >= boundary) return TagKind.AHEAD
        val servers = allServers(song)
        if (servers.any { it == "intl" || it == "usa" } && "cn" !in servers) {
            return TagKind.OVERSEAS
        }
        return TagKind.JP_ONLY
    }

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
     *
     * FiNALE 及之前旧版（[DxSong.old]==1）的隐藏**只针对国服上架曲**——这些曲国服本就是
     * 标准版，无需「对应标准版本」。超前曲（虚拟曲 id ≥ [VIRTUAL_ID_BASE]，国服无此曲）
     * 即使是 FiNALE 及之前的版本，也要正常显示对应标准版本 tag。
     */
    suspend fun standardVersion(context: Context, songId: Int): String? = withContext(Dispatchers.Default) {
        val s = songById(context, songId) ?: return@withContext null
        val isAdvance = songId >= VIRTUAL_ID_BASE
        if (s.old == 1 && !isAdvance) null else s.standardVersion.ifBlank { null }
    }

    /** 某服务器的上线状态。available=true 表示该服至少有一张谱面提供此曲。 */
    data class ServerStatus(val key: String, val label: String, val available: Boolean)

    /**
     * 曲目在 dxrating 四个供游玩服的上线情况（国服 / 美服 / 日服 / 国际服）。
     * 以该曲所有谱面 serverIds 的并集判定：任一谱面含该服即「可游玩」。
     * 虚拟曲按 [toDxMainId] 反查日服曲目；查不到曲目返回空列表（调用方据此隐藏卡组）。
     */
    suspend fun serverStatuses(context: Context, songId: Int): List<ServerStatus> =
        withContext(Dispatchers.Default) {
            val song = songById(context, songId) ?: return@withContext emptyList()
            val servers = allServers(song)
            listOf(
                ServerStatus("cn", "国服", "cn" in servers),
                ServerStatus("usa", "美服", "usa" in servers),
                ServerStatus("jp", "日服", "jp" in servers),
                ServerStatus("intl", "国际服", "intl" in servers),
            )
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

        // 国服无此曲：下架曲优先，其次超前 / 非国服 / 日限（统一口径）
        return@withContext offlineTagKind(song, verIdx, boundary)
    }

    /**
     * 曲目级 tag（用于曲库卡片 / 分组）。
     * 国服已上线曲返回 NONE；否则按 [offlineTagKind] 判定（下架曲 > 超前 > 非国服 > 日限）。
     */
    suspend fun songTagKind(context: Context, song: DxSong, localSongIds: Set<Int>): TagKind =
        withContext(Dispatchers.Default) {
            val snap = snapshot(context)
            val boundary = boundaryIndex(context)
            val verIdx = snap.ver.indexOf(song.standardVersion)
            val online = song.ids.any { it in localSongIds }
            if (online) TagKind.NONE else offlineTagKind(song, verIdx, boundary)
        }

    /** 按本地 id（含虚拟曲）查曲目级 tag。查不到曲目返回 NONE。 */
    suspend fun songTagKindById(context: Context, songId: Int, localSongIds: Set<Int>): TagKind =
        withContext(Dispatchers.Default) {
            val song = songById(context, songId) ?: return@withContext TagKind.NONE
            songTagKind(context, song, localSongIds)
        }

    /**
     * DX Rating 别名映射：dsng 稳定 id → 一组本地曲目 id。
     *
     * 快照 `dx[].g` 是 dsng_…（封面 id，也是 dxrating 别名表的外键），`dx[].ids`
     * 是该曲目的全部本地谱面 id（SD 原样 + DX +10000 + 宴谱等）。别名是曲目级的，
     * 挂到该曲所有本地 id 上，保证从任意谱面进详情页都能看到。
     */
    private suspend fun dxAliasIdsByDsng(context: Context): Map<String, List<Int>> =
        withContext(Dispatchers.Default) {
            snapshot(context).dx.associate { song ->
                song.dxId to song.ids.distinct()
            }
        }

    /**
     * 本地曲目 id → DX Rating 别名列表（三源别名合并用）。
     * dsng 别名经 [dxAliasIdsByDsng] 展开到每个本地 id。
     */
    suspend fun dxAliasesByLocalId(context: Context): Map<Int, List<String>> =
        withContext(Dispatchers.Default) {
            val snap = snapshot(context)
            val dsngToIds = dxAliasIdsByDsng(context)
            val result = HashMap<Int, MutableList<String>>()
            for ((dsng, names) in snap.aliases) {
                val ids = dsngToIds[dsng].orEmpty()
                if (ids.isEmpty()) continue
                for (id in ids) {
                    val list = result.getOrPut(id) { mutableListOf() }
                    for (name in names) if (name !in list) list.add(name)
                }
            }
            result.mapValues { it.value.toList() }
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
            // 统一判定口径（与 songTagKind / chartTagKind 复用 offlineTagKind）：
            // 下架曲（所有谱面 serverIds 全空）> 超前 > 非国服 > 日限。
            // 这里只注入国服缺失曲，故必然走 offlineTagKind 的某个非 NONE 分支。
            val kind = offlineTagKind(song, verIdx, boundary)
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
            // 快照带分布（在线更新版）时写入真实 [TAP,HOLD,SLIDE,TOUCH,BREAK]；
            // assets 旧快照无分布 → 总数放首槽（TAP 位），UI 侧据此只显示总物量。
            val chartsJson = diffs.map { d ->
                val sh = valid[d]!!
                val notes = if (sh.noteDist.size == 5) sh.noteDist
                else listOf(sh.noteTotal, 0, 0, 0, 0)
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

    // ---------- 在线更新（dxrating dxdata → 本地快照） ----------

    /** dxrating dxdata 原始 API（可缓存 JSON 文档，带 ETag，条件请求 304 无更新）。 */
    private const val SNAPSHOT_URL = "https://miruku.dxrating.net/api/v1/dxdata"

    private val snapshotClient by lazy {
        okhttp3.OkHttpClient.Builder()
            .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    /**
     * 检查并应用快照更新（检查与下载一体：ETag 条件请求，304 无更新零成本，200 即新快照）。
     *
     * 成功时：dxdata 原始 JSON → 转换为本地精简快照 → 覆盖 filesDir/kiba_dxdata.json →
     * 清内存缓存。失败静默返回 false（assets 内置快照兜底），绝不阻断调用方流程。
     *
     * 转换口径（与 assets 快照逐字段对齐，虚拟 id 兼容）：
     * - mainId = min(internalId)（有 internalId 的曲）；
     * - **无 internalId 的曲（MAGiCAL 等 dxrating 最新曲只给 dsht_ id）不再跳过**：
     *   按 dsng 曲 id 分配 [SYNTHETIC_ID_BASE] 段稳定合成 id，谱面缺 internalId 时填该合成 id；
     * - 纯宴会场曲（标题为空且无任何谱面）仍跳过；
     * - 「定数 0.0 且无物量」的档位与尾部缺失压缩同 buildVirtualSongs；
     * - 谱面分布（dxdata noteCounts）写入 nt 字段——assets 快照没有，虚拟曲据此显示真实构成；
     * - songs map（locked/dxId/tags 兼容数据）与 cnVer 沿用 assets 内置值（手工维护）。
     */
    suspend fun checkSnapshotUpdate(context: Context): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val builder = okhttp3.Request.Builder().url(SNAPSHOT_URL)
            val etag = SpUtil.getDxSnapshotEtag()
            if (etag.isNotBlank()) builder.header("If-None-Match", etag)
            snapshotClient.newCall(builder.build()).execute().use { response ->
                if (response.code == 304) return@withContext false // 无更新
                if (!response.isSuccessful) return@withContext false
                val body = response.body ?: return@withContext false
                val newEtag = response.header("ETag").orEmpty()
                val json = JsonParser.parseString(body.string()).asJsonObject
                val converted = convertDxDataToSnapshot(context, json)
                snapshotFile(context).writeText(converted, Charsets.UTF_8)
                if (newEtag.isNotBlank()) SpUtil.setDxSnapshotEtag(newEtag)
                clearCache()
                Log.i(TAG, "dxdata snapshot updated: ${(json.get("updatedAt")?.asString ?: "?")}")
                true
            }
        }.onFailure { Log.w(TAG, "checkSnapshotUpdate failed", it) }.getOrDefault(false)
    }

    /**
     * dxdata 原始 JSON → 本地精简快照 JSON。
     * 用 [JsonParser] 流式取值，不为 4.6MB 原始文档建整套 DTO。
     */
    private suspend fun convertDxDataToSnapshot(context: Context, root: JsonObject): String =
        withContext(Dispatchers.Default) {
            val base = snapshot(context) // 沿用 assets/旧快照的 songs map 与 cnVer
            val versions = root.getAsJsonArray("versions")
                .map { it.asJsonObject.get("version").asString }
            val finaleIdx = versions.indexOf("FiNALE")
            val diffIndex = mapOf("basic" to 0, "advanced" to 1, "expert" to 2, "master" to 3, "remaster" to 4)

            // 先收集真实 internalId 全集：合成 id 既避开真实 id，也互避让（哈希碰撞顺延）。
            val usedIds = HashSet<Int>()
            for (el in root.getAsJsonArray("songs")) {
                for (sh in el.asJsonObject.getAsJsonArray("sheets")) {
                    val id = sh.asJsonObject.get("internalId")
                        ?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asInt ?: continue
                    usedIds += id
                }
            }

            val dxSongs = mutableListOf<String>()
            for (el in root.getAsJsonArray("songs")) {
                val s = el.asJsonObject
                val sheetsRaw = s.getAsJsonArray("sheets").map { it.asJsonObject }
                // dxrating 新版曲目（MAGiCAL 等）谱面只有 dsht_… 稳定 id、还没有 internalId。
                // 旧实现整曲跳过 → 超前谱面拿不到最新版曲；这里按 dsng 曲 id 分配合成 id。
                val ids = songIdsFromDxData(s, usedIds)
                val mainId = ids.min()
                val ver = s.get("version")?.takeIf { !it.isJsonNull }?.asString ?: ""
                val verIdx = versions.indexOf(ver)
                val title = s.get("title")?.takeIf { !it.isJsonNull }?.asString ?: ""
                if (title.isBlank()) continue

                val sheetsJson = sheetsRaw.mapNotNull { sh ->
                    val type = sh.get("type")?.takeIf { !it.isJsonNull }?.asString ?: return@mapNotNull null
                    val platform = when (type) {
                        "std" -> 0; "dx" -> 1; else -> 2 // utage / utage2p
                    }
                    val diffName = sh.get("difficulty")?.takeIf { !it.isJsonNull }?.asString ?: ""
                    val diff = diffIndex[diffName] ?: 0
                    val counts = sh.getAsJsonObject("noteCounts")
                    val dist = listOf("tap", "hold", "slide", "touch", "break").map { k ->
                        counts?.get(k)?.takeIf { !it.isJsonNull }?.asInt ?: 0
                    }
                    val total = counts?.get("total")?.takeIf { !it.isJsonNull }?.asInt ?: dist.sum()
                    val servers = sh.getAsJsonArray("serverIds")
                        ?.map { it.asString }?.joinToString(",") ?: ""
                    // 谱面无 internalId（MAGiCAL 新曲）时填所属曲的合成 id，
                    // 保证 buildVirtualSongs / songById 仍能按 id 找到该曲。
                    """{"i":${sh.get("internalId")?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asInt ?: mainId},""" +
                        """"p":$platform,"d":$diff,"l":${gson.toJson(sh.get("level")?.takeIf { !it.isJsonNull }?.asString ?: "")},""" +
                        """"s":${sh.get("internalLevelValue")?.takeIf { !it.isJsonNull }?.asDouble ?: 0.0},""" +
                        """"n":${gson.toJson(sh.get("noteDesigner")?.takeIf { !it.isJsonNull }?.asString ?: "-")},""" +
                        """"t":$total,"r":${gson.toJson(servers)},"nt":$dist}"""
                }
                dxSongs.add(
                    """{"i":$mainId,"t":${gson.toJson(title)},""" +
                        """"a":${gson.toJson(s.get("artist")?.takeIf { !it.isJsonNull }?.asString ?: "")},""" +
                        """"b":${s.get("bpm")?.takeIf { !it.isJsonNull }?.asInt ?: 0},""" +
                        """"m":${gson.toJson(s.get("imageName")?.takeIf { !it.isJsonNull }?.asString ?: "")},""" +
                        """"g":${gson.toJson(s.get("id")?.takeIf { !it.isJsonNull }?.asString ?: "")},""" +
                        """"v":${gson.toJson(ver)},"o":${if (verIdx in 0..finaleIdx) 1 else 0},""" +
                        """"l":${if (s.get("isLocked")?.takeIf { !it.isJsonNull }?.asBoolean == true) 1 else 0},""" +
                        """"ids":$ids,"s":[${sheetsJson.joinToString(",")}]}"""
                )
            }

            // aliases（dxrating 别名表）：[{song_id: dsng_…, name: 别名}] → dsng → [别名]，
            // 供三源别名合并用。在线快照带全量；字段缺失时沿用旧快照（assets 内置已带 al）。
            val aliasesArr = root.getAsJsonArray("aliases")
            val aliasesJson = if (aliasesArr != null) {
                val map = LinkedHashMap<String, MutableList<String>>()
                for (el in aliasesArr) {
                    val o = el.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                    val key = o.get("song_id")?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString
                        ?: continue
                    val name = o.get("name")?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString
                        ?: continue
                    val list = map.getOrPut(key) { mutableListOf() }
                    if (name !in list) list.add(name)
                }
                gson.toJson(map)
            } else gson.toJson(base.aliases)

            // 手写 JSON 组装（快照即存储格式，字段与 assets 版本一致）
            val sb = StringBuilder()
            sb.append("{")
            sb.append("\"v\":").append(gson.toJson(root.get("updatedAt")?.asString ?: "")).append(",")
            sb.append("\"songs\":").append(gson.toJson(base.songs)).append(",")
            sb.append("\"ver\":").append(gson.toJson(versions)).append(",")
            sb.append("\"cnVer\":").append(gson.toJson(base.cnVer)).append(",")
            sb.append("\"dx\":[").append(dxSongs.joinToString(",")).append("]")
            sb.append(",\"al\":").append(aliasesJson)
            sb.append("}")
            sb.toString()
        }
}
