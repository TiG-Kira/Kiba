package com.kira.kiba.core.model

import com.kira.kiba.core.network.LxnsCourseApi
import kotlin.math.roundToInt

/**
 * 段位「通过率预估」纯计算逻辑（数据驱动，判定名/伤害值全部来自 API，不写死）。
 *
 * ── 玩法机制（按用户口径）─────────────────────────────────────────
 * 段位模式**没有歌曲附加条件**，只是一条贯穿整个歌单的**血条**：
 * - 初始血量 [LxnsCourseApi.Course.life]；
 * - 每个判定**实时扣血**（不是打完才结算）：扣血量取自
 *   [LxnsCourseApi.Course.damage]（如舞萌 miss=-5、good=-2；中二 miss=-1…）；
 * - **回血发生在「下一首刚开始时」**（不是曲末）：回复量取自
 *   [LxnsCourseApi.Course.recover]，满血不回、clamp 到 life 上限，绝不溢出；
 *   第一首开始前不回；最后一首打完后也不再回血；
 * - 血量在任意时刻归零即认定失败；**真段位即使歌曲未结束也会被强制结束游戏**。
 *
 * 因为输入粒度是「每首曲的各判定数量」，无法还原曲内判定先后顺序，这里按
 * 「先扣光本曲所有判定的血、再回本曲血」的离散近似——对本曲是否中途归零的判断是
 * 保守的（若本曲累计扣血 >= 进曲血量，则视为在本曲中途被强制结束）。
 *
 * ── 通过率口径（用户原话）────────────────────────────────────────────
 * - 通过：给「预估通过百分比」+「通过后剩余血量」；
 * - 未通过：百分比与剩余血量均为 0，真段位指出「第几首被强制结束游戏」；
 * - 剩余血量越低，通过率越低（血量占比作主线，线性映射，最低 0%）；
 * - 【补充】在血量主线之外，叠加一组**可解释的心理学/行为科学调整项**
 *   （见 [PsychFactor]），综合成一个「通关概率」。
 *
 * ⚠️ 心理学部分是基于具名理论的**启发式娱乐估计**，不是精确预测，也不构成任何
 * 心理测量/诊断；理论各有适用边界与争议，UI 必须如实标注「仅供参考」。
 */
object CoursePassEstimator {

    /** 一个会扣血的判定项：展示名 + 单次扣血量（正数表示扣多少血）。 */
    data class Judge(val label: String, val damage: Int)

    /** 单首曲的实时血量轨迹（UI 逐曲回显）。 */
    data class SongTrace(
        val songTitle: String,
        val damage: Int,          // 本曲判定的总扣血
        val recoverAtStart: Int,  // 本曲开始时回的血（第 1 首为 0）
        val hpBefore: Int,        // 本曲开始、回血后的血量
        val hpAfter: Int,         // 本曲扣血后血量（曲末不回血）；失败为 0
        val failedHere: Boolean,  // 是否在本曲中途归零
    )

    /**
     * 一条心理/行为科学调整项。
     *
     * @param key 稳定标识（用于 UI 去重/展开）
     * @param title 中文名
     * @param delta 对通过率的百分点调整（可正可负）
     * @param theory 依据的具名理论/概念（诚实标注边界）
     */
    data class PsychFactor(
        val key: String,
        val title: String,
        val delta: Int,
        val theory: String,
    )

    data class Result(
        val passed: Boolean,
        /** 综合通关概率（血量主线 + 心理调整后，0-100）。 */
        val passPercent: Int,
        /** 纯血量占比（未叠加心理），用于对照显示。 */
        val hpPercent: Int,
        /** 通过后剩余血量；未通过为 0。 */
        val remainingHp: Int,
        /** 0 = 通过；>0 = 在第 N 首中途归零（真段位被强制结束）。 */
        val failedAtSong: Int,
        val traces: List<SongTrace>,
        /** 心理/行为科学调整明细（可为空）。 */
        val factors: List<PsychFactor>,
    )

    /**
     * 需要用户输入的扣血判定项（按 API 顺序，过滤扣血为 0 的项）。
     * 舞萌：GREAT / GOOD / MISS（PERFECT 不扣血被过滤）；
     * 中二：JUSTICE / ATTACK / MISS（JUSTICE CRITICAL 不扣血被过滤）。
     */
    fun judges(course: LxnsCourseApi.Course, chunithm: Boolean): List<Judge> =
        course.damage.entries(chunithm)
            .filter { it.second > 0 }
            .map { (label, dmg) -> Judge(label, dmg) }

    /**
     * @param counts counts[i][j] = 第 i 首曲、第 j 个判定项的出现次数。
     * @param psychEnabled 是否叠加心理学调整项（用户可关闭，只看血量主线）。
     */
    fun estimate(
        course: LxnsCourseApi.Course,
        chunithm: Boolean,
        counts: List<List<Int>>,
        psychEnabled: Boolean = true,
    ): Result {
        val judges = judges(course, chunithm)
        val life = course.life
        val recover = course.recover
        var hp = life
        var failedAt = 0
        val traces = mutableListOf<SongTrace>()

        course.songs.forEachIndexed { i, song ->
            if (failedAt > 0) return@forEachIndexed
            // 回血在「下一首刚开始」时发生（第 1 首不回）；满血不回、不溢出 life 上限。
            val recoveredAtStart = if (i > 0 && life > 0 && hp < life) {
                minOf(recover, life - hp)
            } else 0
            hp += recoveredAtStart

            val hpBefore = hp
            var dmg = 0
            judges.forEachIndexed { j, judge ->
                val count = counts.getOrNull(i)?.getOrNull(j)?.coerceAtLeast(0) ?: 0
                dmg += count * judge.damage
            }
            hp -= dmg
            if (hp <= 0) {
                hp = 0
                failedAt = i + 1
                traces.add(SongTrace(song.title, dmg, recoveredAtStart, hpBefore, 0, failedHere = true))
                return@forEachIndexed
            }
            // 曲末不回血：hp 保持扣血后的值，回血留到下一首开头。
            traces.add(SongTrace(song.title, dmg, recoveredAtStart, hpBefore, hp, failedHere = false))
        }

        val passed = failedAt == 0
        val hpPct = if (!passed || life <= 0) 0 else {
            ((hp.toFloat() / life) * 100f).roundToInt().coerceIn(0, 100)
        }

        // 「零容错段位」识别（数据驱动，不写死 rank）：一次 MISS 的扣血 >= 总血量，
        // 即一个 Miss 直接归零——里皆传（life=10 / recover=0 / miss=−10）即为典型。
        val missDamage = course.damage.miss
        val zeroTolerance = life > 0 && missDamage >= life && course.recover == 0

        val factors = if (passed && psychEnabled) {
            psychFactors(
                hpRatio = if (life > 0) hp.toFloat() / life else 0f,
                songDamage = traces.map { it.damage },
                judgeCount = judges.size,
                zeroTolerance = zeroTolerance,
            )
        } else emptyList()

        val finalPct = if (!passed) 0 else {
            (hpPct + factors.sumOf { it.delta }).coerceIn(0, 100)
        }

        return Result(
            passed = passed,
            passPercent = finalPct,
            hpPercent = hpPct,
            remainingHp = if (passed) hp else 0,
            failedAtSong = failedAt,
            traces = traces,
            factors = factors,
        )
    }

    /**
     * 心理/行为科学调整项（启发式，幅度刻意保守，每项 ±2~6 个百分点）。
     *
     * 说明：这些理论来自认知/社会/运动心理学，原本描述的是**人的一般倾向**，
     * 不能据个别输入做心理测量；这里只把它们当作「打歌状态」的通俗类比，
     * 目的是让通过率不只由血量决定、又保持可解释。每项都标注了理论来源与局限。
     */
    private fun psychFactors(
        hpRatio: Float,
        songDamage: List<Int>,
        judgeCount: Int,
        zeroTolerance: Boolean,
    ): List<PsychFactor> {
        val out = mutableListOf<PsychFactor>()

        // ⓪ 零容错段位（里皆传型：一次 Miss 即死、无回血）专属心理口径。
        //    这类段位「通过」等价于全程零 Miss，血量必然满，通用的低血/满血项不适用。
        //    心理学上更贴近「表现焦虑 / 完美主义压力下对精细动作的过度监控」：
        //    越怕出错越容易出错（与 choking 同源，但对象是"零失误"而非"保血"）。
        if (zeroTolerance) {
            out.add(
                PsychFactor("zero_tol", "零容错·表现焦虑", -3,
                    "零容错段位一个 Miss 即失败；表现焦虑/完美主义压力下，对精细操作的过度监控反而增加失误风险（Choking 的零失误变体，仅供参考）")
            )
            return out
        }

        // ① 压力窒息（Choking under pressure / Baumeister 1984）：
        //    高自我意识/高压下，自动化动作被有意识监控打断，表现下滑。
        //    血量越低 → 越怕死 → 越容易「手抖连锁失误」，故降通过率。
        when {
            hpRatio <= 0.10f -> out.add(
                PsychFactor("pressure", "高压窒息", -6,
                    "Choking under pressure（Baumeister）：血量见底时的紧张会打断自动化操作，连锁失误风险升高")
            )
            hpRatio <= 0.30f -> out.add(
                PsychFactor("pressure", "压力升高", -3,
                    "Choking under pressure：安全血线偏低，心理负荷上升，发挥易打折")
            )
        }

        // ② 损失厌恶 / 前景理论（Kahneman & Tversky）：
        //    越接近「即将失去已有成果」越保守/越易崩；与①同向但视角不同，
        //    只在极低血时叠加，幅度更小，避免双重扣分过度。
        if (hpRatio <= 0.15f) {
            out.add(
                PsychFactor("loss", "损失厌恶", -2,
                    "前景理论·损失厌恶：接近失败时对「掉血」的心理放大，容易越打越慌")
            )
        }

        // ③ 表现一致性 / 发挥稳定度（运动心理学的 consistency 维度）：
        //    各曲扣血波动越大（方差/均值），说明发挥越不稳；稳定是可靠通过的正向信号。
        if (songDamage.size >= 2) {
            val mean = songDamage.average()
            if (mean > 0.0) {
                val variance = songDamage.sumOf { (it - mean) * (it - mean) } / songDamage.size
                val cv = kotlin.math.sqrt(variance) / mean // 变异系数
                when {
                    cv >= 0.70 -> out.add(
                        PsychFactor("consistency", "发挥起伏大", -4,
                            "表现一致性（consistency）：各曲失误分布波动大，成功率不稳")
                    )
                    cv <= 0.20 -> out.add(
                        PsychFactor("consistency", "发挥稳定", +3,
                            "表现一致性：各曲失误分布均衡，状态稳定是可靠通过的正面信号")
                    )
                }
            }
        }

        // ④ Yerkes–Dodson 倒 U 曲线：唤醒过低（过度放松/尾血冒进）或过高都不利，
        //    中等唤醒最佳。这里用「血量过高且判定项全零失误」近似「过度放松」——
        //    实际是纯血量已 100%，给一个极小的负向提醒，避免虚高。
        if (hpRatio >= 0.999f && judgeCount in 1..3) {
            out.add(
                PsychFactor("arousal", "满血松懈", -1,
                    "Yerkes–Dodson 倒 U：过度放松时唤醒不足，长歌单后段反而易掉以轻心")
            )
        }

        return out
    }
}
