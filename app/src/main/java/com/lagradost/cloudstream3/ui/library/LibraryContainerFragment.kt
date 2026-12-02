package com.lagradost.cloudstream3.ui.library

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.google.android.material.tabs.TabLayoutMediator
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.databinding.FragmentLibraryContainerBinding
import com.lagradost.cloudstream3.ui.BaseFragment
import com.lagradost.cloudstream3.utils.UIHelper.fixSystemBarsPadding
import com.lagradost.cloudstream3.utils.UIHelper.navigate

/**
 * Library with two swipeable sections:
 * 0 = Riwayat (watch history, any provider) — the default view.
 * 1 = Unduhan (downloads, playable offline).
 *
 * Penanda (bookmarks) is no longer a tab. It lives behind the Penanda
 * button at the bottom right; tapping it opens the bookmarks screen
 * (the previous Library screen, with its status tabs and Sort button).
 */
class LibraryContainerFragment : BaseFragment<FragmentLibraryContainerBinding>(
    BaseFragment.BindingCreator.Inflate(FragmentLibraryContainerBinding::inflate)
) {
    companion object {
        fun newInstance() = LibraryContainerFragment()
    }

    override fun fixLayout(view: View) {
        fixSystemBarsPadding(view)
    }

    override fun onBindingCreated(
        binding: FragmentLibraryContainerBinding,
        savedInstanceState: Bundle?
    ) {
        binding.librarySectionViewpager.adapter = object : FragmentStateAdapter(this) {
            override fun getItemCount(): Int = 2

            override fun createFragment(position: Int): Fragment {
                return when (position) {
                    0 -> LibraryHistoryFragment.newInstance()
                    else -> LibraryDownloadsFragment.newInstance()
                }
            }
        }

        TabLayoutMediator(
            binding.librarySectionTabLayout,
            binding.librarySectionViewpager,
        ) { tab, position ->
            tab.text = when (position) {
                0 -> getString(R.string.library_history)
                else -> getString(R.string.library_downloads)
            }
        }.attach()

        // Default view is Riwayat.
        binding.librarySectionViewpager.setCurrentItem(0, false)

        binding.libraryBookmarksButton.setOnClickListener {
            activity?.navigate(R.id.navigation_library_bookmarks)
        }
    }
}
