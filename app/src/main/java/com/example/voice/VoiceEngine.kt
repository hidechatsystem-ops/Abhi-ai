package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceEngine"

class VoiceEngine(
    private val context: Context,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onRecognitionError: (String, Boolean) -> Unit,
    private val onSpeakingStarted: () -> Unit,
    private val onSpeakingFinished: () -> Unit
) {
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false
    private var activeUtteranceId: String? = null
    private var lastSpokenHash: Int = 0
    private var lastSpokenTimeMs: Long = 0L

    private val _rmsNormalized = MutableStateFlow(0f)
    val rmsNormalized: StateFlow<Float> = _rmsNormalized.asStateFlow()

    private val _isTtsReady = MutableStateFlow(false)
    val isTtsReady: StateFlow<Boolean> = _isTtsReady.asStateFlow()

    init {
        initTextToSpeech()
    }

    private fun initTextToSpeech() {
        try {
            textToSpeech = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    _isTtsReady.value = true
                    textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            if (utteranceId == activeUtteranceId) {
                                mainScope.launch { onSpeakingStarted() }
                            }
                        }

                        override fun onDone(utteranceId: String?) {
                            if (utteranceId == activeUtteranceId) {
                                activeUtteranceId = null
                                mainScope.launch { onSpeakingFinished() }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            if (utteranceId == activeUtteranceId) {
                                activeUtteranceId = null
                                mainScope.launch { onSpeakingFinished() }
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            if (utteranceId == activeUtteranceId) {
                                activeUtteranceId = null
                                mainScope.launch { onSpeakingFinished() }
                            }
                        }
                    })
                } else {
                    Log.w(TAG, "TextToSpeech init returned status=$status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TextToSpeech", e)
        }
    }

    fun isRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(languageTag: String) {
        stopSpeaking() // Interrupt AI immediately when user starts speaking.
        stopListening()

        if (!isRecognitionAvailable()) {
            onRecognitionError(
                "Speech recognition service is not available on this device. You can type your message below.",
                false
            )
            return
        }

        mainScope.launch {
            try {
                val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                speechRecognizer = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _rmsNormalized.value = 0.08f
                    }

                    override fun onBeginningOfSpeech() {
                        _rmsNormalized.value = 0.25f
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _rmsNormalized.value = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _rmsNormalized.value = 0f
                    }

                    override fun onError(error: Int) {
                        _rmsNormalized.value = 0f
                        val (message, isNoInput) = mapSpeechError(error)
                        onRecognitionError(message, isNoInput)
                    }

                    override fun onResults(results: Bundle?) {
                        _rmsNormalized.value = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull()?.trim().orEmpty()
                        if (text.isBlank()) {
                            onRecognitionError(
                                "I did not hear anything clearly. Please tap the mic and speak again.",
                                true
                            )
                        } else {
                            onFinalResult(text)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val text = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (text.isNotEmpty()) {
                            onPartialResult(text)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                val effectiveLang = when (languageTag) {
                    "hi-IN", "mai-IN" -> "hi-IN"
                    "en-IN" -> "en-IN"
                    else -> Locale.getDefault().toLanguageTag().ifBlank { "en-IN" }
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, effectiveLang)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, effectiveLang)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                    putExtra(
                        RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                        1200L
                    )
                }

                recognizer.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Error starting SpeechRecognizer", e)
                _rmsNormalized.value = 0f
                onRecognitionError(
                    "Unable to start microphone listening. Please retry.",
                    false
                )
            }
        }
    }

    fun stopListening() {
        mainScope.launch {
            _rmsNormalized.value = 0f
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            } catch (e: Exception) {
                Log.w(TAG, "SpeechRecognizer cleanup warning", e)
            } finally {
                speechRecognizer = null
            }
        }
    }

    fun speak(text: String, languageCode: String, speechRate: Float, forceReplay: Boolean = false) {
        val cleanText = sanitizeForSpeech(text)
        if (cleanText.isBlank()) {
            onSpeakingFinished()
            return
        }

        // Guard against duplicate back-to-back playback unless user explicitly taps Replay.
        val hash = cleanText.hashCode()
        val now = System.currentTimeMillis()
        if (!forceReplay && hash == lastSpokenHash && now - lastSpokenTimeMs < 3_000L) {
            return
        }

        if (!ttsReady || textToSpeech == null) {
            Log.w(TAG, "TTS not ready yet; skipping audio playback.")
            onSpeakingFinished()
            return
        }

        lastSpokenHash = hash
        lastSpokenTimeMs = now

        val tts = textToSpeech ?: return
        val targetLocale = selectLocale(languageCode)
        val langAvailability = tts.isLanguageAvailable(targetLocale)
        if (langAvailability >= TextToSpeech.LANG_AVAILABLE) {
            tts.language = targetLocale
            pickBestVoice(tts, targetLocale)
        } else {
            val fallbackLocale = Locale("en", "IN")
            if (tts.isLanguageAvailable(fallbackLocale) >= TextToSpeech.LANG_AVAILABLE) {
                tts.language = fallbackLocale
            } else {
                tts.language = Locale.US
            }
        }

        tts.setSpeechRate(speechRate.coerceIn(0.65f, 1.5f))
        tts.setPitch(1.0f)

        val utteranceId = UUID.randomUUID().toString()
        activeUtteranceId = utteranceId
        tts.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun stopSpeaking() {
        activeUtteranceId = null
        try {
            textToSpeech?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS", e)
        }
    }

    fun playWelcomeChime() {
        playWelcomeBeep()
    }

    companion object {
        fun playWelcomeBeep() {
            try {
                val toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 35)
                toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 160)
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    try {
                        toneGen.release()
                    } catch (_: Exception) {
                    }
                }, 260L)
            } catch (e: Exception) {
                Log.w(TAG, "Welcome chime skipped: ${e.message}")
            }
        }
    }

    private fun selectLocale(languageCode: String): Locale = when (languageCode) {
        "hi", "hi-IN", "mai", "mai-IN" -> Locale("hi", "IN")
        "hinglish" -> Locale("en", "IN")
        else -> Locale("en", "IN")
    }

    private fun pickBestVoice(tts: TextToSpeech, targetLocale: Locale) {
        try {
            val matching = tts.voices?.filter {
                it.locale.language.equals(targetLocale.language, ignoreCase = true)
            }.orEmpty()
            val preferred = matching
                .sortedWith(
                    compareByDescending<android.speech.tts.Voice> {
                        it.locale.country.equals(targetLocale.country, ignoreCase = true)
                    }.thenByDescending { !it.isNetworkConnectionRequired }
                        .thenByDescending { it.quality }
                )
                .firstOrNull()
            if (preferred != null) {
                tts.voice = preferred
            }
        } catch (e: Exception) {
            Log.w(TAG, "Voice selection fallback used: ${e.message}")
        }
    }

    private fun sanitizeForSpeech(raw: String): String =
        raw.replace(Regex("\\*\\*|__|`|#|>"), "")
            .replace(Regex("\\[\\[PHOTO_QUERY:.*?\\]\\]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun mapSpeechError(error: Int): Pair<String, Boolean> = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH ->
            "I could not catch that clearly. Please speak closer to the mic and try again." to true
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
            "No speech detected. Tap the mic whenever you are ready." to true
        SpeechRecognizer.ERROR_AUDIO ->
            "Audio recording issue detected. Please check your microphone and retry." to false
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
            "Microphone permission is required for voice listening." to false
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "Speech recognition needs an internet connection. Please check your network." to false
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
            "Voice recognizer is busy right now. Please wait a second and try again." to false
        SpeechRecognizer.ERROR_SERVER ->
            "Voice service encountered a temporary issue. Please retry." to false
        SpeechRecognizer.ERROR_CLIENT ->
            "Listening paused." to true
        else ->
            "Could not process voice input. Please try again." to false
    }

    fun release() {
        stopListening()
        stopSpeaking()
        try {
            textToSpeech?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "TTS shutdown warning", e)
        } finally {
            textToSpeech = null
        }
        mainScope.cancel()
    }
}
