package com.lagradost.cloudstream3.ui.library

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.lagradost.cloudstream3.databinding.LibraryListRowBinding
import com.lagradost.cloudstream3.utils.ImageModuleCoil.loadImage

/**
 * One row in the Library list (Riwayat / Unduhan), styled like a file list:
 * poster thumbnail on the left, title + two detail lines in the middle,
 * and a menu button on the right.
 */
data class LibraryListRow(
    /** Stable key for DiffUtil (must be unique per item). */
    val key: String,
    val title: String,
    val posterUrl: String?,
    val posterHeaders: Map<String, String>?,
    /** e.g. "Episode 5 • 12:34 / 45:00" */
    val line2: String?,
    /** e.g. "Drakor" (extension) */
    val line3: String?,
    val onClick: (View) -> Unit,
    val onMenuClick: (() -> Unit)?,
)

class LibraryListAdapter : ListAdapter<LibraryListRow, LibraryListAdapter.ViewHolder>(
    object : DiffUtil.ItemCallback<LibraryListRow>() {
        override fun areItemsTheSame(oldItem: LibraryListRow, newItem: LibraryListRow): Boolean {
            return oldItem.key == newItem.key
        }

        override fun areContentsTheSame(oldItem: LibraryListRow, newItem: LibraryListRow): Boolean {
            return oldItem == newItem
        }
    }
) {
    class ViewHolder(val binding: LibraryListRowBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = LibraryListRowBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        holder.binding.apply {
            libraryRowPoster.loadImage(item.posterUrl, item.posterHeaders)
            libraryRowTitle.text = item.title
            libraryRowLine2.text = item.line2
            libraryRowLine3.text = item.line3
            libraryRowRoot.setOnClickListener { item.onClick(it) }
            libraryRowMenu.setOnClickListener { item.onMenuClick?.invoke() }
        }
    }
}

/** Formats a millisecond position as "M:SS" (e.g. 754000 -> "12:34"). */
fun formatWatchMinutes(positionMs: Long): String {
    val totalSeconds = positionMs / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
