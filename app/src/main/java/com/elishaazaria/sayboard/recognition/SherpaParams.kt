package com.elishaazaria.sayboard.recognition

import com.elishaazaria.sayboard.sayboardPreferenceModel
import dev.patrickgold.jetpref.datastore.model.PreferenceSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * 单个模型目录对应的 sherpa-onnx 识别参数（长按模型卡片进入的二级页面里改）。
 *
 * 默认值 = sherpa-onnx 官方口径（见 memory/Android构建环境与Sayboard预置APK.md）：
 *  - 官方 X-ASR 文档示例 `--num-threads=1`，Android demo 默认 2；这里取 2 平衡速度/发热
 *  - decodingMethod 官方示例用 greedy_search（modified_beam_search 精度略高但慢一截）
 *  - endpoint 三规则默认：rule1(无语音要求, 2.4s) / rule2(有语音, 1.2s) / rule3(20s 强制断句)
 */
@Serializable
data class SherpaParams(
    val numThreads: Int = 2,
    val decodingMethod: String = "greedy_search",
    val enableEndpoint: Boolean = true,
    /** rule1: mustContainNonSilence=false 的尾部静音阈值（秒） */
    val rule1Silence: Float = 2.4f,
    /** rule2: mustContainNonSilence=true 的尾部静音阈值（秒）—— 决定「说完多久出句」 */
    val rule2Silence: Float = 1.2f,
    /** rule3: 单句最长时长（秒），超了强制断句 */
    val rule3Length: Float = 20.0f,
    /** modified_beam_search 的 beam 宽度 */
    val maxActivePaths: Int = 4,
    /** blank 惩罚，0=不惩罚；正值抑制丢字，过大易重复 */
    val blankPenalty: Float = 0.0f,
) {
    fun signature(): String =
        "$numThreads|$decodingMethod|$enableEndpoint|$rule1Silence|$rule2Silence|$rule3Length|$maxActivePaths|$blankPenalty"

    companion object {
        const val GREEDY = "greedy_search"
        const val BEAM = "modified_beam_search"

        /** 官方默认（当前出厂预设） */
        val OFFICIAL = SherpaParams()

        /** 更跟手：说完 0.8s 就出句，无语音静音 1.6s 收尾 */
        val SNAPPY = SherpaParams(rule1Silence = 1.6f, rule2Silence = 0.8f)

        /** 精度优先：4 线程 + modified_beam_search，断句更保守 */
        val ACCURATE = SherpaParams(
            numThreads = 4,
            decodingMethod = BEAM,
            maxActivePaths = 4,
            rule1Silence = 3.0f,
            rule2Silence = 1.5f,
        )

        val PRESETS: List<Pair<String, SherpaParams>> = listOf(
            "官方默认（推荐）" to OFFICIAL,
            "更跟手（0.8s 断句）" to SNAPPY,
            "精度优先（beam 解码）" to ACCURATE,
        )
    }
}

class SherpaParamsMapSerializer : PreferenceSerializer<Map<String, SherpaParams>> {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), SherpaParams.serializer())

    override fun deserialize(value: String): Map<String, SherpaParams> =
        runCatching { json.decodeFromString(serializer, value) }.getOrDefault(emptyMap())

    override fun serialize(value: Map<String, SherpaParams>): String =
        json.encodeToString(serializer, value)
}

/** 按模型目录读写参数（模型卡片长按 → 二级页面）。 */
object SherpaParamsStore {
    private val prefs by sayboardPreferenceModel()

    fun get(modelPath: String): SherpaParams =
        prefs.sherpaParams.get()[modelPath] ?: SherpaParams.OFFICIAL

    fun set(modelPath: String, params: SherpaParams) {
        val cur = prefs.sherpaParams.get().toMutableMap()
        cur[modelPath] = params
        prefs.sherpaParams.set(cur)
    }

    fun reset(modelPath: String) {
        val cur = prefs.sherpaParams.get().toMutableMap()
        cur.remove(modelPath)
        prefs.sherpaParams.set(cur)
    }
}
