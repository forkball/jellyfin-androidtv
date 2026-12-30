package org.jellyfin.androidtv.custom

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.jellyfin.androidtv.custom.library.LibraryView
import org.jellyfin.androidtv.custom.library.createLibraryViewRequest
import org.jellyfin.androidtv.custom.library.getLibraryViews
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.MediaType
import java.util.UUID

private fun library(type: CollectionType) = BaseItemDto(
	id = UUID.randomUUID(),
	type = BaseItemKind.COLLECTION_FOLDER,
	mediaType = MediaType.UNKNOWN,
	collectionType = type,
)

class LibraryViewTests : FunSpec({
	test("only movies and shows have a menu, and it starts with the library itself") {
		getLibraryViews(CollectionType.MOVIES).first() shouldBe LibraryView.ITEMS
		getLibraryViews(CollectionType.TVSHOWS).first() shouldBe LibraryView.ITEMS
		getLibraryViews(CollectionType.MUSIC).shouldBeEmpty()
		getLibraryViews(null).shouldBeEmpty()
	}

	test("views request their own type of item") {
		val shows = library(CollectionType.TVSHOWS)
		fun types(view: LibraryView) = createLibraryViewRequest(shows, view, null).includeItemTypes.orEmpty()

		types(LibraryView.ITEMS).shouldContainExactly(BaseItemKind.SERIES)
		types(LibraryView.EPISODES).shouldContainExactly(BaseItemKind.EPISODE)
		types(LibraryView.COLLECTIONS).shouldContainExactly(BaseItemKind.BOX_SET)
		types(LibraryView.PLAYLISTS).shouldContainExactly(BaseItemKind.PLAYLIST)
	}

	test("a studio only shows its own titles from the library") {
		val movies = library(CollectionType.MOVIES)
		val studio = UUID.randomUUID()
		val request = createLibraryViewRequest(movies, LibraryView.STUDIOS, studio.toString())

		request.parentId shouldBe movies.id
		request.studioIds.orEmpty().shouldContainExactly(studio)
		request.includeItemTypes.orEmpty().shouldContainExactly(BaseItemKind.MOVIE)
	}

	test("an unknown view is the library itself") {
		LibraryView.fromName(null) shouldBe LibraryView.ITEMS
		LibraryView.fromName("other") shouldBe LibraryView.ITEMS
		LibraryView.fromName("EPISODES") shouldBe LibraryView.EPISODES
	}
})
