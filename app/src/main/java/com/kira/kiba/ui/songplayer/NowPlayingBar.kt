package com.kira.kiba.ui.songplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.kira.kiba.core.playback.SongPlaybackController
import com.kira.kiba.ui.common.CoverFrame
import com.kira.kiba.ui.material.SongTheme
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import com.kira.kiba.ui.icon.Pause
import com.kira.kiba.ui.icon.Play
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.unit.Dp

/** 播放底栏悬浮在主屏幕时，页面列表底部需要额外让出的高度（胶囊 58dp + 与导航栏的间距 8dp）。 */
val NOW_PLAYING_BAR_CLEARANCE: Dp = 66.dp

/**
 * 底栏视角的播放状态快照：只保留 NowPlayingBar 渲染所需字段，**不含 positionMs/durationMs**。
 *
 * 播放中位置每 500ms 刷新一次完整 PlayerState；若让它直接流进 bottomBar 组合，两条玻璃
 * 底栏会被拖进同频重组——glass() 修饰符的 effects lambda 每次重组都是新实例，元素判等
 * 失败触发 invalidateDrawCache，整套「全屏取景重录 → 降采样 → 模糊 → 上采样」管线随之
 * 重跑。静止时掉帧不可见，滚动中则表现为玻璃底栏细微抖动（GPU 尖峰顶掉滚动帧）。
 * 由 KibaMainScreen 用 derivedStateOf 按结构相等过滤后传入。
 */
data class PlayerBarSnapshot(
    val track: SongPlaybackController.Track?,
    val playing: Boolean,
    val prepared: Boolean,
    val ended: Boolean,
    val error: String?,
) {
    companion object {
        fun of(s: SongPlaybackController.PlayerState) = PlayerBarSnapshot(
            track = s.track,
            playing = s.playing,
            prepared = s.prepared,
            ended = s.ended,
            error = s.error,
        )
    }
}

/**
 * 曲目页「正在播放」悬浮底栏（miuix-glass 玻璃胶囊）。
 *
 * 由 KibaMainScreen 在 bottomBar 槽渲染（曲目 Tab 专属）：玻璃取景层记录的是
 * 内容 Box 子树，底栏在槽内渲染在取景层之外——既透出页面内容，又不会把自己
 * 采样进背景造成反射成环（与 GlassNavigationBar 同款布局约束）。
 *
 * 「真·高级材质」关闭时回落实色胶囊（与顶栏/弹层的回落口径一致）。
 */
@Composable
fun NowPlayingBar(
    state: PlayerBarSnapshot,
    backdrop: Backdrop?,
    onOpenPlayer: () -> Unit,
    backgroundBoard: Color? = null,
    /** Apple Music 式上拖展开：竖直拖动逐帧上报（正方向 = 手指下移）。 */
    onExpandDrag: ((Float) -> Unit)? = null,
    /** 上拖松手：带速度交给上层决定落点。 */
    onExpandSettle: ((Float) -> Unit)? = null,
    /** 封面缩放（draw 相位直读，底栏收窄时传「随收窄进度略缩」的 lambda）。 */
    coverScale: () -> Float = { 1f },
    modifier: Modifier = Modifier,
) {
    val track = state.track ?: return
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    // 4.3.13 曲库国服主题：迷你条玻璃底染品红，与柔光底栏 same 口径（换色不换质）。
    // LocalActive 仅曲库主列表页为 true（调用方 pageBottomBar 内 provide），切页自动
    // 回落；展开态 / 折叠态是同一组件，主题态随进度全程保持。
    val songThemed = SongTheme.LocalActive.current
    // 胶囊轮廓（与玻璃导航栏同款 percent-50 圆角）；材质/描边按主题记忆，
    // 避免每次重组都生成新对象（对象身份变化同样会把玻璃拖进重录）。
    val shape = remember { GlassShape(29.dp) }
    val material = remember(isDark, songThemed) {
        val base = GlassMaterials.puredThinGlass(isDark)
        if (songThemed) SongTheme.tintedGlassMaterial(base, SongTheme.Tint) else base
    }
    val stroke = remember(isDark) { GlassEdgeStrokes.forTheme(isDark) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .then(
                if (backdrop != null) {
                    // 与 GlassNavigationBar 完全同款参数：style 用同一常量
                    // （此前误用 style(isDark) 导致两栏透明度不一致）
                    Modifier.then(
                        if (backgroundBoard != null) {
                            Modifier.background(backgroundBoard, RoundedCornerShape(percent = 50))
                        } else Modifier,
                    )
                        .glassPanel(
                            backdrop = backdrop,
                            shape = shape,
                            style = GlassDefaults.Style,
                            material = material,
                            stroke = stroke,
                            shadow = GlassShadows.Float,
                            shading = false,
                        )
                } else {
                    // 无取景层（关闭真·高级材质）兜底：国服主题仍染品红，其余原样。
                    Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .background(
                            if (songThemed) SongTheme.Tint.copy(alpha = 0.34f)
                            else MiuixTheme.colorScheme.surface
                        )
                },
            )
            .clip(shape)
            .clickable(onClick = onOpenPlayer)
            // 上拖展开：draggable 不消费 tap，点按仍走上面的 clickable
            .then(
                if (onExpandDrag != null) {
                    Modifier.draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { onExpandDrag(it) },
                        onDragStopped = { velocity -> onExpandSettle?.invoke(velocity) },
                    )
                } else {
                    Modifier
                },
            )
            // v4.2.10：去掉固定 vertical padding（原 9dp），改为内容垂直居中。
            // 收窄态迷你条被压到 48dp（CONTROL_DP），原 48−18(padding)=30dp <
            // 40dp 封面 + 两行文字 → 第二行被 .clip(shape) 截掉一截。改为只留
            // horizontal padding + CenterVertically：展开态 58dp 时内容居中
            // （58−40=18dp，上下各 9dp，观感与原来一致），收窄 48dp 时 40dp
            // 封面 + 两行文字仍完整居中、不裁切（液态档同款 layout 早已如此）。
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverFrame(
                songId = track.songId,
                imageUrl = track.imageUrl,
                genre = track.genre,
                size = 40.dp,
                // 收窄态封面随行压矮略微缩小（draw 相位读动画值，不触发重组）
                modifier = Modifier.graphicsLayer {
                    scaleX = coverScale()
                    scaleY = coverScale()
                },
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = when {
                        state.error != null -> state.error
                        state.ended -> "列表已播完 · 点播放重播"
                        !state.prepared -> "加载音源中…"
                        else -> track.artist
                    },
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable { SongPlaybackController.toggle() },
                contentAlignment = Alignment.Center,
            ) {
            Icon(
                if (state.playing) MiuixIcons.Pause else MiuixIcons.Play,
                contentDescription = if (state.playing) "暂停" else "播放",
                tint = MiuixTheme.colorScheme.primary,
            )
        }
    }
}
}
