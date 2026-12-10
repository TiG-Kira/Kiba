package com.kira.kiba.ui.songplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.kira.kiba.core.playback.SongPlaybackController
import com.kira.kiba.ui.common.CoverFrame
import com.kira.kiba.ui.icon.Pause
import com.kira.kiba.ui.icon.Play
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 迷你条「内容镜像」：只有 Row 内容（封面 + 标题/艺人 + 播放按钮），不带玻璃底板、
 * 不带手势。给播放页 sheet 的生长动画当**承接起点**用——卡片从迷你条矩形原位生长，
 * sheet 内容先呈现这层镜像（与真实迷你条逐像素同布局，起跳瞬间无缝衔接），
 * 随进度渐出、交叉过渡到全屏播放页内容（AM「播放栏变成播放页」）。
 *
 * [liquid] = true 时按液态玻璃迷你条（[LiquidNowPlayingBar]）的内容口径渲染
 * （44dp 封面 / 38dp 按钮带底色），与用户选的导航栏区域材质保持一致。
 * 玻璃底板不要在这里补：卡片自身已带液态/柔光玻璃材质，叠第二层底板会重影。
 */
@Composable
fun NowPlayingBarContent(
    state: PlayerBarSnapshot,
    liquid: Boolean,
    /** 封面缩放（draw 相位直读；sheet 承接动画里恒 1f）。 */
    coverScale: () -> Float = { 1f },
    modifier: Modifier = Modifier,
) {
    val track = state.track ?: return
    Row(
        modifier = modifier.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverFrame(
            songId = track.songId,
            imageUrl = track.imageUrl,
            genre = track.genre,
            size = if (liquid) 44.dp else 40.dp,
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
                .size(if (liquid) 38.dp else 36.dp)
                .clip(RoundedCornerShape(percent = 50))
                .then(
                    if (liquid) {
                        // 与 LiquidNowPlayingBar 按钮底色同口径（亮黑暗白低透明）
                        val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
                        Modifier.background(
                            if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f),
                        )
                    } else {
                        Modifier
                    },
                )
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
