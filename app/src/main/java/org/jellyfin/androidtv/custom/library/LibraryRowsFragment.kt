package org.jellyfin.androidtv.custom.library

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import androidx.leanback.app.RowsSupportFragment
import androidx.leanback.widget.ClassPresenterSelector
import androidx.leanback.widget.ListRow
import androidx.leanback.widget.OnItemViewClickedListener
import androidx.leanback.widget.OnItemViewSelectedListener
import androidx.leanback.widget.Row
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.constant.ChangeTriggerType
import org.jellyfin.androidtv.constant.CustomMessage
import org.jellyfin.androidtv.constant.Extras
import org.jellyfin.androidtv.constant.ImageType
import org.jellyfin.androidtv.constant.QueryType
import org.jellyfin.androidtv.custom.home.FeaturedRow
import org.jellyfin.androidtv.custom.home.FeaturedSection
import org.jellyfin.androidtv.data.model.DataRefreshService
import org.jellyfin.androidtv.data.repository.CustomMessageRepository
import org.jellyfin.androidtv.data.service.BackgroundService
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.ui.browsing.BrowseRowDef
import org.jellyfin.androidtv.ui.home.HomeFragmentBrowseRowDefRow
import org.jellyfin.androidtv.ui.itemhandling.BaseRowItem
import org.jellyfin.androidtv.ui.itemhandling.ItemLauncher
import org.jellyfin.androidtv.ui.itemhandling.ItemRowAdapter
import org.jellyfin.androidtv.ui.itemhandling.refreshItem
import org.jellyfin.androidtv.ui.presentation.CardPresenter
import org.jellyfin.androidtv.ui.presentation.MutableObjectAdapter
import org.jellyfin.androidtv.ui.presentation.PositionableListRowPresenter
import org.jellyfin.androidtv.util.KeyProcessor
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.extensions.genresApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.koin.android.ext.android.inject
import timber.log.Timber
import java.time.LocalDateTime
import kotlin.time.Duration.Companion.seconds

/** The rows of [LibraryHomeFragment]. */
class LibraryRowsFragment : RowsSupportFragment(), View.OnKeyListener {
	private val api by inject<ApiClient>()
	private val backgroundService by inject<BackgroundService>()
	private val customMessageRepository by inject<CustomMessageRepository>()
	private val dataRefreshService by inject<DataRefreshService>()
	private val itemLauncher by inject<ItemLauncher>()
	private val keyProcessor by inject<KeyProcessor>()
	private val userPreferences by inject<UserPreferences>()

	private val library by lazy { Json.decodeFromString<BaseItemDto>(requireNotNull(arguments?.getString(Extras.Folder))) }
	private val featured by lazy { FeaturedSection(this, library) }

	private val cardPresenter = CardPresenter()
	// Low enough to show the progress bars before scrolling down
	private val wideCardPresenter = CardPresenter(true, ImageType.THUMB, WIDE_CARD_HEIGHT)
	@Suppress("UNCHECKED_CAST")
	private val rowsAdapter get() = adapter as MutableObjectAdapter<Row>
	private val continueWatching by lazy {
		TitlesRow(getString(R.string.lbl_continue_watching), wideCardPresenter, rowsAdapter, ::WideRowItem) {
			// The same limit as the next up row on Home
			val maxDays = userPreferences[UserPreferences.homeNextUpMaxDays].takeIf { it > 0 }
			loadContinueWatching(api, library, maxDays?.let { LocalDateTime.now().minusDays(it.toLong()) })
		}
	}
	private val watchlist by lazy { TitlesRow(getString(R.string.custom_watchlist), cardPresenter, rowsAdapter) { loadWatchlist(api, library) } }

	private var currentItem: BaseRowItem? = null
	private var currentRow: ListRow? = null
	private var justLoaded = true
	private val waitingGenres = ArrayDeque<BaseItemDto>()

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)

		adapter = MutableObjectAdapter<Row>(
			ClassPresenterSelector()
				.addClassPresenter(ListRow::class.java, PositionableListRowPresenter())
				.addClassPresenter(FeaturedRow::class.java, featured.presenter)
		)

		lifecycleScope.launch {
			val featuredItems = async { featured.load() }
			val continueItems = async { continueWatching.load() }
			val watchlistItems = async { watchlist.load() }

			featured.show(featuredItems.await())
			showTitles(continueItems.await(), watchlistItems.await())
			addRow(getString(R.string.lbl_latest), createRecentlyAddedRequest(library), ChangeTriggerType.LibraryUpdated)
			waitingGenres.addAll(loadGenres())
			// The selected position of the list is not right yet while rows are added above it
			addGenreRows(currentRow?.let(rowsAdapter::indexOf) ?: 0)
		}
		featured.startMoving()

		onItemViewClickedListener = OnItemViewClickedListener { _, item, _, row ->
			if (item !is BaseRowItem || row !is ListRow) return@OnItemViewClickedListener
			@Suppress("UNCHECKED_CAST")
			itemLauncher.launch(item, row.adapter as MutableObjectAdapter<Any>, requireContext())
		}
		onItemViewSelectedListener = OnItemViewSelectedListener { _, item, _, row -> onSelected(item, row) }

		customMessageRepository.message
			.flowWithLifecycle(lifecycle, Lifecycle.State.RESUMED)
			.onEach { message -> if (message == CustomMessage.RefreshCurrentItem) refreshCurrentItem() }
			.launchIn(lifecycleScope)
	}

	private fun addRow(title: String, request: GetItemsRequest, vararg reloadAfter: ChangeTriggerType) {
		HomeFragmentBrowseRowDefRow(BrowseRowDef(title, request, ROW_SIZE, false, true, arrayOf(*reloadAfter)))
			.addToRowsAdapter(requireContext(), cardPresenter, rowsAdapter)
	}

	/** Adds the rows of genres shortly before they scroll into view, because each of them loads its own titles. */
	private fun addGenreRows(position: Int) {
		while (waitingGenres.isNotEmpty() && rowsAdapter.size() - position.coerceAtLeast(0) <= ROWS_AHEAD) {
			val genre = waitingGenres.removeFirst()
			Timber.i("Adding the row of a genre, ${waitingGenres.size} left")
			addRow(genre.name.orEmpty(), createGenreRequest(library, genre))
		}
	}

	private fun showTitles(continueItems: List<BaseItemDto>?, watchlistItems: List<BaseItemDto>?) {
		var position = if (featured.isShown) 1 else 0
		continueWatching.show(requireContext(), continueItems, position)
		if (continueWatching.isShown) position++
		watchlist.show(requireContext(), watchlistItems, position)
	}

	private suspend fun loadGenres(): List<BaseItemDto> = try {
		withContext(Dispatchers.IO) {
			api.genresApi.getGenres(
				parentId = library.id,
				includeItemTypes = setOf(getLibraryItemType(library.collectionType)),
				sortBy = setOf(ItemSortBy.SORT_NAME),
			).content.items
		}
	} catch (error: ApiClientException) {
		Timber.w(error, "Unable to load the genres")
		emptyList()
	}

	private fun onSelected(item: Any?, row: Row?) {
		if (row is FeaturedRow) {
			currentItem = null
			currentRow = null
			backgroundService.setBackground(row.current)
		} else if (item is BaseRowItem && row is ListRow) {
			currentItem = item
			currentRow = row

			val rowAdapter = row.adapter as? ItemRowAdapter
			rowAdapter?.loadMoreItemsIfNeeded(rowAdapter.indexOf(item))
			backgroundService.setBackground(item.baseItem)
		}
		// Rows report that nothing is selected while they are loading. Keep the background then

		// Not right away, because the list can not change while it is selecting a row
		if (row != null) view?.post { addGenreRows(rowsAdapter.indexOf(row)) }
	}

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)
		featured.alignRows()
	}

	override fun onKey(v: View?, keyCode: Int, event: KeyEvent?): Boolean {
		if (event?.action != KeyEvent.ACTION_UP) return false
		return keyProcessor.handleKey(keyCode, currentItem, activity)
	}

	override fun onResume() {
		super.onResume()

		// React to deletion
		val item = currentItem
		if (item?.itemId != null && item.itemId == dataRefreshService.lastDeletedItemId) {
			(currentRow?.adapter as? ItemRowAdapter)?.remove(item)
			currentItem = null
			dataRefreshService.lastDeletedItemId = null
		}

		if (justLoaded) {
			justLoaded = false
			return
		}

		refreshCurrentItem()
		lifecycleScope.launch {
			// Give the server a moment to save what was just watched
			delay(REFRESH_DELAY)
			featured.refresh()
			showTitles(continueWatching.load(), watchlist.load())
			for (index in 0 until rowsAdapter.size()) {
				((rowsAdapter.get(index) as? ListRow)?.adapter as? ItemRowAdapter)?.takeIf { it.queryType == QueryType.Items }?.ReRetrieveIfNeeded()
			}
		}
	}

	private fun refreshCurrentItem() {
		val rowAdapter = currentRow?.adapter as? ItemRowAdapter ?: return
		val item = currentItem ?: return
		rowAdapter.refreshItem(api, this, item)
	}

	private companion object {
		// More titles are loaded when moving through a row
		const val ROW_SIZE = 15
		const val ROWS_AHEAD = 3
		const val WIDE_CARD_HEIGHT = 100
		val REFRESH_DELAY = 1.5.seconds
	}
}
