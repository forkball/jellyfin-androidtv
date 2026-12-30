package org.jellyfin.androidtv.custom.library

import org.jellyfin.androidtv.custom.libraryGridFields
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import java.util.UUID

private const val RECENT_COUNT = 20
private const val RECENT_EPISODES = 100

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

/** Gets the shows of the episodes that were watched last, each show once. */
fun getRecentSeriesIds(episodes: List<BaseItemDto>): List<UUID> = episodes
	.filter { it.userData?.lastPlayedDate != null }
	.mapNotNull { it.seriesId }
	.distinct()
	.take(RECENT_COUNT)

/** Gets the movies or shows that were watched last, also when they are not finished. */
suspend fun loadRecentlyWatched(api: ApiClient, library: BaseItemDto): List<BaseItemDto> {
	val isShows = library.collectionType == CollectionType.TVSHOWS
	val recent = api.itemsApi.getItems(
		createRequest(library).copy(
			includeItemTypes = setOf(if (isShows) BaseItemKind.EPISODE else BaseItemKind.MOVIE),
			sortBy = setOf(ItemSortBy.DATE_PLAYED),
			sortOrder = setOf(SortOrder.DESCENDING),
			limit = if (isShows) RECENT_EPISODES else RECENT_COUNT,
			enableTotalRecordCount = false,
		)
	).content.items
	// Titles that were never played are at the end of the list
	if (!isShows) return recent.filter { it.userData?.lastPlayedDate != null }

	val ids = getRecentSeriesIds(recent)
	if (ids.isEmpty()) return emptyList()
	val series = api.itemsApi.getItems(ids = ids, imageTypeLimit = 1, fields = libraryGridFields).content.items
	return ids.mapNotNull { id -> series.find { it.id == id } }
}
