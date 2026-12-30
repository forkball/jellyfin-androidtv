package org.jellyfin.androidtv.custom.nav

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import org.jellyfin.androidtv.data.repository.UserViewsRepository
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.CollectionType
import timber.log.Timber
import java.util.UUID

/** The library types in the top bar, in order. */
private val navTypes = listOf(CollectionType.MOVIES, CollectionType.TVSHOWS)

/** Gets the libraries for the top bar: movies first, then television. */
fun getNavLibraries(libraries: Collection<BaseItemDto>) = navTypes.flatMap { type ->
	libraries.filter { it.collectionType == type }
}

/** Whether every library can be opened from the top bar, so Home does not need to list them again. */
fun areAllInNav(libraries: Collection<BaseItemDto>) = libraries.all { it.collectionType in navTypes }

/** Remembers the libraries in the top bar, so they are there right away on the next screen. */
class NavLibrariesRepository(
	private val userViewsRepository: UserViewsRepository,
) {
	private var userId: UUID? = null
	private val _libraries = MutableStateFlow(emptyList<BaseItemDto>())
	val libraries = _libraries.asStateFlow()

	suspend fun refresh(userId: UUID) {
		if (this.userId != userId) {
			this.userId = userId
			_libraries.value = emptyList()
		}

		try {
			val libraries = getNavLibraries(userViewsRepository.views.first())
			if (this.userId == userId) _libraries.value = libraries
		} catch (error: CancellationException) {
			throw error
		} catch (@Suppress("TooGenericExceptionCaught") error: Exception) {
			Timber.w(error, "Unable to load the libraries for the top bar")
		}
	}
}
