package com.kira.kiba.core.host

import android.content.Context
import android.os.Build
import com.kira.kiba.core.data.DxRatingInfo
import com.kira.kiba.core.db.AppDataBase
import com.kira.kiba.core.model.DifficultyType
import com.kira.kiba.core.model.GameType
import com.kira.kiba.core.model.ScoreSource
import com.kira.kiba.core.utils.SpUtil

/**
 * 宿主能力内置实现（[AppExtensions.HostServices] 的 app 侧装配）。
 *
 * 契约本体在 core-host 模块（纯接口）；这里绑定 app 内部资源：
 * 曲库 / 谱面只读检索、外部成绩落库管线、常规源持久化读取。
 * KibaApplication.onCreate 调用 [install] 装配。
 */
object HostDefaults {

    /** 宿主能力的默认实现：曲库 / 谱面只读检索 + 轻提示。 */
    class DefaultHostServices : AppExtensions.HostServices {
        /** 虚拟曲（超前曲）id 判定：统一以 [DxRatingInfo.VIRTUAL_ID_BASE] 为界。 */
        private fun isAdvance(songId: Int): Boolean = songId >= DxRatingInfo.VIRTUAL_ID_BASE

        /** 超前曲分组名（虚拟曲 from 固定值），从版本选择器中排除。 */
        private fun isAdvanceVersion(from: String): Boolean = from.trim() == "超前谱面"

        private fun toExtSong(song: com.kira.kiba.core.db.entity.SongDataEntity) =
            AppExtensions.ExtSong(
                id = song.id,
                title = song.title,
                artist = song.artist,
                isNew = song.isNew,
                type = song.type,
                genre = song.genre,
            )

        /** 曲库按标题检索——仅国服正式曲，排除虚拟曲（超前曲走独立接口）。 */
        override suspend fun songSearch(query: String, limit: Int): List<AppExtensions.ExtSong> =
            runCatching {
                AppDataBase.getInstance().songDao().searchSongsList(query, limit)
                    .filterNot { isAdvance(it.id) }
                    .map(::toExtSong)
            }.getOrDefault(emptyList())

        /** 按 id 取曲——仅国服正式曲，超前曲虚拟 id 返回 null。 */
        override suspend fun songById(songId: Int): AppExtensions.ExtSong? = runCatching {
            if (isAdvance(songId)) return@runCatching null
            AppDataBase.getInstance().songDao().getSongById(songId)?.let(::toExtSong)
        }.getOrNull()

        /**
         * 超前曲独立查询接口：开关关闭恒返回空；开关打开只返回虚拟曲（id ≥ base）。
         * 查询走全量曲库按 id 过滤（虚拟曲数量有限，且避免正常接口复用时污染）。
         */
        override suspend fun advanceSongSearch(query: String, limit: Int): List<AppExtensions.ExtSong> =
            runCatching {
                if (!SpUtil.isShowAdvanceCharts()) return@runCatching emptyList()
                AppDataBase.getInstance().songDao().getAllSongsList()
                    .filter { isAdvance(it.id) && it.title.contains(query, ignoreCase = true) }
                    .take(limit)
                    .map(::toExtSong)
            }.getOrDefault(emptyList())

        /** 按 id 取超前曲：开关关闭 / 非虚拟 id 返回 null。 */
        override suspend fun advanceSongById(songId: Int): AppExtensions.ExtSong? = runCatching {
            if (!isAdvance(songId) || !SpUtil.isShowAdvanceCharts()) return@runCatching null
            AppDataBase.getInstance().songDao().getSongById(songId)?.let(::toExtSong)
        }.getOrNull()

        override suspend fun chartInfo(songId: Int, levelIndex: Int): AppExtensions.ExtChartInfo? =
            runCatching {
                if (isAdvance(songId)) return@runCatching null // 超前曲不参与定数查询
                // levelIndex 与官方难度序号对齐：0..4 = BASIC..REMASTER，10 = 宴会场
                val difficulty = when (levelIndex) {
                    0 -> DifficultyType.BASIC
                    1 -> DifficultyType.ADVANCED
                    2 -> DifficultyType.EXPERT
                    3 -> DifficultyType.MASTER
                    4 -> DifficultyType.REMASTER
                    10 -> DifficultyType.UTAGE
                    else -> return@runCatching null
                }
                AppDataBase.getInstance().chartDao().getChartsBySongId(songId)
                    .firstOrNull { it.difficultyType == difficulty }
                    ?.let { AppExtensions.ExtChartInfo(it.songId, levelIndex, it.ds, it.level) }
            }.getOrNull()

        override suspend fun chartNotes(songId: Int, levelIndex: Int): AppExtensions.ExtChartNotes? =
            runCatching {
                if (isAdvance(songId)) return@runCatching null // 超前曲不参与物量查询
                // levelIndex 与官方难度序号对齐：0..4 = BASIC..REMASTER，10 = 宴会场
                val difficulty = when (levelIndex) {
                    0 -> DifficultyType.BASIC
                    1 -> DifficultyType.ADVANCED
                    2 -> DifficultyType.EXPERT
                    3 -> DifficultyType.MASTER
                    4 -> DifficultyType.REMASTER
                    10 -> DifficultyType.UTAGE
                    else -> return@runCatching null
                }
                AppDataBase.getInstance().chartDao().getChartsBySongId(songId)
                    .firstOrNull { it.difficultyType == difficulty }
                    ?.let {
                        AppExtensions.ExtChartNotes(
                            songId = it.songId,
                            levelIndex = levelIndex,
                            tap = it.notesTap,
                            hold = it.notesHold,
                            slide = it.notesSlide,
                            touch = it.notesTouch,
                            breakCount = it.notesBreak,
                        )
                    }
            }.getOrNull()

        override fun toast(context: Context, message: String) {
            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
        }

        override suspend fun recordById(
            songId: Int,
            levelIndex: Int,
        ): AppExtensions.ExtRecord? = runCatching {
            if (isAdvance(songId)) return@runCatching null // 超前曲不参与成绩查询
            AppDataBase.getInstance().recordDao().getRecordListBySongId(songId)
                .firstOrNull { it.levelIndex == levelIndex }
                ?.let {
                    AppExtensions.ExtRecord(
                        songId = it.songId,
                        title = it.title,
                        levelIndex = it.levelIndex,
                        level = it.level,
                        ds = it.ds,
                        dxScore = it.dxScore,
                        fc = it.fc,
                        fs = it.fs,
                        achievements = it.achievements,
                        ra = it.ra,
                        rate = it.rate,
                        type = it.type,
                    )
                }
        }.getOrNull()

        override suspend fun publishRecords(
            records: List<AppExtensions.ExtRecord>,
            nickname: String,
            historySourceKey: String?,
        ) {
            if (historySourceKey == "direct") {
                // 机台直连源：独立 Rating 历史桶（与水鱼 / 落雪口径互不相干）
                com.kira.kiba.core.account.DivingFishAccount.publishExternalRecords(
                    records,
                    nickname,
                    historyKey = "maimai:direct",
                )
            } else {
                com.kira.kiba.core.account.DivingFishAccount.publishExternalRecords(
                    records,
                    nickname,
                    historySourceKey?.let { ScoreSource.fromKey(it) },
                )
            }
        }

        override fun publishError(message: String) {
            com.kira.kiba.core.account.DivingFishAccount.publishExternalError(message)
        }

        override fun rawScoreSourceKey(game: GameType): String? = runCatching {
            SpUtil.getScoreSource(game).key
        }.getOrNull()

        // ==================== 执行进度通知（Android LiveUpdate 通知） ====================

        override fun notificationsGranted(context: Context): Boolean =
            if (Build.VERSION.SDK_INT >= 33) {
                context.checkSelfPermission(
                    android.Manifest.permission.POST_NOTIFICATIONS,
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            } else {
                true
            }

        override fun requestNotificationPermission(context: Context, onResult: (Boolean) -> Unit) {
            val requester = AppExtensions.notificationPermissionRequester
            if (requester == null) {
                // 宿主 UI 未注册（页面不在前台等）：立即回调当前授予态
                onResult(notificationsGranted(context))
                return
            }
            requester(onResult)
        }

        override fun beginProgress(context: Context, title: String, text: String) {
            runCatching {
                if (notificationsGranted(context)) {
                    ExtProgressService.start(context, title, text)
                    // FGS 首帧通知由服务 onCreate 后发；这里紧随一帧真实文本覆盖占位
                    ExtProgressService.update(context, title, text, 0, 0)
                } else {
                    // 权限缺失：不拉 FGS（startForeground 必抛），降级普通通知
                    ExtProgressService.update(context, title, text, 0, 0)
                }
            }
        }

        override fun notifyProgress(
            context: Context,
            title: String,
            text: String,
            progress: Int,
            max: Int,
        ) {
            runCatching { ExtProgressService.update(context, title, text, progress, max) }
        }

        override fun endProgress(context: Context) {
            runCatching { ExtProgressService.stop(context) }
        }

        override suspend fun songsFrom(from: String): List<AppExtensions.ExtSong> = runCatching {
            AppDataBase.getInstance().songDao().getSongsByFrom(from)
                .filterNot { isAdvance(it.id) } // 超前曲（虚拟曲）不通过正常接口提供
                .map(::toExtSong)
        }.getOrDefault(emptyList())

        override suspend fun songVersions(): List<String> = runCatching {
            val game = com.kira.kiba.core.model.GameType.MAIMAI
            AppDataBase.getInstance().songDao().getDistinctFrom()
                .filter { it.isNotBlank() && !isAdvanceVersion(it) }
                .sortedWith { a, b ->
                    // 新版本在前（版本时间轴分值；未知版本沉底）
                    com.kira.kiba.core.model.SongVersionOrder.rank(game, b)
                        .compareTo(com.kira.kiba.core.model.SongVersionOrder.rank(game, a))
                }
        }.getOrDefault(emptyList())
    }

    /** KibaApplication.onCreate 装配；完整服务仅经 onHostReady 注入官方签名插件。 */
    fun install() {
        AppExtensions.attachHost(DefaultHostServices())
    }
}
