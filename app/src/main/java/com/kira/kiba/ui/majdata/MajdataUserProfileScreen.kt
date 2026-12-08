package com.kira.kiba.ui.majdata

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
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
import com.kira.kiba.ui.common.SectionTitle
import com.kira.kiba.ui.common.pageContentPadding
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Majdata.Net 用户主页（点击社区页用户卡片进入）：
 *
 * - 用户资料卡（头像 / 昵称 / 简介 / 加入日期）；
 * - 上传谱面入口：跳系统浏览器打开 majdata.net，让用户在站点上操作上传；
 * - 已上传作品列表（同社区列表条目，点击进详情）。
 */
@Composable
fun MajdataUserProfileScreen(
    username: String,
    scrollBehavior: ScrollBehavior,
    onOpenChart: (chartId: String) -> Unit = {},
) {
    val context = LocalContext.current
    val profile by produceState<MajdataClient.MajProfile?>(initialValue = null, username) {
        value = runCatching { MajdataClient.profile(username) }.getOrNull()
    }
    val uploads by produceState<List<MajdataClient.MajChartSummary>>(
        initialValue = emptyList(), username,
    ) {
        // 站点 account/recent 是「最近游玩成绩」而非上传谱面；上传走 maichart/list 的 uploader: 搜索
        value = runCatching { MajdataClient.uploads(username) }.getOrElse { emptyList() }
    }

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
            // ── 用户资料卡 ──
            item(key = "profile_title") { SectionTitle("用户主页") }
            item(key = "profile_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = CardDefaults.InsideMargin,
                ) {
                    val p = profile
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = p?.avatarId?.let { MajdataClient.avatarUrl(it) },
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MiuixTheme.colorScheme.surfaceVariant),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = p?.nickname?.takeIf { it.isNotBlank() } ?: username,
                                style = MiuixTheme.textStyles.title3,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            p?.introduction?.takeIf { it.isNotBlank() }?.let { intro ->
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = intro,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            p?.joinDate?.takeIf { it.isNotBlank() }?.let { join ->
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "加入于 ${join.take(10)}",
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                    if (p == null) {
                        Text(
                            text = "正在获取用户资料…",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    // 上传走站点（登录态在浏览器，App 不做上传）
                    KibaTextButton(
                        text = "上传谱面（在浏览器打开 Majdata.Net）",
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse("https://majdata.net"),
                                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }

            // ── 已上传作品 ──
            item(key = "uploads_title") { SectionTitle("已上传谱面") }
            if (uploads.isEmpty()) {
                item(key = "uploads_empty") {
                    Text(
                        text = "暂无已上传的谱面",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            } else {
                itemsIndexed(uploads, key = { _, c -> "up_${c.id}" }) { _, chart ->
                    ChartCard(chart = chart, onClick = { onOpenChart(chart.id) })
                }
            }
        }
    }
}
