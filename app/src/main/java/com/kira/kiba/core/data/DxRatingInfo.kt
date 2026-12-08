package com.kira.kiba.core.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.kira.kiba.core.model.DifficultyType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * dxrating.net 谱面附加信息（本地快照）。
 *
 * 数据源：https://miruku.dxrating.net/api/v1/dxdata （REST API v1，免鉴权、可商用，
 * 数据来自 DXRating）。生成时把 4.5MB 的全量目录精简为 ~170KB 的 assets 快照：
 * - 每首歌的「需解锁」(isLocked)；
 * - 每个谱面（按本地 songId = internalId + 难度）的**配置 tag**（错位 / 散打 / 绝赞段…），
 *   对应 dxrating 的 tagGroups「配置 / 难度 / 评价」三组，这里全部收录；
 * - dxrating 稳定 song id（dsng_…）用于拼 canonical 谱面页 URL。
 *
 * ## songId 口径（与本体 MaimaiLxnsSync 完全一致）
 * 本地 songId = dxrating sheet.internalId：SD 谱原样、DX 谱 = SD + 10000、宴谱 ≥100000 原样。
 *
 * ## 失败兜底
 * assets 读取 / 解析失败一律返回空结果，绝不阻断详情页渲染。
 */
object DxRatingInfo {

    private const val ASSET = "kiba_dxdata.json"
    private var cache: Snapshot? = null

    /** 难度序号 → dxrating 难度键（小写）。 */
    private val DIFF_KEYS = listOf(
        "basic", "advanced", "expert", "master", "remaster",
    )

    data class Snapshot(
        @SerializedName("v") val version: String = "",
        @SerializedName("songs") val songs: Map<String, SongEntry> = emptyMap(),
    )

    data class SongEntry(
        /** 1 = 需解锁。 */
        @SerializedName("l") val locked: Int = 0,
        /** dxrating 稳定 song id（dsng_…）。 */
        @SerializedName("g") val dxId: String = "",
        /** 难度键 → 配置 tag 中文名列表。 */
        @SerializedName("t") val tags: Map<String, List<String>> = emptyMap(),
    )

    /** 谱面附加信息（供 UI 一次性取用）。 */
    data class ChartInfo(
        val isLocked: Boolean,
        val tags: List<String>,
        val chartUrl: String?,
    )

    /** 懒加载 assets 快照（IO 线程）。 */
    private suspend fun snapshot(context: Context): Snapshot = withContext(Dispatchers.IO) {
        cache?.let { return@withContext it }
        val loaded = try {
            context.assets.open(ASSET).use { input ->
                Gson().fromJson(input.reader(Charsets.UTF_8), Snapshot::class.java)
            }
        } catch (e: IOException) {
            null
        } catch (e: Exception) {
            null
        }
        val result = loaded ?: Snapshot()
        cache = result
        result
    }

    /**
     * 取某谱面的 dxrating 附加信息。
     *
     * @param songId 本地曲目 id（= dxrating internalId）
     * @param difficulty 难度类型；UTAGE/UNKNOWN 无对应 dxrating 谱面
     */
    suspend fun chartInfo(context: Context, songId: Int, difficulty: DifficultyType): ChartInfo =
        withContext(Dispatchers.Default) {
            val snap = snapshot(context)
            val entry = snap.songs[songId.toString()] ?: return@withContext ChartInfo(false, emptyList(), null)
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

    /** 该歌曲是否需解锁（song 级）。任何异常一律兜底为 false，绝不向上抛。 */
    suspend fun isLocked(context: Context, songId: Int): Boolean = withContext(Dispatchers.Default) {
        runCatching { snapshot(context).songs[songId.toString()]?.locked == 1 }
            .getOrDefault(false)
    }

    /** 本地 songId → dxrating chart type：DX 谱（≥10000 且 <100000）为 dx，其余 std。 */
    private fun typeOf(songId: Int): String =
        if (songId in 10000 until 100000) "dx" else "std"
}
