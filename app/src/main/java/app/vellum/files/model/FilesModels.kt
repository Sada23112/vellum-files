package app.vellum.files.model

enum class FileCategory(val title: String) {
    DOWNLOADS("Downloads"),
    DOCS("PDFs / Docs"),
    IMAGES("Images"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    APKS("APKs")
}

enum class SortOrder(val label: String) {
    DATE_DESC("Date"),
    SIZE_DESC("Size"),
    NAME_ASC("Name")
}

data class FileEntry(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val isDirectory: Boolean,
    val extension: String,
    val category: FileCategory?
)

data class CategorySummary(
    val category: FileCategory,
    val count: Int,
    val totalBytes: Long
)

data class StorageOverview(
    val freeBytes: Long,
    val totalBytes: Long,
    val docsMediaBytes: Long,
    val apkBytes: Long,
    val summaries: Map<FileCategory, CategorySummary>,
    val allIndexedFiles: List<FileEntry>,
    val recentFiles: List<FileEntry>
)
