package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore by preferencesDataStore(name = "creatorpulse_studio_prefs")

data class StudioClientSettings(
    val visibleWatermarkEnabled: Boolean = true,
    val companionBaseUrl: String = "",
    val debugPreviewTier: String = "FREE",
    val processorNoticeAccepted: Boolean = false,
    val biometricVoiceConsent: Boolean = false
)

class StudioPreferencesStore(private val context: Context) {

    private object Keys {
        val VISIBLE_WATERMARK = booleanPreferencesKey("visible_watermark_enabled")
        val COMPANION_URL = stringPreferencesKey("companion_base_url")
        val DEBUG_PREVIEW_TIER = stringPreferencesKey("debug_preview_tier")
        val PROCESSOR_NOTICE_ACCEPTED = booleanPreferencesKey("processor_notice_accepted")
        val BIOMETRIC_VOICE_CONSENT = booleanPreferencesKey("biometric_voice_consent")
    }

    val settingsFlow: Flow<StudioClientSettings> = context.studioDataStore.data.map { prefs ->
        val storedTier = prefs[Keys.DEBUG_PREVIEW_TIER] ?: "FREE"
        StudioClientSettings(
            visibleWatermarkEnabled = prefs[Keys.VISIBLE_WATERMARK] ?: true,
            companionBaseUrl = prefs[Keys.COMPANION_URL] ?: "",
            debugPreviewTier = if (BuildConfig.DEBUG) storedTier else "FREE",
            processorNoticeAccepted = prefs[Keys.PROCESSOR_NOTICE_ACCEPTED] ?: false,
            biometricVoiceConsent = prefs[Keys.BIOMETRIC_VOICE_CONSENT] ?: false
        )
    }

    suspend fun setVisibleWatermark(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.VISIBLE_WATERMARK] = enabled }
    }

    suspend fun setCompanionBaseUrl(url: String) {
        context.studioDataStore.edit { it[Keys.COMPANION_URL] = url.trim() }
    }

    suspend fun setDebugPreviewTier(tier: String) {
        if (!BuildConfig.DEBUG) return
        context.studioDataStore.edit { it[Keys.DEBUG_PREVIEW_TIER] = tier }
    }

    suspend fun setConsentFlags(processorAccepted: Boolean, biometricVoiceConsent: Boolean) {
        context.studioDataStore.edit {
            it[Keys.PROCESSOR_NOTICE_ACCEPTED] = processorAccepted
            it[Keys.BIOMETRIC_VOICE_CONSENT] = biometricVoiceConsent
        }
    }

    suspend fun clearAll() {
        context.studioDataStore.edit { it.clear() }
    }
}
