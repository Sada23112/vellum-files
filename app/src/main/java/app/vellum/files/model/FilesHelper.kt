package app.vellum.files.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure Kotlin file categorization, sorting, search & formatting helpers (unit-tested).
 */
object FilesHelper {

    private val DOC_EXT = setOf("pdf", "doc", "docx", "txt", "md", "rtf", "ppt", "pptx", "xls", "xlsx", "csv", "epub")
    private val IMG_EXT = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "svg")
    private val VID_EXT = setOf("mp4", "mkv", "webm", "mov", "avi", "3gp")
    private val AUD_EXT = setOf("mp3", "m4a", "wav", "ogg", "opus", "aac", "flac")
    private val dateFmt = SimpleDateFormat("MMM d", Locale.US)

    fun extensionOf(fileName: String): String {
        val dot = fileName.lastIndexOf('.')
        if (dot <= 0 || dot == fileName.lastIndex) return ""
        return fileName.substring(dot + 1).lowercase(Locale.ROOT)
    }

    fun classify(extension: String): FileCategory? = when {
        extension == "apk" -> FileCategory.APKS
        extension in DOC_EXT -> FileCategory.DOCS
        extension in IMG_EXT -> FileCategory.IMAGES
        extension in VID_EXT -> FileCategory.VIDEOS
        extension in AUD_EXT -> FileCategory.AUDIO
        else -> null
    }

    fun mimeTypeFor(extension: String): String = when (extension.lowercase(Locale.ROOT)) {
        "pdf" -> "application/pdf"
        "apk" -> "application/vnd.android.package-archive"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "mp4" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "wav" -> "audio/wav"
        "txt", "md" -> "text/plain"
        "zip" -> "application/zip"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "ppt", "pptx" -> "application/vnd.ms-powerpoint"
        "xls", "xlsx" -> "application/vnd.ms-excel"
        else -> "*/*"
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f GB", safe / (1024.0 * 1024.0 * 1024.0))
            safe >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            safe >= 1024L -> String.format(Locale.US, "%.0f KB", safe / 1024.0)
            else -> "$safe B"
        }
    }

    fun formatGbCompact(bytes: Long): String {
        val gb = bytes.coerceAtLeast(0L) / (1024.0 * 1024.0 * 1024.0)
        return String.format(Locale.US, "%.0f", gb)
    }

    fun formatDate(timeMs: Long): String {
        if (timeMs <= 0L) return "—"
        return synchronized(dateFmt) { dateFmt.format(Date(timeMs)) }
    }

    fun sort(items: List<FileEntry>, order: SortOrder): List<FileEntry> {
        val comparator = when (order) {
            SortOrder.DATE_DESC -> compareByDescending<FileEntry> { it.isDirectory }
                .thenByDescending { it.lastModifiedMs }
            SortOrder.SIZE_DESC -> compareByDescending<FileEntry> { it.isDirectory }
                .thenByDescending { it.sizeBytes }
            SortOrder.NAME_ASC -> compareByDescending<FileEntry> { it.isDirectory }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        }
        return items.sortedWith(comparator)
    }

    fun filterByQuery(items: List<FileEntry>, query: String): List<FileEntry> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return items
        return items.filter { it.name.lowercase(Locale.ROOT).contains(q) }
    }
}
