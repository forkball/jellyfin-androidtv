package org.jellyfin.androidtv.custom.library

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import androidx.leanback.app.RowsSupportFragment
import androidx.leanback.widget.ClassPresenterSelector
import androidx.leanback.widget.HeaderItem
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
import org.jellyfin.androidtv.custom.home.FeaturedRow
import org.jellyfin.androidtv.custom.home.FeaturedSection
import org.jellyfin.androidtv.data.model.DataRefreshService
import org.jellyfin.androidtv.data.repository.CustomMessageRepository
import org.jellyfin.androidtv.data.service.BackgroundService
import org.jellyfin.androidtv.ui.browsing.BrowseRowDef
import org.jellyfin.androidtv.ui.home.HomeFragmentBrowseRowDefRow
import org.jellyfin.androidtv.ui.itemhandling.BaseItemDtoBaseRowItem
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
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

/** The rows of [LibraryHomeFragment]. */
class LibraryRowsFragment : RowsSupportFragment(), View.OnKeyListener {
	private val api by inject<ApiClient>()
	private val backgroundService by inject<BackgroundService>()
	private val customMessageRepository by inject<CustomMessageRepository>()
	private val dataRefreshService by inject<DataRefreshService>()
	private val itemLauncher by inject<ItemLauncher>()
	private val keyProcessor by inject<KeyProcessor>()

	private val library by lazy { Json.decodeFromString<BaseItemDto>(requireNotNull(arguments?.getString(Extras.Folder))) }
	private val featured by lazy { FeaturedSection(this, library) }

	private val cardPresenter = CardPresenter()
	@Suppress("UNCHECKED_CAST")
	private val rowsAdapter get() = adapter as MutableObjectAdapter<Row>
	private var recentRow: ListRow? = null
	private var recentIds = emptyList<UUID>()

	private var currentItem: BaseRowItem? = null
	private var currentRow: ListRow? = null
	private var justLoaded = true

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)

		adapter = MutableObjectAdapter<Row>(
			ClassPresenterSelector()
				.addClassPresenter(ListRow::class.java, PositionableListRowPresenter())
				.addClassPresenter(FeaturedRow::class.java, featured.presenter)
		)

		lifecycleScope.launch {
			val featuredItems = async { featured.load() }
			val recentItems = async { loadRecent() }
			val genres = async { loadGenres() }

			featured.show(featuredItems.await())
			showRecent(recentItems.await().orEmpty())
			addRow(getString(R.string.custom_watchlist), createWatchlistRequest(library), ChangeTriggerType.MoviePlayback, ChangeTriggerType.TvPlayback)
			addRow(getString(R.string.lbl_latest), createRecentlyAddedRequest(library), ChangeTriggerType.LibraryUpdated)
			for (genre in genres.await()) addRow(genre.name.orEmpty(), createGenreRequest(library, genre))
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

	private suspend fun loadRecent(): List<BaseItemDto>? = try {
		withContext(Dispatchers.IO) { loadRecentlyWatched(api, library) }
	} catch (error: ApiClientException) {
		Timber.w(error, "Unable to load the recently watched titles")
		null
	}

	private fun showRecent(items: List<BaseItemDto>) {
		if (items.map { it.id } == recentIds) return
		recentIds = items.map { it.id }

		// Keep the row itself when there is one, so the selected row does not change
		val rowItems = items.map { BaseItemDtoBaseRowItem(it, staticHeight = true) }
		val row = recentRow
		if (row != null) {
			(row.adapter as ItemRowAdapter).replaceAll(rowItems, areItemsTheSame = { old, new -> (old as? BaseRowItem)?.itemId == (new as? BaseRowItem)?.itemId })
		} else if (items.isNotEmpty()) {
			val rowAdapter = ItemRowAdapter(requireContext(), items, cardPresenter, rowsAdapter, true)
			rowItems.forEach { rowAdapter.add(it) }
			recentRow = ListRow(HeaderItem(getString(R.string.custom_recently_watched)), rowAdapter).also {
				rowAdapter.setRow(it)
				rowsAdapter.add(if (featured.isShown) 1 else 0, it)
			}
		}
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
			loadRecent()?.let(::showRecent)
			for (index in 0 until rowsAdapter.size()) {
				((rowsAdapter.get(index) as? ListRow)?.adapter as? ItemRowAdapter)?.takeIf { it !== recentRow?.adapter }?.ReRetrieveIfNeeded()
			}
		}
	}

	private fun refreshCurrentItem() {
		val rowAdapter = currentRow?.adapter as? ItemRowAdapter ?: return
		val item = currentItem ?: return
		rowAdapter.refreshItem(api, this, item)
	}

	private companion object {
		const val ROW_SIZE = 30
		val REFRESH_DELAY = 1.5.seconds
	}
}
