/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.opentv.R
import app.opentv.control.RemoteControlClient
import kotlinx.coroutines.launch

@Composable
fun RemoteControlScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val client = remember { RemoteControlClient(context) }
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var label by remember { mutableStateOf(Build.MODEL) }
    var enrolled by remember { mutableStateOf(client.isEnrolled) }
    var working by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButtonRow(onBack)
        Text(stringResource(R.string.settings_control_title), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.settings_control_description), style = MaterialTheme.typography.bodyLarge)

        when {
            !client.isConfigured -> Text(
                stringResource(R.string.settings_control_not_configured),
                color = MaterialTheme.colorScheme.error,
            )
            enrolled -> {
                Text(stringResource(R.string.settings_control_linked), color = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.settings_control_device_id, client.deviceId.orEmpty()))
                Text(stringResource(R.string.settings_control_revoke_hint))
            }
            else -> {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter(Char::isDigit).take(8) },
                    label = { Text(stringResource(R.string.settings_control_code)) },
                    supportingText = { Text(stringResource(R.string.settings_control_code_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    enabled = !working,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(80) },
                    label = { Text(stringResource(R.string.settings_control_label)) },
                    singleLine = true,
                    enabled = !working,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
                )
                Button(
                    enabled = !working && code.length == 8,
                    onClick = {
                        working = true
                        message = ""
                        scope.launch {
                            val result = client.enroll(code, label)
                            enrolled = client.isEnrolled
                            message = result.message
                            working = false
                        }
                    },
                ) {
                    if (working) CircularProgressIndicator()
                    else Text(stringResource(R.string.settings_control_link))
                }
            }
        }
        if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun TextButtonRow(onBack: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onBack) {
        Text(stringResource(R.string.common_done))
    }
}
