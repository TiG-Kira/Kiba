// Copyright 2026, Kira contributors
// SPDX-License-Identifier: LicenseRef-MITNC-1.0

package com.kira.kiba.ui.material

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.material.GlassColorLayer
import top.yukonga.miuix.kmp.material.GlassMaterial

/**
 * 曲库页「国服主题」配色。
 *
 * 主题色固定取 MaimaiData 动态背景左上装饰的品红 [#FC38A7]，不随动画采样漂移——
 * 保证顶栏白字对比度稳定、主题观感一致（用户 4.3.5 定案）。
 *
 * 着色遵循「换色不换质」：只替换 band / 渐隐 / 按钮底版的**颜色参数**，
 * 玻璃的取景模糊、折射、色散、高光、渐进模糊等材质效果一律保留。
 */
object SongTheme {
    /** 国服主题色：品红（背景左上装饰色）。 */
    val Tint = Color(0xFFFC38A7)

    /** 着色底版用的深色态（叠品红，保证白字可读）。 */
    val TintDeep = Color(0xFFD81E86)

    /**
     * 当前页面是否应用「曲库国服主题」。
     *
     * 由 KibaMainScreen 在顶栏 / 底栏槽按 `KibaTab.Songs && sub == null` 实时计算并 provide：
     * 仅曲库主列表页为 true，其他页面 / 子页恒 false（用户硬约束「只有曲库页如此」）。
     * 顶栏白字、band / 渐隐主题色、按钮底版主题色全部读这个开关。
     */
    val LocalActive = staticCompositionLocalOf { false }

    /**
     * 用户是否打开了「曲库页使用当前国服主题」开关（不受当前页过滤）。
     * SongsScreen 用它决定是否铺动态背景；配合设备评分 75 分门槛一起用。
     */
    val LocalEnabled = staticCompositionLocalOf { false }

    /**
     * 把一份玻璃材质染色成国服主题色，保留全部质感（blurRadius、三层 blend mode）。
     *
     * 真高级材质下 `Modifier.glass` 只认 [GlassMaterial]（按钮的 `fill` 被忽略），
     * 顶栏按钮 / 玻璃导航栏底色要跟随主题色，只能替换材质的三层颜色。这里逐层用
     * 原层的 alpha 与 blend mode，仅把 RGB 换成目标色 —— 模糊 / 折射 / 高光不变。
     *
     * @param base 原始材质（按主题取 puredThinGlass / nav 材质）。
     * @param tint 目标色（曲库主题传 [Tint] 品红）。
     */
    fun tintedGlassMaterial(base: GlassMaterial, tint: Color): GlassMaterial {
        // miuix 的 getter 签名标注为可空，但 puredThinGlass / nav 材质三层恒非空，
        // copy 也要求非空——此处安全断言。
        fun tintLayer(layer: GlassColorLayer): GlassColorLayer =
            GlassColorLayer(tint.copy(alpha = layer.color.alpha), layer.mode)
        return base.copy(
            first = tintLayer(base.first!!),
            second = tintLayer(base.second!!),
            third = tintLayer(base.third!!),
        )
    }
}
