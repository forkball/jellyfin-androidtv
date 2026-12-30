package org.jellyfin.androidtv.custom.home

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.auth.repository.UserRepository
import org.jellyfin.androidtv.custom.library.getLibraryItemType
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.ItemSortBy
import timber.log.Timber
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Picks a few random unwatched movies and shows to feature, and keeps them for a while. */
class FeaturedRepository(
	private val api: ApiClient,
	private val userRepository: UserRepository,
) {
	private data class Picks(val userId: UUID?, val ids: List<UUID>, val pickedAt: Instant)

	// One set for Home, and one for each library
	private val picks = ConcurrentHashMap<String, Picks>()

	/** Gets titles from all libraries, or only from [library]. */
	suspend fun getFeatured(library: BaseItemDto? = null): List<BaseItemDto> = withContext(Dispatchers.IO) {
		try {
			val userId = userRepository.currentUser.value?.id
			val key = library?.id?.toString().orEmpty()
			val current = picks[key]?.takeIf { it.userId == userId && it.pickedAt.plus(KEEP_DURATION).isAfter(Instant.now()) }
			// Load the same titles again to notice when one was watched
			val items = current?.let { getFeaturedItems(it.ids, load(it.ids)) }.orEmpty()

			items.ifEmpty {
				pick(library).also { picks[key] = Picks(userId, it.map(BaseItemDto::id), Instant.now()) }
			}
		} catch (error: CancellationException) {
			throw error
		} catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
			// Home works without a featured title
			Timber.w(error, "Unable to load the featured titles")
			emptyList()
		}
	}

	/** Gets what to play for a featured title: the next episode of a show, or the movie itself. */
	suspend fun getIdToPlay(item: BaseItemDto): UUID = withContext(Dispatchers.IO) {
		if (item.type != BaseItemKind.SERIES) return@withContext item.id

		try {
			api.tvShowsApi.getNextUp(seriesId = item.id, limit = 1).content.items.firstOrNull()?.id ?: item.id
		} catch (error: CancellationException) {
			throw error
		} catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
			Timber.w(error, "Unable to find the next episode")
			item.id
		}
	}

	private suspend fun pick(library: BaseItemDto?): List<BaseItemDto> {
		val items = api.itemsApi.getItems(
			recursive = true,
			parentId = library?.id,
			includeItemTypes = if (library != null) setOf(getLibraryItemType(library.collectionType)) else setOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
			filters = setOf(ItemFilter.IS_UNPLAYED),
			imageTypes = setOf(ImageType.BACKDROP),
			sortBy = setOf(ItemSortBy.RANDOM),
			limit = COUNT,
			fields = FIELDS,
			imageTypeLimit = 1,
			enableTotalRecordCount = false,
		).content.items
		return getFeaturedItems(items.map { it.id }, items)
	}

	private suspend fun load(ids: List<UUID>): List<BaseItemDto> {
		if (ids.isEmpty()) return emptyList()
		return api.itemsApi.getItems(
			ids = ids,
			fields = FIELDS,
			imageTypeLimit = 1,
			enableTotalRecordCount = false,
		).content.items
	}

	private companion object {
		const val COUNT = 6
		val KEEP_DURATION: Duration = Duration.ofHours(6)
		val FIELDS = setOf(ItemFields.OVERVIEW, ItemFields.GENRES)
	}
}
