package com.elishaazaria.sayboard.ui

import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.elishaazaria.sayboard.R
import com.elishaazaria.sayboard.data.KeepScreenAwakeMode
import com.elishaazaria.sayboard.sayboardPreferenceModel
import com.elishaazaria.sayboard.ui.m3.M3ListRow
import com.elishaazaria.sayboard.ui.m3.M3NavRow
import com.elishaazaria.sayboard.ui.m3.M3SectionHeader
import com.elishaazaria.sayboard.ui.m3.M3SwitchRow
import com.mikepenz.aboutlibraries.ui.compose.LibrariesContainer
import dev.patrickgold.jetpref.datastore.model.observeAsState

@Composable
private fun enabledInputMethodEntries(noneLabel: String): List<Pair<String, String>> {
    val context = LocalContext.current
    val imm = context.getSystemService(InputMethodManager::class.java)
    val pm = context.packageManager
    val list = mutableListOf("" to noneLabel)
    imm?.enabledInputMethodList?.forEach { im ->
        if (im.packageName == context.packageName) return@forEach
        list.add(im.id to im.loadLabel(pm).toString())
    }
    return list
}

@Composable
fun LogicSettingsUi() {
    val prefs by sayboardPreferenceModel()
    val keepAwake by prefs.logicKeepScreenAwake.observeAsState()
    val listenNow by prefs.logicListenImmediately.observeAsState()
    val autoSwitch by prefs.logicAutoSwitchBack.observeAsState()
    val keepInRam by prefs.logicKeepModelInRam.observeAsState()
    val autoCaps by prefs.logicAutoCapitalize.observeAsState()
    val defaultIme by prefs.logicDefaultIME.observeAsState()
    val returnToDefault by prefs.logicReturnToDefaultIME.observeAsState()
    var showLibraries by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        M3SectionHeader(stringResource(id = R.string.logic_keep_screen_awake_title))
        M3ListRow(
            title = stringResource(id = R.string.logic_keep_screen_awake_title),
            entries = listOf(
                KeepScreenAwakeMode.NEVER to stringResource(id = R.string.p_keep_screen_awake_mode_never),
                KeepScreenAwakeMode.WHEN_OPEN to stringResource(id = R.string.p_keep_screen_awake_mode_when_open),
                KeepScreenAwakeMode.WHEN_LISTENING to stringResource(id = R.string.p_keep_screen_awake_mode_when_listening),
            ),
            selected = keepAwake,
            onSelect = { prefs.logicKeepScreenAwake.set(it) }
        )

        M3SectionHeader(stringResource(id = R.string.title_logic))
        M3SwitchRow(
            title = stringResource(id = R.string.logic_listen_immediately_title),
            summary = stringResource(id = R.string.logic_listen_immediately_summery),
            checked = listenNow,
            onChange = { prefs.logicListenImmediately.set(it) }
        )
        M3SwitchRow(
            title = stringResource(id = R.string.logic_auto_switch_back_title),
            summary = stringResource(id = R.string.logic_auto_switch_back_summery),
            checked = autoSwitch,
            onChange = { prefs.logicAutoSwitchBack.set(it) }
        )
        M3SwitchRow(
            title = stringResource(id = R.string.logic_keep_model_in_ram_title),
            summary = stringResource(id = R.string.logic_keep_model_in_ram_summery),
            checked = keepInRam,
            onChange = { prefs.logicKeepModelInRam.set(it) }
        )
        M3SwitchRow(
            title = stringResource(id = R.string.logic_auto_capitalize_title),
            summary = stringResource(id = R.string.logic_auto_capitalize_summary),
            checked = autoCaps,
            onChange = { prefs.logicAutoCapitalize.set(it) }
        )

        M3SectionHeader(stringResource(id = R.string.logic_default_ime))
        M3ListRow(
            title = stringResource(id = R.string.logic_default_ime),
            entries = enabledInputMethodEntries(stringResource(id = R.string.option_none)),
            selected = defaultIme,
            onSelect = { prefs.logicDefaultIME.set(it) }
        )
        M3SwitchRow(
            title = stringResource(id = R.string.logic_return_to_default_ime_title),
            summary = stringResource(id = R.string.logic_return_to_default_ime_summary),
            checked = returnToDefault,
            onChange = { prefs.logicReturnToDefaultIME.set(it) }
        )

        M3NavRow(
            title = stringResource(id = R.string.show_libraries),
            onClick = { showLibraries = true },
            trailing = { Text("›", style = MaterialTheme.typography.titleLarge) }
        )

        Text(
            text = "v" + com.elishaazaria.sayboard.BuildConfig.VERSION_NAME,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        )
    }

    if (showLibraries) {
        Dialog(
            onDismissRequest = { showLibraries = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            LibrariesContainer(Modifier.fillMaxSize())
        }
    }
}
