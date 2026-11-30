package com.nx.sleep.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class RecordMode(val label: String, val description: String) {
    EVENTS("Par événements", "Seuls les sons détectés sont conservés (≈ 5 à 40 Mo par nuit)."),
    FULL("Nuit intégrale", "Toute la nuit est enregistrée en AAC, en plus des extraits (≈ 120 Mo par nuit)."),
}

enum class Quality(val label: String, val aacBitrate: Int, val description: String) {
    ECO("Économie", 24_000, "Extraits courts, analyse IA allégée"),
    STANDARD("Standard", 32_000, "Bon compromis qualité / batterie"),
    HIGH("Haute", 64_000, "Meilleure écoute de l'enregistrement intégral"),
}

data class AppSettings(
    val sensitivity: Float = 0.5f,
    val calibratedFloorDb: Double? = null,
    val recordMode: RecordMode = RecordMode.EVENTS,
    val quality: Quality = Quality.STANDARD,
    val retentionDays: Int = 30,
    val keepFavorites: Boolean = true,
    val saveAmbientClips: Boolean = false,
    val smartAlarmEnabled: Boolean = false,
    val alarmHour: Int = 7,
    val alarmMinute: Int = 0,
    val alarmWindowMin: Int = 30,
    val healthConnect: Boolean = false,
    val onboardingDone: Boolean = false,
    val dimScreenDuringNight: Boolean = true,
)

private val Context.store by preferencesDataStore("nx_settings")

class SettingsRepository(private val context: Context) {
    private object K {
        val sensitivity = floatPreferencesKey("sensitivity")
        val floor = doublePreferencesKey("floor")
        val mode = stringPreferencesKey("mode")
        val quality = stringPreferencesKey("quality")
        val retention = intPreferencesKey("retention")
        val keepFav = booleanPreferencesKey("keep_fav")
        val ambient = booleanPreferencesKey("ambient_clips")
        val alarm = booleanPreferencesKey("alarm")
        val alarmH = intPreferencesKey("alarm_h")
        val alarmM = intPreferencesKey("alarm_m")
        val alarmW = intPreferencesKey("alarm_w")
        val hc = booleanPreferencesKey("hc")
        val onboarding = booleanPreferencesKey("onboarding")
        val dim = booleanPreferencesKey("dim")
    }

    val flow: Flow<AppSettings> = context.store.data.map { it.toSettings() }

    suspend fun current(): AppSettings = flow.first()

    private fun Preferences.toSettings() = AppSettings(
        sensitivity = this[K.sensitivity] ?: 0.5f,
        calibratedFloorDb = this[K.floor],
        recordMode = RecordMode.entries.firstOrNull { it.name == this[K.mode] } ?: RecordMode.EVENTS,
        quality = Quality.entries.firstOrNull { it.name == this[K.quality] } ?: Quality.STANDARD,
        retentionDays = this[K.retention] ?: 30,
        keepFavorites = this[K.keepFav] ?: true,
        saveAmbientClips = this[K.ambient] ?: false,
        smartAlarmEnabled = this[K.alarm] ?: false,
        alarmHour = this[K.alarmH] ?: 7,
        alarmMinute = this[K.alarmM] ?: 0,
        alarmWindowMin = this[K.alarmW] ?: 30,
        healthConnect = this[K.hc] ?: false,
        onboardingDone = this[K.onboarding] ?: false,
        dimScreenDuringNight = this[K.dim] ?: true,
    )

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.store.edit { p ->
            val s = transform(p.toSettings())
            p[K.sensitivity] = s.sensitivity
            s.calibratedFloorDb?.let { p[K.floor] = it } ?: p.remove(K.floor)
            p[K.mode] = s.recordMode.name
            p[K.quality] = s.quality.name
            p[K.retention] = s.retentionDays
            p[K.keepFav] = s.keepFavorites
            p[K.ambient] = s.saveAmbientClips
            p[K.alarm] = s.smartAlarmEnabled
            p[K.alarmH] = s.alarmHour
            p[K.alarmM] = s.alarmMinute
            p[K.alarmW] = s.alarmWindowMin
            p[K.hc] = s.healthConnect
            p[K.onboarding] = s.onboardingDone
            p[K.dim] = s.dimScreenDuringNight
        }
    }
}
