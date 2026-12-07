package com.kira.kiba.core.listen

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.annotations.SerializedName
import com.kira.kiba.core.agent.AgentMemory
import com.kira.kiba.core.agent.KibaLlm
import com.kira.kiba.core.agent.LlmParse
import com.kira.kiba.core.db.entity.RecordEntity
import com.kira.kiba.core.db.entity.SongWithChartsEntity
import com.kira.kiba.core.utils.SpUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Agent 智能推荐专属歌单（「听」页，仅 LLM 配置后可用）。
 *
 * ## 机制
 * 把用户口味画像（Best 40 流派分布 + 收藏列表 + Rating 水位）和一份**精选候选**
 * （本地 [SongRecommender] 打过分的曲目，带标题/曲师/流派/B40 定数）交给 LLM，
 * 让它挑出 ≤15 首并给一句推荐理由；结果 JSON 存 SP，每 `intervalHours`
 * （设置页可调，默认 24h）自动重生成。
 *
 * ## 为什么候选走本地预筛
 * 全库 1500+ 曲整包塞 prompt 既烧 token 又拉低命中率；先用本地画像把候选压到
 * ~60 首（分数序），LLM 只做「从相似候选里挑最有味的 15 首」这一层精致活。
 */
object AgentPlaylist {

    private const val TAG = "AgentPlaylist"

    /** 解析失败后原地重试的次数（不含首次）。 */
    private const val PARSE_RETRIES = 2

    private val gson = Gson()

    /** SP 里的一条 Agent 歌单。 */
    data class Saved(
        /** 曲目 id 列表（已按推荐顺序排好，均在曲库内）。 */
        @SerializedName("ids") val ids: List<Int>,
        /** 每首歌的一句推荐理由（index 对齐 ids；可能少于 ids）。 */
        @SerializedName("reasons") val reasons: List<String> = emptyList(),
        /** 歌单总导语（3.x 起为 2~4 句的编辑导语；旧版存档为一句推荐语，展示侧原样兼容）。 */
        @SerializedName("summary") val summary: String = "",
        /** 歌单名（封面主标题）。 */
        @SerializedName("name") val name: String = "",
        /** 封面 PNG 绝对路径（由 [PlaylistCover] 模板渲染；空 = 尚未生成）。 */
        @SerializedName("coverPath") val coverPath: String = "",
        /** 封面色调关键词（模型给的 mood）。 */
        val mood: String = "",
        /** 封面页脚短标签。 */
        val coverTags: List<String> = emptyList(),
    ) {
        val isEmpty: Boolean get() = ids.isEmpty()
    }

    /**
     * 当前保存的 Agent 歌单（无 / 解析失败 / 内容为空都返回 null）。
     *
     * **手写逐字段解析，不用 `gson.fromJson(json, Saved::class.java)`** —— 旧版的坑：
     * Gson 走 Unsafe 分配、不执行 Kotlin 构造器，v2.5 的 JSON 缺 `summary` / `reasons`
     * 时读出来是 `null` 而非默认空值，迁移路径上 `summary.ifBlank {}` 直接 NPE 闪退。
     * 这里每个字段都自己兜底，多脏的旧数据都能读成一个合法对象。
     */
    fun load(): Saved? = parseSaved(SpUtil.getAgentPlaylistJson())

    /**
     * 解析旧键里的歌单 JSON（纯函数，便于单测）。
     *
     * **手写逐字段解析，不用 `gson.fromJson(json, Saved::class.java)`** —— 旧版的坑：
     * Gson 走 Unsafe 分配、不执行 Kotlin 构造器，v2.5 的 JSON 缺 `summary` / `reasons`
     * 时读出来是 `null` 而非默认空值，迁移路径上 `summary.ifBlank {}` 直接 NPE 闪退。
     * 这里每个字段都自己兜底，多脏的旧数据都能读成一个合法对象。
     */
    internal fun parseSaved(json: String): Saved? {
        if (json.isBlank()) return null
        val root = runCatching { JsonParser.parseString(json) }.getOrNull() ?: return null
        if (!root.isJsonObject) return null
        val obj = root.asJsonObject
        val ids = obj.arrayOf("ids").mapNotNull { it.asIntOrNull() }
        // 没有曲目 id 的歌单没有意义，迁移时也只会生成空壳
        if (ids.isEmpty()) return null
        return Saved(
            ids = ids,
            reasons = obj.arrayOf("reasons").mapNotNull { it.asStringOrNull() },
            summary = obj.stringOrEmpty("summary"),
            name = obj.stringOrEmpty("name"),
            coverPath = obj.stringOrEmpty("coverPath"),
            mood = obj.stringOrEmpty("mood"),
            coverTags = obj.arrayOf("coverTags").mapNotNull { it.asStringOrNull() },
        )
    }

    /**
     * 从曲库实体 + 成绩 + 收藏直接生成专属歌单（听页一键入口）。
     * 内部完成画像提取（流派分布 / 收藏名 / Rating）与本地预筛，再调 [refresh]。
     */
    suspend fun refreshWithProfile(
        context: android.content.Context,
        songs: List<SongWithChartsEntity>,
        records: List<RecordEntity>,
        favoriteIds: List<String>,
    ): Saved {
        val (candidates, genreProfile, favTitles) = buildProfileCandidates(songs, records, favoriteIds)
        return refresh(context, candidates, genreProfile, favTitles, null)
    }

    /**
     * 按用户要求生成专属歌单（听页「按需求生成」入口）。
     *
     * 与 [refreshWithProfile] 的区别：除画像预筛候选外，还会**整库搜索要求里点名的
     * 曲师 / 曲目 / 流派**，命中的歌直接进候选（带 ★ 标记、排在最前）——
     * 用户点名「要某曲师的歌」时不受 60 首画像预筛范围限制。
     * 要求原文一并交给 LLM 作最高优先级约束。
     */
    suspend fun refreshWithRequirements(
        context: android.content.Context,
        requirement: String,
        songs: List<SongWithChartsEntity>,
        records: List<RecordEntity>,
        favoriteIds: List<String>,
    ): Saved {
        val req = requirement.trim()
        check(req.isNotBlank()) { "要求不能为空" }

        // ── 点名匹配（整库）：要求文本里出现的曲师（分段匹配）/ 曲名 / 流派 → 进候选 ──
        // 曲师名常带合作分段（「A×B」「A feat. B」「A vs. B」），按分段任一命中即算点名；
        // 曲名 / 流派要求全文精确包含（保守匹配，避免两字误命中泛洪候选）。
        val named = songs.filter { swc ->
            val artistHit = swc.songData.artist.split(ARTIST_SEPARATORS).any { part ->
                val p = part.trim()
                p.length >= 2 && req.contains(p, ignoreCase = true)
            }
            val titleHit = swc.songData.title.length >= 2 && req.contains(swc.songData.title, ignoreCase = true)
            val genreHit = swc.songData.genre.isNotBlank() &&
                req.contains(swc.songData.genre, ignoreCase = true)
            artistHit || titleHit || genreHit
        }.take(30)

        val (profileCandidates, genreProfile, favTitles) = buildProfileCandidates(songs, records, favoriteIds)
        val namedIds = named.map { it.songData.id }.toSet()
        val masterDs = songs.associate { swc ->
            swc.songData.id to swc.charts.filter { it.difficultyType.ordinal == 3 }
                .minOfOrNull { it.ds }
        }
        val playedIds = records.groupBy { it.songId }.keys
        val namedCandidates = named.map { swc ->
            Profile(
                id = swc.songData.id,
                title = swc.songData.title,
                artist = swc.songData.artist,
                genre = swc.songData.genre,
                ds = masterDs[swc.songData.id],
                played = swc.songData.id in playedIds,
                named = true,
            )
        }
        val merged = namedCandidates + profileCandidates.filterNot { it.id in namedIds }
        return refresh(context, merged, genreProfile, favTitles, null, req)
    }

    /** 曲师名的合作分段分隔符：× / feat. / vs. / & / 、 / ， / , / / / ; / ； / | / 独立 x。 */
    private val ARTIST_SEPARATORS = Regex(
        """(?i)\s*(?:×|feat\.|vs\.|&|、|，|,|/|;|；|\|| x )\s*""",
    )

    /**
     * 画像候选构建（[refreshWithProfile] 与按需求生成共用）：
     * 流派画像 + 收藏名 + [SongRecommender] 预筛 60 首。
     */
    private suspend fun buildProfileCandidates(
        songs: List<SongWithChartsEntity>,
        records: List<RecordEntity>,
        favoriteIds: List<String>,
    ): Triple<List<Profile>, String, List<String>> {
        // 成绩 ra 取每首歌最高（跨难度去重），构造轻量成绩
        val bestBySong = records.groupBy { it.songId }.mapValues { (_, rs) -> rs.maxOf { it.ra } }
        val genreOf = songs.associate { it.songData.id to it.songData.genre }

        // 流派画像：Best 40（ra 降序前 40 的歌按流派计数）
        val genreCount = LinkedHashMap<String, Int>()
        records.groupBy { it.songId }
            .mapValues { (_, rs) -> rs.maxOf { it.ra } }
            .toList().sortedByDescending { it.second }.take(40)
            .forEach { (songId, _) ->
                genreOf[songId]?.takeIf { it.isNotBlank() }?.let { genreCount.merge(it, 1, Int::plus) }
            }
        favoriteIds.mapNotNull { it.toIntOrNull() }.forEach { sid ->
            genreOf[sid]?.takeIf { it.isNotBlank() }?.let { genreCount.merge(it, 1, Int::plus) }
        }
        val genreProfile = genreCount.entries.sortedByDescending { it.value }
            .take(8).joinToString(" / ") { "${it.key} ${it.value}" }

        // 本地预筛候选（复用 SongRecommender 打分，取前 60 给 LLM 精选）
        val recIds = SongRecommender.recommend(
            songs = songs.map {
                SongRecommender.SongLite(
                    it.songData.id,
                    it.songData.genre,
                    it.songData.version.toIntOrNull(),
                )
            },
            records = bestBySong.map { (sid, ra) ->
                SongRecommender.RecordLite(sid, ra, genreOf[sid].orEmpty())
            },
            favoriteIds = favoriteIds.mapNotNull { it.toIntOrNull() }.toSet(),
            seed = System.nanoTime(),
        )
        val playedIds = bestBySong.keys
        val masterDs = songs.associate { swc ->
            swc.songData.id to swc.charts.filter { it.difficultyType.ordinal == 3 }
                .minOfOrNull { it.ds }
        }
        val candidates = recIds.mapNotNull { id ->
            songs.firstOrNull { it.songData.id == id }?.let { swc ->
                Profile(
                    id = id,
                    title = swc.songData.title,
                    artist = swc.songData.artist,
                    genre = swc.songData.genre,
                    ds = masterDs[id],
                    played = id in playedIds,
                )
            }
        }
        val favTitles = favoriteIds.mapNotNull { it.toIntOrNull() }.mapNotNull { sid ->
            songs.firstOrNull { it.songData.id == sid }?.songData?.title
        }
        return Triple(candidates, genreProfile, favTitles)
    }

    /** 距上次生成是否已过期（intervalHours 来自设置页）。 */
    fun isStale(nowMs: Long = System.currentTimeMillis()): Boolean {
        val generatedAt = SpUtil.getAgentPlaylistGeneratedAt()
        if (generatedAt <= 0) return true
        val intervalMs = SpUtil.getAgentPlaylistIntervalHours() * 3_600_000L
        return nowMs - generatedAt >= intervalMs
    }

    /**
     * 调 LLM 生成专属歌单并落盘。
     *
     * @param candidates 本地预筛候选（[SongRecommender] 已按分数排好序，
     *   建议传入打分排序后的前 60 首；按需求生成时点名曲目排在最前，上限 90，UI 层负责从曲库实体转换）
     * @param genreProfile 流派画像摘要（如 "流行 12 / 东方 8 / niconico 5"）
     * @param favoriteTitles 收藏曲目名列表（截断到 30 个防止 prompt 过长）
     * @param rating 用户 Rating（冷启动/无成绩可为 null）
     * @return 保存结果；LLM 未配置/网络失败抛 [KibaLlm.LlmError]
     */
    suspend fun refresh(
        context: android.content.Context,
        candidates: List<Profile>,
        genreProfile: String,
        favoriteTitles: List<String>,
        rating: Int?,
        requirement: String? = null,
    ): Saved = withContext(Dispatchers.IO) {
        if (candidates.isEmpty()) throw IllegalStateException("曲库为空，无法生成推荐")
        check(KibaLlm.isConfigured()) { "LLM 未配置" }

        val max = SongRecommender.LIMIT
        val candidateLines = candidates.take(90).mapIndexed { i, c ->
            val parts = mutableListOf("${i + 1}. ${c.title} / ${c.artist} / ${c.genre}")
            c.ds?.let { parts.add("定数$it") }
            if (c.played) parts.add("已打过")
            if (c.named) parts.add("★用户点名")
            parts.joinToString(" ")
        }
        val system = buildString {
            append("你是音乐游戏 maimai DX 的私人 DJ。根据玩家画像从候选里挑出最值得听的 ")
            append(max)
            append(" 首乐曲，做成一张专属歌单。\n")
            append("规则：\n")
            append("1. 只能从候选里选，数量 5~").append(max).append(" 首；\n")
            append("2. 兼顾口味延续与新鲜感：多数贴合画像，少量跳出舒适区；\n")
            append("3. 每首给不超过 20 字的中文推荐理由；理由必须描述**这首曲子本身**：" )
            append("结合它的标题 / 曲师 / 流派 / 节奏 / 气质来写，严禁把某首歌的介绍词张冠李戴到另一首不相关的歌上；")
            append("输出前逐条复核 reasons 与 picks 一一对应（reasons[i] 说的是 picks[i] 那首），对不上的宁可重写；\n")
            append("4. summary 是写给听者的**歌单总导语**（类似 App Store 专栏推荐的编辑导语）：")
            append("2~4 句、150 字以内，完整交代三件事——歌单的整体特色与气质、选曲思路")
            append("（这批曲子和玩家画像 / 明确要求的契合点在哪）、以及用户导向（适合在什么心情 / 场景下听），")
            append("不要只写一句话敷衍；\n")
            append("5. 严格输出 JSON：{\"summary\":\"歌单总导语\",")
            append("\"cover\":{\"title\":\"封面主标题\",\"subtitle\":\"封面副标题\",\"mood\":\"情绪词\",\"tags\":[\"短标签\"]},")
            append("\"reasons\":[\"理由1\",\"理由2\",...],\"picks\":[1,2,...]}，")
            append("picks 是候选序号（从 1 开始），reasons 与 picks 一一对应；不要输出 JSON 以外内容。\n")
            append("cover 是封面设计字段，必须填：title ≤ 12 字、subtitle ≤ 24 字、")
            append("mood 从「夜行 / 清晨 / 热血 / 静谧 / 赛博 / 复古 / 海洋 / 甜梦」里选一个最贴合歌单气质的词，" )
            append("tags 给 2~3 个短标签（每个 ≤ 4 字）。")
            // 用户对本次生成的明确要求（按需求生成入口）：最高优先级，与画像冲突时以要求为准
            requirement?.trim()?.takeIf { it.isNotBlank() }?.let {
                append("\n本次生成有用户的明确要求，**最高优先级**（画像与它冲突时以要求为准）：\n")
                append(it).append("\n")
                append("候选里带 ★用户点名 标记的是按这个要求补进来的曲目，优先从中挑选；")
                append("若候选不足以满足要求，可在剩余候选里合理补齐。\n")
            }
            // 长期记忆里用户自己声明的口味 / 雷点，比统计出来的流派分布更权威
            AgentMemory.promptBlock().takeIf { it.isNotBlank() }?.let {
                append("\n若上面的长期记忆提到这个人的口味偏好或明确排斥，选曲时优先贴合它。\n")
                append(it)
            }
        }
        val user = buildString {
            append("玩家画像：")
            rating?.let { append("Rating $it；") }
            append("流派分布：").append(genreProfile.ifBlank { "暂无成绩" }).append("\n")
            append("收藏曲目：").append(favoriteTitles.take(30).joinToString("、").ifBlank { "暂无" }).append("\n")
            append("候选（序号. 标题 / 曲师 / 流派 / [定数] / [已打过]）：\n")
            append(candidateLines.joinToString("\n"))
        }

        // ── 生成 + 解析：解析失败立刻原地重新生成 ──
        // 模型偶尔会在 JSON 前后带解释文字、输出截断或 picks 全越界；旧版直接把异常
        // 打穿给 UI（Toast「生成失败」/自动续生成静默失败），用户只能手动再点一次。
        // 这里收到坏输出后立刻把对话续下去：坏输出以 assistant 角色回填、追加一条
        // 纠正指令要求严格重出 JSON（已能读出的封面主题点名保持），共 PARSE_RETRIES 次。
        var saved: Saved? = null
        var lastRaw = ""
        var lastTheme: String? = null
        var lastReason = ""
        repeat(PARSE_RETRIES + 1) { attempt ->
            val result = KibaLlm.chat(
                buildList {
                    add(KibaLlm.Message.system(system))
                    add(KibaLlm.Message.user(user))
                    if (attempt > 0 && lastRaw.isNotBlank()) {
                        add(KibaLlm.Message.assistant(lastRaw))
                        add(KibaLlm.Message.user(buildString {
                            append("你上一次的输出无法解析（")
                            append(lastReason)
                            append("），已丢弃。请立刻重新生成一张专属歌单，")
                            append("理由必须与所选曲目一一对应（reasons[i] 描述 picks[i] 那首，严禁张冠李戴），")
                            lastTheme?.let { append("整体气质与主题保持「$it」不变，") }
                            append("严格只输出符合规则的 JSON，不要输出 JSON 以外的任何内容。")
                        }))
                    }
                },
                maxTokens = 1600,
            ).getOrThrow()
            lastRaw = result.text
            val parsed = parse(result.text, candidates)
            lastTheme = parsed.theme.ifBlank { lastTheme }
            if (parsed.saved != null) {
                saved = parsed.saved
                return@repeat
            }
            lastReason = parsed.failReason
            Log.w(TAG, "agent playlist parse failed (attempt ${attempt + 1}): $lastReason")
        }
        val finalSaved = saved ?: throw IllegalStateException("歌单输出无法解析：$lastReason")
        val generatedAt = System.currentTimeMillis()

        // ── 封面：**每次生成歌单都必须过这道模板**（PlaylistCover）──
        // 模板保证中文可读性与版式稳定；模型只负责填 title/subtitle/mood/tags。
        // 渲染是 1080×1080 位图 + PNG 编码，必须离开主线程（调用方通常在主线程 resume）。
        val coverSpec = PlaylistCover.Spec(
            title = finalSaved.name.ifBlank { finalSaved.summary.take(12) }.ifBlank { "专属歌单" },
            subtitle = finalSaved.summary,
            mood = finalSaved.mood,
            tags = finalSaved.coverTags,
            songCount = finalSaved.ids.size,
        )
        val cover = withContext(Dispatchers.IO) {
            PlaylistCover.render(context, coverSpec, generatedAt.toString())
        }
        val withCover = finalSaved.copy(coverPath = cover?.absolutePath.orEmpty())

        // 落两份：旧键只留「最近一份」兼容旧版本读取；历史存档供「畅听」页展示。
        // 这一步若失败，刚画好的封面就成了**没有任何歌单引用**的孤儿文件 ——
        // 立刻删掉再抛，别把它留在磁盘上等下一次清理（用户会看到一张找不到的歌单封面）。
        try {
            SpUtil.setAgentPlaylistJson(gson.toJson(withCover), generatedAt)
            AgentPlaylistStore.add(
                AgentPlaylistStore.Item(
                    id = generatedAt.toString(),
                    name = coverSpec.title,
                    summary = withCover.summary,
                    ids = withCover.ids,
                    reasons = withCover.reasons,
                    coverPath = withCover.coverPath,
                    mood = withCover.mood,
                    createdAt = generatedAt,
                ),
            )
        } catch (t: Throwable) {
            PlaylistCover.delete(cover)
            throw t
        }
        withCover
    }

    /** 单次解析结果：[saved] 为 null 表示本轮失败（[failReason] 说明原因），[theme] 是尽力读出的封面主题。 */
    internal data class Parsed(
        val saved: Saved?,
        val theme: String,
        val failReason: String,
    )

    /**
     * 解析 LLM 输出：宽容处理围栏代码块 / 散文包裹 / 非法序号；picks 与 reasons 对齐截断。
     *
     * **不抛异常**——失败以 [Parsed.saved] = null + [Parsed.failReason] 返回，由 [refresh]
     * 的重试循环接手（立刻原地重新生成）。能读出的封面主题（mood / 封面标题）即使选曲失败
     * 也照样带回，供重试时点名保持主题。
     */
    internal fun parse(content: String, candidates: List<Profile>): Parsed {
        val cleaned = content
            .replace("```json", "", ignoreCase = true)
            .replace("```", "")
            .trim()
        val root = extractJsonObject(cleaned)
            ?: return Parsed(null, themeFromRaw(cleaned), "输出不是合法 JSON")

        val summary = root.get("summary")?.takeIf { !it.isJsonNull }?.asString ?: ""
        val reasons = root.getAsJsonArray("reasons")?.mapNotNull {
            runCatching { it.asString }.getOrNull()
        } ?: emptyList()
        val picks = root.getAsJsonArray("picks")?.mapNotNull {
            runCatching { it.asInt }.getOrNull()
        } ?: emptyList()

        // 封面字段：模型偶尔漏字段/写错类型，全部按「取不到就空」处理，
        // 空值由 PlaylistCover 兜底（默认配色 + summary 当标题），不让整张歌单失败
        val cover = root.getAsJsonObject("cover")
        val coverTitle = cover?.get("title")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
        val coverMood = cover?.get("mood")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
        val coverTags = cover?.getAsJsonArray("tags")?.mapNotNull {
            runCatching { it.asString }.getOrNull()
        }.orEmpty()
        val theme = coverMood.ifBlank { coverTitle }.ifBlank { summary.take(12) }

        // 序号 → 曲目 id：候选序号从 1 起；越界丢弃，去重保序。
        // picks 为空 / 全越界生成的空歌单没有意义（读取侧也会当 null），同样按失败处理。
        val ids = picks.mapNotNull { n ->
            candidates.getOrNull(n - 1)?.id
        }.distinct()
        if (ids.isEmpty()) {
            return Parsed(null, theme, if (picks.isEmpty()) "缺少 picks 数组" else "picks 全部越界")
        }
        return Parsed(
            saved = Saved(
                ids = ids,
                reasons = reasons,
                summary = summary,
                name = coverTitle.ifBlank { summary.take(12) },
                mood = coverMood,
                coverTags = coverTags,
            ),
            theme = theme,
            failReason = "",
        )
    }

    /** 从可能带散文的输出里抠出完整 JSON 对象；找不到返回 null。 */
    private fun extractJsonObject(cleaned: String): com.google.gson.JsonObject? {
        runCatching { return JsonParser.parseString(cleaned).asJsonObject }
        // 散文包裹是模型最常见的失败形态：JSON 前后带解释文字。用括号配对把
        // 候选块抠出来，从长到短试（完整 JSON 比嵌套片段长），第一个可解析的就用。
        return LlmParse.findJsonBlocks(cleaned)
            .map { (s, e) -> cleaned.substring(s, e) }
            .sortedByDescending { it.length }
            .firstNotNullOfOrNull { block ->
                runCatching { JsonParser.parseString(block).asJsonObject }.getOrNull()
            }
    }

    /** 整段输出都解析不了时的兜底主题：抓 mood 关键词或截开头，让重试指令有主题可依。 */
    private fun themeFromRaw(cleaned: String): String {
        val moods = listOf("夜行", "清晨", "热血", "静谧", "赛博", "复古", "海洋", "甜梦")
        return moods.firstOrNull { it in cleaned } ?: cleaned.take(12)
    }

    /** 候选条目（UI 层从曲库实体 + 画像转换）。 */
    data class Profile(
        val id: Int,
        val title: String,
        val artist: String,
        val genre: String,
        /** MASTER 定数（让 LLM 知道难度水位），可空。 */
        val ds: Double?,
        /** 是否已有成绩（帮 LLM 区分「回味」与「尝新」）。 */
        val played: Boolean,
        /** true = 按用户要求点名补进来的曲目（prompt 里打 ★ 标记，优先挑选）。 */
        val named: Boolean = false,
    )
}
