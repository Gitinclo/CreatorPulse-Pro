package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.example.compliance.ComplianceEngine
import com.example.compliance.YOUTUBE_MAX_THUMBNAIL_BYTES
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ThumbnailProvenanceRobolectricTest {

    @Test
    fun `dual thumbnail exporter stays under 2MB and embeds Art 50 EXIF provenance`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val outDir = File(context.cacheDir, "thumb_test").apply { mkdirs() }
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(9, 11, 16))
        }
        try {
            val res = ComplianceEngine.exportDualThumbnailsWithProvenance(
                bitmap = bmp,
                outputDir = outDir,
                baseName = "unit_thumb",
                modelUsed = "gemini-nano-banana-2.1"
            )
            assertTrue(res.master4kPng.exists())
            assertTrue(res.youtubeReadyJpeg.exists())
            assertTrue(res.youtubeBytes in 1..YOUTUBE_MAX_THUMBNAIL_BYTES)
            assertTrue(res.sha256Hex.length == 64)

            val exif = ExifInterface(res.youtubeReadyJpeg)
            val software = exif.getAttribute(ExifInterface.TAG_SOFTWARE).orEmpty()
            assertTrue("Expected EU-AI-Act-Art50 in EXIF Software tag", software.contains("EU-AI-Act-Art50"))
        } finally {
            outDir.deleteRecursively()
        }
    }
}
