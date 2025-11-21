package com.example.everlite.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface OrganizationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: OrganizationEntity): Long

    @Update
    suspend fun update(entity: OrganizationEntity): Int

    @Query("DELETE FROM organizations WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("SELECT * FROM organizations WHERE id = :id")
    suspend fun getById(id: Long): OrganizationEntity?

    @Query("SELECT * FROM organizations ORDER BY name ASC")
    fun getAll(): Flow<List<OrganizationEntity>>

    @Query("SELECT * FROM organizations WHERE name LIKE '%' || :q || '%' OR description LIKE '%' || :q || '%' ORDER BY name ASC")
    suspend fun search(q: String): List<OrganizationEntity>
}
