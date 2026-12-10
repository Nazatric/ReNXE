package io.github.kalasyan.recompa.ui.nxe.deck

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.kalasyan.recompa.R
import io.github.kalasyan.recompa.ui.nxe.GameEntry
import io.github.kalasyan.recompa.ui.nxe.NxeColors
import io.github.kalasyan.recompa.ui.nxe.NxeFont
import io.github.kalasyan.recompa.ui.nxe.NxeCoverImage
import io.github.kalasyan.recompa.ui.nxe.NxeFallbackCover
import io.github.kalasyan.recompa.ui.nxe.NxeLayout

/**
 * One deck tile, drawn like the reference `Tile.prefab` but with crisp assets only:
 * face (uncropped cover on a blurred-fill glass card, or a drawn steel panel with a
 * vector glyph) inside a rounded glass bevel → bottom scrim with the single-line
 * shadowed name → gloss sheen → drawn right-edge shade → mirrored floor reflection
 * below, aggressively faded by an alpha mask (0.22 at the tile edge → 0 within the
 * first 28% of the reflection).
 *
 * [k] is the layout scale in dp-per-reference-unit; [scale] (the deck's per-step scale)
 * is baked into every dimension here as `ref × k × scale` — real `width`/`height`
 * bounds, never a graphicsLayer scale — so the touch box equals the rendered pixels
 * 1:1. [alphaValue] fades the outgoing tiles.
 */
@Composable
fun TileFace(
    item: DeckItem,
    k: Float,
    scale: Float,
    x: Float,
    y: Float,
    zIndexValue: Float,
    focused: Boolean,
    alphaValue: Float = 1f,
    modifier: Modifier = Modifier,
) {
    val palette = NxeColors.palette
    val innerK = k * scale
    val faceW = NxeLayout.TILE_W * innerK
    val faceH = NxeLayout.TILE_H * innerK
    val reflH = NxeLayout.REFLECTION * innerK
    val totalH = faceH + reflH
    val faceShape = RoundedCornerShape((8f * innerK).dp)
    Box(
        modifier = modifier
            .offset(x = (x * k).dp, y = (y * k).dp)
            .width(faceW.dp)
            .height(totalH.dp)
            .zIndex(zIndexValue)
            .alpha(alphaValue),
    ) {
        // ------------------------------------------------------------ face
        Box(
            Modifier
                .width(faceW.dp)
                .height(faceH.dp)
                .clip(faceShape),
        ) {
            when (item) {
                is DeckItem.Game -> CoverFace(item.entry, innerK)
                is DeckItem.Folder -> IconFace(
                    icon = item.iconRes ?: R.drawable.ic_store_platform,
                    label = item.label,
                    sub = item.sub,
                    k = innerK,
                )
                is DeckItem.Update -> CoverFace(item.update.entry, innerK)
                is DeckItem.Download -> CoverFace(item.entry, innerK)
                is DeckItem.Setting -> IconFace(item.iconRes, item.label, item.sub, innerK)
                is DeckItem.Empty -> IconFace(
                    icon = R.drawable.ic_empty_library,
                    label = item.label,
                    sub = item.sub,
                    k = innerK,
                )
            }
            // Bottom scrim + name (Title_Bottom of the prefab): one bold line with a
            // soft drop shadow, generous bottom padding — never collides with `sub`.
            if (item.title.isNotBlank()) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.78f),
                            ),
                        )
                        .padding(horizontal = (16f * innerK).dp, vertical = (12f * innerK).dp),
                ) {
                    Text(
                        text = item.title,
                        color = Color.White,
                        fontFamily = NxeFont,
                        fontSize = (30f * innerK).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.85f),
                                offset = Offset(innerK, 2f * innerK),
                                blurRadius = 4f * innerK,
                            ),
                        ),
                    )
                }
            }
            // Top status line (Title_Top pattern) when the tile carries one.
            item.topLine?.let { top ->
                Text(
                    text = top,
                    color = Color.White,
                    fontFamily = NxeFont,
                    fontSize = (24f * innerK).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = (18f * innerK).dp, y = (12f * innerK).dp)
                        .width((faceW - 36f * innerK).dp),
                )
            }
            // Gloss sheen across the top third — covers get the reference's tile gloss.
            if (item !is DeckItem.Empty && item !is DeckItem.Setting && item !is DeckItem.Folder) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((faceH * 0.34f).dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.20f), Color.Transparent),
                            ),
                        ),
                )
            }
            // Live download progress inside the tile.
            val progress = item.progress
            if (progress != null) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .offset(x = (14f * innerK).dp, y = (-14f * innerK).dp)
                        .width((faceW - 28f * innerK).dp)
                        .height((8f * innerK).dp)
                        .background(Color.Black.copy(alpha = 0.55f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(palette.emerald),
                    )
                }
            }
            // Right-edge shade, drawn (crisp at any density — no bitmap strip).
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .width((30f * innerK).dp)
                    .height(faceH.dp)
                    .background(
                        Brush.horizontalGradient(
                            0f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.42f),
                        ),
                    ),
            )
            if (focused) {
                Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.06f)))
            }
            // Glossy glass bevel: a subtle highlight border around the rounded face.
            Box(
                Modifier
                    .matchParentSize()
                    .border((1.5f * innerK).dp, Color.White.copy(alpha = 0.25f), faceShape),
            )
        }

        // ------------------------------------------------------- reflection
        Box(
            Modifier
                .offset(y = faceH.dp)
                .width(faceW.dp)
                .height(reflH.dp)
                .clipToBounds()
                .graphicsLayer { scaleY = -1f }
                .drawWithContent {
                    drawContent()
                    // Alpha mask: 0.22 at the tile's edge → 0 well within 28% of the
                    // reflection's height, so mirrored covers never wash out the deck.
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.22f),
                            1f to Color.White.copy(alpha = 0f),
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        ) {
            when (item) {
                is DeckItem.Game -> CoverFace(item.entry, innerK)
                is DeckItem.Folder -> IconFace(
                    item.iconRes ?: R.drawable.ic_store_platform, item.label, null, innerK,
                )
                is DeckItem.Update -> CoverFace(item.update.entry, innerK)
                is DeckItem.Download -> CoverFace(item.entry, innerK)
                is DeckItem.Setting -> IconFace(item.iconRes, item.label, null, innerK)
                is DeckItem.Empty -> IconFace(
                    R.drawable.ic_empty_library, item.label, null, innerK,
                )
            }
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.92f),
                        ),
                    ),
            )
        }
    }
}

/**
 * The glossy NXE cover card: a subtly blurred/darkened fill of the same art behind a
 * strictly uncropped `ContentScale.Fit` copy, so poster/case proportions (portrait
 * box art like `[PROTOTYPE]`) are never decapitated — the letterbox zones read as a
 * tinted extension of the art instead of black bars. On API 31+ `blur` renders the
 * real gaussian fill; below that the darkened crop stands in.
 */
@Composable
private fun CoverFace(entry: GameEntry, k: Float) {
    val palette = NxeColors.palette
    Box(Modifier.fillMaxSize().background(Color(0xFF12160F))) {
        // Blurred, darkened fill of the same art chain behind a strictly uncropped
        // copy: letterbox zones read as a tinted extension of the art, never black bars.
        NxeCoverImage(
            urls = entry.coverUrls,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur((26f * k).dp),
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f)),
        )
        NxeCoverImage(
            urls = entry.coverUrls,
            contentDescription = entry.port.game,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        ) {
            NxeFallbackCover(
                title = entry.port.game,
                platform = entry.platformName,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Group / settings tile: a drawn NXE glass panel (steel gradient + top sheen + hairline
 * bevel — no bitmap texture) carrying a crisp vector glyph, the label on the bottom
 * scrim (from [TileFace]) and the count/state as a glossy pill badge.
 */
@Composable
private fun IconFace(icon: Int, label: String, sub: String?, k: Float) {
    val palette = NxeColors.palette
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0xFF3A454F), Color(0xFF161B21))),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.16f),
                    0.42f to Color.White.copy(alpha = 0.04f),
                    1f to Color.Transparent,
                ),
            ),
        )
        Image(
            painter = painterResource(icon),
            contentDescription = label,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-30f * k).dp)
                .width((NxeLayout.TILE_W * k * 0.40f).dp)
                .height((NxeLayout.TILE_H * k * 0.46f).dp),
        )
        if (sub != null) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .offset(y = (NxeLayout.TILE_H * k * 0.27f).dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .border(
                        (1.2f * k).dp,
                        palette.emerald.copy(alpha = 0.65f),
                        RoundedCornerShape(50),
                    )
                    .padding(horizontal = (14f * k).dp, vertical = (5f * k).dp),
            ) {
                Text(
                    text = sub,
                    color = Color.White.copy(alpha = 0.95f),
                    fontFamily = NxeFont,
                    fontSize = (20f * k).sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
