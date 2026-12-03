package com.startune.music.presentation.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.startune.music.R
import com.startune.music.data.updates.AppUpdateInfo
import com.startune.music.data.updates.AppUpdateManager
import com.startune.music.presentation.viewmodel.AppUpdateViewModel
import com.startune.music.ui.theme.RoundedSans
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

private val UpdateNotesCardShape = AbsoluteSmoothCornerShape(
    cornerRadiusTR = 24.dp, smoothnessAsPercentBR = 60,
    cornerRadiusBR = 24.dp, smoothnessAsPercentTL = 60,
    cornerRadiusTL = 24.dp, smoothnessAsPercentBL = 60,
    cornerRadiusBL = 24.dp, smoothnessAsPercentTR = 60
)

private val UpdatePrimaryButtonShape = AbsoluteSmoothCornerShape(
    cornerRadiusTR = 20.dp, smoothnessAsPercentBR = 60,
    cornerRadiusBR = 20.dp, smoothnessAsPercentTL = 60,
    cornerRadiusTL = 20.dp, smoothnessAsPercentBL = 60,
    cornerRadiusBL = 20.dp, smoothnessAsPercentTR = 60
)

private val UpdateSecondaryButtonShape = AbsoluteSmoothCornerShape(
    cornerRadiusTR = 18.dp, smoothnessAsPercentBR = 60,
    cornerRadiusBR = 18.dp, smoothnessAsPercentTL = 60,
    cornerRadiusTL = 18.dp, smoothnessAsPercentBL = 60,
    cornerRadiusBL = 18.dp, smoothnessAsPercentTR = 60
)

@OptIn(ExperimentalTextApi::class)
@Composable
private fun rememberUpdateFlexFont(weight: Int, width: Float = 104f, rond: Float = 100f): FontFamily =
    remember(weight, width, rond) {
        FontFamily(
            Font(
                resId = R.font.gflex_variable,
                weight = FontWeight(weight),
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(weight),
                    FontVariation.width(width.coerceIn(25f, 151f)),
                    FontVariation.Setting("ROND", rond)
                )
            )
        )
    }

/**
 * Shared Material 3 Expressive update sheet shown both on startup checks and
 * manual update checks from Settings. Offers Download, Remind me later, and Skip,
 * with live download progress and one-tap APK install once downloaded.
 */
@Composable
fun AppUpdateSheet(
    update: AppUpdateInfo,
    onDismiss: () -> Unit,
    onDontRemind: () -> Unit,
    viewModel: AppUpdateViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val downloadState by viewModel.downloadState.collectAsStateWithLifecycle()

    AppUpdateSheetContent(
        update = update,
        downloadState = downloadState,
        onDownload = {
            if (update.downloadUrl.isBlank()) {
                openUpdateUrl(context, update.htmlUrl)
            } else {
                viewModel.enqueueDownload(update)
            }
        },
        onCancelDownload = { viewModel.cancelDownload() },
        onInstall = { file ->
            if (viewModel.installDownloadedApk(file)) {
                onDismiss()
            } else {
                Toast.makeText(
                    context,
                    context.getString(R.string.update_enable_install),
                    Toast.LENGTH_LONG
                ).show()
            }
        },
        onRemindLater = onDismiss,
        onSkip = onDontRemind
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AppUpdateSheetContent(
    update: AppUpdateInfo,
    downloadState: AppUpdateManager.DownloadState,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: (java.io.File) -> Unit,
    onRemindLater: () -> Unit,
    onSkip: () -> Unit
) {
    val scrollState = rememberScrollState()
    val badgeShape = MaterialShapes.Cookie9Sided.toShape()
    val density = LocalDensity.current
    val wavyStroke = remember(density) {
        Stroke(width = with(density) { 3.5.dp.toPx() }, cap = StrokeCap.Round)
    }
    val currentDisplay = remember(update.currentVersion) {
        if (update.currentVersion.startsWith("v", ignoreCase = true)) update.currentVersion
        else "v${update.currentVersion}"
    }
    val newDisplay = remember(update.newVersion) {
        if (update.newVersion.startsWith("v", ignoreCase = true)) update.newVersion
        else "v${update.newVersion}"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 16.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Drag handle
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f))
            )
        }

        // Expressive header: Cookie9Sided update badge + Flex title + version transition pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(badgeShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.update_sheet_title),
                    fontFamily = rememberUpdateFlexFont(weight = 860, width = 106f),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.update_version_transition,
                                currentDisplay,
                                newDisplay
                            ),
                            fontFamily = rememberUpdateFlexFont(weight = 760, width = 102f),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1
                        )
                    }
                    if (update.prerelease) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiaryContainer)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.presentation_batch_g_changelog_prerelease),
                                fontFamily = rememberUpdateFlexFont(weight = 740, width = 100f),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Release notes bento container
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(UpdateNotesCardShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    shape = UpdateNotesCardShape
                )
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.update_whats_new),
                fontFamily = rememberUpdateFlexFont(weight = 780, width = 104f),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp)
                    .verticalScroll(scrollState)
            ) {
                val releaseNotes = update.body.takeIf { it.isNotBlank() }
                if (releaseNotes != null) {
                    ChangelogMarkdownBody(body = releaseNotes)
                } else {
                    Text(
                        text = stringResource(R.string.presentation_batch_g_changelog_no_release_notes),
                        fontFamily = RoundedSans,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Download state + 3 clear actions (Download, Remind me later, Skip)
        when (val state = downloadState) {
            is AppUpdateManager.DownloadState.Downloading -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(UpdatePrimaryButtonShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (state.progress != null) {
                                stringResource(
                                    R.string.update_downloading,
                                    (state.progress * 100).toInt().coerceIn(0, 100)
                                )
                            } else {
                                stringResource(R.string.update_downloading_indeterminate)
                            },
                            fontFamily = rememberUpdateFlexFont(weight = 760, width = 102f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (state.progress != null) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "${(state.progress * 100).toInt().coerceIn(0, 100)}%",
                                    fontFamily = rememberUpdateFlexFont(weight = 820, width = 104f),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                    if (state.progress != null) {
                        LinearWavyProgressIndicator(
                            progress = { state.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(14.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            stroke = wavyStroke,
                            trackStroke = wavyStroke,
                            wavelength = 16.dp
                        )
                    } else {
                        LinearWavyProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(14.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            stroke = wavyStroke,
                            trackStroke = wavyStroke,
                            wavelength = 16.dp
                        )
                    }
                }
                FilledTonalButton(
                    onClick = onCancelDownload,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = UpdateSecondaryButtonShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.cancel),
                        fontFamily = rememberUpdateFlexFont(weight = 760, width = 100f),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            is AppUpdateManager.DownloadState.Downloaded -> {
                Button(
                    onClick = { onInstall(state.file) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = UpdatePrimaryButtonShape
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.update_install),
                        fontFamily = rememberUpdateFlexFont(weight = 780, width = 104f),
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                FilledTonalButton(
                    onClick = onRemindLater,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = UpdateSecondaryButtonShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Text(
                        text = stringResource(R.string.update_action_remind_later),
                        fontFamily = rememberUpdateFlexFont(weight = 740, width = 100f),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            AppUpdateManager.DownloadState.Failed -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(UpdateSecondaryButtonShape)
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.update_download_failed),
                        fontFamily = RoundedSans,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
                UpdateIdleActionButtons(
                    hasDirectApk = update.downloadUrl.isNotBlank(),
                    onDownload = onDownload,
                    onRemindLater = onRemindLater,
                    onSkip = onSkip
                )
            }

            AppUpdateManager.DownloadState.Idle -> {
                UpdateIdleActionButtons(
                    hasDirectApk = update.downloadUrl.isNotBlank(),
                    onDownload = onDownload,
                    onRemindLater = onRemindLater,
                    onSkip = onSkip
                )
            }
        }
    }
}

@Composable
private fun UpdateIdleActionButtons(
    hasDirectApk: Boolean,
    onDownload: () -> Unit,
    onRemindLater: () -> Unit,
    onSkip: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = onDownload,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = UpdatePrimaryButtonShape
        ) {
            Icon(
                imageVector = if (hasDirectApk) Icons.Rounded.Download else Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(
                    if (hasDirectApk) R.string.update_action_download
                    else R.string.update_view_on_github
                ),
                fontFamily = rememberUpdateFlexFont(weight = 780, width = 104f),
                style = MaterialTheme.typography.titleSmall
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = onRemindLater,
                modifier = Modifier
                    .weight(1.35f)
                    .height(46.dp),
                shape = UpdateSecondaryButtonShape,
                contentPadding = PaddingValues(horizontal = 12.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            ) {
                Text(
                    text = stringResource(R.string.update_action_remind_later),
                    fontFamily = rememberUpdateFlexFont(weight = 740, width = 98f),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalButton(
                onClick = onSkip,
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp),
                shape = UpdateSecondaryButtonShape,
                contentPadding = PaddingValues(horizontal = 12.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Text(
                    text = stringResource(R.string.update_action_skip),
                    fontFamily = rememberUpdateFlexFont(weight = 740, width = 98f),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun openUpdateUrl(context: Context, url: String) {
    if (url.isBlank()) return
    val uri = try { url.toUri() } catch (_: Throwable) { url.toUri() }
    val intent = Intent(Intent.ACTION_VIEW, uri)
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
    }
}
