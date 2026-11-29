/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.onboarding

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.opentv.R
import app.opentv.data.model.Source
import app.opentv.data.model.SourceKind
import app.opentv.isRunningOnTelevision
import app.opentv.ui.SourcesViewModel
import app.opentv.ui.TvOutlinedButton
import app.opentv.ui.TvPrimaryButton
import app.opentv.ui.channels.readClipboardText

/**
 * First-run setup and provider editor.
 * On TV, offers a top segmented pill to switch between QR phone setup and a compact 2-column
 * remote-control form designed to fit cleanly on 16:9 screens without excessive scrolling.
 */
@Composable
fun AddSourceScreen(
    viewModel: SourcesViewModel,
    onFinished: () -> Unit,
    editingSourceId: Long? = null,
) {
    val context = LocalContext.current
    val isTelevision = remember(context) { isRunningOnTelevision(context) }
    val showModeTabs = isTelevision && editingSourceId == null
    var usePhone by remember { mutableStateOf(showModeTabs) }

    val ui by viewModel.ui.collectAsState()
    LaunchedEffect(Unit) { viewModel.clearStatus() }

    val existing = remember(editingSourceId, ui.sources) {
        editingSourceId?.let { id -> ui.sources.firstOrNull { it.id == id } }
    }

    var kind by remember(existing?.id) { mutableStateOf(existing?.kind ?: SourceKind.XTREAM) }
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var url by remember(existing?.id) { mutableStateOf(existing?.url ?: "") }
    var username by remember(existing?.id) { mutableStateOf(existing?.username ?: "") }
    var password by remember(existing?.id) { mutableStateOf(existing?.password ?: "") }
    var revealPassword by remember(existing?.id) { mutableStateOf(false) }
    var mac by remember(existing?.id) { mutableStateOf(existing?.macAddress ?: "") }
    var epgUrl by remember(existing?.id) { mutableStateOf(existing?.epgUrl ?: "") }
    var showAdvanced by remember { mutableStateOf(false) }
    var userAgent by remember(existing?.id) { mutableStateOf(existing?.userAgent ?: Source.DEFAULT_USER_AGENT) }

    fun draft(): Source = (existing ?: Source(name = "", kind = kind, url = "")).copy(
        name = name.trim().ifBlank {
            if (kind == SourceKind.M3U) context.getString(R.string.onboarding_default_playlist_name)
            else context.getString(R.string.onboarding_default_provider_name)
        },
        kind = kind,
        url = url.trim(),
        username = username.trim().takeIf { it.isNotBlank() },
        password = password.trim().takeIf { it.isNotBlank() },
        macAddress = mac.trim().takeIf { it.isNotBlank() },
        epgUrl = epgUrl.trim().takeIf { it.isNotBlank() },
        userAgent = userAgent.trim().ifBlank { Source.DEFAULT_USER_AGENT },
    )

    val canSubmit = name.trim().isNotBlank() && url.isNotBlank() && when (kind) {
        SourceKind.XTREAM -> username.trim().isNotBlank() && password.trim().isNotBlank()
        SourceKind.M3U -> true
        SourceKind.STALKER -> mac.isNotBlank()
    }
    val saveButtonFocus = remember { FocusRequester() }
    val manualTabFocus = remember { FocusRequester() }
    val downToSaveModifier = Modifier.focusProperties {
        if (canSubmit && !ui.testing && !ui.syncing) down = saveButtonFocus
    }
    val upToManualTabModifier = if (showModeTabs) {
        Modifier.focusProperties { up = manualTabFocus }
    } else {
        Modifier
    }

    val fieldShape = RoundedCornerShape(12.dp)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Color.White,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f),
    )

    Column(Modifier.fillMaxSize()) {
        if (showModeTabs) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .border(
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            RoundedCornerShape(percent = 50),
                        )
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SetupModeTab(
                        label = stringResource(R.string.onboarding_tab_qr),
                        selected = usePhone,
                        onSelect = { usePhone = true },
                    )
                    SetupModeTab(
                        label = stringResource(R.string.onboarding_tab_manual),
                        selected = !usePhone,
                        onSelect = { usePhone = false },
                        modifier = Modifier.focusRequester(manualTabFocus),
                    )
                }
            }
        }

        if (usePhone) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                PhonePairingScreen(
                    onReceived = { draft -> viewModel.saveAndSync(draft) { onFinished() } },
                    onCancel = { usePhone = false },
                    showManualButton = !showModeTabs,
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = if (isTelevision) 40.dp else 20.dp,
                        vertical = if (showModeTabs) 10.dp else 24.dp,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = if (isTelevision) 860.dp else 600.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isTelevision) 0.24f else 0f))
                        .then(
                            if (isTelevision) Modifier.border(
                                BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                                RoundedCornerShape(20.dp),
                            ) else Modifier,
                        )
                        .padding(if (isTelevision) 24.dp else 0.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Compact header: title + provider type selector on one row for TV.
                    if (isTelevision) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                stringResource(
                                    if (existing != null) R.string.settings_edit_provider_title
                                    else R.string.onboarding_add_provider_title,
                                ),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            ProviderKindBar(
                                kind = kind,
                                onSelect = { kind = it; viewModel.clearStatus() },
                                chipModifier = upToManualTabModifier,
                            )
                        }
                    } else {
                        Text(
                            stringResource(
                                if (existing != null) R.string.settings_edit_provider_title
                                else R.string.onboarding_add_provider_title,
                            ),
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        ProviderKindBar(kind = kind, onSelect = { kind = it; viewModel.clearStatus() })
                    }

                    val urlLabel = when (kind) {
                        SourceKind.XTREAM -> stringResource(R.string.onboarding_server_address)
                        SourceKind.M3U -> stringResource(R.string.onboarding_playlist_url)
                        SourceKind.STALKER -> stringResource(R.string.onboarding_portal_url)
                    }
                    val urlPlaceholder = when (kind) {
                        SourceKind.XTREAM -> "https://servidor:8080"
                        SourceKind.M3U -> "https://servidor/lista.m3u"
                        SourceKind.STALKER -> "https://portal/c/"
                    }

                    if (isTelevision) {
                        // Compact 2-column grid for TV screens (zero Paste buttons; keyboard opens only on OK/click).
                        when (kind) {
                            SourceKind.XTREAM -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    TvTextField(
                                        value = name,
                                        onValueChange = { name = it.trimEnd() },
                                        label = { Text(stringResource(R.string.onboarding_name_required)) },
                                        placeholder = { Text("Ej. Juan - TV LG") },
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TvTextField(
                                        value = username,
                                        onValueChange = { username = it.trimEnd() },
                                        label = { Text(stringResource(R.string.recset_field_username)) },
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    TvTextField(
                                        value = password,
                                        onValueChange = { password = it.trimEnd() },
                                        label = { Text(stringResource(R.string.recset_field_password)) },
                                        trailingIcon = {
                                            IconButton(onClick = { revealPassword = !revealPassword }) {
                                                Icon(
                                                    if (revealPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                                    contentDescription = stringResource(
                                                        if (revealPassword) R.string.recset_pw_hide else R.string.recset_pw_show,
                                                    ),
                                                )
                                            }
                                        },
                                        visualTransformation = if (revealPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                                        onEditingChange = { isEditing -> revealPassword = isEditing },
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.weight(1f).then(if (!showAdvanced) downToSaveModifier else Modifier),
                                    )
                                    TvTextField(
                                        value = url,
                                        onValueChange = { url = it.trimEnd() },
                                        label = { Text(urlLabel) },
                                        placeholder = { Text(urlPlaceholder) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.weight(1f).then(if (!showAdvanced) downToSaveModifier else Modifier),
                                    )
                                }
                            }
                            SourceKind.M3U -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    TvTextField(
                                        value = name,
                                        onValueChange = { name = it.trimEnd() },
                                        label = { Text(stringResource(R.string.onboarding_name_required)) },
                                        placeholder = { Text("Ej. Juan - TV LG") },
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.weight(0.4f).then(if (!showAdvanced) downToSaveModifier else Modifier),
                                    )
                                    TvTextField(
                                        value = url,
                                        onValueChange = { url = it.trimEnd() },
                                        label = { Text(urlLabel) },
                                        placeholder = { Text(urlPlaceholder) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.weight(0.6f).then(if (!showAdvanced) downToSaveModifier else Modifier),
                                    )
                                }
                            }
                            SourceKind.STALKER -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    TvTextField(
                                        value = name,
                                        onValueChange = { name = it.trimEnd() },
                                        label = { Text(stringResource(R.string.onboarding_name_required)) },
                                        placeholder = { Text("Ej. Juan - TV LG") },
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TvTextField(
                                        value = mac,
                                        onValueChange = { mac = it.trimEnd() },
                                        label = { Text(stringResource(R.string.onboarding_mac_address)) },
                                        placeholder = { Text("00:1A:79:XX:XX:XX") },
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                TvTextField(
                                    value = url,
                                    onValueChange = { url = it.trimEnd() },
                                    label = { Text(urlLabel) },
                                    placeholder = { Text(urlPlaceholder) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                                    shape = fieldShape,
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth().then(if (!showAdvanced) downToSaveModifier else Modifier),
                                )
                            }
                        }
                    } else {
                        // Phone / tablet vertical layout (keeps Paste buttons).
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it.trimEnd() },
                            label = { Text(stringResource(R.string.onboarding_name_required)) },
                            placeholder = { Text("Ej. Juan - Celular") },
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (kind == SourceKind.XTREAM) {
                            OutlinedTextField(
                                value = username,
                                onValueChange = { username = it.trimEnd() },
                                label = { Text(stringResource(R.string.recset_field_username)) },
                                trailingIcon = { PasteButton { username += it } },
                                singleLine = true,
                                shape = fieldShape,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it.trimEnd() },
                                label = { Text(stringResource(R.string.recset_field_password)) },
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { revealPassword = !revealPassword }) {
                                            Icon(
                                                if (revealPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                                contentDescription = stringResource(
                                                    if (revealPassword) R.string.recset_pw_hide else R.string.recset_pw_show,
                                                ),
                                            )
                                        }
                                        PasteButton { password += it }
                                    }
                                },
                                singleLine = true,
                                visualTransformation = if (revealPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                shape = fieldShape,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth().onFocusChanged { revealPassword = it.isFocused },
                            )
                        }
                        OutlinedTextField(
                            value = url,
                            onValueChange = { url = it.trimEnd() },
                            label = { Text(urlLabel) },
                            placeholder = { Text(urlPlaceholder) },
                            trailingIcon = { PasteButton { url += it } },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (kind == SourceKind.STALKER) {
                            OutlinedTextField(
                                value = mac,
                                onValueChange = { mac = it.trimEnd() },
                                label = { Text(stringResource(R.string.onboarding_mac_address)) },
                                trailingIcon = { PasteButton { mac += it } },
                                singleLine = true,
                                shape = fieldShape,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    if (showAdvanced) {
                        if (isTelevision) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                TvTextField(
                                    value = epgUrl,
                                    onValueChange = { epgUrl = it.trimEnd() },
                                    label = { Text(stringResource(R.string.onboarding_guide_url_optional)) },
                                    shape = fieldShape,
                                    colors = fieldColors,
                                    modifier = Modifier.weight(1f).then(downToSaveModifier),
                                )
                                TvTextField(
                                    value = userAgent,
                                    onValueChange = { userAgent = it.trimEnd() },
                                    label = { Text("User-Agent") },
                                    shape = fieldShape,
                                    colors = fieldColors,
                                    modifier = Modifier.weight(1f).then(downToSaveModifier),
                                )
                            }
                        } else {
                            OutlinedTextField(
                                value = epgUrl,
                                onValueChange = { epgUrl = it.trimEnd() },
                                label = { Text(stringResource(R.string.onboarding_guide_url_optional)) },
                                singleLine = true,
                                shape = fieldShape,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = userAgent,
                                onValueChange = { userAgent = it.trimEnd() },
                                label = { Text("User-Agent") },
                                singleLine = true,
                                shape = fieldShape,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    ui.testResult?.let { message ->
                        Card(Modifier.fillMaxWidth()) {
                            Text(message, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    ui.testError?.let { message ->
                        Card(Modifier.fillMaxWidth()) {
                            Text(
                                message,
                                Modifier.padding(12.dp),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    ui.syncMessage?.let { message ->
                        Text(message, style = MaterialTheme.typography.bodyMedium)
                    }

                    Spacer(Modifier.height(4.dp))

                    // Action buttons: single row on TV; 2-row full-width layout on phones so nothing wraps.
                    if (isTelevision) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            TvOutlinedButton(onClick = { showAdvanced = !showAdvanced }) {
                                Text(
                                    if (showAdvanced) stringResource(R.string.onboarding_hide_advanced)
                                    else stringResource(R.string.onboarding_advanced),
                                )
                            }
                            TvOutlinedButton(
                                onClick = {
                                    if (!ui.testing && !ui.syncing) {
                                        name = ""
                                        username = ""
                                        password = ""
                                        url = ""
                                        mac = ""
                                        epgUrl = ""
                                        revealPassword = false
                                        viewModel.clearStatus()
                                    }
                                },
                            ) {
                                Text(stringResource(R.string.onboarding_clear_fields))
                            }
                            Spacer(Modifier.weight(1f))
                            TvOutlinedButton(
                                onClick = { if (!ui.testing && !ui.syncing) viewModel.test(draft()) },
                                enabled = canSubmit,
                            ) {
                                if (ui.testing) {
                                    CircularProgressIndicator(Modifier.height(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Text(stringResource(R.string.recset_test_connection))
                                }
                            }
                            TvPrimaryButton(
                                onClick = {
                                    if (!ui.testing && !ui.syncing) {
                                        viewModel.saveAndSync(draft()) { ok -> if (ok) onFinished() }
                                    }
                                },
                                enabled = canSubmit,
                                modifier = Modifier.focusRequester(saveButtonFocus),
                            ) {
                                Text(
                                    if (ui.syncing) stringResource(R.string.onboarding_working)
                                    else stringResource(R.string.onboarding_save_load),
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TvOutlinedButton(
                                    onClick = { showAdvanced = !showAdvanced },
                                    modifier = Modifier.weight(1f).height(44.dp),
                                ) {
                                    Text(
                                        if (showAdvanced) stringResource(R.string.onboarding_hide_advanced)
                                        else stringResource(R.string.onboarding_advanced),
                                        maxLines = 1,
                                    )
                                }
                                TvOutlinedButton(
                                    onClick = {
                                        if (!ui.testing && !ui.syncing) {
                                            name = ""
                                            username = ""
                                            password = ""
                                            url = ""
                                            mac = ""
                                            epgUrl = ""
                                            revealPassword = false
                                            viewModel.clearStatus()
                                        }
                                    },
                                    modifier = Modifier.weight(1f).height(44.dp),
                                ) {
                                    Text(stringResource(R.string.onboarding_clear_fields), maxLines = 1)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TvOutlinedButton(
                                    onClick = { if (!ui.testing && !ui.syncing) viewModel.test(draft()) },
                                    enabled = canSubmit,
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) {
                                    if (ui.testing) {
                                        CircularProgressIndicator(Modifier.height(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text(stringResource(R.string.recset_test_connection), maxLines = 1)
                                    }
                                }
                                TvPrimaryButton(
                                    onClick = {
                                        if (!ui.testing && !ui.syncing) {
                                            viewModel.saveAndSync(draft()) { ok -> if (ok) onFinished() }
                                        }
                                    },
                                    enabled = canSubmit,
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) {
                                    Text(
                                        if (ui.syncing) stringResource(R.string.onboarding_working)
                                        else stringResource(R.string.onboarding_save_load),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    if (!isTelevision) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            stringResource(R.string.onboarding_privacy_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderKindBar(
    kind: SourceKind,
    onSelect: (SourceKind) -> Unit,
    chipModifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.65f))
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)), shape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProviderKindChip(
            label = stringResource(R.string.onboarding_xtream_login),
            selected = kind == SourceKind.XTREAM,
            onClick = { onSelect(SourceKind.XTREAM) },
            modifier = chipModifier,
        )
        ProviderKindChip(
            label = stringResource(R.string.onboarding_m3u_url),
            selected = kind == SourceKind.M3U,
            onClick = { onSelect(SourceKind.M3U) },
            modifier = chipModifier,
        )
        ProviderKindChip(
            label = stringResource(R.string.onboarding_stalker_portal),
            selected = kind == SourceKind.STALKER,
            onClick = { onSelect(SourceKind.STALKER) },
            modifier = chipModifier,
        )
    }
}

@Composable
private fun ProviderKindChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(percent = 50)
    val bg = when {
        focused -> MaterialTheme.colorScheme.primary
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
        else -> Color.Transparent
    }
    val textColor = when {
        focused -> MaterialTheme.colorScheme.onPrimary
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor,
        )
    }
}

@Composable
private fun SetupModeTab(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(percent = 50)
    val bg = when {
        focused -> MaterialTheme.colorScheme.primary
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.26f)
        else -> Color.Transparent
    }
    val textColor = when {
        focused -> MaterialTheme.colorScheme.onPrimary
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .onFocusChanged { state ->
                focused = state.isFocused
                if (state.isFocused && !selected) onSelect()
            }
            .clickable(onClick = onSelect)
            .padding(horizontal = 24.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor,
        )
    }
}

/**
 * TV-friendly OutlinedTextField: stays read-only while navigating with D-pad arrows so the soft
 * keyboard does NOT pop up automatically, and opens the keyboard only when the user clicks /
 * presses OK (Center/Enter) on the field.
 */
@Composable
private fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: @Composable () -> Unit,
    shape: Shape,
    colors: TextFieldColors,
    modifier: Modifier = Modifier,
    placeholder: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
    onEditingChange: ((Boolean) -> Unit)? = null,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    var editing by remember { mutableStateOf(false) }

    LaunchedEffect(editing) {
        onEditingChange?.invoke(editing)
        if (editing) keyboardController?.show()
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        placeholder = placeholder,
        trailingIcon = trailingIcon,
        singleLine = true,
        readOnly = !editing,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = KeyboardActions(
            onDone = {
                editing = false
                keyboardController?.hide()
            },
        ),
        shape = shape,
        colors = colors,
        modifier = modifier
            .onFocusChanged { state ->
                if (!state.isFocused && editing) {
                    editing = false
                    keyboardController?.hide()
                }
            }
            .onPreviewKeyEvent { event ->
                val isConfirm = event.key == Key.DirectionCenter ||
                    event.key == Key.Enter ||
                    event.key == Key.NumPadEnter
                if (isConfirm && !editing) {
                    if (event.type == KeyEventType.KeyUp) {
                        editing = true
                    }
                    true
                } else if (event.key == Key.Back && editing && event.type == KeyEventType.KeyUp) {
                    editing = false
                    keyboardController?.hide()
                    true
                } else {
                    false
                }
            },
    )
}

@Composable
private fun PasteButton(onPaste: (String) -> Unit) {
    val context = LocalContext.current
    IconButton(
        onClick = {
            val pasted = readClipboardText(context)
            if (pasted != null) onPaste(pasted.trim())
            else Toast.makeText(context, context.getString(R.string.kbd_clipboard_empty), Toast.LENGTH_SHORT).show()
        },
    ) {
        Icon(Icons.Filled.ContentPaste, contentDescription = stringResource(R.string.kbd_paste))
    }
}
