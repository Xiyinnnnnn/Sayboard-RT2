package com.elishaazaria.sayboard.recognition

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.app.ActivityCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.elishaazaria.sayboard.R
import com.elishaazaria.sayboard.data.InstalledModelReference
import com.elishaazaria.sayboard.ime.ViewManager
import com.elishaazaria.sayboard.recognition.recognizers.RecognizerSource
import com.elishaazaria.sayboard.recognition.recognizers.providers.Providers
import com.elishaazaria.sayboard.sayboardPreferenceModel
import com.elishaazaria.sayboard.recognition.RecognitionListener
import java.io.IOException
import java.util.Locale
import java.util.concurrent.Executor
import java.util.concurrent.Executors

class ModelManager(
    private val context: Context,
    private val listener: Listener
) {
    private val prefs by sayboardPreferenceModel()
    private var speechService: MySpeechService? = null
    var isRunning = false
        private set

    val openSettingsOnMic: Boolean
        get() = recognizerSources.size == 0

    private var recognizerSourceProviders = Providers(context)

    private var recognizerSourceModels: List<InstalledModelReference> = listOf()
    private var recognizerSources: MutableList<RecognizerSource> = ArrayList()
    private var currentRecognizerSourceIndex = 0
    private var currentRecognizerSource: RecognizerSource? = null
    private val executor: Executor = Executors.newSingleThreadExecutor()


    private val bundledModelReadyListener: () -> Unit = {
        // 后台释放完成（主线程回调）→ 重算模型列表；原本一个模型都没有的话，
        // 顺手按「立即聆听」设置把识别器初始化起来，避免键盘停在无模型错误态。
        val hadNoModels = recognizerSources.isEmpty()
        reloadModels()
        if (hadNoModels && recognizerSources.isNotEmpty()) {
            initializeFirstLocale(prefs.logicListenImmediately.get())
        }
    }

    init {
        BundledModelInstaller.addOnReadyListener(bundledModelReadyListener)
        reloadModels()
    }

    private fun initializeRecognizer(autoStart: Boolean, attributionContext: Context? = null) {
        if (recognizerSources.size == 0) {
            return
        }
        val source = recognizerSources[currentRecognizerSourceIndex]
        currentRecognizerSource = source
        listener.onRecognizerSource(source)

        val onLoaded = Observer { r: RecognizerSource? ->
            // 加载回调可能晚到（关键盘/销毁 IME 已经把 source 释放了）→ 不再启动
            if (autoStart && r != null && source === currentRecognizerSource && !source.closed) {
                start(attributionContext) // execute after initialize
            }
        }
        source.initialize(executor, onLoaded)
    }

    val currentRecognizerSourceAddSpaces: Boolean
        get() = currentRecognizerSource?.addSpaces ?: true

    fun switchToNextRecognizer(autoStart: Boolean, attributionContext: Context? = null) {
        if (recognizerSources.size == 0 || recognizerSources.size == 1) return
        stop(true)
        currentRecognizerSourceIndex++
        if (currentRecognizerSourceIndex >= recognizerSources.size) {
            currentRecognizerSourceIndex = 0
        }
        initializeRecognizer(autoStart, attributionContext) // start is called after the recognizer is initialized
    }

    fun switchToRecognizerOfLocale(
        locale: Locale,
        autoStart: Boolean,
        attributionContext: Context? = null
    ): Boolean {
        var bestSource = -1
        var foundLanguage = false
        var foundCountry = false

        recognizerSources.forEachIndexed { index, recognizerSource ->
            if (recognizerSource.locale.language == locale.language) {
                if (recognizerSource.locale.country == locale.country) {
                    if (recognizerSource.locale.variant == locale.variant) {
                        // Same language, country, and variant
                        bestSource = index
                        foundLanguage = true
                        foundCountry = true
                        return@forEachIndexed
                    } else if (!foundCountry) {
                        // Same language and country, but not variant
                        bestSource = index
                        foundLanguage = true
                        foundCountry = true
                    }
                } else if (!foundLanguage) {
                    // Same language, but not country
                    foundLanguage = true
                    bestSource = index
                }
            } else if (recognizerSource.locale == Locale.ROOT && !foundLanguage && bestSource == -1) {
                // A root locale. Pick it if we didn't find anything.
                bestSource = index
            }
        }

        if (bestSource == -1) {
            return false
        }

        stop(true)
        currentRecognizerSourceIndex = bestSource

        initializeRecognizer(
            autoStart,
            attributionContext
        ) // start is called after the recognizer is initialized

        return true
    }

    fun initializeFirstLocale(autoStart: Boolean, attributionContext: Context? = null): Boolean {
        if (recognizerSources.size == 0) {
            listener.onError(ErrorType.NO_RECOGNIZERS_INSTALLED)
            listener.onStateChanged(State.STATE_ERROR)
            return false
        }

        currentRecognizerSourceIndex = 0
        initializeRecognizer(autoStart, attributionContext)
        return true
    }

    fun start(attributionContext: Context? = null) {
        val source = currentRecognizerSource
        if (source == null) {
            Log.w(
                TAG,
                "currentRecognizerSource is null!"
            )
            return
        }
        if (source.closed) {
            Log.w(
                TAG,
                "Trying to start a closed Recognizer Source: ${source.name}"
            )
            return
        }
        releaseSpeechService()
        isRunning = true
        listener.onStateChanged(State.STATE_LISTENING)
        try {
            // closed 检查与取 recognizer 之间有窗口：并发 close() 会把底层对象置空（曾致
            // NPE 打死 IME 进程 → 下次开键盘又从头加载模型），这里取不到就安静退出。
            val recognizer = try {
                source.recognizer
            } catch (t: Throwable) {
                Log.w(TAG, "Recognizer not available yet, not starting", t)
                listener.onStateChanged(State.STATE_STOPPED)
                return
            }
            if (ActivityCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            speechService = MySpeechService(recognizer, recognizer.sampleRate, attributionContext)
            speechService!!.recordDevice = recordDevice
            speechService!!.startListening(listener)
        } catch (e: IOException) {
            listener.onError(ErrorType.MIC_IN_USE)
            listener.onStateChanged(State.STATE_ERROR)
        }
    }

    private var pausedState = false

    fun reloadModels() {
        // 预置模型：不在这里等 —— 不在主线程阻塞（首启 165MB 释放要几十秒）。
        // 已就绪 → 继续走原逻辑；未就绪 → 后台继续拷，完成后由 addOnReadyListener 回调重进本函数。
        if (!BundledModelInstaller.isReady(context)) {
            BundledModelInstaller.ensureInstalledAsync(context)
            return
        }
        reloadModelsInternal()
    }

    private fun reloadModelsInternal() {

        // TODO: make sure we actually need this
//        val newModels = prefs.modelsOrder.get()
//        if (newModels == recognizerSourceModels) {
//            if (autoStart) {
//                if (currentRecognizerSource != null) {
//                    start()
//                }
//            }
//            return
//        }

        val newModels = prefs.modelsOrder.get()
        if (newModels == recognizerSourceModels)
            return

        recognizerSources.clear()
        recognizerSourceModels = newModels
        recognizerSourceModels.forEach { model ->
            recognizerSourceProviders.recognizerSourceForModel(model)?.let {
                recognizerSources.add(it)
            }
        }

        if (recognizerSources.size == 0) {
            listener.onError(ErrorType.NO_RECOGNIZERS_INSTALLED)
            listener.onStateChanged(State.STATE_ERROR)
        }
    }

    fun pause(checked: Boolean) {
        if (speechService != null) {
            speechService!!.setPause(checked)
            pausedState = checked
            if (checked) {
                listener.onStateChanged(State.STATE_PAUSED)
            } else {
                listener.onStateChanged(State.STATE_LISTENING)
            }
        } else {
            pausedState = false
        }
    }

    val isPaused: Boolean
        get() = pausedState && speechService != null

    fun stop(forceFreeRam: Boolean = false) {
        // 不能丢给 executor：它可能正忙着加载模型，旧录音线程会继续跑、继续上屏
        releaseSpeechService()
        isRunning = false
        stopRecognizerSource(forceFreeRam || !prefs.logicKeepModelInRam.get())
    }

    private fun releaseSpeechService() {
        speechService?.let {
            it.stop()
            it.shutdown()
        }
        speechService = null
    }

    private fun stopRecognizerSource(freeRam: Boolean) {
        currentRecognizerSource?.let {
            executor.execute {
                it.close(freeRam)
            }
        }
        listener.onStateChanged(State.STATE_STOPPED)
    }

    fun onDestroy() {
        BundledModelInstaller.removeOnReadyListener(bundledModelReadyListener)
        // IME 服务被销毁（典型场景：说完话自动切回小企鹅）时，
        // 「模型常驻内存」开启则保留已加载的 sherpa 识别器（走进程级 SherpaModelCache），
        // 否则照旧释放显存/内存。
        stop(forceFreeRam = !prefs.logicKeepModelInRam.get())
    }

    var recordDevice: AudioDeviceInfo? = null
        set(value) {
            field = value
            speechService?.recordDevice = value
        }

    companion object {
        private const val TAG = "ModelManager"
    }

    interface Listener : RecognitionListener {
        fun onStateChanged(state: State)

        fun onError(type: ErrorType)

        fun onRecognizerSource(source: RecognizerSource)
    }

    enum class State {
        STATE_INITIAL, STATE_LOADING, STATE_READY, STATE_LISTENING, STATE_PAUSED, STATE_ERROR, STATE_STOPPED
    }

    enum class ErrorType {
        MIC_IN_USE, NO_RECOGNIZERS_INSTALLED
    }
}
