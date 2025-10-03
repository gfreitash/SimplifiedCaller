package br.com.ghfreitas

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

class TTSManager(private val context: Context) {
    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private val TAG = "TTSManager"
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private val handler = Handler(Looper.getMainLooper())
    private var repeatRunnable: Runnable? = null

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.getDefault()
                tts?.setSpeechRate(0.9f) // Slightly slower for clarity

                // Set up utterance listener
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        Log.d(TAG, "TTS started speaking")
                    }

                    override fun onDone(utteranceId: String?) {
                        Log.d(TAG, "TTS finished speaking")
                        releaseAudioFocus()
                    }

                    override fun onError(utteranceId: String?) {
                        Log.e(TAG, "TTS error")
                        releaseAudioFocus()
                    }
                })

                isInitialized = true
                Log.d(TAG, "TTS initialized successfully")
            } else {
                Log.e(TAG, "TTS initialization failed with status: $status")
            }
        }
    }

    fun speak(text: String, repeat: Int = 1) {
        Log.d(TAG, "speak() called with text: '$text', isInitialized: $isInitialized")

        if (!isInitialized) {
            Log.w(TAG, "TTS not initialized yet, cannot speak")
            return
        }

        // Request audio focus to duck the ringtone
        requestAudioFocus()

        tts?.let { engine ->
            // Clear any pending speech
            engine.stop()

            // Speak the text
            for (i in 0 until repeat) {
                val queueMode = if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                engine.speak(text, queueMode, null, "utteranceId_$i")
            }
            Log.d(TAG, "Spoke text $repeat time(s)")
        }
    }

    fun speakRepeating(text: String, intervalMillis: Long = 3000) {
        Log.d(TAG, "speakRepeating() called with text: '$text', interval: ${intervalMillis}ms")

        // Cancel any existing repeating task
        stopRepeating()

        // Create repeating task
        repeatRunnable = object : Runnable {
            override fun run() {
                speak(text, repeat = 1)
                handler.postDelayed(this, intervalMillis)
            }
        }

        // Start immediately, then repeat
        repeatRunnable?.run()
    }

    fun stopRepeating() {
        repeatRunnable?.let { handler.removeCallbacks(it) }
        repeatRunnable = null
        tts?.stop()
        releaseAudioFocus()
    }

    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()

            audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(audioAttributes)
                .build()

            audioFocusRequest?.let { request ->
                val result = audioManager.requestAudioFocus(request)
                Log.d(TAG, "Audio focus request result: $result")
            }
        } else {
            @Suppress("DEPRECATION")
            val result = audioManager.requestAudioFocus(
                null,
                AudioManager.STREAM_VOICE_CALL,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            )
            Log.d(TAG, "Audio focus request result (legacy): $result")
        }
    }

    private fun releaseAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { request ->
                audioManager.abandonAudioFocusRequest(request)
                Log.d(TAG, "Audio focus released")
            }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(null)
            Log.d(TAG, "Audio focus released (legacy)")
        }
    }

    fun stop() {
        // Remove any pending callbacks first
        repeatRunnable?.let { handler.removeCallbacks(it) }
        repeatRunnable = null

        tts?.stop()
        releaseAudioFocus()
    }

    fun shutdown() {
        // Remove any pending callbacks first
        repeatRunnable?.let { handler.removeCallbacks(it) }
        repeatRunnable = null

        releaseAudioFocus()
        tts?.shutdown()
    }
}
