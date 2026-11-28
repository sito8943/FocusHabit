package dev.sito8943.focushabit.feature.sync

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sito8943.focushabit.R
import dev.sito8943.focushabit.core.sync.SyncCoordinator
import dev.sito8943.focushabit.core.sync.SyncStatus

/**
 * Another account signed in with unsynced changes of the previous one: upload
 * them to this one or discard them. Not dismissed by tapping outside:
 * discarding has to be on purpose.
 */
@Composable
fun AccountSwitchDialog(coordinator: SyncCoordinator) {
    val status by coordinator.status.collectAsStateWithLifecycle()
    val pending = (status as? SyncStatus.AccountSwitch)?.pending ?: return
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.account_switch_title)) },
        text = { Text(pluralStringResource(R.plurals.account_switch_message, pending, pending)) },
        confirmButton = {
            TextButton(onClick = { coordinator.resolveAccountSwitch(upload = true) }) {
                Text(stringResource(R.string.account_switch_upload))
            }
        },
        dismissButton = {
            TextButton(onClick = { coordinator.resolveAccountSwitch(upload = false) }) {
                Text(stringResource(R.string.account_switch_discard), color = MaterialTheme.colorScheme.error)
            }
        },
    )
}
