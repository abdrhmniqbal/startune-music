package com.startune.music.presentation.navidrome.dashboard

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.startune.music.R
import com.startune.music.data.navidrome.NavidromeAccountSummary
import com.startune.music.data.navidrome.NavidromeCorruptAccount
import com.startune.music.presentation.navidrome.auth.NavidromeLoginActivity
import com.startune.music.ui.theme.RoundedSans
import kotlinx.collections.immutable.ImmutableList
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

/**
 * The accounts of this dashboard: pick which account the playlists and folders below belong
 * to, switch an account on or off, rename it, remove it, or add another server account.
 */
@Composable
fun NavidromeAccountsSection(
    accounts: ImmutableList<NavidromeAccountSummary>,
    corruptAccounts: ImmutableList<NavidromeCorruptAccount>,
    selectedAccountId: String?,
    accountsUnreadable: Boolean,
    onSelectAccount: (String) -> Unit,
    onSetEnabled: (String, Boolean) -> Unit,
    onRename: (String, String?) -> Unit,
    onRemove: (String) -> Unit,
    cardShape: AbsoluteSmoothCornerShape
) {
    val context = LocalContext.current
    var renameTarget by remember { mutableStateOf<NavidromeAccountSummary?>(null) }
    var removeTarget by remember { mutableStateOf<NavidromeAccountSummary?>(null) }
    var corruptRemoveTarget by remember { mutableStateOf<NavidromeCorruptAccount?>(null) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.navidrome_accounts_title),
                style = MaterialTheme.typography.titleMedium,
                fontFamily = RoundedSans,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.navidrome_accounts_subtitle),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = RoundedSans,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (accountsUnreadable) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.navidrome_accounts_unreadable),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = RoundedSans,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(Modifier.height(8.dp))
            accounts.forEach { account ->
                AccountRow(
                    account = account,
                    selected = account.id == selectedAccountId,
                    onSelect = { onSelectAccount(account.id) },
                    onSetEnabled = { enabled -> onSetEnabled(account.id, enabled) },
                    onRename = { renameTarget = account },
                    onRemove = { removeTarget = account }
                )
            }
            corruptAccounts.forEach { account ->
                CorruptAccountRow(
                    account = account,
                    onRemove = { corruptRemoveTarget = account }
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.navidrome_accounts_edit_hint),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = RoundedSans,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(
                onClick = {
                    context.startActivity(Intent(context, NavidromeLoginActivity::class.java))
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.navidrome_accounts_add), fontFamily = RoundedSans)
            }
        }
    }

    renameTarget?.let { account ->
        var name by remember(account.id) { mutableStateOf(account.customName ?: "") }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = {
                Text(
                    stringResource(R.string.navidrome_accounts_rename),
                    fontFamily = RoundedSans
                )
            },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = {
                        Text(
                            stringResource(R.string.navidrome_accounts_rename_hint),
                            fontFamily = RoundedSans
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRename(account.id, name)
                    renameTarget = null
                }) {
                    Text(stringResource(R.string.navidrome_accounts_rename), fontFamily = RoundedSans)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.cancel), fontFamily = RoundedSans)
                }
            }
        )
    }

    removeTarget?.let { account ->
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            title = {
                Text(
                    stringResource(R.string.navidrome_accounts_remove_title, account.displayName),
                    fontFamily = RoundedSans
                )
            },
            text = {
                Text(
                    stringResource(R.string.navidrome_accounts_remove_body),
                    fontFamily = RoundedSans
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRemove(account.id)
                    removeTarget = null
                }) {
                    Text(
                        stringResource(R.string.navidrome_accounts_remove),
                        fontFamily = RoundedSans,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { removeTarget = null }) {
                    Text(stringResource(R.string.cancel), fontFamily = RoundedSans)
                }
            }
        )
    }

    corruptRemoveTarget?.let { account ->
        val name = account.displayName
            ?: stringResource(R.string.navidrome_accounts_corrupt_unknown)
        AlertDialog(
            onDismissRequest = { corruptRemoveTarget = null },
            title = {
                Text(
                    stringResource(R.string.navidrome_accounts_remove_title, name),
                    fontFamily = RoundedSans
                )
            },
            text = {
                Text(
                    stringResource(R.string.navidrome_accounts_corrupt_remove_body),
                    fontFamily = RoundedSans
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRemove(account.id)
                    corruptRemoveTarget = null
                }) {
                    Text(
                        stringResource(R.string.navidrome_accounts_remove),
                        fontFamily = RoundedSans,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { corruptRemoveTarget = null }) {
                    Text(stringResource(R.string.cancel), fontFamily = RoundedSans)
                }
            }
        )
    }
}

@Composable
private fun AccountRow(
    account: NavidromeAccountSummary,
    selected: Boolean,
    onSelect: () -> Unit,
    onSetEnabled: (Boolean) -> Unit,
    onRename: () -> Unit,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (selected) {
                Icons.Rounded.CheckCircle
            } else {
                Icons.Rounded.RadioButtonUnchecked
            },
            contentDescription = if (selected) {
                stringResource(R.string.navidrome_accounts_selected)
            } else {
                null
            },
            tint = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = account.displayName,
                style = MaterialTheme.typography.bodyLarge,
                fontFamily = RoundedSans,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (account.enabled) {
                    if (account.username.isBlank()) {
                        account.serverHost
                    } else {
                        "${account.username} · ${account.serverHost}"
                    }
                } else {
                    stringResource(R.string.navidrome_accounts_switched_off) +
                        " · ${account.serverHost}"
                },
                style = MaterialTheme.typography.bodySmall,
                fontFamily = RoundedSans,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = account.enabled,
            onCheckedChange = onSetEnabled
        )
        IconButton(onClick = onRename) {
            Icon(
                Icons.Rounded.Edit,
                contentDescription = stringResource(R.string.navidrome_accounts_rename),
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(onClick = onRemove) {
            Icon(
                Icons.Rounded.Delete,
                contentDescription = stringResource(R.string.navidrome_accounts_remove),
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * An account whose stored credentials could not be read. It cannot be selected, switched
 * or renamed; signing in again with the same server and username restores it, and the
 * remove action deletes only its data. Other accounts keep working either way.
 */
@Composable
private fun CorruptAccountRow(
    account: NavidromeCorruptAccount,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = account.displayName
                    ?: stringResource(R.string.navidrome_accounts_corrupt_unknown),
                style = MaterialTheme.typography.bodyLarge,
                fontFamily = RoundedSans,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = listOfNotNull(
                account.username?.takeIf { it.isNotBlank() },
                account.serverHost
            ).joinToString(" · ")
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = RoundedSans,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = stringResource(R.string.navidrome_accounts_corrupt_body),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = RoundedSans,
                color = MaterialTheme.colorScheme.error
            )
        }
        IconButton(onClick = onRemove) {
            Icon(
                Icons.Rounded.Delete,
                contentDescription = stringResource(R.string.navidrome_accounts_remove),
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
