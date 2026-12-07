package com.kira.kiba.core.model

import java.time.LocalDate

/**
 * 版本上线门控 —— **未上线版本统一屏蔽**的独立功能模块。
 *
 * 舞萌（以及未来中二节奏如有需要）新版本在官方正式运营日前，曲库里可能已经
 * 提前混入新版本数据（数据源先行 / 提前建库），此时所有「展示版本」的地方
 * （曲目页按版本分组、名牌进度、进度统计、成绩查询版本筛选……）都不应该把
 * 未上线版本露出来。本对象提供唯一的判定入口 [isVersionVisible]，各展示处
 * 只需在生成分组 / 列表 / 筛选项时过一道闸即可。
 *
 * ## 复用方式（新版本上线前）
 *
 * 往 [HIDDEN_UNTIL] 表末尾**追加一行**即可，格式为「版本名小写 → 正式运营日」：
 *
 * ```
 * "舞萌dx 2028" to LocalDate.of(2027, 12, 15),
 * ```
 *
 * - 版本名与 [SongVersionOrder.normalize] 同一口径（trim + 小写），大小写随意；
 * - 运营日**当天起**即视为已上线（`!today.isBefore(until)`）；
 * - 已过期的条目永远可见，**可以不删**——留着反而是新版本复用此表的先例；
 * - 各展示处（SongGroups / PlateProgress / MaimaiStats / ScoreQueryScreen…）
 *   已统一接入本闸，新增屏蔽条目无需再改任何调用方代码。
 *
 * ## 为什么独立成模块而不塞进 SongVersionOrder
 *
 * 排序（版本时间轴）与可见性（上线节奏）是两件正交的事：排序表按「旧 → 新」
 * 永久追加；屏蔽表只在版本上线前的窗口期生效，且口径是「日期」而非「序号」。
 * 拆开后两者各自只增不改，互不牵连。
 */
object VersionReleaseGate {

    /**
     * 未上线版本屏蔽表（键 = 版本名小写，值 = 正式运营日）。
     *
     * 新版本上线前在此追加一行即可；运营日过后该行自然失效（永远可见）。
     */
    private val HIDDEN_UNTIL: Map<String, LocalDate> = mapOf(
        // 舞萌DX 2027：2026-12-16 正式运营，此前不显示
        "舞萌dx 2027" to LocalDate.of(2026, 12, 16),
    )

    /**
     * 版本当前是否允许展示。
     *
     * @param version 版本名（原始大小写均可，内部统一归一化）
     * @param today 今天的日期（默认系统日期；测试可注入固定日期）
     */
    fun isVersionVisible(version: String, today: LocalDate = LocalDate.now()): Boolean {
        val until = HIDDEN_UNTIL[version.trim().lowercase()] ?: return true
        return !today.isBefore(until)
    }
}
