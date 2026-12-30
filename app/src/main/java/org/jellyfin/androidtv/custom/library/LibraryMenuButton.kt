package org.jellyfin.androidtv.custom.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.ui.base.Icon
import org.jellyfin.androidtv.ui.base.Text
import org.jellyfin.androidtv.ui.base.button.Button
import org.jellyfin.androidtv.ui.base.button.ButtonColors
import org.jellyfin.androidtv.ui.base.popover.Popover
import org.jellyfin.androidtv.ui.base.popover.PopoverMenu
import org.jellyfin.androidtv.ui.base.popover.PopoverMenuCheckboxItem
import org.jellyfin.androidtv.ui.navigation.NavigationRepository
import org.jellyfin.sdk.model.api.BaseItemDto
import org.koin.compose.koinInject

/** The button of the opened library in the top bar. Opens the menu with its other views. */
@Composable
fun LibraryMenuButton(library: BaseItemDto, name: String, colors: ButtonColors) = Box {
	val navigationRepository = koinInject<NavigationRepository>()
	var expanded by remember { mutableStateOf(false) }

	Button(
		onClick = { expanded = true },
		colors = colors,
		contentPadding = PaddingValues(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
	) {
		Text(name)
		Icon(
			imageVector = ImageVector.vectorResource(R.drawable.custom_expand),
			contentDescription = null,
			modifier = Modifier.size(18.dp),
		)
	}

	Popover(
		expanded = expanded,
		onDismissRequest = { expanded = false },
		alignment = Alignment.BottomCenter,
		offset = DpOffset(0.dp, 5.dp),
	) {
		PopoverMenu {
			getLibraryViews(library.collectionType).forEach { view ->
				PopoverMenuCheckboxItem(
					selected = view == LibraryView.HOME,
					onClick = {
						expanded = false
						openLibraryView(navigationRepository, library, LibraryView.HOME, view)
					},
				) {
					Text(stringResource(view.getLabel(library.collectionType)))
				}
			}
		}
	}
}
