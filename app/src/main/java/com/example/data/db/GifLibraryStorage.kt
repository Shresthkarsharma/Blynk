package com.example.data.db

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.net.toUri
import com.example.security.InputSanitizer
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

sealed interface GifImportResult {
    data class Success(val fileUri: String, val sizeBytes: Long) : GifImportResult
    data class Failure(val reason: String) : GifImportResult
}

data class LocalGifVaultSummary(
    val fileCount: Int,
    val totalBytes: Long
) {
    val formattedSize: String
        get() = when {
            totalBytes >= 1024L * 1024L ->
                String.format(Locale.US, "%.1f MB", totalBytes / (1024f * 1024f))
            totalBytes >= 1024L ->
                "${(totalBytes / 1024L).coerceAtLeast(1L)} KB"
            totalBytes > 0L -> "$totalBytes B"
            else -> "0 KB"
        }
}

/**
 * Manages durable, app-private local GIF storage under `filesDir/gif_library`.
 * Every imported GIF is validated, hashed (SHA-256) for deduplication, synced to disk,
 * and owned independently by Blynk so deleting the original GIF from Gallery, Downloads,
 * or Files never removes it from the app.
 */
object GifLibraryStorage {
    private const val GIF_DIR_NAME = InputSanitizer.DIR_GIF_LIBRARY

    fun resolveDisplayName(context: Context, uri: Uri): String {
        val rawName = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: ""
        val withoutExt = rawName.substringAfterLast('/').substringBeforeLast('.')
        return InputSanitizer.sanitizeLabel(withoutExt.replace('_', ' ').replace('-', ' '), InputSanitizer.MAX_NAME_LENGTH)
    }

    /**
     * Returns true iff [fileUri] points to an existing, non-empty GIF stored safely inside
     * app-private `filesDir/gif_library`.
     */
    fun isStoredLocallyInApp(context: Context, fileUri: String?): Boolean {
        val confined = InputSanitizer.resolveConfinedInternalFile(
            raw = fileUri,
            filesDir = context.filesDir,
            allowedSubdir = GIF_DIR_NAME
        ) ?: return false
        return confined.isFile && confined.exists() && confined.length() >= 6L
    }

    /**
     * Computes how many GIF files and total bytes are stored safely inside the local app vault.
     */
    fun getLocalVaultSummary(context: Context): LocalGifVaultSummary {
        val dir = File(context.filesDir, GIF_DIR_NAME)
        val files = dir.listFiles { file ->
            file.isFile && file.extension.equals("gif", ignoreCase = true) && file.length() > 0L
        }.orEmpty()
        return LocalGifVaultSummary(
            fileCount = files.size,
            totalBytes = files.sumOf { it.length() }
        )
    }

    /**
     * Validates GIF magic bytes (GIF87a / GIF89a), enforces size cap, deduplicates by SHA-256,
     * and atomically persists a private copy inside `filesDir/gif_library` with `fd.sync()`.
     * Once saved, deleting the original file from device storage has zero effect on the app.
     */
    fun importGifToLibrary(context: Context, sourceUri: Uri): GifImportResult {
        // Already safely stored in the app-private GIF vault? Reuse directly.
        if (sourceUri.scheme.equals("file", ignoreCase = true)) {
            val existingLocal = InputSanitizer.resolveConfinedInternalFile(
                raw = sourceUri.toString(),
                filesDir = context.filesDir,
                allowedSubdir = GIF_DIR_NAME
            )
            if (existingLocal != null && existingLocal.isFile && existingLocal.length() >= 6L) {
                return GifImportResult.Success(
                    fileUri = Uri.fromFile(existingLocal).toString(),
                    sizeBytes = existingLocal.length()
                )
            }
            return GifImportResult.Failure("Only local picker files can be imported.")
        }

        if (!sourceUri.scheme.equals("content", ignoreCase = true)) {
            return GifImportResult.Failure("Only local picker files can be imported.")
        }

        val inputStream = try {
            context.contentResolver.openInputStream(sourceUri)
        } catch (_: Exception) {
            null
        } ?: return GifImportResult.Failure("Unable to read the selected GIF file.")

        return importGifStreamToLibrary(context, inputStream)
    }

    /**
     * Imports a GIF directly from an already-opened [inputStream] in a single pass.
     */
    fun importGifStreamToLibrary(context: Context, inputStream: InputStream): GifImportResult {
        val dir = File(context.filesDir, GIF_DIR_NAME).apply { mkdirs() }
        val tempFile = File(dir, "tmp_${UUID.randomUUID().toString().take(12)}.part")

        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L

            inputStream.use { input ->
                val header = ByteArray(6)
                var headerRead = 0
                while (headerRead < 6) {
                    val read = input.read(header, headerRead, 6 - headerRead)
                    if (read <= 0) break
                    headerRead += read
                }
                if (!InputSanitizer.isValidGifHeader(header, headerRead)) {
                    return GifImportResult.Failure("Selected file is not a valid animated GIF.")
                }

                FileOutputStream(tempFile).use { output ->
                    output.write(header, 0, headerRead)
                    digest.update(header, 0, headerRead)
                    totalBytes = headerRead.toLong()

                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n <= 0) break
                        totalBytes += n
                        if (totalBytes > InputSanitizer.MAX_GIF_BYTES) {
                            tempFile.delete()
                            val maxMb = InputSanitizer.MAX_GIF_BYTES / (1024L * 1024L)
                            return GifImportResult.Failure("GIF exceeds the ${maxMb} MB size limit.")
                        }
                        output.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                    }
                    output.flush()
                    runCatching { output.fd.sync() }
                }
            }

            val hashPrefix = digest.digest()
                .take(12)
                .joinToString(separator = "") { byte -> "%02x".format(byte) }
            val canonicalTarget = File(dir, "gif_$hashPrefix.gif")

            val finalFile = if (canonicalTarget.isFile && canonicalTarget.length() == totalBytes) {
                // Identical GIF already vaulted locally — reuse existing durable copy.
                tempFile.delete()
                canonicalTarget
            } else {
                if (canonicalTarget.exists()) canonicalTarget.delete()
                if (tempFile.renameTo(canonicalTarget)) {
                    canonicalTarget
                } else {
                    // Fallback copy if rename fails across filesystem boundaries.
                    tempFile.copyTo(canonicalTarget, overwrite = true)
                    tempFile.delete()
                    canonicalTarget
                }
            }

            GifImportResult.Success(
                fileUri = Uri.fromFile(finalFile.canonicalFile).toString(),
                sizeBytes = totalBytes
            )
        } catch (_: Exception) {
            tempFile.delete()
            GifImportResult.Failure("Could not import the selected GIF file.")
        }
    }

    /**
     * Migrates any legacy external `content://` GIF URI into app-private `filesDir/gif_library`
     * so deleting the source file on the device never breaks the saved GIF.
     */
    fun ensureStoredLocally(context: Context, uriString: String?): GifImportResult.Success? {
        if (uriString.isNullOrBlank()) return null
        val existing = InputSanitizer.resolveConfinedInternalFile(
            raw = uriString,
            filesDir = context.filesDir,
            allowedSubdir = GIF_DIR_NAME
        )
        if (existing != null && existing.isFile && existing.length() >= 6L) {
            return GifImportResult.Success(
                fileUri = Uri.fromFile(existing.canonicalFile).toString(),
                sizeBytes = existing.length()
            )
        }
        val parsed = runCatching { uriString.toUri() }.getOrNull() ?: return null
        if (!parsed.scheme.equals("content", ignoreCase = true)) return null
        return importGifToLibrary(context, parsed) as? GifImportResult.Success
    }

    fun deleteInternalGif(context: Context, fileUri: String?): Boolean {
        val confined = InputSanitizer.resolveConfinedInternalFile(
            raw = fileUri,
            filesDir = context.filesDir,
            allowedSubdir = GIF_DIR_NAME
        ) ?: return false
        return runCatching { confined.delete() }.getOrDefault(false)
    }
}
