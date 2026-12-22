package com.alam.antigravity.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

data class VoiceTurn(
    val speaker: String, // "user" | "assistant"
    val text: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class VoiceState(
    val liveActive: Boolean = false,
    val dictating: Boolean = false,
    val collapsed: Boolean = false,
    val micMuted: Boolean = false,
    val speakerMuted: Boolean = false,
    val isHearingSpeech: Boolean = false,
    val isTranscribing: Boolean = false,
    val isThinking: Boolean = false,
    val isSpeaking: Boolean = false,
    val speechRate: Float = 1.05f,
    val languageTag: String = "en-IN",
    val audioLevel: Float = 0f,
    val partialText: String = "",
    val lastHeard: String = "",
    val statusText: String = "Listening. Ask anything.",
    val errorText: String = "",
    val sessionStartedMs: Long = 0L,
    val transcriptTurns: List<VoiceTurn> = emptyList()
)

/**
 * Dual-mode Antigravity Voice Engine:
 * 1) Tap Mic Dictation -> inserts transcribed text into Composer
 * 2) Live Voice Chat -> continuous zero-beep AudioRecord VAD + fast cloud WAV STT
 *    (Groq Whisper / Gemini / OpenAI / OpenRouter Gemini) or chime-muted SpeechRecognizer fallback
 *    + natural Devanagari/English TextToSpeech replies + session transcript log.
 */
class AntigravityVoiceEngine(
    private val context: Context,
    private val onDictationResult: (String) -> Unit,
    private val onLiveUtterance: (String) -> Unit
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var hasFastAudioStt: (() -> Boolean)? = null
    var fastAudioTranscribe: (suspend (ByteArray, String) -> Result<String>)? = null

    private var vadRecorder: ContinuousVadRecorder? = null
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mutedStreams = false
    private var savedNotifMuted = false
    private var savedSysMuted = false
    private var unmuteRunnable: Runnable? = null
    private var resumeVadRunnable: Runnable? = null
    private var pendingSrFallback = false
    private var lastDestroyMs = 0L
    private var lastTranscriptNorm = ""
    private var lastTranscriptMs = 0L
    private var activeForDictation = false

    private val _state = MutableStateFlow(VoiceState())
    val state: StateFlow<VoiceState> = _state.asStateFlow()

    init {
        mainHandler.post { initTts() }
    }

    private fun initTts() {
        runCatching {
            tts = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    applyTtsLocale(_state.value.languageTag)
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _state.update { it.copy(isSpeaking = true, statusText = "Speaking…") }
                            vadRecorder?.setPaused(true)
                        }

                        override fun onDone(utteranceId: String?) {
                            _state.update {
                                it.copy(
                                    isSpeaking = false,
                                    statusText = if (it.micMuted) "Mic muted" else "Listening. Ask anything."
                                )
                            }
                            if (_state.value.liveActive && !_state.value.micMuted && !_state.value.isThinking) {
                                scheduleResumeVad(320L)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _state.update { it.copy(isSpeaking = false, statusText = "Listening. Ask anything.") }
                            if (_state.value.liveActive && !_state.value.micMuted && !_state.value.isThinking) {
                                scheduleResumeVad(380L)
                            }
                        }
                    })
                }
            }
        }
    }

    private fun applyTtsLocale(tag: String) {
        val locale = Locale.forLanguageTag(tag)
        val res = tts?.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(Locale("en", "IN"))
        }
        tts?.setSpeechRate(_state.value.speechRate.coerceIn(0.8f, 1.6f))
    }

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun setLanguage(tag: String) {
        _state.update { it.copy(languageTag = tag) }
        if (ttsReady) applyTtsLocale(tag)
    }

    fun cycleSpeechRate() {
        val next = when {
            _state.value.speechRate < 1.0f -> 1.05f
            _state.value.speechRate < 1.15f -> 1.25f
            _state.value.speechRate < 1.35f -> 1.45f
            else -> 0.9f
        }
        _state.update { it.copy(speechRate = next) }
        tts?.setSpeechRate(next)
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.8f, 1.6f)
        _state.update { it.copy(speechRate = clamped) }
        tts?.setSpeechRate(clamped)
    }

    fun toggleCollapsed() {
        _state.update { it.copy(collapsed = !it.collapsed) }
    }

    fun toggleMicMute() {
        val next = !_state.value.micMuted
        _state.update {
            it.copy(
                micMuted = next,
                isHearingSpeech = false,
                statusText = if (next) "Mic muted" else "Listening. Ask anything."
            )
        }
        if (next) {
            vadRecorder?.setPaused(true)
            destroyRecognizer()
        } else if (_state.value.liveActive && !_state.value.isSpeaking && !_state.value.isThinking) {
            startContinuousVad()
        }
    }

    fun toggleSpeakerMute() {
        val next = !_state.value.speakerMuted
        _state.update { it.copy(speakerMuted = next) }
        if (next) stopSpeaking()
    }

    fun setThinking(thinking: Boolean) {
        _state.update {
            it.copy(
                isThinking = thinking,
                statusText = when {
                    !it.liveActive -> it.statusText
                    thinking -> "Thinking…"
                    it.isSpeaking -> "Speaking…"
                    it.micMuted -> "Mic muted"
                    else -> "Listening. Ask anything."
                }
            )
        }
        if (_state.value.liveActive) {
            if (thinking) {
                vadRecorder?.setPaused(true)
            } else if (!_state.value.isSpeaking && !_state.value.micMuted) {
                scheduleResumeVad(350L)
            }
        }
    }

    fun recordAssistantTurn(text: String) {
        if (!_state.value.liveActive || text.isBlank()) return
        _state.update {
            it.copy(transcriptTurns = it.transcriptTurns + VoiceTurn("assistant", text.trim()))
        }
        if (!_state.value.speakerMuted) {
            speak(text)
        } else if (!_state.value.micMuted) {
            scheduleResumeVad(250L)
        }
    }

    fun startDictation() {
        if (!hasMicPermission()) {
            _state.update { it.copy(errorText = "Microphone permission required") }
            return
        }
        if (_state.value.liveActive) stopLiveSession()
        if (_state.value.dictating) {
            destroyRecognizer()
            restoreBeepStreams()
            _state.update { it.copy(dictating = false, audioLevel = 0f) }
            return
        }
        stopSpeaking()
        activeForDictation = true
        _state.update { it.copy(dictating = true, errorText = "", partialText = "") }
        startRecognizerWithCooldown(suppressBeep = false)
    }

    fun startLiveSession() {
        if (!hasMicPermission()) {
            _state.update { it.copy(errorText = "Microphone permission required") }
            return
        }
        stopSpeaking()
        destroyRecognizer()
        activeForDictation = false
        _state.update {
            it.copy(
                liveActive = true,
                dictating = false,
                collapsed = false,
                micMuted = false,
                isThinking = false,
                isTranscribing = false,
                errorText = "",
                partialText = "",
                statusText = "Listening. Ask anything.",
                sessionStartedMs = System.currentTimeMillis(),
                transcriptTurns = emptyList()
            )
        }
        startContinuousVad()
    }

    /** Ends the live session and returns the recorded turns + duration seconds (if any). */
    fun stopLiveSession(): Pair<List<VoiceTurn>, Int> {
        val turns = _state.value.transcriptTurns
        val startMs = _state.value.sessionStartedMs
        val durSec = if (startMs > 0L) ((System.currentTimeMillis() - startMs) / 1000L).toInt().coerceAtLeast(1) else 0
        mainHandler.post {
            resumeVadRunnable?.let { mainHandler.removeCallbacks(it) }
            resumeVadRunnable = null
            pendingSrFallback = false
            stopVad()
            destroyRecognizer()
            stopSpeaking()
            restoreBeepStreams()
            _state.update {
                it.copy(
                    liveActive = false,
                    dictating = false,
                    isHearingSpeech = false,
                    isTranscribing = false,
                    isThinking = false,
                    isSpeaking = false,
                    audioLevel = 0f,
                    partialText = "",
                    sessionStartedMs = 0L,
                    transcriptTurns = emptyList()
                )
            }
        }
        return turns to durSec
    }

    fun speak(rawText: String) {
        if (!ttsReady || rawText.isBlank()) return
        val clean = rawText
            .replace(Regex("```[\\s\\S]*?```"), " code block omitted. ")
            .replace(Regex("[*_`#\\[\\]>`~]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(700)
        if (clean.isEmpty()) return

        mainHandler.post {
            val hasDevanagari = clean.any { it in '\u0900'..'\u097F' }
            applyTtsLocale(
                if (hasDevanagari) "hi-IN" else _state.value.languageTag.let {
                    if (it == "hi-IN") "en-IN" else it
                }
            )
            vadRecorder?.setPaused(true)
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        }
    }

    fun stopSpeaking() {
        runCatching { tts?.stop() }
        _state.update { it.copy(isSpeaking = false) }
    }

    fun release() {
        stopLiveSession()
        mainHandler.post {
            restoreBeepStreams()
            runCatching { tts?.shutdown() }
            tts = null
        }
    }

    private fun startContinuousVad() {
        mainHandler.post {
            if (!_state.value.liveActive || _state.value.micMuted) return@post
            destroyRecognizer()
            val existing = vadRecorder
            if (existing != null && existing.isRunning) {
                existing.setPaused(false)
                _state.update { it.copy(isHearingSpeech = false, statusText = "Listening. Ask anything.", errorText = "") }
                return@post
            }

            val rec = ContinuousVadRecorder(
                onAudioLevel = { level -> _state.update { it.copy(audioLevel = level) } },
                onSpeechStateChanged = { speaking ->
                    _state.update { st ->
                        if (!st.liveActive) st
                        else st.copy(
                            isHearingSpeech = speaking,
                            statusText = if (speaking) "Hearing you…" else if (st.isTranscribing) "Transcribing…" else if (st.isThinking) "Thinking…" else if (st.isSpeaking) "Speaking…" else "Listening. Ask anything."
                        )
                    }
                },
                onUtteranceReady = { wav -> handleVadUtterance(wav) },
                onInitFailed = { reason ->
                    mainHandler.post {
                        _state.update { it.copy(liveActive = false, errorText = reason, statusText = reason) }
                    }
                }
            )
            vadRecorder = rec
            rec.start()
        }
    }

    private fun stopVad() {
        val old = vadRecorder ?: return
        vadRecorder = null
        old.stop()
    }

    private fun scheduleResumeVad(delayMs: Long) {
        resumeVadRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            if (_state.value.liveActive && !_state.value.micMuted && !_state.value.isSpeaking && !_state.value.isThinking) {
                startContinuousVad()
            }
        }
        resumeVadRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    private fun handleVadUtterance(wavBytes: ByteArray) {
        val transcribe = fastAudioTranscribe
        val canCloudStt = (hasFastAudioStt?.invoke() == true) && transcribe != null
        if (canCloudStt && transcribe != null) {
            vadRecorder?.setPaused(true)
            _state.update { it.copy(isTranscribing = true, statusText = "Transcribing…") }
            scope.launch {
                val res = transcribe(wavBytes, _state.value.languageTag)
                val heard = res.getOrNull()?.trim().orEmpty()
                _state.update { it.copy(isTranscribing = false) }
                if (heard.isNotBlank()) {
                    deliverText(heard, live = true)
                } else {
                    if (res.isFailure) {
                        val msg = res.exceptionOrNull()?.message.orEmpty()
                        if (msg.isNotBlank()) _state.update { it.copy(errorText = msg.take(90)) }
                    }
                    if (_state.value.liveActive && !_state.value.micMuted && !_state.value.isSpeaking && !_state.value.isThinking) {
                        vadRecorder?.setPaused(false)
                        _state.update { it.copy(statusText = "Listening. Ask anything.") }
                    }
                }
            }
        } else {
            mainHandler.post {
                if (!_state.value.liveActive || _state.value.micMuted || pendingSrFallback) return@post
                pendingSrFallback = true
                stopVad()
                startRecognizerWithCooldown(suppressBeep = true)
            }
        }
    }

    private fun deliverText(raw: String, live: Boolean) {
        val cleaned = raw.trim().replace(Regex("^[.,!?।\"'`~-]+|[.,!?।\"'`~-]+$"), "").trim()
        val norm = cleaned.lowercase()
        if (norm.length < 2 || norm in PHANTOM_WORDS) return
        val now = System.currentTimeMillis()
        if (norm == lastTranscriptNorm && (now - lastTranscriptMs) < 700L) return
        lastTranscriptNorm = norm
        lastTranscriptMs = now

        if (live) {
            _state.update {
                it.copy(
                    lastHeard = cleaned,
                    partialText = "",
                    errorText = "",
                    transcriptTurns = it.transcriptTurns + VoiceTurn("user", cleaned)
                )
            }
            mainHandler.post { onLiveUtterance(cleaned) }
        } else {
            _state.update { it.copy(dictating = false, lastHeard = cleaned, partialText = "", errorText = "") }
            mainHandler.post { onDictationResult(cleaned) }
        }
    }

    private fun startRecognizerWithCooldown(suppressBeep: Boolean) {
        if (recognizer != null) destroyRecognizer()
        val wait = (360L - (System.currentTimeMillis() - lastDestroyMs)).coerceAtLeast(0L)
        if (wait > 0L) {
            mainHandler.postDelayed({ startRecognizer(suppressBeep) }, wait)
        } else {
            startRecognizer(suppressBeep)
        }
    }

    private fun startRecognizer(suppressBeep: Boolean) {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                pendingSrFallback = false
                _state.update { it.copy(dictating = false, errorText = "Speech recognition unavailable on device") }
                return@post
            }
            if (suppressBeep) muteBeepStreams(2400L)
            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = sr
            val lang = _state.value.languageTag

            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.update { it.copy(isHearingSpeech = true, errorText = "", statusText = "Listening. Ask anything.") }
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {
                    _state.update { it.copy(audioLevel = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)) }
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    _state.update { it.copy(isHearingSpeech = false, audioLevel = 0f) }
                }
                override fun onError(error: Int) {
                    val wasFallback = pendingSrFallback
                    pendingSrFallback = false
                    scheduleUnmute(400L)
                    destroyRecognizer()
                    _state.update { it.copy(dictating = false, isHearingSpeech = false, audioLevel = 0f) }
                    if (wasFallback && _state.value.liveActive && !_state.value.micMuted && !_state.value.isThinking) {
                        scheduleResumeVad(600L)
                    }
                }
                override fun onResults(results: Bundle?) {
                    val wasFallback = pendingSrFallback
                    val wasDictate = activeForDictation
                    pendingSrFallback = false
                    activeForDictation = false
                    val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
                    scheduleUnmute(400L)
                    destroyRecognizer()
                    _state.update { it.copy(dictating = false, isHearingSpeech = false, audioLevel = 0f, partialText = "") }
                    if (heard.isNotBlank()) {
                        deliverText(heard, live = wasFallback && !wasDictate)
                    }
                    if (wasFallback && _state.value.liveActive && !_state.value.micMuted && !_state.value.isThinking) {
                        scheduleResumeVad(550L)
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val part = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
                    if (part.isNotBlank()) _state.update { it.copy(partialText = part) }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            }
            runCatching { sr.startListening(intent) }.onFailure { err ->
                pendingSrFallback = false
                restoreBeepStreams()
                _state.update { it.copy(dictating = false, errorText = err.message ?: "Mic failed") }
            }
        }
    }

    private fun muteBeepStreams(holdMs: Long) {
        runCatching {
            if (!mutedStreams) {
                savedNotifMuted = audioManager.isStreamMute(AudioManager.STREAM_NOTIFICATION)
                savedSysMuted = audioManager.isStreamMute(AudioManager.STREAM_SYSTEM)
                if (!savedNotifMuted) audioManager.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_MUTE, 0)
                if (!savedSysMuted) audioManager.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0)
                mutedStreams = true
            }
            scheduleUnmute(holdMs)
        }
    }

    private fun scheduleUnmute(delayMs: Long) {
        unmuteRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable { restoreBeepStreams() }
        unmuteRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    private fun restoreBeepStreams() {
        unmuteRunnable?.let { mainHandler.removeCallbacks(it) }
        unmuteRunnable = null
        if (!mutedStreams) return
        runCatching {
            if (!savedNotifMuted) audioManager.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_UNMUTE, 0)
            if (!savedSysMuted) audioManager.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0)
        }
        mutedStreams = false
    }

    private fun destroyRecognizer() {
        val old = recognizer ?: return
        recognizer = null
        lastDestroyMs = System.currentTimeMillis()
        runCatching { old.cancel(); old.destroy() }
    }

    companion object {
        private val PHANTOM_WORDS = setOf(
            "thank you", "thanks", "thanks for watching", "subscribe", "bye",
            "silence", "uh", "um", "hm", "hmm", "धन्यवाद", "शुक्रिया"
        )
    }
}
