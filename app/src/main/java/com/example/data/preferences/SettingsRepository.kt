package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "studioboss_settings")

data class StudioSettings(
    val isDarkTheme: Boolean = true,
    val exportQuality: Int = 92,
    val defaultVideoResolution: String = "1080p",
    val aiCloudConsentGranted: Boolean = false,
    val externalVideoApiEndpoint: String = "",
    val isProSubscriber: Boolean = false,
    val activeSubscriptionProductId: String = "",
    val activeSubscriptionToken: String = "",
    val rewardedAdFreePasses: Int = 0
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val EXPORT_QUALITY = intPreferencesKey("export_quality")
        val DEFAULT_RESOLUTION = stringPreferencesKey("default_video_resolution")
        val AI_CLOUD_CONSENT = booleanPreferencesKey("ai_cloud_consent")
        val EXTERNAL_VIDEO_ENDPOINT = stringPreferencesKey("external_video_endpoint")
        val IS_PRO_SUBSCRIBER = booleanPreferencesKey("is_pro_subscriber")
        val ACTIVE_SUB_PRODUCT_ID = stringPreferencesKey("active_sub_product_id")
        val ACTIVE_SUB_TOKEN = stringPreferencesKey("active_sub_token")
        val REWARDED_AD_FREE_PASSES = intPreferencesKey("rewarded_ad_free_passes")
    }

    val settingsFlow: Flow<StudioSettings> = context.dataStore.data.map { prefs ->
        StudioSettings(
            isDarkTheme = prefs[Keys.DARK_THEME] ?: true,
            exportQuality = prefs[Keys.EXPORT_QUALITY] ?: 92,
            defaultVideoResolution = prefs[Keys.DEFAULT_RESOLUTION] ?: "1080p",
            aiCloudConsentGranted = prefs[Keys.AI_CLOUD_CONSENT] ?: false,
            externalVideoApiEndpoint = prefs[Keys.EXTERNAL_VIDEO_ENDPOINT] ?: "",
            isProSubscriber = prefs[Keys.IS_PRO_SUBSCRIBER] ?: false,
            activeSubscriptionProductId = prefs[Keys.ACTIVE_SUB_PRODUCT_ID] ?: "",
            activeSubscriptionToken = prefs[Keys.ACTIVE_SUB_TOKEN] ?: "",
            rewardedAdFreePasses = prefs[Keys.REWARDED_AD_FREE_PASSES] ?: 0
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setExportQuality(quality: Int) {
        context.dataStore.edit { it[Keys.EXPORT_QUALITY] = quality.coerceIn(50, 100) }
    }

    suspend fun setDefaultVideoResolution(resolution: String) {
        context.dataStore.edit { it[Keys.DEFAULT_RESOLUTION] = resolution }
    }

    suspend fun setAiCloudConsent(granted: Boolean) {
        context.dataStore.edit { it[Keys.AI_CLOUD_CONSENT] = granted }
    }

    suspend fun setExternalVideoEndpoint(endpoint: String) {
        context.dataStore.edit { it[Keys.EXTERNAL_VIDEO_ENDPOINT] = endpoint.trim() }
    }

    suspend fun updateSubscriptionEntitlement(
        isProActive: Boolean,
        productId: String,
        purchaseToken: String
    ) {
        context.dataStore.edit {
            it[Keys.IS_PRO_SUBSCRIBER] = isProActive
            it[Keys.ACTIVE_SUB_PRODUCT_ID] = if (isProActive) productId else ""
            it[Keys.ACTIVE_SUB_TOKEN] = if (isProActive) purchaseToken else ""
        }
    }

    suspend fun addRewardedPasses(count: Int) {
        if (count <= 0) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.REWARDED_AD_FREE_PASSES] ?: 0
            prefs[Keys.REWARDED_AD_FREE_PASSES] = (current + count).coerceAtMost(99)
        }
    }

    suspend fun consumeRewardedPass(): Boolean {
        var consumed = false
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.REWARDED_AD_FREE_PASSES] ?: 0
            if (current > 0) {
                prefs[Keys.REWARDED_AD_FREE_PASSES] = current - 1
                consumed = true
            }
        }
        return consumed
    }
}
