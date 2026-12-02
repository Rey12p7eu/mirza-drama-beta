package com.lagradost.cloudstream3.ui.library

import android.app.AlertDialog
import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.databinding.FragmentLibraryHistoryBinding
import com.lagradost.cloudstream3.ui.BaseFragment
import com.lagradost.cloudstream3.ui.home.HomeViewModel
import com.lagradost.cloudstream3.ui.search.SEARCH_ACTION_PLAY_FILE
import com.lagradost.cloudstream3.ui.search.SearchClickCallback
import com.lagradost.cloudstream3.ui.search.SearchHelper
import com.lagradost.cloudstream3.utils.DataStoreHelper
import com.lagradost.cloudstream3.utils.UIHelper.fixSystemBarsPadding
import kotlinx.coroutines.launch

/**
 * Riwayat tontonan — all providers/extensions, newest first, shown as rows.
 * Each row shows the title, the episode + watch position (minute) and the
 * extension that was used. Tap a row to resume (streaming) or play the
 * downloaded file offline. Tap the row menu to remove it from the history.
 */
class LibraryHistoryFragment : BaseFragment<FragmentLibraryHistoryBinding>(
    BaseFragment.BindingCreator.Inflate(FragmentLibraryHistoryBinding::inflate)
) {
    companion object {
        fun newInstance() = LibraryHistoryFragment()
    }

    private val adapter = LibraryListAdapter()

    override fun fixLayout(view: View) {
        fixSystemBarsPadding(view)
    }

    override fun onBindingCreated(
        binding: FragmentLibraryHistoryBinding,
        savedInstanceState: Bundle?
    ) {
        binding.historyRecyclerview.adapter = adapter
        loadHistory()
    }

    override fun onResume() {
        super.onResume()
        // Refresh in case the user just watched something and came back.
        loadHistory()
    }

    private fun loadHistory() {
        val binding = binding ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            val items = HomeViewModel.getResumeWatching().orEmpty()
            val rows = items.map { card ->
                val pos = card.watchPos
                val timeText = pos?.let {
                    "${formatWatchMinutes(it.position)} / ${formatWatchMinutes(it.duration)}"
                }
                val episodeText = when {
                    card.episode != null && card.season != null ->
                        "S${card.season} E${card.episode}"

                    card.episode != null -> "Episode ${card.episode}"
                    else -> null
                }
                val line2 = listOfNotNull(episodeText, timeText).joinToString(" • ")
                    .ifEmpty { null }
                LibraryListRow(
                    key = card.parentId?.toString() ?: card.id?.toString() ?: card.url,
                    title = card.name,
                    posterUrl = card.posterUrl,
                    posterHeaders = card.posterHeaders,
                    line2 = line2,
                    line3 = card.apiName,
                    onClick = { view ->
                        SearchHelper.handleSearchClickCallback(
                            SearchClickCallback(
                                SEARCH_ACTION_PLAY_FILE,
                                view,
                                -1,
                                card
                            )
                        )
                    },
                    onMenuClick = { showRemoveDialog(card) },
                )
            }
            adapter.submitList(rows)
            binding.historyEmptyTextview.isVisible = rows.isEmpty()
        }
    }

    private fun showRemoveDialog(card: DataStoreHelper.ResumeWatchingResult) {
        val context = context ?: return
        AlertDialog.Builder(context)
            .setTitle(card.name)
            .setMessage(R.string.library_history_remove_confirm)
            .setPositiveButton(R.string.delete) { _, _ ->
                DataStoreHelper.removeLastWatched(card.parentId)
                loadHistory()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
