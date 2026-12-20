package com.example.network

import com.example.compliance.ComplianceEngine
import com.example.compliance.UrlValidationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.InetAddress
import java.util.concurrent.TimeUnit

data class CompanionHealthStatus(
    val configured: Boolean,
    val normalizedEndpoint: String?,
    val message: String
)

data class ResumableUploadInitResult(
    val sessionUri: String,
    val containsSyntheticMedia: Boolean,
    val selfDeclaredMadeForKids: Boolean
)

/**
 * Typed client contract for an optional self-hosted CreatorPulse Companion Backend
 * handling YouTube Data API v3 resumable uploads, Play RTDN verification, and KMS C2PA signing.
 * Every outbound request is gated by strict HTTPS + SSRF validation (blocking private/loopback/link-local IPs).
 */
class CompanionBackendContract {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .dns(object : okhttp3.Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    val addresses = InetAddress.getAllByName(hostname)
                    val safe = ComplianceEngine.verifyResolvedAddressesSafe(hostname)
                    if (!safe) {
                        throw SecurityException("Blocked unsafe DNS resolution for host: $hostname")
                    }
                    return addresses.toList()
                }
            })
            .build()
    }

    fun inspectConfiguration(rawBaseUrl: String): CompanionHealthStatus {
        if (rawBaseUrl.isBlank()) {
            return CompanionHealthStatus(
                configured = false,
                normalizedEndpoint = null,
                message = "No companion upload server configured. Local 4K export, C2PA manifest JSON, and FileProvider share work fully on-device."
            )
        }
        return when (val check = ComplianceEngine.validateExternalEndpointUrl(rawBaseUrl)) {
            is UrlValidationResult.Invalid -> CompanionHealthStatus(
                configured = false,
                normalizedEndpoint = null,
                message = "Blocked endpoint: ${check.reason}"
            )
            is UrlValidationResult.Valid -> CompanionHealthStatus(
                configured = true,
                normalizedEndpoint = check.normalizedUrl.trimEnd('/'),
                message = "SSRF-verified HTTPS companion endpoint configured."
            )
        }
    }

    suspend fun requestYouTubeResumableSession(
        rawBaseUrl: String,
        firebaseIdToken: String,
        title: String,
        description: String,
        tags: List<String>,
        containsSyntheticMedia: Boolean,
        selfDeclaredMadeForKids: Boolean,
        c2paManifestSha256: String
    ): Result<ResumableUploadInitResult> = withContext(Dispatchers.IO) {
        val validation = ComplianceEngine.validateExternalEndpointUrl(rawBaseUrl)
        if (validation is UrlValidationResult.Invalid) {
            return@withContext Result.failure(SecurityException(validation.reason))
        }
        val base = (validation as UrlValidationResult.Valid).normalizedUrl.trimEnd('/')
        val bodyJson = JSONObject().apply {
            put("title", title.take(100))
            put("description", description.take(5000))
            put("tags", tags.take(25))
            put("status", JSONObject().apply {
                put("privacyStatus", "private")
                put("selfDeclaredMadeForKids", selfDeclaredMadeForKids)
                put("containsSyntheticMedia", containsSyntheticMedia)
            })
            put("c2paManifestSha256", c2paManifestSha256)
        }

        val request = Request.Builder()
            .url("$base/api/v1/youtube/resumable-session")
            .header("Authorization", "Bearer $firebaseIdToken")
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        try {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Companion server HTTP ${resp.code}: ${resp.message}")
                    )
                }
                val payload = JSONObject(resp.body?.string().orEmpty())
                val sessionUri = payload.optString("uploadSessionUri")
                if (sessionUri.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Missing uploadSessionUri in companion response"))
                }
                Result.success(
                    ResumableUploadInitResult(
                        sessionUri = sessionUri,
                        containsSyntheticMedia = containsSyntheticMedia,
                        selfDeclaredMadeForKids = selfDeclaredMadeForKids
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
