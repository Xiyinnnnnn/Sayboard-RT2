package com.elishaazaria.sayboard.recognition

/**
 * Local replacement for org.vosk.android.RecognitionListener so the IME and
 * RecognitionService no longer depend on Vosk.
 */
interface RecognitionListener {
    fun onPartialResult(hypothesis: String)
    fun onResult(hypothesis: String)
    fun onFinalResult(hypothesis: String)
    fun onError(exception: Exception)
    fun onTimeout()
}
