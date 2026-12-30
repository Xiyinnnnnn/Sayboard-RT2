package com.elishaazaria.sayboard.downloader

import android.content.Context
import android.util.Log
import androidx.lifecycle.Observer
import com.elishaazaria.sayboard.Constants
import com.elishaazaria.sayboard.Tools.deleteRecursive
import com.elishaazaria.sayboard.recognition.recognizers.sources.SherpaLocal
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile

object ZipTools {
    private const val TAG = "ZipTools"

    @Throws(IOException::class)
    fun unzip(
        archive: File,
        definedLocale: Locale = Constants.UndefinedLocale,
        context: Context,
        errorObserver: Observer<String>? = null,
        progressObserver: Observer<Double>
    ) {
        var locale = definedLocale
        val tempUnzipLocation = Constants.getTemporaryUnzipLocation(context)
        if (!tempUnzipLocation.parentFile!!.exists()) {
            tempUnzipLocation.parentFile!!.mkdirs()
        }
        if (tempUnzipLocation.exists()) {
            deleteRecursive(tempUnzipLocation)
        }
        tempUnzipLocation.mkdirs()

        try {
            val isTarBz2 = isBZip2File(archive) || archive.name.endsWith(".tar.bz2", ignoreCase = true)
            if (isTarBz2) {
                extractTarBz2(archive, tempUnzipLocation, progressObserver)
            } else {
                extractZip(archive, tempUnzipLocation, progressObserver)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to extract archive: ${archive.absolutePath}", e)
            errorObserver?.onChanged("Failed to extract model archive: ${e.message}")
            deleteRecursive(tempUnzipLocation)
            return
        }

        val modelRoot = findModelRoot(tempUnzipLocation)
        if (modelRoot == null) {
            Log.e(TAG, "Not a valid sherpa-onnx transducer model: ${archive.absolutePath}")
            errorObserver?.onChanged("Archive is not a sherpa-onnx model (missing encoder/decoder/joiner/tokens)!")
            deleteRecursive(tempUnzipLocation)
            return
        }

        if (locale == Constants.UndefinedLocale) {
            locale = detectLocale(modelRoot.name)
        }

        val localeDir = Constants.getDirectoryForModel(context, locale)
        if (!localeDir.exists()) {
            localeDir.mkdirs()
        }

        val targetName = modelRoot.name.takeIf { it != tempUnzipLocation.name }
            ?: archive.name.removeSuffix(".tar.bz2").removeSuffix(".zip")
        val targetDir = File(localeDir, targetName)
        if (targetDir.exists()) {
            deleteRecursive(targetDir)
        }

        val moveSuccess = modelRoot.renameTo(targetDir)
        if (!moveSuccess) {
            Log.e(TAG, "Failed to move model to ${targetDir.absolutePath}")
            errorObserver?.onChanged("Failed to install model into ${targetDir.name}")
        } else {
            Log.d(TAG, "Installed sherpa-onnx model at ${targetDir.absolutePath}")
        }
        if (tempUnzipLocation.exists()) {
            deleteRecursive(tempUnzipLocation)
        }
    }

    private fun isBZip2File(file: File): Boolean {
        return try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(2)
                fis.read(header) == 2 && header[0] == 'B'.code.toByte() && header[1] == 'Z'.code.toByte()
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun detectLocale(name: String): Locale {
        val lower = name.lowercase(Locale.ROOT)
        return when {
            lower.contains("x-asr") || lower.contains("zh-en") || lower.contains("-zh") || lower.contains("_zh") -> Locale.CHINESE
            lower.contains("-ja") || lower.contains("_ja") -> Locale.JAPANESE
            lower.contains("-en") || lower.contains("_en") -> Locale.US
            else -> Locale.CHINESE
        }
    }

    private fun findModelRoot(dir: File): File? {
        if (SherpaLocal.isValidModelDir(dir)) return dir
        return dir.listFiles()?.firstOrNull { it.isDirectory && findModelRoot(it) != null }?.let {
            findModelRoot(it)
        }
    }

    @Throws(IOException::class)
    private fun extractZip(archive: File, destDir: File, progressObserver: Observer<Double>) {
        val destCanonical = destDir.canonicalPath + File.separator
        val zipfile = try {
            ZipFile(archive)
        } catch (e: ZipException) {
            throw IOException("Invalid zip file", e)
        }
        zipfile.use { zf ->
            val entries = zf.entries()
            val total = zf.size().coerceAtLeast(1).toDouble()
            var index = 0
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement() as ZipEntry
                val outFile = File(destDir, entry.name)
                if (!outFile.canonicalPath.startsWith(destCanonical)) {
                    throw IOException("Blocked zip slip entry: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    zf.getInputStream(entry).use { zin ->
                        BufferedInputStream(zin).use { input ->
                            BufferedOutputStream(FileOutputStream(outFile)).use { output ->
                                input.copyTo(output, bufferSize = 32 * 1024)
                            }
                        }
                    }
                }
                index++
                progressObserver.onChanged(index / total)
            }
        }
    }

    @Throws(IOException::class)
    private fun extractTarBz2(archive: File, destDir: File, progressObserver: Observer<Double>) {
        val destCanonical = destDir.canonicalPath + File.separator
        val totalBytes = archive.length().coerceAtLeast(1L).toDouble()
        var readEntries = 0
        FileInputStream(archive).use { fis ->
            BufferedInputStream(fis).use { bis ->
                BZip2CompressorInputStream(bis, true).use { bzis ->
                    TarArchiveInputStream(bzis).use { tis ->
                        while (true) {
                            val entry: TarArchiveEntry = tis.nextTarEntry ?: break
                            val outFile = File(destDir, entry.name)
                            if (!outFile.canonicalPath.startsWith(destCanonical)) {
                                throw IOException("Blocked tar slip entry: ${entry.name}")
                            }
                            if (entry.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                BufferedOutputStream(FileOutputStream(outFile)).use { output ->
                                    tis.copyTo(output, bufferSize = 32 * 1024)
                                }
                            }
                            readEntries++
                            // Approximate progress by compressed stream ratio capped under 1.0
                            progressObserver.onChanged((readEntries / 16.0).coerceAtMost(0.95))
                        }
                    }
                }
            }
        }
        progressObserver.onChanged(1.0)
    }
}
