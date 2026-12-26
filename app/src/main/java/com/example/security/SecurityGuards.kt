package com.example.security

import android.net.Uri
import android.os.SystemClock
import androidx.core.net.toUri
import java.io.File
import java.util.concurrent.ConcurrentHashMap

object InputSanitizer {
    const val MAX_NAME_LENGTH = 48
    const val MAX_BRAND_LENGTH = 32
    const val MAX_MODEL_TAG_LENGTH = 32
    const val MAX_URI_LENGTH = 512
    const val MAX_STORED_DEVICES = 50
    const val MAX_STORED_GIFS = 60
    const val MAX_GIF_BYTES = 12L * 1024L * 1024L
    const val DIR_DEVICE_PHOTOS = "device_photos"
    const val DIR_GIF_LIBRARY = "gif_library"

    private val MAC_REGEX = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$")
    // Strip non-whitespace control chars, zero-width marks (U+200B..U+200F, U+FEFF), and bidi overrides first.
    private val CONTROL_ZERO_WIDTH_BIDI_REGEX =
        Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]")
    private val MULTI_WHITESPACE_REGEX = Regex("\\s+")
    private val STRICT_ANDROID_INTERNAL_MEDIA_REGEX =
        Regex("^/data/(?:user/\\d+|data)/[A-Za-z0-9._-]+/files/(?:$DIR_DEVICE_PHOTOS|$DIR_GIF_LIBRARY)/[^/]+$")

    fun sanitizeLabel(raw: String?, maxLength: Int): String {
        if (raw.isNullOrEmpty() || maxLength <= 0) return ""
        return raw
            .replace(CONTROL_ZERO_WIDTH_BIDI_REGEX, "")
            .replace(MULTI_WHITESPACE_REGEX, " ")
            .trim()
            .take(maxLength)
    }

    fun sanitizeMacAddress(raw: String?): String? {
        val candidate = raw?.trim()?.uppercase() ?: return null
        return candidate.takeIf { MAC_REGEX.matches(it) }
    }

    /**
     * Allows Photo Picker/SAF content:// URIs and canonicalized app-internal files strictly
     * confined beneath [filesDir]/device_photos or [filesDir]/gif_library.
     */
    fun sanitizePhotoUri(raw: String?, filesDir: File? = null): String? {
        val candidate = raw?.trim() ?: return null
        if (candidate.isEmpty() || candidate.length > MAX_URI_LENGTH || candidate.indexOf('\u0000') >= 0) {
            return null
        }

        if (candidate.startsWith("/")) {
            return if (filesDir != null) {
                resolveConfinedInternalFile(candidate, filesDir)?.canonicalPath
            } else {
                val normalized = normalizeWithoutFilesDir(candidate) ?: return null
                normalized.takeIf { STRICT_ANDROID_INTERNAL_MEDIA_REGEX.matches(it) }
            }
        }

        val parsed = runCatching { candidate.toUri() }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase() ?: return null
        return when (scheme) {
            "content" -> {
                val hasValidAuthority = !parsed.authority.isNullOrBlank()
                val hasTraversalSegment = parsed.pathSegments.any { it == ".." || it == "." }
                if (hasValidAuthority && !hasTraversalSegment) candidate else null
            }
            "file" -> {
                if (!parsed.authority.isNullOrEmpty()) return null
                val rawPath = parsed.path ?: return null
                if (filesDir != null) {
                    val confined = resolveConfinedInternalFile(rawPath, filesDir) ?: return null
                    Uri.fromFile(confined).toString()
                } else {
                    val normalized = normalizeWithoutFilesDir(rawPath) ?: return null
                    if (STRICT_ANDROID_INTERNAL_MEDIA_REGEX.matches(normalized)) candidate else null
                }
            }
            else -> null
        }
    }

    /**
     * Resolves a local path or file:// URI to a canonical [File] strictly confined inside
     * [filesDir]/device_photos or [filesDir]/gif_library (or a single [allowedSubdir]).
     * Rejects path traversal, sibling directory prefixes, and symlinks escaping the base directory.
     */
    fun resolveConfinedInternalFile(
        raw: String?,
        filesDir: File,
        allowedSubdir: String? = null
    ): File? {
        val candidate = raw?.trim() ?: return null
        if (candidate.isEmpty() || candidate.length > MAX_URI_LENGTH || candidate.indexOf('\u0000') >= 0) {
            return null
        }

        val rawPath = when {
            candidate.startsWith("/") -> candidate
            candidate.startsWith("file:", ignoreCase = true) -> {
                val parsed = runCatching { candidate.toUri() }.getOrNull() ?: return null
                if (!parsed.scheme.equals("file", ignoreCase = true)) return null
                if (!parsed.authority.isNullOrEmpty()) return null
                parsed.path ?: return null
            }
            else -> return null
        }

        val baseDir = runCatching { filesDir.canonicalFile }.getOrNull() ?: return null
        val targetFile = runCatching { File(rawPath).canonicalFile }.getOrNull() ?: return null
        val allowedRoots = if (allowedSubdir != null) {
            listOf(allowedSubdir)
        } else {
            listOf(DIR_DEVICE_PHOTOS, DIR_GIF_LIBRARY)
        }.mapNotNull { sub ->
            runCatching { File(baseDir, sub).canonicalPath }.getOrNull()
        }

        val targetPath = targetFile.path
        val isConfined = allowedRoots.any { rootPath ->
            targetPath.startsWith(rootPath + File.separator)
        }
        return if (isConfined) targetFile else null
    }

    private fun normalizeWithoutFilesDir(rawPath: String): String? {
        if (rawPath.contains("..") || rawPath.indexOf('\u0000') >= 0) return null
        return runCatching { File(rawPath).canonicalPath }.getOrNull()
    }

    fun isGifUri(raw: String?): Boolean {
        val candidate = raw?.trim()?.lowercase() ?: return false
        return candidate.contains("/$DIR_GIF_LIBRARY/") || candidate.endsWith(".gif")
    }

    /** Validates standard GIF87a / GIF89a 6-byte magic header. */
    fun isValidGifHeader(header: ByteArray, length: Int = header.size): Boolean {
        if (length < 6 || header.size < 6) return false
        val sig = String(header, 0, 6, Charsets.US_ASCII)
        return sig == "GIF87a" || sig == "GIF89a"
    }

    fun clampGlow(value: Float): Float =
        if (!value.isFinite()) 0.78f else value.coerceIn(0.15f, 1.0f)

    fun clampThreshold(value: Int): Int = value.coerceIn(10, 35)

    fun clampBattery(value: Int?): Int? = value?.takeIf { it in 0..100 }
}

/** Thread-safe per-key cooldown limiter with bounded map size and oldest-entry eviction. */
class CooldownLimiter(
    private val defaultCooldownMs: Long,
    private val maxTrackedKeys: Int = 64,
    private val timeProvider: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private val lastAllowedAt = ConcurrentHashMap<String, Long>()

    fun tryAcquire(key: String, cooldownMs: Long = defaultCooldownMs): Boolean {
        val now = timeProvider()
        if (lastAllowedAt.size >= maxTrackedKeys && !lastAllowedAt.containsKey(key)) {
            evictStaleOrOldest(now, cooldownMs)
        }
        var allowed = false
        lastAllowedAt.compute(key) { _, prev ->
            if (prev == null || (now - prev) >= cooldownMs) {
                allowed = true
                now
            } else {
                prev
            }
        }
        return allowed
    }

    fun clearKey(key: String) {
        lastAllowedAt.remove(key)
    }

    private fun evictStaleOrOldest(now: Long, cooldownMs: Long) {
        val cutoff = now - cooldownMs
        lastAllowedAt.entries.removeIf { it.value < cutoff }
        val excess = lastAllowedAt.size - maxTrackedKeys + 1
        if (excess > 0) {
            // Evict only the oldest entries so active recent keys keep their cooldown protection.
            val oldest = lastAllowedAt.entries
                .sortedBy { it.value }
                .take(excess)
            oldest.forEach { (k, ts) -> lastAllowedAt.remove(k, ts) }
        }
    }
}
