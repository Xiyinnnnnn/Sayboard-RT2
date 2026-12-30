package com.elishaazaria.sayboard

import android.app.Application
import com.elishaazaria.sayboard.AppCtx.setAppCtx
import com.elishaazaria.sayboard.recognition.BundledModelInstaller
import com.elishaazaria.sayboard.recognition.SherpaWarmup
import dev.patrickgold.jetpref.datastore.JetPref
import org.greenrobot.eventbus.EventBus

class SayboardApplication : Application() {
    private val prefs by sayboardPreferenceModel()
    override fun onCreate() {
        super.onCreate()

        // Optionally initialize global JetPref configs. This must be done before
        // any preference datastore is initialized!
        JetPref.configure(
            saveIntervalMs = 500,
            encodeDefaultValues = true,
        )

        // Initialize your datastore here (required)
        prefs.initializeBlocking(this)

        EventBus.builder().logNoSubscriberMessages(false).sendNoSubscriberEvent(false)
            .installDefaultEventBus()
        setAppCtx(this)

        // 首次启动：后台幂等释放 APK 内置的 X-ASR 480ms int8 模型到 models 目录
        BundledModelInstaller.ensureInstalledAsync(this)

        // 进程起来就预热 sherpa-onnx 运行时（JNI + ONNX session 常驻，见 SherpaModelCache）
        SherpaWarmup.warmUpAsync(this)
    }

}