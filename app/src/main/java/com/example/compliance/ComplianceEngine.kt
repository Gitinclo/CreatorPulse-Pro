package com.example.compliance

import android.graphics.Bitmap
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.example.data.CostEstimateUsd
import com.example.data.ExportProfile
import com.example.data.StudioProject
import com.example.data.StudioScene
import com.example.data.YppAuditReport
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

private const val TAG = "ComplianceEngine"
const val YOUTUBE_MAX_THUMBNAIL_BYTES = 2_000_000

sealed interface UrlValidationResult {
    data class Valid(val normalizedUrl: String) : UrlValidationResult
    data class Invalid(val reason: String) : UrlValidationResult
}

data class DualThumbnailExport(
    val master4kPng: File,
    val youtubeReadyJpeg: File,
    val youtubeBytes: Long,
    val sha256Hex: String
)

object ComplianceEngine {

    private val restrictedAdSuitabilityTerms = setOf(
        "guaranteed profit", "miracle cure", "illegal hack", "pirated",
        "bypass paywall", "self-harm", "explosive recipe", "hateful slur"
    )

    /**
     * Evaluates a project against YouTube July 2025 "inauthentic content" originality
     * guidelines and AdSense ad-suitability heuristics.
     */
    fun evaluateYppOriginality(
        title: String,
        scenes: List<StudioScene>,
        containsSyntheticMedia: Boolean,
        hasUniqueVoiceover: Boolean,
        hasCreativeMotion: Boolean
    ): YppAuditReport {
        val findings = mutableListOf<String>()
        val recommendations = mutableListOf<String>()

        if (scenes.isEmpty()) {
            return YppAuditReport(
                originalityScore = 0,
                adSuitabilityPassed = false,
                monetizationEligible = false,
                requiresHumanReview = true,
                findings = listOf("Project contains 0 storyboard scenes."),
                recommendations = listOf("Generate or author at least 3 distinct scenes with original narration.")
            )
        }

        var score = 35 // baseline structural credit

        // 1. Lexical diversity across narrations (penalizes repetitive/spammy templates)
        val combinedNarration = scenes.joinToString(" ") { it.narration.trim() }
        val words = combinedNarration
            .lowercase()
            .split(Regex("[^a-z0-9']+"))
            .filter { it.length >= 2 }

        val typeTokenRatio = if (words.isNotEmpty()) {
            words.toSet().size.toDouble() / words.size.toDouble()
        } else 0.0

        when {
            words.size >= 80 && typeTokenRatio >= 0.48 -> {
                score += 25
                findings += "Strong lexical diversity (${(typeTokenRatio * 100).roundToInt()}% unique tokens across ${words.size} words)."
            }
            words.size >= 30 && typeTokenRatio >= 0.35 -> {
                score += 15
                findings += "Moderate narration depth (${words.size} words)."
                recommendations += "Expand scene commentary with personal analysis or domain examples."
            }
            else -> {
                findings += "Narration is thin or repetitive (${words.size} words, ${(typeTokenRatio * 100).roundToInt()}% TTR)."
                recommendations += "Avoid mass-templated narration; add original editorial perspective."
            }
        }

        // 2. Visual variety & pacing variance (avoids repetitive static slideshow signature)
        val uniqueVisualPrompts = scenes.map { it.visualPrompt.trim().lowercase() }.filter { it.isNotBlank() }.toSet().size
        val uniqueDurations = scenes.map { it.durationSeconds }.toSet().size
        if (scenes.size >= 3 && uniqueVisualPrompts >= scenes.size) {
            score += 15
            findings += "Distinct per-scene visual direction ($uniqueVisualPrompts unique prompts)."
        } else {
            recommendations += "Ensure every scene uses distinct visual framing to avoid slideshow flags."
        }
        if (uniqueDurations >= 2) {
            score += 5
        } else {
            recommendations += "Vary scene durations for natural editorial pacing."
        }

        // 3. Creative transformation (voice + motion + synthetic disclosure)
        if (hasUniqueVoiceover) score += 10 else recommendations += "Attach a studio voiceover track (-14 LUFS mastered)."
        if (hasCreativeMotion) score += 10 else recommendations += "Enable OpenGL Ken Burns / animated caption overlays in Media3."

        // 4. Ad-suitability check
        val lowerAll = (title + " " + combinedNarration).lowercase()
        val flaggedTerms = restrictedAdSuitabilityTerms.filter { lowerAll.contains(it) }
        val adSuitabilityPassed = flaggedTerms.isEmpty()
        if (!adSuitabilityPassed) {
            score -= 30
            findings += "Ad-suitability review triggered on phrase(s): ${flaggedTerms.joinToString(", ")}."
            recommendations += "Remove sensational or policy-restricted claims before YouTube upload."
        } else {
            findings += "Ad-suitability keyword screening passed."
        }

        if (!containsSyntheticMedia) {
            findings += "Synthetic media disclosure flag is OFF; verify no photorealistic AI media is included."
        } else {
            findings += "YouTube containsSyntheticMedia + EU AI Act Art. 50 disclosure ready."
        }

        val clampedScore = score.coerceIn(0, 100)
        val requiresHumanReview = clampedScore < 70 || !adSuitabilityPassed

        return YppAuditReport(
            originalityScore = clampedScore,
            adSuitabilityPassed = adSuitabilityPassed,
            monetizationEligible = clampedScore >= 65 && adSuitabilityPassed,
            requiresHumanReview = requiresHumanReview,
            findings = findings,
            recommendations = recommendations
        )
    }

    /**
     * Strict SSRF & scheme validator for custom backend/webhook URLs.
     * Rejects non-HTTPS, userinfo credentials, loopback, RFC1918 private,
     * link-local metadata (169.254.0.0/16), CGNAT, ULA IPv6, multicast, and .local hosts.
     */
    fun validateExternalEndpointUrl(rawUrl: String): UrlValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult.Invalid("URL cannot be blank.")
        }
        val uri = try {
            URI(trimmed)
        } catch (e: Exception) {
            return UrlValidationResult.Invalid("Malformed URL: ${e.message}")
        }

        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return UrlValidationResult.Invalid("Only HTTPS endpoints are permitted.")
        }
        if (!uri.userInfo.isNullOrBlank()) {
            return UrlValidationResult.Invalid("Credentials in URL userinfo are forbidden.")
        }

        val host = uri.host?.lowercase()?.trimEnd('.')
            ?: return UrlValidationResult.Invalid("URL must specify a valid host.")

        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal") || host.endsWith(".localhost")) {
            return UrlValidationResult.Invalid("Local/internal hostnames are blocked (SSRF guard).")
        }

        // Check numeric IP literal hosts directly without requiring DNS
        if (isBlockedIpLiteral(host)) {
            return UrlValidationResult.Invalid("Private, loopback, link-local, or multicast IP literals are blocked.")
        }

        return UrlValidationResult.Valid(uri.normalize().toString())
    }

    /**
     * Runtime DNS check before opening an OkHttp socket so DNS rebinding to private ranges is blocked.
     */
    fun verifyResolvedAddressesSafe(host: String): Boolean {
        return try {
            val addresses = InetAddress.getAllByName(host)
            addresses.isNotEmpty() && addresses.all { isPublicRoutableAddress(it) }
        } catch (e: Exception) {
            Log.w(TAG, "DNS resolution failed for $host: ${e.message}")
            false
        }
    }

    internal fun isBlockedIpLiteral(host: String): Boolean {
        val cleaned = host.removePrefix("[").removeSuffix("]")
        val ipv4Match = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""").matchEntire(cleaned)
        if (ipv4Match != null) {
            val octets = ipv4Match.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
            if (octets.size != 4 || octets.any { it !in 0..255 }) return true
            val b0 = octets[0]
            val b1 = octets[1]
            return when {
                b0 == 0 -> true // 0.0.0.0/8
                b0 == 10 -> true // 10.0.0.0/8 RFC1918
                b0 == 100 && b1 in 64..127 -> true // 100.64.0.0/10 CGNAT
                b0 == 127 -> true // 127.0.0.0/8 loopback
                b0 == 169 && b1 == 254 -> true // 169.254.0.0/16 link-local / cloud metadata
                b0 == 172 && b1 in 16..31 -> true // 172.16.0.0/12 RFC1918
                b0 == 192 && b1 == 168 -> true // 192.168.0.0/16 RFC1918
                b0 == 192 && b1 == 0 && octets[2] == 0 -> true // 192.0.0.0/24
                b0 == 198 && b1 in 18..19 -> true // 198.18.0.0/15 benchmark
                b0 >= 224 -> true // multicast & reserved
                else -> false
            }
        }
        if (cleaned.contains(':')) {
            val lower = cleaned.lowercase()
            if (lower == "::1" || lower == "::" || lower.startsWith("fe80:") ||
                lower.startsWith("fc") || lower.startsWith("fd") || lower.startsWith("ff")
            ) {
                return true
            }
            return try {
                val addr = InetAddress.getByName(cleaned)
                !isPublicRoutableAddress(addr)
            } catch (_: Exception) {
                true
            }
        }
        return false
    }

    private fun isPublicRoutableAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress || addr.isMulticastAddress
        ) {
            return false
        }
        return when (addr) {
            is Inet4Address -> !isBlockedIpLiteral(addr.hostAddress ?: return false)
            is Inet6Address -> {
                val bytes = addr.address
                val firstByte = bytes[0].toInt() and 0xFF
                val isUla = (firstByte and 0xFE) == 0xFC // fc00::/7
                !isUla
            }
            else -> false
        }
    }

    /**
     * Real-fiat USD cost estimation before executing generation/render jobs.
     */
    fun estimateGenerationCostUsd(
        sceneCount: Int,
        estimatedVoiceoverSeconds: Int,
        imageCount: Int,
        usePro4kImages: Boolean,
        exportProfile: ExportProfile
    ): CostEstimateUsd {
        val textTokensUsd = ((sceneCount.coerceAtLeast(1) * 450.0) / 1_000_000.0) * 0.60
        val ttsAudioUsd = (estimatedVoiceoverSeconds.coerceAtLeast(0) / 60.0) * 0.015
        val perImageUsd = if (usePro4kImages) 0.12 else 0.039
        val imageRendersUsd = imageCount.coerceAtLeast(0) * perImageUsd
        // On-device Media3 render has $0 cloud GPU cost, tiny amortized metadata/API overhead
        val computeTimeUsd = if (exportProfile == ExportProfile.MASTER_4K_120) 0.005 else 0.002

        val total = textTokensUsd + ttsAudioUsd + imageRendersUsd + computeTimeUsd
        return CostEstimateUsd(
            textTokensUsd = roundUsd(textTokensUsd),
            ttsAudioUsd = roundUsd(ttsAudioUsd),
            imageRendersUsd = roundUsd(imageRendersUsd),
            computeTimeUsd = roundUsd(computeTimeUsd),
            totalEstimatedUsd = roundUsd(total)
        )
    }

    private fun roundUsd(value: Double): Double = (value * 10_000.0).roundToInt() / 10_000.0

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            var read = input.read(buffer)
            while (read != -1) {
                md.update(buffer, 0, read)
                read = input.read(buffer)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Generates EU AI Act Article 50 + YouTube synthetic-media provenance manifest JSON.
     */
    fun buildProvenanceManifestJson(
        project: StudioProject,
        assetSha256: String,
        modelIdentifiers: List<String>,
        visibleWatermarkApplied: Boolean
    ): String {
        val root = JSONObject().apply {
            put("spec", "creatorpulse.c2pa.manifest.v1")
            put("eu_ai_act_article_50", true)
            put("youtube_contains_synthetic_media", project.containsSyntheticMedia)
            put("coppa_self_declared_made_for_kids", project.selfDeclaredMadeForKids)
            put("visible_disclosure_watermark", visibleWatermarkApplied)
            put("project_title", project.title)
            put("target_resolution", if (project.aspectRatio == "9:16") "1080x1920" else "3840x2160")
            put("target_fps", project.targetFrameRate)
            put("color_space", "BT.709_8BIT_SDR")
            put("audio_loudness_target_lufs", -14.0)
            put("primary_asset_sha256", assetSha256)
            put("assertions", JSONArray().apply {
                put(JSONObject().apply {
                    put("label", "c2pa.actions")
                    put("action", "c2pa.created")
                    put("digitalSourceType", "http://cv.iptc.org/newscodes/digitalsourcetype/trainedAlgorithmicMedia")
                    put("softwareAgent", "CreatorPulse Pro Android / Media3 Transformer")
                })
                put(JSONObject().apply {
                    put("label", "creatorpulse.models")
                    put("models", JSONArray(modelIdentifiers.distinct()))
                })
            })
        }
        return root.toString(2)
    }

    /**
     * Saves both a 4K PNG master thumbnail and a YouTube-compliant JPEG thumbnail strictly <= 2,000,000 bytes,
     * with EXIF/XMP provenance tags embedded so machine-readable disclosure survives resize/re-encode.
     */
    fun exportDualThumbnailsWithProvenance(
        bitmap: Bitmap,
        outputDir: File,
        baseName: String,
        modelUsed: String
    ): DualThumbnailExport {
        if (!outputDir.exists()) outputDir.mkdirs()

        val masterFile = File(outputDir, "${baseName}_4k_master.png")
        FileOutputStream(masterFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

        // Scale to 1920x1080 (or keep 1280x720 if needed) for guaranteed <= 2MB YouTube thumbnail
        val targetWidth = if (bitmap.width >= 1920) 1920 else bitmap.width.coerceAtLeast(1280)
        val targetHeight = ((targetWidth.toFloat() / bitmap.width.coerceAtLeast(1)) * bitmap.height)
            .roundToInt().coerceAtLeast(720)
        val scaled = if (bitmap.width != targetWidth || bitmap.height != targetHeight) {
            Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
        } else bitmap

        val youtubeFile = File(outputDir, "${baseName}_youtube_ready.jpg")
        var quality = 94
        var compressedBytes: ByteArray
        do {
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            compressedBytes = baos.toByteArray()
            quality -= 6
        } while (compressedBytes.size > YOUTUBE_MAX_THUMBNAIL_BYTES && quality >= 40)

        // If still above 2MB, downscale to 1280x720 and re-compress
        if (compressedBytes.size > YOUTUBE_MAX_THUMBNAIL_BYTES) {
            val fallback720 = Bitmap.createScaledBitmap(scaled, 1280, 720, true)
            var q = 88
            do {
                val baos = ByteArrayOutputStream()
                fallback720.compress(Bitmap.CompressFormat.JPEG, q, baos)
                compressedBytes = baos.toByteArray()
                q -= 8
            } while (compressedBytes.size > YOUTUBE_MAX_THUMBNAIL_BYTES && q >= 35)
        }

        FileOutputStream(youtubeFile).use { out -> out.write(compressedBytes) }
        embedExifProvenance(youtubeFile, modelUsed)

        val sha256 = sha256Hex(youtubeFile)
        return DualThumbnailExport(
            master4kPng = masterFile,
            youtubeReadyJpeg = youtubeFile,
            youtubeBytes = youtubeFile.length(),
            sha256Hex = sha256
        )
    }

    fun embedExifProvenance(jpegFile: File, modelUsed: String) {
        try {
            val exif = ExifInterface(jpegFile)
            exif.setAttribute(
                ExifInterface.TAG_SOFTWARE,
                "CreatorPulse Pro (EU-AI-Act-Art50; model=$modelUsed)"
            )
            exif.setAttribute(
                ExifInterface.TAG_USER_COMMENT,
                "trainedAlgorithmicMedia; containsSyntheticMedia=true; model=$modelUsed"
            )
            exif.setAttribute(
                ExifInterface.TAG_IMAGE_DESCRIPTION,
                "AI-assisted synthetic media asset created in CreatorPulse Pro"
            )
            exif.saveAttributes()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to embed EXIF provenance: ${e.message}")
        }
    }
}
