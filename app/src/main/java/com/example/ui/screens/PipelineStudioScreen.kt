package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.ai.StudioAspect
import com.example.ai.StudioImageResolution
import com.example.data.StudioProject
import com.example.data.UiState
import com.example.media.Media3ExportEngine
import com.example.ui.StudioViewModel
import com.example.ui.StudioWorkspaceState
import com.example.ui.components.MetricReadoutCard
import com.example.ui.components.StatusBanner
import com.example.ui.components.StudioBadgeChip
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.ThumbnailSafeZoneOverlay
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.PhosphorMint
import com.example.ui.theme.StudioCarbonSlate
import com.example.ui.theme.StudioHairlineBorder
import com.example.ui.theme.StudioMagenta
import com.example.ui.theme.StudioMidnightGraphite
import com.example.ui.theme.StudioObsidian
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@UnstableApi
@Composable
fun PipelineStudioScreen(
    workspace: StudioWorkspaceState,
    projectsState: UiState<List<StudioProject>>,
    viewModel: StudioViewModel
) {
    val context = LocalContext.current
    var topicInput by rememberSaveable { mutableStateOf("How 2:1 Frame Decimation Saves 4K 120 FPS YouTube Uploads") }
    var nicheInput by rememberSaveable { mutableStateOf(workspace.activeProject.niche) }
    var deepStrategy by rememberSaveable { mutableStateOf(false) }
    var searchGrounding by rememberSaveable { mutableStateOf(true) }
    var selectedVoice by rememberSaveable { mutableStateOf("KORE") }
    var addDuckedBgm by rememberSaveable { mutableStateOf(true) }
    var selectedAspect by rememberSaveable { mutableStateOf(StudioAspect.LANDSCAPE_16X9) }
    var selectedRes by rememberSaveable { mutableStateOf(StudioImageResolution.SIZE_2K) }
    var useProImageModel by rememberSaveable { mutableStateOf(false) }
    var editPromptInput by rememberSaveable { mutableStateOf("Add dramatic cyan rim lighting and bold cinematic contrast") }
    var showSafeZoneOverlay by rememberSaveable { mutableStateOf(true) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importUserPhotoForScene(workspace.selectedSceneIndex, uri)
        }
    }

    // Audio preview ExoPlayer cleanly released when leaving screen
    var isPlayingVoicePreview by remember { mutableStateOf(false) }
    val audioPlayer = remember(context) {
        ExoPlayer.Builder(context).build()
    }
    DisposableEffect(audioPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                    isPlayingVoicePreview = false
                }
            }
        }
        audioPlayer.addListener(listener)
        onDispose {
            audioPlayer.removeListener(listener)
            audioPlayer.release()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (workspace.errorMessage != null) {
            item {
                StatusBanner(message = workspace.errorMessage, isError = true)
            }
        } else if (workspace.statusMessage != null) {
            item {
                StatusBanner(message = workspace.statusMessage, isSuccess = true)
            }
        }

        // Cloud Projects Strip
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
                        title = "Active Production Deck",
                        subtitle = "Cloud-synced under your Google UID",
                        badge = workspace.activeProject.status,
                        badgeColor = PhosphorMint
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricReadoutCard(
                            label = "YPP Originality",
                            value = "${workspace.yppReport.originalityScore}/100",
                            accent = if (workspace.yppReport.monetizationEligible) PhosphorMint else StudioMagenta,
                            modifier = Modifier.weight(1f)
                        )
                        MetricReadoutCard(
                            label = "Est. Run Cost",
                            value = String.format(Locale.US, "$%.4f", workspace.costEstimate.totalEstimatedUsd),
                            accent = ElectricCyan,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (projectsState is UiState.Success && projectsState.data.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(projectsState.data) { _, proj ->
                                val selected = proj.id == workspace.activeProject.id
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.selectProject(proj) },
                                    label = {
                                        Text(
                                            text = proj.title.take(26),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                        selectedLabelColor = ElectricCyan
                                    )
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { viewModel.saveActiveProjectToCloud(silent = false) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_project_button")
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sync Project to Firestore")
                    }
                }
            }
        }

        // 1. Script & Storyboard Generator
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
                        title = "1. Script & Storyboard Generator",
                        subtitle = "Streaming JSON via gemini-4-hydrogen (+ 3.5-flash-lite failover)",
                        badge = "${workspace.activeProject.scenes.size} SCENES"
                    )

                    OutlinedTextField(
                        value = topicInput,
                        onValueChange = { topicInput = it },
                        label = { Text("Video Topic / Creative Brief") },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("storyboard_topic_input")
                    )

                    OutlinedTextField(
                        value = nicheInput,
                        onValueChange = {
                            nicheInput = it
                            viewModel.updateActiveProjectNiche(it)
                        },
                        label = { Text("Channel Niche") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = workspace.activeProject.aspectRatio == "16:9",
                            onClick = { viewModel.updateAspectAndFrameRate("16:9", workspace.activeProject.targetFrameRate) },
                            label = { Text("16:9 Widescreen 4K") }
                        )
                        FilterChip(
                            selected = workspace.activeProject.aspectRatio == "9:16",
                            onClick = { viewModel.updateAspectAndFrameRate("9:16", 60) },
                            label = { Text("9:16 Shorts") }
                        )
                        FilterChip(
                            selected = deepStrategy,
                            onClick = { deepStrategy = !deepStrategy },
                            label = { Text("Deep Strategy (4-Carbon)") }
                        )
                        FilterChip(
                            selected = searchGrounding,
                            onClick = { searchGrounding = !searchGrounding },
                            label = { Text("Google Search Grounding") }
                        )
                    }

                    Button(
                        onClick = {
                            viewModel.generateStoryboard(
                                topic = topicInput,
                                niche = nicheInput,
                                deepStrategy = deepStrategy,
                                useSearchGrounding = searchGrounding
                            )
                        },
                        enabled = !workspace.isGeneratingStoryboard,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = StudioObsidian
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("generate_storyboard_button")
                    ) {
                        if (workspace.isGeneratingStoryboard) {
                            CircularProgressIndicator(Modifier.size(20.dp), StudioObsidian, strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Streaming Storyboard...")
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Generate Storyboard & SEO Pack", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 2. Scene Timeline & Keyframe / 4K Thumbnail Studio
        if (workspace.activeProject.scenes.isNotEmpty()) {
            val idx = workspace.selectedSceneIndex.coerceIn(0, workspace.activeProject.scenes.lastIndex)
            val activeScene = workspace.activeProject.scenes[idx]
            val activeBitmap = workspace.sceneBitmaps[idx]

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
                            title = "2. Scene Timeline & Keyframes",
                            subtitle = "Edit narration or render 1K–4K Nano Banana keyframes",
                            badge = "SCENE ${idx + 1}/${workspace.activeProject.scenes.size}",
                            badgeColor = StudioMagenta
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(workspace.activeProject.scenes) { sIdx, scene ->
                                val isSel = sIdx == idx
                                val hasArt = workspace.sceneBitmaps.containsKey(sIdx)
                                Column(
                                    modifier = Modifier
                                        .width(142.dp)
                                        .clip(MaterialTheme.shapes.medium)
                                        .background(if (isSel) ElectricCyan.copy(alpha = 0.14f) else StudioMidnightGraphite)
                                        .border(
                                            1.dp,
                                            if (isSel) ElectricCyan else StudioHairlineBorder,
                                            MaterialTheme.shapes.medium
                                        )
                                        .clickable { viewModel.selectScene(sIdx) }
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "#${sIdx + 1} • ${scene.durationSeconds}s",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSel) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (hasArt) {
                                            StudioBadgeChip(text = "ART", tint = PhosphorMint)
                                        }
                                    }
                                    Text(
                                        text = scene.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = scene.shotType,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Keyframe & Safe-Zone Preview Box
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(if (selectedAspect == StudioAspect.PORTRAIT_9X16) 9f / 16f else 16f / 9f)
                                .clip(MaterialTheme.shapes.medium)
                                .background(StudioObsidian)
                                .border(1.dp, StudioHairlineBorder, MaterialTheme.shapes.medium),
                            contentAlignment = Alignment.Center
                        ) {
                            if (activeBitmap != null) {
                                Image(
                                    bitmap = activeBitmap.asImageBitmap(),
                                    contentDescription = "Generated keyframe for scene ${idx + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Image,
                                        contentDescription = null,
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = "No keyframe rendered for Scene ${idx + 1} yet",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Generate with Nano Banana 2.1 or import via Photo Picker",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (showSafeZoneOverlay) {
                                ThumbnailSafeZoneOverlay(isVerticalShorts = selectedAspect == StudioAspect.PORTRAIT_9X16)
                            }
                            if (workspace.isGeneratingImage) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(StudioObsidian.copy(alpha = 0.72f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        CircularProgressIndicator(color = ElectricCyan)
                                        Spacer(Modifier.height(8.dp))
                                        Text("Synthesizing image...", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("YouTube Safe-Zone Overlay", style = MaterialTheme.typography.bodySmall)
                            Switch(
                                checked = showSafeZoneOverlay,
                                onCheckedChange = { showSafeZoneOverlay = it }
                            )
                        }

                        OutlinedTextField(
                            value = activeScene.narration,
                            onValueChange = { viewModel.updateSceneAt(idx, activeScene.copy(narration = it)) },
                            label = { Text("Scene ${idx + 1} Narration") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = activeScene.visualPrompt,
                            onValueChange = { viewModel.updateSceneAt(idx, activeScene.copy(visualPrompt = it)) },
                            label = { Text("Keyframe Visual Prompt") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StudioAspect.entries.forEach { aspect ->
                                FilterChip(
                                    selected = selectedAspect == aspect,
                                    onClick = { selectedAspect = aspect },
                                    label = { Text(aspect.label) }
                                )
                            }
                            StudioImageResolution.entries.forEach { res ->
                                FilterChip(
                                    selected = selectedRes == res,
                                    onClick = { selectedRes = res },
                                    label = { Text(res.label) }
                                )
                            }
                            FilterChip(
                                selected = useProImageModel,
                                onClick = { useProImageModel = !useProImageModel },
                                label = { Text("Nano Banana Pro (3-Pro)") }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.generateKeyframeImage(
                                        sceneIndex = idx,
                                        prompt = activeScene.visualPrompt,
                                        aspect = selectedAspect,
                                        resolution = selectedRes,
                                        useProImageModel = useProImageModel
                                    )
                                },
                                enabled = !workspace.isGeneratingImage,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = StudioObsidian
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("generate_image_button")
                            ) {
                                Icon(Icons.Rounded.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Generate Keyframe", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("pick_photo_button")
                            ) {
                                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Pick Photo", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Photo Picker")
                            }
                        }

                        if (activeBitmap != null) {
                            OutlinedTextField(
                                value = editPromptInput,
                                onValueChange = { editPromptInput = it },
                                label = { Text("AI Thumbnail / Keyframe Edit Prompt") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedButton(
                                onClick = {
                                    viewModel.editCurrentSceneImage(
                                        sceneIndex = idx,
                                        editInstruction = editPromptInput,
                                        aspect = selectedAspect,
                                        resolution = selectedRes,
                                        useProImageModel = useProImageModel
                                    )
                                },
                                enabled = !workspace.isGeneratingImage,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("edit_image_button")
                            ) {
                                Text("Apply AI Image Edit")
                            }
                        }

                        workspace.dualThumbnail?.let { thumb ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(StudioMidnightGraphite)
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "YouTube Thumbnail Ready: ${thumb.youtubeBytes / 1024} KB (<= 2,000 KB)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = PhosphorMint,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "4K Master PNG + EXIF Art. 50 SHA-256: ${thumb.sha256Hex.take(14)}...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        Media3ExportEngine.shareFileViaProvider(
                                            context = context,
                                            file = thumb.youtubeReadyJpeg,
                                            mimeType = "image/jpeg",
                                            chooserTitle = "Share YouTube Thumbnail"
                                        )
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = "Share thumbnail", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Studio Voiceover & -14.0 LUFS Mastering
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
                        title = "3. Studio Voiceover & -14.0 LUFS DSP",
                        subtitle = "gemini-3.8-flash-tts + ITU-R BS.1770 K-weighted mastering",
                        badge = workspace.loudnessReport?.let { "${it.outputLufs} LUFS" } ?: "UNMASTERED",
                        badgeColor = if (workspace.loudnessReport != null) PhosphorMint else ElectricCyan
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("KORE", "FENRIR", "PUCK", "AOEDE").forEach { voice ->
                            FilterChip(
                                selected = selectedVoice == voice,
                                onClick = { selectedVoice = voice },
                                label = { Text(voice) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Mix Sidechain-Ducked Ambient BGM Pad",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Switch(
                            checked = addDuckedBgm,
                            onCheckedChange = { addDuckedBgm = it }
                        )
                    }

                    Button(
                        onClick = {
                            viewModel.synthesizeAndMasterVoiceover(
                                voiceName = selectedVoice,
                                addDuckedBgm = addDuckedBgm
                            )
                        },
                        enabled = !workspace.isGeneratingVoice,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioMagenta,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("synthesize_voice_button")
                    ) {
                        if (workspace.isGeneratingVoice) {
                            CircularProgressIndicator(Modifier.size(20.dp), MaterialTheme.colorScheme.onSecondary, strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Synthesizing & Mastering...")
                        } else {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Synthesize & Master -14 LUFS Audio", fontWeight = FontWeight.Bold)
                        }
                    }

                    workspace.loudnessReport?.let { rep ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricReadoutCard(
                                label = "Input -> Master",
                                value = "${rep.inputLufs} -> ${rep.outputLufs} LUFS",
                                accent = PhosphorMint,
                                modifier = Modifier.weight(1f)
                            )
                            MetricReadoutCard(
                                label = "True Peak",
                                value = "${rep.peakAfterLimitDbtp} dBTP",
                                accent = ElectricCyan,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        val wavFile = workspace.masteredWavPath?.let(::File)
                        if (wavFile != null && wavFile.exists()) {
                            OutlinedButton(
                                onClick = {
                                    if (isPlayingVoicePreview) {
                                        audioPlayer.stop()
                                        isPlayingVoicePreview = false
                                    } else {
                                        audioPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(wavFile)))
                                        audioPlayer.prepare()
                                        audioPlayer.play()
                                        isPlayingVoicePreview = true
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("play_voice_preview_button")
                            ) {
                                Icon(
                                    imageVector = if (isPlayingVoicePreview) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(if (isPlayingVoicePreview) "Stop Mastered Audio Preview" else "Play Mastered 48 kHz Preview (${rep.durationSeconds}s)")
                            }
                        }
                    }
                }
            }
        }
    }
}
