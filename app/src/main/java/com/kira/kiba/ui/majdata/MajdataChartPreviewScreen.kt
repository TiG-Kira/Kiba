package com.kira.kiba.ui.majdata

import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.kira.kiba.ui.common.KibaButton
import com.kira.kiba.ui.common.KibaTextButton
import com.kira.kiba.core.majdata.MajdataClient
import com.kira.kiba.core.utils.BrowserJump
import com.kira.kiba.ui.common.EmptyStateCard
import com.kira.kiba.ui.common.pageContentPadding
import com.kira.kiba.ui.navigation.KibaBackAction
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator

/**
 * Majdata.Net 自制谱面预览（App 内 WebView 承载，同落雪 ChartPreviewScreen 做法）。
 *
 * majdata.net 歌曲页（`/song?id={uuid}`）自带站内谱面查看器 MajView（canvas 渲染
 * simai 谱面 + CDN 音频，皮肤挂 `/majview/skin/`，preview 标签页为默认页签）——
 * 与落雪同一条设计结论：不在 App 里从零移植 simai 渲染器，直接加载公开预览页。
 *
 * 顶栏同落雪口径：本页自带 miuix 普通 [SmallTopAppBar]（实色、固定不塌缩），
 * 不走外层 GlassTopAppBar——WebView 不是 LazyColumn，玻璃取景层采样不到有效背景。
 *
 * 失败兜底：主文档加载失败（断网 / 站点异常）时给出重试与「用浏览器打开」入口。
 */
@Composable
fun MajdataChartPreviewScreen(
    chartId: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val url = remember(chartId) { "https://majdata.net/song?id=$chartId" }
    var loading by remember(url) { mutableStateOf(true) }
    var failed by remember(url) { mutableStateOf(false) }
    // 网页的 Fullscreen API 全屏视图（MajView 的横屏全屏游玩），不接 onShowCustomView
    // 的话全屏按钮无效
    var customView by remember { mutableStateOf<View?>(null) }

    val webView = remember(url) {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // 查看器由用户在网页里点播放键触发，保留手势要求即可
            settings.mediaPlaybackRequiresUserGesture = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, u: String) {
                    super.onPageFinished(view, u)
                    hideSiteHeader(view)
                    loading = false
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError,
                ) {
                    // 主文档失败才算真的失败；皮肤/音频等子资源失败不影响预览
                    if (request.isForMainFrame) {
                        loading = false
                        failed = true
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    (view.parent as? ViewGroup)?.removeView(view)
                    customView = view
                }

                override fun onHideCustomView() {
                    customView = null
                }
            }
            loadUrl(url)
        }
    }

    val cv = customView
    if (cv != null) {
        // 网页进入全屏：把自定义视图挂到全屏 Box 上
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    (cv.parent as? ViewGroup)?.removeView(cv)
                    android.widget.FrameLayout(ctx).apply { addView(cv) }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            SmallTopAppBar(
                title = "谱面预览",
                navigationIcon = { KibaBackAction(onClick = onBack) },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (!failed) {
                AndroidView(
                    factory = { webView },
                    modifier = Modifier.fillMaxSize(),
                )
                if (loading) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        CircularProgressIndicator(
                            modifier = Modifier.align(androidx.compose.ui.Alignment.Center),
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(pageContentPadding(withNavBar = false)),
                ) {
                    Spacer(Modifier.height(60.dp))
                    EmptyStateCard(
                        text = "谱面预览加载失败\n请检查网络后重试，或用浏览器打开 Majdata 播放页",
                        action = null,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        KibaTextButton(
                            text = "重试",
                            onClick = {
                                failed = false
                                loading = true
                                webView.loadUrl(url)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.padding(4.dp))
                        KibaButton(
                            onClick = { BrowserJump.openUrl(context, url) },
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(text = "用浏览器打开")
                        }
                    }
                }
            }
        }
    }
}

/**
 * 隐藏 majdata.net 站内全局导航头（`<header class="... fixed z-1000 ...">`，
 * backdrop-blur 悬浮在页面顶部，与 App 的 SmallTopAppBar 叠两层导航）。
 *
 * 页面是 React 客户端渲染：onPageFinished 时多半还在 boot-loading 阶段，
 * header 尚未挂载——注入自轮询脚本，挂载后隐藏并清掉 header 相关的
 * CSS 变量补偿（--content-top-spacing*），随后自停。
 */
private fun hideSiteHeader(view: WebView) {
    val js = """
        (function() {
            if (window.__kibaHeaderHidden) return;
            var done = function() {
                document.documentElement.style.setProperty('--content-top-spacing', '0px');
                document.documentElement.style.setProperty('--content-top-spacing-large', '0px');
            };
            var h = document.querySelector('header.fixed');
            if (h) {
                h.style.display = 'none';
                done();
                window.__kibaHeaderHidden = true;
                return;
            }
            var tries = 0;
            var timer = setInterval(function() {
                var el = document.querySelector('header.fixed');
                if (el) {
                    el.style.display = 'none';
                    done();
                    window.__kibaHeaderHidden = true;
                    clearInterval(timer);
                } else if (++tries > 50) {
                    clearInterval(timer);
                }
            }, 200);
        })();
    """.trimIndent()
    view.evaluateJavascript(js, null)
}
