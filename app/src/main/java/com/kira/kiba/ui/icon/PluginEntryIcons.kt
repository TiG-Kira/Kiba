package com.kira.kiba.ui.icon

import androidx.compose.ui.graphics.vector.ImageVector
import com.kira.kiba.core.host.AppExtensions.ExtEntryIcons
import com.kira.kiba.ui.common.KibaIconTint
import top.yukonga.miuix.kmp.icon.MiuixIcons

/**
 * 插件入口图标库（宿主侧唯一权威）：把插件申请的 [ExtEntryIcons] key 映射到
 * 真实 [ImageVector] + 语义色 [KibaIconTint]。
 *
 * 铁律：
 * - 图标资源只在宿主这边持有；插件 dex 只传字符串 key，绝不携带/引用任何图标对象
 *   （跨 dex 引用 ImageVector 会把 miuix 图标实现拖进插件契约面，R8 一收缩就崩）。
 * - 任何未登记 / 空 key（含旧版插件压根没有 iconKey 字段的情况）一律回退
 *   [DEFAULT_ICON] / [DEFAULT_TINT]——保证「旧插件不适配也有一个像样的默认图标」。
 * - 新增 key 只在这里加 when 分支即可；core-host 的常量是 `const val`，编译期内联，
 *   新插件用新 key 打在旧宿主上会落到默认分支，不会 NoSuchFieldError。
 */
object PluginEntryIcons {

    /** 旧插件 / 未申请图标时的默认插件图标：中性紫色「图层」，语义 = 模块化扩展。 */
    private val DEFAULT_ICON: ImageVector get() = MiuixIcons.Layers
    private val DEFAULT_TINT: KibaIconTint get() = KibaIconTint.PURPLE

    /**
     * 解析插件申请的图标；返回 (图标, 语义色)，永不返回 null。
     * 调用方（账户页 / 工具箱的插件 ArrowPreference）直接拿去渲染 startAction。
     */
    fun resolve(key: String?): Pair<ImageVector, KibaIconTint> = when (key) {
        ExtEntryIcons.SCAN -> MiuixIcons.Scan to KibaIconTint.GREEN
        ExtEntryIcons.CLOUD -> MiuixIcons.CloudFill to KibaIconTint.CYAN
        ExtEntryIcons.TUNE -> MiuixIcons.Tune to KibaIconTint.ORANGE
        ExtEntryIcons.LOCK -> MiuixIcons.Lock to KibaIconTint.BLUE
        ExtEntryIcons.PLAYLIST -> MiuixIcons.Playlist to KibaIconTint.PINK
        ExtEntryIcons.MUSIC -> MiuixIcons.Music to KibaIconTint.BLUE
        ExtEntryIcons.DOWNLOAD -> MiuixIcons.Download to KibaIconTint.GREEN
        ExtEntryIcons.UPDATE -> MiuixIcons.Update to KibaIconTint.GREEN
        ExtEntryIcons.INFO -> MiuixIcons.Info to KibaIconTint.CYAN
        ExtEntryIcons.SETTINGS -> MiuixIcons.Settings to KibaIconTint.ORANGE
        ExtEntryIcons.SEARCH -> MiuixIcons.Search to KibaIconTint.BLUE
        ExtEntryIcons.PLAY -> MiuixIcons.Play to KibaIconTint.GREEN
        ExtEntryIcons.CHARTS -> MiuixIcons.Notes to KibaIconTint.BLUE
        ExtEntryIcons.FAVORITES -> MiuixIcons.Favorites to KibaIconTint.PINK
        ExtEntryIcons.REFRESH -> MiuixIcons.Refresh to KibaIconTint.GREEN
        ExtEntryIcons.THEME -> MiuixIcons.Theme to KibaIconTint.PURPLE
        else -> DEFAULT_ICON to DEFAULT_TINT
    }
}
