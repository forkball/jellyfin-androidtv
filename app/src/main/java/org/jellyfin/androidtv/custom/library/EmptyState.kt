package org.jellyfin.androidtv.custom.library

import android.view.View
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
	binding.counter.isVisible = false

	// Without a filter to turn off there is nothing to do here, so offer the other views of the library
	val hasMenu = binding.libraryMenu.childCount > 0
	val showFilters = isFiltered || !hasMenu
	binding.toolBar.isVisible = showFilters
	// Not gone, because the grid is positioned above it
	binding.statusText.visibility = if (showFilters) View.VISIBLE else View.INVISIBLE
	if (showFilters) binding.toolBar.requestFocus() else binding.libraryMenu.requestFocus()
}

fun hideEmptyState(binding: HorizontalGridBrowseBinding) {
	binding.emptyState.isVisible = false
	binding.counter.isVisible = true
	binding.toolBar.isVisible = true
	binding.statusText.isVisible = true
}
