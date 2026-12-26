package com.kira.kiba.ui.settings

import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kira.kiba.core.host.AppExtensions
import com.kira.kiba.core.host.PluginLoader
import com.kira.kiba.core.model.GameType
import com.kira.kiba.core.share.ShareService
import com.kira.kiba.ui.common.ColoredPrefIcon
import com.kira.kiba.ui.common.KibaIconTint
import com.kira.kiba.ui.common.KibaPanel
import com.kira.kiba.ui.common.SectionTitle
import com.kira.kiba.ui.common.pageContentPadding
import top.yukonga.miuix.kmp.icon.MiuixIcons
import com.kira.kiba.ui.icon.*
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.kira.kiba.ui.material.KibaGlassDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.widget.Toast

/**
 * 插件管理页（设置 → 插件 → 进入本页）。
 *
 * 设计口径（沿用 Kiba 现有 miuix preference / KibaPanel 语言，不另起设计系统）：
 * - 顶部单一主操作「安装插件」（.zip），空列表也有明确引导文案；
 * - 每张插件卡：名称 + 官方/社区标识 + 版本号 + 启用开关 + 删除入口；
 *   下方显示插件说明（缺失则留空，不编造）与申请的入口位置（可读标签，未知 key 原样展示）；
 * - 删除为破坏性操作，二次确认后才卸载；卸载结果用计数触发重读注册表。
 *
 * 四个操作：安装 / 删除 / 启用 / 停用，全部走 [PluginLoader] 与 [AppExtensions] 既有能力，
 * 本页不引入新的业务逻辑。
 */
@Composable
fun PluginsScreen(
    scrollBehavior: ScrollBehavior,
) {
    val context = LocalContext.current
    val appCtx = context.applicationContext as android.app.Application

    var refreshTick by remember { mutableIntStateOf(0) }
    var installResult by remember { mutableStateOf<String?>(null) }
    var installOk by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Pair<String, String>?>(null) }

    val plugins = remember(refreshTick) { AppExtensions.pluginInfos() }
    val pluginPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching { PluginLoader.install(context, uri, appCtx) }.fold(
                onSuccess = { result ->
                    val info = result.info
                    installOk = true
                    installResult = if (result.upgraded) {
                        "插件「${info.name}」已升级（${result.oldVersion ?: "未知版本"} → ${info.version}）" +
                            trustSuffix(info.trusted)
                    } else {
                        "插件「${info.name}」安装成功（${info.version}）" + trustSuffix(info.trusted)
                    }
                    refreshTick++
                },
                onFailure = { e ->
                    installOk = false
                    installResult = e.message ?: "安装失败：未知错误"
                },
            )
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = pageContentPadding(withNavBar = false),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "install") {
                KibaPanel {
                    ArrowPreference(
                        title = "安装插件",
                        summary = "选择 .zip 插件包（同 id 导入即升级，配置保留）",
                        startAction = { ColoredPrefIcon(MiuixIcons.Add, KibaIconTint.PURPLE) },
                        onClick = {
                            pluginPicker.launch(
                                arrayOf(
                                    "application/zip",
                                    "application/x-zip-compressed",
                                    "application/octet-stream",
                                ),
                            )
                        },
                    )
                }
            }

            item(key = "installed_title") { SectionTitle("已安装（${plugins.size}）") }

            plugins.forEach { info ->
                item(key = "plugin_${info.id}") {
                    PluginCard(
                        id = info.id,
                        name = info.name,
                        version = info.version,
                        summary = info.summary,
                        trusted = info.trusted,
                        onDeleteRequest = { pendingDelete = info.id to info.name },
                        onEnabledChanged = { refreshTick++ },
                    )
                }
            }

            if (plugins.isEmpty()) {
                item(key = "empty") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = CardDefaults.CornerRadius,
                        insideMargin = CardDefaults.InsideMargin,
                    ) {
                        Text(
                            text = "暂无已安装的插件\n通过顶部「安装插件」选择 .zip 包导入",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }
    }

    if (installResult != null) {
        KibaGlassDialog(
            show = true,
            title = if (installOk) "插件操作成功" else "插件操作失败",
            summary = installResult!!,
            onDismissRequest = { installResult = null },
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(
                    onClick = { installResult = null },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) { Text(text = "知道了") }
            }
        }
    }

    pendingDelete?.let { (id, name) ->
        KibaGlassDialog(
            show = true,
            title = "卸载插件",
            summary = "移除「$name」，其启用状态、激活信息与配置一并删除，不可撤销。",
            onDismissRequest = { pendingDelete = null },
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(text = "取消", onClick = { pendingDelete = null })
                Spacer(Modifier.width(12.dp))
                Button(
                    onClick = {
                        runCatching { PluginLoader.uninstall(context, id) }
                        pendingDelete = null
                        refreshTick++
                    },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) { Text(text = "卸载") }
            }
        }
    }
}

/** 单张插件卡：名称/信任/版本 + 启用开关 + 删除 + 说明 + 申请的入口位置。 */
@Composable
private fun PluginCard(
    id: String,
    name: String,
    version: String,
    summary: String,
    trusted: Boolean,
    onDeleteRequest: () -> Unit,
    onEnabledChanged: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sharing by remember(id) { mutableStateOf(false) }
    var enabledTick by remember(id) { mutableIntStateOf(0) }
    val enabled = remember(enabledTick) { AppExtensions.pluginEnabled(id) }
    // 入口位置按舞萌口径展示（中二当前无插件专用入口；位置 key 本身与游戏无关）
    val placements = remember(enabledTick) {
        AppExtensions.entryPlacementsOf(id, GameType.MAIMAI)
    }

    KibaPanel {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                ColoredPrefIcon(MiuixIcons.Tune, KibaIconTint.PURPLE)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = name + if (trusted) "" else "（社区）", style = MiuixTheme.textStyles.subtitle)
                    Text(
                        text = "v$version · " + if (enabled) "已启用" else "未启用",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { want ->
                        if (want) {
                            AppExtensions.onPluginEnableRequested(id, context)
                        } else {
                            AppExtensions.onPluginDisabled(id, context)
                        }
                        enabledTick++
                        onEnabledChanged()
                    },
                )
                Spacer(Modifier.width(4.dp))
                // 分享：把已安装插件重新打包为可安装 zip 后调起系统分享窗口
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clickable(enabled = !sharing) {
                            if (sharing) return@clickable
                            sharing = true
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    runCatching { PluginLoader.buildShareZip(context, id) }
                                }
                                val file = result.getOrNull()
                                val shared = file != null && ShareService.sharePluginZip(context, file)
                                sharing = false
                                if (!shared) {
                                    val reason = result.exceptionOrNull()?.message ?: "无法调起系统分享"
                                    Toast.makeText(context, reason, Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    ColoredPrefIcon(MiuixIcons.Share, KibaIconTint.BLUE)
                }
                // 删除命中区放大到 ≥40dp（UX：触控目标不重叠、可单手点按），图标本身仍保持原有尺寸
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clickable { onDeleteRequest() },
                    contentAlignment = Alignment.Center,
                ) {
                    ColoredPrefIcon(MiuixIcons.Delete, KibaIconTint.RED)
                }
            }
            // 插件说明：没有则留空（不编造占位文案）
            if (summary.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = summary,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            // 申请的入口位置：无申请时不展示该行
            if (placements.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "入口位置：" + placements.joinToString("、") { placementLabel(it) },
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

private fun trustSuffix(trusted: Boolean): String =
    if (trusted) " · 官方签名" else " · 社区插件（功能受限）"

/** 位置 key → 可读标签；未知 key 原样展示（新插件在旧宿主上的位置也可见）。 */
private fun placementLabel(key: String): String = when (key) {
    AppExtensions.ExtEntryPlacement.ACCOUNT_SCORES -> "账户·查分器"
    AppExtensions.ExtEntryPlacement.ACCOUNT_TOOLBOX -> "账户·工具箱"
    AppExtensions.ExtEntryPlacement.CHART_DETAIL_OFFICIAL -> "谱面详情·官方"
    AppExtensions.ExtEntryPlacement.CHART_DETAIL_MAJDATA -> "谱面详情·自制"
    else -> key
}
