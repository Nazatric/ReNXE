package io.github.recompa.nxe.ui.nxe.deck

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.recompa.nxe.R
import io.github.recompa.nxe.ui.nxe.GameEntry
import io.github.recompa.nxe.ui.nxe.NxeColors
import io.github.recompa.nxe.ui.nxe.NxeFont
import io.github.recompa.nxe.ui.nxe.NxeCoverImage
import io.github.recompa.nxe.ui.nxe.NxeFallbackCover
import io.github.recompa.nxe.ui.nxe.NxeLayout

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
    // Game/Update/Download tiles are authentic case-proportioned portrait cards
    // (2:3, SteamGridDB/box-art ratio); system and platform/category tiles keep the
    // wide NXE4:3 slot. Portrait faces are centred inside the landscape slot.
    val portrait = item is DeckItem.Game || item is DeckItem.Update ||
        item is DeckItem.Download
    val faceRefW = if (portrait) NxeLayout.TILE_H * (2f / 3f) else NxeLayout.TILE_W
    val slotDx = (NxeLayout.TILE_W - faceRefW) / 2f
    val faceW = faceRefW * innerK
    val faceH = NxeLayout.TILE_H * innerK
    val reflH = NxeLayout.REFLECTION * innerK
    val totalH = faceH + reflH
    val faceShape = RoundedCornerShape((8f * innerK).dp)
    Box(
        modifier = modifier
            .offset(x = ((x + slotDx * scale) * k).dp, y = (y * k).dp)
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
                is DeckItem.Folder -> if (item.iconRes != null) {
                    IconFace(icon = item.iconRes, label = item.label, k = innerK)
                } else {
                    LabelFace(label = item.label, k = innerK)
                }
                is DeckItem.Update -> CoverFace(item.update.entry, innerK)
                is DeckItem.Download -> CoverFace(item.entry, innerK)
                is DeckItem.Setting -> IconFace(item.iconRes, item.label, innerK)
                is DeckItem.Empty -> IconFace(
                    icon = R.drawable.nxe_fallback_disc,
                    label = item.label,
                    k = innerK,
                )
            }
            // Bottom footer strip (Title_Bottom of the prefab): a soft0->72% scrim
            // strictly behind ONE title line with the live status right-aligned next
            // to it. Rear stacked tiles show no text at all — never clipped half-words.
            // Status lives only on variant tiles that carry one (Folder/Setting).
            val statusSub = when (item) {
                is DeckItem.Folder -> item.sub
                is DeckItem.Setting -> item.sub
                else -> null
            }
            if (item.title.isNotBlank() && focused) {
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
                        .padding(horizontal = (14f * innerK).dp, vertical = (10f * innerK).dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.title,
                            color = Color.White,
                            fontFamily = NxeFont,
                            fontSize = (26f * innerK).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.85f),
                                    offset = Offset(innerK, 2f * innerK),
                                    blurRadius = 4f * innerK,
                                ),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        statusSub?.let { sub ->
                            Text(
                                text = sub,
                                color = Color(0xFF8CE000),
                                fontFamily = FontFamily.SansSerif,
                                fontSize = (15f * innerK).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = (8f * innerK).dp),
                            )
                        }
                    }
                }
            }
            // Top status line only on the focused hero (same rear-clutter rule).
            if (focused) item.topLine?.let { top ->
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
                is DeckItem.Folder -> if (item.iconRes != null) {
                    IconFace(item.iconRes, item.label, innerK)
                } else {
                    LabelFace(item.label, innerK)
                }
                is DeckItem.Update -> CoverFace(item.update.entry, innerK)
                is DeckItem.Download -> CoverFace(item.entry, innerK)
                is DeckItem.Setting -> IconFace(item.iconRes, item.label, innerK)
                is DeckItem.Empty -> IconFace(
                    R.drawable.nxe_fallback_disc, item.label, innerK,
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
 * Game cover face: the tile IS an authentic case-proportioned2:3 portrait card, so
 * the art fills it edge-to-edge (Crop, top-center — faces are never chopped) with
 * zero side bars and zero black strips. The real NXE glass trim (benderthemes
 * slot-glass) lies over the art, and a soft0->72% scrim runs only behind the title.
 * The green disc fallback shows solely while art loads or has failed — never under
 * a loaded cover — and carries no text (the footer strip owns the title).
 */
@Composable
private fun CoverFace(entry: GameEntry, k: Float) {
    Box(Modifier.fillMaxSize().background(Color(0xFF12160F))) {
        NxeCoverImage(
            urls = entry.coverUrls,
            contentDescription = entry.port.game,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize(),
        ) {
            NxeFallbackCover(modifier = Modifier.fillMaxSize())
        }
        Image(
            painter = painterResource(R.drawable.nxe_slot_glass),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.35f),
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        // Title overlay only: bottom 24% of the card, never an
                        // opaque black footer block across the lower fifth.
                        0.76f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.78f),
                    ),
                ),
        )
    }
}

/**
 * Group / settings tile: a drawn NXE glass panel (steel gradient + top sheen + hairline
 * bevel — no bitmap texture) carrying a crisp vector glyph, the label on the bottom
 * scrim (from [TileFace]) and the count/state as a glossy pill badge.
 */
@Composable
private fun IconFace(icon: Int, label: String, k: Float) {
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
}
}


/** Genre row: the same steel glass panel without a glyph — label-forward, never a
 *  repeated price-tag icon (the Platforms | Genres toggle's rows). */
@Composable
private fun LabelFace(label: String, k: Float) {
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
        Text(
            text = label,
            color = Color.White,
            fontFamily = NxeFont,
            fontSize = (34f * k).sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = (26f * k).dp)
                .offset(y = (-24f * k).dp),
        )
    }
}
