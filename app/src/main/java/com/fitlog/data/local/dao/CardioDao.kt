package com.fitlog.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.fitlog.data.local.entity.CardioRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CardioDao {

    @Insert
    suspend fun insert(record: CardioRecordEntity): Long

    @Update
    suspend fun update(record: CardioRecordEntity)

    @Query("DELETE FROM cardio_records WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM cardio_records WHERE id = :id")
    suspend fun byId(id: Long): CardioRecordEntity?

    @Query("SELECT * FROM cardio_records ORDER BY date DESC, createdAt DESC LIMIT 300")
    fun observeAll(): Flow<List<CardioRecordEntity>>

    @Query("SELECT * FROM cardio_records ORDER BY date, createdAt")
    suspend fun all(): List<CardioRecordEntity>

    @Query("SELECT * FROM cardio_records ORDER BY date DESC, createdAt DESC LIMIT 1")
    fun observeLast(): Flow<CardioRecordEntity?>

    @Query("SELECT IFNULL(SUM(durationSec), 0) FROM cardio_records WHERE date BETWEEN :from AND :to")
    suspend fun durationBetween(from: String, to: String): Long

    @Query("SELECT COUNT(*) FROM cardio_records WHERE date BETWEEN :from AND :to")
    suspend fun countBetween(from: String, to: String): Int

    @Query("SELECT COUNT(*) FROM cardio_records WHERE date = :date")
    fun observeCountOn(date: String): Flow<Int>

    /** 当天有氧总时长（秒），用于"今日有氧目标进度环"。 */
    @Query("SELECT IFNULL(SUM(durationSec), 0) FROM cardio_records WHERE date = :date")
    fun observeDurationOn(date: String): Flow<Long>
}
