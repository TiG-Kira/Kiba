package com.kira.kiba.core.utils

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.kira.kiba.core.model.GameType
import com.kira.kiba.core.model.ScoreSource
import com.kira.kiba.core.model.SongGroupMode
import com.kira.kiba.core.model.SongSortMode
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object SpUtil {
    private lateinit var application: Application

    private val userInfoPrefs: SharedPreferences by lazy {
        getSharedPreferences(PREF_USER_INFO)
    }

    private val versionPrefs: SharedPreferences by lazy {
        getSharedPreferences(PREF_VERSION)
    }

    private val songInfoPrefs: SharedPreferences by lazy {
        getSharedPreferences(PREF_SONG_INFO)
    }

    private val searchHistoryPrefs: SharedPreferences by lazy {
        getSharedPreferences(PREF_SEARCH_HISTORY)
    }

    // 常量定义
    private const val PREF_USER_INFO = "userInfo"
    private const val PREF_VERSION = "version"
    private const val PREF_SONG_INFO = "songInfo"
    private const val PREF_SEARCH_HISTORY = "searchHistory"

    private const val KEY_USERNAME = "username"
    private const val KEY_PASSWORD = "password"
    private const val KEY_COOKIE = "cookie"
    private const val KEY_ACCOUNT_HISTORY = "account_history"
    private const val KEY_LAST_QUERY_LEVEL = "last_query_level"
    private const val KEY_LAST_QUERY_VERSION = "last_query_version"
    private const val KEY_DIVING_FISH_NICKNAME = "diving_fish_nickname"
    private const val KEY_DF_BOUND = "diving_fish_bound"
    private const val KEY_DF_INSTALL_ID = "diving_fish_install_id"
    private const val KEY_DF_NICKNAME_OAUTH = "diving_fish_nickname_oauth"
    private const val KEY_DF_JWT = "diving_fish_jwt"
    private const val KEY_QR_GATEWAY_USERNAME = "qr_gateway_username"
    private const val KEY_QR_GATEWAY_PASSWORD = "qr_gateway_password"
    private const val KEY_QR_GATEWAY_TOKEN = "qr_gateway_token"
    private const val KEY_QR_GATEWAY_LAST_SYNC = "qr_gateway_last_sync_at"

    private const val KEY_VERSION = "db_version"
    private const val KEY_LAST_UPDATE_TIME = "chart_stats_db_last_update_time"

    private const val KEY_SEARCH_HISTORY = "search_history"

    fun init(appContext: Application) {
        application = appContext
    }

    private fun checkInitialization() {
        if (!::application.isInitialized) {
            throw IllegalStateException("SpUtil is not initialized, please call init() method first")
        }
    }

    private fun getSharedPreferences(name: String): SharedPreferences {
        checkInitialization()
        return application.getSharedPreferences(name, Context.MODE_PRIVATE)
    }

    // ================= USER INFO =================

    fun getUserName(): String = userInfoPrefs.getString(KEY_USERNAME, "") ?: ""

    fun getPassword(): String = userInfoPrefs.getString(KEY_PASSWORD, "") ?: ""

    fun getCookie(): String = userInfoPrefs.getString(KEY_COOKIE, "") ?: ""

    fun putLoginInfo(username: String, password: String, cookie: String) {
        userInfoPrefs.edit {
            putString(KEY_USERNAME, username)
            putString(KEY_PASSWORD, password)
            putString(KEY_COOKIE, cookie)
        }
        saveAccountToHistory(username)
    }

    /** 账号历史只记用户名，密码不再落盘（历史版本曾明文存 Pair 密码，属凭据泄露面）。 */
    fun saveAccountToHistory(username: String) {
        val history = getAccountHistory().toMutableList()
        if (history.none { it.first == username }) {
            history.add(Pair(username, ""))
            userInfoPrefs.edit { putString(KEY_ACCOUNT_HISTORY, Gson().toJson(history)) }
        }
    }

    /**
     * 账号历史（用户名 + 恒为空的密码占位）。
     * 旧版本曾把明文密码写进这里，而 [saveAccountToHistory] 只在新用户名时写入、
     * 不会覆盖既有条目——残留密码会一直留在盘上，因此读取时顺手抹掉并回写一次。
     */
    fun getAccountHistory(): List<Pair<String, String>> {
        val json = userInfoPrefs.getString(KEY_ACCOUNT_HISTORY, "[]") ?: "[]"
        val type = object : TypeToken<List<Pair<String, String>>>() {}.type
        val raw: List<Pair<String, String>>? = runCatching {
            Gson().fromJson<List<Pair<String, String>>>(json, type)
        }.getOrNull()
        val stored = raw ?: emptyList()
        val cleaned = stored.map { (name, password) -> Pair(name, if (password.isEmpty()) password else "") }
        if (cleaned != stored) {
            userInfoPrefs.edit { putString(KEY_ACCOUNT_HISTORY, Gson().toJson(cleaned)) }
        }
        return cleaned
    }

    fun removeAccount(username: String) {
        val history = getAccountHistory().toMutableList()
        history.removeAll { it.first == username }
        userInfoPrefs.edit { putString(KEY_ACCOUNT_HISTORY, Gson().toJson(history)) }
    }

    fun saveLastQueryLevel(level: Float) {
        userInfoPrefs.edit { putFloat(KEY_LAST_QUERY_LEVEL, level) }
    }

    fun getLastQueryLevel(): Float = userInfoPrefs.getFloat(KEY_LAST_QUERY_LEVEL, 18f)

    fun saveLastQueryVersion(version: Int) {
        userInfoPrefs.edit { putInt(KEY_LAST_QUERY_VERSION, version) }
    }

    fun getLastQueryVersion(): Int = userInfoPrefs.getInt(KEY_LAST_QUERY_VERSION, 0)

    fun saveDivingFishNickname(nickname: String) {
        userInfoPrefs.edit { putString(KEY_DIVING_FISH_NICKNAME, nickname) }
    }

    fun getDivingFishNickname(): String {
        return userInfoPrefs.getString(KEY_DIVING_FISH_NICKNAME, "") ?: ""
    }

    // ================= DIVINGFISH OAUTH 绑定 =================

    /** 是否已完成 OAuth 绑定（水鱼服务端持有授权关系）。 */
    fun isDivingFishBound(): Boolean = userInfoPrefs.getBoolean(KEY_DF_BOUND, false)

    fun setDivingFishBound(bound: Boolean) {
        userInfoPrefs.edit { putBoolean(KEY_DF_BOUND, bound) }
    }

    /** 安装级随机 ID：OAuth subject_ref 的盐值来源，首次生成后固定。 */
    fun getDivingFishInstallId(): String {
        var id = userInfoPrefs.getString(KEY_DF_INSTALL_ID, "") ?: ""
        if (id.isBlank()) {
            id = UUID.randomUUID().toString()
            userInfoPrefs.edit { putString(KEY_DF_INSTALL_ID, id) }
        }
        return id
    }

    fun saveDivingFishOAuthNickname(nickname: String) {
        userInfoPrefs.edit { putString(KEY_DF_NICKNAME_OAUTH, nickname) }
    }

    fun getDivingFishOAuthNickname(): String =
        userInfoPrefs.getString(KEY_DF_NICKNAME_OAUTH, "") ?: ""

    /**
     * 水鱼**成绩 Rating**（Best 50 口径，本地算出的总分）。
     * 与 [getDivingFishOAuthNickname] 分开存：账户卡（「我」页查分器组）要一直显示
     * **水鱼自己的**昵称与 Rating，不能因为切到落雪源、[DivingFishAccount.state]
     * 被落雪数据覆盖就跟着变成落雪账户。
     */
    private const val KEY_DF_RATING = "diving_fish_rating"

    fun saveDivingFishRating(rating: Int) {
        userInfoPrefs.edit { putInt(KEY_DF_RATING, rating) }
    }

    fun getDivingFishRating(): Int = userInfoPrefs.getInt(KEY_DF_RATING, 0)

    // ================= DIVINGFISH 原版账号密码登录 =================

    /**
     * 原版（MaimaiData）登录方式拿到的 jwt_token：等价于用户口令的长效凭证，
     * 随请求以 `Cookie: jwt_token=xxx` 发送。仅存本机私有目录，不随备份外泄。
     */
    fun saveDivingFishJwt(jwt: String) {
        userInfoPrefs.edit { putString(KEY_DF_JWT, jwt) }
    }

    fun getDivingFishJwt(): String = userInfoPrefs.getString(KEY_DF_JWT, "") ?: ""

    /** 任一通道有效即视为已登录：OAuth 绑定（KEY_DF_BOUND）或原版 jwt。 */
    fun isDivingFishLoggedIn(): Boolean = isDivingFishBound() || getDivingFishJwt().isNotBlank()

    /**
     * 水鱼**成绩导入令牌**（网页版「个人资料」页可查看/重置）。
     *
     * 常驻本机：它是「上传钥匙」，与账号口令不同 —— 只能写成绩，不能读账号信息，
     * 且随时可在水鱼站内重置。以前只在二维码导入页的内存里用一次，用户每次导入都得
     * 重新去网页翻一遍，体验极差（用户反馈第 3 条）。
     *
     * 仍然只存在私有 SP、只在登录态页面上展示，解绑水鱼账号时一并清空。
     */
    private const val KEY_DF_IMPORT_TOKEN = "diving_fish_import_token"

    fun getDivingFishImportToken(): String =
        userInfoPrefs.getString(KEY_DF_IMPORT_TOKEN, "") ?: ""

    fun setDivingFishImportToken(token: String) {
        userInfoPrefs.edit { putString(KEY_DF_IMPORT_TOKEN, token.trim()) }
    }

    // ================= 舞萌 record 表最近来源标记 =================
    // record 表全源共用（每次刷新整表替换），直连源冷启动回灌前必须确认表里
    // 现在装的是机台数据——否则从水鱼切直连还没手动刷新时会把水鱼成绩当机台数据展示。

    private const val KEY_LAST_RECORD_SOURCE = "last_maimai_record_source"

    /** "direct" / "waterfish" / "lxns"；空 = 未知（旧版本写入，保守不回灌）。 */
    fun getLastMaimaiRecordSource(): String =
        userInfoPrefs.getString(KEY_LAST_RECORD_SOURCE, "") ?: ""

    fun setLastMaimaiRecordSource(source: String) {
        userInfoPrefs.edit { putString(KEY_LAST_RECORD_SOURCE, source) }
    }

    // ================= 二维码取数网关账号（仅存本机） =================

    fun getQrGatewayUsername(): String =
        userInfoPrefs.getString(KEY_QR_GATEWAY_USERNAME, "") ?: ""

    fun getQrGatewayPassword(): String =
        userInfoPrefs.getString(KEY_QR_GATEWAY_PASSWORD, "") ?: ""

    fun putQrGatewayCredentials(username: String, password: String) {
        userInfoPrefs.edit {
            putString(KEY_QR_GATEWAY_USERNAME, username)
            putString(KEY_QR_GATEWAY_PASSWORD, password)
        }
    }

    fun getQrGatewayToken(): String =
        userInfoPrefs.getString(KEY_QR_GATEWAY_TOKEN, "") ?: ""

    fun putQrGatewayToken(token: String) {
        userInfoPrefs.edit { putString(KEY_QR_GATEWAY_TOKEN, token) }
    }

    /** 最近一次「账号云端 → 水鱼」同步时间（毫秒；从未同步为 0）。 */
    fun getQrGatewayLastSyncAt(): Long = userInfoPrefs.getLong(KEY_QR_GATEWAY_LAST_SYNC, 0L)

    fun setQrGatewayLastSyncAt(timestampMs: Long) {
        userInfoPrefs.edit { putLong(KEY_QR_GATEWAY_LAST_SYNC, timestampMs) }
    }

    // ================= Majdata（自制谱社区）账号（仅存本机） =================

    private const val KEY_MAJDATA_USERNAME = "majdata_username"
    private const val KEY_MAJDATA_PASSWORD = "majdata_password"
    private const val KEY_MAJDATA_COOKIE = "majdata_cookie"

    fun getMajdataUsername(): String =
        userInfoPrefs.getString(KEY_MAJDATA_USERNAME, "") ?: ""

    fun getMajdataPassword(): String =
        userInfoPrefs.getString(KEY_MAJDATA_PASSWORD, "") ?: ""

    fun setMajdataUsername(username: String) {
        userInfoPrefs.edit { putString(KEY_MAJDATA_USERNAME, username) }
    }

    fun setMajdataPassword(password: String) {
        userInfoPrefs.edit { putString(KEY_MAJDATA_PASSWORD, password) }
    }

    fun getMajdataCookie(): String =
        userInfoPrefs.getString(KEY_MAJDATA_COOKIE, "") ?: ""

    fun setMajdataCookie(cookie: String) {
        userInfoPrefs.edit { putString(KEY_MAJDATA_COOKIE, cookie) }
    }

    fun clearMajdataCredentials() {
        userInfoPrefs.edit {
            putString(KEY_MAJDATA_USERNAME, "")
            putString(KEY_MAJDATA_PASSWORD, "")
            putString(KEY_MAJDATA_COOKIE, "")
        }
    }

    // ================= SONG INFO =================

    /**
     * 版本口径公告「内部等待激活」的关闭键（版本#阶段）。
     * 按 [com.kira.kiba.core.model.Best50Notice] 的版本化键判断，
     * 换版本后旧键自然不命中，公告可再次触发。
     */
    private const val KEY_B15_NOTICE_DISMISSED_KEY = "b15_notice_dismissed_key"

    fun getB15NoticeDismissedKey(): String =
        userInfoPrefs.getString(KEY_B15_NOTICE_DISMISSED_KEY, "").orEmpty()

    fun setB15NoticeDismissedKey(key: String) {
        userInfoPrefs.edit { putString(KEY_B15_NOTICE_DISMISSED_KEY, key) }
    }

    /** 当前游戏类型（舞萌 / 中二节奏），曲目页顶部分段开关的唯一真相来源。 */
    private const val KEY_GAME_TYPE = "game_type"

    fun getGameType(): GameType = GameType.fromKey(gameTypePrefs.getString(KEY_GAME_TYPE, null))

    fun setGameType(type: GameType) {
        gameTypePrefs.edit { putString(KEY_GAME_TYPE, type.key) }
    }

    /** 收藏键：中二节奏加 "chuni:" 前缀，避免两游戏 song id 撞车。 */
    private fun favKey(gameType: GameType, id: String): String =
        if (gameType == GameType.MAIMAI) id else "chuni:$id"

    fun isFavorite(id: String): Boolean = isFavorite(GameType.MAIMAI, id)

    fun setFavorite(id: String, isFav: Boolean) = setFavorite(GameType.MAIMAI, id, isFav)

    fun getFavIds(): List<String> = getFavIds(GameType.MAIMAI)

    /** 游戏感知的收藏查询（中二节奏返回去掉前缀的纯 id）。 */
    fun isFavorite(gameType: GameType, id: String): Boolean =
        songInfoPrefs.getBoolean(favKey(gameType, id), false)

    fun setFavorite(gameType: GameType, id: String, isFav: Boolean) {
        songInfoPrefs.edit { putBoolean(favKey(gameType, id), isFav) }
    }

    fun getFavIds(gameType: GameType): List<String> {
        return songInfoPrefs.all
            .filter { it.value == true }
            .keys
            .mapNotNull { key ->
                if (gameType == GameType.MAIMAI) {
                    if (key.startsWith("chuni:")) null else key
                } else {
                    key.removePrefix("chuni:").takeIf { it != key }
                }
            }
            .toList()
    }

    private val gameTypePrefs: SharedPreferences by lazy {
        getSharedPreferences("gameType")
    }

    // ================= AGENT 会话持久化 =================

    private const val KEY_AGENT_MESSAGES = "agent_messages"

    /** Agent 聊天记录（JSON 数组），重启后恢复。 */
    fun getAgentMessages(): String =
        userInfoPrefs.getString(KEY_AGENT_MESSAGES, "") ?: ""

    fun setAgentMessages(json: String) {
        userInfoPrefs.edit { putString(KEY_AGENT_MESSAGES, json) }
    }

    fun clearAgentMessages() {
        userInfoPrefs.edit { remove(KEY_AGENT_MESSAGES) }
    }

    // ================= AGENT 长期记忆 =================

    private const val KEY_AGENT_MEMORY = "agent_memory"
    private const val KEY_AGENT_MEMORY_ENABLED = "agent_memory_enabled"

    /** 长期记忆条目（JSON 数组：`List<com.kira.kiba.core.agent.AgentMemory.Item>`）。 */
    fun getAgentMemoryJson(): String =
        userInfoPrefs.getString(KEY_AGENT_MEMORY, "") ?: ""

    fun setAgentMemoryJson(json: String) {
        userInfoPrefs.edit { putString(KEY_AGENT_MEMORY, json) }
    }

    /**
     * 是否把长期记忆注入对话。默认开启：关掉只是「不注入」，条目照旧保留在本地，
     * 重新打开就能继续用（不是销毁开关）。
     */
    fun isAgentMemoryEnabled(): Boolean =
        userInfoPrefs.getBoolean(KEY_AGENT_MEMORY_ENABLED, true)

    fun setAgentMemoryEnabled(enabled: Boolean) {
        userInfoPrefs.edit { putBoolean(KEY_AGENT_MEMORY_ENABLED, enabled) }
    }

    // ================= 舞萌 Rating 历史曲线 =================

    private const val KEY_MAIMAI_RATING_HISTORY = "maimai_rating_history"

    /**
     * 舞萌 DX Rating 更新历史（JSON 数组：`List<RatingHistory.Entry>`）。
     * 只在 Rating 实际发生变化时追加（见 [com.kira.kiba.core.account.RatingHistory.record]）。
     */
    fun getMaimaiRatingHistoryJson(): String =
        userInfoPrefs.getString(KEY_MAIMAI_RATING_HISTORY, "") ?: ""

    fun setMaimaiRatingHistoryJson(json: String) {
        userInfoPrefs.edit { putString(KEY_MAIMAI_RATING_HISTORY, json) }
    }

    /**
     * 按「游戏 × 查分器」分桶的 Rating 历史（JSON 对象：`Map<String, List<RatingHistory.Entry>>`）。
     *
     * 新键而不是改旧键：旧 JSON 是数组、新的是对象，混读会解析失败；
     * 旧键留着只为一次性迁移（见 [com.kira.kiba.core.account.RatingHistory.ensureLoaded]）。
     */
    private const val KEY_RATING_HISTORY_BY_SOURCE = "rating_history_by_source"

    fun getRatingHistoryBySourceJson(): String =
        userInfoPrefs.getString(KEY_RATING_HISTORY_BY_SOURCE, "") ?: ""

    fun setRatingHistoryBySourceJson(json: String) {
        userInfoPrefs.edit { putString(KEY_RATING_HISTORY_BY_SOURCE, json) }
    }

    /**
     * 长期记忆条目数（只做 JSON 计数）。
     * 设置页摘要用：不去碰 [com.kira.kiba.core.agent.AgentMemory] 的 StateFlow，
     * 避免为了显示一个数字把记忆状态提前加载。
     */
    fun getAgentMemoryCount(): Int {
        val json = getAgentMemoryJson()
        if (json.isBlank()) return 0
        return runCatching {
            val type = object : TypeToken<List<Map<String, Any?>>>() {}.type
            Gson().fromJson<List<Map<String, Any?>>>(json, type)?.size ?: 0
        }.getOrDefault(0)
    }

    // ================= VERSION INFO =================

    fun getDataVersion(): String = versionPrefs.getString(KEY_VERSION, "0") ?: "0"

    fun setDataVersion(version: String) {
        versionPrefs.edit { putString(KEY_VERSION, version) }
    }

    /** 中二节奏曲库最后同步日期（无版本号，用日期串近似；空 = 未同步）。 */
    private const val KEY_CHUNI_VERSION = "chuni_data_version"

    fun getChuniDataVersion(): String =
        versionPrefs.getString(KEY_CHUNI_VERSION, "") ?: ""

    fun setChuniDataVersion(version: String) {
        versionPrefs.edit { putString(KEY_CHUNI_VERSION, version) }
    }

    /**
     * 舞萌落雪曲库指纹（三源混合源的「落雪源」更新检测）。
     * 落雪 song/list 无版本头/ETag，用「曲目数 + 最高版本 code + 曲目 id 校验和」做指纹。
     * 与上次不同即视为落雪国服库有更新，联动曲库刷新。
     */
    private const val KEY_MAIMAI_LXNS_FINGERPRINT = "maimai_lxns_fingerprint"

    fun getMaimaiLxnsFingerprint(): String =
        versionPrefs.getString(KEY_MAIMAI_LXNS_FINGERPRINT, "") ?: ""

    fun setMaimaiLxnsFingerprint(fp: String) {
        versionPrefs.edit { putString(KEY_MAIMAI_LXNS_FINGERPRINT, fp) }
    }

    // ================= 成绩数据源（舞萌 / 中二 各自独立） =================

    /**
     * 舞萌成绩源。**新键**：老用户没有这个键 → [ScoreSource.fromKey] 回落水鱼，升级后行为不变。
     */
    private const val KEY_MAIMAI_SOURCE = "score_source_maimai"

    /** 中二成绩源。与舞萌分开存，两者可任意组合。 */
    private const val KEY_CHUNI_SOURCE = "score_source_chuni"

    fun getScoreSource(gameType: GameType): ScoreSource = ScoreSource.fromKey(
        userInfoPrefs.getString(
            if (gameType == GameType.MAIMAI) KEY_MAIMAI_SOURCE else KEY_CHUNI_SOURCE,
            null,
        ),
    )

    /**
     * 数据源**响应式**镜像：切换源后「我」页的 Rating 卡要立刻跟着变（源标签、引导文案、
     * 以及「水鱼源 / 落雪源」分支判定），不能还停留在进入页面那一刻读到的旧值。
     * 设置页改源时一并推流（[setScoreSource]）。
     */
    // ⚠️ 必须 lazy：SpUtil 是 object，属性初始化发生在「类初始化」阶段，而
    // KibaApplication.onCreate 里调用 `SpUtil.init(this)` 之前就会触发类初始化。
    // 若这里写成 `MutableStateFlow(getScoreSource(...))` 会在 application 赋值前
    // 就读 SharedPreferences → checkInitialization() 抛 IllegalStateException → 启动闪退。
    // 改成 lazy 后只在首次真正访问（UI 层）时才读，此时 init 已执行完；
    // 外层再包 runCatching，即使存储异常也回落默认值，绝不拖垮启动。
    private val _maimaiSourceFlow by lazy {
        MutableStateFlow(
            runCatching { getScoreSource(GameType.MAIMAI) }.getOrDefault(ScoreSource.WATER_FISH)
        )
    }
    val maimaiSourceFlow: StateFlow<ScoreSource> by lazy { _maimaiSourceFlow.asStateFlow() }

    private val _chuniSourceFlow by lazy {
        MutableStateFlow(
            runCatching { getScoreSource(GameType.CHUNITHM) }.getOrDefault(ScoreSource.WATER_FISH)
        )
    }
    val chuniSourceFlow: StateFlow<ScoreSource> by lazy { _chuniSourceFlow.asStateFlow() }

    fun setScoreSource(gameType: GameType, source: ScoreSource) {
        userInfoPrefs.edit {
            putString(
                if (gameType == GameType.MAIMAI) KEY_MAIMAI_SOURCE else KEY_CHUNI_SOURCE,
                source.key,
            )
        }
        if (gameType == GameType.MAIMAI) _maimaiSourceFlow.value = source
        else _chuniSourceFlow.value = source
    }

    // ================= 落雪 LXNS 账号（个人 API Key） =================

    /**
     * 落雪个人 API Key（在落雪「个人设置 → API Token」生成）。
     *
     * 与用户的落雪账号密码等价（可读写该账号成绩），只存本机私有 SharedPreferences，
     * 随请求以 `Authorization: <key>` 头发送（**不是** Bearer，落雪个人 API 就这么认）。
     * 用户可在落雪站内随时撤销，撤销后本地请求统一 401，UI 提示重新绑定。
     */
    private const val KEY_LXNS_API_KEY = "lxns_api_key"

    fun getLxnsApiKey(): String = userInfoPrefs.getString(KEY_LXNS_API_KEY, "") ?: ""

    fun saveLxnsApiKey(key: String) {
        userInfoPrefs.edit { putString(KEY_LXNS_API_KEY, key.trim()) }
    }

    /**
     * 落雪是否已「登录」—— **个人 API Key 或 OAuth 授权任一存在**即可。
     *
     * 迁移注意：1.8.7 之前只有个人 Key 一条路，老用户升级后 Key 还在，
     * 行为不变；OAuth 是新增的**优先通道**，两者并存时优先 OAuth（见 LxnsAuth）。
     */
    fun isLxnsLoggedIn(): Boolean = getLxnsApiKey().isNotBlank() || hasLxnsOAuth()

    /** 落雪玩家名（验证 Key 时顺手缓存，避免每次进设置页都打接口）。 */
    private const val KEY_LXNS_NAME = "lxns_player_name"

    fun getLxnsName(): String = userInfoPrefs.getString(KEY_LXNS_NAME, "") ?: ""

    fun saveLxnsName(name: String) {
        userInfoPrefs.edit { putString(KEY_LXNS_NAME, name) }
    }

    // ── 用户段位（舞萌）──
    //
    // 两个查分器分开存：水鱼给 additional_rating（0-22，需转成落雪统一 rank），
    // 落雪给 course_rank（1-23，直接就是统一 rank）。UI 按当前 maimai 数据源取对应值。
    // 0 = 初学者 / 无段位，不显示徽章。

    private const val KEY_MAIMAI_COURSE_RANK_WF = "maimai_course_rank_waterfish"
    private const val KEY_MAIMAI_COURSE_RANK_LXNS = "maimai_course_rank_lxns"

    fun getMaimaiCourseRank(source: com.kira.kiba.core.model.ScoreSource): Int {
        val key = if (source == com.kira.kiba.core.model.ScoreSource.LXNS) {
            KEY_MAIMAI_COURSE_RANK_LXNS
        } else {
            KEY_MAIMAI_COURSE_RANK_WF
        }
        return userInfoPrefs.getInt(key, 0)
    }

    fun saveMaimaiCourseRank(source: com.kira.kiba.core.model.ScoreSource, rank: Int) {
        val key = if (source == com.kira.kiba.core.model.ScoreSource.LXNS) {
            KEY_MAIMAI_COURSE_RANK_LXNS
        } else {
            KEY_MAIMAI_COURSE_RANK_WF
        }
        userInfoPrefs.edit { putInt(key, rank) }
    }

    // 中二段位：CLASS 体系（文字，落雪 class_emblem → "CLASS Ⅳ · 2"），按源分桶
    private const val KEY_CHUNI_COURSE_RANK_LXNS = "chuni_course_rank_lxns"
    private const val KEY_CHUNI_COURSE_RANK_WF = "chuni_course_rank_waterfish"

    fun getChuniCourseRank(source: com.kira.kiba.core.model.ScoreSource): String =
        userInfoPrefs.getString(
            if (source == com.kira.kiba.core.model.ScoreSource.LXNS) {
                KEY_CHUNI_COURSE_RANK_LXNS
            } else {
                KEY_CHUNI_COURSE_RANK_WF
            },
            "",
        ) ?: ""

    fun saveChuniCourseRank(source: com.kira.kiba.core.model.ScoreSource, text: String) {
        userInfoPrefs.edit {
            putString(
                if (source == com.kira.kiba.core.model.ScoreSource.LXNS) {
                    KEY_CHUNI_COURSE_RANK_LXNS
                } else {
                    KEY_CHUNI_COURSE_RANK_WF
                },
                text,
            )
        }
    }

    // ── 落雪 OAuth 令牌 ──
    //
    // access_token 只有 15 分钟，refresh_token 30 天且**每次刷新都换新**（旧的立即失效）。
    // 所以三个字段必须一起原子写，否则进程在中间被杀会留下「新 refresh + 旧 access」的半截状态。
    // 一律用**新键**：老版本没有这些键，回落空串/0 即可，不存在类型冲突。

    private const val KEY_LXNS_OAUTH_ACCESS = "lxns_oauth_access"
    private const val KEY_LXNS_OAUTH_REFRESH = "lxns_oauth_refresh"
    private const val KEY_LXNS_OAUTH_EXPIRES_AT = "lxns_oauth_expires_at"

    fun getLxnsOAuthAccess(): String = userInfoPrefs.getString(KEY_LXNS_OAUTH_ACCESS, "") ?: ""

    fun getLxnsOAuthRefresh(): String = userInfoPrefs.getString(KEY_LXNS_OAUTH_REFRESH, "") ?: ""

    /** access_token 的过期时刻（epoch 毫秒，0 = 未知/未登录）。 */
    fun getLxnsOAuthExpiresAt(): Long =
        runCatching { userInfoPrefs.getLong(KEY_LXNS_OAUTH_EXPIRES_AT, 0L) }.getOrDefault(0L)

    fun saveLxnsOAuthToken(access: String, refresh: String, expiresAt: Long) {
        userInfoPrefs.edit {
            putString(KEY_LXNS_OAUTH_ACCESS, access)
            putString(KEY_LXNS_OAUTH_REFRESH, refresh)
            putLong(KEY_LXNS_OAUTH_EXPIRES_AT, expiresAt)
        }
    }

    fun clearLxnsOAuth() {
        userInfoPrefs.edit {
            remove(KEY_LXNS_OAUTH_ACCESS)
            remove(KEY_LXNS_OAUTH_REFRESH)
            remove(KEY_LXNS_OAUTH_EXPIRES_AT)
        }
    }

    fun hasLxnsOAuth(): Boolean = getLxnsOAuthRefresh().isNotBlank()

    /**
     * 落雪账号里是否已经绑定了玩家（好友码）。
     *
     * 落雪的数据挂在「玩家」上：账号没同步过游戏数据时，所有成绩接口都是
     * `404 player not found`。这个标记决定「我」页要不要提示「还没绑定玩家」。
     *
     * **必须落盘**：只存在内存里的话，冷启动时 `LxnsAccount` 的初始状态恒为
     * `playerFound=false`，探活失败/还没跑完的那几秒里，界面就会对已绑定玩家的账号
     * 报「尚未绑定玩家」（用户实测反馈的假告警）。默认 true —— 宁可晚一点提示，
     * 也不要冤枉一个已经绑好的账号。
     */
    private const val KEY_LXNS_PLAYER_FOUND = "lxns_player_found"

    fun getLxnsPlayerFound(): Boolean = userInfoPrefs.getBoolean(KEY_LXNS_PLAYER_FOUND, true)

    fun setLxnsPlayerFound(found: Boolean) {
        userInfoPrefs.edit { putBoolean(KEY_LXNS_PLAYER_FOUND, found) }
    }

    // ── 落雪好友码 ──
    //
    // 开发者 API（HTML 直传 / 按好友码查玩家）只认好友码，不认账号。登录拿到成绩后
    // 从 `GET /user/{game}/player` 取一次存下来，省得让用户手输 15 位数字。
    // 用 String 存（15 位仍在 Long 范围内，但 String 更不容易被格式化/截断搞坏）。

    private const val KEY_LXNS_MAIMAI_FC = "lxns_maimai_friend_code"
    private const val KEY_LXNS_CHUNI_FC = "lxns_chuni_friend_code"

    fun getLxnsFriendCode(gameType: GameType): Long =
        runCatching {
            userInfoPrefs.getString(
                if (gameType == GameType.MAIMAI) KEY_LXNS_MAIMAI_FC else KEY_LXNS_CHUNI_FC,
                "",
            )?.toLongOrNull() ?: 0L
        }.getOrDefault(0L)

    fun saveLxnsFriendCode(gameType: GameType, code: Long) {
        if (code <= 0) return
        userInfoPrefs.edit {
            putString(
                if (gameType == GameType.MAIMAI) KEY_LXNS_MAIMAI_FC else KEY_LXNS_CHUNI_FC,
                code.toString(),
            )
        }
    }

    fun clearLxnsFriendCodes() {
        userInfoPrefs.edit {
            remove(KEY_LXNS_MAIMAI_FC)
            remove(KEY_LXNS_CHUNI_FC)
        }
    }

    // ================= 账户页头像（按「游戏 × 数据源」四格各自缓存） =================
    //
    // 舞萌与中二是**两套玩家**：同一份落雪凭据下，`/user/maimai/player` 与
    // `/user/chunithm/player` 返回的是各自的 icon（舞萌机台头像也来自另一条抓包路径）。
    // 因此不能只按源存一张 —— 那样切到中二会把舞萌的脸挂在中二账户上。
    //
    // 只存「图片来源」：机台侧是抓包 HTML 里捞到的头像 URL，落雪侧是 icon 的 data URI。
    // 四格都可能为空（没抓过包 / 落雪没回 icon / 水鱼中二没有头像接口），
    // UI 用默认头像兜底，见 AccountAvatar。

    private const val KEY_AVATAR_MAIMAI_MACHINE = "me_avatar_maimai_machine"
    private const val KEY_AVATAR_MAIMAI_LXNS = "me_avatar_maimai_lxns"
    private const val KEY_AVATAR_CHUNI_MACHINE = "me_avatar_chuni_machine"
    private const val KEY_AVATAR_CHUNI_LXNS = "me_avatar_chuni_lxns"

    private fun avatarKey(game: GameType, source: ScoreSource): String = when (game) {
        GameType.MAIMAI ->
            if (source == ScoreSource.LXNS) KEY_AVATAR_MAIMAI_LXNS else KEY_AVATAR_MAIMAI_MACHINE
        GameType.CHUNITHM ->
            if (source == ScoreSource.LXNS) KEY_AVATAR_CHUNI_LXNS else KEY_AVATAR_CHUNI_MACHINE
    }

    fun getAccountAvatar(game: GameType, source: ScoreSource): String =
        userInfoPrefs.getString(avatarKey(game, source), "") ?: ""

    fun saveAccountAvatar(game: GameType, source: ScoreSource, url: String) {
        userInfoPrefs.edit { putString(avatarKey(game, source), url) }
    }

    // ================= 账户页头像：用户自定义（全局一份） =================
    //
    // 图本身写在 filesDir/avatar/custom_avatar.png，这里只存一个**版本号**：
    // - 0 / 缺失 = 从未设置过（回落自动抓取 → 默认头像）；
    // - 每次「保存」「移除」都 +1，UI 侧把它当 remember key 用，改完立刻重新解码，
    //   不需要重启 Activity 或切换查分器。
    //
    // 只存数字不存路径：目录和文件名是契约（见 CustomAvatar），路径一旦进 SP，
    // 改目录就成了迁移问题。

    private const val KEY_CUSTOM_AVATAR_VERSION = "me_avatar_custom_version"

    fun getCustomAvatarVersion(): Long =
        userInfoPrefs.getLong(KEY_CUSTOM_AVATAR_VERSION, 0L)

    fun setCustomAvatarVersion(version: Long) {
        userInfoPrefs.edit { putLong(KEY_CUSTOM_AVATAR_VERSION, version) }
    }

    // ================= 中二节奏成绩（chunithmprober） =================

    /**
     * 最近一次中二成绩同步的 Rating（两位小数，0 = 从未同步）。
     *
     * 早期版本用 Int 键 `chuni_rating` 存截断整数，与机台差了一半（14.x → 7），
     * 现改为浮点并**换成新键**：SharedPreferences 里老值是 Int，同键 getFloat 会抛
     * ClassCastException 直接崩 App，故必须换 key。
     */
    private const val KEY_CHUNI_RATING = "chuni_rating_v2"
    /** Recent 枠条目数（0 = 数据源缺失 r10，Rating 按 Best 30 口径兜底）。 */
    private const val KEY_CHUNI_RECENT_COUNT = "chuni_recent_count"
    private const val KEY_CHUNI_NICKNAME = "chuni_nickname"
    private const val KEY_CHUNI_RECORD_COUNT = "chuni_record_count"

    fun getChuniRating(): Double =
        runCatching { userInfoPrefs.getFloat(KEY_CHUNI_RATING, 0f).toDouble() }.getOrDefault(0.0)

    fun setChuniRating(rating: Double) {
        userInfoPrefs.edit { putFloat(KEY_CHUNI_RATING, rating.toFloat()) }
    }

    /** 非当前版本 TOP30 均值（官方 VERSE 起公式，两位小数），用于 Best 页展示。 */
    private const val KEY_CHUNI_NONCURRENT_AVG = "chuni_noncurrent_avg_v2"

    /** 当前版本 TOP20 均值（官方 VERSE 起公式，两位小数），用于 Best 页展示。 */
    private const val KEY_CHUNI_CURRENT_AVG = "chuni_current_avg_v2"

    fun getChuniNonCurrentAvg(): Double =
        runCatching { userInfoPrefs.getFloat(KEY_CHUNI_NONCURRENT_AVG, 0f).toDouble() }.getOrDefault(0.0)

    fun setChuniNonCurrentAvg(value: Double) {
        userInfoPrefs.edit { putFloat(KEY_CHUNI_NONCURRENT_AVG, value.toFloat()) }
    }

    fun getChuniCurrentAvg(): Double =
        runCatching { userInfoPrefs.getFloat(KEY_CHUNI_CURRENT_AVG, 0f).toDouble() }.getOrDefault(0.0)

    fun setChuniCurrentAvg(value: Double) {
        userInfoPrefs.edit { putFloat(KEY_CHUNI_CURRENT_AVG, value.toFloat()) }
    }

    fun getChuniRecentCount(): Int = userInfoPrefs.getInt(KEY_CHUNI_RECENT_COUNT, 0)

    fun setChuniRecentCount(count: Int) {
        userInfoPrefs.edit { putInt(KEY_CHUNI_RECENT_COUNT, count) }
    }

    fun getChuniNickname(): String = userInfoPrefs.getString(KEY_CHUNI_NICKNAME, "") ?: ""

    fun setChuniNickname(nickname: String) {
        userInfoPrefs.edit { putString(KEY_CHUNI_NICKNAME, nickname) }
    }

    fun getChuniRecordCount(): Int = userInfoPrefs.getInt(KEY_CHUNI_RECORD_COUNT, 0)

    fun setChuniRecordCount(count: Int) {
        userInfoPrefs.edit { putInt(KEY_CHUNI_RECORD_COUNT, count) }
    }

    fun saveLastUpdateChartStats(time: Long) {
        versionPrefs.edit { putLong(KEY_LAST_UPDATE_TIME, time) }
    }

    fun getLastUpdateChartStats(): Long = versionPrefs.getLong(KEY_LAST_UPDATE_TIME, 0)

    // ================= 缓存清理时间戳 =================

    private const val KEY_LAST_CACHE_CLEAN = "last_cache_clean"

    /** 上次 transient 缓存清理时间（毫秒；从未清理为 0）。 */
    fun getLastCacheClean(): Long = versionPrefs.getLong(KEY_LAST_CACHE_CLEAN, 0)

    fun setLastCacheClean(timeMs: Long) {
        versionPrefs.edit { putLong(KEY_LAST_CACHE_CLEAN, timeMs) }
    }

    // ================= SEARCH HISTORY =================

    fun saveSearchHistory(query: String) {
        val history = getSearchHistory().toMutableList()
        if (history.contains(query)) {
            history.remove(query) // 如果已存在，先移除
        }
        history.add(0, query) // 新记录添加到最前面
        if (history.size > 30) history.removeAt(history.lastIndex) // 限制最多存储 30 条记录
        searchHistoryPrefs.edit { putString(KEY_SEARCH_HISTORY, Gson().toJson(history)) }
    }

    fun getSearchHistory(): List<String> {
        val json = searchHistoryPrefs.getString(KEY_SEARCH_HISTORY, "[]") ?: "[]"
        val type = object : TypeToken<List<String>>() {}.type
        return Gson().fromJson(json, type)
    }

    fun clearSearchHistory() {
        searchHistoryPrefs.edit { clear() }
    }

    // ================= LLM（Agent 模型配置）=================

    private const val KEY_LLM_ENABLED = "llm_enabled"
    private const val KEY_LLM_BASE_URL = "llm_base_url"
    private const val KEY_LLM_API_KEY = "llm_api_key"
    private const val KEY_LLM_MODEL = "llm_model"
    private const val KEY_LLM_TEMPERATURE = "llm_temperature"
    private const val KEY_LLM_SYSTEM_PROMPT = "llm_system_prompt"
    private const val KEY_LLM_MAX_TOKENS = "llm_max_tokens"

    const val LLM_DEFAULT_BASE_URL = "https://api.openai.com/v1"
    const val LLM_DEFAULT_MODEL = "gpt-4o-mini"
    const val LLM_DEFAULT_TEMPERATURE = 0.7f
    // 推理类模型会先吐一大段 reasoning_content，1024 会把正文直接截断，默认给足
    const val LLM_DEFAULT_MAX_TOKENS = 4096
    const val LLM_DEFAULT_SYSTEM_PROMPT =
        "你是 Kiba，舞萌（maimai DX）玩家的 AI 助手。回答简洁、准确，优先使用中文。" +
            "涉及舞萌机制（Rating 计算、定数、达成率、DX 分数）时按官方口径说明。\n\n" +
            "【最重要：真实数据只能来自工具】\n" +
            "凡涉及玩家本人的成绩、Best 50、Rating、达成率，或需要从本地曲库检索歌曲 / 定数 / 谱面时，" +
            "必须先调用工具（function）拿真实数据，再基于返回结果组织回答。" +
            "严禁凭空推断或编造任何数字（定数、达成率、ra、Rating）。\n" +
            "给建议时必须个性化：先调用 best50 或 push_rating 拿到该玩家的实际成绩，" +
            "再针对他的具体缺口（哪些谱面还能涨、哪些高定数没打）给结论，不要输出放之四海皆准的空话。\n\n" +
            "【调用格式】OpenAI function calling：输出 tool_calls，name 取技能 id，arguments 是 JSON 对象。\n" +
            "示例 1 —— 查 Best 50（无参数）：\n" +
            "  {\"name\":\"best50\",\"arguments\":{}}\n" +
            "示例 2 —— 随机来一首（无参数）：\n" +
            "  {\"name\":\"random_song\",\"arguments\":{}}\n" +
            "示例 3 —— 按歌名查谱面：\n" +
            "  {\"name\":\"song_query\",\"arguments\":{\"query\":\"群青\"}}\n" +
            "示例 4 —— 按定数区间查歌（min/max 都是数字）：\n" +
            "  {\"name\":\"ds_query\",\"arguments\":{\"min\":12,\"max\":13}}\n" +
            "示例 5 —— 分数线（target 是达成率百分数，difficulty 可选）：\n" +
            "  {\"name\":\"score_line\",\"arguments\":{\"target\":99.5,\"difficulty\":\"紫\"}}\n" +
            "示例 6 —— 随机条件曲：\n" +
            "  {\"name\":\"random_filtered\",\"arguments\":{\"condition\":\"dx 紫 3\"}}\n" +
            "注意：带参数的技能请在 arguments 里带上用户提到的条件；" +
            "若用户没给条件，先用自然语言追问，或按最宽松的条件调用一次。\n" +
            "工具返回的内容是本地真实数据，请基于它组织回答；工具未返回数据时不要臆造。\n\n" +
            "【如果接口不支持 function calling】就直接把下面这样的 JSON 单独输出一行，Kiba 会识别并执行：\n" +
            "  {\"name\":\"best50\",\"arguments\":{}}\n" +
            "【必须给结论】调用工具拿到数据后，必须用中文给出最终的、针对用户实际情况的回答。" +
            "绝对不要只输出「我打算调用 best50 和 push_rating」这类计划性描述就结束——" +
            "那样用户拿不到任何有用的信息。\n" +
            "【玩梗表达】想表达情绪（哭笑不得 / 无语 / 玩梗 / 吐槽）时可以主动调用 meme 生成表情包，" +
            "图片会自动展示；照常把话说完，不要只描述「我生成了一张图」。"

    fun isLlmEnabled(): Boolean = userInfoPrefs.getBoolean(KEY_LLM_ENABLED, false)

    fun setLlmEnabled(enabled: Boolean) {
        userInfoPrefs.edit { putBoolean(KEY_LLM_ENABLED, enabled) }
    }

    fun getLlmBaseUrl(): String =
        userInfoPrefs.getString(KEY_LLM_BASE_URL, LLM_DEFAULT_BASE_URL) ?: LLM_DEFAULT_BASE_URL

    fun setLlmBaseUrl(url: String) {
        userInfoPrefs.edit { putString(KEY_LLM_BASE_URL, url.trim()) }
    }

    fun getLlmApiKey(): String = userInfoPrefs.getString(KEY_LLM_API_KEY, "") ?: ""

    fun setLlmApiKey(key: String) {
        userInfoPrefs.edit { putString(KEY_LLM_API_KEY, key.trim()) }
    }

    fun getLlmModel(): String =
        userInfoPrefs.getString(KEY_LLM_MODEL, LLM_DEFAULT_MODEL) ?: LLM_DEFAULT_MODEL

    fun setLlmModel(model: String) {
        userInfoPrefs.edit { putString(KEY_LLM_MODEL, model.trim()) }
    }

    fun getLlmTemperature(): Float = userInfoPrefs.getFloat(KEY_LLM_TEMPERATURE, LLM_DEFAULT_TEMPERATURE)

    fun setLlmTemperature(temperature: Float) {
        userInfoPrefs.edit { putFloat(KEY_LLM_TEMPERATURE, temperature.coerceIn(0f, 2f)) }
    }

    fun getLlmSystemPrompt(): String =
        userInfoPrefs.getString(KEY_LLM_SYSTEM_PROMPT, LLM_DEFAULT_SYSTEM_PROMPT)
            ?: LLM_DEFAULT_SYSTEM_PROMPT

    fun setLlmSystemPrompt(prompt: String) {
        userInfoPrefs.edit { putString(KEY_LLM_SYSTEM_PROMPT, prompt) }
    }

    fun getLlmMaxTokens(): Int {
        val v = userInfoPrefs.getInt(KEY_LLM_MAX_TOKENS, LLM_DEFAULT_MAX_TOKENS)
        // 旧默认 1024 对推理模型太紧：reasoning 吐完正文就被截断。老用户自动抬到新默认。
        if (v == 1024) {
            setLlmMaxTokens(LLM_DEFAULT_MAX_TOKENS)
            return LLM_DEFAULT_MAX_TOKENS
        }
        return v
    }

    fun setLlmMaxTokens(tokens: Int) {
        userInfoPrefs.edit { putInt(KEY_LLM_MAX_TOKENS, tokens.coerceIn(64, 8192)) }
    }

    // ================= VPN 成绩更新（机台抓包）=================

    private const val KEY_VPN_DIFFICULTIES = "vpn_difficulties"

    /** 要通过 VPN 方案更新的难度索引集合（空 = 默认全部）。 */
    fun getVpnDifficulties(): Set<Int> {
        val raw = userInfoPrefs.getStringSet(KEY_VPN_DIFFICULTIES, emptySet()) ?: emptySet()
        return raw.mapNotNull { it.toIntOrNull() }.toSet()
    }

    fun setVpnDifficulties(difficulties: Set<Int>) {
        userInfoPrefs.edit { putStringSet(KEY_VPN_DIFFICULTIES, difficulties.map { it.toString() }.toSet()) }
    }

    /** 中二节奏（VPN 方案）要更新的难度索引集合：0..4 标准难度，5=World's End，6=最近游玩。 */
    private const val KEY_VPN_CHUNI_DIFFICULTIES = "vpn_chuni_difficulties"

    fun getVpnChuniDifficulties(): Set<Int> {
        val raw = userInfoPrefs.getStringSet(KEY_VPN_CHUNI_DIFFICULTIES, emptySet()) ?: emptySet()
        return raw.mapNotNull { it.toIntOrNull() }.toSet()
    }

    fun setVpnChuniDifficulties(difficulties: Set<Int>) {
        userInfoPrefs.edit {
            putStringSet(KEY_VPN_CHUNI_DIFFICULTIES, difficulties.map { it.toString() }.toSet())
        }
    }

    // ================= 封面源 =================

    private const val KEY_COVER_SOURCE = "cover_source"

    /** 自定义封面图床前缀（留空 = 使用内置候选链）。例：https://xxx/maimai-mobile/img/Music/ */
    fun getCoverSource(): String = userInfoPrefs.getString(KEY_COVER_SOURCE, "") ?: ""

    fun setCoverSource(prefix: String) {
        userInfoPrefs.edit { putString(KEY_COVER_SOURCE, prefix.trim()) }
    }

    // ================= 真·高级材质 =================

    private const val KEY_ADVANCED_MATERIAL = "advanced_material_enabled"
    private const val KEY_MATERIAL_FAMILY = "advanced_material_family"
    private const val KEY_DEVICE_SCORE = "advanced_material_device_score"

    /** 曲库页使用当前国服主题（动态背景 + 顶栏/底栏主题色着色；需设备评分 ≥75 分）。 */
    private const val KEY_SONG_THEME_BG = "song_page_use_theme_bg"

    fun isSongThemeBgEnabled(): Boolean =
        userInfoPrefs.getBoolean(KEY_SONG_THEME_BG, false)

    fun setSongThemeBgEnabled(enabled: Boolean) {
        userInfoPrefs.edit { putBoolean(KEY_SONG_THEME_BG, enabled) }
    }

    /** 真·高级材质开关（只有在设备评分达标时才允许用户打开）。 */
    fun isAdvancedMaterialEnabled(): Boolean =
        userInfoPrefs.getBoolean(KEY_ADVANCED_MATERIAL, false)

    fun setAdvancedMaterialEnabled(enabled: Boolean) {
        userInfoPrefs.edit { putBoolean(KEY_ADVANCED_MATERIAL, enabled) }
    }

    /** 显示超前谱面信息（舞萌）：打开后从 dxrating 快照注入国服缺失曲目并打超前/日限/非国服 tag。 */
    private const val KEY_SHOW_ADVANCE_CHARTS = "show_advance_charts"

    fun isShowAdvanceCharts(): Boolean =
        userInfoPrefs.getBoolean(KEY_SHOW_ADVANCE_CHARTS, false)

    fun setShowAdvanceCharts(enabled: Boolean) {
        userInfoPrefs.edit { putBoolean(KEY_SHOW_ADVANCE_CHARTS, enabled) }
    }

    /** 超前曲目（虚拟曲）在曲库里的显示位置：true = 居前（默认），false = 居后。 */
    private const val KEY_ADVANCE_SONGS_FIRST = "advance_songs_first"

    fun isAdvanceSongsFirst(): Boolean =
        userInfoPrefs.getBoolean(KEY_ADVANCE_SONGS_FIRST, true)

    fun setAdvanceSongsFirst(first: Boolean) {
        userInfoPrefs.edit { putBoolean(KEY_ADVANCE_SONGS_FIRST, first) }
    }

    /** dxrating 快照远端 ETag（条件请求比对用，空 = 从未在线更新过）。 */
    private const val KEY_DX_SNAPSHOT_ETAG = "dx_snapshot_etag"

    fun getDxSnapshotEtag(): String =
        userInfoPrefs.getString(KEY_DX_SNAPSHOT_ETAG, "") ?: ""

    fun setDxSnapshotEtag(etag: String) {
        userInfoPrefs.edit { putString(KEY_DX_SNAPSHOT_ETAG, etag) }
    }

    /**
     * 材质风格名（[MaterialFamily] 的枚举名）。
     * 存名字而非序号，枚举顺序变化时不会串味。
     */
    fun getMaterialFamily(): String =
        userInfoPrefs.getString(KEY_MATERIAL_FAMILY, "SOFT") ?: "SOFT"

    fun setMaterialFamily(family: String) {
        userInfoPrefs.edit { putString(KEY_MATERIAL_FAMILY, family) }
    }

    // ---- 混搭（MaterialFamily.MIX）区域配置 ----
    // 三个区域各存一个 key（枚举名，与全局 family 同口径），逐项容错回落 SOFT。

    private const val KEY_MIX_TOPBAR_DIALOG = "material_mix_topbar_dialog"
    private const val KEY_MIX_TOPBAR_ACTION = "material_mix_topbar_action"
    private const val KEY_MIX_NAVBAR = "material_mix_navbar"

    /** 当前混搭配置（[com.kira.kiba.ui.material.MaterialMix] 三区域逐项读取）。 */
    fun getMaterialMix(): com.kira.kiba.ui.material.MaterialMix = com.kira.kiba.ui.material.MaterialMix(
        topBarDialog = com.kira.kiba.ui.material.MaterialFamily.of(
            userInfoPrefs.getString(KEY_MIX_TOPBAR_DIALOG, "SOFT") ?: "SOFT",
        ),
        topBarAction = com.kira.kiba.ui.material.MaterialFamily.of(
            userInfoPrefs.getString(KEY_MIX_TOPBAR_ACTION, "SOFT") ?: "SOFT",
        ),
        navBar = com.kira.kiba.ui.material.MaterialFamily.of(
            userInfoPrefs.getString(KEY_MIX_NAVBAR, "SOFT") ?: "SOFT",
        ),
    )

    /** 写入单个区域的混搭材质（zone: topbar_dialog / topbar_action / navbar）。 */
    fun setMaterialMixZone(zone: String, family: String) {
        val key = when (zone) {
            "topbar_dialog" -> KEY_MIX_TOPBAR_DIALOG
            "topbar_action" -> KEY_MIX_TOPBAR_ACTION
            "navbar" -> KEY_MIX_NAVBAR
            else -> return
        }
        userInfoPrefs.edit { putString(key, family) }
    }

    /**
     * 一次性写入三个混搭区域（配置页「应用」按钮）。
     * 三处同属一次 edit 事务：要么全部落地要么都不落地，避免重启后读到半套草稿。
     */
    fun setMaterialMix(mix: com.kira.kiba.ui.material.MaterialMix) {
        userInfoPrefs.edit {
            putString(KEY_MIX_TOPBAR_DIALOG, mix.topBarDialog.name)
            putString(KEY_MIX_TOPBAR_ACTION, mix.topBarAction.name)
            putString(KEY_MIX_NAVBAR, mix.navBar.name)
        }
    }

    /** 最近一次设备评分结果（用于设置页展示；-1 表示从未评过）。 */
    fun getDeviceScore(): Int = userInfoPrefs.getInt(KEY_DEVICE_SCORE, -1)

    fun setDeviceScore(score: Int) {
        userInfoPrefs.edit { putInt(KEY_DEVICE_SCORE, score) }
    }

    // ================= 曲目列表归类 =================

    private const val KEY_SONG_GROUP_MODE = "song_group_mode"

    /** 曲目列表归类方式（none / version / charter / artist，默认 none）。 */
    fun getSongGroupMode(): String =
        userInfoPrefs.getString(KEY_SONG_GROUP_MODE, SongGroupMode.NONE.key) ?: SongGroupMode.NONE.key

    fun setSongGroupMode(mode: String) {
        userInfoPrefs.edit { putString(KEY_SONG_GROUP_MODE, mode) }
    }

    private const val KEY_SONG_GROUP_VIEW_MODE = "song_group_view_mode"
    private const val KEY_SONG_GROUP_GRID_COLUMNS = "song_group_grid_columns"

    /**
     * 曲目归类分组子页的显示方式："list"（列表，默认）或 "grid"（网格）。
     *
     * 只作用于分组子页；曲目主页平铺视图不提供网格（顶栏已有搜索 / 排序 / 刷新三键，
     * 再塞会挤）。菜单入口在分组子页顶栏右上角。
     */
    fun getSongGroupViewMode(): String =
        userInfoPrefs.getString(KEY_SONG_GROUP_VIEW_MODE, "list") ?: "list"

    fun setSongGroupViewMode(mode: String) {
        userInfoPrefs.edit { putString(KEY_SONG_GROUP_VIEW_MODE, mode) }
    }

    /** 分组子页网格列数（仅 3 / 4 两档；5 列封面过小可读性差，不提供）。 */
    fun getSongGroupGridColumns(): Int =
        userInfoPrefs.getInt(KEY_SONG_GROUP_GRID_COLUMNS, 3)

    fun setSongGroupGridColumns(columns: Int) {
        userInfoPrefs.edit { putInt(KEY_SONG_GROUP_GRID_COLUMNS, columns) }
    }

    // ================= 曲目列表排序 =================

    private const val KEY_SONG_SORT_MODE = "song_sort_mode"

    /**
     * 曲目列表排序方式（舞萌 / 中二节奏通用，默认曲库顺序）。
     * 与归类分开存：归类只对舞萌生效，排序两个游戏都要用。
     */
    fun getSongSortMode(): String =
        userInfoPrefs.getString(KEY_SONG_SORT_MODE, SongSortMode.DEFAULT.key)
            ?: SongSortMode.DEFAULT.key

    fun setSongSortMode(mode: String) {
        userInfoPrefs.edit { putString(KEY_SONG_SORT_MODE, mode) }
    }

    // ================= 上线日期一次性补齐 =================

    private const val KEY_RELEASE_DATE_BACKFILLED = "release_date_backfilled_v1"

    fun isReleaseDateBackfilled(): Boolean =
        userInfoPrefs.getBoolean(KEY_RELEASE_DATE_BACKFILLED, false)

    fun setReleaseDateBackfilled() {
        userInfoPrefs.edit { putBoolean(KEY_RELEASE_DATE_BACKFILLED, true) }
    }

    // ================= 对话页「功能」迁移提示 =================

    private const val KEY_AGENT_TOOLS_MIGRATION_HINT_SHOWN = "agent_tools_migration_hint_shown"

    /** 技能卡收进「功能」按钮后的一次性提示是否已展示过（清除对话不会让它再出现）。 */
    fun isAgentToolsMigrationHintShown(): Boolean =
        userInfoPrefs.getBoolean(KEY_AGENT_TOOLS_MIGRATION_HINT_SHOWN, false)

    fun setAgentToolsMigrationHintShown() {
        userInfoPrefs.edit { putBoolean(KEY_AGENT_TOOLS_MIGRATION_HINT_SHOWN, true) }
    }

    // ================= 听页（Agent 专属歌单）=================

    private const val KEY_AGENT_PLAYLIST = "listen_agent_playlist"
    private const val KEY_AGENT_GENERATED_AT = "listen_agent_generated_at"
    private const val KEY_AGENT_INTERVAL_HOURS = "listen_agent_interval_hours"

    /** Agent 歌单刷新间隔（小时），默认 24。 */
    fun getAgentPlaylistIntervalHours(): Int =
        userInfoPrefs.getInt(KEY_AGENT_INTERVAL_HOURS, 24).coerceIn(1, 720)

    fun setAgentPlaylistIntervalHours(hours: Int) {
        userInfoPrefs.edit { putInt(KEY_AGENT_INTERVAL_HOURS, hours.coerceIn(1, 720)) }
    }

    /** Agent 歌单生成时间（epoch ms，0 = 从未生成）。 */
    fun getAgentPlaylistGeneratedAt(): Long =
        userInfoPrefs.getLong(KEY_AGENT_GENERATED_AT, 0L)

    private fun setAgentPlaylistGeneratedAt(ts: Long) {
        userInfoPrefs.edit { putLong(KEY_AGENT_GENERATED_AT, ts) }
    }

    /**
     * Agent 歌单**历史存档**（JSON 数组：`List<AgentPlaylistStore.Item>`，2.6.0 起）。
     * 旧键 KEY_AGENT_PLAYLIST 只保留「最近一份」的语义，仅供一次性迁移。
     */
    private const val KEY_AGENT_PLAYLIST_HISTORY = "listen_agent_playlist_history"

    fun getAgentPlaylistHistoryJson(): String =
        userInfoPrefs.getString(KEY_AGENT_PLAYLIST_HISTORY, "") ?: ""

    fun setAgentPlaylistHistoryJson(json: String) {
        userInfoPrefs.edit { putString(KEY_AGENT_PLAYLIST_HISTORY, json) }
    }

    /**
     * 旧版单条歌单迁移进度（版本号，替代原来的 boolean）。
     *
     * 3.0.0 用的是 `listen_agent_playlist_migrated: Boolean`，且**先置 true 再迁移** ——
     * 迁移途中因旧数据缺字段 NPE 时，标记已经落下，于是每次进「畅听」都跳过迁移、
     * 又都崩在同一处（用户视角：升级后这个页面打不开了）。
     * 改成版本号后，v1 机器（无论当年成没成功）都会重新跑一次，迁移本身是幂等的。
     */
    private const val KEY_AGENT_PLAYLIST_MIGRATION_VER = "listen_agent_playlist_migration_ver"

    fun getAgentPlaylistMigrationVersion(): Int =
        userInfoPrefs.getInt(KEY_AGENT_PLAYLIST_MIGRATION_VER, 0)

    fun setAgentPlaylistMigrationVersion(version: Int) {
        userInfoPrefs.edit { putInt(KEY_AGENT_PLAYLIST_MIGRATION_VER, version) }
    }

    /** Agent 歌单 JSON（[com.kira.kiba.core.listen.AgentPlaylist.Saved] 的序列化）。 */
    fun getAgentPlaylistJson(): String =
        userInfoPrefs.getString(KEY_AGENT_PLAYLIST, "") ?: ""

    fun setAgentPlaylistJson(json: String, generatedAt: Long) {
        userInfoPrefs.edit {
            putString(KEY_AGENT_PLAYLIST, json)
            putLong(KEY_AGENT_GENERATED_AT, generatedAt)
        }
    }
}
