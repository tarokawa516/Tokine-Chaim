package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ChimeFrequency
import com.example.model.ChimeSettings
import com.example.model.ChimeTone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.chimeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "tokine_chime_settings",
)

class ChimeSettingsRepository(private val appContext: Context) {

    val settingsFlow: Flow<ChimeSettings> = appContext.chimeDataStore.data.map { prefs ->
        ChimeSettings(
            frequency = ChimeFrequency.fromCount(prefs[KEY_FREQUENCY] ?: ChimeFrequency.FOUR.chimesPerHour),
            tone = ChimeTone.fromId(prefs[KEY_TONE]),
            volume = (prefs[KEY_VOLUME] ?: 0.72f).coerceIn(0.1f, 1.0f),
            hourlyAccent = prefs[KEY_HOURLY_ACCENT] ?: true,
            gentleVibration = prefs[KEY_GENTLE_VIBRATION] ?: true,
            quietHoursEnabled = prefs[KEY_QUIET_HOURS_ENABLED] ?: false,
            quietStartHour = (prefs[KEY_QUIET_START_HOUR] ?: 22).coerceIn(0, 23),
            quietEndHour = (prefs[KEY_QUIET_END_HOUR] ?: 7).coerceIn(0, 23),
        )
    }

    suspend fun setFrequency(frequency: ChimeFrequency) {
        appContext.chimeDataStore.edit { it[KEY_FREQUENCY] = frequency.chimesPerHour }
    }

    suspend fun setTone(tone: ChimeTone) {
        appContext.chimeDataStore.edit { it[KEY_TONE] = tone.id }
    }

    suspend fun setVolume(volume: Float) {
        appContext.chimeDataStore.edit { it[KEY_VOLUME] = volume.coerceIn(0.1f, 1.0f) }
    }

    suspend fun setHourlyAccent(enabled: Boolean) {
        appContext.chimeDataStore.edit { it[KEY_HOURLY_ACCENT] = enabled }
    }

    suspend fun setGentleVibration(enabled: Boolean) {
        appContext.chimeDataStore.edit { it[KEY_GENTLE_VIBRATION] = enabled }
    }

    suspend fun setQuietHoursEnabled(enabled: Boolean) {
        appContext.chimeDataStore.edit { it[KEY_QUIET_HOURS_ENABLED] = enabled }
    }

    suspend fun setQuietStartHour(hour: Int) {
        appContext.chimeDataStore.edit { it[KEY_QUIET_START_HOUR] = ((hour % 24) + 24) % 24 }
    }

    suspend fun setQuietEndHour(hour: Int) {
        appContext.chimeDataStore.edit { it[KEY_QUIET_END_HOUR] = ((hour % 24) + 24) % 24 }
    }

    companion object {
        private val KEY_FREQUENCY = intPreferencesKey("chimes_per_hour")
        private val KEY_TONE = stringPreferencesKey("chime_tone")
        private val KEY_VOLUME = floatPreferencesKey("chime_volume")
        private val KEY_HOURLY_ACCENT = booleanPreferencesKey("hourly_accent")
        private val KEY_GENTLE_VIBRATION = booleanPreferencesKey("gentle_vibration")
        private val KEY_QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        private val KEY_QUIET_START_HOUR = intPreferencesKey("quiet_start_hour")
        private val KEY_QUIET_END_HOUR = intPreferencesKey("quiet_end_hour")
    }
}
