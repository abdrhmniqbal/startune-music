package com.startune.music.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.startune.music.R
import com.startune.music.ui.theme.RoundedSans
import java.io.File

/**
 * Shared folder filter content, used by the Manage folders settings screen
 * and the setup folder page: a Material 3 Expressive Whitelist / Blacklist
 * mode switcher plus the list of configured folders for the active mode.
 */
@Composable
fun FolderFilterContent(
    isWhitelist: Boolean,
    folders: List<String>,
    onModeChange: (Boolean) -> Unit,
    onAddFolder: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor by animateColorAsState(
        targetValue = if (isWhitelist) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.error,
        label = "filter_accent"
    )
    val onAccentColor by animateColorAsState(
        targetValue = if (isWhitelist) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onError,
        label = "filter_on_accent"
    )
    val accentContainer by animateColorAsState(
        targetValue = if (isWhitelist) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.errorContainer,
        label = "filter_accent_container"
    )
    val onAccentContainer by animateColorAsState(
        targetValue = if (isWhitelist) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onErrorContainer,
        label = "filter_on_accent_container"
    )

    val internalLabel = stringResource(R.string.manage_folders_internal_storage)
    val sdCardLabel = stringResource(R.string.storage_sd_card)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(accentContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = onAccentContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.manage_folders_filter_title),
                            fontFamily = RoundedSans,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.manage_folders_filter_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ToggleSegmentButton(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            active = isWhitelist,
                            activeColor = MaterialTheme.colorScheme.primary,
                            inactiveColor = Color.Transparent,
                            activeContentColor = MaterialTheme.colorScheme.onPrimary,
                            inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            activeCornerRadius = 50.dp,
                            onClick = { onModeChange(true) },
                            text = stringResource(R.string.manage_folders_whitelist)
                        )
                        ToggleSegmentButton(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            active = !isWhitelist,
                            activeColor = MaterialTheme.colorScheme.error,
                            inactiveColor = Color.Transparent,
                            activeContentColor = MaterialTheme.colorScheme.onError,
                            inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            activeCornerRadius = 50.dp,
                            onClick = { onModeChange(false) },
                            text = stringResource(R.string.manage_folders_blacklist)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = accentContainer.copy(alpha = 0.38f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isWhitelist) Icons.Rounded.CheckCircle
                            else Icons.Rounded.DoNotDisturbOn,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(
                                if (isWhitelist) R.string.manage_folders_whitelist_description
                                else R.string.manage_folders_blacklist_description
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.manage_folders_title),
                    fontFamily = RoundedSans,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (folders.isNotEmpty()) {
                    Surface(
                        shape = CircleShape,
                        color = accentContainer
                    ) {
                        Text(
                            text = folders.size.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = onAccentContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            FilledTonalButton(
                onClick = onAddFolder,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = accentContainer,
                    contentColor = onAccentContainer
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.manage_folders_add),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (folders.isEmpty()) {
            ExpressiveEmptyState(
                icon = if (isWhitelist) Icons.Rounded.Folder else Icons.Rounded.FolderOff,
                title = stringResource(R.string.manage_folders_empty_title),
                subtitle = stringResource(R.string.manage_folders_empty_message),
                contained = true
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                folders.forEach { path ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(accentContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isWhitelist) Icons.Rounded.Folder
                                    else Icons.Rounded.FolderOff,
                                    contentDescription = stringResource(R.string.presentation_batch_d_cd_folder),
                                    tint = onAccentContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = folderDisplayName(path, internalLabel),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = friendlyFolderPath(path, internalLabel, sdCardLabel),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.StartEllipsis
                                )
                            }
                            FilledIconButton(
                                onClick = { onRemoveFolder(path) },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.cloud_remove_download),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun folderDisplayName(path: String, internalStorageLabel: String): String {
    val name = File(path).name
    return if (name == "0" || name.isEmpty()) internalStorageLabel else name
}

private fun friendlyFolderPath(
    path: String,
    internalStorageLabel: String,
    sdCardLabel: String
): String {
    val normalized = path.trimEnd('/')
    val internalPrefix = "/storage/emulated/0"
    if (normalized == internalPrefix) return internalStorageLabel
    if (normalized.startsWith("$internalPrefix/")) {
        val relative = normalized.removePrefix("$internalPrefix/")
        return "$internalStorageLabel · $relative"
    }
    val sdMatch = Regex("^/storage/([^/]+)(?:/(.*))?$").find(normalized)
    if (sdMatch != null) {
        val volume = sdMatch.groupValues[1]
        val relative = sdMatch.groupValues[2]
        if (volume != "emulated") {
            return if (relative.isBlank()) sdCardLabel else "$sdCardLabel · $relative"
        }
    }
    return path
}
