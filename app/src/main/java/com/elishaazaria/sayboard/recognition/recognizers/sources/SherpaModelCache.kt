package com.elishaazaria.sayboard.recognition.recognizers.sources

import android.util.Log
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import java.io.File

/**
 * 进程级 sherpa-onnx 识别器缓存（键 = 模型目录绝对路径）。
 *
 * 目的：IME 服务在「切回小企鹅」时会被系统销毁，若把 OnlineRecognizer 只挂在
 * SherpaLocal 实例上，模型就随实例一起释放，下次开键盘要重新加载 ~155MB ONNX
 * （实测 2-4s）。缓存后新建的 SherpaLocal 直接复用已加载的 session，
 * 只需 createStream()（毫秒级）。进程被杀则缓存随之消失，属预期。
 *
 * 所有权：缓存不主动释放；释放由 SherpaLocal.close(freeRAM = true) 负责，
 * 顺序必须是先 evict 再 release，避免其他实例拿到正在释放的对象。
 */
object SherpaModelCache {
    private const val TAG = "SherpaModelCache"

    private class Entry(val recognizer: OnlineRecognizer, val signature: String)

    private val recognizers = HashMap<String, Entry>()
    private val locks = HashMap<String, Any>()

    /** 同一模型的多个实例共用一把锁，避免并发 JNI 调用同一 recognizer。 */
    @Synchronized
    fun lockFor(dir: File): Any {
        return locks.getOrPut(dir.absolutePath) { Any() }
    }

    /** 只有参数签名一致才算命中（改过参数就重建 session）。 */
    @Synchronized
    fun get(dir: File, signature: String): OnlineRecognizer? {
        val e = recognizers[dir.absolutePath] ?: return null
        return if (e.signature == signature) e.recognizer else null
    }

    @Synchronized
    fun store(dir: File, signature: String, recognizer: OnlineRecognizer) {
        val old = recognizers.put(dir.absolutePath, Entry(recognizer, signature))
        if (old != null && old.recognizer !== recognizer) {
            Log.i(TAG, "cached recognizer replaced (params changed) for ${dir.absolutePath}; old left to finalize")
        }
    }

    /** 只摘除引用，不释放；调用方负责 release。 */
    @Synchronized
    fun evict(dir: File): OnlineRecognizer? {
        return recognizers.remove(dir.absolutePath)?.recognizer
    }

    @Synchronized
    fun evictByPath(path: String) {
        recognizers.remove(path)
    }

    @Synchronized
    fun clear() {
        recognizers.clear()
    }
}
