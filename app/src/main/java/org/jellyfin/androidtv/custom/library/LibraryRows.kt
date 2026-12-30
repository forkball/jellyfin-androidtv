package org.jellyfin.androidtv.custom.library

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.jellyfin.androidtv.custom.libraryGridFields
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import java.time.LocalDateTime

private const val ROW_COUNT = 20

private fun createRequest(library: BaseItemDto) = GetItemsRequest(
	parentId = library.id,
	includeItemTypes = setOf(getLibraryItemType(library.collectionType)),
	recursive = true,
	imageTypeLimit = 1,
	fields = libraryGridFields,
)

/** The titles on the watchlist that are not watched yet. Our web app stores the watchlist as Jellyfin's "like" rating. */
suspend fun loadWatchlist(api: ApiClient, library: BaseItemDto): List<BaseItemDto> = api.itemsApi.getItems(
	createRequest(library).copy(
		filters = setOf(ItemFilter.LIKES, ItemFilter.IS_UNPLAYED),
		sortBy = setOf(ItemSortBy.SORT_NAME),
		enableTotalRecordCount = false,
	)
).content.items

/** The titles that were added last. A show also counts as new when it gets new episodes. */
fun createRecentlyAddedRequest(library: BaseItemDto) = createRequest(library).copy(
	sortBy = setOf(
		if (library.collectionType == CollectionType.TVSHOWS) ItemSortBy.DATE_LAST_CONTENT_ADDED else ItemSortBy.DATE_CREATED,
		ItemSortBy.SORT_NAME,
	),
	sortOrder = setOf(SortOrder.DESCENDING, SortOrder.ASCENDING),
)

/** The titles of a genre, the ones that were added last first. */
fun createGenreRequest(library: BaseItemDto, genre: BaseItemDto) = createRequest(library).copy(
	genreIds = setOf(genre.id),
	sortBy = setOf(ItemSortBy.DATE_CREATED, ItemSortBy.SORT_NAME),
	sortOrder = setOf(SortOrder.DESCENDING, SortOrder.ASCENDING),
)

/** Combines episodes that are not finished with the next episodes of other shows, each show once. */
fun getContinueWatching(unfinished: List<BaseItemDto>, nextUp: List<BaseItemDto>): List<BaseItemDto> = (unfinished + nextUp)
	.distinctBy { it.seriesId ?: it.id }
	.take(ROW_COUNT)

/** Gets what was started and not finished, the last one watched first. For shows also the episode to watch next. */
suspend fun loadContinueWatching(api: ApiClient, library: BaseItemDto, nextUpDateCutoff: LocalDateTime?): List<BaseItemDto> = coroutineScope {
	val isShows = library.collectionType == CollectionType.TVSHOWS
	val unfinished = async {
		api.itemsApi.getResumeItems(
			parentId = library.id,
			includeItemTypes = setOf(if (isShows) BaseItemKind.EPISODE else BaseItemKind.MOVIE),
			limit = ROW_COUNT,
			imageTypeLimit = 1,
			fields = libraryGridFields,
			enableTotalRecordCount = false,
		).content.items
	}
	val nextUp = async {
		if (!isShows) emptyList()
		else api.tvShowsApi.getNextUp(
			parentId = library.id,
			limit = ROW_COUNT,
			imageTypeLimit = 1,
			fields = libraryGridFields,
			nextUpDateCutoff = nextUpDateCutoff,
			enableResumable = false,
			enableTotalRecordCount = false,
		).content.items
	}
	getContinueWatching(unfinished.await(), nextUp.await())
}
