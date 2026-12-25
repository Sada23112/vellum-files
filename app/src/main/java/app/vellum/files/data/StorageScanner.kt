package app.vellum.files.data

import android.os.Environment
import android.os.StatFs
import app.vellum.files.model.CategorySummary
import app.vellum.files.model.FileCategory
import app.vellum.files.model.FileEntry
import app.vellum.files.model.FilesHelper
import app.vellum.files.model.SortOrder
import app.vellum.files.model.StorageOverview
import java.io.File
import java.util.EnumMap

object StorageScanner {

    fun rootDir(): File = Environment.getExternalStorageDirectory()

    fun downloadsDir(): File =
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    fun scanOverview(): StorageOverview {
        val root = rootDir()
        val stat = StatFs(root.path)
        val totalBytes = stat.totalBytes.coerceAtLeast(1L)
        val freeBytes = stat.availableBytes.coerceIn(0L, totalBytes)

        val buckets = EnumMap<FileCategory, MutableList<FileEntry>>(FileCategory::class.java)
        FileCategory.entries.forEach { buckets[it] = ArrayList() }

        val allFiles = ArrayList<FileEntry>(512)
        val downloadPath = downloadsDir().absolutePath
        val queue = ArrayDeque<File>()
        queue.add(root)

        var dirsVisited = 0
        while (queue.isNotEmpty() && dirsVisited < 350 && allFiles.size < 4000) {
            val dir = queue.removeFirst()
            dirsVisited++
            val name = dir.name
            // Skip Android/data, Android/obb, hidden dot folders to stay blazing fast
            if (dir != root && (name.startsWith(".") || name == "Android")) continue

            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (child.name.startsWith(".")) continue
                if (child.isDirectory) {
                    if (child.name != "Android") queue.add(child)
                } else if (child.isFile) {
                    val ext = FilesHelper.extensionOf(child.name)
                    val cat = FilesHelper.classify(ext)
                    val entry = FileEntry(
                        name = child.name,
                        path = child.absolutePath,
                        sizeBytes = child.length(),
                        lastModifiedMs = child.lastModified(),
                        isDirectory = false,
                        extension = ext,
                        category = cat
                    )
                    allFiles.add(entry)
                    if (cat != null) {
                        buckets[cat]?.add(entry)
                    }
                    if (child.absolutePath.startsWith(downloadPath)) {
                        buckets[FileCategory.DOWNLOADS]?.add(entry)
                    }
                }
            }
        }

        val summaries = EnumMap<FileCategory, CategorySummary>(FileCategory::class.java)
        FileCategory.entries.forEach { cat ->
            val list = buckets[cat].orEmpty()
            summaries[cat] = CategorySummary(cat, list.size, list.sumOf { it.sizeBytes })
        }

        val apkBytes = summaries[FileCategory.APKS]?.totalBytes ?: 0L
        val docsMediaBytes = (summaries[FileCategory.DOCS]?.totalBytes ?: 0L) +
            (summaries[FileCategory.IMAGES]?.totalBytes ?: 0L) +
            (summaries[FileCategory.VIDEOS]?.totalBytes ?: 0L) +
            (summaries[FileCategory.AUDIO]?.totalBytes ?: 0L)

        val recent = allFiles.sortedByDescending { it.lastModifiedMs }.take(5)

        return StorageOverview(
            freeBytes = freeBytes,
            totalBytes = totalBytes,
            docsMediaBytes = docsMediaBytes,
            apkBytes = apkBytes,
            summaries = summaries,
            allIndexedFiles = allFiles,
            recentFiles = recent
        )
    }

    fun listDirectory(dir: File, order: SortOrder): List<FileEntry> {
        val children = dir.listFiles() ?: return emptyList()
        val entries = children
            .filter { !it.name.startsWith(".") }
            .map { child ->
                val ext = if (child.isDirectory) "" else FilesHelper.extensionOf(child.name)
                FileEntry(
                    name = child.name,
                    path = child.absolutePath,
                    sizeBytes = if (child.isDirectory) 0L else child.length(),
                    lastModifiedMs = child.lastModified(),
                    isDirectory = child.isDirectory,
                    extension = ext,
                    category = if (child.isDirectory) null else FilesHelper.classify(ext)
                )
            }
        return FilesHelper.sort(entries, order)
    }
}
