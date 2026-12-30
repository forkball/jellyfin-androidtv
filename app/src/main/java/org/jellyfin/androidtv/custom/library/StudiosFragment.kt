package org.jellyfin.androidtv.custom.library

import android.os.Bundle
import androidx.leanback.app.VerticalGridSupportFragment
import androidx.leanback.widget.ArrayObjectAdapter
import androidx.leanback.widget.FocusHighlight
import androidx.leanback.widget.OnItemViewClickedListener
import androidx.leanback.widget.VerticalGridPresenter
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.constant.Extras
import org.jellyfin.androidtv.constant.ImageType
import org.jellyfin.androidtv.data.service.BackgroundService
import org.jellyfin.androidtv.ui.itemhandling.BaseItemDtoBaseRowItem
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.androidtv.ui.presentation.CardPresenter
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.extensions.studiosApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.koin.android.ext.android.inject
import timber.log.Timber

private const val COLUMNS = 5
private const val CARD_HEIGHT = 84

/** All studios of a library, or the networks for shows. */
class StudiosFragment : VerticalGridSupportFragment() {
	private val api by inject<ApiClient>()
	private val backgroundService by inject<BackgroundService>()
	private val navigationRepository by inject<NavigationRepository>()

	private val studios = ArrayObjectAdapter(CardPresenter(true, ImageType.THUMB, CARD_HEIGHT, true))

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)

		val library = Json.decodeFromString<BaseItemDto>(requireNotNull(arguments?.getString(Extras.Folder)))
		val label = getString(LibraryView.STUDIOS.getLabel(library.collectionType))

		title = label
		gridPresenter = VerticalGridPresenter(FocusHighlight.ZOOM_FACTOR_SMALL, false).apply {
			numberOfColumns = COLUMNS
			shadowEnabled = false
		}
		adapter = studios
		setOnItemViewClickedListener(OnItemViewClickedListener { _, item, _, _ ->
			val studio = (item as? BaseItemDtoBaseRowItem)?.baseItem ?: return@OnItemViewClickedListener
			navigationRepository.navigate(getStudioDestination(library, studio))
		})

		lifecycleScope.launch {
			try {
				val result = withContext(Dispatchers.IO) {
					api.studiosApi.getStudios(
						parentId = library.id,
						includeItemTypes = setOf(getLibraryItemType(library.collectionType)),
						enableTotalRecordCount = false,
					).content.items.sortedBy { it.name.orEmpty().lowercase() }
				}
				studios.addAll(0, result.map { BaseItemDtoBaseRowItem(it, staticHeight = true) })
				if (result.isEmpty()) title = getString(R.string.lbl_no_items)
			} catch (error: ApiClientException) {
				Timber.w(error, "Unable to load the studios")
				title = getString(R.string.custom_load_failed, label)
			}
		}
	}

	override fun onResume() {
		super.onResume()
		backgroundService.clearBackgrounds()
	}
}
