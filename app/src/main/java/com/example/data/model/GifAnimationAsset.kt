package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Locale

@Entity(tableName = "gif_animations")
data class GifAnimationAsset(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val modelKeyword: String = "",
    val formFactorName: String = DeviceFormFactor.STEM_BUDS.name,
    val fileUri: String,
    val fileSizeBytes: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
) {
    val formFactor: DeviceFormFactor
        get() = DeviceFormFactor.entries.firstOrNull { it.name == formFactorName }
            ?: DeviceFormFactor.STEM_BUDS

    val formattedSize: String
        get() = when {
            fileSizeBytes <= 0L -> "GIF"
            fileSizeBytes < 1024L -> "${fileSizeBytes} B"
            fileSizeBytes < 1024L * 1024L -> "${(fileSizeBytes / 1024L).coerceAtLeast(1L)} KB"
            else -> String.format(Locale.US, "%.1f MB", fileSizeBytes / (1024.0 * 1024.0))
        }

    fun matchesModel(deviceName: String, brand: String = ""): Boolean {
        val keyword = modelKeyword.trim()
        if (keyword.length < 2) return false
        val haystack = "$brand $deviceName".trim()
        return haystack.contains(keyword, ignoreCase = true)
    }
}
