package com.lagradost.cloudstream3.ui.library

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import com.google.android.material.tabs.TabLayout
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.databinding.FragmentLibraryContainerBinding
import com.lagradost.cloudstream3.ui.BaseFragment
import com.lagradost.cloudstream3.ui.download.DownloadFragment
import com.lagradost.cloudstream3.utils.UIHelper.fixSystemBarsPadding

/**
 * Library container with three sections:
 * 0 = Riwayat (watch history, any provider)
 * 1 = Penanda (bookmarks, the previous Library screen)
 * 2 = Unduhan (downloads, playable offline)
 *
 * Penanda and Unduhan reuse the existing screens (LibraryFragment and
 * DownloadFragment) as child fragments, so their behaviour is unchanged.
 * Only Riwayat is a new fragment (LibraryHistoryFragment).
 */
class LibraryContainerFragment : BaseFragment<FragmentLibraryContainerBinding>(
    BaseFragment.BindingCreator.Inflate(FragmentLibraryContainerBinding::inflate)
) {
    companion object {
        fun newInstance() = LibraryContainerFragment()

        private const val SELECTED_SECTION_KEY = "library_selected_section"

        private const val TAG_HISTORY = "library_section_history"
        private const val TAG_BOOKMARKS = "library_section_bookmarks"
        private const val TAG_DOWNLOADS = "library_section_downloads"

        /** Default section is Penanda (the previous Library screen). */
        private const val DEFAULT_SECTION = 1
    }

    private var selectedSection = DEFAULT_SECTION

    override fun fixLayout(view: View) {
        fixSystemBarsPadding(view)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(SELECTED_SECTION_KEY, selectedSection)
        super.onSaveInstanceState(outState)
    }

    override fun onBindingCreated(
        binding: FragmentLibraryContainerBinding,
        savedInstanceState: Bundle?
    ) {
        selectedSection = savedInstanceState?.getInt(SELECTED_SECTION_KEY, DEFAULT_SECTION)
            ?: DEFAULT_SECTION

        // Tabs: Riwayat | Penanda | Unduhan
        binding.librarySectionTabLayout.apply {
            addTab(newTab().setText(R.string.library_history))
            addTab(newTab().setText(R.string.library_bookmarks))
            addTab(newTab().setText(R.string.library_downloads))
            getTabAt(selectedSection)?.select()
        }

        ensureChildFragments()
        showSection(selectedSection)

        binding.librarySectionTabLayout.addOnTabSelectedListener(
            object : TabLayout.OnTabSelectedListener {
                override fun onTabSelected(tab: TabLayout.Tab?) {
                    val position = tab?.position ?: return
                    selectedSection = position
                    showSection(position)
                }

                override fun onTabUnselected(tab: TabLayout.Tab?) = Unit
                override fun onTabReselected(tab: TabLayout.Tab?) = Unit
            }
        )
    }

    /** Adds the three child fragments once (restored automatically after config change). */
    private fun ensureChildFragments() {
        val manager = childFragmentManager
        val transaction = manager.beginTransaction()

        if (manager.findFragmentByTag(TAG_HISTORY) == null) {
            transaction.add(
                R.id.library_section_container,
                LibraryHistoryFragment.newInstance(),
                TAG_HISTORY
            )
        }
        if (manager.findFragmentByTag(TAG_BOOKMARKS) == null) {
            transaction.add(
                R.id.library_section_container,
                LibraryFragment.newInstance(),
                TAG_BOOKMARKS
            )
        }
        if (manager.findFragmentByTag(TAG_DOWNLOADS) == null) {
            transaction.add(
                R.id.library_section_container,
                DownloadFragment(),
                TAG_DOWNLOADS
            )
        }

        transaction.commitNow()
    }

    private fun showSection(position: Int) {
        val manager = childFragmentManager
        val history = manager.findFragmentByTag(TAG_HISTORY)
        val bookmarks = manager.findFragmentByTag(TAG_BOOKMARKS)
        val downloads = manager.findFragmentByTag(TAG_DOWNLOADS)

        val transaction = manager.beginTransaction()
        listOf(
            history to (position == 0),
            bookmarks to (position == 1),
            downloads to (position == 2),
        ).forEach { (fragment, show) ->
            fragment?.let {
                if (show) transaction.show(it) else transaction.hide(it)
            }
        }
        transaction.commit()
    }
}
