package com.kira.kiba.core.data

import com.google.gson.JsonParser
import com.kira.kiba.core.model.SongSortKey
import com.kira.kiba.core.model.SongSortMode
import com.kira.kiba.core.model.sortedBySongMode
import org.junit.Assert.assertEquals
import org.junit.Test

/** 上线日期解析 / 舞萌 id 映射 / 排序键的单测（纯函数，不依赖 Android）。 */
class ReleaseDateParseTest {

    @Test
    fun `落雪舞萌曲库解析 release_date`() {
        val json = JsonParser.parseString(
            """{"songs":[
                {"id":1920,"title":"Hurtling Boys","version":24000,"release_date":"2025-03-20","difficulties":{"standard":[],"dx":[]}},
                {"id":70,"title":"ジングルベル","version":10000,"release_date":"","difficulties":{"standard":[],"dx":[]}}
            ]}"""
        )
        val dates = MaimaiLxnsSongSync.parseReleaseDates(json)
        assertEquals("2025-03-20", dates[1920])
        assertEquals(null, dates[70])
    }

    @Test
    fun `本地舞萌 id 映射落雪上线日期（DX 偏移与虚拟曲）`() {
        val dates = mapOf(1920 to "2025-03-20", 100018 to "2024-01-01")
        assertEquals("2025-03-20", SongDataSync.maimaiReleaseDateFor(1920, dates))
        assertEquals("2025-03-20", SongDataSync.maimaiReleaseDateFor(11920, dates))
        assertEquals("2025-03-20", SongDataSync.maimaiReleaseDateFor(DxRatingInfo.VIRTUAL_ID_BASE + 1920, dates))
        assertEquals("2024-01-01", SongDataSync.maimaiReleaseDateFor(100018, dates))
        assertEquals("", SongDataSync.maimaiReleaseDateFor(42, dates))
    }

    @Test
    fun `落雪中二曲库解析 release_date 含难度兜底`() {
        val json = """{"songs":[
            {"id":3,"title":"B.B.K.K.B.K.K.","release_date":"2022-09-08","difficulties":[]},
            {"id":6,"title":"Reach For The Stars","difficulties":[{"difficulty":0,"release_date":"2022-09-08"}]}
        ]}"""
        val dates = ChuniSongSync.parseReleaseDates(json)
        assertEquals("2022-09-08", dates[3])
        assertEquals("2022-09-08", dates[6])
    }

    @Test
    fun `排序键 date 字段在 compare 中生效`() {
        val a = SongSortKey(1, "A", 0.0, 0.0, "2024-01-01")
        val b = SongSortKey(2, "B", 0.0, 0.0, "2026-01-01")
        val list = listOf(a, b)
        val desc = list.sortedBySongMode(SongSortMode.RELEASE_DESC) { it }
        assertEquals(listOf(2, 1), desc.map { it.id })
        val asc = list.sortedBySongMode(SongSortMode.RELEASE_ASC) { it }
        assertEquals(listOf(1, 2), asc.map { it.id })
    }
}
