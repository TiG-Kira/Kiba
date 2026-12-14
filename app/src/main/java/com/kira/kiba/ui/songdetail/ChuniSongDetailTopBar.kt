package com.kira.kiba.ui.songdetail

import android.app.Activity
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import coil.compose.SubcomposeAsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.kira.kiba.R
import com.kira.kiba.core.db.AppDataBase
import com.kira.kiba.core.db.entity.ChuniSongEntity
import com.kira.kiba.core.model.GameType
import com.kira.kiba.ui.common.KibaMenuItem
import com.kira.kiba.ui.common.KibaTopBarMenu
import com.kira.kiba.ui.common.rememberGlassMenuAnchor
import com.kira.kiba.ui.common.kibaGlassMenuAnchor
import com.kira.kiba.ui.common.copyTextToClipboard
import com.kira.kiba.ui.navigation.LocalTopBarClearance
import com.kira.kiba.core.utils.CoverSources
import com.kira.kiba.core.utils.SpUtil
import com.kira.kiba.ui.common.COVER_DARK_FOREGROUND
import com.kira.kiba.ui.common.COVER_LIGHT_LUMINANCE
import com.kira.kiba.ui.common.ChuniCoverPlaceholder
import com.kira.kiba.ui.common.LocalPageIsTop
import com.kira.kiba.ui.common.rememberCoverTint
import com.kira.kiba.ui.material.LocalAdvancedMaterialEnabled
import com.kira.kiba.ui.material.LocalTopBarActionMaterial
import com.kira.kiba.ui.material.MaterialFamily
import com.kira.kiba.ui.material.standardTopBarSkin
import com.kira.kiba.ui.material.liquid.LocalInLiquidTopBar
import com.kira.kiba.ui.navigation.KibaActionButton
import com.kira.kiba.ui.navigation.KibaBackAction
import com.kira.kiba.ui.navigation.LocalGlassTopAppBarBackdrop
import com.kira.kiba.ui.material.liquid.LiquidTopBarSkin
import com.kira.kiba.ui.material.liquid.LocalLiquidBackdrop
import com.kira.kiba.ui.navigation.useLiquidBar
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.ListPopupDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TopAppBarDefaults
import top.yukonga.miuix.kmp.overlay.OverlayListPopup
import com.kira.kiba.ui.material.glass.GlassTopAppBar
import com.kira.kiba.ui.material.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import com.kira.kiba.ui.icon.*
import com.kira.kiba.ui.icon.*
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 中二节奏歌曲详情页魔改顶栏（对标舞萌 [SongDetailTopBarSlot]）：
 * - 展开态：封面（水鱼 chunithm CDN）铺满顶栏作背景，大标题 = 歌名，小标题 = 艺术家；
 *   返回按钮沿用现有 glass 返回样式；actions = 收藏 star（按游戏命名空间隔离）。
 * - 中二节奏不支持分享，故**不提供分享入口**。
 * - 字色 / 状态栏图标逻辑与舞萌一致（按封面亮度切换黑/白字，折叠后回归主题色）。
 */
@Composable
fun ChuniSongDetailTopBarSlot(
    songId: Int,
    scrollBehavior: ScrollBehavior,
    onBack: () -> Unit,
) {
    val db = remember { AppDataBase.getInstance() }

    val song by produceState<ChuniSongEntity?>(initialValue = null, songId) {
        value = runCatching { db.chuniSongWithChartDao().getChuniSongById(songId) }.getOrNull()
    }
    val current = song

    var favor by remember(songId) {
        mutableStateOf(SpUtil.isFavorite(GameType.CHUNITHM, songId.toString()))
    }

    // 封面亮度探测（与舞萌同一机制）：命中首个候选封面算平均亮度决定字色。
    val context = LocalContext.current
    val probe by produceState<ChuniCoverProbe?>(initialValue = null, songId) {
        val url = CoverSources.chuniCandidates(songId).firstOrNull() ?: return@produceState
        val bmp = runCatching {
            context.imageLoader.execute(
                ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(false)
                    .build()
            ).drawable?.let { (it as? android.graphics.drawable.BitmapDrawable)?.bitmap }
        }.getOrNull()
        value = bmp?.let { ChuniCoverProbe(it, chuniAverageLuminance(it)) }
    }

    // 展开态高度：保证完整露出正方形封面。
    val density = LocalDensity.current
    val screenWidthPx = with(LocalDensity.current) {
        LocalConfiguration.current.screenWidthDp.dp.roundToPx()
    }
    val statusBarPx = WindowInsets.systemBars.getTop(density)
    val collapsedPx = with(density) { TopAppBarDefaults.CollapsedHeight.roundToPx() }
    val minExpansionPx = (screenWidthPx - statusBarPx - collapsedPx).coerceAtLeast(0)

    // 前景色与折叠进度同源：见 SongDetailTopBar / rememberCoverTint。
    // 旧版 collapsed = contentOffset < 0 在折叠阶段恒 false，暗封面折叠后仍是白字。
    val themeOnSurface = MiuixTheme.colorScheme.onSurface
    val coverColor = when {
        probe == null -> Color.White
        probe!!.luminance * CHUNI_COVER_DARKEN_FACTOR >= COVER_LIGHT_LUMINANCE -> COVER_DARK_FOREGROUND
        else -> Color.White
    }
    val tint = rememberCoverTint(
        scrollBehavior = scrollBehavior,
        coverColor = coverColor,
        systemColor = themeOnSurface,
        limitKey = minExpansionPx,
    )
    val onCoverColor by tint.color
    val systemAppearance by tint.systemAppearance
    val lightStatusBars by tint.lightStatusBars

    // 状态栏图标绑定按钮 / 标题的 onCoverColor，折叠中随插值同帧翻转。
    val activity = remember { (context as? ContextWrapper).chuniFindActivity() }
    // 只有栈顶页才写状态栏（详见 SongDetailTopBar 同名段）：push/pop 期间旧页的
    // 折叠派生链随共享 topAppBarState 变化，不拦住会在转场中覆盖新页按封面设置的值。
    val isPageTop = LocalPageIsTop.current
    LaunchedEffect(activity, lightStatusBars) {
        if (!isPageTop()) return@LaunchedEffect
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
            ?: return@LaunchedEffect
        controller.isAppearanceLightStatusBars = lightStatusBars
    }

    // 液态玻璃模式下：封面还在时按钮保持 miuix，折叠后换成液态玻璃圆钮
    // （与歌曲详情页同一套规则，见 KibaActionButton）。
    // 液态材质下：收缩态（封面消失）顶栏的玻璃底板换成液态玻璃（其余材质保持原 miuix 玻璃）
    val liquidSkin = useLiquidBar()
    // 折叠态顶栏真实高度（含副标题行，px）：液态皮肤底板用它对齐 miuix 骨架的底边
    var liquidSkinCollapsedPx by remember { mutableIntStateOf(0) }
    val liquidActions = // 混搭口径：顶栏按钮跟「标题栏按钮」区域材质
        LocalTopBarActionMaterial.current == MaterialFamily.LIQUID &&
        LocalAdvancedMaterialEnabled.current && systemAppearance

    // ── 右侧操作收敛为「更多」菜单（GlassTransformPopup）──
    // 中二只有收藏 / 复制歌名两项（不支持分享），同样收进一个菜单，菜单项带原本图标。
    var showActionMenu by remember { mutableStateOf(false) }
    val actionMenuAnchor = rememberGlassMenuAnchor()
    val actionTitle = current?.title ?: ""
    val actionMenuItems = buildList {
        add(
            KibaMenuItem(
                text = if (favor) "取消收藏" else "收藏",
                icon = if (favor) MiuixIcons.Unstar else MiuixIcons.Starred,
            ) {
                favor = !favor
                SpUtil.setFavorite(GameType.CHUNITHM, songId.toString(), favor)
                showActionMenu = false
            },
        )
        add(
            KibaMenuItem(text = "复制歌曲名", icon = MiuixIcons.Copy) {
                if (actionTitle.isNotBlank()) {
                    val ok = context.copyTextToClipboard(actionTitle, "歌名")
                    Toast.makeText(
                        context,
                        if (ok) "已复制歌名：$actionTitle" else "无法访问剪贴板",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                showActionMenu = false
            },
        )
    }

    Box {
        if (liquidSkin) {
            // 液态皮肤垫在最底层：收缩态封面淡出后由它接管顶栏底板
            LiquidTopBarSkin(
                backdrop = LocalLiquidBackdrop.current,
                scrollBehavior = scrollBehavior,
                fullRangeProgress = true,
                collapsedHeight = if (liquidSkinCollapsedPx > 0) {
                    with(LocalDensity.current) { liquidSkinCollapsedPx.toDp() }
                } else {
                    TopAppBarDefaults.CollapsedHeight
                },
            )
        }
        CompositionLocalProvider(LocalInLiquidTopBar provides liquidActions) {
        GlassTopAppBar(
            title = current?.title ?: "",
            largeTitle = current?.title ?: "",
            subtitle = current?.artist ?: "",
            titleColor = onCoverColor,
            largeTitleColor = onCoverColor,
            subtitleColor = onCoverColor.copy(alpha = 0.72f),
            // 按「标题栏按钮」区域材质：液态圆钮不吃此链传 null；柔光按钮需 glass
            // backdrop 取景，否则实底白（松绑顶栏本体 liquidSkin）。
            backdrop = if (LocalTopBarActionMaterial.current == MaterialFamily.LIQUID) {
                null
            } else {
                LocalGlassTopAppBarBackdrop.current
            },
            // band 渐进模糊取景源独立于按钮材质：混搭「标题栏柔光 + 按钮液态」下
            // backdrop=null，若 band 复用它会退化成只剩渐隐。
            bandBackdrop = LocalGlassTopAppBarBackdrop.current.takeIf { !liquidSkin },
                progressiveBlur = !liquidSkin,
                bandBlurEnabled = !standardTopBarSkin(),
                visualContentOffset = { scrollBehavior.state.visualContentOffset },
            scrollBehavior = scrollBehavior,
            bandBrush = if (liquidSkin) {
                Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
            } else {
                GlassTopAppBarDefaults.bandBrush(MiuixTheme.colorScheme.surface)
            },
            navigationIcon = { KibaBackAction(onClick = onBack, tint = onCoverColor) },
            actions = {
                // 收窄为单个「更多」按钮，展开显示收藏 / 复制歌名两项。
                KibaActionButton(
                    onClick = { showActionMenu = true },
                    modifier = Modifier.kibaGlassMenuAnchor(actionMenuAnchor),
                ) {
                    Icon(
                        MiuixIcons.More,
                        contentDescription = "更多操作",
                        tint = onCoverColor,
                    )
                }
            },
            onCollapsedHeightPx = { liquidSkinCollapsedPx = it },
            background = {
                Box(modifier = Modifier.fillMaxSize()) {
                    ChuniCoverBackground(songId = songId, modifier = Modifier.fillMaxSize())
                    // 统一压暗 15%，保证白底封面上的白字可读（字色判定与视觉压暗共用系数）。
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(Color.Black.copy(alpha = 1f - CHUNI_COVER_DARKEN_FACTOR)),
                    )
                }
            },
            minExpansionPx = minExpansionPx,
            largeTitleBottomAligned = true,
            largeTitleFontWeight = FontWeight.Bold,
            largeTitleBlurRadius = 0.dp,
        )
        }

        // 「更多」菜单：玻璃分支走 GlassTransformPopup，回落分支 1dp TopEnd 锚点 + OverlayListPopup。
        KibaTopBarMenu(
            show = showActionMenu,
            onDismissRequest = { showActionMenu = false },
            anchor = actionMenuAnchor,
            items = actionMenuItems,
            fallback = {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = LocalTopBarClearance.current)
                        .size(1.dp),
                ) {
                    OverlayListPopup(
                        show = showActionMenu,
                        onDismissRequest = { showActionMenu = false },
                        popupPositionProvider = ListPopupDefaults.DropdownPositionProvider,
                    ) {
                        ListPopupColumn {
                            actionMenuItems.forEachIndexed { index, option ->
                                DropdownImpl(
                                    item = DropdownItem(
                                        text = option.text,
                                        icon = { m ->
                                            Icon(
                                                option.icon ?: MiuixIcons.More,
                                                contentDescription = null,
                                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                modifier = m,
                                            )
                                        },
                                    ),
                                    optionSize = actionMenuItems.size,
                                    isSelected = false,
                                    index = index,
                                    onSelectedIndexChange = { option.onClick() },
                                )
                            }
                        }
                    }
                }
            },
        )
    }
}

/** 封面背景：逐个尝试候选链，全部失败落回流派色占位图。 */
@Composable
private fun ChuniCoverBackground(songId: Int, modifier: Modifier = Modifier) {
    val candidates = remember(songId) { CoverSources.chuniCandidates(songId) }
    ChuniCoverChainBackground(candidates = candidates, index = 0, modifier = modifier)
}

@Composable
private fun ChuniCoverChainBackground(
    candidates: List<String>,
    index: Int,
    modifier: Modifier = Modifier,
) {
    val url = candidates.getOrNull(index)
    if (url == null) {
        ChuniCoverPlaceholder(
            stroke = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            size = 100.dp,
            modifier = modifier,
        )
        return
    }
    SubcomposeAsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        loading = {
            ChuniCoverPlaceholder(
                stroke = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                size = 100.dp,
                modifier = modifier,
            )
        },
        error = {
            ChuniCoverChainBackground(candidates = candidates, index = index + 1, modifier = modifier)
        },
        modifier = modifier,
    )
}

/** 封面统一压暗系数（黑色 15% 叠层）。 */
private const val CHUNI_COVER_DARKEN_FACTOR = 0.85f

/** 折叠后状态栏外观切换延迟。 */

/** 封面背景探测结果：位图 + 平均亮度（0~1）。 */
private data class ChuniCoverProbe(val bitmap: Bitmap, val luminance: Float)

/** 沿 Context 链向上找宿主 Activity。 */
private tailrec fun ContextWrapper?.chuniFindActivity(): Activity? = when (this) {
    null -> null
    is Activity -> this
    else -> (baseContext as? ContextWrapper).chuniFindActivity()
}

/** 24×24 下采样平均亮度（忽略透明像素），用于白底封面切黑字。 */
private fun chuniAverageLuminance(src: Bitmap): Float {
    val small = Bitmap.createScaledBitmap(src, 24, 24, true)
    val px = IntArray(24 * 24)
    small.getPixels(px, 0, 24, 0, 0, 24, 24)
    var total = 0f
    var count = 0
    for (p in px) {
        val a = (p ushr 24) and 0xFF
        if (a < 128) continue
        val r = ((p shr 16) and 0xFF) / 255f
        val g = ((p shr 8) and 0xFF) / 255f
        val b = (p and 0xFF) / 255f
        total += 0.2126f * r + 0.7152f * g + 0.0722f * b
        count++
    }
    if (count == 0) return 0f
    return (total / count).coerceIn(0f, 1f)
}
