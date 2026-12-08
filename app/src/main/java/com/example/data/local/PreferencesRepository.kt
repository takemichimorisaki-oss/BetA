package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AiPersonality
import com.example.model.TtsVoiceProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.senseiDataStore: DataStore<Preferences> by preferencesDataStore(name = "sensei_prefs")

data class UserStudyPreferences(
    val personality: AiPersonality = AiPersonality.STRICT_DRILL,
    val profanityIntensity: Int = 0, // 0 = Sin groserías (estricto), 1 = Firme coloquial, 2 = Regañón intenso
    val voiceProfile: TtsVoiceProfile = TtsVoiceProfile.STRICT_TUTOR,
    val ttsEnabled: Boolean = true,
    val ttsSpeechRate: Float = 1.0f,
    val autoReadFeedback: Boolean = false,
    val syncVoiceWithPersonality: Boolean = true,
    val lastBackupTimestamp: Long = 0L
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val PERSONALITY = stringPreferencesKey("personality")
        val PROFANITY_INTENSITY = intPreferencesKey("profanity_intensity")
        val VOICE_PROFILE = stringPreferencesKey("voice_profile")
        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val TTS_SPEECH_RATE = floatPreferencesKey("tts_speech_rate")
        val AUTO_READ_FEEDBACK = booleanPreferencesKey("auto_read_feedback")
        val SYNC_VOICE = booleanPreferencesKey("sync_voice")
        val LAST_BACKUP = longPreferencesKey("last_backup")
    }

    val preferencesFlow: Flow<UserStudyPreferences> = context.senseiDataStore.data.map { prefs ->
        UserStudyPreferences(
            personality = AiPersonality.fromId(prefs[Keys.PERSONALITY] ?: AiPersonality.STRICT_DRILL.id),
            profanityIntensity = (prefs[Keys.PROFANITY_INTENSITY] ?: 0).coerceIn(0, 2),
            voiceProfile = TtsVoiceProfile.fromId(prefs[Keys.VOICE_PROFILE] ?: TtsVoiceProfile.STRICT_TUTOR.id),
            ttsEnabled = prefs[Keys.TTS_ENABLED] ?: true,
            ttsSpeechRate = (prefs[Keys.TTS_SPEECH_RATE] ?: 1.0f).coerceIn(0.7f, 1.6f),
            autoReadFeedback = prefs[Keys.AUTO_READ_FEEDBACK] ?: false,
            syncVoiceWithPersonality = prefs[Keys.SYNC_VOICE] ?: true,
            lastBackupTimestamp = prefs[Keys.LAST_BACKUP] ?: 0L
        )
    }

    suspend fun setPersonality(personality: AiPersonality) {
        context.senseiDataStore.edit { prefs ->
            prefs[Keys.PERSONALITY] = personality.id
            if (prefs[Keys.SYNC_VOICE] != false) {
                val mappedVoice = when (personality) {
                    AiPersonality.STRICT_DRILL -> TtsVoiceProfile.STRICT_TUTOR
                    AiPersonality.CALM_MENTOR -> TtsVoiceProfile.ANALYTIC_REVIEWER
                    AiPersonality.OPTIMISTIC_COACH -> TtsVoiceProfile.RAPID_COACH
                }
                prefs[Keys.VOICE_PROFILE] = mappedVoice.id
            }
        }
    }

    suspend fun setProfanityIntensity(level: Int) {
        context.senseiDataStore.edit { it[Keys.PROFANITY_INTENSITY] = level.coerceIn(0, 2) }
    }

    suspend fun setVoiceProfile(profile: TtsVoiceProfile) {
        context.senseiDataStore.edit { it[Keys.VOICE_PROFILE] = profile.id }
    }

    suspend fun setTtsEnabled(enabled: Boolean) {
        context.senseiDataStore.edit { it[Keys.TTS_ENABLED] = enabled }
    }

    suspend fun setTtsSpeechRate(rate: Float) {
        context.senseiDataStore.edit { it[Keys.TTS_SPEECH_RATE] = rate.coerceIn(0.7f, 1.6f) }
    }

    suspend fun setAutoReadFeedback(enabled: Boolean) {
        context.senseiDataStore.edit { it[Keys.AUTO_READ_FEEDBACK] = enabled }
    }

    suspend fun setSyncVoiceWithPersonality(sync: Boolean) {
        context.senseiDataStore.edit { it[Keys.SYNC_VOICE] = sync }
    }

    suspend fun recordBackupTimestamp(timestamp: Long = System.currentTimeMillis()) {
        context.senseiDataStore.edit { it[Keys.LAST_BACKUP] = timestamp }
    }
}
