package io.github.kalasyan.recompa.ui.nxe.deck

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import io.github.kalasyan.recompa.R
import io.github.kalasyan.recompa.ui.nxe.GameEntry
import io.github.kalasyan.recompa.ui.nxe.NxeColors
import io.github.kalasyan.recompa.ui.nxe.NxeFont
import io.github.kalasyan.recompa.ui.nxe.NxeLayout

/**
 * One deck tile, drawn like the reference `Tile.prefab`: face (cover, or the glossy
 * `nxe_tile_face` with a centred icon) → bottom scrim with the name → gloss sheen →
 * `nxe_tile_shadow` right edge → mirrored floor reflection below with a fade, all
 * scaled about the face centre by the deck's per-step scale.
 *
 * [k] is the layout scale in dp-per-reference-unit; every dimension here is `ref × k`.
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
    modifier: Modifier = Modifier,
) {
    val palette = NxeColors.palette
    val faceW = NxeLayout.TILE_W * k
    val faceH = NxeLayout.TILE_H * k
    val reflH = NxeLayout.REFLECTION * k
    val totalH = faceH + reflH
    Box(
        modifier = modifier
            .offset(x = (x * k).dp, y = (y * k).dp)
            .width(faceW.dp)
            .height(totalH.dp)
            .zIndex(zIndexValue)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                // Scale about the face's centre: the drop math is defined on the face.
                transformOrigin = TransformOrigin(0.5f, faceH / totalH)
            },
    ) {
        // ------------------------------------------------------------ face
        Box(
            Modifier
                .width(faceW.dp)
                .height(faceH.dp)
                .clipToBounds(),
        ) {
            when (item) {
                is DeckItem.Game -> CoverFace(item.entry, k)
                is DeckItem.Folder -> IconFace(
                    icon = item.iconRes ?: R.drawable.nxe_ico_game,
                    label = item.label,
                    sub = item.sub,
                    k = k,
                )
                is DeckItem.Update -> CoverFace(item.update.entry, k)
                is DeckItem.Download -> CoverFace(item.entry, k)
                is DeckItem.Setting -> IconFace(item.iconRes, item.label, item.sub, k)
                is DeckItem.Empty -> IconFace(
                    icon = R.drawable.nxe_icon_gamelib,
                    label = item.label,
                    sub = item.sub,
                    k = k,
                )
            }
            // Bottom scrim + name (Title_Bottom of the prefab: 30sp white).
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
                        .padding(horizontal = (14f * k).dp, vertical = (10f * k).dp),
                ) {
                    Text(
                        text = item.title,
                        color = Color.White,
                        fontFamily = NxeFont,
                        fontSize = (30f * k).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // Top status line (Title_Top pattern) when the tile carries one.
            item.topLine?.let { top ->
                Text(
                    text = top,
                    color = Color.White,
                    fontFamily = NxeFont,
                    fontSize = (24f * k).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = (18f * k).dp, y = (12f * k).dp)
                        .width((faceW - 36f * k).dp),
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
                        .offset(x = (14f * k).dp, y = (-14f * k).dp)
                        .width((faceW - 28f * k).dp)
                        .height((8f * k).dp)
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
            // Right-edge shadow strip from the prefab (PanelShadow.png).
            Image(
                painter = painterResource(R.drawable.nxe_tile_shadow),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width((32f * k).dp)
                    .height(faceH.dp),
            )
            if (focused) {
                Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.06f)))
            }
        }

        // ------------------------------------------------------- reflection
        Box(
            Modifier
                .offset(y = faceH.dp)
                .width(faceW.dp)
                .height(reflH.dp)
                .clipToBounds()
                .graphicsLayer { scaleY = -1f }
                .alpha(0.42f),
        ) {
            when (item) {
                is DeckItem.Game -> CoverFace(item.entry, k)
                is DeckItem.Folder -> IconFace(
                    item.iconRes ?: R.drawable.nxe_ico_game, item.label, null, k,
                )
                is DeckItem.Update -> CoverFace(item.update.entry, k)
                is DeckItem.Download -> CoverFace(item.entry, k)
                is DeckItem.Setting -> IconFace(item.iconRes, item.label, null, k)
                is DeckItem.Empty -> IconFace(R.drawable.nxe_icon_gamelib, item.label, null, k)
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

@Composable
private fun CoverFace(entry: GameEntry, k: Float) {
    val palette = NxeColors.palette
    Box(Modifier.fillMaxSize().background(palette.black)) {
        AsyncImage(
            model = entry.coverUrl,
            contentDescription = entry.port.game,
            contentScale = ContentScale.Crop,
            placeholder = painterResource(R.drawable.nxe_tile_face),
            error = painterResource(R.drawable.nxe_tile_face),
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun IconFace(icon: Int, label: String, sub: String?, k: Float) {
    Box(Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(R.drawable.nxe_tile_face),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Image(
            painter = painterResource(icon),
            contentDescription = label,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-26f * k).dp)
                .width((NxeLayout.TILE_W * k * 0.44f).dp)
                .height((NxeLayout.TILE_H * k * 0.50f).dp),
        )
        if (sub != null) {
            Text(
                text = sub,
                color = Color.White.copy(alpha = 0.9f),
                fontFamily = NxeFont,
                fontSize = (22f * k).sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = (NxeLayout.TILE_H * k * 0.26f).dp)
                    .width((NxeLayout.TILE_W * k * 0.86f).dp),
            )
        }
    }
}
