package com.elishaazaria.sayboard.recognition.recognizers.sources

import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.Observer
import com.elishaazaria.sayboard.R
import com.elishaazaria.sayboard.data.VoskLocalModel
import com.elishaazaria.sayboard.recognition.SherpaParams
import com.elishaazaria.sayboard.recognition.SherpaParamsStore
import com.elishaazaria.sayboard.recognition.recognizers.Recognizer
import com.elishaazaria.sayboard.recognition.recognizers.RecognizerSource
import com.elishaazaria.sayboard.recognition.recognizers.RecognizerState
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.io.File
import java.util.Locale
import java.util.concurrent.Executor

/**
 * sherpa-onnx streaming Zipformer transducer engine (supports X-ASR-zh-en 160/480/960ms int8).
 * All native JNI calls are serialized behind [lock] to prevent concurrent access crashes.
 */
class SherpaLocal(private val localModel: VoskLocalModel) : RecognizerSource {
    private val stateMLD = MutableLiveData(RecognizerState.NONE)
    override val stateLD: LiveData<RecognizerState>
        get() = stateMLD

    private val modelDir: File get() = File(localModel.path)

    // 同一模型目录共用一把锁（可能同时存在多个实例：IME 重建后复用了缓存里的 recognizer）
    private val lock: Any get() = SherpaModelCache.lockFor(modelDir)
    private var onlineRecognizer: OnlineRecognizer? = null
    private var onlineStream: OnlineStream? = null
    private var myRecognizer: SherpaRecognizerAdapter? = null

    /** 已建好的 recognizer 用的是哪套参数（改了参数要重建） */
    @Volatile
    private var builtSignature: String = ""

    /** 加载中的回调（仅主线程读写）；非空 = 已有一次加载在跑 */
    private var pendingOnLoaded: Observer<RecognizerSource?>? = null

    override val recognizer: Recognizer
        get() = myRecognizer!!

    @Volatile
    private var lastErrorMessage: Int = 0
    override val errorMessage: Int
        get() = lastErrorMessage

    override val closed: Boolean
        get() = synchronized(lock) { onlineRecognizer == null || myRecognizer == null }

    // X-ASR zh-en already outputs natural punctuation and spacing; avoid extra spaces for zh/ja.
    override val addSpaces: Boolean
        get() = !listOf("ja", "zh").contains(localModel.locale.language)

    override val name: String
        get() = localModel.filename.ifBlank { localModel.locale.displayName ?: "" }

    override val locale: Locale
        get() = localModel.locale

    override fun initialize(executor: Executor, onLoaded: Observer<RecognizerSource?>) {
        // 冷启动时 onCreate 和 onBindInput 会连着调两次：只加载一次，只回调最后一个
        if (pendingOnLoaded != null) {
            pendingOnLoaded = onLoaded
            return
        }
        // 已加载（热路径）：判完就出锁，绝不在持锁期间回调 onLoaded。
        // 之前是在 synchronized(lock) 里调 onLoaded → ModelManager.start() →
        // MySpeechService.stop() 会 join() 识别线程，而识别线程此刻正卡在
        // acceptWaveForm 的 synchronized(lock) 上 → 互等，主线程永久卡死。
        val params = SherpaParamsStore.get(modelDir.absolutePath)
        val sig = params.signature()
        val alreadyLoaded = synchronized(lock) {
            onlineRecognizer != null && myRecognizer != null && builtSignature == sig
        }
        if (alreadyLoaded) {
            stateMLD.postValue(RecognizerState.READY)
            onLoaded.onChanged(this)
            return
        }
        // 参数被改过（长按模型 → 参数页）→ 旧 session 作废，下面按新参数重建
        if (builtSignature.isNotEmpty() && builtSignature != sig) {
            Log.i(TAG, "params changed, rebuilding recognizer (${builtSignature} -> ${sig})")
            close(true)
        }
        // 快路径：进程里已经有该模型加载好的 OnlineRecognizer（上次会话保活）→ 只建新 stream
        val cached = SherpaModelCache.get(modelDir, sig)
        if (cached != null) {
            val tHit = System.currentTimeMillis()
            try {
                val cachedStream = synchronized(lock) { cached.createStream() }
                synchronized(lock) {
                    onlineRecognizer = cached
                    onlineStream = cachedStream
                    myRecognizer = SherpaRecognizerAdapter(
                        lock = lock,
                        recognizerProvider = { onlineRecognizer },
                        streamProvider = { onlineStream },
                        locale = localModel.locale,
                    )
                }
                builtSignature = sig
                lastErrorMessage = 0
                Log.i(TAG, "cache hit: reused recognizer for ${modelDir.name} in ${System.currentTimeMillis() - tHit}ms")
                stateMLD.postValue(RecognizerState.READY)
                onLoaded.onChanged(this)
                return
            } catch (t: Throwable) {
                Log.w(TAG, "cached recognizer is unusable, reloading", t)
                SherpaModelCache.evict(modelDir)
            }
        }

        pendingOnLoaded = onLoaded
        stateMLD.postValue(RecognizerState.LOADING)
        val mainHandler = Handler(Looper.getMainLooper())
        executor.execute {
            val tLoad = System.currentTimeMillis()
            try {
                val created = createRecognizer(modelDir, params)
                val createdStream = created.createStream()

                synchronized(lock) {
                    onlineRecognizer = created
                    onlineStream = createdStream
                    myRecognizer = SherpaRecognizerAdapter(
                        lock = lock,
                        recognizerProvider = { onlineRecognizer },
                        streamProvider = { onlineStream },
                        locale = localModel.locale,
                    )
                }
                SherpaModelCache.store(modelDir, sig, created)
                builtSignature = sig
                Log.i(TAG, "loaded recognizer from disk in ${System.currentTimeMillis() - tLoad}ms (${modelDir.name})")
                lastErrorMessage = 0
                stateMLD.postValue(RecognizerState.READY)
                mainHandler.post { deliverLoaded(this) }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to initialize sherpa-onnx model at ${localModel.path}", t)
                lastErrorMessage = R.string.mic_error_no_recognizers
                stateMLD.postValue(RecognizerState.ERROR)
                mainHandler.post { deliverLoaded(null) }
            }
        }
    }

    private fun deliverLoaded(result: RecognizerSource?) {
        val callback = pendingOnLoaded
        pendingOnLoaded = null
        callback?.onChanged(result)
    }

    override fun close(freeRAM: Boolean) {
        synchronized(lock) {
            if (freeRAM) {
                SherpaModelCache.evict(modelDir)
                try {
                    onlineStream?.release()
                } catch (_: Throwable) {
                }
                try {
                    onlineRecognizer?.release()
                } catch (_: Throwable) {
                }
                onlineStream = null
                onlineRecognizer = null
                myRecognizer = null
                builtSignature = ""
                stateMLD.postValue(RecognizerState.CLOSED)
            } else {
                val rec = onlineRecognizer
                val st = onlineStream
                if (rec != null && st != null) {
                    try {
                        rec.reset(st)
                    } catch (_: Throwable) {
                    }
                    stateMLD.postValue(RecognizerState.IN_RAM)
                }
            }
        }
    }

    private class SherpaRecognizerAdapter(
        private val lock: Any,
        private val recognizerProvider: () -> OnlineRecognizer?,
        private val streamProvider: () -> OnlineStream?,
        override val locale: Locale?,
    ) : Recognizer {
        override val sampleRate: Float = SAMPLE_RATE

        private var floatScratch = FloatArray(4096)
        private var lastResultText: String = ""
        private var lastPartialText: String = ""

        override fun reset() {
            synchronized(lock) {
                val rec = recognizerProvider() ?: return
                val st = streamProvider() ?: return
                rec.reset(st)
                lastResultText = ""
                lastPartialText = ""
            }
        }

        override fun acceptWaveForm(buffer: ShortArray?, nread: Int): Boolean {
            if (buffer == null || nread <= 0) return false
            synchronized(lock) {
                val rec = recognizerProvider() ?: return false
                val st = streamProvider() ?: return false

                if (floatScratch.size < nread) {
                    floatScratch = FloatArray(nread)
                }
                for (i in 0 until nread) {
                    floatScratch[i] = buffer[i] / 32768.0f
                }
                val chunk = if (floatScratch.size == nread) floatScratch else floatScratch.copyOf(nread)

                st.acceptWaveform(samples = chunk, sampleRate = SAMPLE_RATE.toInt())
                while (rec.isReady(st)) {
                    rec.decode(st)
                }

                val text = SherpaTextNormalizer.normalize(rec.getResult(st).text, locale)
                return if (rec.isEndpoint(st)) {
                    lastResultText = text
                    lastPartialText = ""
                    rec.reset(st)
                    true
                } else {
                    lastPartialText = text
                    false
                }
            }
        }

        override fun getResult(): String = synchronized(lock) {
            val out = lastResultText
            lastResultText = ""
            out
        }

        override fun getPartialResult(): String = synchronized(lock) {
            lastPartialText
        }

        override fun getFinalResult(): String = synchronized(lock) {
            val rec = recognizerProvider() ?: return ""
            val st = streamProvider() ?: return ""
            // Tail silence helps avoid clipping the last character on stop
            val tailSilence = FloatArray(4800) // 300ms @ 16kHz
            st.acceptWaveform(samples = tailSilence, sampleRate = SAMPLE_RATE.toInt())
            st.inputFinished()
            while (rec.isReady(st)) {
                rec.decode(st)
            }
            val finalText = SherpaTextNormalizer.normalize(rec.getResult(st).text, locale)
            rec.reset(st)
            lastResultText = ""
            lastPartialText = ""
            finalText
        }
    }

    data class TransducerFiles(
        val encoder: File,
        val decoder: File,
        val joiner: File,
        val tokens: File,
    )

    companion object {
        private const val TAG = "SherpaLocal"
        private const val SAMPLE_RATE = 16000.0f

        /**
         * 建 OnlineRecognizer（含 JNI 库加载 + ONNX session 建会话）。
         * 单独抽出来给 SherpaWarmup 预热用 —— 运行时常驻内存的关键就是这份 session。
         */
        fun createRecognizer(
            modelDir: File,
            params: SherpaParams = SherpaParams.OFFICIAL,
        ): OnlineRecognizer {
            val files = resolveTransducerFiles(modelDir)
            val recConfig = OnlineRecognizerConfig(
                featConfig = FeatureConfig(
                    sampleRate = SAMPLE_RATE.toInt(),
                    featureDim = 80,
                ),
                modelConfig = OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(
                        encoder = files.encoder.absolutePath,
                        decoder = files.decoder.absolutePath,
                        joiner = files.joiner.absolutePath,
                    ),
                    tokens = files.tokens.absolutePath,
                    numThreads = params.numThreads.coerceIn(1, 8),
                    debug = false,
                    provider = "cpu",
                ),
                endpointConfig = EndpointConfig(
                    rule1 = EndpointRule(false, params.rule1Silence, 0.0f),
                    rule2 = EndpointRule(true, params.rule2Silence, 0.0f),
                    rule3 = EndpointRule(false, 0.0f, params.rule3Length),
                ),
                enableEndpoint = params.enableEndpoint,
                decodingMethod = if (params.decodingMethod == SherpaParams.BEAM) SherpaParams.BEAM else SherpaParams.GREEDY,
                maxActivePaths = params.maxActivePaths.coerceIn(1, 8),
                blankPenalty = params.blankPenalty,
            )
            return OnlineRecognizer(assetManager = null, config = recConfig)
        }

        fun isValidModelDir(modelDir: File): Boolean {
            if (!modelDir.isDirectory) return false
            val names = modelDir.listFiles()?.filter { it.isFile && it.length() > 0L }?.map { it.name }.orEmpty()
            return names.any { it.startsWith("encoder") && it.endsWith(".onnx") } &&
                names.any { it.startsWith("decoder") && it.endsWith(".onnx") } &&
                names.any { it.startsWith("joiner") && it.endsWith(".onnx") } &&
                names.any { it.startsWith("tokens") && it.endsWith(".txt") }
        }

        fun resolveTransducerFiles(modelDir: File): TransducerFiles {
            require(modelDir.isDirectory) { "Model dir not found: ${modelDir.absolutePath}" }
            val files = modelDir.listFiles()?.filter { it.isFile && it.length() > 0L }.orEmpty()
            fun pick(prefix: String, ext: String): File {
                val int8 = files.firstOrNull {
                    it.name.startsWith(prefix) && it.name.contains("int8") && it.name.endsWith(ext)
                }
                if (int8 != null) return int8
                return files.firstOrNull {
                    it.name.startsWith(prefix) && it.name.endsWith(ext)
                } ?: error("Missing $prefix*$ext in ${modelDir.absolutePath}")
            }
            return TransducerFiles(
                encoder = pick("encoder", ".onnx"),
                decoder = pick("decoder", ".onnx"),
                joiner = pick("joiner", ".onnx"),
                tokens = pick("tokens", ".txt"),
            )
        }
    }
}
