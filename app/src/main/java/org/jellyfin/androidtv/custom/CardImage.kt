package org.jellyfin.androidtv.custom

import org.jellyfin.androidtv.util.apiclient.JellyfinImage
import org.jellyfin.androidtv.util.apiclient.JellyfinImageSource
import org.jellyfin.androidtv.util.apiclient.getUrl
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.imageApi
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Image widths to request, in pixels. The server resizes an image the first time each size is requested, which is slow,
 * so all cards share a few sizes. These are the same sizes as in our web app, so an image prepared for one is ready for both.
 */
private val IMAGE_WIDTHS = intArrayOf(160, 240, 320, 480, 640, 960)
private const val IMAGE_QUALITY = 96

/** WebP images are smaller than JPEG. The server only sends them to apps that ask for them. */
const val IMAGE_ACCEPT_HEADER = "image/webp,image/*,*/*;q=0.8"

/** The width of a full screen background. Our server prepares this one too. */
private const val BACKDROP_WIDTH = 1920

/** Gets the url of a full screen background, which is often much larger than the screen when it is not resized. */
fun JellyfinImage.getBackdropUrl(api: ApiClient): String = api.imageApi.getItemImageUrl(
	itemId = item,
	imageType = type,
	tag = tag,
	imageIndex = index,
	fillWidth = BACKDROP_WIDTH,
	quality = IMAGE_QUALITY,
)

data class CardImageSize(val width: Int, val height: Int)

/** Gets the size to request for a card of [cardWidth] pixels wide, rounded up to a shared width. */
fun getCardImageSize(cardWidth: Int, aspectRatio: Float): CardImageSize {
	val width = IMAGE_WIDTHS.firstOrNull { it >= cardWidth } ?: cardWidth
	return CardImageSize(width, max(1, (width / aspectRatio).roundToInt()))
}

/** Gets the url of an image for a card. The image keeps its own shape when that is known, otherwise it gets the shape of the card. */
fun JellyfinImage.getCardUrl(api: ApiClient, cardWidth: Int, cardAspectRatio: Float): String {
	if (source == JellyfinImageSource.USER) return getUrl(api)

	val size = getCardImageSize(cardWidth, aspectRatio?.takeIf { it > 0f } ?: cardAspectRatio)
	return api.imageApi.getItemImageUrl(
		itemId = item,
		imageType = type,
		tag = tag,
		imageIndex = index,
		fillWidth = size.width,
		fillHeight = size.height,
		quality = IMAGE_QUALITY,
	)
}
