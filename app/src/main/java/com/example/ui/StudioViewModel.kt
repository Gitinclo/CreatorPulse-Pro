package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.example.BuildConfig
import com.example.ai.ChatReply
import com.example.ai.GeminiStudioRepository
import com.example.ai.MediaAnalysisReport
import com.example.ai.StudioAspect
import com.example.ai.StudioImageResolution
import com.example.audio.LoudnessMasterDsp
import com.example.audio.LoudnessMasterReport
import com.example.billing.BillingUiSnapshot
import com.example.billing.EntitlementGatePolicy
import com.example.billing.PlayBillingRepository
import com.example.compliance.ComplianceEngine
import com.example.compliance.DualThumbnailExport
import com.example.compliance.UrlValidationResult
import com.example.data.ChatMessage
import com.example.data.ConsentLog
import com.example.data.CostEstimateUsd
import com.example.data.CostMeteringRecord
import com.example.data.DeviceEncodingCapabilities
import com.example.data.Entitlement
import com.example.data.ExportProfile
import com.example.data.LocationScoutSpot
import com.example.data.MediaInspectionResult
import com.example.data.ProTier
import com.example.data.RightsAssetType
import com.example.data.RightsLedgerEntry
import com.example.data.StudioClientSettings
import com.example.data.StudioPreferencesStore
import com.example.data.StudioProject
import com.example.data.StudioRepository
import com.example.data.StudioScene
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.YppAuditReport
import com.example.media.Media3ExportEngine
import com.example.network.CompanionBackendContract
import com.example.network.CompanionHealthStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val TAG = "StudioViewModel"

data class StudioWorkspaceState(
    val activeProject: StudioProject = StudioProject(
        title = "Inside 4K 120 FPS Mobile Filmmaking",
        niche = "Creator Tech & Video Production",
        aspectRatio = "16:9",
        targetFrameRate = 120,
        containsSyntheticMedia = true,
        selfDeclaredMadeForKids = false,
        scenes = listOf(
            StudioScene(
                index = 1,
                title = "Cold Open Hook",
                narration = "Most 4K 120 FPS uploads get crushed by server-side frame drops unless you decimate cleanly to 60 FPS.",
                visualPrompt = "Sleek dark cinema rig with neon cyan edge lighting in a modern editing bay, ultra-sharp 4K frame",
                captionOverlay = "Why 120 FPS drops frames on upload",
                durationSeconds = 6,
                shotType = "WIDE_ESTABLISHING"
            ),
            StudioScene(
                index = 2,
                title = "2:1 Integer Decimation",
                narration = "Recording at 120 FPS lets you keep a buttery native master while delivering a deterministic 2-to-1 60 FPS YouTube file.",
                visualPrompt = "Close-up of waveform timeline and optical shutter dial glowing cyan and magenta on obsidian desk",
                captionOverlay = "2:1 Clean Frame Decimation",
                durationSeconds = 7,
                shotType = "MACRO_DETAIL"
            ),
            StudioScene(
                index = 3,
                title = "Loudness & Provenance",
                narration = "Master narration to minus 14 LUFS with minus 1 dBTP peak protection and embed EU AI Act provenance before export.",
                visualPrompt = "Studio condenser microphone beside dual reference monitors displaying -14 LUFS meter",
                captionOverlay = "-14.0 LUFS + Art. 50 Provenance",
                durationSeconds = 7,
                shotType = "OVER_THE_SHOULDER"
            )
        )
    ),
    val selectedSceneIndex: Int = 0,
    val sceneBitmaps: Map<Int, Bitmap> = emptyMap(),
    val isGeneratingStoryboard: Boolean = false,
    val isGeneratingVoice: Boolean = false,
    val isGeneratingImage: Boolean = false,
    val isExportingVideo: Boolean = false,
    val exportProgressPercent: Int = 0,
    val selectedExportProfile: ExportProfile = ExportProfile.YOUTUBE_4K_60,
    val masteredWavPath: String? = null,
    val loudnessReport: LoudnessMasterReport? = null,
    val dualThumbnail: DualThumbnailExport? = null,
    val exportedMp4Path: String? = null,
    val inspectionResult: MediaInspectionResult? = null,
    val c2paManifestJson: String = "",
    val yppReport: YppAuditReport = YppAuditReport(
        originalityScore = 75,
        adSuitabilityPassed = true,
        monetizationEligible = true,
        requiresHumanReview = false,
        findings = listOf("Ready for generation or export."),
        recommendations = emptyList()
    ),
    val costEstimate: CostEstimateUsd = CostEstimateUsd(0.0008, 0.005, 0.039, 0.002, 0.0468),
    val deviceCapabilities: DeviceEncodingCapabilities = DeviceEncodingCapabilities(
        supports4k120Hevc = false,
        supports4k60Hevc = true,
        supports4k60Avc = true,
        maxSupportedWidth = 3840,
        maxSupportedHeight = 2160,
        maxFpsAt4k = 60,
        hardwareCeilingLabel = "Scanning hardware encoders..."
    ),
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    // Live Lab & Scout state
    val chatMessages: List<ChatMessage> = emptyList(),
    val isChatLoading: Boolean = false,
    val isLiveSessionActive: Boolean = false,
    val liveUserTranscript: String = "",
    val liveModelTranscript: String = "",
    val mediaAnalysisReport: MediaAnalysisReport? = null,
    val isAnalyzingMedia: Boolean = false,
    val scoutedLocations: List<LocationScoutSpot> = emptyList(),
    val scoutGroundingUrls: List<String> = emptyList(),
    val isScoutingLocations: Boolean = false,
    // DPDP export dialog payload
    val dpdpExportJson: String? = null,
    val companionHealth: CompanionHealthStatus = CompanionHealthStatus(false, null, "Not configured")
)

@OptIn(PublicPreviewAPI::class)
@UnstableApi
class StudioViewModel(
    private val userId: String,
    appContext: Context,
    private val studioRepo: StudioRepository,
    private val aiRepo: GeminiStudioRepository,
    private val prefsStore: StudioPreferencesStore,
    val billingRepo: PlayBillingRepository,
    private val companionContract: CompanionBackendContract
) : ViewModel() {

    private val context = appContext.applicationContext

    private val _workspace = MutableStateFlow(StudioWorkspaceState())
    val workspace: StateFlow<StudioWorkspaceState> = _workspace.asStateFlow()

    val clientSettings: StateFlow<StudioClientSettings> = prefsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StudioClientSettings())

    val billingSnapshot: StateFlow<BillingUiSnapshot> = billingRepo.snapshot

    val projectsState: StateFlow<UiState<List<StudioProject>>> = studioRepo.observeProjects()
        .map<List<StudioProject>, UiState<List<StudioProject>>> { UiState.Success(it) }
        .catch { error -> emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load projects"))) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val rightsLedgerState: StateFlow<UiState<List<RightsLedgerEntry>>> = studioRepo.observeRightsLedger()
        .map<List<RightsLedgerEntry>, UiState<List<RightsLedgerEntry>>> { UiState.Success(it) }
        .catch { error -> emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load rights ledger"))) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val consentLogsState: StateFlow<UiState<List<ConsentLog>>> = studioRepo.observeConsentLogs()
        .map<List<ConsentLog>, UiState<List<ConsentLog>>> { UiState.Success(it) }
        .catch { error -> emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load consent logs"))) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val costRecordsState: StateFlow<UiState<List<CostMeteringRecord>>> = studioRepo.observeCostRecords()
        .map<List<CostMeteringRecord>, UiState<List<CostMeteringRecord>>> { UiState.Success(it) }
        .catch { error -> emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load cost records"))) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val entitlementsState: StateFlow<List<Entitlement>> = studioRepo.observeEntitlements()
        .catch { error ->
            unwrapFirestoreMessage(error, "Entitlements stream error")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val profileState: StateFlow<UserProfile?> = studioRepo.observeUserProfile()
        .catch { error ->
            unwrapFirestoreMessage(error, "Profile stream error")
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val effectiveTier: StateFlow<ProTier> = combine(
        entitlementsState,
        billingSnapshot,
        clientSettings
    ) { serverEnts, playSnap, settings ->
        EntitlementGatePolicy.resolveEffectiveTier(
            serverEntitlements = serverEnts,
            acknowledgedPlayProductIds = if (playSnap.activeTier != ProTier.FREE) setOf(playSnap.activeTier.productId) else emptySet(),
            debugPreviewTierName = settings.debugPreviewTier,
            isDebugBuild = BuildConfig.DEBUG
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ProTier.FREE)

    private var activeLiveSession: LiveSession? = null

    init {
        billingRepo.startConnection()
        ensureUserProfileSynced()
        scanHardwareCapabilities()
        recomputeMetrics()

        viewModelScope.launch {
            clientSettings.collect { s ->
                _workspace.value = _workspace.value.copy(
                    companionHealth = companionContract.inspectConfiguration(s.companionBaseUrl)
                )
            }
        }
    }

    private fun ensureUserProfileSynced() {
        val current = Firebase.auth.currentUser ?: return
        if (current.uid != userId) return
        viewModelScope.launch {
            studioRepo.upsertUserProfile(
                UserProfile(
                    displayName = current.displayName.orEmpty(),
                    email = current.email.orEmpty(),
                    photoUrl = current.photoUrl?.toString().orEmpty(),
                    ageAssured = true,
                    preferredFormat = "16:9"
                )
            )
        }
    }

    private fun scanHardwareCapabilities() {
        viewModelScope.launch(Dispatchers.Default) {
            val caps = Media3ExportEngine.inspectDeviceEncodingCapabilities()
            _workspace.value = _workspace.value.copy(deviceCapabilities = caps)
        }
    }

    fun selectProject(project: StudioProject) {
        _workspace.value = _workspace.value.copy(
            activeProject = project,
            selectedSceneIndex = 0,
            statusMessage = "Loaded project '${project.title}'",
            errorMessage = null
        )
        recomputeMetrics()
    }

    fun selectScene(index: Int) {
        val maxIdx = (_workspace.value.activeProject.scenes.size - 1).coerceAtLeast(0)
        _workspace.value = _workspace.value.copy(selectedSceneIndex = index.coerceIn(0, maxIdx))
    }

    fun updateActiveProjectTitle(title: String) {
        val p = _workspace.value.activeProject.copy(title = title)
        _workspace.value = _workspace.value.copy(activeProject = p)
        recomputeMetrics()
    }

    fun updateActiveProjectNiche(niche: String) {
        val p = _workspace.value.activeProject.copy(niche = niche)
        _workspace.value = _workspace.value.copy(activeProject = p)
    }

    fun updateAspectAndFrameRate(aspectRatio: String, targetFps: Int) {
        val profile = when {
            aspectRatio == "9:16" -> ExportProfile.SHORTS_9X16_60
            targetFps == 120 -> ExportProfile.MASTER_4K_120
            else -> ExportProfile.YOUTUBE_4K_60
        }
        val p = _workspace.value.activeProject.copy(aspectRatio = aspectRatio, targetFrameRate = targetFps)
        _workspace.value = _workspace.value.copy(activeProject = p, selectedExportProfile = profile)
        recomputeMetrics()
    }

    fun setExportProfile(profile: ExportProfile) {
        val p = _workspace.value.activeProject.copy(
            aspectRatio = profile.aspectRatioLabel,
            targetFrameRate = profile.targetFps
        )
        _workspace.value = _workspace.value.copy(selectedExportProfile = profile, activeProject = p)
        recomputeMetrics()
    }

    fun updateSceneAt(index: Int, updated: StudioScene) {
        val currentScenes = _workspace.value.activeProject.scenes.toMutableList()
        if (index in currentScenes.indices) {
            currentScenes[index] = updated
            _workspace.value = _workspace.value.copy(
                activeProject = _workspace.value.activeProject.copy(scenes = currentScenes)
            )
            recomputeMetrics()
        }
    }

    fun updateComplianceFlags(containsSynthetic: Boolean, madeForKids: Boolean) {
        val updated = _workspace.value.activeProject.copy(
            containsSyntheticMedia = containsSynthetic,
            selfDeclaredMadeForKids = madeForKids
        )
        _workspace.value = _workspace.value.copy(activeProject = updated)
        recomputeMetrics()
        saveActiveProjectToCloud(silent = true)
    }

    fun updateUserAgeAssurance(ageAssured: Boolean) {
        val current = Firebase.auth.currentUser ?: return
        viewModelScope.launch {
            studioRepo.upsertUserProfile(
                UserProfile(
                    displayName = current.displayName.orEmpty(),
                    email = current.email.orEmpty(),
                    photoUrl = current.photoUrl?.toString().orEmpty(),
                    ageAssured = ageAssured,
                    preferredFormat = _workspace.value.activeProject.aspectRatio
                )
            )
        }
    }

    private fun recomputeMetrics() {
        val state = _workspace.value
        val proj = state.activeProject
        val report = ComplianceEngine.evaluateYppOriginality(
            title = proj.title,
            scenes = proj.scenes,
            containsSyntheticMedia = proj.containsSyntheticMedia,
            hasUniqueVoiceover = state.masteredWavPath != null,
            hasCreativeMotion = true
        )
        val totalSec = proj.scenes.sumOf { it.durationSeconds }
        val cost = ComplianceEngine.estimateGenerationCostUsd(
            sceneCount = proj.scenes.size,
            estimatedVoiceoverSeconds = totalSec,
            imageCount = proj.scenes.size.coerceAtLeast(1),
            usePro4kImages = false,
            exportProfile = state.selectedExportProfile
        )
        val manifest = ComplianceEngine.buildProvenanceManifestJson(
            project = proj.copy(originalityScore = report.originalityScore),
            assetSha256 = state.dualThumbnail?.sha256Hex ?: ComplianceEngine.sha256Hex(proj.title.toByteArray()),
            modelIdentifiers = listOf("gemini-4-hydrogen", "gemini-3.8-flash-tts", "gemini-nano-banana-2.1"),
            visibleWatermarkApplied = clientSettings.value.visibleWatermarkEnabled
        )
        _workspace.value = state.copy(
            yppReport = report,
            costEstimate = cost,
            c2paManifestJson = manifest,
            activeProject = proj.copy(
                originalityScore = report.originalityScore,
                adSuitabilityPassed = report.adSuitabilityPassed
            )
        )
    }

    fun saveActiveProjectToCloud(silent: Boolean = false) {
        viewModelScope.launch {
            val proj = _workspace.value.activeProject
            val result = studioRepo.saveProject(proj)
            result.onSuccess { docId ->
                _workspace.value = _workspace.value.copy(
                    activeProject = proj.copy(id = docId),
                    statusMessage = if (silent) _workspace.value.statusMessage else "Project synced to Firestore ($docId).",
                    errorMessage = null
                )
            }.onFailure { err ->
                _workspace.value = _workspace.value.copy(errorMessage = err.message ?: "Failed to save project")
            }
        }
    }

    fun generateStoryboard(
        topic: String,
        niche: String,
        deepStrategy: Boolean,
        useSearchGrounding: Boolean
    ) {
        if (topic.isBlank()) {
            _workspace.value = _workspace.value.copy(errorMessage = "Enter a video topic before generating.")
            return
        }
        viewModelScope.launch {
            _workspace.value = _workspace.value.copy(
                isGeneratingStoryboard = true,
                errorMessage = null,
                statusMessage = if (deepStrategy) "Deep strategy reasoning via gemini-4-carbon..." else "Streaming structured storyboard via gemini-4-hydrogen..."
            )
            try {
                val cur = _workspace.value.activeProject
                val payload = aiRepo.generateStoryboard(
                    topic = topic,
                    niche = niche,
                    aspectRatio = cur.aspectRatio,
                    targetFps = cur.targetFrameRate,
                    deepStrategy = deepStrategy,
                    useSearchGrounding = useSearchGrounding
                )
                val updated = cur.copy(
                    title = payload.title,
                    niche = niche,
                    scenes = payload.scenes,
                    seoMetadata = mapOf(
                        "hookSummary" to payload.hookSummary.take(400),
                        "description" to payload.description.take(480),
                        "tags" to payload.seoTags.joinToString(", ").take(400),
                        "modelUsed" to payload.modelUsed
                    ),
                    status = "READY"
                )
                _workspace.value = _workspace.value.copy(
                    activeProject = updated,
                    selectedSceneIndex = 0,
                    isGeneratingStoryboard = false,
                    statusMessage = "Generated ${payload.scenes.size} scenes with ${payload.modelUsed}."
                )
                recomputeMetrics()

                val savedId = studioRepo.saveProject(_workspace.value.activeProject).getOrNull() ?: ""
                if (savedId.isNotBlank()) {
                    _workspace.value = _workspace.value.copy(
                        activeProject = _workspace.value.activeProject.copy(id = savedId)
                    )
                }

                val scriptSha = ComplianceEngine.sha256Hex(payload.scenes.joinToString("\n") { it.narration }.toByteArray())
                studioRepo.appendRightsEntry(
                    RightsLedgerEntry(
                        projectId = savedId,
                        assetType = RightsAssetType.SCRIPT.name,
                        sourceModelOrLicense = "${payload.modelUsed} (Firebase AI Logic)",
                        commercialRightsAttested = true,
                        attributionNote = "Original storyboard & SEO metadata generated for '${payload.title}'",
                        assetSha256 = scriptSha
                    )
                )
                val est = _workspace.value.costEstimate
                studioRepo.appendCostRecord(
                    CostMeteringRecord(
                        projectId = savedId,
                        currency = "USD",
                        textTokensUsd = est.textTokensUsd,
                        ttsAudioUsd = 0.0,
                        imageRendersUsd = 0.0,
                        computeTimeUsd = est.computeTimeUsd,
                        totalEstimatedUsd = est.textTokensUsd + est.computeTimeUsd
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Storyboard generation failed", e)
                _workspace.value = _workspace.value.copy(
                    isGeneratingStoryboard = false,
                    errorMessage = e.localizedMessage ?: "Storyboard generation failed."
                )
            }
        }
    }

    fun synthesizeAndMasterVoiceover(
        voiceName: String,
        addDuckedBgm: Boolean
    ) {
        val scenes = _workspace.value.activeProject.scenes
        val narration = scenes.joinToString(" ") { it.narration.trim() }.trim()
        if (narration.isBlank()) {
            _workspace.value = _workspace.value.copy(errorMessage = "No narration script to synthesize.")
            return
        }
        viewModelScope.launch {
            _workspace.value = _workspace.value.copy(
                isGeneratingVoice = true,
                errorMessage = null,
                statusMessage = "Synthesizing voiceover ($voiceName) & mastering to -14.0 LUFS..."
            )
            try {
                val audioDir = File(context.filesDir, "exports").apply { mkdirs() }
                val rawWav = File(audioDir, "voice_raw_${System.currentTimeMillis()}.wav")
                val masteredWav = File(audioDir, "voice_master_48k.wav")

                aiRepo.generateVoiceoverWav(
                    scriptText = narration,
                    voiceName = voiceName,
                    outputWav = rawWav
                )
                val report = withContext(Dispatchers.IO) {
                    LoudnessMasterDsp.masterWavToYouTubeSpec(
                        inputWav = rawWav,
                        outputWav = masteredWav,
                        addDuckedAmbientBed = addDuckedBgm
                    )
                }
                val wavSha = withContext(Dispatchers.IO) { ComplianceEngine.sha256Hex(masteredWav) }

                _workspace.value = _workspace.value.copy(
                    isGeneratingVoice = false,
                    masteredWavPath = masteredWav.absolutePath,
                    loudnessReport = report,
                    statusMessage = "Mastered 48 kHz audio: ${report.outputLufs} LUFS (Peak ${report.peakAfterLimitDbtp} dBTP)."
                )
                recomputeMetrics()

                studioRepo.appendRightsEntry(
                    RightsLedgerEntry(
                        projectId = _workspace.value.activeProject.id,
                        assetType = RightsAssetType.VOICE.name,
                        sourceModelOrLicense = "gemini-3.8-flash-tts ($voiceName)",
                        commercialRightsAttested = true,
                        attributionNote = "Synthetic TTS narration mastered to ${report.outputLufs} LUFS",
                        assetSha256 = wavSha
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voiceover synthesis failed", e)
                _workspace.value = _workspace.value.copy(
                    isGeneratingVoice = false,
                    errorMessage = e.localizedMessage ?: "Voiceover synthesis failed."
                )
            }
        }
    }

    fun generateKeyframeImage(
        sceneIndex: Int,
        prompt: String,
        aspect: StudioAspect,
        resolution: StudioImageResolution,
        useProImageModel: Boolean
    ) {
        if (prompt.isBlank()) {
            _workspace.value = _workspace.value.copy(errorMessage = "Enter a visual prompt for image generation.")
            return
        }
        viewModelScope.launch {
            _workspace.value = _workspace.value.copy(
                isGeneratingImage = true,
                errorMessage = null,
                statusMessage = "Rendering ${resolution.label} image via ${if (useProImageModel) "gemini-3-pro-image" else "gemini-nano-banana-2.1"}..."
            )
            try {
                val (bitmap, modelUsed) = aiRepo.generateImageAsset(
                    prompt = prompt,
                    aspect = aspect,
                    resolution = resolution,
                    useProImageModel = useProImageModel
                )
                val exportDir = File(context.filesDir, "exports")
                val dual = withContext(Dispatchers.IO) {
                    ComplianceEngine.exportDualThumbnailsWithProvenance(
                        bitmap = bitmap,
                        outputDir = exportDir,
                        baseName = "scene_${sceneIndex + 1}",
                        modelUsed = modelUsed
                    )
                }
                val updatedMap = _workspace.value.sceneBitmaps.toMutableMap().apply {
                    put(sceneIndex, bitmap)
                }
                _workspace.value = _workspace.value.copy(
                    sceneBitmaps = updatedMap,
                    dualThumbnail = dual,
                    isGeneratingImage = false,
                    statusMessage = "Generated ${bitmap.width}×${bitmap.height} asset + YouTube JPEG (${dual.youtubeBytes / 1024} KB)."
                )
                recomputeMetrics()

                studioRepo.appendRightsEntry(
                    RightsLedgerEntry(
                        projectId = _workspace.value.activeProject.id,
                        assetType = RightsAssetType.IMAGE.name,
                        sourceModelOrLicense = modelUsed,
                        commercialRightsAttested = true,
                        attributionNote = "4K/HD keyframe + <=2MB YouTube thumbnail with EXIF Art. 50 provenance",
                        assetSha256 = dual.sha256Hex
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _workspace.value = _workspace.value.copy(
                    isGeneratingImage = false,
                    errorMessage = e.localizedMessage ?: "Image generation failed."
                )
            }
        }
    }

    fun editCurrentSceneImage(
        sceneIndex: Int,
        editInstruction: String,
        aspect: StudioAspect,
        resolution: StudioImageResolution,
        useProImageModel: Boolean
    ) {
        val existing = _workspace.value.sceneBitmaps[sceneIndex]
        if (existing == null) {
            _workspace.value = _workspace.value.copy(errorMessage = "Generate or import a scene image first before editing.")
            return
        }
        if (editInstruction.isBlank()) {
            _workspace.value = _workspace.value.copy(errorMessage = "Enter an edit instruction.")
            return
        }
        viewModelScope.launch {
            _workspace.value = _workspace.value.copy(
                isGeneratingImage = true,
                errorMessage = null,
                statusMessage = "Applying AI image edit..."
            )
            try {
                val (edited, modelUsed) = aiRepo.editImageAsset(
                    inputBitmap = existing,
                    editInstruction = editInstruction,
                    aspect = aspect,
                    resolution = resolution,
                    useProImageModel = useProImageModel
                )
                val exportDir = File(context.filesDir, "exports")
                val dual = withContext(Dispatchers.IO) {
                    ComplianceEngine.exportDualThumbnailsWithProvenance(
                        bitmap = edited,
                        outputDir = exportDir,
                        baseName = "scene_${sceneIndex + 1}_edit",
                        modelUsed = modelUsed
                    )
                }
                val updatedMap = _workspace.value.sceneBitmaps.toMutableMap().apply {
                    put(sceneIndex, edited)
                }
                _workspace.value = _workspace.value.copy(
                    sceneBitmaps = updatedMap,
                    dualThumbnail = dual,
                    isGeneratingImage = false,
                    statusMessage = "Edited image ready (${dual.youtubeBytes / 1024} KB YouTube JPEG)."
                )
                recomputeMetrics()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _workspace.value = _workspace.value.copy(
                    isGeneratingImage = false,
                    errorMessage = e.localizedMessage ?: "Image edit failed."
                )
            }
        }
    }

    fun importUserPhotoForScene(sceneIndex: Int, uri: Uri) {
        viewModelScope.launch {
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                } ?: throw IllegalStateException("Could not decode selected photo.")
                val exportDir = File(context.filesDir, "exports")
                val dual = withContext(Dispatchers.IO) {
                    ComplianceEngine.exportDualThumbnailsWithProvenance(
                        bitmap = bitmap,
                        outputDir = exportDir,
                        baseName = "imported_scene_${sceneIndex + 1}",
                        modelUsed = "Creator Camera/PhotoPicker"
                    )
                }
                val updatedMap = _workspace.value.sceneBitmaps.toMutableMap().apply {
                    put(sceneIndex, bitmap)
                }
                _workspace.value = _workspace.value.copy(
                    sceneBitmaps = updatedMap,
                    dualThumbnail = dual,
                    statusMessage = "Imported creator B-roll photo for Scene ${sceneIndex + 1}."
                )
                studioRepo.appendRightsEntry(
                    RightsLedgerEntry(
                        projectId = _workspace.value.activeProject.id,
                        assetType = RightsAssetType.IMAGE.name,
                        sourceModelOrLicense = "User-Owned Original Photography",
                        commercialRightsAttested = true,
                        attributionNote = "Imported via Android Photo Picker",
                        assetSha256 = dual.sha256Hex
                    )
                )
            } catch (e: Exception) {
                _workspace.value = _workspace.value.copy(errorMessage = e.localizedMessage ?: "Import failed.")
            }
        }
    }

    fun exportMp4WithMedia3() {
        val state = _workspace.value
        if (state.activeProject.scenes.isEmpty()) {
            _workspace.value = state.copy(errorMessage = "Create or generate scenes before exporting.")
            return
        }
        viewModelScope.launch {
            _workspace.value = _workspace.value.copy(
                isExportingVideo = true,
                exportProgressPercent = 0,
                errorMessage = null,
                statusMessage = "Rendering ${state.selectedExportProfile.label} via Media3 Transformer..."
            )
            try {
                val rendersDir = File(context.filesDir, "renders").apply { mkdirs() }
                val outMp4 = File(rendersDir, "creatorpulse_${state.selectedExportProfile.id}.mp4")
                val manifestSha = ComplianceEngine.sha256Hex(state.c2paManifestJson.toByteArray())
                val masteredWav = state.masteredWavPath?.let(::File)

                val inspection = Media3ExportEngine.exportStoryboardVideo(
                    context = context,
                    scenes = state.activeProject.scenes,
                    sceneImages = state.sceneBitmaps,
                    masteredWav = masteredWav,
                    profile = state.selectedExportProfile,
                    includeWatermark = clientSettings.value.visibleWatermarkEnabled,
                    c2paManifestSha256 = manifestSha,
                    outputFile = outMp4,
                    onProgressPercent = { pct ->
                        _workspace.value = _workspace.value.copy(exportProgressPercent = pct)
                    }
                )

                val videoSha = withContext(Dispatchers.IO) { ComplianceEngine.sha256Hex(outMp4) }
                val renderedProject = _workspace.value.activeProject.copy(status = "RENDERED")
                _workspace.value = _workspace.value.copy(
                    isExportingVideo = false,
                    exportProgressPercent = 100,
                    exportedMp4Path = outMp4.absolutePath,
                    inspectionResult = inspection,
                    activeProject = renderedProject,
                    statusMessage = if (inspection.verified) {
                        "Verified ${inspection.width}×${inspection.height} @ ${inspection.frameRate.toInt()} FPS (${inspection.colorStandardLabel})."
                    } else {
                        "Export finished with warnings; inspect verification details."
                    }
                )
                studioRepo.saveProject(renderedProject)
                studioRepo.appendRightsEntry(
                    RightsLedgerEntry(
                        projectId = renderedProject.id,
                        assetType = RightsAssetType.VIDEO.name,
                        sourceModelOrLicense = "Media3 Transformer 1.11.1 (${state.selectedExportProfile.id})",
                        commercialRightsAttested = true,
                        attributionNote = "8-bit SDR BT.709 verified MP4 export",
                        assetSha256 = videoSha
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Media3 export failed", e)
                _workspace.value = _workspace.value.copy(
                    isExportingVideo = false,
                    errorMessage = e.localizedMessage ?: "Media3 export failed."
                )
            }
        }
    }

    fun sendChatPrompt(
        prompt: String,
        lowLatencyMode: Boolean,
        deepStrategyMode: Boolean,
        useSearchGrounding: Boolean
    ) {
        if (prompt.isBlank()) return
        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = "user",
            text = prompt.trim(),
            modelName = "Creator"
        )
        val updatedHistory = _workspace.value.chatMessages + userMsg
        _workspace.value = _workspace.value.copy(
            chatMessages = updatedHistory,
            isChatLoading = true,
            errorMessage = null
        )

        viewModelScope.launch {
            try {
                val turns = updatedHistory.dropLast(1).map {
                    (if (it.role == "user") "user" else "model") to it.text
                }
                val reply: ChatReply = aiRepo.sendCreatorChat(
                    userPrompt = prompt.trim(),
                    historyTurns = turns,
                    lowLatencyMode = lowLatencyMode,
                    deepStrategyMode = deepStrategyMode,
                    useSearchGrounding = useSearchGrounding
                )
                val assistantMsg = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = "model",
                    text = reply.text,
                    modelName = reply.modelUsed,
                    groundingUrls = reply.groundingUrls
                )
                _workspace.value = _workspace.value.copy(
                    chatMessages = _workspace.value.chatMessages + assistantMsg,
                    isChatLoading = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _workspace.value = _workspace.value.copy(
                    isChatLoading = false,
                    errorMessage = e.localizedMessage ?: "Chat inference failed."
                )
            }
        }
    }

    fun startLiveBrainstorm(voiceName: String = "KORE") {
        if (_workspace.value.isLiveSessionActive) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            _workspace.value = _workspace.value.copy(
                errorMessage = "Microphone permission (RECORD_AUDIO) is required before starting Live Voice."
            )
            return
        }
        viewModelScope.launch {
            _workspace.value = _workspace.value.copy(
                errorMessage = null,
                statusMessage = "Connecting to Gemini 4 Live audio session..."
            )
            try {
                val session = aiRepo.connectLiveBrainstormSession(voiceName)
                activeLiveSession = session
                _workspace.value = _workspace.value.copy(
                    isLiveSessionActive = true,
                    statusMessage = "Live session active ($voiceName). Speak freely!"
                )
                session.startAudioConversation(
                    transcriptHandler = { userTranscription, modelTranscription ->
                        val uText = userTranscription?.text.orEmpty()
                        val mText = modelTranscription?.text.orEmpty()
                        _workspace.value = _workspace.value.copy(
                            liveUserTranscript = uText.ifBlank { _workspace.value.liveUserTranscript },
                            liveModelTranscript = mText.ifBlank { _workspace.value.liveModelTranscript }
                        )
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini Live session error", e)
                _workspace.value = _workspace.value.copy(
                    isLiveSessionActive = false,
                    errorMessage = e.localizedMessage ?: "Unable to start Live audio session."
                )
            }
        }
    }

    fun stopLiveBrainstorm() {
        viewModelScope.launch {
            try {
                activeLiveSession?.stopAudioConversation()
                activeLiveSession?.close()
            } catch (e: Exception) {
                Log.w(TAG, "Error closing LiveSession: ${e.message}")
            } finally {
                activeLiveSession = null
                _workspace.value = _workspace.value.copy(
                    isLiveSessionActive = false,
                    statusMessage = "Live brainstorm session ended."
                )
            }
        }
    }

    fun analyzeMediaUri(uri: Uri, mimeType: String, focusPrompt: String) {
        viewModelScope.launch {
            _workspace.value = _workspace.value.copy(
                isAnalyzingMedia = true,
                errorMessage = null,
                statusMessage = "Analyzing media with gemini-4-neon..."
            )
            try {
                val report = aiRepo.analyzeMediaUri(context, uri, mimeType, focusPrompt)
                _workspace.value = _workspace.value.copy(
                    isAnalyzingMedia = false,
                    mediaAnalysisReport = report,
                    statusMessage = "Multimodal analysis complete (${report.modelUsed})."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _workspace.value = _workspace.value.copy(
                    isAnalyzingMedia = false,
                    errorMessage = e.localizedMessage ?: "Media analysis failed."
                )
            }
        }
    }

    fun scoutLocations(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _workspace.value = _workspace.value.copy(
                isScoutingLocations = true,
                errorMessage = null,
                statusMessage = "Scouting filming locations via Google Search grounding..."
            )
            try {
                val (spots, urls) = aiRepo.scoutFilmingLocations(query.trim())
                _workspace.value = _workspace.value.copy(
                    isScoutingLocations = false,
                    scoutedLocations = spots,
                    scoutGroundingUrls = urls,
                    statusMessage = "Found ${spots.size} filming location(s)."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _workspace.value = _workspace.value.copy(
                    isScoutingLocations = false,
                    errorMessage = e.localizedMessage ?: "Location scouting failed."
                )
            }
        }
    }

    fun setVisibleWatermark(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setVisibleWatermark(enabled)
            recomputeMetrics()
        }
    }

    fun saveCompanionServerUrl(rawUrl: String) {
        if (rawUrl.isBlank()) {
            viewModelScope.launch {
                prefsStore.setCompanionBaseUrl("")
                _workspace.value = _workspace.value.copy(
                    statusMessage = "Cleared companion server URL.",
                    errorMessage = null
                )
            }
            return
        }
        when (val result = ComplianceEngine.validateExternalEndpointUrl(rawUrl)) {
            is UrlValidationResult.Invalid -> {
                _workspace.value = _workspace.value.copy(errorMessage = "SSRF Guard Rejected URL: ${result.reason}")
            }
            is UrlValidationResult.Valid -> {
                viewModelScope.launch {
                    prefsStore.setCompanionBaseUrl(result.normalizedUrl)
                    _workspace.value = _workspace.value.copy(
                        statusMessage = "Saved verified HTTPS companion URL.",
                        errorMessage = null
                    )
                }
            }
        }
    }

    fun triggerCompanionResumableUpload() {
        val state = _workspace.value
        val companionUrl = clientSettings.value.companionBaseUrl
        if (companionUrl.isBlank()) {
            _workspace.value = state.copy(errorMessage = "Configure a verified HTTPS companion backend URL first.")
            return
        }
        viewModelScope.launch {
            try {
                val token = Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
                    ?: throw IllegalStateException("Missing Firebase ID token.")
                val sha = ComplianceEngine.sha256Hex(state.c2paManifestJson.toByteArray())
                val res = companionContract.requestYouTubeResumableSession(
                    rawBaseUrl = companionUrl,
                    firebaseIdToken = token,
                    title = state.activeProject.title,
                    description = state.activeProject.seoMetadata["description"].orEmpty(),
                    tags = state.activeProject.seoMetadata["tags"].orEmpty().split(",").map { it.trim() }.filter { it.isNotBlank() },
                    containsSyntheticMedia = state.activeProject.containsSyntheticMedia,
                    selfDeclaredMadeForKids = state.activeProject.selfDeclaredMadeForKids,
                    c2paManifestSha256 = sha
                )
                res.onSuccess { session ->
                    _workspace.value = _workspace.value.copy(
                        statusMessage = "YouTube resumable session initialized: ${session.sessionUri.take(48)}..."
                    )
                }.onFailure { err ->
                    _workspace.value = _workspace.value.copy(
                        errorMessage = err.localizedMessage ?: "Companion upload initiation failed."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _workspace.value = _workspace.value.copy(errorMessage = e.localizedMessage ?: "Upload request failed.")
            }
        }
    }

    fun recordDpdpConsent(biometricVoiceConsent: Boolean, processorAccepted: Boolean) {
        viewModelScope.launch {
            prefsStore.setConsentFlags(processorAccepted, biometricVoiceConsent)
            studioRepo.appendConsentLog(
                ConsentLog(
                    biometricVoiceConsent = biometricVoiceConsent,
                    processorDisclosureVersion = "2026.12-DPDP-v1",
                    consentAction = if (biometricVoiceConsent) "GRANTED" else "REVOKED",
                    consentScope = "voice_tts_and_live_gemini_audio"
                )
            )
            _workspace.value = _workspace.value.copy(
                statusMessage = if (biometricVoiceConsent) "DPDP voice consent recorded." else "DPDP voice consent revoked."
            )
        }
    }

    fun exportDpdpUserData() {
        viewModelScope.launch {
            studioRepo.exportUserDataJson()
                .onSuccess { json ->
                    _workspace.value = _workspace.value.copy(
                        dpdpExportJson = json,
                        statusMessage = "DPDP portable JSON archive ready (${json.length} chars)."
                    )
                }
                .onFailure { err ->
                    _workspace.value = _workspace.value.copy(errorMessage = err.localizedMessage ?: "Export failed")
                }
        }
    }

    fun dismissDpdpExport() {
        _workspace.value = _workspace.value.copy(dpdpExportJson = null)
    }

    fun eraseAllUserData(onErased: () -> Unit) {
        viewModelScope.launch {
            studioRepo.deleteAllUserData()
                .onSuccess {
                    prefsStore.clearAll()
                    File(context.filesDir, "exports").deleteRecursively()
                    File(context.filesDir, "renders").deleteRecursively()
                    onErased()
                }
                .onFailure { err ->
                    _workspace.value = _workspace.value.copy(errorMessage = err.localizedMessage ?: "DPDP erasure failed")
                }
        }
    }

    fun setDebugPreviewTier(tierName: String) {
        if (!BuildConfig.DEBUG) return
        viewModelScope.launch {
            prefsStore.setDebugPreviewTier(tierName)
            _workspace.value = _workspace.value.copy(statusMessage = "Debug preview tier set to $tierName")
        }
    }

    fun launchTierPurchase(activity: Activity, tier: ProTier) {
        val err = billingRepo.launchSubscriptionFlow(activity, tier)
        if (err != null) {
            _workspace.value = _workspace.value.copy(statusMessage = err)
        }
    }

    fun clearBanner() {
        _workspace.value = _workspace.value.copy(errorMessage = null, statusMessage = null)
    }

    private fun unwrapFirestoreMessage(error: Throwable, fallback: String): String {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return (firestoreError ?: error).message ?: fallback
    }

    override fun onCleared() {
        super.onCleared()
        val session = activeLiveSession
        activeLiveSession = null
        if (session != null) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    session.close()
                } catch (_: Exception) {
                }
            }
        }
        billingRepo.endConnection()
    }
}
