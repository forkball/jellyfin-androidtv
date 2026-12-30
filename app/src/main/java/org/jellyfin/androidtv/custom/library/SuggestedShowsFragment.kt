package org.jellyfin.androidtv.custom.library

import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.constant.ChangeTriggerType
import org.jellyfin.androidtv.ui.browsing.BrowseRowDef
import org.jellyfin.androidtv.ui.browsing.BrowsingUtils
import org.jellyfin.androidtv.ui.browsing.EnhancedBrowseFragment
import org.jellyfin.androidtv.ui.browsing.RowLoader
import org.jellyfin.sdk.model.api.BaseItemKind

/** The suggestions for shows, with the same rows as our web app. */
class SuggestedShowsFragment : EnhancedBrowseFragment() {
	init {
		showViews = false
	}

	override fun setupQueries(rowLoader: RowLoader) {
		val library = mFolder.id
		val afterPlayback = arrayOf(ChangeTriggerType.TvPlayback)

		mRows.add(BrowseRowDef(getString(R.string.lbl_continue_watching), BrowsingUtils.createResumeItemsRequest(library, BaseItemKind.EPISODE), 0, afterPlayback))
		mRows.add(BrowseRowDef(getString(R.string.lbl_latest), BrowsingUtils.createLatestMediaRequest(library, BaseItemKind.EPISODE, true), arrayOf(ChangeTriggerType.LibraryUpdated)))
		mRows.add(BrowseRowDef(getString(R.string.lbl_next_up), BrowsingUtils.createGetNextUpRequest(library), afterPlayback))

		rowLoader.loadRows(mRows)
	}
}
