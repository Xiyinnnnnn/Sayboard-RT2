package com.elishaazaria.sayboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.elishaazaria.sayboard.R
import com.elishaazaria.sayboard.sayboardPreferenceModel
import com.elishaazaria.sayboard.ui.m3.M3NavRow
import com.elishaazaria.sayboard.ui.m3.M3SectionHeader
import com.elishaazaria.sayboard.ui.m3.M3SliderRow
import com.elishaazaria.sayboard.utils.Key
import dev.patrickgold.jetpref.datastore.model.PreferenceData
import dev.patrickgold.jetpref.datastore.model.observeAsState
import org.burnoutcrew.reorderable.ReorderableItem
import org.burnoutcrew.reorderable.detectReorderAfterLongPress
import org.burnoutcrew.reorderable.rememberReorderableLazyListState
import org.burnoutcrew.reorderable.reorderable

@Composable
fun KeyboardSettingsUi() {
    val prefs by sayboardPreferenceModel()
    val hPortrait by prefs.keyboardHeightPortrait.observeAsState()
    val hLandscape by prefs.keyboardHeightLandscape.observeAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        M3SectionHeader(stringResource(id = R.string.keyboard_height_header))
        M3SliderRow(
            title = stringResource(id = R.string.keyboard_height_portrait_title),
            valueText = "${(hPortrait * 100).toInt()}%",
            value = hPortrait,
            range = 0.01f..1f,
            onChange = { prefs.keyboardHeightPortrait.set(Math.round(it * 100) / 100f) }
        )
        M3SliderRow(
            title = stringResource(id = R.string.keyboard_height_landscape_title),
            valueText = "${(hLandscape * 100).toInt()}%",
            value = hLandscape,
            range = 0.01f..1f,
            onChange = { prefs.keyboardHeightLandscape.set(Math.round(it * 100) / 100f) }
        )

        M3SectionHeader(stringResource(id = R.string.keyboard_keys_header))
        KeysPreference(prefs.keyboardKeysTop, stringResource(id = R.string.keyboard_keys_top_title))
        KeysPreference(prefs.keyboardKeysLeft, stringResource(id = R.string.keyboard_keys_left_title))
        KeysPreference(prefs.keyboardKeysRight, stringResource(id = R.string.keyboard_keys_right_title))
    }
}

@Composable
private fun KeysPreference(keysPref: PreferenceData<List<Key>>, title: String) {
    val keys by keysPref.observeAsState()
    var showDialog by remember { mutableStateOf(false) }

    M3NavRow(
        title = title,
        summary = keys.joinToString(" ") { it.label }.ifBlank { "（空）" },
        onClick = { showDialog = true }
    )

    if (showDialog) {
        KeysDialog(
            title = title,
            initial = keys,
            onDismiss = { showDialog = false },
            onConfirm = {
                keysPref.set(it)
                showDialog = false
            },
            onReset = {
                keysPref.reset()
                showDialog = false
            }
        )
    }
}

@Composable
private fun KeysDialog(
    title: String,
    initial: List<Key>,
    onDismiss: () -> Unit,
    onConfirm: (List<Key>) -> Unit,
    onReset: () -> Unit,
) {
    var data by remember { mutableStateOf(initial) }
    var labelValue by remember { mutableStateOf("") }
    var textValue by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                Text(
                    "长按可拖动排序",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                )

                val state = rememberReorderableLazyListState(onMove = { from, to ->
                    data = data.toMutableList().apply {
                        add(to.index, removeAt(from.index))
                    }
                })
                LazyColumn(
                    state = state.listState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .reorderable(state)
                        .detectReorderAfterLongPress(state)
                ) {
                    items(data, { it.label + "|" + it.text }) { item ->
                        ReorderableItem(state, key = item.label + "|" + item.text) { isDragging ->
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isDragging)
                                        MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surface
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, top = 4.dp, bottom = 4.dp)
                                ) {
                                    Text(
                                        stringResource(id = R.string.keyboard_keys_dialog_key_entry)
                                            .format(item.label, item.text),
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = {
                                        data = data.toMutableList().apply { remove(item) }
                                    }) {
                                        Icon(Icons.Default.Delete, contentDescription = null)
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 10.dp)
                ) {
                    OutlinedTextField(
                        value = labelValue,
                        onValueChange = { labelValue = it },
                        label = { Text(stringResource(id = R.string.keyboard_keys_dialog_key_label_label)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer8()
                    OutlinedTextField(
                        value = textValue,
                        onValueChange = { textValue = it },
                        label = { Text(stringResource(id = R.string.keyboard_keys_dialog_key_text_label)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        val newKey = Key(labelValue, textValue)
                        if (labelValue.isNotEmpty() && data.none { it.label == newKey.label }) {
                            data = data.toMutableList().apply { add(newKey) }
                        }
                    }) {
                        Icon(Icons.Default.Add, contentDescription = null)
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                ) {
                    TextButton(onClick = onReset) { Text(stringResource(id = R.string.button_default)) }
                    TextButton(onClick = onDismiss) { Text(stringResource(id = R.string.button_cancel)) }
                    TextButton(onClick = { onConfirm(data) }) { Text(stringResource(id = R.string.button_confirm)) }
                }
            }
        }
    }
}

@Composable
private fun Spacer8() {
    androidx.compose.foundation.layout.Spacer(modifier = Modifier.width(8.dp))
}
