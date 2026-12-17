package com.kira.kiba.core.data

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * dxrating 在线快照转换的回归测试（v4.4.1）。
 *
 * 故障现场：dxrating dxdata 里 MAGiCAL 54 首新曲有 51 首的谱面**没有 internalId**
 * （只有 `dsht_…` 稳定谱面 id）。旧转换器以「无任何带 internalId 的谱面」为由整曲跳过，
 * 于是「显示超前谱面信息」开启也拿不到最新版本曲。修法：按 dsng 曲 id 分配合成 id 段。
 */
class DxRatingSnapshotTest {

    private fun song(songId: String, internalIds: List<Int>): JsonObject = JsonObject().apply {
        addProperty("id", songId)
        addProperty("title", "测试曲")
        add("sheets", JsonArray().apply {
            internalIds.forEach { id ->
                add(JsonObject().apply { addProperty("internalId", id) })
            }
        })
    }

    @Test
    fun `MAGiCAL 新曲无 internalId 时分配合成 id 而非被丢弃`() {
        val used = HashSet<Int>()
        val ids = DxRatingInfo.songIdsFromDxData(song("dsng_magical_new", emptyList()), used)

        assertEquals(1, ids.size)
        assertTrue("合成 id 应落在 3,000,000+ 段，实际 ${ids[0]}", ids[0] in 3_000_000 until 3_500_000)
        assertTrue("合成 id 应登记占用，避免同批转换重号", ids[0] in used)
        assertTrue(
            "叠加虚拟曲基址后仍应是安全 id，实际 ${DxRatingInfo.VIRTUAL_ID_BASE + ids[0]}",
            DxRatingInfo.VIRTUAL_ID_BASE + ids[0] > DxRatingInfo.VIRTUAL_ID_BASE,
        )
    }

    @Test
    fun `同一 dsng 曲 id 分配稳定且冲突时顺延`() {
        val first = DxRatingInfo.syntheticSongId("dsng_magical_new", HashSet())
        val second = DxRatingInfo.syntheticSongId("dsng_magical_new", HashSet())
        assertEquals(first, second)

        val occupied = HashSet<Int>().apply { add(first) }
        val shifted = DxRatingInfo.syntheticSongId("dsng_magical_new", occupied)
        assertEquals(first + 1, shifted)
        assertNotEquals(first, shifted)
    }

    @Test
    fun `已有 internalId 的曲目保持真实 id 口径`() {
        val used = HashSet<Int>()
        val ids = DxRatingInfo.songIdsFromDxData(song("dsng_old", listOf(397, 10397, 397)), used)

        assertEquals(listOf(397, 10397), ids)
        assertTrue(used.isEmpty())
    }
}
