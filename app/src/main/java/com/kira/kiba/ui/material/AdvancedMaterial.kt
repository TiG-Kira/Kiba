// Copyright 2026, Kira contributors
// SPDX-License-Identifier: LicenseRef-MITNC-1.1

package com.kira.kiba.ui.material

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.kira.kiba.core.utils.DeviceTier
import com.kira.kiba.core.utils.SpUtil

/**
 * 真·高级材质总开关（用户在设置页控制；评分不达标时不会提供 true）。
 * 关闭时顶栏 / 弹层回落为原生默认样式（纯色带、普通弹窗）。
 */
val LocalAdvancedMaterialEnabled = staticCompositionLocalOf { false }

/**
 * 当前选用的材质风格。
 *
 * - [MaterialFamily.SOFT]（默认）：miuix-glass 的「柔光玻璃+」，顶栏 / 底栏 / 弹层
 *   直接取景 + 柔化折射，观感克制，列表滚动时最稳；
 * - [MaterialFamily.LIQUID]：Kyant0/AndroidLiquidGlass（Maven 上的 `io.github.kyant0:backdrop`）
 *   的「液态玻璃」——胶囊形体 + 强透镜折射 + 边缘高光 + 色散，控件形体按 demo 重做；
 * - [MaterialFamily.MIX]：混搭——按区域（标题栏和对话框 / 标题栏按钮 / 导航栏）
 *   各自指定两种材质，读数见 [MaterialMix] 与下方三个区域 CompositionLocal。
 */
val LocalMaterialFamily = staticCompositionLocalOf { MaterialFamily.SOFT }

// ══════════ 混搭（MIX）区域材质 ══════════
// 混搭模式下三个「修改点」各自独立选材质；非混搭时三者全部 provide 全局 family。
// 注意 provide 侧（MainActivity）已含「真·高级材质开启」闸门：高级材质关闭时
// 三者全部回落 SOFT（= 未开启时的原生控件路径），消费点无需重复判断。

/** 「标题栏和对话框」区域：顶栏本体 + 对话框 / 底部弹层等弹层控件。 */
val LocalTopBarDialogMaterial = staticCompositionLocalOf { MaterialFamily.SOFT }

/** 「标题栏按钮」区域：顶栏上的操作按钮（液态圆钮 vs 玻璃/裸图标）。 */
val LocalTopBarActionMaterial = staticCompositionLocalOf { MaterialFamily.SOFT }

/**
 * 「导航栏」区域：底部导航栏、迷你条（正在播放状态卡）与导航栏收窄态控件。
 * 迷你条 / 收窄态控件跟随本区域材质（迷你条与导航栏同栈同材质，拆开会出现
 * 半个底栏液态半个柔光的拼缝观感）。
 */
val LocalNavBarMaterial = staticCompositionLocalOf { MaterialFamily.SOFT }

/** 设备性能档位：低档设备自动收敛渲染强度。 */
val LocalDeviceTier = staticCompositionLocalOf { DeviceTier.MID }

/**
 * 材质风格（设置页持久化的枚举名契约，[MaterialFamily.of] 反序列化）。
 *
 * 默认值必须是 SOFT：液态玻璃的透镜 shader 在低端机上开销明显，而且它是**新增**选项，
 * 老用户升级后不该被悄悄换一套观感（用户反馈第 7 条的括号里已明确「默认现在的逻辑」）。
 */
enum class MaterialFamily(val label: String, val summary: String) {
    /** 液态：胶囊形体、强折射 + 色散、边缘高光锐利，接近水滴 / 厚玻璃。 */
    LIQUID(
        label = "液态玻璃",
        summary = "强透镜折射 + 边缘高光 + 色散",
    ),

    /** 柔光：折射收敛、补光更亮、光带更宽，接近磨砂柔光玻璃（默认）。 */
    SOFT(
        label = "柔光玻璃+",
        summary = "柔光取景，滚动最稳",
    ),

    /**
     * 标准：原生 miuix 质感（无取景玻璃）。仅作为混搭「标题栏和对话框」区域的选项——
     * 喜欢高级材质按钮 / 导航栏、但偏爱标准 miuix 顶栏的用户可选它，顶栏回退原生纯渐隐，
     * 而「标题栏按钮」仍按自己的区域材质渲染柔光 / 液态，两者互不牵连。
     *
     * 注意：仅出现在混搭区域选择，不作为全局风格档位（全局风格选择器会过滤掉它）。
     */
    STANDARD(
        label = "标准 miuix",
        summary = "原生质感 · 纯渐隐（无模糊）",
    ),

    /** 混搭：按区域（标题栏和对话框 / 标题栏按钮 / 导航栏）各自指定材质。 */
    MIX(
        label = "混搭",
        summary = "按区域混搭两种材质",
    ),
    ;

    companion object {
        fun of(key: String): MaterialFamily = entries.firstOrNull { it.name == key } ?: SOFT

        /** 读设置页当前选择（容错：未知值回落 SOFT）。 */
        fun current(): MaterialFamily = of(SpUtil.getMaterialFamily())
    }
}

/**
 * 混搭模式（[MaterialFamily.MIX]）下三个区域各自的材质选择。
 * 持久化在 SpUtil 的三个独立 key 里（[SpUtil.getMaterialMix] / [SpUtil.setMaterialMixZone]），
 * 存枚举名与全局 family 同口径（枚举顺序变化不串味）。
 */
data class MaterialMix(
    /** 标题栏和对话框（topbar + dialog 控件）。 */
    val topBarDialog: MaterialFamily,
    /** 标题栏按钮。 */
    val topBarAction: MaterialFamily,
    /** 导航栏（含迷你条 / 收窄态控件）。 */
    val navBar: MaterialFamily,
) {
    /** 新开混搭的默认值：全柔光（= 升级到混搭前的 SOFT 观感，零跳变起点）。 */
    companion object {
        val DEFAULT = MaterialMix(MaterialFamily.SOFT, MaterialFamily.SOFT, MaterialFamily.SOFT)

        /** 读设置页当前混搭配置（容错：未知值逐项回落 SOFT）。 */
        fun current(): MaterialMix = SpUtil.getMaterialMix()
    }
}

/**
 * 顶栏本体是否走「标准 miuix 皮肤」（原生纯色带 + 渐隐，无取景玻璃 / 渐进模糊）。
 *
 * 两种情形算标准：
 * - 真·高级材质关闭（[LocalAdvancedMaterialEnabled] = false）：全局本就是原生观感；
 * - 混搭里「标题栏和对话框」区域选了 [MaterialFamily.STANDARD]：顶栏回退标准皮肤。
 *
 * ⚠️ 只描述**顶栏本体**，不约束「标题栏按钮」——按钮仍按 [LocalTopBarActionMaterial] 各自
 * 渲染柔光 / 液态，标准皮肤下仍是真高级材质（需求明确要求两者解耦）。
 *
 * 全局渐进模糊（顶栏 band / 底栏遮罩 / 搜索带）统一读本函数：标准皮肤时关掉模糊只留渐隐，
 * 与标准 miuix 状态栏的纯渐隐观感匹配。
 */
@Composable
fun standardTopBarSkin(): Boolean =
    !LocalAdvancedMaterialEnabled.current ||
        LocalTopBarDialogMaterial.current == MaterialFamily.STANDARD
