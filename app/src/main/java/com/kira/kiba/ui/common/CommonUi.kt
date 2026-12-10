package com.kira.kiba.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.runtime.LaunchedEffect
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import com.kira.kiba.R
import com.kira.kiba.core.model.DifficultyType
import com.kira.kiba.core.utils.CoverHits
import com.kira.kiba.core.utils.CoverSources
import com.kira.kiba.ui.navigation.LocalNavBarBottomPadding
import com.kira.kiba.ui.navigation.LocalNowPlayingBarInset
import com.kira.kiba.ui.navigation.LocalSystemNavBarBottom
import com.kira.kiba.ui.navigation.LocalTopBarClearance
import com.kira.kiba.ui.theme.KibaAdaptive
import com.kira.kiba.ui.theme.KibaDimens
import com.kira.kiba.ui.theme.KibaShapes
import com.kira.kiba.ui.theme.KibaType
import com.kira.kiba.ui.theme.kibaCenteredGutter
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import com.kira.kiba.ui.icon.*
import com.kira.kiba.ui.icon.*
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Kiba 页面通用组件：全部走 miuix 规范（Card / BasicComponent / 官方配色字段）。
 */

/**
 * 分组小标题（4.0 眉标）：左侧主色短竖条 + 11sp 眉标文字，置于卡片上方。
 *
 * 全项目 80+ 处调用点都走这里——改一次版式，所有页面同步换肤。
 * 具体实现见 [KibaGroupHeader]（竖条 + 字阶 token 的单一事实来源）。
 *
 * @param trailing 行尾附注（条目数 / 当前档位），右对齐、同色降一档
 */
@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
) {
    KibaGroupHeader(text = text, modifier = modifier, trailing = trailing)
}

/**
 * 页面滚动容器的 contentPadding：顶部顶栏 clearance + 底部悬浮底栏留白 + 两侧 16dp。
 * 挂在 LazyColumn 的 contentPadding 上（可被滚走），不是页面根 padding（死带）。
 *
 * @param withNavBar false 用于二级页面（无悬浮底栏）：底部留系统导航栏 inset +
 *   「正在播放」条净高（[LocalNowPlayingBarInset]，没在播时为 0）。
 */
@Composable
fun pageContentPadding(
    topExtra: androidx.compose.ui.unit.Dp = 8.dp,
    bottomExtra: androidx.compose.ui.unit.Dp = 16.dp,
    withNavBar: Boolean = true,
): PaddingValues {
    // 宽屏适配（平板 / 折叠展开态）：内容超过 KibaAdaptive.listMaxWidth 时水平居中。
    // 只动 contentPadding（可被滚走），窄屏下 kibaCenteredGutter 恒等于 16dp，零行为变化。
    val gutter = kibaCenteredGutter(KibaAdaptive.listMaxWidth)
    return PaddingValues(
        start = gutter,
        end = gutter,
        top = LocalTopBarClearance.current + topExtra,
        bottom = if (withNavBar) {
            LocalNavBarBottomPadding.current + bottomExtra
        } else {
            LocalSystemNavBarBottom.current + LocalNowPlayingBarInset.current + bottomExtra
        },
    )
}

/** 流派 → 描边色资源（舞萌特色分类色）。 */
internal fun genreStrokeRes(genre: String): Int = when (genre) {
    "流行&动漫" -> R.color.pop_stroke
    "niconico & VOCALOID" -> R.color.vocal_stroke
    "东方Project" -> R.color.touhou_stroke
    "其他游戏" -> R.color.variety_stroke
    "舞萌" -> R.color.maimai_stroke
    "宴会場" -> R.color.utage_stroke
    else -> R.color.gekichuni_stroke
}

/**
 * 歌曲封面加载（多候选链，源与编号规则详见 [coverCandidateUrls] 的 KDoc）：
 * 自定义图床 → 水鱼 CDN（仅 DX）→ 落雪 lxns（标准+DX 全覆盖）→
 * EasyMai 封面 OSS → 官网图床镜像。
 * 全部失败 → 流派色块 + 音符占位。
 */
@Composable
fun CoverFrame(
    songId: Int,
    imageUrl: String,
    genre: String,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 52.dp,
    /**
     * 非空时覆盖流派描边色。成绩查询页按**难度**上色（BASIC 绿 / MASTER 紫…），
     * 同一首歌有多个难度谱面时，流派色无法区分是哪一档，故由调用方指定。
     */
    strokeColor: Color? = null,
) {
    val stroke = strokeColor ?: colorResource(genreStrokeRes(genre))
    val candidates = remember(songId, imageUrl) { coverCandidateUrls(songId, imageUrl) }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .border(2.dp, stroke, RoundedCornerShape(10.dp))
    ) {
        CoverImageChain(
            songId = songId,
            candidates = candidates,
            index = 0,
            stroke = stroke,
            size = size,
            modifier = Modifier
                .fillMaxSize()
                .padding(2.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
    }
}

/**
 * 封面候选链加载：逐个尝试，任一成功即显示；全部失败落回占位。
 * 用 SubcomposeAsyncImage 的 error slot 递归实现，避免依赖 painter 状态判断。
 *
 * 成功 / 失败都会写进 [CoverHits]：下一次组合直接用上次命中的源，
 * 并跳过 10 分钟内已知失败的源，避免每次都串行重放一遍必然 404 的请求
 * （Coil 只缓存 2xx，失败候选永远不会进磁盘缓存）。
 */
@Composable
private fun CoverImageChain(
    songId: Int,
    candidates: List<String>,
    index: Int,
    stroke: Color,
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val url = candidates.getOrNull(index)
    if (url == null) {
        CoverPlaceholder(stroke = stroke, size = size, modifier = modifier)
        return
    }
    SubcomposeAsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        loading = { CoverPlaceholder(stroke = stroke, size = size, modifier = modifier) },
        success = {
            // 记住命中源：下次这首先试它，直接命中磁盘缓存
            LaunchedEffect(url) { CoverHits.recordSuccess(songId, url) }
            SubcomposeAsyncImageContent()
        },
        error = {
            // 失败源短期拉黑：404 / 超时都不进 Coil 缓存，重试只会白等
            LaunchedEffect(url) { CoverHits.recordFailure(url) }
            CoverImageChain(
                songId = songId,
                candidates = candidates,
                index = index + 1,
                stroke = stroke,
                size = size,
                modifier = modifier,
            )
        },
        modifier = modifier,
    )
}

/** 封面候选 URL 链（公开给 TopBar 封面背景等处复用）。逻辑下沉到 [CoverSources]，
 * 保证 UI 与图片生成（Best50 / 分享图）使用同一套候选链与缓存。 */
fun coverCandidateUrls(songId: Int, imageUrl: String): List<String> =
    CoverSources.candidates(songId, imageUrl)

/** 封面占位：流派色半透明底 + 音符。 */
@Composable
private fun CoverPlaceholder(
    stroke: Color,
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(2.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(stroke.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = MiuixIcons.Music,
            contentDescription = null,
            tint = stroke,
            modifier = Modifier.size(size / 2.6f),
        )
    }
}

/** 难度枚举 → 舞萌标准色。 */
fun difficultyColor(type: DifficultyType): Color = when (type) {
    DifficultyType.BASIC -> Color(0xFF6FD43D)      // 原版 basic
    DifficultyType.ADVANCED -> Color(0xFFF8B709)   // 原版 advanced
    DifficultyType.EXPERT -> Color(0xFFFF818D)     // 原版 expert
    DifficultyType.MASTER -> Color(0xFF9F51DC)     // 原版 master
    DifficultyType.REMASTER -> Color(0xFFCB5EEA)   // 原版 remaster
    else -> Color(0xFFB12876)                     // 原版 utage
}

/** 难度枚举 → 短标签。 */
fun difficultyLabel(type: DifficultyType): String = when (type) {
    DifficultyType.BASIC -> "BASIC"
    DifficultyType.ADVANCED -> "ADVANCED"
    DifficultyType.EXPERT -> "EXPERT"
    DifficultyType.MASTER -> "MASTER"
    DifficultyType.REMASTER -> "Re:MASTER"
    else -> "UTAGE"
}

/** levelIndex（RecordEntity 口径）→ 短标签：0=BASIC … 4=Re:MASTER，其余 UTAGE。 */
fun difficultyLabel(index: Int): String = when (index) {
    0 -> "BASIC"
    1 -> "ADVANCED"
    2 -> "EXPERT"
    3 -> "MASTER"
    4 -> "Re:MASTER"
    else -> "UTAGE"
}

/** 难度 / 等级 / 定数 胶囊（舞萌难度等级分类样式）。 */
@Composable
fun DifficultyChip(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    // 原版等级徽章样式（MaimaiData level_*_bg）：实色底 + 白色内描边
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color)
            .padding(1.5.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .border(1.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = Color.White,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * DX / SD 谱面类型徽标 —— 用舞萌原版贴图（UI_UPE_Infoicon_StandardMode / DeluxeMode）。
 *
 * 贴图原始尺寸 113×32，其中「标准 / DX」文字高 19px。原文字 tag 字号为 11.sp
 * （密度 3 的设备上约 33px），故缩放比 ≈ 33/19 ≈ 1.74：宽 64dp × 高 18dp，
 * 贴图内文字与原本 tag 的字号基本一致。
 */
@Composable
fun ChartTypeChip(type: String, modifier: Modifier = Modifier) {
    val icon = if (type == "DX") {
        R.drawable.kiba_ui_upe_infoicon_deluxemode
    } else {
        R.drawable.kiba_ui_upe_infoicon_standardmode
    }
    Image(
        painter = painterResource(icon),
        contentDescription = type,
        contentScale = ContentScale.Fit,
        modifier = modifier.size(width = 64.dp, height = 18.dp),
    )
}

/**
 * 详情页信息列表行：标签在左（次要色）、值在右（主色）。
 * 行高按 48dp 热区收口，纵向 11dp——比原版松一点，屏幕阅读时不容易串行。
 */
@Composable
fun InfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = KibaDimens.gutter, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = KibaType.rowMeta,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            style = KibaType.rowMeta.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
            color = MiuixTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
        )
    }
}

/**
 * 空状态卡：一句主文 + 可选图标 + 可选动作。
 *
 * 4.0 起多给了一个 [icon] 槽位（默认不画）——「曲库为空」这类状态如果只有一行灰字，
 * 在整屏留白里几乎没有存在感；一颗降饱和的语义图标能把视线先拉过来。
 * 文案仍然由调用方给（各页语境不同，不在这里造统一话术）。
 */
@Composable
fun EmptyStateCard(
    text: String,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = KibaDimens.radiusCard,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 30.dp, horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (icon != null) {
                // 图标压到 20% 透明度：它是「这里暂时没东西」的视觉锚点，不是主角
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.55f),
                    modifier = Modifier.size(30.dp),
                )
            }
            Text(
                text = text,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp,
            )
            if (action != null) {
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.Center) { action() }
            }
        }
    }
}

/** 通用竖直流排：LazyColumn 的 item 间距 8dp。 */
val PageItemSpacing = 8.dp

/** 小竖间距工具。 */
@Composable
fun VGap(height: androidx.compose.ui.unit.Dp = PageItemSpacing) = Spacer(Modifier.height(height))

/** 小横间距工具。 */
@Composable
fun HGap(width: androidx.compose.ui.unit.Dp = 6.dp) = Spacer(Modifier.width(width))

/** 信息小胶囊（成就率 / DX 分 / 判定标记等），FlowRow 承载时自动换行。 */
@Composable
fun InfoPill(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(
                MiuixTheme.colorScheme.onSurface.copy(alpha = 0.055f),
                KibaShapes.chip,
            )
            .padding(horizontal = KibaDimens.s, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = KibaType.caption,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

/**
 * 「未游玩 / 未达成」灰色小标记：无成绩或未满足牌子条件的谱面在列表右侧的占位，
 * 与官方贴图徽章（RankBadge / ComboBadge / SyncBadge）左右呼应。
 *
 * 4.0 起改成**描边 pill**（原来是与 InfoPill 同款的实心灰），
 * 视觉上与「有成绩」的实心贴图区分开：描边 = 空位，实心 = 有货。
 */
@Composable
fun UnplayedPill(text: String = "未达成") {
    Box(
        modifier = Modifier
            .border(
                width = 1.dp,
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                shape = KibaShapes.chip,
            )
            .padding(horizontal = KibaDimens.s, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = KibaType.caption,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

// ── 官方贴图徽标（与 Best50 图片生成同一套素材）──

/** drawable 名 → 资源 id（素材名全小写，取不到返回 0，调用方自行跳过）。 */
@Composable
private fun drawableId(name: String): Int {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember(name) {
        context.resources.getIdentifier(name, "drawable", context.packageName)
    }
}

/**
 * 评级贴图（kiba_rank_*，源 MaimaiData mmd_player_rtsong_*，xxhdpi 600×267）：
 * d/c/b/bb/bbb/a/aa/aaa/s/sp/ss/ssp/sss/sssp。
 * 取不到素材时退回文字，保证不空白。
 */
@Composable
fun RankBadge(rate: String, height: androidx.compose.ui.unit.Dp = 48.dp) {
    val file = when (rate.lowercase()) {
        "d" -> "d"; "c" -> "c"; "b" -> "b"; "bb" -> "bb"; "bbb" -> "bbb"
        "a" -> "a"; "aa" -> "aa"; "aaa" -> "aaa"
        "s" -> "s"; "sp" -> "sp"; "s+" -> "sp"
        "ss" -> "ss"; "ssp" -> "ssp"; "ss+" -> "ssp"
        "sss" -> "sss"; "sssp" -> "sssp"; "sss+" -> "sssp"
        else -> ""
    }
    val id = drawableId("kiba_rank_$file")
    if (file.isBlank() || id == 0) {
        Text(
            text = rate.uppercase(),
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        return
    }
    val painter = androidx.compose.ui.res.painterResource(id)
    // 600×267 的横长贴图：显式按固有宽高比预留宽度，Row 空间不足时不再被压扁
    val ratio = painter.intrinsicSize.let {
        if (it.height > 0f) (it.width / it.height).coerceIn(0.5f, 4f) else 2.25f
    }
    Image(
        painter = painter,
        contentDescription = "评级 $rate",
        contentScale = ContentScale.Fit,
        modifier = Modifier.height(height).width(height * ratio),
    )
}

/**
 * 连击贴图（kiba_combo_*，源 MaimaiData mmd_player_rtsong_*，xxhdpi 144×144）：
 * fc / fcp（FC+）/ ap / app（AP+）。
 * 空值不渲染（Bot 的同位置会贴 Blank，这里直接留白更干净）。
 */
@Composable
fun ComboBadge(fc: String, height: androidx.compose.ui.unit.Dp = 38.dp) {
    val file = when (fc.lowercase()) {
        "fc" -> "fc"; "fcp" -> "fcp"; "fc+" -> "fcp"
        "ap" -> "ap"; "app" -> "app"; "ap+" -> "app"
        else -> return
    }
    val id = drawableId("kiba_combo_$file")
    if (id == 0) return
    val painter = androidx.compose.ui.res.painterResource(id)
    val ratio = painter.intrinsicSize.let {
        if (it.height > 0f) (it.width / it.height).coerceIn(0.5f, 4f) else 1f
    }
    Image(
        painter = painter,
        contentDescription = "连击 $fc",
        contentScale = ContentScale.Fit,
        modifier = Modifier.height(height).width(height * ratio),
    )
}

/**
 * 同步贴图（kiba_combo_*，源 MaimaiData mmd_player_rtsong_*，xxhdpi 144×144）：
 * fs / fsp（FS+）/ fsd（FDX）/ fsdp（FDX+）。
 */
@Composable
fun SyncBadge(fs: String, height: androidx.compose.ui.unit.Dp = 38.dp) {
    val file = when (fs.lowercase()) {
        "fs" -> "fs"; "fsp" -> "fsp"; "fs+" -> "fsp"
        "fsd" -> "fsd"; "fsdp" -> "fsdp"; "fdx" -> "fsd"; "fdx+" -> "fsdp"
        else -> return
    }
    val id = drawableId("kiba_combo_$file")
    if (id == 0) return
    val painter = androidx.compose.ui.res.painterResource(id)
    val ratio = painter.intrinsicSize.let {
        if (it.height > 0f) (it.width / it.height).coerceIn(0.5f, 4f) else 1f
    }
    Image(
        painter = painter,
        contentDescription = "同步 $fs",
        contentScale = ContentScale.Fit,
        modifier = Modifier.height(height).width(height * ratio),
    )
}

/** 「已完成」标记（进度明细页）。 */
@Composable
fun DoneTag(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(
                MiuixTheme.colorScheme.primary.copy(alpha = 0.16f),
                RoundedCornerShape(4.dp),
            )
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(
            text = "已完成",
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.primary,
        )
    }
}
