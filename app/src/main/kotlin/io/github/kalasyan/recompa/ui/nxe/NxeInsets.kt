package io.github.kalasyan.recompa.ui.nxe

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Cutout + edge-inset padding for **foreground overlays only** — channel labels,
 * headers, the pager, action legends, the Guide orb, dialogs and modal content.
 *
 * The dashboard's backgrounds (sky, floor, stage, Details backdrop) must bleed
 * edge-to-edge behind the punch-hole camera with zero padding, so the root layout
 * never applies insets; this modifier is what keeps text and touch targets out of
 * the camera hole and off the transient navigation bar while everything else
 * paints full-bleed underneath.
 *
 * Composable because `WindowInsets.displayCutout` / `safeDrawing` are read from
 * the composition (their getters are `@Composable`).
 */
@Composable
fun Modifier.nxeCutoutPadding(): Modifier = windowInsetsPadding(
    WindowInsets.displayCutout.union(
        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
    ),
)
