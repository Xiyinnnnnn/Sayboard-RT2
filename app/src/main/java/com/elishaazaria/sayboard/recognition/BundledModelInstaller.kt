package com.elishaazaria.sayboard.recognition

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.elishaazaria.sayboard.Constants
import com.elishaazaria.sayboard.Tools
import com.elishaazaria.sayboard.data.InstalledModelReference
import com.elishaazaria.sayboard.data.ModelType
import com.elishaazaria.sayboard.recognition.recognizers.sources.SherpaLocal
import com.elishaazaria.sayboard.sayboardPreferenceModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 首次启动时把 APK assets 里预置的 X-ASR 480ms int8 四件套释放到
 * Constants.getModelsDirectory(context)/zh/x-asr-480ms-int8/。
 *
 * 幂等：目标目录已通过 SherpaLocal.isValidModelDir 校验时直接跳过。
 * 原子：先拷到同级 .tmp-x-asr-480ms-int8/，校验齐全非空后 renameTo 落盘。
 * 默认：prefs.modelsOrder 为空时写入该模型作为默认第一项。
 */
object BundledModelInstaller {
    private const val TAG = "BundledModelInstaller"
    private const val ASSET_DIR = "bundled_models/zh/x-asr-480ms-int8"
    private const val LOCALE_TAG = "zh"
    private const val MODEL_DIR_NAME = "x-asr-480ms-int8"
    private const val TMP_DIR_NAME = ".tmp-x-asr-480ms-int8"
    private const val COPY_BUFFER = 32 * 1024

    private val prefs by sayboardPreferenceModel()

    private val doneLatch = CountDownLatch(1)
    private val readyListeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    @Volatile
    private var finished = false

    @Volatile
    private var asyncStarted = false

    /** 目标模型目录：.../Models/zh/x-asr-480ms-int8 */
    @JvmStatic
    fun targetDir(context: Context): File {
        val localeDir = File(Constants.getModelsDirectory(context), LOCALE_TAG)
        return File(localeDir, MODEL_DIR_NAME)
    }

    /** 后台触发一次释放（只触发一次）。 */
    @JvmStatic
    fun ensureInstalledAsync(context: Context) {
        if (asyncStarted) return
        asyncStarted = true
        val appCtx = context.applicationContext ?: context
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                ensureInstalled(appCtx)
            } catch (t: Throwable) {
                Log.e(TAG, "async install failed", t)
                markFinished(false)
            }
        }
    }

    /**
     * 同步幂等释放。已就绪立即返回 true；并发调用被互斥串行化。
     */
    @JvmStatic
    fun ensureInstalled(context: Context): Boolean {
        val appCtx = context.applicationContext ?: context
        val target = targetDir(appCtx)
        var ok = false
        try {
            if (SherpaLocal.isValidModelDir(target)) {
                ensureDefaultModel(appCtx, target)
                ok = true
                return true
            }
            synchronized(this) {
                if (SherpaLocal.isValidModelDir(target)) {
                    ensureDefaultModel(appCtx, target)
                    ok = true
                    return true
                }
                val names = appCtx.assets.list(ASSET_DIR)?.filter { it.isNotBlank() } ?: emptyList()
                if (names.isEmpty()) {
                    Log.w(TAG, "no bundled assets under $ASSET_DIR")
                    return false
                }
                val tmp = File(target.parentFile, TMP_DIR_NAME)
                deleteQuietly(tmp)
                // 165MB 拷贝降到后台优先级，别和前台 UI / 系统抢 CPU（首启卡顿的直接来源）
                val prevPriority = android.os.Process.getThreadPriority(android.os.Process.myTid())
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                try {
                if (!tmp.mkdirs() && !tmp.isDirectory) {
                    Log.e(TAG, "cannot create temp dir ${tmp.absolutePath}")
                    return false
                }
                for (name in names) {
                    val out = File(tmp, name)
                    appCtx.assets.open("$ASSET_DIR/$name").use { input ->
                        out.outputStream().use { output ->
                            val buf = ByteArray(COPY_BUFFER)
                            while (true) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                output.write(buf, 0, n)
                            }
                            output.flush()
                        }
                    }
                    if (out.length() <= 0L) {
                        Log.e(TAG, "zero-length asset copied: $name")
                        deleteQuietly(tmp)
                        return false
                    }
                }
                } finally {
                    android.os.Process.setThreadPriority(prevPriority)
                }
                if (!SherpaLocal.isValidModelDir(tmp)) {
                    Log.e(TAG, "temp dir failed validation, aborting")
                    deleteQuietly(tmp)
                    return false
                }
                if (target.exists()) deleteQuietly(target)
                if (!target.parentFile!!.exists()) target.parentFile!!.mkdirs()
                var renamed = tmp.renameTo(target)
                if (!renamed) {
                    // 极端情况（跨挂载/目标已存在）：退化为同目录逐文件改名
                    Log.w(TAG, "renameTo failed, falling back to per-file move")
                    if (!target.mkdirs() && !target.isDirectory) return false
                    tmp.listFiles()?.forEach { f ->
                        val dest = File(target, f.name)
                        if (dest.exists()) dest.delete()
                        if (!f.renameTo(dest)) f.copyTo(dest, overwrite = true)
                    }
                    deleteQuietly(tmp)
                    renamed = SherpaLocal.isValidModelDir(target)
                }
                if (!renamed) {
                    Log.e(TAG, "install finished but target invalid")
                    return false
                }
                Log.i(TAG, "bundled model installed to ${target.absolutePath}")
                ensureDefaultModel(appCtx, target)
                ok = true
                return true
            }
        } catch (t: Throwable) {
            Log.e(TAG, "ensureInstalled failed", t)
            return false
        } finally {
            markFinished(ok)
        }
    }

    /** 模型目录是否已就绪（廉价：一次目录扫描）。 */
    @JvmStatic
    fun isReady(context: Context): Boolean {
        val appCtx = context.applicationContext ?: context
        return SherpaLocal.isValidModelDir(targetDir(appCtx))
    }

    /** 后台释放完成后回调（主线程派发），给 ModelManager/IME 重新载入模型列表。 */
    @JvmStatic
    fun addOnReadyListener(listener: () -> Unit) {
        if (!readyListeners.contains(listener)) readyListeners.add(listener)
    }

    @JvmStatic
    fun removeOnReadyListener(listener: () -> Unit) {
        readyListeners.remove(listener)
    }

    /**
     * 供 IME / RecognitionService 拉起链路使用：等后台释放完成（只在首启有等待），
     * 再确认默认模型已写入。已就绪时开销 = 一次目录校验。
     */
    @JvmStatic
    fun ensureInstalledBlocking(context: Context, timeoutMs: Long = 120_000L): Boolean {
        val appCtx = context.applicationContext ?: context
        if (!finished) {
            if (!asyncStarted) {
                // 没有后台任务在跑 → 直接同步释放
                return ensureInstalled(appCtx)
            }
            try {
                doneLatch.await(timeoutMs, TimeUnit.MILLISECONDS)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        val target = targetDir(appCtx)
        if (!SherpaLocal.isValidModelDir(target)) return false
        ensureDefaultModel(appCtx, target)
        return true
    }

    /** prefs.modelsOrder 为空时，把预置模型写成默认第一项（幂等）。 */
    @JvmStatic
    fun ensureDefaultModel(context: Context, target: File) {
        try {
            if (prefs.modelsOrder.get().isNotEmpty()) return
            val locale = Locale.forLanguageTag(LOCALE_TAG)
            val displayName = "${locale.displayName} ($MODEL_DIR_NAME)"
            val ref = InstalledModelReference(target.absolutePath, displayName, ModelType.SherpaLocal)
            prefs.modelsOrder.set(listOf(ref))
            Log.i(TAG, "default model set: $displayName -> ${target.absolutePath}")
        } catch (t: Throwable) {
            Log.w(TAG, "ensureDefaultModel skipped", t)
        }
    }

    private fun markFinished(success: Boolean) {
        if (!finished) {
            finished = true
            doneLatch.countDown()
        }
        if (success) {
            val h = Handler(Looper.getMainLooper())
            readyListeners.forEach { l -> h.post { try { l() } catch (t: Throwable) { Log.w(TAG, "listener failed", t) } } }
        }
    }

    private fun deleteQuietly(file: File) {
        try {
            if (file.exists()) Tools.deleteRecursive(file)
        } catch (t: Throwable) {
            Log.w(TAG, "delete failed: ${file.absolutePath}", t)
        }
    }
}
