package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import com.example.BuildConfig
import com.example.data.StudioClientSettings
import com.example.ui.StudioViewModel
import com.example.ui.StudioWorkspaceState
import com.example.ui.components.LiveVoiceOrb
import com.example.ui.components.StatusBanner
import com.example.ui.components.StudioBadgeChip
import com.example.ui.components.StudioSectionHeader
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.PhosphorMint
import com.example.ui.theme.StudioCarbonSlate
import com.example.ui.theme.StudioHairlineBorder
import com.example.ui.theme.StudioMagenta
import com.example.ui.theme.StudioMidnightGraphite
import com.example.ui.theme.StudioObsidian
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState

@OptIn(ExperimentalLayoutApi::class)
@UnstableApi
@Composable
fun LiveLabAndScoutScreen(
    workspace: StudioWorkspaceState,
    settings: StudioClientSettings,
    viewModel: StudioViewModel
) {
    val context = LocalContext.current
    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedLiveVoice by rememberSaveable { mutableStateOf("KORE") }
    var micPermissionError by rememberSaveable { mutableStateOf<String?>(null) }

    var chatInput by rememberSaveable { mutableStateOf("") }
    var chatLatencyMode by rememberSaveable { mutableStateOf("BALANCED") }
    var chatSearchGrounding by rememberSaveable { mutableStateOf(true) }

    var mediaFocusPrompt by rememberSaveable { mutableStateOf("Extract spoken transcript, critique first-5s hook, and check YPP ad safety.") }
    var scoutQuery by rememberSaveable { mutableStateOf("Neon rooftop skyline and minimalist tech cafés in Tokyo") }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionError = null
            viewModel.startLiveBrainstorm(selectedLiveVoice)
        } else {
            micPermissionError = "Microphone permission is required for Gemini Live voice brainstorming."
        }
    }

    val mediaAnalyzerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri) ?: "video/mp4"
            viewModel.analyzeMediaUri(uri, mime, mediaFocusPrompt)
        }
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
        if (micPermissionError != null) {
            item { StatusBanner(message = micPermissionError ?: "", isError = true) }
        }

        item {
            val labels = listOf("Live Voice", "Creator Chat", "Analyzer & Scout")
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                labels.forEachIndexed { idx, title ->
                    SegmentedButton(
                        selected = selectedSubTab == idx,
                        onClick = { selectedSubTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = labels.size),
                        modifier = Modifier.testTag("lab_subtab_$idx")
                    ) {
                        Text(title, maxLines = 1)
                    }
                }
            }
        }

        when (selectedSubTab) {
            // SUB-TAB 0: Gemini Live Voice Lab
            0 -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = StudioCarbonSlate),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, StudioHairlineBorder, MaterialTheme.shapes.large)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            StudioSectionHeader(
                                title = "Gemini 4 Live Voice Director",
                                subtitle = "Bidirectional real-time audio brainstorm (gated by RECORD_AUDIO & DPDP consent)",
                                badge = if (workspace.isLiveSessionActive) "CONNECTED" else "IDLE",
                                badgeColor = if (workspace.isLiveSessionActive) PhosphorMint else ElectricCyan
                            )

                            LiveVoiceOrb(isActive = workspace.isLiveSessionActive)

                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("KORE", "FENRIR", "PUCK", "AOEDE").forEach { voice ->
                                    FilterChip(
                                        selected = selectedLiveVoice == voice,
                                        onClick = { selectedLiveVoice = voice },
                                        enabled = !workspace.isLiveSessionActive,
                                        label = { Text(voice) }
                                    )
                                }
                            }

                            if (!settings.biometricVoiceConsent) {
                                StatusBanner(
                                    message = "India DPDP Notice: Grant Biometric/Voice AI processing consent below or in Compliance tab before streaming live microphone audio.",
                                    isError = false
                                )
                                OutlinedButton(
                                    onClick = { viewModel.recordDpdpConsent(biometricVoiceConsent = true, processorAccepted = true) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("grant_voice_consent_inline_button")
                                ) {
                                    Text("Acknowledge & Grant DPDP Voice Consent")
                                }
                            }

                            Button(
                                onClick = {
                                    if (workspace.isLiveSessionActive) {
                                        viewModel.stopLiveBrainstorm()
                                    } else {
                                        val hasMic = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasMic) {
                                            viewModel.startLiveBrainstorm(selectedLiveVoice)
                                        } else {
                                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                                enabled = settings.biometricVoiceConsent || workspace.isLiveSessionActive,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (workspace.isLiveSessionActive) StudioMagenta else ElectricCyan,
                                    contentColor = if (workspace.isLiveSessionActive) MaterialTheme.colorScheme.onSecondary else StudioObsidian
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("live_voice_button")
                            ) {
                                Icon(
                                    imageVector = if (workspace.isLiveSessionActive) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (workspace.isLiveSessionActive) "End Live Session" else "Start Live Voice Brainstorm",
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (workspace.liveUserTranscript.isNotBlank() || workspace.liveModelTranscript.isNotBlank()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.medium)
                                        .background(StudioMidnightGraphite)
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (workspace.liveUserTranscript.isNotBlank()) {
                                        Text(
                                            text = "You: ${workspace.liveUserTranscript}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ElectricCyan
                                        )
                                    }
                                    if (workspace.liveModelTranscript.isNotBlank()) {
                                        Text(
                                            text = "Director: ${workspace.liveModelTranscript}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // SUB-TAB 1: Streaming Creator Chat + Search Grounding
            1 -> {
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
                                title = "Creator Strategy Chat",
                                subtitle = "Switch speed/thinking tiers & ground with live Google Search"
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = chatLatencyMode == "FAST",
                                    onClick = { chatLatencyMode = "FAST" },
                                    label = { Text("Fast (3.5-Lite)") }
                                )
                                FilterChip(
                                    selected = chatLatencyMode == "BALANCED",
                                    onClick = { chatLatencyMode = "BALANCED" },
                                    label = { Text("Balanced (4-Hydrogen)") }
                                )
                                FilterChip(
                                    selected = chatLatencyMode == "DEEP",
                                    onClick = { chatLatencyMode = "DEEP" },
                                    label = { Text("Deep (4-Carbon)") }
                                )
                                FilterChip(
                                    selected = chatSearchGrounding,
                                    onClick = { chatSearchGrounding = !chatSearchGrounding },
                                    label = { Text("Search Grounding") }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = chatInput,
                                    onValueChange = { chatInput = it },
                                    label = { Text("Ask about titles, hooks, pacing, or trends...") },
                                    maxLines = 3,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("creator_chat_input")
                                )
                                IconButton(
                                    onClick = {
                                        val msg = chatInput
                                        chatInput = ""
                                        viewModel.sendChatPrompt(
                                            prompt = msg,
                                            lowLatencyMode = chatLatencyMode == "FAST",
                                            deepStrategyMode = chatLatencyMode == "DEEP",
                                            useSearchGrounding = chatSearchGrounding
                                        )
                                    },
                                    enabled = !workspace.isChatLoading && chatInput.isNotBlank(),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("send_chat_button")
                                ) {
                                    if (workspace.isChatLoading) {
                                        CircularProgressIndicator(Modifier.size(22.dp), ElectricCyan, strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send prompt", tint = ElectricCyan)
                                    }
                                }
                            }
                        }
                    }
                }

                items(workspace.chatMessages, key = { it.id }) { msg ->
                    val isUser = msg.role == "user"
                    Surface(
                        color = if (isUser) ElectricCyan.copy(alpha = 0.14f) else StudioCarbonSlate,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (isUser) ElectricCyan.copy(alpha = 0.4f) else StudioHairlineBorder,
                                MaterialTheme.shapes.medium
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isUser) "Creator" else "Strategist (${msg.modelName})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isUser) ElectricCyan else PhosphorMint,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (msg.groundingUrls.isNotEmpty()) {
                                Text(
                                    text = "Grounded sources: ${msg.groundingUrls.take(3).joinToString(" • ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // SUB-TAB 2: Multimodal Media Analyzer (gemini-4-neon) + Location Scout
            else -> {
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
                                title = "Multimodal Media Analyzer",
                                subtitle = "Analyze video/image clips (< 18 MB) with gemini-4-neon",
                                badge = "GEMINI 4 NEON"
                            )
                            OutlinedTextField(
                                value = mediaFocusPrompt,
                                onValueChange = { mediaFocusPrompt = it },
                                label = { Text("Analysis Focus") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    mediaAnalyzerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                },
                                enabled = !workspace.isAnalyzingMedia,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = StudioObsidian
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("analyze_media_button")
                            ) {
                                if (workspace.isAnalyzingMedia) {
                                    CircularProgressIndicator(Modifier.size(20.dp), StudioObsidian, strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Analyzing clip...")
                                } else {
                                    Icon(Icons.Rounded.VideoFile, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Pick Image or Video Clip to Analyze", fontWeight = FontWeight.Bold)
                                }
                            }

                            workspace.mediaAnalysisReport?.let { rep ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.medium)
                                        .background(StudioMidnightGraphite)
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("Summary: ${rep.summary}", style = MaterialTheme.typography.bodySmall)
                                    Text("Hook Critique: ${rep.hookCritique}", style = MaterialTheme.typography.bodySmall, color = ElectricCyan)
                                    Text("Transcript / Shot Log: ${rep.transcriptOrCaptions}", style = MaterialTheme.typography.bodySmall)
                                    Text("YPP Safety: ${rep.yppSafetyNotes}", style = MaterialTheme.typography.bodySmall, color = PhosphorMint)
                                }
                            }
                        }
                    }
                }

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
                                title = "Location Scout (Search Grounded)",
                                subtitle = "Find real filming spots with golden-hour & permit checklists",
                                badge = if (BuildConfig.MAPS_API_KEY.isNotBlank() && BuildConfig.MAPS_API_KEY != "MY_MAPS_API_KEY") "MAPS SDK" else "SEARCH CARDS"
                            )

                            OutlinedTextField(
                                value = scoutQuery,
                                onValueChange = { scoutQuery = it },
                                label = { Text("City, aesthetic, or B-roll vibe") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = { viewModel.scoutLocations(scoutQuery) },
                                enabled = !workspace.isScoutingLocations,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = StudioMagenta,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("scout_locations_button")
                            ) {
                                if (workspace.isScoutingLocations) {
                                    CircularProgressIndicator(Modifier.size(20.dp), MaterialTheme.colorScheme.onSecondary, strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Scouting locations...")
                                } else {
                                    Icon(Icons.Rounded.Explore, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Scout Filming Locations", fontWeight = FontWeight.Bold)
                                }
                            }

                            if (BuildConfig.MAPS_API_KEY.isNotBlank() && BuildConfig.MAPS_API_KEY != "MY_MAPS_API_KEY" && workspace.scoutedLocations.isNotEmpty()) {
                                val first = workspace.scoutedLocations.first()
                                val cameraPositionState = rememberCameraPositionState {
                                    position = CameraPosition.fromLatLngZoom(LatLng(first.latitude, first.longitude), 12f)
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp)
                                        .clip(MaterialTheme.shapes.medium)
                                        .border(1.dp, StudioHairlineBorder, MaterialTheme.shapes.medium)
                                ) {
                                    GoogleMap(
                                        modifier = Modifier.fillMaxSize(),
                                        cameraPositionState = cameraPositionState
                                    ) {
                                        workspace.scoutedLocations.forEach { spot ->
                                            Marker(
                                                state = MarkerState(position = LatLng(spot.latitude, spot.longitude)),
                                                title = spot.name,
                                                snippet = spot.city
                                            )
                                        }
                                    }
                                }
                            } else if (BuildConfig.MAPS_API_KEY.isBlank() || BuildConfig.MAPS_API_KEY == "MY_MAPS_API_KEY") {
                                Text(
                                    text = "Tip: Add MAPS_API_KEY in AI Studio Secrets for embedded map tiles. Search-grounded location cards & external Maps links remain active.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            workspace.scoutedLocations.forEach { spot ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.medium)
                                        .background(StudioMidnightGraphite)
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${spot.name} (${spot.city})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        StudioBadgeChip(text = "${String.format("%.3f", spot.latitude)}, ${String.format("%.3f", spot.longitude)}")
                                    }
                                    Text("Golden Hour: ${spot.goldenHourNotes}", style = MaterialTheme.typography.bodySmall, color = ElectricCyan)
                                    Text("Permits: ${spot.permitChecklist}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    OutlinedButton(
                                        onClick = {
                                            val geoUri = Uri.parse("geo:${spot.latitude},${spot.longitude}?q=${Uri.encode(spot.name)}")
                                            context.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
                                        },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Open Coordinates in Maps")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
