package com.kira.kiba.ui.share

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kira.kiba.core.share.ShareImageBuilder
import com.kira.kiba.core.share.ShareService
import com.kira.kiba.core.utils.CacheCleaner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import com.kira.kiba.ui.navigation.KibaActionButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import com.kira.kiba.ui.icon.*
import com.kira.kiba.ui.icon.*
import com.kira.kiba.ui.material.KibaGlassDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 分享图片任务的「控制器」：持有生成 / 分享的全部状态并就地渲染进度与选择弹层，
 * 返回一个 trigger lambda。这样分享入口既能是顶栏按钮（[ShareImageAction]），
 * 也能是收敛菜单里的一项——菜单项 onClick 直接调用返回的 trigger 即可，
 * 不必把整套异步生成 + 弹层状态搬进调用方。
 *
 * 点击 → 立即弹「正在准备图片」进度弹层（生成在 IO 异步进行）→ 生成完成后自动切换到
 * 「保存到相册 / 分享给好友」对话框：保存写 Pictures/Kiba（MediaStore）；分享经
 * FileProvider 以 image/png 发出。生成期间可点「取消」中止。
 *
 * 必须在组合中调用（弹层随本 composable 渲染）；返回捕获最新状态的 lambda。
 *
 * @param fileName 保存/分享用的文件名（如 `Kiba_song_123_1698….png`）
 * @param build    生成逻辑（挂起，返回 PNG 字节；null = 失败）
 */
@Composable
fun rememberShareImageLauncher(
    fileName: String,
    build: suspend () -> ByteArray?,
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var building by remember { mutableStateOf(false) }
    var buildJob by remember { mutableStateOf<Job?>(null) }
    var pending by remember { mutableStateOf<ByteArray?>(null) }

    fun cancelBuild() {
        buildJob?.cancel()
        buildJob = null
        building = false
    }

    // ── 生成中：进度弹层（可取消）──
    if (building) {
        KibaGlassDialog(
            show = true,
            title = "分享图片",
            summary = "正在准备图片用于分享…",
            onDismissRequest = { cancelBuild() },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    progress = null,
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(text = "取消", onClick = { cancelBuild() })
                }
            }
        }
    }

    // ── 生成完成：分享方式选择弹层 ──
    val bytes = pending
    if (bytes != null) {
        ShareImageDialog(
            onSave = {
                val uri = ShareService.saveToGallery(context, bytes, fileName)
                Toast.makeText(
                    context,
                    if (uri != null) "已保存到相册：Pictures/Kiba/$fileName" else "保存失败：无法写入相册",
                    Toast.LENGTH_SHORT,
                ).show()
                pending = null
            },
            onShare = {
                val ok = ShareService.sharePng(context, bytes, fileName)
                if (!ok) Toast.makeText(context, "分享失败", Toast.LENGTH_SHORT).show()
                pending = null
            },
            onDismiss = { pending = null },
        )
    }

    // trigger：重复点击不重复启动（生成中忽略）
    return {
        if (!building) {
            building = true
            CacheCleaner.markGenerationActive()
            buildJob = scope.launch {
                val bytes = try {
                    withContext(Dispatchers.IO) { build() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
                building = false
                if (bytes != null) {
                    pending = bytes
                } else {
                    Toast.makeText(
                        context,
                        "生成失败：${ShareImageBuilder.lastError.ifBlank { "图片绘制异常" }}",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }
}

/**
 * 详情页分享图入口（顶栏 glass 按钮）：按钮形态，点击即走 [rememberShareImageLauncher]
 * 的分享流程（生成 → 保存到相册 / 分享给好友）。谱面详情页等仍用此按钮版。
 */
@Composable
fun ShareImageAction(
    fileName: String,
    build: suspend () -> ByteArray?,
    modifier: Modifier = Modifier,
    tint: Color = MiuixTheme.colorScheme.onSurface,
    contentDescription: String = "分享图片",
) {
    val trigger = rememberShareImageLauncher(fileName, build)
    KibaActionButton(
        onClick = trigger,
        modifier = modifier,
    ) {
        Icon(
            MiuixIcons.Share,
            contentDescription = contentDescription,
            tint = tint,
        )
    }
}

/** 「保存到相册 / 分享给好友」选择弹层（miuix OverlayDialog）。 */
@Composable
private fun ShareImageDialog(
    onSave: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    KibaGlassDialog(
        show = true,
        title = "分享图片",
        summary = "保存到相册，或发送给 QQ / 微信好友",
        onDismissRequest = onDismiss,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "图片已生成，选择分享方式：",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(text = "取消", onClick = onDismiss)
                Spacer(Modifier.width(8.dp))
                TextButton(text = "保存到相册", onClick = onSave)
                Spacer(Modifier.width(8.dp))
                TextButton(text = "分享", onClick = onShare)
            }
        }
    }
}
