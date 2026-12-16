package com.kira.kiba.ui.common

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import com.kira.kiba.core.model.CourseRank

/**
 * 段位徽章（落雪 courses 页面同源素材，380×160 横向艺术字）。
 *
 * 素材长期稳定，随包预置在 `assets/course/rank_{rank}.webp`（1-23），离线可用。
 * 段位曲目数据走 API 实时拉取（见 [com.kira.kiba.core.network.LxnsCourseApi]），
 * 随落雪版本更新自动生效。素材缺失时退化为文字段位名。
 *
 * [rank] 是落雪统一口径（1-23，见 [CourseRank]）；[name] 传 API 返回的段位名（不写死映射）。
 */
@Composable
fun CourseRankBadge(
    rank: Int,
    name: String,
    modifier: Modifier = Modifier,
    width: Dp = 96.dp,
) {
    if (!CourseRank.isValid(rank)) return
    val context = LocalContext.current
    val bitmap = remember(rank) {
        runCatching {
            context.assets.open(CourseRank.asset(rank)).use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }
    // 素材 380×160，按传入宽度等比算出高度（原实现只收 width 却没用于布局，
    // 导致 badge 尺寸不受调用方控制）。这样按 dpi 传入不同 width 即可整体缩放。
    val height = width * 160f / 380f
    Box(
        modifier = modifier.size(width = width, height = height),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = remember(bitmap) { bitmap.asImageBitmap() },
                contentDescription = name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = name,
                fontWeight = FontWeight.Bold,
                color = androidx.compose.ui.graphics.Color.Unspecified,
            )
        }
    }
}
