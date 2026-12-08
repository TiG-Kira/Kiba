package com.kira.kiba.ui.majdata

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.kira.kiba.core.majdata.MajdataClient
import com.kira.kiba.ui.songdetail.SongDetailTopBarSlot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ScrollBehavior

/**
 * Majdata 自制谱详情页顶栏：复用歌曲详情页魔改大封面顶栏（[SongDetailTopBarSlot]），
 * 标题 = 曲名、副标题 = 曲师，封面走 Majdata 直链（外部曲源全外部模式：
 * 不查本地曲库、隐藏收藏 star 与分享按钮——无本地详情图生成语义）。
 * summary 拉取失败时回落普通标题「谱面详情」。
 */
@Composable
fun MajdataChartTopBarSlot(
    chartId: String,
    scrollBehavior: ScrollBehavior,
    onBack: () -> Unit,
) {
    val summary by produceState<MajdataClient.MajChartSummary?>(initialValue = null, chartId) {
        value = withContext(Dispatchers.IO) {
            runCatching { MajdataClient.summary(chartId) }.getOrNull()
        }
    }
    val covers = remember(chartId) { listOf(MajdataClient.imageUrl(chartId)) }
    SongDetailTopBarSlot(
        songId = -1,
        scrollBehavior = scrollBehavior,
        onBack = onBack,
        titleOverride = summary?.title ?: "谱面详情",
        subtitleOverride = summary?.artist ?: summary?.designer,
        externalCovers = covers,
        showFavorite = false,
        showShare = false,
    )
}
