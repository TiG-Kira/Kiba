package com.kira.kiba.ui.songs

import com.kira.kiba.core.db.entity.ChuniSongWithCharts
import com.kira.kiba.core.db.entity.SongWithChartsEntity
import com.kira.kiba.core.model.DifficultyType
import com.kira.kiba.core.model.GameType
import com.kira.kiba.core.model.SongGroupMode
import com.kira.kiba.core.model.SongVersionOrder
import com.kira.kiba.core.model.VersionReleaseGate
import com.kira.kiba.core.model.parseSongLevelValue

/**
 * 曲目列表的一个归类分组。
 *
 * @param key 分组键（版本名 / 谱师名 / 曲师名，唯一）
 * @param name 展示名（当前与 key 相同，保留字段以便后续本地化）
 * @param songIds 组内歌曲 id（用于子页面过滤）
 * @param rank 排序分值（越大越靠前）；版本分组用版本时间轴，其余分组用歌曲数
 */
data class SongGroupEntry(
    val key: String,
    val name: String,
    val songIds: List<Int>,
    val rank: Int = 0,
) {
    val count: Int get() = songIds.size
}

/**
 * 按归类方式把舞萌歌曲列表分组。
 *
 * - [SongGroupMode.VERSION] 按版本大类（`from`，如「舞萌DX 2024」「maimai GreeN」）；
 * - [SongGroupMode.LEVEL] 按等级：每个难度的等级都是归属，命中即进组（可进多组）；
 * - [SongGroupMode.CHARTER] 按 MASTER 谱师（无 MASTER 谱面或谱师为「-」的歌曲不进组）；
 * - [SongGroupMode.ARTIST] 按曲师（艺术家，空名归「—」）；
 * - [SongGroupMode.NONE] 返回空列表（调用方走平铺分支）。
 *
 * 排序：**按版本 → 版本时间轴倒序（新 → 旧）**；按等级 → 等级高 → 低（见
 * [buildLevelGroups]）；谱师 / 曲师 → 组内歌曲数降序，同数按名称排（稳定即可）。
 */
fun buildSongGroups(
    songs: List<SongWithChartsEntity>,
    mode: SongGroupMode,
    advanceSongsFirst: Boolean = true,
): List<SongGroupEntry> {
    if (mode == SongGroupMode.NONE) return emptyList()
    if (mode == SongGroupMode.LEVEL) {
        return buildLevelGroups(songs.map { it.songData.id to it.charts.map { c -> c.level } })
    }
    if (mode == SongGroupMode.VERSION) {
        return songs
            .groupBy { it.songData.from.ifBlank { UNKNOWN_VERSION } }
            // 未上线版本（如运营日前的「舞萌DX 2027」）不生成分组入口
            .filterKeys { VersionReleaseGate.isVersionVisible(it) }
            .map { (key, list) ->
                SongGroupEntry(
                    key = key,
                    name = key,
                    songIds = list.map { it.songData.id },
                    // 「超前谱面」组的位置跟开关走：居前 = 最大分值置顶，居后 = 沉底
                    rank = when {
                        key == ADVANCE_GROUP_NAME && advanceSongsFirst -> Int.MAX_VALUE
                        else -> SongVersionOrder.rank(GameType.MAIMAI, key)
                    },
                )
            }
            // 版本倒序：越新的版本越靠上（分值相同时按名字，保证稳定）
            .sortedWith(compareByDescending<SongGroupEntry> { it.rank }.thenBy { it.name })
    }
    val grouped = when (mode) {
        SongGroupMode.CHARTER -> songs.mapNotNull { song ->
            val charter = song.charts
                .firstOrNull { it.difficultyType == DifficultyType.MASTER }
                ?.charter
                ?.trim()
            if (charter.isNullOrEmpty() || charter == "-") {
                null
            } else {
                charter to song
            }
        }.groupBy({ it.first }, { it.second })
        SongGroupMode.ARTIST -> songs.groupBy { it.songData.artist.ifBlank { "—" } }
        // VERSION / LEVEL 走上面的专属分支；NONE 调用方根本不该进来
        SongGroupMode.VERSION, SongGroupMode.LEVEL, SongGroupMode.NONE -> return emptyList()
    }
    return grouped.map { (key, list) ->
        SongGroupEntry(key = key, name = key, songIds = list.map { it.songData.id })
    }.sortedWith(compareByDescending<SongGroupEntry> { it.count }.thenBy { it.name })
}

/**
 * 按归类方式把中二节奏歌曲列表分组（支持 [SongGroupMode.VERSION] / [SongGroupMode.LEVEL]）。
 *
 * 排序口径与舞萌完全一致：版本时间轴倒序（新 → 旧）；按等级则为高 → 低。
 * 中二曲库没有「MASTER 谱师 / 曲师」这两个归类的产品口径，故其余 mode 返回空。
 */
fun buildChuniSongGroups(
    songs: List<ChuniSongWithCharts>,
    mode: SongGroupMode,
): List<SongGroupEntry> {
    if (mode == SongGroupMode.LEVEL) {
        return buildLevelGroups(songs.map { it.song.id to it.charts.map { c -> c.level } })
    }
    if (mode != SongGroupMode.VERSION) return emptyList()
    return songs
        .groupBy { it.song.from.ifBlank { UNKNOWN_VERSION } }
        // 未上线版本不生成分组入口（与舞萌侧同一道闸）
        .filterKeys { VersionReleaseGate.isVersionVisible(it) }
        .map { (key, list) ->
            SongGroupEntry(
                key = key,
                name = key,
                songIds = list.map { it.song.id },
                rank = SongVersionOrder.rank(GameType.CHUNITHM, key),
            )
        }
        .sortedWith(compareByDescending<SongGroupEntry> { it.rank }.thenBy { it.name })
}

/**
 * 按等级分组（两游戏共用核心逻辑）。
 *
 * 一组 key 就是一个等级字符串（如 "13+"、"15"）。一首歌的**每个难度**都会贡献
 * 一个归属：只要任意难度的等级命中该组，这首歌就进该组——因此同一首歌会同时出现在
 * 多个等级分组（例：REMAS=15 / MAS=14+ / EXP=13+ 的曲子在 15、14+、13+ 三组都能看到）。
 *
 * @param songsWithLevels 每首歌的 (id, 该歌全部难度的等级字符串列表)
 *
 * 排序：等级高 → 低。rank 取等级的 10 倍（"13+" → 135、"14" → 140），
 * 既能区分整数级与 "+"，又能让无法解析的汉字等级（WORLD'S END，值 -1）沉底。
 */
private fun buildLevelGroups(
    songsWithLevels: List<Pair<Int, List<String>>>,
): List<SongGroupEntry> {
    val groups = linkedMapOf<String, MutableSet<Int>>()
    songsWithLevels.forEach { (songId, levels) ->
        levels.forEach { raw ->
            val key = raw.trim()
            if (key.isEmpty()) return@forEach
            groups.getOrPut(key) { linkedSetOf() }.add(songId)
        }
    }
    return groups.map { (key, ids) ->
        SongGroupEntry(
            key = key,
            name = key,
            songIds = ids.toList(),
            rank = (parseSongLevelValue(key) * 10).toInt(),
        )
    }.sortedWith(compareByDescending<SongGroupEntry> { it.rank }.thenBy { it.name })
}

/** 判断歌曲是否属于某个分组（子页面过滤用）。 */
fun songInGroup(song: SongWithChartsEntity, mode: SongGroupMode, key: String): Boolean =
    when (mode) {
        SongGroupMode.VERSION -> song.songData.from.ifBlank { UNKNOWN_VERSION } == key
        SongGroupMode.LEVEL -> song.charts.any { it.level.trim() == key }
        SongGroupMode.CHARTER ->
            song.charts.firstOrNull { it.difficultyType == DifficultyType.MASTER }
                ?.charter?.trim() == key
        SongGroupMode.ARTIST -> song.songData.artist.ifBlank { "—" } == key
        SongGroupMode.NONE -> false
    }

/** 中二节奏版的 [songInGroup]（版本 / 等级两个维度）。 */
fun chuniSongInGroup(song: ChuniSongWithCharts, mode: SongGroupMode, key: String): Boolean =
    when (mode) {
        SongGroupMode.VERSION -> song.song.from.ifBlank { UNKNOWN_VERSION } == key
        SongGroupMode.LEVEL -> song.charts.any { it.level.trim() == key }
        else -> false
    }

/** 版本名缺失时的兜底组名（与 [SongVersionOrder] 的 -1 分值一起沉到列表底部）。 */
private const val UNKNOWN_VERSION = "未知版本"

/** 超前谱面虚拟曲的分组名（与 DxRatingInfo.buildVirtualSongs 的 from 一致）。 */
private const val ADVANCE_GROUP_NAME = "超前谱面"
