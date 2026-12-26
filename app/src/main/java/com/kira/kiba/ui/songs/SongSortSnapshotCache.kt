package com.kira.kiba.ui.songs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.kira.kiba.core.db.entity.ChuniSongWithCharts
import com.kira.kiba.core.db.entity.SongWithChartsEntity
import com.kira.kiba.core.model.SongSortMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * 曲目排序 / 预处理的进程级快照缓存。
 *
 * 曲目页被二级页覆盖后会从组合中销毁，返回时重新组合。若每次都在主线程重排
 * 全量曲库（上千首歌 × 每首多张谱面），返回那一帧会被排序阻塞，表现为明显卡顿。
 * 这里保留最近一次「源列表实例 + 排序方式 + 分组标签」对应的结果：
 * - 同一源列表返回时首帧直接命中，零计算；
 * - 源列表 / 排序变化时在 [Dispatchers.Default] 后台计算，不阻塞 UI。
 *
 * 缓存实例必须是进程级单例（object / 顶层 val），不能 remember 在页面里。
 */
class SongSortSnapshotCache<T> {
    private data class Entry<T>(
        val source: List<T>,
        val mode: SongSortMode,
        val tag: Any?,
        val result: List<T>,
    )

    @Volatile
    private var entry: Entry<T>? = null

    /**
     * 取缓存结果。源列表按**引用**比较（`===`）：Room 推送的新列表实例或切换
     * 查询后自然失效，不做上万首歌的深比较。
     */
    fun peek(source: List<T>, mode: SongSortMode, tag: Any? = null): List<T>? {
        val e = entry ?: return null
        return if (e.mode == mode && e.tag == tag && e.source === source) e.result else null
    }

    fun publish(
        source: List<T>,
        mode: SongSortMode,
        result: List<T>,
        tag: Any? = null,
    ) {
        entry = Entry(source, mode, tag, result)
    }

    fun clear() {
        entry = null
    }
}

/** 列表引用包装：给 remember / LaunchedEffect 做 key，避免按内容深比较整个曲库。 */
private class ListIdentityKey(private val source: List<*>) {
    override fun equals(other: Any?): Boolean =
        other is ListIdentityKey && other.source === source

    override fun hashCode(): Int = System.identityHashCode(source)
}

/**
 * 在后台对曲目列表做排序 / 过滤预处理，并缓存最近一次结果。
 *
 * - [source] 未变且命中 [cache]：首帧直接返回上次结果，返回曲目页不重算；
 * - 未命中：首帧用 [initial]（主列表传原列表避免空白，分组页传空表），随后在
 *   [Dispatchers.Default] 计算并发布，不占用主线程；
 * - [tag] 用于同一源列表下的多种预处理（如分组页的不同分组）。
 */
@Composable
fun <T> rememberPreparedSongs(
    source: List<T>,
    mode: SongSortMode,
    cache: SongSortSnapshotCache<T>,
    tag: Any? = null,
    initial: List<T> = emptyList(),
    transform: (List<T>) -> List<T>,
): List<T> {
    val identity = remember(source) { ListIdentityKey(source) }
    val state = remember(identity, mode, tag) {
        mutableStateOf(cache.peek(source, mode, tag) ?: initial)
    }
    LaunchedEffect(identity, mode, tag) {
        val cached = cache.peek(source, mode, tag)
        if (cached != null) {
            state.value = cached
            return@LaunchedEffect
        }
        val result = withContext(Dispatchers.Default) { transform(source) }
        ensureActive()
        cache.publish(source, mode, result, tag)
        state.value = result
    }
    return state.value
}

/** 曲目主列表（舞萌）排序缓存；与分组 / 搜索缓存隔离，避免互相覆盖。 */
val MaimaiSortSnapshotCache = SongSortSnapshotCache<SongWithChartsEntity>()

/** 曲目主列表（中二节奏）排序缓存。 */
val ChuniSortSnapshotCache = SongSortSnapshotCache<ChuniSongWithCharts>()

/** 归类分组子页（舞萌）排序缓存。 */
val MaimaiGroupSortSnapshotCache = SongSortSnapshotCache<SongWithChartsEntity>()

/** 归类分组子页（中二节奏）排序缓存。 */
val ChuniGroupSortSnapshotCache = SongSortSnapshotCache<ChuniSongWithCharts>()
