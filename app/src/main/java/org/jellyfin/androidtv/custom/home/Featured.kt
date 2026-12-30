package org.jellyfin.androidtv.custom.home

import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import java.util.Locale
import java.util.UUID

private const val TICKS_PER_MINUTE = 600_000_000L
private const val MINUTES_PER_HOUR = 60
private const val MAX_GENRES = 3

/** Puts items in the order they were picked and drops the ones that cannot be featured (any more). */
fun getFeaturedItems(ids: List<UUID>, items: Collection<BaseItemDto>): List<BaseItemDto> = ids
	.mapNotNull { id -> items.find { it.id == id } }
	.filter { !it.backdropImageTags.isNullOrEmpty() && it.userData?.played != true }

/** Gets the position after [index], going back to the start at the end. */
fun getNextIndex(index: Int, count: Int) = if (count > 0) (index + 1) % count else 0

/** Gets the position before [index], going to the end at the start. */
fun getPreviousIndex(index: Int, count: Int) = if (count > 0) (index - 1 + count) % count else 0

private fun formatRunTime(ticks: Long): String {
	val minutes = ticks / TICKS_PER_MINUTE
	val hours = minutes / MINUTES_PER_HOUR
	return if (hours > 0) "${hours}h ${minutes % MINUTES_PER_HOUR}m" else "${minutes}m"
}

/** Gets the line with the year, length, age rating, score and genres. */
fun getFeaturedMeta(item: BaseItemDto): String = listOfNotNull(
	item.productionYear?.toString(),
	item.runTimeTicks?.takeIf { item.type == BaseItemKind.MOVIE && it >= TICKS_PER_MINUTE }?.let(::formatRunTime),
	item.officialRating?.takeIf { it.isNotBlank() },
	item.communityRating?.let { String.format(Locale.getDefault(), "★ %.1f", it) },
	item.genres?.take(MAX_GENRES)?.takeIf { it.isNotEmpty() }?.joinToString(),
).joinToString("  ·  ")
