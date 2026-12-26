package com.kira.kiba.core.db.entity

import android.os.Parcelable
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.kira.kiba.core.model.ChuniDiffType
import kotlinx.parcelize.Parcelize

/**
 * 中二节奏歌曲实体（平行表 chuni_song，与舞萌 song_data 互不干扰）。
 *
 * 字段取自水鱼 chunithmprober/music_data 的 basic_info：
 * title / artist / genre / bpm / from（版本，如 "CHUNITHM" / "CHUNITHM AIR"）。
 * 中二节奏无 SD/DX 区分、无 catcode / is_new / 宴会場等舞萌专属字段。
 */
@Parcelize
@Entity(tableName = "chuni_song")
data class ChuniSongEntity(
    @PrimaryKey
    val id: Int,

    val title: String,

    val titleKana: String,

    val artist: String,

    val imageUrl: String,

    val genre: String,

    val bpm: Int,

    /** 版本（如 CHUNITHM / CHUNITHM AIR PLUS …），对应舞萌的 from。 */
    val from: String,

    /** 歌曲上线日期（ISO yyyy-MM-dd，落雪 release_date；空串 = 未知）。 */
    @androidx.room.ColumnInfo(name = "release_date", defaultValue = "''")
    val releaseDate: String = "",
) : Parcelable

/**
 * 中二节奏谱面实体（平行表 chuni_chart）。
 *
 * 中二节奏谱面只有 5 个标准难度（BASIC/ADVANCED/EXPERT/MASTER/ULTIMA），
 * music_data 中未提供 TAP/HOLD/SLIDE 等音符细分，仅有「最大连击 combo」与谱师 charter，
 * 故谱面详情页做成精简版（见 ui 层），不展示音符构成 / BREAK 扣分线。
 */
@Parcelize
@Entity(
    tableName = "chuni_chart",
    foreignKeys = [androidx.room.ForeignKey(
        entity = ChuniSongEntity::class,
        parentColumns = ["id"],
        childColumns = ["song_id"],
        onDelete = androidx.room.ForeignKey.CASCADE
    )]
)
data class ChuniChartEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @androidx.room.ColumnInfo(name = "song_id", index = true)
    val songId: Int,

    /** 难度索引 0..4（与 chunithmprober records 的 level_index 一致）。 */
    @androidx.room.ColumnInfo(name = "difficulty_index")
    val difficultyIndex: Int,

    /** 难度名（BASIC/ADVANCED/EXPERT/MASTER/ULTIMA）。 */
    @androidx.room.ColumnInfo(name = "difficulty")
    val difficulty: String,

    /** 等级（如 "13+"）。 */
    val level: String,

    /** 等级标签（部分乐曲的等级后缀，可空）。 */
    @androidx.room.ColumnInfo(name = "level_label")
    val levelLabel: String?,

    /** 定数。 */
    val ds: Double,

    /** 谱师。 */
    val charter: String,

    /**
     * 最大连击数（谱面满连击 = 谱面物量）。
     *
     * 水鱼 music_data 的 combo **约 1/3 缺失**（ULTIMA 达 83%），缺失时由落雪 lxns
     * 的 `notes.total` 补齐（实测两者口径完全一致，4210 个谱面比对 100% 相等）。
     * 0 = 曲库确实没数据，UI 必须显示「暂缺」而不是 0。
     */
    val combo: Int,

    /** 谱面物量细分（落雪 lxns 提供，0 = 无数据）：TAP。 */
    @androidx.room.ColumnInfo(name = "notes_tap", defaultValue = "0")
    val notesTap: Int = 0,

    /** 谱面物量细分：HOLD。 */
    @androidx.room.ColumnInfo(name = "notes_hold", defaultValue = "0")
    val notesHold: Int = 0,

    /** 谱面物量细分：SLIDE。 */
    @androidx.room.ColumnInfo(name = "notes_slide", defaultValue = "0")
    val notesSlide: Int = 0,

    /** 谱面物量细分：AIR。 */
    @androidx.room.ColumnInfo(name = "notes_air", defaultValue = "0")
    val notesAir: Int = 0,

    /** 谱面物量细分：FLICK。 */
    @androidx.room.ColumnInfo(name = "notes_flick", defaultValue = "0")
    val notesFlick: Int = 0,

    /**
     * 谱面所属版本编码（落雪 lxns 提供，如 24000 = X-VERSE 档，含 X-VERSE-X 新曲）。
     * 0 = 曲库未打标（落雪未收录该曲）。用于官方 Rating 公式区分「当前版本 / 非当前版本」谱面：
     * 查分器将临近两版都归为「最新曲」，故当前版本统一取曲库里最大的有效 version。
     */
    @androidx.room.ColumnInfo(name = "version", defaultValue = "0")
    val version: Int = 0,
) : Parcelable {
    /** 难度类型枚举（UI 配色 / 标签用）。 */
    val diffType: ChuniDiffType get() = ChuniDiffType.fromIndex(difficultyIndex)

    /** 物量细分是否可用（细分数据来自落雪，水鱼没有）。 */
    val hasNotesBreakdown: Boolean get() = notesTap + notesHold + notesSlide + notesAir + notesFlick > 0
}

/**
 * 中二节奏成绩实体（平行表 chuni_record）。
 *
 * 取自水鱼 chunithmprober/player/records：mid / cid / title / level_index / level_label /
 * level / score / fc / ra / ds。中二成绩用 score（0–1009000）而非舞萌的 achievements 百分比，
 * 也无 dx_score / rate（SSS 等）字段。
 */
@Parcelize
@Entity(tableName = "chuni_record")
data class ChuniRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    /** 歌曲 id（records 中的 mid）。 */
    @androidx.room.ColumnInfo(name = "song_id", index = true)
    val songId: Int,

    /** 谱面 id（records 中的 cid）。 */
    val cid: Int,

    val title: String,

    @androidx.room.ColumnInfo(name = "level_index")
    val levelIndex: Int,

    @androidx.room.ColumnInfo(name = "level_label")
    val levelLabel: String,

    val level: String,

    /** 分数（0 – 1009000）。 */
    val score: Int,

    val fc: String,

    /**
     * 该谱面获得的 Rating 贡献值（ra）。
     *
     * 水鱼返回的是**浮点**（如 14.53），早期这里截断成 Int，导致 Best 30 排序并列误判、
     * 玩家 Rating 累加后整体偏低（实测 14.x 被算成 7.x）。Rating 要显示两位小数，
     * 故列类型必须是 REAL。
     */
    val ra: Double,

    val ds: Double,

    /**
     * 是否为「最近游玩」成绩。
     *
     * 当前官方 VERSE 起公式已**不依赖** Recent 枠：水鱼 2026 后 `records.r10` 恒为空数组，
     * 本地 Rating 改按 (非当前版本 TOP30 之和 + 当前版本 TOP20 之和) / 50 计算。
     * 此标记只用于把 Recent 枠成绩从 Best 列表里剔除，避免最近一次手滑的低分污染历史最佳。
     */
    @androidx.room.ColumnInfo(name = "is_recent", defaultValue = "0")
    val isRecent: Boolean = false,

    /**
     * 该成绩是否属于**当前版本枠**（官方 B20 的成员）。
     *
     * 只有落雪源能给准：`GET /user/chunithm/player/bests` 直接返回官方分池
     * `bests`（旧版本 B30）/ `selections` / `new_bests`（当前版本 B20），
     * 我们把 `new_bests` 里的谱面标 true。
     *
     * 水鱼源没有这份数据（`player/records` 只回约 30 条去重 Best），
     * 此时全部为 false，[com.kira.kiba.core.data.ChuniStats] 退回按
     * `chuni_chart.version` 推断「当前 / 非当前」。
     *
     * 为什么要独立一列：单纯靠 version 推断在水鱼源下永远填不满 B20（数据源根本没返回新曲），
     * 而落雪的官方分池比我们自己按版本猜更权威 —— 它连「临近两版都算最新曲」的口径都替我们处理了。
     */
    @androidx.room.ColumnInfo(name = "is_current_version", defaultValue = "0")
    val isCurrentVersion: Boolean = false,
) : Parcelable

/** 中二节奏歌曲 + 谱面联表（对标 SongWithChartsEntity，用于列表 / 详情渲染）。 */
@Parcelize
data class ChuniSongWithCharts(
    @Embedded val song: ChuniSongEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "song_id"
    )
    val charts: List<ChuniChartEntity>,
) : Parcelable
