package com.elishaazaria.sayboard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.elishaazaria.sayboard.R
import com.mikepenz.aboutlibraries.ui.compose.LibrariesContainer

@Composable
fun GrantPermissionUi(
    mic: State<Boolean>,
    ime: State<Boolean>,
    requestMic: () -> Unit,
    requestIme: () -> Unit
) {
    var showLibrariesPopup by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
    ) {
        Text(
            text = "Sayboard",
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = "需要麦克风权限并启用输入法后才能使用",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Button(
            onClick = requestMic,
            enabled = !mic.value,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(
                    id = if (mic.value) R.string.mic_permission_granted else R.string.mic_permission_not_granted
                )
            )
        }
        Button(
            onClick = requestIme,
            enabled = !ime.value,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(
                    id = if (ime.value) R.string.keyboard_enabled else R.string.keyboard_not_enabled
                )
            )
        }

        FilledTonalButton(
            onClick = { showLibrariesPopup = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(id = R.string.show_libraries))
        }
    }

    if (showLibrariesPopup) {
        Dialog(
            onDismissRequest = { showLibrariesPopup = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            LibrariesContainer(Modifier.fillMaxSize())
        }
    }
}
