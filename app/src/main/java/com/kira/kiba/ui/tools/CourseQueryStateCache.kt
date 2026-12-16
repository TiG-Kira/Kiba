package com.kira.kiba.ui.tools

import com.kira.kiba.core.network.LxnsCourseApi

/**
 * 段位查询页的进程级状态缓存。
 *
 * 导航层虽用 SaveableStateProvider 包裹页面，但 CourseQueryScreen 的列表状态是普通
 * remember（且 data class DTO 不便 rememberSaveable）。从曲目详情页返回时页面被
 * 重新组合，选择状态会丢——用户会看到「回到段位页被重置」。这里把关键状态提升到
 * object，重建时直接读回，与 Best50/PlateQuery 的 StateCache 同一模式。
 *
 * 注意：不缓存 courses 数据本身（体积大且 API 很快），只缓存用户可见的选择与输入；
 * 数据在进页时重新拉取，选中项按 id 复核即可。
 */
object CourseQueryStateCache {
    /** 缓存属于哪个游戏（切游戏时清空重来）。 */
    var lastChunithm: Boolean? = null

    /** 当前大类 tab（落雪 category 原文；空 = 尚未选，加载后取第一个）。 */
    var tab: String = ""

    /** 当前选中的段位 course id；null = 未选。 */
    var selectedId: Long? = null

    /** 通过率工具展开状态。 */
    var passToolExpanded: Boolean = false

    /** 是否叠加心理学调整项（用户可关掉只看血量主线）。 */
    var psychEnabled: Boolean = true

    /**
     * 通过率工具输入：courseId -> 每首曲的每个判定项数量。
     * 外层 list 按下标对齐 course.songs，内层对齐 CoursePassEstimator.judges 顺序。
     */
    var passInputs: MutableMap<Long, MutableList<MutableList<Int>>> = mutableMapOf()

    /** 取某 course 的输入（不存在则按歌曲数初始化为空，返回可变引用）。 */
    fun inputsFor(course: LxnsCourseApi.Course, judgeCount: Int): MutableList<MutableList<Int>> =
        passInputs.getOrPut(course.id) {
            MutableList(course.songs.size) { MutableList(judgeCount) { 0 } }
        }.also { stored ->
            // 曲目数/判定项数变化时补齐，避免角标越界（落雪版本更新曲目会变）
            while (stored.size < course.songs.size) {
                stored.add(MutableList(judgeCount) { 0 })
            }
            stored.forEach { row ->
                while (row.size < judgeCount) row.add(0)
            }
        }

    /** 切游戏或主动重置时清空全部选择/输入。 */
    fun reset() {
        tab = ""
        selectedId = null
        passToolExpanded = false
        psychEnabled = true
        passInputs.clear()
    }
}
