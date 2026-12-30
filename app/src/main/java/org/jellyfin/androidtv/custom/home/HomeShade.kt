package org.jellyfin.androidtv.custom.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

private val shade = Brush.horizontalGradient(
	0f to Color.Black.copy(alpha = 0.75f),
	0.35f to Color.Black.copy(alpha = 0.6f),
	0.75f to Color.Transparent,
)

/** Darkens the artwork on the left, so the text on it is easy to read. */
fun Modifier.homeShade() = fillMaxSize().background(shade)
