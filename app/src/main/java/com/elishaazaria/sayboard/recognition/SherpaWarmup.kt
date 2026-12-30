package com.elishaazaria.sayboard.recognition

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.elishaazaria.sayboard.Constants
import com.elishaazaria.sayboard.recognition.recognizers.sources.SherpaLocal
import com.elishaazaria.sayboard.recognition.recognizers.sources.SherpaModelCache
import com.elishaazaria.sayboard.sayboardPreferenceModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * 进程启动即预热 sherpa-onnx 运行时：加载 JNI 库 + 建好 ONNX session 放进
 * [SherpaModelCache]，让「第一次按麦克风」也不用等 155MB 模型加载。
 *
 * 只在用户开了「模型常驻内存」时预热（未开则首次使用时按需加载，不额外占内存）。
 * 预热只是把 session 提前建好，之后的键盘会话直接复用，不再重建。
 */
object SherpaWarmup {
    private const val TAG = "SherpaWarmup"

    @Volatile
    private var started = false

    private val prefs by sayboardPreferenceModel()

    fun warmUpAsync(context: Context) {
        if (started) return
        started = true
        val appCtx = context.applicationContext ?: context
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // 让开前台：降到后台线程优先级 + 略延时，别在开 App / 弹键盘那一瞬抢 CPU
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                kotlinx.coroutines.delay(800)
                if (!prefs.logicKeepModelInRam.get()) {
                    Log.i(TAG, "keep-in-RAM off, skip warm-up")
                    return@launch
                }
                BundledModelInstaller.ensureInstalledBlocking(appCtx)
                val dir = pickModelDir(appCtx)
                if (dir == null) {
                    Log.w(TAG, "no valid model dir to warm up")
                    return@launch
                }
                val params = SherpaParamsStore.get(dir.absolutePath)
                if (SherpaModelCache.get(dir, params.signature()) != null) {
                    Log.i(TAG, "already warm: ${dir.absolutePath}")
                    return@launch
                }
                val t0 = SystemClock.elapsedRealtime()
                val recognizer = SherpaLocal.createRecognizer(dir, params)
                SherpaModelCache.store(dir, params.signature(), recognizer)
                Log.i(
                    TAG,
                    "warm-up ok in ${SystemClock.elapsedRealtime() - t0}ms: ${dir.absolutePath}"
                )
            } catch (t: Throwable) {
                Log.w(TAG, "warm-up skipped", t)
            }
        }
    }

    /** 先按 prefs.modelsOrder 的当前默认项；没有再扫 models 目录。 */
    private fun pickModelDir(context: Context): File? {
        prefs.modelsOrder.get().firstOrNull()?.let { ref ->
            val dir = File(ref.path)
            if (SherpaLocal.isValidModelDir(dir)) return dir
        }
        val modelsDir = Constants.getModelsDirectory(context)
        (modelsDir.listFiles() ?: emptyArray()).forEach { localeDir ->
            if (!localeDir.isDirectory) return@forEach
            (localeDir.listFiles() ?: emptyArray()).forEach { modelDir ->
                if (modelDir.isDirectory && !modelDir.name.startsWith(".") &&
                    SherpaLocal.isValidModelDir(modelDir)
                ) {
                    return modelDir
                }
            }
        }
        return null
    }
}
