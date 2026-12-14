package com.akku.tracker.ui.screens.actions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akku.tracker.R
import com.akku.tracker.data.shizuku.ShizukuAvailability
import com.akku.tracker.ui.components.EmptyStateView
import com.akku.tracker.ui.screens.settings.SettingsViewModel
import com.akku.tracker.ui.theme.ExpressiveCardShape
import com.akku.tracker.ui.theme.ListItemCardShape
import com.akku.tracker.ui.theme.PillShape

@Composable
fun ActionsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        SnackbarHost(snackbarHostState)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.nav_actions),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    FilledTonalButton(onClick = viewModel::refreshPermissionsAndCapabilities) {
                        Text(stringResource(R.string.action_recheck))
                    }
                }
            }

            if (state.shizukuAvailability != ShizukuAvailability.READY) {
                item {
                    val (titleRes, descRes) = when (state.shizukuAvailability) {
                        ShizukuAvailability.NOT_INSTALLED ->
                            R.string.shizuku_state_not_installed to R.string.shizuku_desc_not_installed
                        ShizukuAvailability.NOT_RUNNING ->
                            R.string.shizuku_state_not_running to R.string.actions_shizuku_inactive_desc
                        ShizukuAvailability.PERMISSION_REQUIRED ->
                            R.string.shizuku_state_permission_required to R.string.shizuku_desc_permission_required
                        ShizukuAvailability.READY ->
                            R.string.shizuku_state_ready to R.string.actions_shizuku_inactive_desc
                    }
                    EmptyStateView(
                        title = stringResource(titleRes),
                        subtitle = stringResource(descRes),
                        primaryActionLabel = if (state.shizukuAvailability == ShizukuAvailability.PERMISSION_REQUIRED) {
                            stringResource(R.string.action_request_shizuku_permission)
                        } else {
                            stringResource(R.string.action_recheck)
                        },
                        onPrimaryAction = if (state.shizukuAvailability == ShizukuAvailability.PERMISSION_REQUIRED) {
                            viewModel::requestShizukuPermission
                        } else {
                            viewModel::refreshPermissionsAndCapabilities
                        }
                    )
                }
            }

            item {
                Text(
                    text = stringResource(R.string.actions_profiles_title),
                    style = MaterialTheme.typography.titleLarge
                )
            }

            items(state.profiles, key = { it.id }) { profile ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(profile.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                profile.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { viewModel.applyProfile(profile) },
                            enabled = state.shizukuAvailability == ShizukuAvailability.READY
                        ) {
                            Text(stringResource(R.string.action_apply))
                        }
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.actions_capabilities_title),
                    style = MaterialTheme.typography.titleLarge
                )
            }

            items(state.capabilities, key = { it.actionId }) { cap ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ListItemCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(cap.actionId, style = MaterialTheme.typography.titleMedium)
                            Text(
                                cap.reason,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = PillShape,
                            color = if (cap.supported) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ) {
                            Text(
                                text = stringResource(
                                    if (cap.supported) R.string.status_supported else R.string.status_unsupported
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
