package org.jellyfin.androidtv.custom

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.jellyfin.androidtv.custom.home.FeaturedRow
import org.jellyfin.androidtv.custom.home.getFeaturedItems
import org.jellyfin.androidtv.custom.home.getFeaturedMeta
import org.jellyfin.androidtv.custom.home.getNextIndex
import org.jellyfin.androidtv.custom.home.getPreviousIndex
import org.jellyfin.androidtv.custom.nav.getNavLibraries
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.MediaType
import java.util.UUID

private fun item(
	type: BaseItemKind = BaseItemKind.MOVIE,
	backdrops: List<String>? = listOf("tag"),
	collectionType: CollectionType? = null,
) = BaseItemDto(
	id = UUID.randomUUID(),
	type = type,
	mediaType = MediaType.UNKNOWN,
	backdropImageTags = backdrops,
	collectionType = collectionType,
)

class FeaturedTests : FunSpec({
	test("featured items keep the order they were picked in and need artwork") {
		val a = item()
		val b = item()
		val noArtwork = item(backdrops = emptyList())

		getFeaturedItems(listOf(b.id, noArtwork.id, a.id, UUID.randomUUID()), listOf(a, b, noArtwork)) shouldBe listOf(b, a)
	}

	test("the arrows go around at both ends") {
		getPreviousIndex(0, 3) shouldBe 2
		getPreviousIndex(2, 3) shouldBe 1
		getPreviousIndex(0, 0) shouldBe 0
		getNextIndex(0, 3) shouldBe 1
		getNextIndex(2, 3) shouldBe 0
		getNextIndex(0, 0) shouldBe 0
	}

	test("the row stays on the same title when the items change") {
		val (a, b, c) = List(3) { item() }
		val row = FeaturedRow(listOf(a, b, c))
		row.showNext()
		row.current shouldBe b

		row.update(listOf(b, c))
		row.current shouldBe b
		row.update(emptyList())
		row.current shouldBe b
		row.update(listOf(a, c))
		row.current shouldBe a
	}

	test("the info line shows the length of movies only") {
		val length = 112 * 600_000_000L
		getFeaturedMeta(item().copy(productionYear = 2021, runTimeTicks = length, genres = listOf("A", "B", "C", "D"))) shouldBe
			"2021  ·  1h 52m  ·  A, B, C"
		getFeaturedMeta(item(BaseItemKind.SERIES).copy(productionYear = 2021, runTimeTicks = length)) shouldNotContain "52m"
		getFeaturedMeta(item()) shouldBe ""
	}

	test("the top bar has movies first, then television") {
		val shows = item(BaseItemKind.USER_VIEW, collectionType = CollectionType.TVSHOWS)
		val movies = item(BaseItemKind.USER_VIEW, collectionType = CollectionType.MOVIES)
		val music = item(BaseItemKind.USER_VIEW, collectionType = CollectionType.MUSIC)

		getNavLibraries(listOf(shows, music, movies)) shouldBe listOf(movies, shows)
	}
})
