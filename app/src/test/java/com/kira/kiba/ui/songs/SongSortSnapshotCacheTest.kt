package com.kira.kiba.ui.songs

import com.kira.kiba.core.model.SongSortMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 曲目排序快照缓存：命中条件（源列表引用 + 排序方式 + 标签）与失效行为。 */
class SongSortSnapshotCacheTest {

    @Test
    fun `同一源列表与排序方式命中缓存`() {
        val cache = SongSortSnapshotCache<String>()
        val source = listOf("b", "a")
        val sorted = listOf("a", "b")
        assertNull(cache.peek(source, SongSortMode.TITLE_ASC))
        cache.publish(source, SongSortMode.TITLE_ASC, sorted)
        assertEquals(sorted, cache.peek(source, SongSortMode.TITLE_ASC))
    }

    @Test
    fun `排序方式 标签或列表实例变化时不命中`() {
        val cache = SongSortSnapshotCache<String>()
        val source = listOf("b", "a")
        cache.publish(source, SongSortMode.TITLE_ASC, listOf("a", "b"), tag = "groupA")
        assertEquals(listOf("a", "b"), cache.peek(source, SongSortMode.TITLE_ASC, tag = "groupA"))
        assertNull(cache.peek(listOf("b", "a"), SongSortMode.TITLE_ASC, tag = "groupA"))
        assertNull(cache.peek(source, SongSortMode.DEFAULT, tag = "groupA"))
        assertNull(cache.peek(source, SongSortMode.TITLE_ASC, tag = "groupB"))
    }

    @Test
    fun `clear 后失效`() {
        val cache = SongSortSnapshotCache<String>()
        val source = listOf("b", "a")
        cache.publish(source, SongSortMode.TITLE_ASC, listOf("a", "b"))
        cache.clear()
        assertNull(cache.peek(source, SongSortMode.TITLE_ASC))
    }
}
