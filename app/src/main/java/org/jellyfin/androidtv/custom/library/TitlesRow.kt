package org.jellyfin.androidtv.custom.library

import android.content.Context
import androidx.leanback.widget.HeaderItem
import androidx.leanback.widget.ListRow
import androidx.leanback.widget.Presenter
import androidx.leanback.widget.Row
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.ui.itemhandling.BaseItemDtoBaseRowItem
import org.jellyfin.androidtv.ui.itemhandling.BaseRowItem
import org.jellyfin.androidtv.ui.itemhandling.ItemRowAdapter
import org.jellyfin.androidtv.ui.presentation.MutableObjectAdapter
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.model.api.BaseItemDto
import timber.log.Timber
import java.util.UUID

/** A row with a short list of titles. It appears when it gets its first title, and goes away when the last one is gone. */
class TitlesRow(
	private val title: String,
	private val presenter: Presenter,
	private val rows: MutableObjectAdapter<Row>,
	private val loadTitles: suspend () -> List<BaseItemDto>,
) {
	private var row: ListRow? = null
	private var ids = emptyList<UUID>()
	val isShown get() = row != null

	/** Gets the titles, or null when that failed. */
	suspend fun load(): List<BaseItemDto>? = try {
		withContext(Dispatchers.IO) { loadTitles() }
	} catch (error: ApiClientException) {
		Timber.w(error, "Unable to load the row $title")
		null
	}

	/** Shows the titles. A new row is added at [position]. */
	fun show(context: Context, items: List<BaseItemDto>?, position: Int) {
		if (items == null || items.map { it.id } == ids) return
		ids = items.map { it.id }

		val current = row
		if (items.isEmpty()) {
			current?.let(rows::remove)
			row = null
			return
		}

		val rowItems = items.map { BaseItemDtoBaseRowItem(it, staticHeight = true) }
		if (current != null) {
			// Keep the row itself, so the selected row does not change
			(current.adapter as ItemRowAdapter).replaceAll(
				rowItems,
				areItemsTheSame = { old, new -> (old as? BaseRowItem)?.itemId == (new as? BaseRowItem)?.itemId },
			)
		} else {
			val adapter = ItemRowAdapter(context, items, presenter, rows, true)
			rowItems.forEach { adapter.add(it) }
			row = ListRow(HeaderItem(title), adapter).also {
				adapter.setRow(it)
				rows.add(position, it)
			}
		}
	}
}
