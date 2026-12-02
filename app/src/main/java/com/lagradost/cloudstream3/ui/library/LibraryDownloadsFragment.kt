package com.lagradost.cloudstream3.ui.library

import android.os.Bundle
import android.text.format.Formatter.formatShortFileSize
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.activityViewModels
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.databinding.FragmentLibraryDownloadsBinding
import com.lagradost.cloudstream3.isEpisodeBased
import com.lagradost.cloudstream3.mvvm.Resource
import com.lagradost.cloudstream3.mvvm.observe
import com.lagradost.cloudstream3.ui.BaseFragment
import com.lagradost.cloudstream3.ui.download.DOWNLOAD_ACTION_PLAY_FILE
import com.lagradost.cloudstream3.ui.download.DownloadButtonSetup.handleDownloadClick
import com.lagradost.cloudstream3.ui.download.DownloadChildFragment
import com.lagradost.cloudstream3.ui.download.DownloadClickEvent
import com.lagradost.cloudstream3.ui.download.DownloadViewModel
import com.lagradost.cloudstream3.utils.DOWNLOAD_EPISODE_CACHE
import com.lagradost.cloudstream3.utils.DataStore.getFolderName
import com.lagradost.cloudstream3.utils.DataStoreHelper.getViewPos
import com.lagradost.cloudstream3.utils.UIHelper.fixSystemBarsPadding
import com.lagradost.cloudstream3.utils.UIHelper.navigate

/**
 * Unduhan — downloaded films/videos, shown as rows and playable offline
 * directly from here. Each row shows the title, the episode + watch
 * position (minute) and the extension that was used.
 * Tap a series to open its episode list, tap a film to play it offline.
 * Tap the row menu to delete the download.
 */
class LibraryDownloadsFragment : BaseFragment<FragmentLibraryDownloadsBinding>(
    BaseFragment.BindingCreator.Inflate(FragmentLibraryDownloadsBinding::inflate)
) {
    companion object {
        fun newInstance() = LibraryDownloadsFragment()
    }

    private val downloadViewModel: DownloadViewModel by activityViewModels()
    private val adapter = LibraryListAdapter()

    override fun fixLayout(view: View) {
        fixSystemBarsPadding(view)
    }

    override fun onBindingCreated(
        binding: FragmentLibraryDownloadsBinding,
        savedInstanceState: Bundle?
    ) {
        binding.downloadsRecyclerview.adapter = adapter

        observe(downloadViewModel.headerCards) { cards ->
            val headers = (cards as? Resource.Success)?.value.orEmpty()
            val context = context
            val rows = headers.map { header ->
                val data = header.data
                val child = header.child
                val pos = child?.let { getViewPos(it.id) }
                val timeText = pos?.let {
                    "${formatWatchMinutes(it.position)} / ${formatWatchMinutes(it.duration)}"
                }
                val episodeText = when {
                    child?.episode != null && child.season != null ->
                        "S${child.season} E${child.episode}"

                    child?.episode != null -> "Episode ${child.episode}"
                    header.totalDownloads > 1 -> "${header.totalDownloads} episode"
                    else -> null
                }
                val line2 = listOfNotNull(
                    if (header.totalDownloads > 1 && episodeText?.startsWith("Episode") == true)
                        "${header.totalDownloads} episode" else null,
                    episodeText,
                    timeText,
                ).joinToString(" • ").ifEmpty { null }
                val sizeText = context?.let {
                    formatShortFileSize(it, header.totalBytes)
                }
                val line3 = listOfNotNull(data.apiName, sizeText)
                    .joinToString(" • ").ifEmpty { null }

                LibraryListRow(
                    key = data.id.toString(),
                    title = data.name,
                    posterUrl = data.poster,
                    posterHeaders = null,
                    line2 = line2,
                    line3 = line3,
                    onClick = {
                        if (data.type.isEpisodeBased()) {
                            val folder = getFolderName(
                                DOWNLOAD_EPISODE_CACHE,
                                data.id.toString()
                            )
                            activity?.navigate(
                                R.id.navigation_download_child,
                                DownloadChildFragment.newInstance(data.name, folder)
                            )
                        } else {
                            child?.let {
                                handleDownloadClick(
                                    DownloadClickEvent(DOWNLOAD_ACTION_PLAY_FILE, it)
                                )
                            }
                        }
                    },
                    onMenuClick = {
                        context?.let {
                            downloadViewModel.handleSingleDelete(it, data.id)
                        }
                    },
                )
            }
            adapter.submitList(rows)
            binding.downloadsEmptyTextview.isVisible = rows.isEmpty()
        }

        context?.let { downloadViewModel.updateHeaderList(it) }
    }

    override fun onResume() {
        super.onResume()
        context?.let { downloadViewModel.updateHeaderList(it) }
    }
}
