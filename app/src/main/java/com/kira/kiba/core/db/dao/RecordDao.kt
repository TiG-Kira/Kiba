package com.kira.kiba.core.db.dao

import android.util.Log
import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.kira.kiba.core.db.AppDataBase
import com.kira.kiba.core.db.entity.RecordEntity

@Dao
interface RecordDao {

    /**
     * 批量替换所有记录数据。
     * @param recordList 记录列表
     * @return 操作结果
     */
    @Transaction
    fun replaceAllRecord(recordList: List<RecordEntity>): Boolean {
        try {
            clearRecord()
            insertAllRecord(recordList)
            return true
        } catch (e: Exception) {
            Log.e(AppDataBase.DATABASE_NAME, "Transaction replaceAllRecord failed: ${e.message}")
            return false
        }
    }

    @Query("SELECT * FROM record")
    fun getAllRecords(): LiveData<List<RecordEntity>>

    /** 全量成绩列表（Agent / Best50 用）。 */
    @Query("SELECT * FROM record")
    suspend fun getAllRecordList(): List<RecordEntity>

    /** Best 50（按 ra 降序，Agent 用）。 */
    @Query("SELECT * FROM record ORDER BY ra DESC LIMIT 50")
    suspend fun getBest50List(): List<RecordEntity>

    /**
     * 根据难度索引查询记录表
     * @param index 难度索引
     * @return 记录列表
     */
    @Query("SELECT * FROM record WHERE level_index = :index")
    fun getRecordsByDifficultyIndex(index: Int): LiveData<List<RecordEntity>>


    /**
     * 根据歌曲ID获取记录表
     * @param songId 歌曲ID
     * @return 记录列表
     */
    @Query("SELECT * FROM record WHERE song_id = :songId")
    fun getRecordsBySongId(songId: Int): LiveData<List<RecordEntity>>

    /** 单曲成绩列表（插件宿主只读查询用）。 */
    @Query("SELECT * FROM record WHERE song_id = :songId")
    suspend fun getRecordListBySongId(songId: Int): List<RecordEntity>

    /** 虚拟曲上线转换：把旧虚拟 id 的成绩迁移到正式上线 id（返回迁移行数）。 */
    @Query("UPDATE record SET song_id = :toId WHERE song_id = :fromId")
    suspend fun migrateSongId(fromId: Int, toId: Int): Int

    @Insert
    fun insertAllRecord(list: List<RecordEntity>)

    @Query("DELETE FROM record")
    fun clearRecord()
}