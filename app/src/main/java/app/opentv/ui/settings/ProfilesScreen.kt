/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.opentv.R
import app.opentv.ui.ProfilesViewModel
import app.opentv.ui.TvOutlinedButton
import app.opentv.ui.TvPrimaryButton
import app.opentv.ui.TvTextButton
import app.opentv.ui.channels.OnScreenKeyboard

/**
 * Who's watching. Add, rename, remove and switch between local profiles; the active one decides
 * whose continue-watching and watched state is in play across the app.
 */
@Composable
fun ProfilesScreen(
    onBack: () -> Unit,
    onLogout: () -> Unit,
    viewModel: ProfilesViewModel = viewModel(),
) {
    val profiles by viewModel.profiles.collectAsState()
    val activeId by viewModel.activeProfileId.collectAsState()
    val defaultProfileName = stringResource(R.string.profiles_default_name)

    // null = list; NEW = adding; a positive id = renaming that profile.
    var editing by remember { mutableStateOf<Long?>(null) }
    var confirmLogout by remember { mutableStateOf(false) }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text(stringResource(R.string.profiles_logout_title)) },
            text = { Text(stringResource(R.string.profiles_logout_message)) },
            confirmButton = {
                TvPrimaryButton(
                    onClick = { confirmLogout = false; onLogout() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.profiles_logout_confirm))
                }
            },
            dismissButton = {
                TvOutlinedButton(onClick = { confirmLogout = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    editing?.let { target ->
        val existing = profiles.firstOrNull { it.id == target }
        val initialName = when {
            target == NEW || existing == null -> ""
            existing.id == 1L && existing.name == "Me" -> defaultProfileName
            else -> existing.name
        }
        NameEntry(
            initial = initialName,
            heading = if (target == NEW) stringResource(R.string.profiles_new_heading) else stringResource(R.string.profiles_rename_heading),
            onCancel = { editing = null },
            onSave = { name ->
                if (target == NEW) viewModel.addProfile(name) else viewModel.rename(target, name)
                editing = null
            },
        )
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.profiles_title), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.weight(1f))
            TvOutlinedButton(
                onClick = { confirmLogout = true },
                contentColor = MaterialTheme.colorScheme.error,
                focusedContainerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.28f),
            ) {
                Text(stringResource(R.string.profiles_logout))
            }
            Spacer(Modifier.width(12.dp))
            TvPrimaryButton(onClick = { editing = NEW }) { Text(stringResource(R.string.profiles_add)) }
            Spacer(Modifier.width(12.dp))
            TvOutlinedButton(onClick = onBack) { Text(stringResource(R.string.common_done)) }
        }

        Spacer(Modifier.height(20.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.widthIn(max = 760.dp),
        ) {
            items(profiles, key = { it.id }) { profile ->
                val active = profile.id == activeId
                val displayName = if (profile.id == 1L && profile.name == "Me") defaultProfileName else profile.name
                Card {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (active) {
                                Text(
                                    stringResource(R.string.profiles_active),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        if (!active) {
                            TvTextButton(onClick = { viewModel.select(profile.id) }) { Text(stringResource(R.string.profiles_use)) }
                        }
                        TvTextButton(onClick = { editing = profile.id }) { Text(stringResource(R.string.profiles_rename)) }
                        if (profile.id != 1L) {
                            TvTextButton(
                                onClick = { viewModel.remove(profile.id) },
                                contentColor = MaterialTheme.colorScheme.error,
                            ) { Text(stringResource(R.string.common_remove)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NameEntry(
    initial: String,
    heading: String,
    onCancel: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(heading, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.width(20.dp))
            Text(
                name.ifEmpty { "…" },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.weight(1f))
            TvPrimaryButton(enabled = name.isNotBlank(), onClick = { onSave(name) }) { Text(stringResource(R.string.common_save)) }
            Spacer(Modifier.width(12.dp))
            TvOutlinedButton(onClick = onCancel) { Text(stringResource(R.string.common_cancel)) }
        }
        Spacer(Modifier.height(24.dp))
        OnScreenKeyboard(
            onKey = { if (name.length < 24) name += it },
            onSpace = { if (name.length < 24) name += " " },
            onBackspace = { name = name.dropLast(1) },
            onClear = { name = "" },
        )
    }
}

private const val NEW = -1L
