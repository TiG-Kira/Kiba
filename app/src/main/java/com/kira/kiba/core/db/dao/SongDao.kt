package com.kira.kiba.core.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.kira.kiba.core.db.entity.SongDataEntity

@Dao
interface SongDao {

    @Insert
    fun insertAllSongs(songDataList: List<SongDataEntity>)

    @Query("DELETE FROM song_data")
    fun clearSongData()

    /** 全量歌曲（Agent / 进度统计用，内存join）。 */
    @Query("SELECT * FROM song_data")
    suspend fun getAllSongsList(): List<SongDataEntity>

    /** 标题模糊搜索（Agent 查歌用；别名匹配在上一层做）。 */
    @Query("SELECT * FROM song_data WHERE title LIKE '%' || :query || '%' LIMIT :limit")
    suspend fun searchSongsList(query: String, limit: Int = 50): List<SongDataEntity>

    /** 曲师模糊搜索（Agent 按曲师查歌 / 按需求生成歌单时点名曲师用）。 */
    @Query("SELECT * FROM song_data WHERE artist LIKE '%' || :query || '%' ORDER BY id LIMIT :limit")
    suspend fun searchByArtist(query: String, limit: Int = 50): List<SongDataEntity>

    /** 随机一首（Agent 随机选曲用）。 */
    @Query("SELECT * FROM song_data ORDER BY RANDOM() LIMIT 1")
    suspend fun randomSong(): SongDataEntity?

    /** 按 id 取单首（Agent 猜歌判定用：提交答案时按 id 拿回答案歌曲）。 */
    @Query("SELECT * FROM song_data WHERE id = :songId LIMIT 1")
    suspend fun getSongById(songId: Int): SongDataEntity?

    /** 按「添加版本」取全量歌曲（插件一键下埋按版本批量生成任务用）。 */
    @Query("SELECT * FROM song_data WHERE `from` = :from ORDER BY id")
    suspend fun getSongsByFrom(from: String): List<SongDataEntity>

    /** 曲库全部「添加版本」去重（插件一键下埋的版本选择器数据源）。 */
    @Query("SELECT DISTINCT `from` FROM song_data")
    suspend fun getDistinctFrom(): List<String>

    /** 缺少上线日期的歌曲（老版本升级后一次性补齐用）。 */
    @Query("SELECT * FROM song_data WHERE release_date = ''")
    suspend fun getSongsMissingReleaseDate(): List<SongDataEntity>

    @Query("UPDATE song_data SET release_date = :releaseDate WHERE id = :songId")
    suspend fun updateSongReleaseDate(songId: Int, releaseDate: String)

}