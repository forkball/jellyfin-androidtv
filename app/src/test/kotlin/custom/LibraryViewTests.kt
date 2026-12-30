package org.jellyfin.androidtv.custom

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.jellyfin.androidtv.custom.library.LibraryView
import org.jellyfin.androidtv.custom.library.createLibraryViewRequest
import org.jellyfin.androidtv.custom.library.getLibraryViews
import org.jellyfin.androidtv.custom.library.getRecentSeriesIds
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.api.UserItemDataDto
import java.time.LocalDateTime
import java.util.UUID

private fun library(type: CollectionType) = BaseItemDto(
	id = UUID.randomUUID(),
	type = BaseItemKind.COLLECTION_FOLDER,
	mediaType = MediaType.UNKNOWN,
	collectionType = type,
)

class LibraryViewTests : FunSpec({
	test("only movies and shows have a menu, and it starts with the first page") {
		getLibraryViews(CollectionType.MOVIES).first() shouldBe LibraryView.HOME
		getLibraryViews(CollectionType.TVSHOWS).first() shouldBe LibraryView.HOME
		getLibraryViews(CollectionType.MUSIC).shouldBeEmpty()
		getLibraryViews(null).shouldBeEmpty()
	}

	test("views request their own type of item") {
		val shows = library(CollectionType.TVSHOWS)
		fun types(view: LibraryView) = createLibraryViewRequest(shows, view).includeItemTypes.orEmpty()

		types(LibraryView.ITEMS).shouldContainExactly(BaseItemKind.SERIES)
		types(LibraryView.EPISODES).shouldContainExactly(BaseItemKind.EPISODE)
		types(LibraryView.COLLECTIONS).shouldContainExactly(BaseItemKind.BOX_SET)
	}

	test("a show is recently watched once, and not when it was never played") {
		val first = UUID.randomUUID()
		val second = UUID.randomUUID()
		fun episode(series: UUID, isPlayed: Boolean = true) = BaseItemDto(
			id = UUID.randomUUID(),
			type = BaseItemKind.EPISODE,
			mediaType = MediaType.VIDEO,
			seriesId = series,
			userData = UserItemDataDto(
				playbackPositionTicks = 0,
				playCount = 0,
				isFavorite = false,
				played = isPlayed,
				lastPlayedDate = if (isPlayed) LocalDateTime.of(2024, 1, 1, 0, 0) else null,
				key = "",
				itemId = UUID.randomUUID(),
			),
		)

		getRecentSeriesIds(listOf(episode(second), episode(first), episode(second), episode(UUID.randomUUID(), false)))
			.shouldContainExactly(second, first)
	}

	test("an unknown view is the library itself") {
		LibraryView.fromName(null) shouldBe LibraryView.ITEMS
		LibraryView.fromName("other") shouldBe LibraryView.ITEMS
		LibraryView.fromName("EPISODES") shouldBe LibraryView.EPISODES
	}
})
