package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val ageAssured: Boolean = false,
    val preferredFormat: String = "16:9",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        if (displayName.isNotBlank()) put("displayName", displayName.take(120))
        if (email.length >= 3) put("email", email.take(254))
        if (photoUrl.isNotBlank()) put("photoUrl", photoUrl.take(2048))
        put("ageAssured", ageAssured)
        put("preferredFormat", if (preferredFormat == "9:16") "9:16" else "16:9")
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        if (displayName.isNotBlank()) put("displayName", displayName.take(120))
        if (email.length >= 3) put("email", email.take(254))
        if (photoUrl.isNotBlank()) put("photoUrl", photoUrl.take(2048))
        put("ageAssured", ageAssured)
        put("preferredFormat", if (preferredFormat == "9:16") "9:16" else "16:9")
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class StudioScene(
    val index: Int = 0,
    val title: String = "",
    val narration: String = "",
    val visualPrompt: String = "",
    val captionOverlay: String = "",
    val durationSeconds: Int = 6,
    val shotType: String = "WIDE_ESTABLISHING",
    val musicMood: String = "Ambient Synth"
) {
    fun toMap(): Map<String, Any> = mapOf(
        "index" to index,
        "title" to title.take(120),
        "narration" to narration.take(1500),
        "visualPrompt" to visualPrompt.take(800),
        "captionOverlay" to captionOverlay.take(140),
        "durationSeconds" to durationSeconds.coerceIn(2, 60),
        "shotType" to shotType.take(40),
        "musicMood" to musicMood.take(60)
    )
}

@Keep
@IgnoreExtraProperties
data class StudioProject(
    @DocumentId val id: String = "",
    val title: String = "",
    val niche: String = "Tech & Creator Economy",
    val aspectRatio: String = "16:9",
    val targetFrameRate: Int = 120,
    val scenes: List<StudioScene> = emptyList(),
    val seoMetadata: Map<String, String> = emptyMap(),
    val containsSyntheticMedia: Boolean = true,
    val selfDeclaredMadeForKids: Boolean = false,
    val originalityScore: Int = 0,
    val adSuitabilityPassed: Boolean = true,
    val status: String = "DRAFT",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("title", title.ifBlank { "Untitled 4K Production" }.take(200))
        put("niche", niche.ifBlank { "General" }.take(100))
        put("aspectRatio", if (aspectRatio == "9:16") "9:16" else "16:9")
        put("targetFrameRate", if (targetFrameRate == 60) 60 else 120)
        put("scenes", scenes.take(200).map { it.toMap() })
        if (seoMetadata.isNotEmpty()) {
            put(
                "seoMetadata",
                seoMetadata.entries.take(20).associate { (k, v) ->
                    k.take(40) to v.take(500)
                }
            )
        }
        put("containsSyntheticMedia", containsSyntheticMedia)
        put("selfDeclaredMadeForKids", selfDeclaredMadeForKids)
        put("originalityScore", originalityScore.coerceIn(0, 100))
        put("adSuitabilityPassed", adSuitabilityPassed)
        put(
            "status",
            status.takeIf {
                it in setOf("DRAFT", "GENERATING", "READY", "RENDERED", "PUBLISHED", "ARCHIVED")
            } ?: "DRAFT"
        )
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        put("title", title.ifBlank { "Untitled 4K Production" }.take(200))
        put("niche", niche.ifBlank { "General" }.take(100))
        put("aspectRatio", if (aspectRatio == "9:16") "9:16" else "16:9")
        put("targetFrameRate", if (targetFrameRate == 60) 60 else 120)
        put("scenes", scenes.take(200).map { it.toMap() })
        if (seoMetadata.isNotEmpty()) {
            put(
                "seoMetadata",
                seoMetadata.entries.take(20).associate { (k, v) ->
                    k.take(40) to v.take(500)
                }
            )
        }
        put("containsSyntheticMedia", containsSyntheticMedia)
        put("selfDeclaredMadeForKids", selfDeclaredMadeForKids)
        put("originalityScore", originalityScore.coerceIn(0, 100))
        put("adSuitabilityPassed", adSuitabilityPassed)
        put(
            "status",
            status.takeIf {
                it in setOf("DRAFT", "GENERATING", "READY", "RENDERED", "PUBLISHED", "ARCHIVED")
            } ?: "DRAFT"
        )
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

enum class RightsAssetType { SCRIPT, VOICE, IMAGE, MUSIC, VIDEO }

@Keep
@IgnoreExtraProperties
data class RightsLedgerEntry(
    @DocumentId val id: String = "",
    val projectId: String = "",
    val assetType: String = RightsAssetType.SCRIPT.name,
    val sourceModelOrLicense: String = "",
    val commercialRightsAttested: Boolean = true,
    val attributionNote: String = "",
    val assetSha256: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        if (projectId.isNotBlank()) put("projectId", projectId.take(128))
        put(
            "assetType",
            assetType.takeIf { it in RightsAssetType.entries.map { t -> t.name } }
                ?: RightsAssetType.SCRIPT.name
        )
        put("sourceModelOrLicense", sourceModelOrLicense.ifBlank { "Firebase AI Logic" }.take(300))
        put("commercialRightsAttested", commercialRightsAttested)
        if (attributionNote.isNotBlank()) put("attributionNote", attributionNote.take(500))
        if (assetSha256.length == 64 && assetSha256.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }) {
            put("assetSha256", assetSha256.lowercase())
        }
        put("createdAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class ConsentLog(
    @DocumentId val id: String = "",
    val biometricVoiceConsent: Boolean = false,
    val processorDisclosureVersion: String = "2026.12-DPDP-v1",
    val consentAction: String = "GRANTED",
    val consentScope: String = "voice_tts_and_live_gemini_audio",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("biometricVoiceConsent", biometricVoiceConsent)
        put("processorDisclosureVersion", processorDisclosureVersion.ifBlank { "2026.12-DPDP-v1" }.take(64))
        put(
            "consentAction",
            consentAction.takeIf { it in setOf("GRANTED", "REVOKED", "UPDATED") } ?: "UPDATED"
        )
        if (consentScope.isNotBlank()) put("consentScope", consentScope.take(128))
        put("createdAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class CostMeteringRecord(
    @DocumentId val id: String = "",
    val projectId: String = "",
    val currency: String = "USD",
    val textTokensUsd: Double = 0.0,
    val ttsAudioUsd: Double = 0.0,
    val imageRendersUsd: Double = 0.0,
    val computeTimeUsd: Double = 0.0,
    val totalEstimatedUsd: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        if (projectId.isNotBlank()) put("projectId", projectId.take(128))
        put("currency", "USD")
        put("textTokensUsd", textTokensUsd.coerceIn(0.0, 1000.0))
        put("ttsAudioUsd", ttsAudioUsd.coerceIn(0.0, 1000.0))
        put("imageRendersUsd", imageRendersUsd.coerceIn(0.0, 1000.0))
        put("computeTimeUsd", computeTimeUsd.coerceIn(0.0, 1000.0))
        put("totalEstimatedUsd", totalEstimatedUsd.coerceIn(0.0, 4000.0))
        put("createdAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class Entitlement(
    @DocumentId val id: String = "",
    val tier: String = "FREE",
    val active: Boolean = false,
    @ServerTimestamp val verifiedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MediaJob(
    @DocumentId val id: String = "",
    val status: String = "IDLE",
    val outputPath: String = ""
)

data class StoryboardPayload(
    val title: String,
    val hookSummary: String,
    val seoTags: List<String>,
    val description: String,
    val scenes: List<StudioScene>,
    val modelUsed: String,
    val groundingSources: List<String> = emptyList()
)

data class CostEstimateUsd(
    val textTokensUsd: Double,
    val ttsAudioUsd: Double,
    val imageRendersUsd: Double,
    val computeTimeUsd: Double,
    val totalEstimatedUsd: Double
)

data class YppAuditReport(
    val originalityScore: Int,
    val adSuitabilityPassed: Boolean,
    val monetizationEligible: Boolean,
    val requiresHumanReview: Boolean,
    val findings: List<String>,
    val recommendations: List<String>
)

enum class ExportProfile(
    val id: String,
    val label: String,
    val width: Int,
    val height: Int,
    val targetFps: Int,
    val decimateFrom120: Boolean,
    val targetBitrateBps: Int,
    val aspectRatioLabel: String
) {
    MASTER_4K_120(
        id = "master_4k_120",
        label = "Master 4K @ 120 FPS (8-bit SDR)",
        width = 3840,
        height = 2160,
        targetFps = 120,
        decimateFrom120 = false,
        targetBitrateBps = 68_000_000,
        aspectRatioLabel = "16:9"
    ),
    YOUTUBE_4K_60(
        id = "youtube_4k_60",
        label = "YouTube Delivery 4K @ 60 FPS (2:1 Decimated)",
        width = 3840,
        height = 2160,
        targetFps = 60,
        decimateFrom120 = true,
        targetBitrateBps = 58_000_000,
        aspectRatioLabel = "16:9"
    ),
    SHORTS_9X16_60(
        id = "shorts_9x16_60",
        label = "YouTube Shorts 1080×1920 @ 60 FPS",
        width = 1080,
        height = 1920,
        targetFps = 60,
        decimateFrom120 = true,
        targetBitrateBps = 18_000_000,
        aspectRatioLabel = "9:16"
    )
}

data class DeviceEncodingCapabilities(
    val supports4k120Hevc: Boolean,
    val supports4k60Hevc: Boolean,
    val supports4k60Avc: Boolean,
    val maxSupportedWidth: Int,
    val maxSupportedHeight: Int,
    val maxFpsAt4k: Int,
    val hardwareCeilingLabel: String
)

data class MediaInspectionResult(
    val verified: Boolean,
    val filePath: String,
    val fileSizeBytes: Long,
    val width: Int,
    val height: Int,
    val frameRate: Float,
    val colorStandardLabel: String,
    val isEightBitSdrBt709: Boolean,
    val audioSampleRateHz: Int,
    val audioChannelCount: Int,
    val notes: List<String>
)

data class ChatMessage(
    val id: String,
    val role: String,
    val text: String,
    val modelName: String,
    val groundingUrls: List<String> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis()
)

data class LocationScoutSpot(
    val name: String,
    val city: String,
    val latitude: Double,
    val longitude: Double,
    val goldenHourNotes: String,
    val permitChecklist: String
)

enum class ProTier(
    val productId: String,
    val title: String,
    val fallbackPriceUsd: String,
    val summary: String
) {
    FREE(
        productId = "free_tier",
        title = "Studio Starter",
        fallbackPriceUsd = "$0.00 / mo",
        summary = "On-device 60 FPS SDR renders, storyboard drafting, local LUFS mastering."
    ),
    CREATOR_PRO(
        productId = "creatorpulse_pro_monthly",
        title = "CreatorPulse Pro",
        fallbackPriceUsd = "$19.99 / mo",
        summary = "4K 120 FPS Master + 2:1 YouTube 60 FPS export, Art. 50 C2PA manifests, 4K Nano Banana thumbnails."
    ),
    STUDIO_TEAM(
        productId = "creatorpulse_studio_annual",
        title = "Studio Team Annual",
        fallbackPriceUsd = "$179.99 / yr",
        summary = "Full YPP compliance ledger, multi-channel SEO packs, priority companion cloud upload pipeline."
    )
}

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
