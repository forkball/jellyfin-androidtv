package org.jellyfin.androidtv.custom.library

import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.TextUnderButton
import org.jellyfin.androidtv.ui.itemdetail.FullDetailsFragment
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.koin.android.ext.android.inject
import timber.log.Timber

/** The watchlist only has movies and shows, as in our web app. */
fun canAddToWatchlist(item: BaseItemDto) = item.userData != null && (item.type == BaseItemKind.MOVIE || item.type == BaseItemKind.SERIES)

/** Creates the button that adds the title of a details page to the watchlist, or removes it. */
fun FullDetailsFragment.createWatchlistButton(item: BaseItemDto, buttonSize: Int): TextUnderButton {
	val api by inject<ApiClient>()
	var isOnWatchlist = item.userData?.likes == true
	var isSaving = false

	lateinit var button: TextUnderButton
	fun update() {
		button.setIcon(if (isOnWatchlist) R.drawable.custom_bookmark else R.drawable.custom_bookmark_border, buttonSize)
		button.setLabel(getString(if (isOnWatchlist) R.string.custom_watchlist_remove else R.string.custom_watchlist_add))
	}

	button = TextUnderButton.create(requireContext(), R.drawable.custom_bookmark_border, buttonSize, 2) {
		if (isSaving) return@create
		isSaving = true
		lifecycleScope.launch {
			try {
				withContext(Dispatchers.IO) {
					// Removes the rating instead of setting it to false, which would mean a dislike
					if (isOnWatchlist) api.userLibraryApi.deleteUserItemRating(itemId = item.id)
					else api.userLibraryApi.updateUserItemRating(itemId = item.id, likes = true)
				}
				isOnWatchlist = !isOnWatchlist
				if (isAdded) update()
			} catch (error: ApiClientException) {
				Timber.w(error, "Unable to change the watchlist")
				context?.let { Toast.makeText(it, R.string.custom_watchlist_failed, Toast.LENGTH_LONG).show() }
			} finally {
				isSaving = false
			}
		}
	}
	update()
	return button
}
