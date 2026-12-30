package com.elishaazaria.sayboard.data

import java.util.*

/**
 * Built-in streaming Zipformer transducer models for sherpa-onnx.
 * Default Chinese-English pick: X-ASR 480ms int8 (native punctuation & casing).
 */
enum class ModelLink(
    val link: String,
    val locale: Locale
) {
    X_ASR_ZH_EN_480MS_INT8(
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-x-asr-480ms-streaming-zipformer-transducer-zh-en-punct-int8-2026-06-05.tar.bz2",
        Locale.CHINESE
    ),
    X_ASR_ZH_EN_960MS_INT8(
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-x-asr-960ms-streaming-zipformer-transducer-zh-en-punct-int8-2026-06-05.tar.bz2",
        Locale.CHINESE
    ),
    ZIPFORMER_ZH_14M_INT8(
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-streaming-zipformer-zh-14M-2023-02-23.tar.bz2",
        Locale.CHINESE
    );

    val filename: String
        get() {
            val base = link.substring(link.lastIndexOf('/') + 1)
            return base.removeSuffix(".tar.bz2").removeSuffix(".zip")
        }
}
