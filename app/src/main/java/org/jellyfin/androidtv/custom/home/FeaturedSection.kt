package org.jellyfin.androidtv.custom.home

import android.annotation.SuppressLint
import androidx.leanback.app.RowsSupportFragment
import androidx.leanback.widget.BaseGridView
import androidx.leanback.widget.Row
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.androidtv.data.service.BackgroundService
import org.jellyfin.androidtv.ui.InteractionTrackerViewModel
import org.jellyfin.androidtv.ui.navigation.Destinations
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.androidtv.ui.presentation.MutableObjectAdapter
import org.jellyfin.androidtv.util.PlaybackHelper
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.BaseItemDto
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

/** The featured title on top of the rows of [fragment], with picks from all libraries or only from [library]. */
class FeaturedSection(
	private val fragment: RowsSupportFragment,
	private val library: BaseItemDto? = null,
) : KoinComponent {
	private val api by inject<ApiClient>()
	private val backgroundService by inject<BackgroundService>()
	private val featuredRepository by inject<FeaturedRepository>()
	private val interactionTracker by inject<InteractionTrackerViewModel>()
	private val navigationRepository by inject<NavigationRepository>()
	private val playbackHelper by inject<PlaybackHelper>()

	private var row: FeaturedRow? = null
	val isShown get() = row != null

	val presenter by lazy {
		FeaturedRowPresenter(
			api = api,
			onPlay = { item ->
				fragment.lifecycleScope.launch {
					val id = featuredRepository.getIdToPlay(item)
					fragment.context?.let { playbackHelper.retrieveAndPlay(id, false, it) }
				}
			},
			onOpen = { item -> navigationRepository.navigate(Destinations.itemDetails(item.id)) },
			onShow = { item -> backgroundService.setBackground(item) },
		)
	}

	private fun isSelected(row: FeaturedRow) = fragment.adapter.get(fragment.selectedPosition) === row

	/** Gets the titles, or nothing when that takes too long. */
	suspend fun load(): List<BaseItemDto> = withTimeoutOrNull(TIMEOUT) { featuredRepository.getFeatured(library) }.orEmpty()

	@Suppress("UNCHECKED_CAST")
	fun show(items: List<BaseItemDto>) {
		if (items.isEmpty()) return
		val newRow = FeaturedRow(items)
		row = newRow
		(fragment.adapter as MutableObjectAdapter<Row>).add(0, newRow)
		backgroundService.setBackground(newRow.current)
	}

	/** Moves on to the next title when the remote was not used for a while. */
	fun startMoving() {
		fragment.lifecycleScope.launch {
			fragment.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
				interactionTracker.userInteractions.collectLatest {
					while (true) {
						delay(DURATION)
						showNext()
					}
				}
			}
		}
	}

	private fun showNext() {
		val row = row ?: return
		// Only when it can be seen, and not behind a dialog or the screensaver
		if (row.items.size < 2 || !isSelected(row)) return
		if (fragment.view?.hasWindowFocus() != true || interactionTracker.visible.value) return

		row.showNext()
		presenter.refresh(row)
		backgroundService.setBackground(row.current)
	}

	suspend fun refresh() {
		val row = row ?: return
		val items = featuredRepository.getFeatured(library)
		val shownId = row.current.id

		row.update(items)
		presenter.refresh(row)
		if (row.current.id != shownId && isSelected(row)) backgroundService.setBackground(row.current)
	}

	/** Keeps the selected row and its title on top, so there are no cut off leftovers of the row before it. */
	// setExtraLayoutSpace is public on BaseGridView but marked for Leanback's own use; it has no public replacement
	@SuppressLint("RestrictedApi")
	fun alignRows() {
		val density = fragment.resources.displayMetrics.density
		fragment.setAlignment((ROW_TITLE_HEIGHT * density).roundToInt())
		fragment.verticalGridView?.windowAlignment = BaseGridView.WINDOW_ALIGN_LOW_EDGE
		// Prepare the row below the screen before it scrolls into view
		fragment.verticalGridView?.setExtraLayoutSpace((ROW_HEIGHT * density).roundToInt())
	}

	private companion object {
		// The page should not wait long for the featured titles
		val TIMEOUT = 4.seconds

		// How long a featured title stays when the remote is not used
		val DURATION = 10.seconds

		// The part of the title in dp that does not fit in the space above the cards
		const val ROW_TITLE_HEIGHT = 24

		// About the height of a row of posters in dp
		const val ROW_HEIGHT = 240
	}
}
