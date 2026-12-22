package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.repository.PreferencesRepository
import com.example.domain.repository.UserPreferencesState
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val Context.karobarDataStore: DataStore<Preferences> by preferencesDataStore(name = "karobar_prefs")

class PreferencesDataStoreRepository(private val context: Context) : PreferencesRepository {
    private val keyTheme = stringPreferencesKey("theme_mode")
    private val keyLang = stringPreferencesKey("language_code")
    private val keyBizId = stringPreferencesKey("active_business_id")
    private val keyLastSync = longPreferencesKey("last_cloud_sync_ms")
    private val keyImpressionsDate = stringPreferencesKey("ad_impressions_date")
    private val keyImpressionsJson = stringPreferencesKey("ad_impressions_json")

    private fun todayDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Karachi")
        }.format(Date())

    override val preferencesFlow: Flow<UserPreferencesState> =
        context.applicationContext.karobarDataStore.data.map { prefs ->
            val today = todayDateKey()
            val counts = if (prefs[keyImpressionsDate] == today) {
                parseCounts(prefs[keyImpressionsJson])
            } else emptyMap()
            UserPreferencesState(
                themeMode = ThemeMode.entries.firstOrNull { it.name == prefs[keyTheme] } ?: ThemeMode.SYSTEM,
                languageCode = prefs[keyLang] ?: "en",
                activeBusinessId = prefs[keyBizId] ?: "",
                lastCloudSyncEpochMs = prefs[keyLastSync] ?: 0L,
                dailyAdImpressions = counts
            )
        }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.applicationContext.karobarDataStore.edit { it[keyTheme] = mode.name }
    }

    override suspend fun setLanguageCode(languageCode: String) {
        val safe = if (languageCode == "ur") "ur" else "en"
        context.applicationContext.karobarDataStore.edit { it[keyLang] = safe }
    }

    override suspend fun setActiveBusinessId(businessId: String) {
        context.applicationContext.karobarDataStore.edit { it[keyBizId] = businessId }
    }

    override suspend fun setLastCloudSyncEpochMs(epochMs: Long) {
        context.applicationContext.karobarDataStore.edit { it[keyLastSync] = epochMs }
    }

    override suspend fun recordAdImpressionForToday(campaignId: String, dateKey: String) {
        val targetDate = dateKey.ifBlank { todayDateKey() }
        context.applicationContext.karobarDataStore.edit { prefs ->
            val currentMap = if (prefs[keyImpressionsDate] == targetDate) {
                parseCounts(prefs[keyImpressionsJson]).toMutableMap()
            } else {
                mutableMapOf()
            }
            currentMap[campaignId] = (currentMap[campaignId] ?: 0) + 1
            prefs[keyImpressionsDate] = targetDate
            prefs[keyImpressionsJson] = JSONObject(currentMap.mapValues { it.value }).toString()
        }
    }

    private fun parseCounts(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val json = JSONObject(raw)
            buildMap {
                val keys = json.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, json.optInt(k, 0).coerceAtLeast(0))
                }
            }
        }.getOrDefault(emptyMap())
    }
}
