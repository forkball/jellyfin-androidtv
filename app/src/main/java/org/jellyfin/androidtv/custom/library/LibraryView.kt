package org.jellyfin.androidtv.custom.library

import androidx.annotation.StringRes
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.constant.Extras
import org.jellyfin.androidtv.custom.libraryGridFields
import org.jellyfin.androidtv.ui.browsing.BrowseGridFragment
import org.jellyfin.androidtv.ui.browsing.BrowsingUtils
import org.jellyfin.androidtv.ui.navigation.Destination
import org.jellyfin.androidtv.ui.navigation.Destinations
import org.jellyfin.androidtv.ui.navigation.fragmentDestination
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.serializer.toUUID
import kotlinx.serialization.json.Json

const val EXTRA_LIBRARY_VIEW = "custom_library_view"
const val EXTRA_STUDIO_ID = "custom_studio_id"
const val EXTRA_STUDIO_NAME = "custom_studio_name"

/** The ways to look at a library, as in the menu of our web app. */
enum class LibraryView {
	ITEMS,
	SUGGESTIONS,
	FAVORITES,
	COLLECTIONS,
	GENRES,
	STUDIOS,
	EPISODES,
	PLAYLISTS;

	@StringRes
	fun getLabel(type: CollectionType?) = when (this) {
		ITEMS -> if (type == CollectionType.TVSHOWS) R.string.custom_shows else R.string.lbl_movies
		SUGGESTIONS -> R.string.custom_suggestions
		FAVORITES -> R.string.lbl_favorites
		COLLECTIONS -> R.string.lbl_collections
		GENRES -> R.string.lbl_genres
		STUDIOS -> if (type == CollectionType.TVSHOWS) R.string.custom_networks else R.string.custom_studios
		EPISODES -> R.string.lbl_episodes
		PLAYLISTS -> R.string.lbl_playlists
	}

	/** The text for when there is nothing to show. */
	@StringRes
	fun getEmptyText() = when (this) {
		FAVORITES -> R.string.custom_no_favorites
		COLLECTIONS -> R.string.custom_no_collections
		PLAYLISTS -> R.string.custom_no_playlists
		else -> R.string.lbl_no_items
	}

	companion object {
		@JvmStatic
		fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: ITEMS
	}
}

/** Gets the entries of the menu, in the order of our web app. Other types of libraries have no menu. */
fun getLibraryViews(type: CollectionType?) = when (type) {
	CollectionType.MOVIES -> listOf(
		LibraryView.ITEMS, LibraryView.SUGGESTIONS, LibraryView.FAVORITES, LibraryView.COLLECTIONS,
		LibraryView.GENRES, LibraryView.STUDIOS, LibraryView.PLAYLISTS,
	)

	CollectionType.TVSHOWS -> listOf(
		LibraryView.ITEMS, LibraryView.SUGGESTIONS, LibraryView.GENRES, LibraryView.STUDIOS,
		LibraryView.EPISODES, LibraryView.COLLECTIONS, LibraryView.PLAYLISTS,
	)

	else -> emptyList()
}

fun getLibraryItemType(type: CollectionType?) = if (type == CollectionType.TVSHOWS) BaseItemKind.SERIES else BaseItemKind.MOVIE

/** Creates the request for a view that is shown as a grid of posters. */
fun createLibraryViewRequest(library: BaseItemDto, view: LibraryView, studioId: String?): GetItemsRequest = when (view) {
	LibraryView.COLLECTIONS -> BrowsingUtils.createCollectionsRequest(library.id).copy(fields = libraryGridFields)
	LibraryView.PLAYLISTS -> BrowsingUtils.createPlaylistsRequest().copy(fields = libraryGridFields)
	LibraryView.EPISODES -> BrowsingUtils.createBrowseGridItemsRequest(library).copy(includeItemTypes = setOf(BaseItemKind.EPISODE))
	else -> BrowsingUtils.createBrowseGridItemsRequest(library).copy(studioIds = studioId?.let { setOf(it.toUUID()) })
}

fun getLibraryViewDestination(library: BaseItemDto, view: LibraryView): Destination.Fragment {
	val isShows = library.collectionType == CollectionType.TVSHOWS

	return when (view) {
		LibraryView.ITEMS -> Destinations.libraryBrowser(library)
		LibraryView.GENRES -> Destinations.libraryByGenres(library, getLibraryItemType(library.collectionType).serialName)
		LibraryView.SUGGESTIONS if isShows -> fragmentDestination<SuggestedShowsFragment> {
			putString(Extras.Folder, Json.encodeToString(library))
		}

		LibraryView.SUGGESTIONS -> Destinations.librarySuggestions(library)
		LibraryView.STUDIOS -> fragmentDestination<StudiosFragment> {
			putString(Extras.Folder, Json.encodeToString(library))
		}

		else -> fragmentDestination<BrowseGridFragment> {
			putString(Extras.Folder, Json.encodeToString(library))
			putString(EXTRA_LIBRARY_VIEW, view.name)
		}
	}
}

/** The titles of one studio. */
fun getStudioDestination(library: BaseItemDto, studio: BaseItemDto) = fragmentDestination<BrowseGridFragment> {
	putString(Extras.Folder, Json.encodeToString(library))
	putString(EXTRA_LIBRARY_VIEW, LibraryView.STUDIOS.name)
	putString(EXTRA_STUDIO_ID, studio.id.toString())
	putString(EXTRA_STUDIO_NAME, studio.name)
}
