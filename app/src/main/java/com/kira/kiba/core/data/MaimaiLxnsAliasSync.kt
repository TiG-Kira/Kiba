package com.kira.kiba.core.data

import android.content.Context
import android.util.Log
import com.google.gson.JsonParser
import com.kira.kiba.core.network.LxnsApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 落雪（LXNS）舞萌别名同步 —— 三源别名合并的「落雪源」。
 *
 * ## 数据源
 * 公共端点 `GET /api/v0/maimai/alias/list`（实测无需鉴权，约 75 KB）：
 * `[{"song_id": <落雪曲编号>, "aliases": ["别名", ...]}, ...]`。
 *
 * ## id 对齐（用户口径：id 对齐水鱼 / DX Rating，不跟落雪走）
 * 落雪别名用「曲编号」，本地水鱼曲库 id 体系为：标准曲 = 编号、DX 曲 = 编号 + 10000。
 * 一首曲可能同时有标准谱和 DX 谱（本地两条 SongData），别名属于曲目 → 两种本地 id
 * 只要在本地曲库存在就都挂上。落雪编号 ≥ 10000 的是宴谱（原样，本地也是 100xxx）。
 *
 * 落雪请求用 [LxnsApi] 的统一 GET（公共接口走不到个人 Key 分支时用兜底）：这里直接用
 * 独立 OkHttp 走 [LxnsApi.BASE_URL] + 公共路径，避免把绑定状态掺进来。
 */
object MaimaiLxnsAliasSync {

    private const val TAG = "MaimaiLxnsAliasSync"
    private const val PATH_ALIAS_LIST = "/maimai/alias/list"

    /** 落雪 song_id（曲编号）→ 别名列表（原始，未转本地 id）。 */
    data class RawAlias(val songId: Int, val aliases: List<String>)

    /**
     * 拉取落雪别名原始表。失败返回空表（别名是附加信息，绝不阻断曲库导入）。
     * 走 withContext(IO)，不碰主线程。
     */
    suspend fun fetch(): List<RawAlias> = withContext(Dispatchers.IO) {
        runCatching {
            val element = LxnsApi.getPublic(PATH_ALIAS_LIST)
            val arr = element.takeIf { it.isJsonArray }?.asJsonArray
                ?: (element.takeIf { it.isJsonObject }?.asJsonObject?.get("aliases")?.takeIf { it.isJsonArray }?.asJsonArray)
                ?: return@withContext emptyList()
            val result = mutableListOf<RawAlias>()
            for (el in arr) {
                val o = el.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val sid = o.get("song_id")?.takeIf { !it.isJsonNull && it.isJsonPrimitive }
                    ?.runCatching { asInt }?.getOrNull() ?: continue
                val names = o.get("aliases")?.takeIf { it.isJsonArray }?.asJsonArray
                    ?.mapNotNull { a -> a.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString }
                    .orEmpty()
                if (names.isNotEmpty()) result.add(RawAlias(sid, names))
            }
            Log.i(TAG, "lxns aliases fetched: ${result.size} songs")
            result
        }.onFailure { Log.w(TAG, "fetch lxns aliases failed", it) }.getOrDefault(emptyList())
    }

    /**
     * 落雪别名 → 本地 id 映射。
     *
     * @param localIds 本地曲库现有 id 集合（水鱼曲库 id，含 SD 编号 / DX +10000 / 宴谱）。
     * @return 本地 id → 落雪别名列表（已去重）。
     */
    fun toLocalAliases(raw: List<RawAlias>, localIds: Set<Int>): Map<Int, List<String>> {
        val result = HashMap<Int, MutableList<String>>()
        for (entry in raw) {
            // 宴谱（落雪编号 ≥ 100000）本地原样；否则同时尝试 SD 编号与 DX 编号+10000。
            val candidates = if (entry.songId >= 100000) {
                listOf(entry.songId)
            } else {
                listOf(entry.songId, entry.songId + 10000)
            }
            for (id in candidates) {
                if (id !in localIds) continue
                val list = result.getOrPut(id) { mutableListOf() }
                for (name in entry.aliases) if (name !in list) list.add(name)
            }
        }
        return result.mapValues { it.value.toList() }
    }
}
