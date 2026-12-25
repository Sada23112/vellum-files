package app.vellum.files

import app.vellum.files.model.FileCategory
import app.vellum.files.model.FileEntry
import app.vellum.files.model.FilesHelper
import app.vellum.files.model.SortOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class FilesHelperTest {

    @Test
    fun classificationAndMime() {
        assertEquals("pdf", FilesHelper.extensionOf("Electromagnetism_PYQ.PDF"))
        assertEquals(FileCategory.DOCS, FilesHelper.classify("pdf"))
        assertEquals(FileCategory.APKS, FilesHelper.classify("apk"))
        assertEquals(FileCategory.IMAGES, FilesHelper.classify("jpg"))
        assertEquals(FileCategory.VIDEOS, FilesHelper.classify("mp4"))
        assertEquals(FileCategory.AUDIO, FilesHelper.classify("m4a"))
        assertEquals("application/pdf", FilesHelper.mimeTypeFor("pdf"))
    }

    @Test
    fun sortingAndSearch() {
        val items = listOf(
            FileEntry("b.pdf", "/b.pdf", 500, 100, false, "pdf", FileCategory.DOCS),
            FileEntry("a.pdf", "/a.pdf", 2000, 300, false, "pdf", FileCategory.DOCS),
            FileEntry("Notes", "/Notes", 0, 50, true, "", null)
        )
        assertEquals("Notes", FilesHelper.sort(items, SortOrder.NAME_ASC)[0].name)
        assertEquals("a.pdf", FilesHelper.sort(items, SortOrder.SIZE_DESC)[1].name)
        assertEquals(2, FilesHelper.filterByQuery(items, "pdf").size)
        assertEquals("2 KB", FilesHelper.formatBytes(2048))
    }
}
