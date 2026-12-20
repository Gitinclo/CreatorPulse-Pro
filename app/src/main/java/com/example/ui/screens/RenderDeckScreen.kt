package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.data.ExportProfile
import com.example.data.StudioClientSettings
import com.example.media.Media3ExportEngine
import com.example.ui.StudioViewModel
import com.example.ui.StudioWorkspaceState
import com.example.ui.components.MetricReadoutCard
import com.example.ui.components.StatusBanner
import com.example.ui.components.StudioBadgeChip
import com.example.ui.components.StudioSectionHeader
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.PhosphorMint
import com.example.ui.theme.StudioCarbonSlate
import com.example.ui.theme.StudioHairlineBorder
import com.example.ui.theme.StudioMagenta
import com.example.ui.theme.StudioMidnightGraphite
import com.example.ui.theme.StudioObsidian
import java.io.File
import java.util.Locale

@UnstableApi
@Composable
fun RenderDeckScreen(
    workspace: StudioWorkspaceState,
    settings: StudioClientSettings,
    viewModel: StudioViewModel
) {
    val context = LocalContext.current
    val exportedFile = workspace.exportedMp4Path?.let(::File)?.takeIf { it.exists() }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build()
    }
    LaunchedEffect(exportedFile?.absolutePath) {
        if (exportedFile != null) {
            exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(exportedFile)))
            exoPlayer.prepare()
        }
    }
    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (workspace.errorMessage != null) {
            item { StatusBanner(message = workspace.errorMessage, isError = true) }
        } else if (workspace.statusMessage != null) {
            item { StatusBanner(message = workspace.statusMessage, isSuccess = true) }
        }

        // Hardware Capabilities & Video Monitor
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioCarbonSlate),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioHairlineBorder, MaterialTheme.shapes.large)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StudioSectionHeader(
                        title = "Media3 4K Render Deck",
                        subtitle = workspace.deviceCapabilities.hardwareCeilingLabel,
                        badge = "BT.709 8-BIT SDR",
                        badgeColor = ElectricCyan
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(MaterialTheme.shapes.medium)
                            .background(StudioObsidian)
                            .border(1.dp, StudioHairlineBorder, MaterialTheme.shapes.medium),
                        contentAlignment = Alignment.Center
                    ) {
                        if (exportedFile != null) {
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        player = exoPlayer
                                        useController = true
                                    }
                                },
                                update = { view ->
                                    view.player = exoPlayer
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Movie,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(38.dp)
                                )
                                Text(
                                    text = "Ready to composite ${workspace.activeProject.scenes.size} scenes",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "OpenGL Ken Burns motion + animated captions + -14.0 LUFS audio",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricReadoutCard(
                            label = "Device 4K Ceiling",
                            value = if (workspace.deviceCapabilities.maxFpsAt4k > 0) {
                                "4K @ ${workspace.deviceCapabilities.maxFpsAt4k} FPS"
                            } else {
                                "${workspace.deviceCapabilities.maxSupportedWidth}×${workspace.deviceCapabilities.maxSupportedHeight}"
                            },
                            accent = if (workspace.deviceCapabilities.supports4k120Hevc) PhosphorMint else AmberWarning,
                            icon = Icons.Rounded.HighQuality,
                            modifier = Modifier.weight(1f)
                        )
                        MetricReadoutCard(
                            label = "Pre-Render Cost",
                            value = String.format(Locale.US, "$%.4f USD", workspace.costEstimate.totalEstimatedUsd),
                            accent = ElectricCyan,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Export Profile Selector
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioCarbonSlate),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioHairlineBorder, MaterialTheme.shapes.large)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioSectionHeader(
                        title = "Dual-Pipeline Export Profile",
                        subtitle = "Choose native 120 FPS master or 2:1 clean 60 FPS YouTube delivery"
                    )

                    ExportProfile.entries.forEach { profile ->
                        val selected = workspace.selectedExportProfile == profile
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .background(if (selected) ElectricCyan.copy(alpha = 0.12f) else StudioMidnightGraphite)
                                .border(
                                    1.dp,
                                    if (selected) ElectricCyan else StudioHairlineBorder,
                                    MaterialTheme.shapes.medium
                                )
                                .clickable { viewModel.setExportProfile(profile) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { viewModel.setExportProfile(profile) }
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${profile.width}×${profile.height} • ${profile.targetBitrateBps / 1_000_000} Mbps • 0.5s closed GOP",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "EU AI Act Art. 50 Visible Watermark",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Renders translucent 'AI-ASSISTED' disclosure overlay on video frames",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.visibleWatermarkEnabled,
                            onCheckedChange = { viewModel.setVisibleWatermark(it) }
                        )
                    }

                    if (workspace.isExportingVideo) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                progress = { workspace.exportProgressPercent / 100f },
                                color = ElectricCyan,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Media3 Transformer rendering... ${workspace.exportProgressPercent}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan
                            )
                        }
                    }

                    Button(
                        onClick = { viewModel.exportMp4WithMedia3() },
                        enabled = !workspace.isExportingVideo,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = StudioObsidian
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("render_video_button")
                    ) {
                        if (workspace.isExportingVideo) {
                            CircularProgressIndicator(Modifier.size(20.dp), StudioObsidian, strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Rendering MP4...")
                        } else {
                            Icon(Icons.Rounded.HighQuality, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Render Verified MP4 with Media3", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // MediaExtractor Verification & Export Actions
        workspace.inspectionResult?.let { insp ->
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StudioCarbonSlate),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (insp.verified) PhosphorMint.copy(alpha = 0.65f) else AmberWarning,
                            MaterialTheme.shapes.large
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (insp.verified) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = if (insp.verified) PhosphorMint else AmberWarning
                                )
                                Text(
                                    text = if (insp.verified) "MediaExtractor Verified Export" else "Export Warning",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            StudioBadgeChip(
                                text = "${insp.fileSizeBytes / 1024} KB",
                                tint = PhosphorMint
                            )
                        }

                        Text(
                            text = "Resolution: ${insp.width}×${insp.height} @ ${insp.frameRate.toInt()} FPS • ${insp.colorStandardLabel}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Audio Track: ${insp.audioSampleRateHz} Hz • ${insp.audioChannelCount} ch",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        insp.notes.forEach { note ->
                            Text(
                                text = "• $note",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (exportedFile != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        Media3ExportEngine.shareFileViaProvider(
                                            context = context,
                                            file = exportedFile,
                                            mimeType = "video/mp4",
                                            chooserTitle = "Share 4K MP4 Render"
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PhosphorMint,
                                        contentColor = StudioObsidian
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("share_mp4_button")
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share MP4", fontWeight = FontWeight.Bold)
                                }
                                if (workspace.companionHealth.configured) {
                                    OutlinedButton(
                                        onClick = { viewModel.triggerCompanionResumableUpload() },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("companion_upload_button")
                                    ) {
                                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Upload Session")
                                    }
                                }
                            }
                        }

                        if (!workspace.companionHealth.configured) {
                            Text(
                                text = workspace.companionHealth.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
