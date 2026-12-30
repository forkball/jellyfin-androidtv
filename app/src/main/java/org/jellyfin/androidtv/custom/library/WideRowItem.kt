package org.jellyfin.androidtv.custom.library

import org.jellyfin.androidtv.constant.ImageType
import org.jellyfin.androidtv.ui.itemhandling.BaseItemDtoBaseRowItem
import org.jellyfin.androidtv.util.apiclient.itemBackdropImages
import org.jellyfin.androidtv.util.apiclient.itemImages
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType as ServerImageType

/** A title for a wide card. A movie without a wide image uses its background, because a poster would be cut off. */
class WideRowItem(item: BaseItemDto) : BaseItemDtoBaseRowItem(item, staticHeight = true) {
	override fun getImage(imageType: ImageType) = baseItem
		?.takeIf { it.type == BaseItemKind.MOVIE }
		?.let { it.itemImages[ServerImageType.THUMB] ?: it.itemBackdropImages.firstOrNull() }
		?: super.getImage(imageType)
}
