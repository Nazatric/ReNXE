package io.github.kalasyan.recompa.ui.nxe.details

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import io.github.kalasyan.recompa.R
import io.github.kalasyan.recompa.RecompaApplication
import io.github.kalasyan.recompa.assets.AssetFiles
import io.github.kalasyan.recompa.core.catalog.Asset
import io.github.kalasyan.recompa.core.catalog.DeliveryMode
import io.github.kalasyan.recompa.core.catalog.Fork
import io.github.kalasyan.recompa.core.catalog.Port
import io.github.kalasyan.recompa.core.rom.RomMatch
import io.github.kalasyan.recompa.install.InstallManager
import io.github.kalasyan.recompa.ui.nxe.NxeColors
import io.github.kalasyan.recompa.ui.nxe.NxeFont
import io.github.kalasyan.recompa.ui.nxe.NxeButton
import io.github.kalasyan.recompa.ui.nxe.SectionTitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

/** Where the user is in preparing one of a port's files. */
private sealed interface AssetStep {
    data object Idle : AssetStep
    data object Working : AssetStep
    data class Ready(val file: File, val fileName: String, val verified: Boolean, val sha1: String?) : AssetStep
    data class WrongVersion(val sha1: String) : AssetStep
    data object BadArchive : AssetStep
    data object Failed : AssetStep
    data class Delivered(val ready: Ready) : AssetStep
}

/**
 * The SAF game-files wizard inside the NXE details panel: the player picks their own
 * copy of each file a port needs, Recompa checks it (SHA-1 where the catalog gives one)
 * and hands it to the port — nothing is ever downloaded here, exactly like official
 * Recompa. Ported from the reference implementation with the panel restyled.
 */
@Composable
internal fun DetailsFilesSection(port: Port, fork: Fork, k: Float) {
    val assets = port.assetsFor(fork)
    if (assets.isEmpty()) return
    SectionTitle(stringResource(R.string.section_files), k = k)
    val context = LocalContext.current
    val manager = remember(context) {
        (context.applicationContext as RecompaApplication).installManager
    }
    val files = remember(context, port.id) {
        val app = context.applicationContext as RecompaApplication
        AssetFiles(app) { storagePort -> app.storage.baseDir(app.prefs.storageFor(storagePort.id)) }
    }
    Column(verticalArrangement = Arrangement.spacedBy((10f * k).dp)) {
        assets.forEach { asset -> AssetCard(port, asset, files, manager, k) }
        Text(
            text = stringResource(R.string.files_disclaimer),
            fontFamily = FontFamily.SansSerif,
            fontSize = (16f * k).sp,
            color = Color(0xFFB8C7D4),
        )
    }
}

@Composable
private fun AssetCard(port: Port, asset: Asset, files: AssetFiles, manager: InstallManager, k: Float) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember(port.id, asset.id) { mutableStateOf<AssetStep>(AssetStep.Idle) }

    fun launchStep(block: suspend () -> AssetStep) {
        val previous = step
        step = AssetStep.Working
        scope.launch {
            step = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (previous is AssetStep.Ready) previous else AssetStep.Failed
            }
        }
    }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) launchStep {
            when (val match = files.prepare(port, asset, uri)) {
                is RomMatch.Accepted -> AssetStep.Ready(match.file, match.fileName, verified = true, sha1 = null)
                is RomMatch.Unverifiable -> AssetStep.Ready(match.file, match.fileName, verified = false, sha1 = match.sha1)
                is RomMatch.WrongVersion -> AssetStep.WrongVersion(match.sha1)
                RomMatch.BadArchive -> AssetStep.BadArchive
            }
        }
    }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val ready = step as? AssetStep.Ready
        if (uri != null && ready != null) launchStep { files.saveTo(ready.file, uri); AssetStep.Delivered(ready) }
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val ready = step as? AssetStep.Ready
        if (uri != null && ready != null) launchStep { files.saveToFolder(ready.file, ready.fileName, uri); AssetStep.Delivered(ready) }
    }

    val palette = NxeColors.palette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape((8f * k).dp))
            .background(Color(0xF0161E26))
            .border((1f * k).dp, Color(0x33FFFFFF), RoundedCornerShape((8f * k).dp))
            .padding((12f * k).dp),
        verticalArrangement = Arrangement.spacedBy((7f * k).dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((8f * k).dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = asset.label,
                fontFamily = FontFamily.SansSerif,
                fontSize = (19f * k).sp,
                color = NxeColors.palette.text,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (asset.optional) {
                NxeButton(label = stringResource(R.string.asset_optional), onClick = null, compact = true, k = k)
            }
        }

        if (asset.manual) {
            // Nothing to pick: the player follows the steps by hand.
            asset.instructionsMd?.let {
                Text(
                    it.trim(),
                    fontFamily = FontFamily.SansSerif,
                    fontSize = (16f * k).sp,
                    color = Color(0xFFB8C7D4),
                )
            }
            return@Column
        }

        when (val current = step) {
            AssetStep.Idle -> {
                Text(
                    text = stringResource(R.string.asset_pick_help),
                    fontFamily = FontFamily.SansSerif,
                    fontSize = (16f * k).sp,
                    color = Color(0xFFB8C7D4),
                )
                asset.instructionsMd?.let {
                    Text(
                        it.trim(),
                        fontFamily = FontFamily.SansSerif,
                        fontSize = (16f * k).sp,
                        color = Color(0xFFB8C7D4),
                    )
                }
            }

            AssetStep.Working -> {
                Text(
                    text = stringResource(R.string.asset_working),
                    fontFamily = FontFamily.SansSerif,
                    fontSize = (16f * k).sp,
                    color = NxeColors.emerald,
                )
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height((4f * k).dp),
                    color = NxeColors.emerald,
                    trackColor = NxeColors.hairline,
                )
            }

            is AssetStep.Ready -> {
                if (current.verified) {
                    Text(
                        text = stringResource(R.string.asset_verified, current.fileName),
                        fontFamily = FontFamily.SansSerif,
                        fontSize = (16f * k).sp,
                        color = Color(0xFF8CE000),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.asset_unverifiable, current.fileName),
                        fontFamily = FontFamily.SansSerif,
                        fontSize = (16f * k).sp,
                        color = Color(0xFFB8C7D4),
                    )
                    current.sha1?.let { sha1 ->
                        Text(
                            text = stringResource(R.string.asset_sha1, sha1),
                            fontFamily = FontFamily.SansSerif,
                            fontSize = (14f * k).sp,
                            color = Color(0xFFB8C7D4),
                        )
                    }
                }
                deliveryHint(asset, k)?.let {
                    Text(it, fontFamily = FontFamily.SansSerif, fontSize = (16f * k).sp, color = Color(0xFFB8C7D4))
                }
            }

            is AssetStep.WrongVersion -> {
                Text(
                    text = stringResource(R.string.asset_wrong_version),
                    fontFamily = FontFamily.SansSerif,
                    fontSize = (16f * k).sp,
                    color = NxeColors.warning,
                )
                Text(
                    text = stringResource(R.string.asset_sha1, current.sha1),
                    fontFamily = FontFamily.SansSerif,
                    fontSize = (14f * k).sp,
                    color = Color(0xFFB8C7D4),
                )
            }

            AssetStep.BadArchive -> Text(
                text = stringResource(if (asset.zipOk) R.string.asset_empty_zip else R.string.asset_no_zip),
                fontFamily = FontFamily.SansSerif,
                fontSize = (16f * k).sp,
                color = NxeColors.warning,
            )

            AssetStep.Failed -> Text(
                text = stringResource(R.string.asset_failed),
                fontFamily = FontFamily.SansSerif,
                fontSize = (16f * k).sp,
                color = NxeColors.warning,
            )

            is AssetStep.Delivered -> {
                Text(
                    text = stringResource(R.string.asset_delivered, current.ready.fileName),
                    fontFamily = FontFamily.SansSerif,
                    fontSize = (16f * k).sp,
                    color = Color(0xFF8CE000),
                )
                asset.instructionsMd?.let {
                    Text(
                        it.trim(),
                        fontFamily = FontFamily.SansSerif,
                        fontSize = (16f * k).sp,
                        color = Color(0xFFB8C7D4),
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy((8f * k).dp)) {
            val ready = (step as? AssetStep.Ready) ?: (step as? AssetStep.Delivered)?.ready
            val working = step == AssetStep.Working
            val deliverNow: () -> Unit = {
                when (asset.delivery.mode) {
                    DeliveryMode.IN_APP_PICKER -> ready?.let { saveFile.launch(it.fileName) }
                    DeliveryMode.SHARED_FOLDER -> ready?.let { pickFolder.launch(null) }
                    DeliveryMode.INTENT -> ready?.let { target ->
                        launchStep {
                            context.startSafely(
                                files.shareIntent(
                                    port, target.file, target.fileName,
                                    manager.packageName(port),
                                ),
                            )
                            AssetStep.Delivered(target)
                        }
                    }
                }
            }
            if (ready != null) {
                NxeButton(
                    label = when (asset.delivery.mode) {
                        DeliveryMode.IN_APP_PICKER -> stringResource(R.string.asset_save)
                        DeliveryMode.SHARED_FOLDER -> stringResource(R.string.asset_save_folder)
                        DeliveryMode.INTENT -> stringResource(R.string.asset_send)
                    },
                    onClick = if (working) null else deliverNow,
                    compact = true,
                    k = k,
                )
            }
            val pickLabel = stringResource(
                if (step == AssetStep.Idle) R.string.asset_pick else R.string.asset_pick_other,
            )
            val pickNow: () -> Unit = { pickFile.launch(arrayOf("*/*")) }
            NxeButton(
                label = pickLabel,
                onClick = if (working) null else pickNow,
                accent = ready == null,
                compact = true,
                k = k,
            )
        }
    }
}

@Composable
private fun deliveryHint(asset: Asset, k: Float): String? = when (asset.delivery.mode) {
    DeliveryMode.IN_APP_PICKER -> stringResource(R.string.asset_hint_picker)
    DeliveryMode.SHARED_FOLDER -> asset.delivery.path?.let { path ->
        stringResource(R.string.asset_hint_folder, path)
    }
    DeliveryMode.INTENT -> null
}

private fun android.content.Context.startSafely(intent: android.content.Intent) {
    try {
        startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: android.content.ActivityNotFoundException) {
        // Nothing on this device can handle it.
    }
}
