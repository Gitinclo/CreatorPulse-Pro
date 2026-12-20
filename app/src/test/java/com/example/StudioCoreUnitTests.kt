package com.example

import com.example.audio.LoudnessMasterDsp
import com.example.billing.EntitlementGatePolicy
import com.example.compliance.ComplianceEngine
import com.example.compliance.UrlValidationResult
import com.example.data.Entitlement
import com.example.data.ExportProfile
import com.example.data.ProTier
import com.example.data.StudioScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

class StudioCoreUnitTests {

    @Test
    fun `ypp originality gate passes rich unique scenes and flags empty or policy-unsafe scripts`() {
        val richScenes = listOf(
            StudioScene(
                index = 1,
                title = "Frame Rate Reality",
                narration = "YouTube caps playback at sixty frames per second, so uploading raw one-twenty triggers uneven frame drops.",
                visualPrompt = "Wide studio desk with dual calibration waveform monitors",
                durationSeconds = 5
            ),
            StudioScene(
                index = 2,
                title = "Integer Decimation",
                narration = "By applying clean two-to-one frame dropping in Media3, motion cadence remains crisp without temporal judder.",
                visualPrompt = "Close-up lens iris reflecting cyan telemetry overlay",
                durationSeconds = 8
            ),
            StudioScene(
                index = 3,
                title = "Audio Mastering",
                narration = "Finally, two-pass K-weighted normalization locks spoken narration near minus fourteen LUFS with true-peak headroom.",
                visualPrompt = "Condenser microphone beside acoustic diffuser panel",
                durationSeconds = 6
            )
        )
        val pass = ComplianceEngine.evaluateYppOriginality(
            title = "4K 120 FPS Mastering Guide",
            scenes = richScenes,
            containsSyntheticMedia = true,
            hasUniqueVoiceover = true,
            hasCreativeMotion = true
        )
        assertTrue(pass.monetizationEligible)
        assertTrue(pass.adSuitabilityPassed)
        assertTrue(pass.originalityScore >= 70)

        val unsafe = ComplianceEngine.evaluateYppOriginality(
            title = "Guaranteed profit miracle cure",
            scenes = listOf(richScenes.first()),
            containsSyntheticMedia = false,
            hasUniqueVoiceover = false,
            hasCreativeMotion = false
        )
        assertFalse(unsafe.adSuitabilityPassed)
        assertFalse(unsafe.monetizationEligible)
        assertTrue(unsafe.requiresHumanReview)
    }

    @Test
    fun `ssrf validator accepts public https and blocks private loopback metadata and http`() {
        assertTrue(
            ComplianceEngine.validateExternalEndpointUrl("https://api.creatorpulse.example.com/v1")
                is UrlValidationResult.Valid
        )

        val blocked = listOf(
            "http://api.creatorpulse.example.com",
            "https://localhost:8080/upload",
            "https://127.0.0.1/admin",
            "https://169.254.169.254/latest/meta-data",
            "https://10.0.0.5/internal",
            "https://172.16.4.2/internal",
            "https://192.168.1.50/router",
            "https://[::1]/loopback",
            "https://studio.local/api",
            "https://user:secret@example.com/api"
        )
        blocked.forEach { badUrl ->
            val res = ComplianceEngine.validateExternalEndpointUrl(badUrl)
            assertTrue("Expected SSRF rejection for $badUrl", res is UrlValidationResult.Invalid)
        }
    }

    @Test
    fun `itu bs1770 loudness dsp normalizes 48khz wav to -14 lufs and limits peaks below -1 dbtp`() {
        val sampleRate = 48_000
        val seconds = 2
        val totalFrames = sampleRate * seconds
        val rawSamples = ShortArray(totalFrames * 2)
        // Quiet -26 dBFS 440 Hz tone
        val amp = 32767.0 * 0.05
        for (f in 0 until totalFrames) {
            val s = (amp * sin(2.0 * PI * 440.0 * f / sampleRate)).roundToInt().toShort()
            rawSamples[f * 2] = s
            rawSamples[f * 2 + 1] = s
        }

        val tempDir = kotlin.io.path.createTempDirectory("dsp_test").toFile()
        try {
            val inWav = File(tempDir, "in.wav")
            val outWav = File(tempDir, "out.wav")
            LoudnessMasterDsp.writePcm16Wav(inWav, rawSamples, sampleRate, 2)

            val report = LoudnessMasterDsp.masterWavToYouTubeSpec(
                inputWav = inWav,
                outputWav = outWav,
                addDuckedAmbientBed = false
            )
            assertTrue(outWav.exists())
            assertTrue("Expected positive gain boost, got ${report.appliedGainDb}", report.appliedGainDb > 5.0)
            assertEquals(-14.0, report.outputLufs, 1.2)
            assertTrue("Peak ${report.peakAfterLimitDbtp} must be <= -0.9 dBTP", report.peakAfterLimitDbtp <= -0.9)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `entitlement policy blocks debug preview override in release builds`() {
        val releaseResolved = EntitlementGatePolicy.resolveEffectiveTier(
            serverEntitlements = emptyList(),
            acknowledgedPlayProductIds = emptySet(),
            debugPreviewTierName = "STUDIO_TEAM",
            isDebugBuild = false
        )
        assertEquals(ProTier.FREE, releaseResolved)

        val debugResolved = EntitlementGatePolicy.resolveEffectiveTier(
            serverEntitlements = emptyList(),
            acknowledgedPlayProductIds = emptySet(),
            debugPreviewTierName = "STUDIO_TEAM",
            isDebugBuild = true
        )
        assertEquals(ProTier.STUDIO_TEAM, debugResolved)

        val serverVerified = EntitlementGatePolicy.resolveEffectiveTier(
            serverEntitlements = listOf(Entitlement(tier = "CREATOR_PRO", active = true)),
            acknowledgedPlayProductIds = emptySet(),
            debugPreviewTierName = "FREE",
            isDebugBuild = false
        )
        assertEquals(ProTier.CREATOR_PRO, serverVerified)
    }

    @Test
    fun `fiat usd cost estimator returns deterministic breakdown`() {
        val est = ComplianceEngine.estimateGenerationCostUsd(
            sceneCount = 5,
            estimatedVoiceoverSeconds = 60,
            imageCount = 5,
            usePro4kImages = false,
            exportProfile = ExportProfile.YOUTUBE_4K_60
        )
        assertTrue(est.totalEstimatedUsd > 0.0)
        assertEquals(
            est.totalEstimatedUsd,
            est.textTokensUsd + est.ttsAudioUsd + est.imageRendersUsd + est.computeTimeUsd,
            0.0005
        )
    }
}
