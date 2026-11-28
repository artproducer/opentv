/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.opentv.R
import app.opentv.control.RemoteControlClient
import app.opentv.data.model.Source
import app.opentv.pairing.QrCodes
import app.opentv.ui.TvOutlinedButton
import app.opentv.ui.TvPrimaryButton
import kotlinx.coroutines.delay

/** Displays a one-use web setup link and waits for the phone to submit provider credentials. */
@Composable
fun PhonePairingScreen(
    onReceived: (Source) -> Unit,
    onCancel: () -> Unit,
    showManualButton: Boolean = true,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val client = remember { RemoteControlClient(context) }
    val latestOnReceived by rememberUpdatedState(onReceived)
    var retry by remember { mutableIntStateOf(0) }
    var url by remember { mutableStateOf<String?>(null) }
    var manualUrl by remember { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var ready by remember { mutableStateOf(false) }
    var regenerating by remember { mutableStateOf(false) }
    var remainingSeconds by remember { mutableIntStateOf(10 * 60) }

    LaunchedEffect(retry) {
        val hadSession = url != null
        if (hadSession) {
            regenerating = true
        }
        problem = null
        ready = false
        val session = runCatching { client.startCloudSetup() }.getOrElse {
            regenerating = false
            problem = it.message ?: "No se pudo iniciar la configuración remota."
            return@LaunchedEffect
        }
        url = session.url
        manualUrl = session.manualUrl
        code = session.code
        remainingSeconds = 10 * 60
        regenerating = false
        val deadline = System.currentTimeMillis() + 10 * 60_000L
        var nextPollAt = 0L
        while (System.currentTimeMillis() < deadline) {
            val now = System.currentTimeMillis()
            remainingSeconds = ((deadline - now + 999) / 1_000).toInt().coerceAtLeast(0)
            if (now >= nextPollAt) {
                val result = client.pollCloudSetup(session)
                nextPollAt = System.currentTimeMillis() + 2_000
                if (result.error == null) {
                    result.source?.let {
                        ready = true
                        latestOnReceived(it)
                        return@LaunchedEffect
                    }
                }
            }
            delay(1_000)
        }
        // Automatically rotate to a fresh QR/code when the 10-minute window expires.
        retry++
    }

    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        when {
            ready -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.pairing_got_it))
            }
            problem != null -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.widthIn(max = 620.dp),
            ) {
                Text(stringResource(R.string.pairing_stopped), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(10.dp))
                Text(problem.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    TvPrimaryButton(onClick = { retry++ }) { Text(stringResource(R.string.pairing_cloud_retry)) }
                    if (showManualButton) {
                        TvOutlinedButton(onClick = onCancel) { Text(stringResource(R.string.pairing_type_on_tv)) }
                    }
                }
            }
            url == null -> CircularProgressIndicator()
            else -> Listening(
                url = url.orEmpty(),
                manualUrl = manualUrl.orEmpty(),
                code = code.orEmpty(),
                remainingSeconds = remainingSeconds,
                regenerating = regenerating,
                showManualButton = showManualButton,
                onRegenerate = { if (!regenerating) retry++ },
                onCancel = onCancel,
            )
        }
    }
}

@Composable
private fun Listening(
    url: String,
    manualUrl: String,
    code: String,
    remainingSeconds: Int,
    regenerating: Boolean,
    showManualButton: Boolean,
    onRegenerate: () -> Unit,
    onCancel: () -> Unit,
) {
    val qr = remember(url) { QrCodes.render(url, 600) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(48.dp),
    ) {
        Box(
            modifier = Modifier.size(300.dp).clip(RoundedCornerShape(16.dp)).background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            if (qr != null) {
                Image(
                    bitmap = qr.asImageBitmap(),
                    contentDescription = stringResource(R.string.pairing_qr_desc),
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                )
            }
            if (regenerating) {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.78f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = Color.Black)
                }
            }
        }
        Column(Modifier.widthIn(max = 560.dp)) {
            Text(stringResource(R.string.pairing_cloud_setup_title), style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.pairing_cloud_setup_desc),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.pairing_cloud_manual_url), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(manualUrl, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.pairing_cloud_code_label), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(code, fontSize = 40.sp, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            val minutes = remainingSeconds / 60
            val seconds = remainingSeconds % 60
            Text(
                stringResource(R.string.pairing_cloud_expires_in, "%d:%02d".format(minutes, seconds)),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TvPrimaryButton(onClick = onRegenerate, enabled = !regenerating) {
                    Text(stringResource(R.string.pairing_cloud_retry))
                }
                if (showManualButton) {
                    TvOutlinedButton(onClick = onCancel) {
                        Text(stringResource(R.string.pairing_type_on_tv))
                    }
                }
            }
        }
    }
}
