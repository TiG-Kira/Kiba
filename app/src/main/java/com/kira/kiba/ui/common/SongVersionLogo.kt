package com.kira.kiba.ui.common

import androidx.annotation.DrawableRes
import com.kira.kiba.R
import com.kira.kiba.core.data.DxRatingInfo
import java.util.Locale

/**
 * 曲目详情页「版本框」贴图映射。
 *
 * 两套素材互不混用：
 * - **国服版本**（曲库 `from`，年度命名「舞萌DX 2024」/ 老街机「maimai GreeN」）
 *   → maimaidata 的国服版本 logo（`ver_cn_*`）；
 * - **对应标准版本**（dxrating `standardVersion`，日服副标题命名「UNiVERSE」）
 *   → dxrating.net `version-title` logo（`ver_std_*`）；
 * - **超前**曲统一用 maimaidata 的 NEW 徽章（Compose 绘制，见 [NewBadge]）。
 *
 * 映射纯查表 + 归一名匹配，未知版本返回 0（调用方据此隐藏 logo，不影响文字展示）。
 */
object SongVersionLogo {

    /**
     * 国服版本名（from）→ maimaidata 国服 logo。
     * 归一名保留中文与假名、仅去空格/符号并转小写。
     */
    @DrawableRes
    fun cnVersion(from: String?): Int {
        if (from.isNullOrBlank()) return 0
        val n = normalize(from)
        if (n.contains("超前")) return 0
        // 年度版：舞萌DX 2021…2027
        for (year in 2027 downTo 2021) {
            if (n.contains(year.toString())) return when (year) {
                2021 -> R.drawable.ver_cn_2021
                2022 -> R.drawable.ver_cn_2022
                2023 -> R.drawable.ver_cn_2023
                2024 -> R.drawable.ver_cn_2024
                2025 -> R.drawable.ver_cn_2025
                2026 -> R.drawable.ver_cn_2026
                2027 -> R.drawable.ver_cn_2027
                else -> 0
            }
        }
        // 舞萌DX 初代（无年份）
        if (n.contains("舞萌dx") || n == "maimaidx" || n == "dx") return R.drawable.ver_cn_dx
        // 老街机世代：plus 优先于本体
        return when {
            n.contains("finale") -> R.drawable.ver_cn_maimai_finale
            n.contains("milkplus") -> R.drawable.ver_cn_maimai_milk_plus
            n.contains("milk") -> R.drawable.ver_cn_maimai_milk
            n.contains("murasakiplus") -> R.drawable.ver_cn_maimai_murasaki_plus
            n.contains("murasaki") -> R.drawable.ver_cn_maimai_murasaki
            n.contains("pinkplus") -> R.drawable.ver_cn_maimai_pink_plus
            n.contains("pink") -> R.drawable.ver_cn_maimai_pink
            n.contains("orangeplus") -> R.drawable.ver_cn_maimai_orange_plus
            n.contains("orange") -> R.drawable.ver_cn_maimai_orange
            n.contains("greenplus") -> R.drawable.ver_cn_maimai_green_plus
            n.contains("green") -> R.drawable.ver_cn_maimai_green
            n.contains("maimaiplus") -> R.drawable.ver_cn_maimai_plus
            n == "maimai" -> R.drawable.ver_cn_maimai
            else -> 0
        }
    }

    /**
     * 对应标准版本名（dxrating standardVersion）→ dxrating version-title logo。
     * normalize 保留假名，`maimaiでらっくす`（DX 初代）与老版 `maimai` 不冲突。
     * FiNALE 及以前老版本：这些在架曲本就不显示对应标准版本框，返回 0。
     */
    @DrawableRes
    fun standardVersion(version: String?): Int {
        if (version.isNullOrBlank()) return 0
        return when (normalize(version)) {
            "maimaiでらっくす" -> R.drawable.ver_std_maimaidx
            "maimaiでらっくすplus" -> R.drawable.ver_std_maimaidx_plus
            "splash" -> R.drawable.ver_std_splash
            "splashplus" -> R.drawable.ver_std_splash_plus
            "universe" -> R.drawable.ver_std_universe
            "universeplus" -> R.drawable.ver_std_universe_plus
            "festival" -> R.drawable.ver_std_festival
            "festivalplus" -> R.drawable.ver_std_festival_plus
            "buddies" -> R.drawable.ver_std_buddies
            "buddiesplus" -> R.drawable.ver_std_buddies_plus
            "prism" -> R.drawable.ver_std_prism
            "prismplus" -> R.drawable.ver_std_prism_plus
            "circle" -> R.drawable.ver_std_circle
            "circleplus" -> R.drawable.ver_std_circle_plus
            "magical" -> R.drawable.ver_std_magical
            else -> 0
        }
    }

    /**
     * 是否使用超前 NEW 徽章：tag=AHEAD，或曲目来源本身标记为「超前谱面」（虚拟曲）。
     * 虚拟曲 `from` 写死为「超前谱面」，但 tag 可能是 REMOVED / OVERSEAS / JP_ONLY / NONE，
     * 统一按超前归类（版本框显示「超前」+ NEW 徽章），避免「有的显示超前、有的显示超前谱面」。
     */
    fun isAdvance(from: String?, tag: DxRatingInfo.TagKind): Boolean =
        tag == DxRatingInfo.TagKind.AHEAD || !from.isNullOrBlank() && normalize(from).contains("超前")

    /** 是否超前曲：显示为 NEW 徽章而非版本 logo。 */
    fun isNew(tag: DxRatingInfo.TagKind): Boolean = tag == DxRatingInfo.TagKind.AHEAD

    /** 归一：转小写、去空格与标点，保留中/日文字与数字。 */
    private fun normalize(s: String): String =
        s.lowercase(Locale.ROOT).replace(Regex("[\\s　·・_\\-—+()（）/\\\\.,]"), "")
}
