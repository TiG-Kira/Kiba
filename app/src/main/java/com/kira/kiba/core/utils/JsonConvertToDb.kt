package com.kira.kiba.core.utils

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.reflect.TypeToken
import com.kira.kiba.core.db.entity.AliasEntity
import com.kira.kiba.core.db.entity.ChartEntity
import com.kira.kiba.core.db.entity.ChartStatsEntity
import com.kira.kiba.core.db.entity.RecordEntity
import com.kira.kiba.core.db.entity.SongDataEntity
import com.kira.kiba.core.model.ChartsResponse
import com.kira.kiba.core.model.DifficultyType
import com.kira.kiba.core.model.SongData

object JsonConvertToDb {
    fun convertSongData(list: List<SongData>): ConversionResult {
        val songList = list.map { song ->
            SongDataEntity(
                song.id.toInt(),
                song.title,
                song.title_kana,
                song.basic_info.artist,
                song.basic_info.image_url,
                song.basic_info.genre,
                song.basic_info.catcode,
                song.basic_info.bpm,
                song.basic_info.from,
                song.type,
                song.basic_info.version,
                song.basic_info.is_new,
                song.basic_info.kanji,
                song.basic_info.comment,
                song.basic_info.buddy,
                song.releaseDate.orEmpty()
            )
        }

        val chartList = list.flatMap { song ->
            song.charts.mapIndexed { i, chart ->
                val difficultyType = getDifficultyType(song.basic_info.genre, i)

                val notes = chart.notes
                val totalNotes = notes.sum()

                val (note1, note2, note3, note4, note5) = when (song.type) {
                    Constants.CHART_TYPE_SD -> listOf(notes[0], notes[1], notes[2], 0, notes[3])
                    else -> listOf(notes[0], notes[1], notes[2], notes[3], notes[4])
                }

                ChartEntity(
                    0,
                    song.id.toInt(),
                    difficultyType,
                    song.type,
                    song.ds[i],
                    song.old_ds.getOrNull(i),
                    song.level[i],
                    chart.charter,
                    note1,
                    note2,
                    note3,
                    note4,
                    note5,
                    totalNotes
                )
            }
        }


        // 三源（水鱼 / 落雪 / DX Rating）别名合并后统一去重：同一曲目下重复别名只入库一条。
        // 大小写与空白归一化去重，但保留首次出现的原文（别名大小写有语义，如 "cmw"）。
        val aliasList = list.flatMap { song ->
            val seen = HashSet<String>()
            val songId = song.id.toInt()
            (song.alias.orEmpty()).mapNotNull { raw ->
                val key = raw.trim().lowercase()
                if (key.isEmpty() || !seen.add(key)) null
                else AliasEntity(0, songId, raw.trim())
            }
        }

        return ConversionResult(songList, chartList, aliasList)
    }

    fun convertRecord(json: JsonElement): List<RecordEntity> {
        val gson = Gson()
        val type = object : TypeToken<List<RecordEntity>>() {}.type
        return gson.fromJson(json, type)
    }

    fun convertChatStats(response: ChartsResponse): List<ChartStatsEntity> {
        return response.charts.flatMap { id ->
            id.value.mapIndexed { index, it ->
                ChartStatsEntity(
                    0,
                    id.key.toInt(),
                    it.cnt,
                    it.diff,
                    index,
                    it.fitDiff,
                    it.avg,
                    it.avgDx,
                    it.stdDev,
                    it.dist,
                    it.fcDist
                )
            }
        }
    }


    private fun getDifficultyType(genre: String, index: Int): DifficultyType {
        return if (genre == Constants.GENRE_UTAGE) {
            when (index) {
                0 -> DifficultyType.UTAGE
                1 -> DifficultyType.UTAGE_PLAYER2
                else -> DifficultyType.UNKNOWN
            }
        } else {
            when (index) {
                0 -> DifficultyType.BASIC
                1 -> DifficultyType.ADVANCED
                2 -> DifficultyType.EXPERT
                3 -> DifficultyType.MASTER
                4 -> DifficultyType.REMASTER
                else -> DifficultyType.UNKNOWN
            }
        }
    }

    data class ConversionResult(
        val songs: List<SongDataEntity>,
        val charts: List<ChartEntity>,
        val aliases: List<AliasEntity>
    )
}