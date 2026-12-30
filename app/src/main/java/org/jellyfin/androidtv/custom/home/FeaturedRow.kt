package org.jellyfin.androidtv.custom.home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.leanback.widget.Row
import androidx.leanback.widget.RowPresenter
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.AsyncImageView
import org.jellyfin.androidtv.util.apiclient.getUrl
import org.jellyfin.androidtv.util.apiclient.itemImages
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.ImageType
import java.util.UUID

/** The row on top of Home that shows one title at a time. Never has an empty list of [items]. */
class FeaturedRow(items: List<BaseItemDto>) : Row() {
	var items = items
		private set
	private var index = 0
	val current get() = items[index]

	fun showNext() {
		index = getNextIndex(index, items.size)
	}

	fun showPrevious() {
		index = getPreviousIndex(index, items.size)
	}

	/** Replaces the items and stays on the same title when it is still there. */
	fun update(newItems: List<BaseItemDto>) {
		if (newItems.isEmpty()) return
		val id = current.id
		items = newItems
		index = newItems.indexOfFirst { it.id == id }.coerceAtLeast(0)
	}
}

/** Uses plain views, because the focus handling of the rows does not work well with Compose. */
class FeaturedRowPresenter(
	private val api: ApiClient,
	private val onPlay: (BaseItemDto) -> Unit,
	private val onOpen: (BaseItemDto) -> Unit,
	private val onShow: (BaseItemDto) -> Unit,
) : RowPresenter() {
	private var boundViewHolder: FeaturedViewHolder? = null

	init {
		headerPresenter = null
		selectEffectEnabled = false
	}

	private inner class FeaturedViewHolder(view: View) : ViewHolder(view) {
		private val logo = view.findViewById<AsyncImageView>(R.id.featured_logo)
		private val title = view.findViewById<TextView>(R.id.featured_title)
		private val meta = view.findViewById<TextView>(R.id.featured_meta)
		private val overview = view.findViewById<TextView>(R.id.featured_overview)
		private val play = view.findViewById<TextView>(R.id.featured_play)
		private val previous = view.findViewById<View>(R.id.featured_previous)
		private val next = view.findViewById<View>(R.id.featured_next)
		private var row: FeaturedRow? = null
		private var shownId: UUID? = null

		init {
			play.setOnClickListener { row?.let { onPlay(it.current) } }
			view.findViewById<View>(R.id.featured_open).setOnClickListener { row?.let { onOpen(it.current) } }
			previous.setOnClickListener { change(FeaturedRow::showPrevious) }
			next.setOnClickListener { change(FeaturedRow::showNext) }
		}

		private fun change(action: FeaturedRow.() -> Unit) {
			val row = row ?: return
			row.action()
			show(row)
			onShow(row.current)
		}

		fun show(newRow: FeaturedRow) {
			row = newRow
			val item = newRow.current
			val logoImage = item.itemImages[ImageType.LOGO]

			title.text = item.name
			title.isVisible = logoImage == null
			logo.isVisible = logoImage != null
			logo.contentDescription = item.name
			if (item.id != shownId) {
				shownId = item.id
				logo.setImageDrawable(null)
				if (logoImage != null) logo.load(url = logoImage.getUrl(api, maxWidth = LOGO_WIDTH))
			}

			meta.text = getFeaturedMeta(item)
			overview.text = item.overview
			overview.isVisible = !item.overview.isNullOrBlank()

			val isInProgress = (item.userData?.playbackPositionTicks ?: 0) > 0
			play.setText(if (isInProgress) R.string.custom_resume else R.string.lbl_play)
			previous.isVisible = newRow.items.size > 1
			next.isVisible = newRow.items.size > 1
		}
	}

	/** Shows the changes made to [row]. */
	fun refresh(row: FeaturedRow) {
		boundViewHolder?.show(row)
	}

	override fun createRowViewHolder(parent: ViewGroup): ViewHolder =
		FeaturedViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.custom_featured_row, parent, false))

	override fun onBindRowViewHolder(viewHolder: ViewHolder, item: Any) {
		super.onBindRowViewHolder(viewHolder, item)
		if (viewHolder !is FeaturedViewHolder || item !is FeaturedRow) return
		boundViewHolder = viewHolder
		viewHolder.show(item)
	}

	override fun onUnbindRowViewHolder(viewHolder: ViewHolder) {
		if (boundViewHolder === viewHolder) boundViewHolder = null
		super.onUnbindRowViewHolder(viewHolder)
	}

	private companion object {
		const val LOGO_WIDTH = 640
	}
}
