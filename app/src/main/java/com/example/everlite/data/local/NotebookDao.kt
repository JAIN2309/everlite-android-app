package com.example.everlite.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface NotebookDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: NotebookEntity): Long

    @Update
    suspend fun update(entity: NotebookEntity): Int

    @Query("DELETE FROM notebooks WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("SELECT * FROM notebooks WHERE id = :id")
    suspend fun getById(id: Long): NotebookEntity?

    @Query("SELECT * FROM notebooks ORDER BY id DESC")
    suspend fun getAll(): List<NotebookEntity>

    @Query("SELECT * FROM notebooks WHERE name LIKE '%' || :q || '%' OR description LIKE '%' || :q || '%' ORDER BY id DESC")
    suspend fun search(q: String): List<NotebookEntity>
}
