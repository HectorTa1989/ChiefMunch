package com.hectorta.chiefmunch.services.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.hectorta.chiefmunch.data.KeyStore
import com.hectorta.chiefmunch.data.PreferencesStore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.Locale

/**
 * On-device speech recognition using Android SpeechRecognizer (free, no API key).
 * Falls back gracefully when speech recognition is unavailable.
 * Ported from fud-ai SpeechService (MIT). Only package name changed.
 */
class SpeechService(
    private val prefs: PreferencesStore,
    private val keyStore: KeyStore
) {
    fun isAvailable(context: Context): Boolean =
        SpeechRecognizer.isRecognitionAvailable(context)

    /**
     * Returns a Flow that emits recognised text when the user stops speaking,
     * or an empty string on error. Call [SpeechRecognizer.destroy] when done.
     */
    fun recognise(context: Context, locale: Locale = Locale.getDefault()): Flow<String> =
        callbackFlow {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle?) {
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull() ?: ""
                    trySend(text)
                    close()
                }
                override fun onError(error: Int) { trySend(""); close() }
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            recognizer.startListening(intent)
            awaitClose { recognizer.destroy() }
        }
}
