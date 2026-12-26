package com.kira.kiba.ui.songs

import com.kira.kiba.ui.common.KibaMenuItem
import com.kira.kiba.ui.common.KibaTopBarMenu
import top.yukonga.miuix.kmp.glass.GlassPopupAnchor
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.asFlow
import com.kira.kiba.core.db.AppDataBase
import com.kira.kiba.core.db.entity.ChuniSongWithCharts
import com.kira.kiba.core.db.entity.SongWithChartsEntity
import com.kira.kiba.core.model.DifficultyType
import com.kira.kiba.core.model.GameType
import com.kira.kiba.core.model.SongGroupMode
import com.kira.kiba.core.model.SongSortMode
import com.kira.kiba.core.model.sortedBySongMode
import com.kira.kiba.core.repository.ChuniSongWithChartRepository
import com.kira.kiba.core.repository.SongWithChartRepository
import com.kira.kiba.core.utils.SpUtil
import com.kira.kiba.ui.common.ChuniCoverFrame
import com.kira.kiba.ui.common.CoverFrame
import com.kira.kiba.ui.common.collectAsStateCached
import com.kira.kiba.ui.common.chuniDifficultyColor
import com.kira.kiba.ui.common.difficultyColor
import com.kira.kiba.ui.common.EmptyStateCard
import com.kira.kiba.ui.common.kibaPressScale
import com.kira.kiba.ui.common.pageContentPadding
import com.kira.kiba.ui.navigation.LocalTopBarClearance
import top.yukonga.miuix.kmp.basic.DropdownImpl
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.ListPopupDefaults
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
// 通配符导入：Regular.GridView 等为同包扩展属性，单导入 MiuixGlassIcons 无法解析
// （ChuniSongCard 同款坑，UNRESOLVED_REFERENCE 'Info' 实证）
import top.yukonga.miuix.kmp.icon.MiuixIcons
import com.kira.kiba.ui.icon.*
import com.kira.kiba.ui.icon.*
import top.yukonga.miuix.kmp.overlay.OverlayListPopup
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 归类分组子页面：展示某个版本（舞萌还有 MASTER 谱师 / 曲师）下的全部歌曲。
 *
 * 数据来源与曲目页同源（Room LiveData → Flow），仅按分组键过滤；歌曲卡复用
 * [SongCard] / [ChuniSongCard]（与曲目页平铺视图一致）。
 *
 * 显示方式（顶栏右上角菜单）：列表（默认，与曲目页平铺一致）或网格 3 / 4 列
 * （封面铺满格子 + 底部曲名，不提供 5 列——封面过小可读性差）。偏好经 [SpUtil]
 * 持久化，对所有分组生效。
 *
 * 游戏类型在**进页面那一刻**读一次：分组页只能从当前游戏的曲目列表点进来，
 * 不存在「人在子页里切游戏」的路径，所以不需要响应式；也正因为如此，只查
 * 当前游戏那套曲库，不做双份查询。
 */
@Composable
fun SongGroupScreen(
    mode: SongGroupMode,
    groupKey: String,
    scrollBehavior: ScrollBehavior,
    onSongClick: (songId: Int) -> Unit,
    onChuniSongClick: (ChuniSongWithCharts) -> Unit = {},
    /** 顶栏「显示方式」按钮唤起的菜单开关（状态由 KibaMainScreen 持有）。 */
    showDisplayPicker: Boolean = false,
    displayPickerAnchor: GlassPopupAnchor? = null,
    onDismissDisplayPicker: () -> Unit = {},
) {
    val gameType = remember { SpUtil.getGameType() }
    // 与曲目页保持同一套排序方式（分组内也按用户选的定数 / 等级 / 曲名排序）
    val sortMode = remember { SongSortMode.fromKey(SpUtil.getSongSortMode()) }
    val isChuni = gameType == GameType.CHUNITHM

    // 显示方式：SpUtil 持久化（对所有分组通用），菜单选择后立即写回
    var viewMode by remember { mutableStateOf(SpUtil.getSongGroupViewMode()) }
    var gridColumns by remember { mutableStateOf(SpUtil.getSongGroupGridColumns()) }

    // 条件组合是可接受的：isChuni 在本页生命周期内恒定（见函数注释）
    val maimaiSongs = if (isChuni) emptyList() else rememberMaimaiSongs()
    val chuniSongs = if (isChuni) rememberChuniSongs() else emptyList()

    // 过滤 + 排序同样走后台 + 进程级缓存：从歌曲详情返回分组页不卡首帧
    val groupTag = mode to groupKey
    val filteredMaimai = if (isChuni) emptyList() else rememberPreparedSongs(
        source = maimaiSongs,
        mode = sortMode,
        cache = MaimaiGroupSortSnapshotCache,
        tag = groupTag,
    ) { list ->
        list.filter { songInGroup(it, mode, groupKey) }
            .sortedBySongMode(sortMode, ::maimaiSongSortKey)
    }
    val filteredChuni = if (isChuni) rememberPreparedSongs(
        source = chuniSongs,
        mode = sortMode,
        cache = ChuniGroupSortSnapshotCache,
        tag = groupTag,
    ) { list ->
        list.filter { chuniSongInGroup(it, mode, groupKey) }
            .sortedBySongMode(sortMode, ::chuniSongSortKey)
    } else emptyList()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // 列表 / 网格统一走 LazyVerticalGrid：列表 = 1 列（与原 LazyColumn 等价），
            // 网格 = 3 / 4 列，两种视图共享同一套滚动状态与数据源。
            LazyVerticalGrid(
                columns = GridCells.Fixed(
                    if (viewMode == "grid") gridColumns.coerceIn(3, 4) else 1
                ),
                modifier = Modifier.fillMaxSize(),
                contentPadding = pageContentPadding(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isChuni) {
                    if (filteredChuni.isEmpty()) {
                        item(key = "empty", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                            EmptyStateCard(text = "这个分组下还没有歌曲")
                        }
                    } else {
                        items(items = filteredChuni, key = { "c${it.song.id}" }) { song ->
                            if (viewMode == "grid") {
                                ChuniSongGridCell(
                                    song = song,
                                    onClick = { onChuniSongClick(song) },
                                )
                            } else {
                                ChuniSongCard(song = song, onClick = { onChuniSongClick(song) })
                            }
                        }
                    }
                } else {
                    if (filteredMaimai.isEmpty()) {
                        item(key = "empty", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                            EmptyStateCard(text = "这个分组下还没有歌曲")
                        }
                    } else {
                        items(items = filteredMaimai, key = { "m${it.songData.id}" }) { song ->
                            if (viewMode == "grid") {
                                MaimaiSongGridCell(
                                    song = song,
                                    onClick = { onSongClick(song.songData.id) },
                                )
                            } else {
                                SongCard(song = song, onClick = { onSongClick(song.songData.id) })
                            }
                        }
                    }
                }
            }

            // ── 顶栏「显示方式」按钮的菜单 ──
            // 玻璃分支（高级材质开）：KibaTopBarMenu（GlassTransformPopup）从顶栏按钮
            // 形变展开，锚点由 KibaDisplayAction 的 modifier 上报；回落分支沿用 1dp
            // 透明锚点（TopEnd + 顶栏净高），OverlayListPopup 经根 Scaffold 弹层宿主渲染。
            // 必须是 overlay，不能排进网格内容，否则会把列表整体推下去一条死带。
            val displayOptions = listOf(
                KibaMenuItem(
                    text = "按列表显示",
                    icon = MiuixIcons.Sort,
                    selected = viewMode == "list",
                    onClick = {
                        viewMode = "list"
                        SpUtil.setSongGroupViewMode("list")
                        onDismissDisplayPicker()
                    },
                ),
                KibaMenuItem(
                    text = "网格 · 3 列",
                    icon = MiuixIcons.GridView,
                    selected = viewMode == "grid" && gridColumns == 3,
                    onClick = {
                        viewMode = "grid"
                        gridColumns = 3
                        SpUtil.setSongGroupViewMode("grid")
                        SpUtil.setSongGroupGridColumns(3)
                        onDismissDisplayPicker()
                    },
                ),
                KibaMenuItem(
                    text = "网格 · 4 列",
                    icon = MiuixIcons.GridView,
                    selected = viewMode == "grid" && gridColumns == 4,
                    onClick = {
                        viewMode = "grid"
                        gridColumns = 4
                        SpUtil.setSongGroupViewMode("grid")
                        SpUtil.setSongGroupGridColumns(4)
                        onDismissDisplayPicker()
                    },
                ),
            )
            // 玻璃 / 回落的决策收敛在 KibaTopBarMenu 一处，这里只提供回落内容。
            // 外面绝不能自己再写 if (anchor == null) 渲染 OverlayListPopup——两个分支
            // 会同时弹出，屏幕叠两个「显示方式」菜单。
            KibaTopBarMenu(
                show = showDisplayPicker,
                onDismissRequest = onDismissDisplayPicker,
                anchor = displayPickerAnchor,
                items = displayOptions,
                fallback = {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = LocalTopBarClearance.current)
                            .size(1.dp),
                    ) {
                        OverlayListPopup(
                            show = showDisplayPicker,
                            onDismissRequest = onDismissDisplayPicker,
                            popupPositionProvider = ListPopupDefaults.DropdownPositionProvider,
                        ) {
                            ListPopupColumn {
                                displayOptions.forEachIndexed { index, option ->
                                    DropdownImpl(
                                        item = DropdownItem(
                                            text = option.text,
                                            icon = { m ->
                                                Icon(
                                                    imageVector = option.icon ?: MiuixIcons.Sort,
                                                    contentDescription = null,
                                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                    modifier = m,
                                                )
                                            },
                                        ),
                                        optionSize = displayOptions.size,
                                        isSelected = option.selected,
                                        index = index,
                                        onSelectedIndexChange = { option.onClick() },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        }
    }
}

/**
 * 网格单曲格（舞萌）：封面铺满整格，描边按**该曲最高难度**上色（与列表卡难度口径一致），
 * 底部轻 scrim 衬白色曲名。自拼 clickable + kibaPressScale（同 GridCoverCell 口径）。
 */
@Composable
private fun MaimaiSongGridCell(
    song: SongWithChartsEntity,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    // 描边色取该曲存在的最高难度（真格有宗师按宗师算，其余取最难一档）
    val stroke = remember(song.charts) {
        song.charts.maxOfOrNull { it.difficultyType.ordinal }
            ?.let { difficultyColor(DifficultyType.entries.getOrElse(it) { DifficultyType.BASIC }) }
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .kibaPressScale(interaction)
            .clip(RoundedCornerShape(10.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        CoverFrame(
            songId = song.songData.id,
            imageUrl = song.songData.imageUrl,
            genre = song.songData.genre,
            size = maxWidth,
            strokeColor = stroke,
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(38.dp)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.5f),
                    )
                ),
        )
        Text(
            text = song.songData.title,
            style = MiuixTheme.textStyles.footnote2,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
        )
    }
}

/** 网格单曲格（中二节奏）：[ChuniCoverFrame] 封面 + 底部曲名，描边随流派。 */
@Composable
private fun ChuniSongGridCell(
    song: ChuniSongWithCharts,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    // 描边色：该曲最高难度的中二难度色（与列表卡 chip 口径一致）
    val stroke = remember(song.charts) {
        song.charts.maxOfOrNull { it.difficultyIndex }?.let { chuniDifficultyColor(it) }
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .kibaPressScale(interaction)
            .clip(RoundedCornerShape(10.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        // 中二封面按流派描边（ChuniCoverFrame 无 strokeColor 参数，走默认流派色）
        ChuniCoverFrame(
            songId = song.song.id,
            genre = song.song.genre,
            size = maxWidth,
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(38.dp)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.5f),
                    )
                ),
        )
        Text(
            text = song.song.title,
            style = MiuixTheme.textStyles.footnote2,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
        )
    }
}

/** 舞萌全量曲库（分组页只需要一份完整列表，过滤在调用方做）。 */
@Composable
private fun rememberMaimaiSongs(): List<SongWithChartsEntity> {
    val repo = remember {
        SongWithChartRepository.getInstance(AppDataBase.getInstance().songWithChartDao())
    }
    val flow = remember {
        repo.searchSongsWithCharts(
            searchText = "",
            genreList = emptyList(),
            versionList = emptyList(),
            selectLevel = null,
            sequencing = null,
            ds = null,
            isFavor = false,
            isMatchAlias = true,
            isMatchCharter = false,
            isMatchSongId = true,
        ).asFlow()
    }
    val songs by flow.collectAsStateCached(SongsListCache)
    return songs
}

/** 中二节奏全量曲库。 */
@Composable
private fun rememberChuniSongs(): List<ChuniSongWithCharts> {
    val repo = remember {
        ChuniSongWithChartRepository.getInstance(AppDataBase.getInstance().chuniSongWithChartDao())
    }
    val flow = remember {
        repo.searchChuniSongsWithCharts(searchText = "", isFavor = false).asFlow()
    }
    val songs by flow.collectAsStateCached(ChuniSongsListCache)
    return songs
}
