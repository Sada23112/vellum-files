package app.vellum.files.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import app.vellum.files.R
import app.vellum.files.model.FileCategory
import app.vellum.files.model.FileEntry
import app.vellum.files.model.FilesHelper

class FileListAdapter(
    private val onClick: (FileEntry) -> Unit,
    private val onLongClick: (FileEntry) -> Unit
) : RecyclerView.Adapter<FileListAdapter.Holder>() {

    private var items: List<FileEntry> = emptyList()
    private var selectedPaths: Set<String> = emptySet()
    private var multiSelectMode: Boolean = false
    private val tintCache = HashMap<Int, ColorStateList>()

    fun submit(newItems: List<FileEntry>, selected: Set<String>, inMultiSelect: Boolean) {
        items = newItems
        selectedPaths = selected
        multiSelectMode = inMultiSelect
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_file_row, parent, false)
        return Holder(view)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val entry = items[position]
        val ctx = holder.itemView.context

        holder.name.text = entry.name
        holder.meta.text = if (entry.isDirectory) {
            "Folder · ${FilesHelper.formatDate(entry.lastModifiedMs)}"
        } else {
            "${FilesHelper.formatBytes(entry.sizeBytes)} · ${FilesHelper.formatDate(entry.lastModifiedMs)}"
        }

        val (iconRes, tintRes) = when {
            entry.isDirectory -> R.drawable.ic_folder to R.color.vellum_primary
            entry.category == FileCategory.DOCS -> R.drawable.ic_doc to R.color.vellum_primary
            entry.category == FileCategory.APKS -> R.drawable.ic_apk to R.color.vellum_tertiary
            entry.category == FileCategory.IMAGES -> R.drawable.ic_image to R.color.vellum_secondary
            entry.category == FileCategory.VIDEOS -> R.drawable.ic_video to R.color.vellum_secondary
            entry.category == FileCategory.AUDIO -> R.drawable.ic_audio to R.color.vellum_on_surface_variant
            else -> R.drawable.ic_doc to R.color.vellum_text_muted
        }
        holder.icon.setImageResource(iconRes)
        val tint = tintCache.getOrPut(tintRes) {
            ColorStateList.valueOf(ContextCompat.getColor(ctx, tintRes))
        }
        holder.icon.imageTintList = tint

        val isSelected = entry.path in selectedPaths
        if (multiSelectMode) {
            holder.check.visibility = View.VISIBLE
            holder.check.text = if (isSelected) "✓" else "○"
            holder.check.setTextColor(
                ContextCompat.getColor(
                    ctx,
                    if (isSelected) R.color.vellum_primary else R.color.vellum_text_muted
                )
            )
        } else {
            holder.check.visibility = View.GONE
        }

        holder.itemView.setOnClickListener { onClick(entry) }
        holder.itemView.setOnLongClickListener {
            onLongClick(entry)
            true
        }
    }

    class Holder(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.fileIcon)
        val name: TextView = v.findViewById(R.id.fileName)
        val meta: TextView = v.findViewById(R.id.fileMeta)
        val check: TextView = v.findViewById(R.id.fileCheck)
    }
}
