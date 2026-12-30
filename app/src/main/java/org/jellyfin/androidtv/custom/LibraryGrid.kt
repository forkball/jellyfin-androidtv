package org.jellyfin.androidtv.custom

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.data.repository.ItemRepository
import org.jellyfin.androidtv.ui.browsing.BrowseGridFragment
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.MediaSourceInfo
import timber.log.Timber
import java.util.function.Consumer

/**
 * The fields for the posters of a movie or show library. Leaves out the media details, which made each page about 20 times
 * larger. Only the selected item needs those, see [loadMediaSource].
 */
val libraryGridFields = ItemRepository.browseFields + ItemFields.DISPLAY_PREFERENCES_ID

/** Loads the details for the resolution, HDR and audio labels of the selected movie. */
fun BrowseGridFragment.loadMediaSource(api: ApiClient, item: BaseItemDto?, onLoaded: Consumer<MediaSourceInfo>): Job? {
	if (item?.type != BaseItemKind.MOVIE || !item.mediaSources.isNullOrEmpty()) return null

	return viewLifecycleOwner.lifecycleScope.launch {
		try {
			val result = withContext(Dispatchers.IO) {
				api.itemsApi.getItems(
					ids = setOf(item.id),
					fields = setOf(ItemFields.MEDIA_SOURCES),
				).content
			}
			result.items.firstOrNull()?.mediaSources?.firstOrNull()?.let(onLoaded::accept)
		} catch (err: ApiClientException) {
			Timber.w(err, "Unable to load the media details of ${item.id}")
		}
	}
}
