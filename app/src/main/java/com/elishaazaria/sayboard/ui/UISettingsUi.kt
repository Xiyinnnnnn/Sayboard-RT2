package com.elishaazaria.sayboard.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.elishaazaria.sayboard.R
import com.elishaazaria.sayboard.sayboardPreferenceModel
import com.elishaazaria.sayboard.ui.m3.M3SectionHeader
import com.elishaazaria.sayboard.ui.m3.M3SwitchRow
import dev.patrickgold.jetpref.datastore.model.observeAsState

@Composable
fun UISettingsUi() {
    val prefs by sayboardPreferenceModel()   // 键盘配色（ViewManager 仍在用）
    val dayMy by prefs.uiDayForegroundMaterialYou.observeAsState()
    val nightMy by prefs.uiNightForegroundMaterialYou.observeAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        M3SectionHeader(stringResource(id = R.string.ui_light_theme_header))
        M3SwitchRow(
            title = stringResource(id = R.string.ui_light_theme_foreground_material_you_title),
            checked = dayMy,
            onChange = { prefs.uiDayForegroundMaterialYou.set(it) }
        )
        ColorPickerRow(
            title = stringResource(id = R.string.ui_light_theme_foreground_color_title),
            pref = prefs.uiDayForeground,
            enabled = !dayMy
        )
        ColorPickerRow(
            title = stringResource(id = R.string.ui_light_theme_background_color_title),
            pref = prefs.uiDayBackground
        )

        M3SectionHeader(stringResource(id = R.string.ui_dark_theme_header))
        M3SwitchRow(
            title = stringResource(id = R.string.ui_dark_theme_foreground_material_you_title),
            checked = nightMy,
            onChange = { prefs.uiNightForegroundMaterialYou.set(it) }
        )
        ColorPickerRow(
            title = stringResource(id = R.string.ui_dark_theme_foreground_color_title),
            pref = prefs.uiNightForeground,
            enabled = !nightMy
        )
        ColorPickerRow(
            title = stringResource(id = R.string.ui_dark_theme_background_color_title),
            pref = prefs.uiNightBackground
        )
    }
}
