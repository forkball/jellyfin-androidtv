package org.jellyfin.androidtv.custom.library

import androidx.annotation.StringRes
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.constant.Extras
import org.jellyfin.androidtv.custom.libraryGridFields
import org.jellyfin.androidtv.ui.browsing.BrowseGridFragment
import org.jellyfin.androidtv.ui.browsing.BrowsingUtils
import org.jellyfin.androidtv.ui.navigation.Destination
import org.jellyfin.androidtv.ui.navigation.Destinations
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.androidtv.ui.navigation.fragmentDestination
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import kotlinx.serialization.json.Json

const val EXTRA_LIBRARY_VIEW = "custom_library_view"

/** The ways to look at a library, as in the menu of our web app. */
enum class LibraryView {
	/** The first page, with the genres. */
	HOME,
	ITEMS,
	SUGGESTIONS,
	FAVORITES,
	COLLECTIONS,
	EPISODES;

	@StringRes
	fun getLabel(type: CollectionType?) = when (this) {
		HOME -> R.string.lbl_genres
		ITEMS -> if (type == CollectionType.TVSHOWS) R.string.custom_all_shows else R.string.custom_all_movies
		SUGGESTIONS -> R.string.custom_suggestions
		FAVORITES -> R.string.lbl_favorites
		COLLECTIONS -> R.string.lbl_collections
		EPISODES -> R.string.lbl_episodes
	}

	/** The text for when there is nothing to show. */
	@StringRes
	fun getEmptyText() = when (this) {
		FAVORITES -> R.string.custom_no_favorites
		COLLECTIONS -> R.string.custom_no_collections
		else -> R.string.lbl_no_items
	}

	companion object {
		@JvmStatic
		fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: ITEMS
	}
}

/** Gets the entries of the menu, starting with the first page. Other types of libraries have no menu. */
fun getLibraryViews(type: CollectionType?) = when (type) {
	CollectionType.MOVIES -> listOf(
		LibraryView.HOME, LibraryView.ITEMS, LibraryView.SUGGESTIONS, LibraryView.FAVORITES,
		LibraryView.COLLECTIONS,
	)

	CollectionType.TVSHOWS -> listOf(
		LibraryView.HOME, LibraryView.ITEMS, LibraryView.SUGGESTIONS, LibraryView.EPISODES,
		LibraryView.COLLECTIONS,
	)

	else -> emptyList()
}

fun getLibraryItemType(type: CollectionType?) = if (type == CollectionType.TVSHOWS) BaseItemKind.SERIES else BaseItemKind.MOVIE

/** Creates the request for a view that is shown as a grid of posters. */
fun createLibraryViewRequest(library: BaseItemDto, view: LibraryView): GetItemsRequest = when (view) {
	LibraryView.COLLECTIONS -> BrowsingUtils.createCollectionsRequest(library.id).copy(fields = libraryGridFields)
	LibraryView.EPISODES -> BrowsingUtils.createBrowseGridItemsRequest(library).copy(includeItemTypes = setOf(BaseItemKind.EPISODE))
	else -> BrowsingUtils.createBrowseGridItemsRequest(library)
}

/** The titles of a genre, the ones that were added last first. */
fun createGenreRequest(library: BaseItemDto, genre: BaseItemDto) = GetItemsRequest(
	parentId = library.id,
	genreIds = setOf(genre.id),
	includeItemTypes = setOf(getLibraryItemType(library.collectionType)),
	recursive = true,
	imageTypeLimit = 1,
	fields = libraryGridFields,
	sortBy = setOf(ItemSortBy.DATE_CREATED, ItemSortBy.SORT_NAME),
	sortOrder = setOf(SortOrder.DESCENDING, SortOrder.ASCENDING),
)

/** Opens another view of a library. They are always opened from the first page, so back returns to it. */
fun openLibraryView(navigationRepository: NavigationRepository, library: BaseItemDto, current: LibraryView, selected: LibraryView) {
	when (selected) {
		current -> Unit
		LibraryView.HOME -> navigationRepository.goBack()
		else -> navigationRepository.navigate(getLibraryViewDestination(library, selected), replace = current != LibraryView.HOME)
	}
}

fun getLibraryViewDestination(library: BaseItemDto, view: LibraryView): Destination.Fragment {
	val isShows = library.collectionType == CollectionType.TVSHOWS

	return when (view) {
		LibraryView.ITEMS -> Destinations.libraryBrowser(library)
		LibraryView.HOME -> fragmentDestination<LibraryHomeFragment> {
			putString(Extras.Folder, Json.encodeToString(library))
		}

		LibraryView.SUGGESTIONS if isShows -> fragmentDestination<SuggestedShowsFragment> {
			putString(Extras.Folder, Json.encodeToString(library))
		}

		LibraryView.SUGGESTIONS -> Destinations.librarySuggestions(library)
		else -> fragmentDestination<BrowseGridFragment> {
			putString(Extras.Folder, Json.encodeToString(library))
			putString(EXTRA_LIBRARY_VIEW, view.name)
		}
	}
}
