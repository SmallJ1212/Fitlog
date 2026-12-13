package com.fitlog.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.fitlog.data.local.entity.ExerciseEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {

    @Query(
        """SELECT * FROM exercises WHERE isArchived = 0
           AND id IN (SELECT MIN(id) FROM exercises WHERE isArchived = 0 GROUP BY name)
           ORDER BY isCustom DESC, name"""
    )
    fun observeAll(): Flow<List<ExerciseEntity>>

    @Query("SELECT COUNT(*) FROM exercises")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM exercises WHERE isCustom = 0")
    suspend fun builtinCount(): Int

    @Query("SELECT COUNT(*) FROM exercises WHERE isArchived = 0")
    fun observeTotal(): Flow<Int>

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun byId(id: String): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE name = :name AND isArchived = 0 LIMIT 1")
    suspend fun byName(name: String): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE name LIKE '%' || :query || '%' AND isArchived = 0 LIMIT 1")
    suspend fun byNameLike(query: String): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE id = :id")
    fun observeOne(id: String): Flow<ExerciseEntity?>

    /**
     * 动作搜索：名称（中文/英文）模糊匹配 + 身体部位过滤。
     * 空关键字时按"自定义优先 + 名称"排序返回前 1000 条，避免一次性把 5600 条推给 UI。
     */
    @Query(
        """SELECT * FROM exercises WHERE isArchived = 0
           AND id IN (SELECT MIN(id) FROM exercises WHERE isArchived = 0 GROUP BY name)
           AND (:q = '' OR name LIKE '%' || :q || '%' OR nameEn LIKE '%' || :q || '%')
           AND (:body = '' OR bodyPart = :body)
           ORDER BY isCustom DESC, name
           LIMIT 1000"""
    )
    fun search(q: String, body: String): Flow<List<ExerciseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ExerciseEntity>)

    /** 批量 upsert：已存在的动作走 UPDATE，不会像 REPLACE 那样先 DELETE 触发外键 RESTRICT。 */
    @Upsert
    suspend fun upsertAll(items: List<ExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ExerciseEntity)

    @Query("UPDATE exercises SET isArchived = :archived WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean)

    /** 自定义动作（导出用）。 */
    @Query("SELECT * FROM exercises WHERE isCustom = 1 AND isArchived = 0 ORDER BY name")
    suspend fun customExercises(): List<ExerciseEntity>

    /** 精简内置动作库：删除不在名单内的内置动作（自定义动作与计划引用的动作不动）。 */
    @Query("DELETE FROM exercises WHERE isCustom = 0 AND id NOT IN (:ids)")
    suspend fun pruneBuiltins(ids: List<String>)
}
