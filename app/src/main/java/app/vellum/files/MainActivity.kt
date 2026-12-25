package app.vellum.files

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import app.vellum.files.data.StorageScanner
import app.vellum.files.databinding.ActivityMainBinding
import app.vellum.files.model.FileCategory
import app.vellum.files.model.FileEntry
import app.vellum.files.model.FilesHelper
import app.vellum.files.model.SortOrder
import app.vellum.files.model.StorageOverview
import app.vellum.files.ui.FileListAdapter
import java.io.File
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: FileListAdapter
    private val handler = Handler(Looper.getMainLooper())
    private val bgExecutor = Executors.newSingleThreadExecutor()

    private var overview: StorageOverview? = null
    private var lastOverviewScanMs: Long = 0L
    private var currentDir: File? = null
    private var currentCategory: FileCategory? = null
    private var isSearchGlobal = false
    private var sortOrder: SortOrder = SortOrder.DATE_DESC
    private var currentItems: List<FileEntry> = emptyList()
    private val selectedPaths = LinkedHashSet<String>()
    private var multiSelectMode = false

    private var backCallback: android.window.OnBackInvokedCallback? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyInsets()
        setupAdapter()
        setupHomeClicks()
        setupBrowserClicks()
        updatePermissionBanner()
        refreshOverview()
    }

    override fun onResume() {
        super.onResume()
        updatePermissionBanner()
        if (System.currentTimeMillis() - lastOverviewScanMs > 10_000L) {
            refreshOverview()
        }
    }

    override fun onDestroy() {
        unregisterBackCallback()
        bgExecutor.shutdownNow()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!handleBack()) {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    private fun handleBack(): Boolean {
        if (multiSelectMode) {
            exitMultiSelect()
            return true
        }
        val dir = currentDir
        val root = StorageScanner.rootDir()
        if (binding.browserView.visibility == View.VISIBLE) {
            if (dir != null && dir.absolutePath != root.absolutePath && dir.parentFile != null) {
                openDirectory(dir.parentFile!!)
                return true
            }
            closeBrowser()
            return true
        }
        return false
    }

    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootContainer) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomSafe = bars.bottom.coerceAtLeast(ime.bottom)
            binding.homeView.setPadding(dp(16) + bars.left, dp(12) + bars.top, dp(16) + bars.right, dp(12) + bars.bottom)
            binding.browserView.setPadding(dp(14) + bars.left, dp(12) + bars.top, dp(14) + bars.right, dp(12) + bottomSafe)
            insets
        }
    }

    private fun hasFullStorageAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    private fun updatePermissionBanner() {
        binding.permBanner.visibility = if (hasFullStorageAccess()) View.GONE else View.VISIBLE
    }

    private fun setupAdapter() {
        adapter = FileListAdapter(
            onClick = { entry ->
                if (multiSelectMode) {
                    toggleSelection(entry)
                } else if (entry.isDirectory) {
                    openDirectory(File(entry.path))
                } else {
                    openFile(entry)
                }
            },
            onLongClick = { entry ->
                if (multiSelectMode) {
                    toggleSelection(entry)
                } else if (entry.isDirectory) {
                    showFileActions(entry)
                } else {
                    showFileActions(entry)
                }
            }
        )
        binding.browserRecycler.layoutManager = LinearLayoutManager(this)
        binding.browserRecycler.adapter = adapter
        binding.browserRecycler.setHasFixedSize(true)
        binding.browserRecycler.setItemViewCacheSize(24)
    }

    private fun setupHomeClicks() {
        binding.btnGrantStorage.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                            data = Uri.parse("package:$packageName")
                        }
                    )
                } catch (_: Exception) {
                    startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }
            }
        }

        binding.storageHeaderCard.setOnClickListener { openDirectory(StorageScanner.rootDir()) }
        binding.btnBrowseAll.setOnClickListener { openDirectory(StorageScanner.rootDir()) }

        binding.catDownloads.setOnClickListener { openDirectory(StorageScanner.downloadsDir()) }
        binding.catDocs.setOnClickListener { openCategory(FileCategory.DOCS) }
        binding.catImages.setOnClickListener { openCategory(FileCategory.IMAGES) }
        binding.catVideos.setOnClickListener { openCategory(FileCategory.VIDEOS) }
        binding.catAudio.setOnClickListener { openCategory(FileCategory.AUDIO) }
        binding.catApks.setOnClickListener { openCategory(FileCategory.APKS) }

        binding.homeSearchBar.setOnClickListener {
            openGlobalSearch()
        }
    }

    private fun setupBrowserClicks() {
        binding.btnBrowserBack.setOnClickListener { handleBack() }
        binding.btnSort.setOnClickListener {
            sortOrder = SortOrder.entries[(sortOrder.ordinal + 1) % SortOrder.entries.size]
            binding.btnSort.text = sortOrder.label
            reloadBrowserItems()
        }
        binding.btnNewFolder.setOnClickListener { showCreateFolderDialog() }

        binding.browserSearchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                applyBrowserFilter(s?.toString().orEmpty())
            }
        })

        binding.btnSelCancel.setOnClickListener { exitMultiSelect() }
        binding.btnSelShare.setOnClickListener { shareSelected() }
        binding.btnSelDelete.setOnClickListener { confirmDeleteSelected() }
    }

    private fun refreshOverview() {
        bgExecutor.execute {
            val result = StorageScanner.scanOverview()
            handler.post {
                overview = result
                lastOverviewScanMs = System.currentTimeMillis()
                renderOverview(result)
                if (binding.browserView.visibility == View.VISIBLE && currentDir == null) {
                    reloadBrowserItems()
                }
            }
        }
    }

    private fun renderOverview(data: StorageOverview) {
        val freeGb = FilesHelper.formatGbCompact(data.freeBytes)
        val totalGb = FilesHelper.formatGbCompact(data.totalBytes)
        binding.homeStorageFree.text = "$freeGb / $totalGb GB free"
        binding.homeDocsMediaSize.text = "Docs & Media ${FilesHelper.formatBytes(data.docsMediaBytes)}"
        binding.homeApksSize.text = "APKs ${FilesHelper.formatBytes(data.apkBytes)}"

        // Segmented bar weights
        val usedMedia = data.docsMediaBytes.coerceAtLeast(1L).toFloat()
        val usedApk = data.apkBytes.coerceAtLeast(0L).toFloat()
        val remaining = data.freeBytes.coerceAtLeast(1L).toFloat()
        setWeight(binding.barMedia, usedMedia)
        setWeight(binding.barApks, usedApk.coerceAtLeast(remaining * 0.01f))
        setWeight(binding.barFree, remaining)

        fun bindCat(cat: FileCategory, sizeTv: TextView, countTv: TextView, unit: String) {
            val s = data.summaries[cat]
            sizeTv.text = FilesHelper.formatBytes(s?.totalBytes ?: 0L)
            countTv.text = "${s?.count ?: 0} $unit"
        }
        bindCat(FileCategory.DOWNLOADS, binding.sizeDownloads, binding.countDownloads, "items")
        bindCat(FileCategory.DOCS, binding.sizeDocs, binding.countDocs, "items")
        bindCat(FileCategory.IMAGES, binding.sizeImages, binding.countImages, "items")
        bindCat(FileCategory.VIDEOS, binding.sizeVideos, binding.countVideos, "items")
        bindCat(FileCategory.AUDIO, binding.sizeAudio, binding.countAudio, "items")
        bindCat(FileCategory.APKS, binding.sizeApks, binding.countApks, "installers")

        // Top 3 recent files on home card
        binding.recentContainer.removeAllViews()
        val inflater = LayoutInflater.from(this)
        val recent = data.recentFiles.take(3)
        if (recent.isEmpty()) {
            binding.recentContainer.addView(TextView(this).apply {
                text = if (hasFullStorageAccess()) "No files found yet" else "Grant storage access to index files"
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.vellum_text_muted))
                textSize = 12.5f
                setPadding(dp(4), dp(10), dp(4), dp(10))
            })
            return
        }
        recent.forEach { entry ->
            val row = inflater.inflate(R.layout.item_file_row, binding.recentContainer, false)
            val icon = row.findViewById<ImageView>(R.id.fileIcon)
            val name = row.findViewById<TextView>(R.id.fileName)
            val meta = row.findViewById<TextView>(R.id.fileMeta)
            name.text = entry.name
            meta.text = "${FilesHelper.formatBytes(entry.sizeBytes)} · ${FilesHelper.formatDate(entry.lastModifiedMs)}"
            icon.setImageResource(
                when (entry.category) {
                    FileCategory.DOCS -> R.drawable.ic_doc
                    FileCategory.APKS -> R.drawable.ic_apk
                    FileCategory.IMAGES -> R.drawable.ic_image
                    FileCategory.VIDEOS -> R.drawable.ic_video
                    FileCategory.AUDIO -> R.drawable.ic_audio
                    else -> R.drawable.ic_doc
                }
            )
            row.setOnClickListener { openFile(entry) }
            row.setOnLongClickListener { showFileActions(entry); true }
            binding.recentContainer.addView(row)
        }
    }

    private fun openDirectory(dir: File) {
        currentDir = dir
        currentCategory = null
        isSearchGlobal = false
        val rootPath = StorageScanner.rootDir().absolutePath
        val displayPath = if (dir.absolutePath == rootPath) {
            "Internal"
        } else {
            dir.absolutePath.removePrefix(rootPath).trimStart('/')
        }
        showBrowser(displayPath, showNewFolder = true, focusSearch = false)
        reloadBrowserItems()
    }

    private fun openCategory(category: FileCategory) {
        currentDir = null
        currentCategory = category
        isSearchGlobal = false
        showBrowser(category.title, showNewFolder = false, focusSearch = false)
        reloadBrowserItems()
    }

    private fun openGlobalSearch() {
        currentDir = null
        currentCategory = null
        isSearchGlobal = true
        showBrowser("Search all files", showNewFolder = false, focusSearch = true)
        reloadBrowserItems()
    }

    private fun showBrowser(title: String, showNewFolder: Boolean, focusSearch: Boolean) {
        binding.homeView.visibility = View.GONE
        binding.browserView.visibility = View.VISIBLE
        binding.browserTitle.text = title
        binding.btnNewFolder.visibility = if (showNewFolder) View.VISIBLE else View.GONE
        binding.browserSearchInput.text?.clear()
        registerBackCallback()
        if (focusSearch) {
            binding.browserSearchInput.requestFocus()
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(binding.browserSearchInput, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun closeBrowser() {
        exitMultiSelect()
        currentDir = null
        currentCategory = null
        isSearchGlobal = false
        binding.browserView.visibility = View.GONE
        binding.homeView.visibility = View.VISIBLE
        unregisterBackCallback()
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(binding.browserSearchInput.windowToken, 0)
        refreshOverview()
    }

    private fun reloadBrowserItems() {
        val dir = currentDir
        val cat = currentCategory
        bgExecutor.execute {
            val loaded = when {
                dir != null -> StorageScanner.listDirectory(dir, sortOrder)
                cat != null -> FilesHelper.sort(
                    overview?.allIndexedFiles.orEmpty().filter { it.category == cat },
                    sortOrder
                )
                else -> FilesHelper.sort(overview?.allIndexedFiles.orEmpty(), sortOrder)
            }
            handler.post {
                currentItems = loaded
                applyBrowserFilter(binding.browserSearchInput.text?.toString().orEmpty())
            }
        }
    }

    private fun applyBrowserFilter(query: String) {
        val filtered = FilesHelper.filterByQuery(currentItems, query)
        binding.browserSubtitle.text = "${filtered.size} items"
        binding.browserEmptyText.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        adapter.submit(filtered, selectedPaths, multiSelectMode)
    }

    private fun toggleSelection(entry: FileEntry) {
        if (!selectedPaths.remove(entry.path)) selectedPaths.add(entry.path)
        if (selectedPaths.isEmpty()) {
            exitMultiSelect()
            return
        }
        val bytes = currentItems.filter { it.path in selectedPaths }.sumOf { it.sizeBytes }
        binding.selectedSummary.text = "${selectedPaths.size} selected · ${FilesHelper.formatBytes(bytes)}"
        applyBrowserFilter(binding.browserSearchInput.text?.toString().orEmpty())
    }

    private fun exitMultiSelect() {
        multiSelectMode = false
        selectedPaths.clear()
        binding.multiSelectBar.visibility = View.GONE
        binding.browserSearchBar.visibility = View.VISIBLE
        applyBrowserFilter(binding.browserSearchInput.text?.toString().orEmpty())
    }

    private fun showFileActions(entry: FileEntry) {
        val options = if (entry.isDirectory) {
            arrayOf("Open", "Rename", "Delete", "Details")
        } else {
            arrayOf("Open", "Select multiple", "Share", "Rename", "Delete", "Details")
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(entry.name)
            .setItems(options) { _, which ->
                when (options[which]) {
                    "Open" -> if (entry.isDirectory) openDirectory(File(entry.path)) else openFile(entry)
                    "Select multiple" -> {
                        multiSelectMode = true
                        binding.multiSelectBar.visibility = View.VISIBLE
                        binding.browserSearchBar.visibility = View.GONE
                        toggleSelection(entry)
                    }
                    "Share" -> shareFiles(listOf(File(entry.path)))
                    "Rename" -> showRenameDialog(entry)
                    "Delete" -> confirmDeleteFiles(listOf(File(entry.path)))
                    "Details" -> showDetailsDialog(entry)
                }
            }
            .show()
    }

    private fun openFile(entry: FileEntry) {
        try {
            val file = File(entry.path)
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, FilesHelper.mimeTypeFor(entry.extension))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Open ${entry.name}"))
        } catch (_: Exception) {
            Toast.makeText(this, "No app available to open this file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareSelected() {
        val files = selectedPaths.map { File(it) }.filter { it.isFile }
        if (files.isNotEmpty()) shareFiles(files)
        exitMultiSelect()
    }

    private fun shareFiles(files: List<File>) {
        try {
            val uris = ArrayList<Uri>(files.map { FileProvider.getUriForFile(this, "$packageName.fileprovider", it) })
            val intent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = "*/*"
                    putExtra(Intent.EXTRA_STREAM, uris[0])
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "*/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                }
            }.apply { addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            startActivity(Intent.createChooser(intent, "Share"))
        } catch (_: Exception) {
            Toast.makeText(this, "Unable to share file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirmDeleteSelected() {
        val files = selectedPaths.map { File(it) }
        confirmDeleteFiles(files)
    }

    private fun confirmDeleteFiles(files: List<File>) {
        val label = if (files.size == 1) files[0].name else "${files.size} selected items"
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Delete permanently?")
            .setMessage(label)
            .setPositiveButton("Delete") { _, _ ->
                var deleted = 0
                for (f in files) {
                    val ok = if (f.isDirectory) f.deleteRecursively() else f.delete()
                    if (ok) deleted++
                }
                Toast.makeText(this, "Deleted $deleted item(s)", Toast.LENGTH_SHORT).show()
                exitMultiSelect()
                refreshOverview()
                reloadBrowserItems()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showRenameDialog(entry: FileEntry) {
        val input = EditText(this).apply {
            setText(entry.name)
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Rename")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val newName = input.text?.toString()?.trim().orEmpty()
                if (newName.isNotEmpty() && !newName.contains('/')) {
                    val src = File(entry.path)
                    val dst = File(src.parentFile, newName)
                    if (src.renameTo(dst)) {
                        refreshOverview()
                        reloadBrowserItems()
                    } else {
                        Toast.makeText(this, "Rename failed", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showCreateFolderDialog() {
        val parent = currentDir ?: return
        val input = EditText(this).apply {
            hint = "Folder name"
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("New folder")
            .setView(input)
            .setPositiveButton("Create") { _, _ ->
                val name = input.text?.toString()?.trim().orEmpty()
                if (name.isNotEmpty() && !name.contains('/')) {
                    if (File(parent, name).mkdir()) {
                        reloadBrowserItems()
                    } else {
                        Toast.makeText(this, "Couldn't create folder", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDetailsDialog(entry: FileEntry) {
        val msg = "Size: ${FilesHelper.formatBytes(entry.sizeBytes)}\nModified: ${FilesHelper.formatDate(entry.lastModifiedMs)}\nPath: ${entry.path}"
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(entry.name)
            .setMessage(msg)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun setWeight(view: View, weight: Float) {
        val lp = view.layoutParams as android.widget.LinearLayout.LayoutParams
        lp.weight = weight.coerceAtLeast(0.01f)
        view.layoutParams = lp
    }

    private fun registerBackCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backCallback == null) {
            val cb = android.window.OnBackInvokedCallback { handleBack() }
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                cb
            )
            backCallback = cb
        }
    }

    private fun unregisterBackCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backCallback?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
            backCallback = null
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
