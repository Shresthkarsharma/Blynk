package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.GifAnimationAsset
import kotlinx.coroutines.flow.Flow

@Dao
interface GifAnimationDao {

    @Query("SELECT * FROM gif_animations ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<GifAnimationAsset>>

    @Query("SELECT * FROM gif_animations ORDER BY createdAt DESC")
    suspend fun getAllSnapshot(): List<GifAnimationAsset>

    @Query("SELECT * FROM gif_animations WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): GifAnimationAsset?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(asset: GifAnimationAsset): Long

    @Query(
        """
        UPDATE gif_animations
        SET title = :title,
            modelKeyword = :modelKeyword,
            formFactorName = :formFactorName
        WHERE id = :id
        """
    )
    suspend fun updateMetadata(
        id: Long,
        title: String,
        modelKeyword: String,
        formFactorName: String
    )

    @Query(
        """
        UPDATE gif_animations
        SET fileUri = :fileUri,
            fileSizeBytes = :fileSizeBytes
        WHERE id = :id
        """
    )
    suspend fun updateStorageLocation(id: Long, fileUri: String, fileSizeBytes: Long)

    @Query("SELECT COUNT(*) FROM gif_animations WHERE fileUri = :fileUri")
    suspend fun countByFileUri(fileUri: String): Int

    @Query("DELETE FROM gif_animations WHERE id = :id")
    suspend fun deleteById(id: Long)
}
