package com.elishaazaria.sayboard.recognition.recognizers.providers

import android.content.Context
import com.elishaazaria.sayboard.Constants
import com.elishaazaria.sayboard.Tools
import com.elishaazaria.sayboard.data.InstalledModelReference
import com.elishaazaria.sayboard.data.ModelType
import com.elishaazaria.sayboard.recognition.BundledModelInstaller
import com.elishaazaria.sayboard.recognition.recognizers.RecognizerSource
import com.elishaazaria.sayboard.recognition.recognizers.sources.SherpaLocal
import java.util.Locale

class SherpaLocalProvider(private val context: Context) : RecognizerSourceProvider {
    override fun getInstalledModels(): List<InstalledModelReference> {
        // 兜底：确保内置模型已释放（已就绪时直接跳过，不阻塞）
        BundledModelInstaller.ensureInstalledAsync(context)
        val models: MutableList<InstalledModelReference> = ArrayList()
        val modelsDir = Constants.getModelsDirectory(context)
        if (!modelsDir.exists()) return models
        for (localeFolder in modelsDir.listFiles() ?: emptyArray()) {
            if (!localeFolder.isDirectory) continue
            val locale = Locale.forLanguageTag(localeFolder.name)
            for (modelFolder in localeFolder.listFiles() ?: emptyArray()) {
                if (!modelFolder.isDirectory) continue
                // 跳过释放中的临时目录（BundledModelInstaller 的 .tmp-*）
                if (modelFolder.name.startsWith(".")) continue
                if (!SherpaLocal.isValidModelDir(modelFolder)) continue
                val displayName = "${locale.displayName} (${modelFolder.name})"
                models.add(
                    InstalledModelReference(
                        modelFolder.absolutePath,
                        displayName,
                        ModelType.SherpaLocal,
                    )
                )
            }
        }
        return models
    }

    override fun recognizerSourceForModel(localModel: InstalledModelReference): RecognizerSource? {
        return SherpaLocal(Tools.getVoskModelFromReference(localModel) ?: return null)
    }
}
