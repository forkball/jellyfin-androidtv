package org.jellyfin.androidtv.custom.library

import android.view.View
import androidx.core.view.isNotEmpty
import androidx.core.view.isVisible
import org.jellyfin.androidtv.databinding.HorizontalGridBrowseBinding

/** Shows a message in the middle of a library page without titles, and selects what is most useful there. */
fun showEmptyState(binding: HorizontalGridBrowseBinding, view: LibraryView, isFiltered: Boolean) {
	val hint = view.getEmptyHint().takeIf { !isFiltered }
	binding.emptyIcon.setImageResource(view.getEmptyIcon())
	binding.emptyTitle.setText(view.getEmptyText())
	binding.emptyHint.isVisible = hint != null
	if (hint != null) binding.emptyHint.setText(hint)
	binding.emptyState.isVisible = true
	// The views that others are positioned next to are not gone, so nothing moves
	binding.counter.visibility = View.INVISIBLE

	// Without a filter to turn off there is nothing to do here, so offer the other views of the library
	val hasMenu = binding.libraryMenu.isNotEmpty()
	val showFilters = isFiltered || !hasMenu
	// The menu already has the name of the page
	binding.title.visibility = if (hasMenu) View.INVISIBLE else View.VISIBLE
	binding.toolBar.isVisible = showFilters
	binding.statusText.visibility = if (showFilters) View.VISIBLE else View.INVISIBLE
	if (showFilters) binding.toolBar.requestFocus() else binding.libraryMenu.requestFocus()

	// The clock is placed without its margin when nothing changes after this
	binding.clock.post { binding.clock.requestLayout() }
}

fun hideEmptyState(binding: HorizontalGridBrowseBinding) {
	binding.emptyState.isVisible = false
	binding.counter.isVisible = true
	binding.title.isVisible = true
	binding.toolBar.isVisible = true
	binding.statusText.isVisible = true
}
