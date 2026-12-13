package ru.course.cityservices.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RequestDao {
    @Insert
    suspend fun insert(request: RequestEntity)

    @Upsert
    suspend fun update(requests: List<RequestEntity>)

    @Query("SELECT * FROM requests WHERE userId = :userId ORDER BY createdAt DESC, clientRequestId")
    fun observe(userId: Long): Flow<List<RequestEntity>>

    @Query("SELECT * FROM requests WHERE userId = :userId")
    suspend fun forUser(userId: Long): List<RequestEntity>

    @Query("SELECT * FROM requests WHERE userId = :userId AND delivery = 'PENDING' ORDER BY createdAt")
    suspend fun pending(userId: Long): List<RequestEntity>
}
