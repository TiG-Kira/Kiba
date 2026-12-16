package com.kira.kiba.core.model

import java.time.LocalDate

/**
 * Best 50 版本口径调整公告 —— 「内部等待激活」配置驱动。
 *
 * 公告不再写死在 Best50Screen 里，而是由本对象的一处 [CURRENT] 配置驱动：
 * 未来新版本（如舞萌DX 2028）需要再次提示时，只需把 [CURRENT] 换成新版本配置
 * （版本名 + 更新日期），公告会自动重新触发，无需改任何 UI 代码。
 * 关闭记录按「版本 + 阶段」存键（见 [dismissKey]），换版本自然不再命中旧关闭记录。
 *
 * ## 生命周期
 * - 更新日期**前** → 阶段 [PHASE_BEFORE]「即将更新」；
 * - 更新日期**当天起** → 阶段 [PHASE_AFTER]「已更新」；
 * - 更新日期**一个月后** → [isActive] 返回 false，公告自动消除
 *   （无论用户是否点过「知道了」，都彻底不再显示）。
 *
 * 当前配置 = 舞萌DX 2027 / 2026-12-16，即本版仍显示 2027 公告，
 * 2027-01-16 起自动消失。
 */
object Best50Notice {

    const val PHASE_BEFORE = 1
    const val PHASE_AFTER = 2

    data class Config(
        val version: String,
        val updateDate: LocalDate,
    )

    /** 当前激活的公告配置。未来版本更新时改这一处即可再次触发。 */
    private val CURRENT = Config(
        version = "舞萌DX 2027",
        updateDate = LocalDate.of(2026, 12, 16),
    )

    /** 公告是否仍在展示窗口内：更新日期起一个月内。一个月后自动消除。 */
    fun isActive(today: LocalDate = LocalDate.now()): Boolean =
        today.isBefore(CURRENT.updateDate.plusMonths(1))

    /** 当前阶段：更新日期前 = 即将更新(1)，当天起 = 已更新(2)。 */
    fun phase(today: LocalDate = LocalDate.now()): Int =
        if (today.isBefore(CURRENT.updateDate)) PHASE_BEFORE else PHASE_AFTER

    /** 关闭记录的唯一键（版本 + 阶段），保证未来换版本能再次触发公告。 */
    fun dismissKey(phase: Int): String = "${CURRENT.version}#$phase"

    /** 公告标题。 */
    fun title(phase: Int): String = when (phase) {
        PHASE_AFTER -> "Best 15 口径已调整"
        else -> "Best 15 口径即将调整"
    }

    /**
     * 公告正文（按阶段套用运营给的两段模板）。
     * - 即将更新：`<版本>即将更新，在<更新日期>后，Best 50 将会有所变动，包括 Best 15 的计算范围、歌曲定数等，您的总 DX Rating 将会在新版本可能有所波动。`
     * - 已更新：`<版本>已于<更新日期>更新，Best 50 相对于旧版本已有所变动，包括 Best 15 的计算范围、歌曲定数等，您的总 DX Rating 将会在新版本可能有所波动。`
     */
    fun body(phase: Int): String {
        val v = CURRENT.version
        val d = CURRENT.updateDate.toString()
        return when (phase) {
            PHASE_AFTER ->
                "${v}已于${d}更新，Best 50 相对于旧版本已有所变动，" +
                    "包括 Best 15 的计算范围、歌曲定数等，您的总 DX Rating 将会在新版本可能有所波动。"
            else ->
                "${v}即将更新，在${d}后，Best 50 将会有所变动，" +
                    "包括 Best 15 的计算范围、歌曲定数等，您的总 DX Rating 将会在新版本可能有所波动。"
        }
    }
}
