package com.akku.tracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.akku.tracker.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBrakeBottomSheet(
    appLabel: String,
    packageName: String,
    shizukuReady: Boolean,
    onForceStop: () -> Unit,
    onSetStandbyRare: () -> Unit,
    onSetStandbyRestricted: () -> Unit,
    onRestrictBackground: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.brake_sheet_title, appLabel),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = if (shizukuReady) {
                    packageName
                } else {
                    stringResource(R.string.brake_shizuku_required)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FilledTonalButton(
                onClick = onForceStop,
                enabled = shizukuReady,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.StopCircle, contentDescription = null)
                Spacer(Modifier.padding(horizontal = 4.dp))
                Text(stringResource(R.string.action_force_stop))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSetStandbyRare,
                    enabled = shizukuReady,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.HourglassBottom, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 2.dp))
                    Text(stringResource(R.string.action_bucket_rare))
                }
                OutlinedButton(
                    onClick = onSetStandbyRestricted,
                    enabled = shizukuReady,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.action_bucket_restricted))
                }
            }

            OutlinedButton(
                onClick = onRestrictBackground,
                enabled = shizukuReady,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Block, contentDescription = null)
                Spacer(Modifier.padding(horizontal = 4.dp))
                Text(stringResource(R.string.action_restrict_bg))
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
