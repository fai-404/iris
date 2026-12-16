package com.example.irisapp

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class SpeechManager(
    private val context: Context,
    private val onState: (String) -> Unit,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onFail: (String) -> Unit,
    private val onLevel: (Float) -> Unit = {}
) {
    private var recognizer: SpeechRecognizer? = null

    fun isAvailable() = SpeechRecognizer.isRecognitionAvailable(context)

    fun start() {
        stop()
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).also {
            it.setRecognitionListener(listener)
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")   // use "en-IN" on a real phone
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        recognizer?.startListening(intent)
    }

    fun stop() {
        recognizer?.destroy()
        recognizer = null
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = onState("Listening...")
        override fun onBeginningOfSpeech() = onState("Hearing you...")
        override fun onEndOfSpeech() = onState("Processing...")

        override fun onRmsChanged(rmsdB: Float) {
            // rmsdB is roughly -2 (silence) to 10 (loud). Turn it into 0..1
            onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
        }

        override fun onPartialResults(partialResults: Bundle?) {
            partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.let(onPartial)
        }

        override fun onResults(results: Bundle?) {
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            if (text.isNullOrBlank()) onFail("I did not hear anything. Tap and try again")
            else onFinal(text)
        }

        override fun onError(error: Int) {
            onFail(
                when (error) {
                    3 -> "Cannot hear the microphone (error 3). Check the emulator microphone setting"
                    5 -> "Speech service problem (error 5). Update the Google app and try again"
                    6, 7 -> "I did not hear anything. Tap and try again"
                    8 -> "Please wait a moment and try again"
                    9 -> "Microphone permission is needed"
                    1, 2, 4 -> "Speech needs an internet connection (error $error)"
                    11 -> "Speech service disconnected (error 11). Tap and try again"
                    12, 13 -> "Language not available (error $error)"
                    else -> "Something went wrong (error $error)"
                }
            )
        }

        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}