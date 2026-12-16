package com.kira.kiba.core.network

import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 落雪段位查询 API（`{game}/course/list`，公开无需鉴权）。
 *
 * 两个游戏数据结构大体一致，差异：
 * - 舞萌 course_rank（1-23）+ songs（4 首固定曲），damage 字段 perfect/great/good/miss；
 * - 中二无 course_rank，分类即 CLASS 体系（CLASS Ⅰ~∞/SP），damage 字段
 *   justice_critical/justice/attack/miss；曲目 3-4 首，随机段位用 pools（候选组）/level_ranges。
 *
 * **数据驱动**：分类、段位名、曲目全部来自 API，随落雪版本更新自动生效，App 内不写死。
 * 段位徽章素材（仅舞萌）随包预置，见 [com.kira.kiba.ui.common.CourseRankBadge]。
 */
object LxnsCourseApi {

    private const val BASE = "https://maimai.lxns.net/api/v0"

    private val gson = com.google.gson.Gson()
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** 段位曲目（两游戏通用；字段可空 + 默认值，容忍上游增删）。 */
    data class Course(
        val id: Long = 0,
        val name: String = "",
        val category: String = "",
        @SerializedName("course_rank") val courseRank: Int = 0,
        val life: Int = 0,
        val recover: Int = 0,
        val damage: Damage = Damage(),
        val songs: List<CourseSong> = emptyList(),
        @SerializedName("level_ranges") val levelRanges: List<LevelRange> = emptyList(),
        val pools: List<List<CourseSong>> = emptyList(),
    ) {
        /** 伤害扣减：舞萌(miss/good/great/perfect) + 中二(miss/attack/justice/justice_critical)。 */
        data class Damage(
            val perfect: Int = 0,
            val great: Int = 0,
            val good: Int = 0,
            val miss: Int = 0,
            @SerializedName("justice_critical") val justiceCritical: Int = 0,
            val justice: Int = 0,
            val attack: Int = 0,
        ) {
            /** 按游戏取「有值的扣减项」（另一套字段为 0）。 */
            fun entries(chunithm: Boolean): List<Pair<String, Int>> = if (chunithm) {
                listOf(
                    "JUSTICE CRITICAL" to justiceCritical,
                    "JUSTICE" to justice,
                    "ATTACK" to attack,
                    "MISS" to miss,
                ).filter { it.second != 0 }
            } else {
                listOf(
                    "PERFECT" to perfect,
                    "GREAT" to great,
                    "GOOD" to good,
                    "MISS" to miss,
                ).filter { it.second != 0 }
            }
        }
    }

    data class CourseSong(
        val id: Int = 0,
        val title: String = "",
        /** 仅舞萌有：standard / dx；中二曲目无此字段。 */
        val type: String = "",
        val difficulty: Int = 0,
    )

    data class LevelRange(
        @SerializedName("min_level") val minLevel: Double = 0.0,
        @SerializedName("max_level") val maxLevel: Double = 0.0,
        val difficulties: List<Int> = emptyList(),
    )

    private data class CourseList(val courses: List<Course> = emptyList())

    /** 拉取指定游戏段位列表（IO 线程）。 */
    suspend fun fetch(chunithm: Boolean): List<Course> = withContext(Dispatchers.IO) {
        val game = if (chunithm) "chunithm" else "maimai"
        val request = Request.Builder()
            .url("$BASE/$game/course/list")
            .header("Accept", "application/json")
            .build()
        val text = client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("段位数据获取失败（HTTP ${resp.code}）")
            }
            resp.body?.string().orEmpty()
        }
        gson.fromJson(text, CourseList::class.java)?.courses.orEmpty()
    }
}
