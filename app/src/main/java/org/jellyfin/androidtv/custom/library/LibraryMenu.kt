package org.jellyfin.androidtv.custom.library

import android.view.Gravity
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Button
import android.widget.PopupMenu
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.sdk.model.api.BaseItemDto

/** Adds the button that opens the other views of a library. */
fun addLibraryMenu(container: ViewGroup, library: BaseItemDto, current: LibraryView, navigationRepository: NavigationRepository) {
	val views = getLibraryViews(library.collectionType)
	if (views.isEmpty()) return

	val context = container.context
	val button = LayoutInflater.from(context).inflate(R.layout.custom_library_menu, container, false) as Button
	button.setText(current.getLabel(library.collectionType))
	button.setOnClickListener {
		val popup = PopupMenu(context, button, Gravity.START)
		views.forEachIndexed { index, view ->
			popup.menu.add(0, index, index, view.getLabel(library.collectionType)).isChecked = view == current
		}
		popup.menu.setGroupCheckable(0, true, true)
		popup.setOnMenuItemClickListener { item ->
			val selected = views[item.itemId]
			when {
				selected == current -> Unit
				// The other views are always opened from the library itself
				selected == LibraryView.ITEMS -> navigationRepository.goBack()
				else -> navigationRepository.navigate(getLibraryViewDestination(library, selected), replace = current != LibraryView.ITEMS)
			}
			true
		}
		popup.show()
	}
	container.addView(button)
}
