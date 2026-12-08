package com.example.data.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.data.util.AppDiagnosticLogger
import com.example.model.TtsVoiceProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "SenseiTtsManager"

class SenseiTtsManager(context: Context) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var triedDefaultFallback = false
    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _activeMessageId = MutableStateFlow<String?>(null)
    val activeMessageId: StateFlow<String?> = _activeMessageId.asStateFlow()

    private val _ttsError = MutableStateFlow<String?>(null)
    val ttsError: StateFlow<String?> = _ttsError.asStateFlow()

    private val _activeVoiceLabel = MutableStateFlow("Voz estándar")
    val activeVoiceLabel: StateFlow<String> = _activeVoiceLabel.asStateFlow()

    private var rankedSpanishVoices: List<Voice> = emptyList()

    init {
        runCatching {
            // Prefer Google Speech Services engine when available for highest-quality neural Spanish voices
            tts = TextToSpeech(appContext, this, "com.google.android.tts")
        }.recoverCatching {
            triedDefaultFallback = true
            tts = TextToSpeech(appContext, this)
        }.onFailure {
            AppDiagnosticLogger.error(TAG, "No se pudo inicializar TextToSpeech", it)
            _ttsError.value = "El motor de voz del dispositivo no está disponible."
        }
    }

    override fun onInit(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            if (!triedDefaultFallback) {
                triedDefaultFallback = true
                AppDiagnosticLogger.warn(TAG, "Motor Google TTS devolvió status=$status; cambiando al motor predeterminado del sistema.")
                runCatching { engine.shutdown() }
                runCatching {
                    tts = TextToSpeech(appContext, this)
                }.onFailure {
                    _isReady.value = false
                    _ttsError.value = "No se pudo activar el motor de voz en este dispositivo."
                }
                return
            }
            AppDiagnosticLogger.error(TAG, "Motor TTS falló al inicializar (status=$status).")
            _isReady.value = false
            _ttsError.value = "No se pudo activar el motor de voz de alta calidad en este dispositivo."
            return
        }

        val spanishLocales = listOf(
            Locale("es", "MX"),
            Locale("es", "ES"),
            Locale("es", "US"),
            Locale("es")
        )
        val chosenLocale = spanishLocales.firstOrNull {
            engine.isLanguageAvailable(it) >= TextToSpeech.LANG_AVAILABLE
        } ?: Locale.getDefault()

        val langResult = engine.setLanguage(chosenLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            _ttsError.value = "Idioma español de voz no instalado; se usará la voz predeterminada."
            AppDiagnosticLogger.warn(TAG, "Idioma español no disponible (result=$langResult).")
        }

        discoverBestSpanishVoices(engine)

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _activeMessageId.value = utteranceId
            }

            override fun onDone(utteranceId: String?) {
                if (_activeMessageId.value == utteranceId) {
                    _activeMessageId.value = null
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (_activeMessageId.value == utteranceId) {
                    _activeMessageId.value = null
                }
            }
        })
        _isReady.value = true
    }

    private fun discoverBestSpanishVoices(engine: TextToSpeech) {
        val allVoices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        val spanishCandidates = allVoices.filter { voice ->
            val isSpanish = voice.locale?.language.equals("es", ignoreCase = true)
            val notMissing = !voice.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            isSpanish && notMissing
        }.sortedWith(
            compareByDescending<Voice> { it.quality }
                .thenByDescending { voiceScore(it) }
        )

        rankedSpanishVoices = spanishCandidates
        val topVoice = spanishCandidates.firstOrNull()
        if (topVoice != null) {
            runCatching { engine.voice = topVoice }
            val qualityDesc = when {
                topVoice.quality >= Voice.QUALITY_VERY_HIGH -> "Muy alta (Neural)"
                topVoice.quality >= Voice.QUALITY_HIGH -> "Alta"
                else -> "Estándar"
            }
            _activeVoiceLabel.value = "${topVoice.locale?.displayLanguage ?: "Español"} • $qualityDesc"
            AppDiagnosticLogger.info(
                TAG,
                "Voces españolas encontradas=${spanishCandidates.size}. Principal: ${topVoice.name} (locale=${topVoice.locale}, quality=${topVoice.quality}, network=${topVoice.isNetworkConnectionRequired})"
            )
        } else {
            AppDiagnosticLogger.warn(TAG, "No se encontraron voces Voice específicas en español; usando voz por defecto del sistema.")
        }
    }

    private fun voiceScore(voice: Voice): Int {
        var score = 0
        val nameLower = voice.name.lowercase()
        // Prefer natural/neural/wavenet/high-fidelity voices and neutral Latin/Spain Spanish
        if ("network" in nameLower || "neural" in nameLower || "wavenet" in nameLower || "studio" in nameLower) {
            score += 40
        }
        if ("local" in nameLower && voice.quality >= Voice.QUALITY_HIGH) {
            score += 20
        }
        when (voice.locale?.country?.uppercase()) {
            "MX", "ES", "US" -> score += 15
            else -> score += 5
        }
        return score
    }

    private fun pickVoiceForProfile(profile: TtsVoiceProfile): Voice? {
        if (rankedSpanishVoices.isEmpty()) return null
        val highQualityPool = rankedSpanishVoices.filter { it.quality >= Voice.QUALITY_HIGH }
            .ifEmpty { rankedSpanishVoices }
        if (highQualityPool.size == 1) return highQualityPool.first()

        // Try picking distinct natural voices when the device provides multiple high-quality Spanish voices
        val idx = when (profile) {
            TtsVoiceProfile.STRICT_TUTOR -> 0
            TtsVoiceProfile.ANALYTIC_REVIEWER -> 1 % highQualityPool.size
            TtsVoiceProfile.RAPID_COACH -> 2 % highQualityPool.size
        }
        return highQualityPool[idx]
    }

    private fun formatForNaturalSpanishSpeech(rawText: String): String {
        return rawText
            .replace(Regex("[*_#`]"), " ")
            .replace("(a)", "Primero: ")
            .replace("(b)", "Segundo: ")
            .replace("(c)", "Tercero: ")
            .replace("•", ". ")
            .replace("\n", ". ")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    fun speak(
        messageId: String,
        text: String,
        voiceProfile: TtsVoiceProfile,
        userRate: Float
    ) {
        val engine = tts
        if (engine == null || !_isReady.value) {
            _ttsError.value = "Motor de voz aún inicializando o no disponible en este dispositivo."
            return
        }
        if (_activeMessageId.value == messageId) {
            stop()
            return
        }
        val naturalText = formatForNaturalSpanishSpeech(text)
        if (naturalText.isBlank()) return

        pickVoiceForProfile(voiceProfile)?.let { selectedVoice ->
            runCatching { engine.voice = selectedVoice }
        }

        // Keep pitch and speech rate within natural human bounds
        val naturalPitch = voiceProfile.pitch.coerceIn(0.92f, 1.06f)
        val naturalRate = (userRate * voiceProfile.rateMultiplier).coerceIn(0.80f, 1.35f)
        engine.setPitch(naturalPitch)
        engine.setSpeechRate(naturalRate)

        _activeMessageId.value = messageId
        val params = Bundle()
        engine.speak(naturalText, TextToSpeech.QUEUE_FLUSH, params, messageId)
    }

    fun stop() {
        runCatching { tts?.stop() }
        _activeMessageId.value = null
    }

    fun release() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        _activeMessageId.value = null
    }
}
