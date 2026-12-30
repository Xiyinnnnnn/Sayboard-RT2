package com.elishaazaria.sayboard.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.elishaazaria.sayboard.R
import com.elishaazaria.sayboard.recognition.SherpaParams
import com.elishaazaria.sayboard.recognition.SherpaParamsStore
import com.elishaazaria.sayboard.theme.SayboardM3Theme
import androidx.core.view.WindowCompat
import com.elishaazaria.sayboard.ui.m3.M3SystemBars
import com.elishaazaria.sayboard.ui.m3.M3InfoRow
import com.elishaazaria.sayboard.ui.m3.M3ListRow
import com.elishaazaria.sayboard.ui.m3.M3NavRow
import com.elishaazaria.sayboard.ui.m3.M3SectionHeader
import com.elishaazaria.sayboard.ui.m3.M3SliderRow
import com.elishaazaria.sayboard.ui.m3.M3SwitchRow
import java.util.Locale

/** 模型参数二级页面：长按模型卡片进入。 */
class ModelParamsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val modelPath = intent.getStringExtra(EXTRA_MODEL_PATH).orEmpty()
        val modelName = intent.getStringExtra(EXTRA_MODEL_NAME)
            ?: modelPath.substringAfterLast('/')

        // edge-to-edge：内容铺到刘海/状态栏下面，由 M3 背景色接管（否则刘海是一条黑）
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
        }

        setContent {
            SayboardM3Theme {
                M3SystemBars()
                ModelParamsScreen(modelPath, modelName) { finish() }
            }
        }
    }

    companion object {
        const val EXTRA_MODEL_PATH = "model_path"
        const val EXTRA_MODEL_NAME = "model_name"

        fun start(context: Context, modelPath: String, modelName: String) {
            context.startActivity(
                Intent(context, ModelParamsActivity::class.java)
                    .putExtra(EXTRA_MODEL_PATH, modelPath)
                    .putExtra(EXTRA_MODEL_NAME, modelName)
            )
        }
    }
}

private fun fmt(v: Float, digits: Int = 1): String =
    String.format(Locale.US, "%.${digits}f", v)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelParamsScreen(modelPath: String, modelName: String, onBack: () -> Unit) {
    var params by remember { mutableStateOf(SherpaParamsStore.get(modelPath)) }
    fun update(p: SherpaParams) {
        params = p
        SherpaParamsStore.set(modelPath, p)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(modelName) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.button_cancel))
                    }
                },
                actions = {
                    TextButton(onClick = {
                        SherpaParamsStore.reset(modelPath)
                        params = SherpaParamsStore.get(modelPath)
                    }) { Text(stringResource(R.string.button_default)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            M3SectionHeader("预设")
            SherpaParams.PRESETS.forEach { (label, preset) ->
                M3NavRow(
                    title = label,
                    summary = if (preset.signature() == params.signature()) "当前生效" else null,
                    onClick = { update(preset) }
                )
            }

            M3SectionHeader("识别参数")
            M3SliderRow(
                title = "线程数",
                valueText = "${params.numThreads}",
                value = params.numThreads.toFloat(),
                range = 1f..8f,
                steps = 6,
                onChange = { update(params.copy(numThreads = it.toInt().coerceIn(1, 8))) }
            )
            M3ListRow(
                title = "解码方式",
                summary = if (params.decodingMethod == SherpaParams.BEAM)
                    "modified_beam_search：精度略高，速度慢一截" else "greedy_search：官方默认，最快",
                entries = listOf(
                    SherpaParams.GREEDY to "greedy_search（快）",
                    SherpaParams.BEAM to "modified_beam_search（准）"
                ),
                selected = params.decodingMethod,
                onSelect = { update(params.copy(decodingMethod = it)) }
            )
            if (params.decodingMethod == SherpaParams.BEAM) {
                M3SliderRow(
                    title = "beam 宽度（maxActivePaths）",
                    valueText = "${params.maxActivePaths}",
                    value = params.maxActivePaths.toFloat(),
                    range = 1f..8f,
                    steps = 6,
                    onChange = { update(params.copy(maxActivePaths = it.toInt().coerceIn(1, 8))) }
                )
            }
            M3SliderRow(
                title = "blank 惩罚",
                valueText = fmt(params.blankPenalty, 1),
                value = params.blankPenalty,
                range = -1f..1f,
                steps = 19,
                onChange = { update(params.copy(blankPenalty = (Math.round(it * 10) / 10f))) }
            )

            M3SectionHeader("断句（端点检测）")
            M3SwitchRow(
                title = "启用端点检测",
                summary = "关闭后不会自动断句，只在停止聆听时出结果",
                checked = params.enableEndpoint,
                onChange = { update(params.copy(enableEndpoint = it)) }
            )
            M3SliderRow(
                title = "说完多久算一句（rule2 尾部静音）",
                valueText = "${fmt(params.rule2Silence)} s",
                value = params.rule2Silence,
                range = 0.4f..3.0f,
                steps = 25,
                onChange = { update(params.copy(rule2Silence = Math.round(it * 10) / 10f)) }
            )
            M3SliderRow(
                title = "全程无语音收尾（rule1 尾部静音）",
                valueText = "${fmt(params.rule1Silence)} s",
                value = params.rule1Silence,
                range = 1.0f..6.0f,
                steps = 24,
                onChange = { update(params.copy(rule1Silence = Math.round(it * 10) / 10f)) }
            )
            M3SliderRow(
                title = "单句最长时长（rule3 强制断句）",
                valueText = "${fmt(params.rule3Length, 0)} s",
                value = params.rule3Length,
                range = 5f..60f,
                steps = 10,
                onChange = { update(params.copy(rule3Length = Math.round(it / 5f) * 5f)) }
            )

            M3InfoRow(
                title = "官方口径",
                summary = "X-ASR 官方示例用 num-threads=1、greedy_search；Android demo 默认 2 线程。" +
                        "断句默认 rule1 2.4s / rule2 1.2s / rule3 20s。改完参数下次开键盘即生效（会自动重建识别器）。"
            )

            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                TextButton(onClick = {
                    SherpaParamsStore.reset(modelPath)
                    params = SherpaParamsStore.get(modelPath)
                }) { Text("恢复默认") }
            }
        }
    }
}
