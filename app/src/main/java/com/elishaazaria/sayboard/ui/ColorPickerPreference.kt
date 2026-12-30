package com.elishaazaria.sayboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.elishaazaria.sayboard.R
import com.elishaazaria.sayboard.ui.m3.M3NavRow
import com.elishaazaria.sayboard.ui.m3.M3SliderRow
import dev.patrickgold.jetpref.datastore.model.PreferenceData
import dev.patrickgold.jetpref.datastore.model.observeAsState

/** M3 颜色行：左侧色块 + 点击弹 HSV 滑杆对话框。 */
@Composable
fun ColorPickerRow(
    title: String,
    pref: PreferenceData<Int>,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
) {
    val current by pref.observeAsState()
    var showDialog by remember { mutableStateOf(false) }

    M3NavRow(
        title = title,
        summary = summary,
        onClick = { if (enabled) showDialog = true },
        leading = {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(current))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            )
        },
        trailing = {
            if (!enabled) Text("Material You", style = MaterialTheme.typography.labelSmall)
        }
    )

    if (showDialog) {
        var hsv by remember { mutableStateOf(hsvOf(Color(current))) }
        val picked = hsvToColor(hsv[0], hsv[1], hsv[2])
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(title) },
            text = {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(picked)
                    )
                    M3SliderRow(
                        title = "色相",
                        valueText = "${hsv[0].toInt()}°",
                        value = hsv[0],
                        range = 0f..360f,
                        onChange = { hsv = floatArrayOf(it, hsv[1], hsv[2]) }
                    )
                    M3SliderRow(
                        title = "饱和度",
                        valueText = "${(hsv[1] * 100).toInt()}%",
                        value = hsv[1],
                        range = 0f..1f,
                        onChange = { hsv = floatArrayOf(hsv[0], it, hsv[2]) }
                    )
                    M3SliderRow(
                        title = "亮度",
                        valueText = "${(hsv[2] * 100).toInt()}%",
                        value = hsv[2],
                        range = 0f..1f,
                        onChange = { hsv = floatArrayOf(hsv[0], hsv[1], it) }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pref.set(picked.toArgb())
                    showDialog = false
                }) { Text(stringResource(R.string.button_select)) }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text(stringResource(R.string.button_cancel))
                }
            }
        )
    }
}

private fun hsvOf(color: Color): FloatArray {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    return hsv
}

private fun hsvToColor(h: Float, s: Float, v: Float): Color =
    Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))
