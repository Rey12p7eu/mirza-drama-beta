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
import com.lagradost.cloudstream3.ui.search.SEARCH_ACTION_LOAD
import com.lagradost.cloudstream3.ui.setRecycledViewPool
import com.lagradost.cloudstream3.ui.search.SEARCH_ACTION_PLAY_FILE
import com.lagradost.cloudstream3.ui.search.SEARCH_ACTION_SHOW_METADATA
import com.lagradost.cloudstream3.ui.search.SearchAdapter
import com.lagradost.cloudstream3.ui.search.SearchHelper
import com.lagradost.cloudstream3.utils.DataStoreHelper
import com.lagradost.cloudstream3.utils.UIHelper.fixSystemBarsPadding
import kotlinx.coroutines.launch

/**
 * Riwayat tontonan — all providers/extensions, newest first.
 * Tap a poster to resume (streaming) or play the downloaded file offline.
 * Long-press a poster to remove it from the history.
 */
class LibraryHistoryFragment : BaseFragment<FragmentLibraryHistoryBinding>(
    BaseFragment.BindingCreator.Inflate(FragmentLibraryHistoryBinding::inflate)
) {
    companion object {
        fun newInstance() = LibraryHistoryFragment()
    }

    override fun fixLayout(view: View) {
        fixSystemBarsPadding(view)
    }

    override fun onBindingCreated(
        binding: FragmentLibraryHistoryBinding,
        savedInstanceState: Bundle?
    ) {
        binding.historyRecyclerview.setRecycledViewPool(SearchAdapter.sharedPool)
        binding.historyRecyclerview.adapter =
            SearchAdapter(binding.historyRecyclerview, false) { callback ->
                when (callback.action) {
                    SEARCH_ACTION_PLAY_FILE, SEARCH_ACTION_LOAD -> {
                        SearchHelper.handleSearchClickCallback(callback)
                    }

                    SEARCH_ACTION_SHOW_METADATA -> {
                        val card = callback.card
                        if (card is DataStoreHelper.ResumeWatchingResult) {
                            showRemoveDialog(card)
                        }
                    }
                }
            }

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
            val adapter = binding.historyRecyclerview.adapter as? SearchAdapter
            adapter?.submitList(items)
            binding.historyEmptyTextview.isVisible = items.isEmpty()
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
