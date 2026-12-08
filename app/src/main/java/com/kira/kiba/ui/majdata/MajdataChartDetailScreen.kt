package com.kira.kiba.ui.majdata

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kira.kiba.ui.common.KibaTextButton
import com.kira.kiba.core.majdata.MajdataClient
import com.kira.kiba.core.playback.SongPlaybackController
import com.kira.kiba.core.host.AppExtensions
import com.kira.kiba.core.host.AppExtensions.ExtChartDetail
import com.kira.kiba.core.host.AppExtensions.ExtChartOrigin
import com.kira.kiba.ui.common.ChartDetailExtActions
import com.kira.kiba.ui.common.SectionTitle
import com.kira.kiba.ui.common.difficultyColor
import com.kira.kiba.ui.common.pageContentPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Majdata.Net 自制谱面详情页。
 *
 * 谱面信息卡（封面 / 曲名 / 曲师 / 谱师 / 简介 / 难度行）+ 三个操作：
 * - 试听：复用全局播放器 [SongPlaybackController]（合成 Track，不入畅听 / 歌单，
 *   系统曲库查询按负数 id 天然不命中）；
 * - 谱面预览：独立页 WebView 承载站内 MajView 查看器（同落雪做法）；
 * - 下载自制谱：maidata.txt + track.mp3 落公共 Downloads（MediaStore）。
 */
@Composable
fun MajdataChartDetailScreen(
    chartId: String,
    scrollBehavior: ScrollBehavior,
    onOpenPlayer: () -> Unit,
    onOpenPreview: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val summary by produceState<MajdataClient.MajChartSummary?>(initialValue = null, chartId) {
        value = runCatching { MajdataClient.summary(chartId) }.getOrNull()
    }

    var downloading by remember(chartId) { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = pageContentPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "info_title") { SectionTitle("谱面信息") }
            item(key = "info_card") {
                val s = summary
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = CardDefaults.InsideMargin,
                ) {
                    if (s == null) {
                        Text(
                            text = "加载中…",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(16.dp),
                        )
                    } else {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(
                                    model = MajdataClient.imageUrl(chartId, full = true),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(96.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MiuixTheme.colorScheme.surfaceVariant),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = s.title.ifBlank { "（未命名）" },
                                        style = MiuixTheme.textStyles.title3,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (s.artist.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = s.artist,
                                            style = MiuixTheme.textStyles.footnote1,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (s.designer.isNotBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "谱师：${s.designer}",
                                            style = MiuixTheme.textStyles.footnote1,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            if (s.description.isNotBlank()) {
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = s.description,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            val levels = s.levels.mapIndexedNotNull { idx, lv ->
                                if (lv.isNullOrBlank()) null else MAJDATA_LEVEL_TYPES[idx] to lv
                            }
                            if (levels.isNotEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    levels.forEach { (type, lv) ->
                                        val color = difficultyColor(type)
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(color.copy(alpha = 0.18f))
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                        ) {
                                            Text(
                                                text = lv,
                                                style = MiuixTheme.textStyles.footnote1,
                                                color = color,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "actions_title") { SectionTitle("操作") }
            item(key = "actions_card") {
                val s = summary
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = CardDefaults.InsideMargin,
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        // 试听：复用全局播放器页（SongPlayer）——合成 Track 播放，
                        // 不入畅听 / 歌单（负数 songId 与系统曲库天然隔离）
                        KibaTextButton(
                            text = if (s == null) "试听（加载中…）" else "试听",
                            enabled = s != null,
                            onClick = {
                                val info = summary ?: return@KibaTextButton
                                SongPlaybackController.play(
                                    context,
                                    SongPlaybackController.Track(
                                        songId = syntheticSongId(chartId),
                                        title = info.title.ifBlank { "Majdata 自制谱" },
                                        artist = info.artist.ifBlank { info.designer.ifBlank { "Majdata" } },
                                        imageUrl = "",
                                        genre = "Majdata",
                                        coverCandidates = listOf(MajdataClient.imageUrl(chartId)),
                                        audioUrl = MajdataClient.trackUrl(chartId),
                                    ),
                                )
                                onOpenPlayer()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        KibaTextButton(
                            text = "谱面预览",
                            onClick = onOpenPreview,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        KibaTextButton(
                            text = when {
                                downloading -> "下载中…（谱面 + 音频）"
                                else -> "下载自制谱"
                            },
                            enabled = s != null && !downloading,
                            onClick = {
                                val info = summary ?: return@KibaTextButton
                                downloading = true
                                scope.launch {
                                    val result = runCatching {
                                        downloadChart(context, chartId, info.title)
                                    }
                                    downloading = false
                                    result.fold(
                                        onSuccess = { rel ->
                                            Toast.makeText(
                                                context,
                                                "已保存到 $rel（maidata.txt + track.mp3）",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        },
                                        onFailure = { e ->
                                            Toast.makeText(
                                                context,
                                                "下载失败：${e.message}",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        },
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // ── 插件动作区（操作卡之后；无插件注册动作时不渲染）──
            if (AppExtensions.chartDetailActions(ExtChartOrigin.MAJDATA).isNotEmpty()) {
                item(key = "ext_actions") {
                    ChartDetailExtActions(origin = ExtChartOrigin.MAJDATA) {
                        val s = summary
                        ExtChartDetail(
                            origin = ExtChartOrigin.MAJDATA,
                            songId = -1,
                            levelIndex = -1,
                            chartKey = chartId,
                            title = s?.title ?: "",
                            artist = s?.artist ?: s?.designer ?: "",
                            // maidata 内含全部难度（难度选择由插件确认页完成），这里带全量等级标签
                            level = s?.levels?.filterNotNull()?.joinToString(" / ") ?: "",
                            ds = 0.0,
                        )
                    }
                }
            }

            item(key = "download_note") {
                Text(
                    text = "下载说明：自制谱保存到公共目录 Download/Majdata/{曲名}/，" +
                        "含 maidata.txt（谱面文本，simai 格式）与 track.mp3（音频），" +
                        "可直接导入 MajdataView 等模拟器游玩。",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            item(key = "bottom_space") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

/** 合成 Track 的负数 songId：与系统曲库（正数 id）天然隔离，不入畅听 / 歌单。 */
private fun syntheticSongId(chartId: String): Int {
    val h = chartId.hashCode()
    // hashCode 可能为负，直接取反会变正数（音源标签 / 曲库隔离判断全部失灵）
    return if (h == Int.MIN_VALUE) -1 else -kotlin.math.abs(h)
}

/**
 * 下载自制谱：maidata.txt + track.mp3 落公共 Downloads（MediaStore）。
 * 返回相对路径（如 `Download/Majdata/曲名`）供提示。
 */
private suspend fun downloadChart(context: Context, chartId: String, title: String): String =
    withContext(Dispatchers.IO) {
        val maidata = MajdataClient.chartText(chartId)
        val safe = title.ifBlank { chartId }
            .replace(Regex("[\\\\/:*?\"<>|\\n\\r]"), "_")
            .trim()
            .take(60)
            .ifBlank { chartId }
        val rel = Environment.DIRECTORY_DOWNLOADS + "/Majdata/" + safe
        val resolver = context.contentResolver
        val downloads = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

        fun values(name: String, mime: String) = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.RELATIVE_PATH, rel)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
        }

        resolver.insert(downloads, values("maidata.txt", "text/plain"))?.let { uri ->
            resolver.openOutputStream(uri)?.use { it.write(maidata.toByteArray(Charsets.UTF_8)) }
                ?: error("打开 maidata.txt 输出流失败")
        } ?: error("创建 maidata.txt 下载条目失败")
        val mp3Uri = resolver.insert(downloads, values("track.mp3", "audio/mpeg"))
            ?: error("创建 track.mp3 下载条目失败")
        resolver.openOutputStream(mp3Uri)?.use { out ->
            MajdataClient.downloadTrackAudio(chartId, out)
        } ?: error("打开 track.mp3 输出流失败")
        rel
    }
