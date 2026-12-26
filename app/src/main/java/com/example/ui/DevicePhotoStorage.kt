package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import com.example.data.db.GifImportResult
import com.example.data.db.GifLibraryStorage
import com.example.security.InputSanitizer
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.SequenceInputStream
import java.util.UUID

/**
 * Manages app-private device photo persistence under `filesDir/device_photos` and automatically
 * routes animated GIFs picked through Photo Picker into the durable `filesDir/gif_library` vault
 * in a single stream pass so deleting the original media from the device never breaks popup artwork.
 */
object DevicePhotoStorage {

    fun copyPhotoIfNeeded(context: Context, uriString: String?): String? {
        val safe = InputSanitizer.sanitizePhotoUri(uriString, context.filesDir) ?: return null
        if (InputSanitizer.resolveConfinedInternalFile(safe, context.filesDir) != null) {
            return safe
        }
        val parsed = runCatching { safe.toUri() }.getOrNull() ?: return null
        if (!parsed.scheme.equals("content", ignoreCase = true)) return null

        val inputStream = runCatching {
            context.contentResolver.openInputStream(parsed)
        }.getOrNull() ?: return null

        val header = ByteArray(6)
        val headerRead = try {
            var count = 0
            while (count < 6) {
                val n = inputStream.read(header, count, 6 - count)
                if (n <= 0) break
                count += n
            }
            count
        } catch (_: Exception) {
            runCatching { inputStream.close() }
            return null
        }

        if (headerRead <= 0) {
            runCatching { inputStream.close() }
            return null
        }

        val combinedStream = SequenceInputStream(ByteArrayInputStream(header, 0, headerRead), inputStream)

        // Route animated GIFs picked through Android Photo Picker into the durable local GIF vault
        if (InputSanitizer.isValidGifHeader(header, headerRead)) {
            val imported = GifLibraryStorage.importGifStreamToLibrary(context, combinedStream)
            return if (imported is GifImportResult.Success) imported.fileUri else null
        }

        val dir = File(context.filesDir, InputSanitizer.DIR_DEVICE_PHOTOS).apply { mkdirs() }
        val dest = File(dir, "device_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg")
        return try {
            combinedStream.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                    output.flush()
                    runCatching { output.fd.sync() }
                }
            }
            Uri.fromFile(dest.canonicalFile).toString()
        } catch (_: Exception) {
            dest.delete()
            null
        }
    }

    fun cleanupPrivatePhoto(context: Context, path: String?): Boolean {
        val confined = InputSanitizer.resolveConfinedInternalFile(
            raw = path,
            filesDir = context.filesDir,
            allowedSubdir = InputSanitizer.DIR_DEVICE_PHOTOS
        ) ?: return false
        return runCatching { confined.delete() }.getOrDefault(false)
    }
}
