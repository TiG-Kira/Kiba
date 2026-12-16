package com.kira.kiba.core.model

/**
 * 舞萌段位编码统一口径。
 *
 * 两套上游编码不同，必须归一到同一套「落雪 rank」（1-23），才能共用同一批徽章素材：
 * - **落雪** `course_rank`（`course/list` 与玩家 API 都用这套）：
 *   1-10=初段~十段，11=真传，12-21=真初段~真十段，22=真皆传，23=里皆传；
 * - **水鱼** `additional_rating`（查分器 `/player/profile`）：
 *   0=初学者，1-10=初段~十段，11-20=真初段~真十段，21=真皆传，22=里皆传
 *   （水鱼没有「真传」这一档，直接跳过了落雪 rank 11）。
 *
 * 素材：`assets/course/rank_{rank}.webp`（与落雪 courses 页面同源，380×160）。
 */
object CourseRank {

    /** 落雪 rank → 中文段位名。 */
    fun name(rank: Int): String = when (rank) {
        1 -> "初段"
        2 -> "二段"
        3 -> "三段"
        4 -> "四段"
        5 -> "五段"
        6 -> "六段"
        7 -> "七段"
        8 -> "八段"
        9 -> "九段"
        10 -> "十段"
        11 -> "真传"
        12 -> "真初段"
        13 -> "真二段"
        14 -> "真三段"
        15 -> "真四段"
        16 -> "真五段"
        17 -> "真六段"
        18 -> "真七段"
        19 -> "真八段"
        20 -> "真九段"
        21 -> "真十段"
        22 -> "真皆传"
        23 -> "里皆传"
        else -> ""
    }

    /** 落雪 rank 是否在有效素材范围内（1-23）。 */
    fun isValid(rank: Int): Boolean = rank in 1..23

    /** 落雪 rank 是否属于「真段位认定」大类（含真传）。 */
    fun isShin(rank: Int): Boolean = rank in 11..23

    /** 落雪 rank → 素材文件名（本地预置，离线兜底用）。 */
    fun asset(rank: Int): String = "course/rank_$rank.webp"

    /**
     * 落雪 rank → 在线徽章素材 URL。
     * 段位页面随版本更新，素材走在线可保证新增段位 / 换素材无需改 App。
     */
    fun badgeUrl(rank: Int): String =
        "https://maimai.lxns.net/assets/maimai/course_rank/$rank.webp"

    /**
     * 水鱼 `additional_rating` → 落雪统一 rank。
     * 返回 0 表示「初学者 / 无段位」，不显示徽章。
     */
    fun fromWaterfish(additionalRating: Int): Int = when {
        additionalRating <= 0 -> 0                    // 初学者
        additionalRating <= 10 -> additionalRating    // 初段~十段 → 1-10
        additionalRating <= 20 -> additionalRating + 1 // 真初段~真十段 → 12-21
        else -> additionalRating + 1                  // 21→22 真皆传, 22→23 里皆传
    }
}
