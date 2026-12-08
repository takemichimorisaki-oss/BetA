package com.example.data.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.model.TtsVoiceProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "SenseiTtsManager"

class SenseiTtsManager(context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _activeMessageId = MutableStateFlow<String?>(null)
    val activeMessageId: StateFlow<String?> = _activeMessageId.asStateFlow()

    private val _ttsError = MutableStateFlow<String?>(null)
    val ttsError: StateFlow<String?> = _ttsError.asStateFlow()

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext, this)
        }.onFailure {
            Log.e(TAG, "Failed to initialize TextToSpeech", it)
            _ttsError.value = "El motor de voz del dispositivo no está disponible."
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            val spanishEs = Locale("es", "ES")
            val spanishMx = Locale("es", "MX")
            val result = when {
                engine.isLanguageAvailable(spanishMx) >= TextToSpeech.LANG_AVAILABLE ->
                    engine.setLanguage(spanishMx)
                engine.isLanguageAvailable(spanishEs) >= TextToSpeech.LANG_AVAILABLE ->
                    engine.setLanguage(spanishEs)
                else -> engine.setLanguage(Locale.getDefault())
            }
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                _ttsError.value = "Idioma español de voz no instalado; se usará la voz predeterminada."
            }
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
        } else {
            _isReady.value = false
            _ttsError.value = "No se pudo activar la lectura en voz alta en este dispositivo."
        }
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
        val cleanText = text.replace(Regex("[*_#`]"), " ").trim()
        if (cleanText.isBlank()) return

        engine.setPitch(voiceProfile.pitch)
        engine.setSpeechRate((userRate * voiceProfile.rateMultiplier).coerceIn(0.6f, 2.0f))
        _activeMessageId.value = messageId
        engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, messageId)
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
