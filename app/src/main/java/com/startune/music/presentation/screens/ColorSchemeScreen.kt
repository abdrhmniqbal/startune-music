package com.startune.music.presentation.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.startune.music.R
import com.startune.music.data.preferences.AppColorScheme
import com.startune.music.data.preferences.ColorSchemeIds
import com.startune.music.data.preferences.ColorSchemeSort
import com.startune.music.data.preferences.SchemeRoles
import com.startune.music.presentation.components.ExpressiveScrollBar
import com.startune.music.presentation.components.MiniPlayerHeight
import com.startune.music.presentation.components.MoreMenuListRow
import com.startune.music.presentation.components.rememberModalSheetState
import com.startune.music.presentation.viewmodel.ColorSchemeImportResult
import com.startune.music.presentation.viewmodel.ColorSchemeViewModel
import com.startune.music.ui.theme.BuiltInColorSchemes
import com.startune.music.ui.theme.LocalStartuneDarkTheme
import com.startune.music.ui.theme.RoundedSans
import com.startune.music.ui.theme.hexToColor
import com.startune.music.ui.theme.toColorScheme
import kotlinx.coroutines.launch

internal data class SchemeGridEntry(
    val id: String,
    val name: String,
    val roles: SchemeRoles,
    val custom: AppColorScheme?
)

@Composable
fun ColorSchemeScreen(
    onBack: () -> Unit,
    onEditTheme: (String) -> Unit,
    viewModel: ColorSchemeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selectedId by viewModel.selectedSchemeId.collectAsStateWithLifecycle()
    val customs by viewModel.customSchemes.collectAsStateWithLifecycle()
    val sort by viewModel.colorSchemeSort.collectAsStateWithLifecycle()
    val isDark = LocalStartuneDarkTheme.current

    var exportScheme by remember { mutableStateOf<AppColorScheme?>(null) }
    var deleteScheme by remember { mutableStateOf<AppColorScheme?>(null) }
    var showSortSheet by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val scheme = exportScheme
        exportScheme = null
        if (uri == null || scheme == null) return@rememberLauncherForActivityResult
        try {
            context.contentResolver.openOutputStream(uri)?.use {
                it.write(viewModel.exportJson(scheme).toByteArray())
            }
        } catch (_: Exception) {
            Toast.makeText(
                context,
                context.getString(R.string.color_scheme_export_failed),
                Toast.LENGTH_SHORT
            ).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = try {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
            } catch (_: Exception) {
                null
            }
            when (val result = text?.let { viewModel.importFromJson(it) }) {
                is ColorSchemeImportResult.Success -> Toast.makeText(
                    context,
                    context.getString(R.string.color_scheme_imported, result.name),
                    Toast.LENGTH_SHORT
                ).show()
                else -> Toast.makeText(
                    context,
                    context.getString(R.string.color_scheme_invalid_file),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    ColorSchemePickerContent(
        selectedId = selectedId,
        customs = customs,
        sort = sort,
        isDark = isDark,
        onBack = onBack,
        onImportClick = { importLauncher.launch(arrayOf("application/json")) },
        onSortClick = { showSortSheet = true },
        onCreateNew = { onEditTheme("new") },
        onSelectScheme = viewModel::selectScheme,
        onEditTheme = onEditTheme,
        onExportScheme = { scheme ->
            exportScheme = scheme
            exportLauncher.launch("${scheme.name}.json")
        },
        onRequestDelete = { scheme -> deleteScheme = scheme }
    )

    if (showSortSheet) {
        ColorSchemeSortSheet(
            selected = sort,
            onOptionSelected = {
                viewModel.setColorSchemeSort(it)
                showSortSheet = false
            },
            onDismissRequest = { showSortSheet = false }
        )
    }

    deleteScheme?.let { scheme ->
        AlertDialog(
            onDismissRequest = { deleteScheme = null },
            title = { Text(stringResource(R.string.color_scheme_delete_title)) },
            text = { Text(stringResource(R.string.color_scheme_delete_message, scheme.name)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteCustomScheme(scheme.id)
                    deleteScheme = null
                    Toast.makeText(
                        context,
                        context.getString(R.string.color_scheme_deleted),
                        Toast.LENGTH_SHORT
                    ).show()
                }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteScheme = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ColorSchemePickerContent(
    selectedId: String,
    customs: List<AppColorScheme>,
    sort: ColorSchemeSort,
    isDark: Boolean,
    onBack: () -> Unit,
    onImportClick: () -> Unit,
    onSortClick: () -> Unit,
    onCreateNew: () -> Unit,
    onSelectScheme: (String) -> Unit,
    onEditTheme: (String) -> Unit,
    onExportScheme: (AppColorScheme) -> Unit,
    onRequestDelete: (AppColorScheme) -> Unit
) {
    val builtInEntries = remember(isDark, sort) {
        val list = BuiltInColorSchemes.all.map { scheme ->
            SchemeGridEntry(
                id = scheme.id,
                name = scheme.name,
                roles = if (isDark) scheme.dark else scheme.light,
                custom = null
            )
        }
        when (sort) {
            ColorSchemeSort.DEFAULT -> list
            ColorSchemeSort.NAME_AZ -> list.sortedBy { it.name.lowercase() }
            ColorSchemeSort.NAME_ZA -> list.sortedByDescending { it.name.lowercase() }
        }
    }

    val customEntries = remember(customs, isDark, sort) {
        val list = customs.map { scheme ->
            SchemeGridEntry(
                id = scheme.id,
                name = scheme.name,
                roles = if (isDark) scheme.dark else scheme.light,
                custom = scheme
            )
        }
        when (sort) {
            ColorSchemeSort.DEFAULT -> list
            ColorSchemeSort.NAME_AZ -> list.sortedBy { it.name.lowercase() }
            ColorSchemeSort.NAME_ZA -> list.sortedByDescending { it.name.lowercase() }
        }
    }

    val lazyListState = rememberLazyListState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.setcat_color_scheme_title),
                        fontFamily = RoundedSans,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    FilledTonalIconButton(
                        onClick = onBack,
                        modifier = Modifier.padding(start = 6.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.auth_cd_back)
                        )
                    }
                },
                actions = {
                    FilledTonalIconButton(
                        onClick = onSortClick,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = stringResource(R.string.cd_sort_options)
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onImportClick,
                        modifier = Modifier.padding(end = 6.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    ) {
                        Icon(
                            Icons.Rounded.FileOpen,
                            contentDescription = stringResource(R.string.color_scheme_import)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { scaffoldPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = scaffoldPadding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = scaffoldPadding.calculateBottomPadding() + MiniPlayerHeight + ListExtraBottomGap
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "dynamic_hero") {
                    DynamicColorHeroCard(
                        selected = selectedId == ColorSchemeIds.DYNAMIC,
                        onClick = { onSelectScheme(ColorSchemeIds.DYNAMIC) }
                    )
                }

                item(key = "custom_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(
                                if (customEntries.isNotEmpty()) R.string.color_scheme_section_custom
                                else R.string.color_scheme_section_presets
                            ),
                            fontFamily = RoundedSans,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FilledTonalButton(
                            onClick = onCreateNew,
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.color_scheme_new),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (customEntries.isNotEmpty()) {
                    val customRows = customEntries.chunked(2)
                    items(customRows.size, key = { "custom_row_$it" }) { rowIndex ->
                        ThemeCardGridRow(
                            entries = customRows[rowIndex],
                            selectedId = selectedId,
                            isDark = isDark,
                            onSelect = onSelectScheme,
                            onEdit = onEditTheme,
                            onCopy = { onEditTheme("copy_$it") },
                            onExport = onExportScheme,
                            onDelete = onRequestDelete
                        )
                    }

                    item(key = "presets_header") {
                        Text(
                            text = stringResource(R.string.color_scheme_section_presets),
                            fontFamily = RoundedSans,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(start = 4.dp, top = 6.dp)
                        )
                    }
                }

                val presetRows = builtInEntries.chunked(2)
                items(presetRows.size, key = { "preset_row_$it" }) { rowIndex ->
                    ThemeCardGridRow(
                        entries = presetRows[rowIndex],
                        selectedId = selectedId,
                        isDark = isDark,
                        onSelect = onSelectScheme,
                        onEdit = onEditTheme,
                        onCopy = { onEditTheme("copy_$it") },
                        onExport = onExportScheme,
                        onDelete = onRequestDelete
                    )
                }
            }

            ExpressiveScrollBar(
                listState = lazyListState,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(
                        top = scaffoldPadding.calculateTopPadding() + 12.dp,
                        bottom = scaffoldPadding.calculateBottomPadding() + MiniPlayerHeight + 24.dp,
                        end = 10.dp
                    )
            )
        }
    }
}

@Composable
private fun DynamicColorHeroCard(
    selected: Boolean,
    onClick: () -> Unit
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        label = "dynamic_border"
    )
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = if (selected) BorderStroke(2.dp, borderColor) else null,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.color_scheme_dynamic_name),
                    fontFamily = RoundedSans,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.color_scheme_dynamic_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.color_scheme_selected),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeCardGridRow(
    entries: List<SchemeGridEntry>,
    selectedId: String,
    isDark: Boolean,
    onSelect: (String) -> Unit,
    onEdit: (String) -> Unit,
    onCopy: (String) -> Unit,
    onExport: (AppColorScheme) -> Unit,
    onDelete: (AppColorScheme) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        entries.forEach { entry ->
            ThemePreviewCard(
                entry = entry,
                selected = selectedId == entry.id,
                isDark = isDark,
                onClick = { onSelect(entry.id) },
                onEdit = entry.custom?.let { { onEdit(it.id) } },
                onCopy = { onCopy(entry.id) },
                onExport = entry.custom?.let { { onExport(it) } },
                onDelete = entry.custom?.let { { onDelete(it) } },
                modifier = Modifier.weight(1f)
            )
        }
        if (entries.size == 1) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ThemePreviewCard(
    entry: SchemeGridEntry,
    selected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
    onEdit: (() -> Unit)?,
    onCopy: (() -> Unit)?,
    onExport: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    var showOptionsSheet by remember { mutableStateOf(false) }
    val previewScheme = remember(entry.roles, isDark) {
        entry.roles.toColorScheme(dark = isDark)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = if (selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
        },
        onClick = onClick
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Mini app preview canvas rendered in this theme's own ColorScheme
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(previewScheme.background)
                    .padding(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    // Mini header bar + accent pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .width(46.dp)
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(previewScheme.primary)
                        )
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(previewScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = previewScheme.onPrimaryContainer,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }

                    // Mini song row 1
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(previewScheme.surfaceContainer)
                            .padding(horizontal = 7.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(previewScheme.secondaryContainer)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(54.dp)
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(previewScheme.onSurface.copy(alpha = 0.85f))
                            )
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(previewScheme.onSurfaceVariant.copy(alpha = 0.7f))
                            )
                        }
                    }

                    // Mini bottom pill bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(previewScheme.surfaceContainerHigh)
                            .padding(horizontal = 7.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(previewScheme.primary)
                            )
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(previewScheme.secondary)
                            )
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(previewScheme.tertiary)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(7.dp)
                                .clip(CircleShape)
                                .background(previewScheme.tertiaryContainer)
                        )
                    }
                }

                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .border(2.dp, previewScheme.background, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = stringResource(R.string.color_scheme_selected),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            // Card footer: title + menu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 4.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.name,
                    fontFamily = RoundedSans,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onEdit != null || onCopy != null || onExport != null || onDelete != null) {
                    IconButton(
                        onClick = { showOptionsSheet = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showOptionsSheet) {
        ColorSchemeRowOptionsSheet(
            name = entry.name,
            onDismiss = { showOptionsSheet = false },
            onEdit = onEdit,
            onCopy = onCopy,
            onExport = onExport,
            onDelete = onDelete
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColorSchemeRowOptionsSheet(
    name: String,
    onDismiss: () -> Unit,
    onEdit: (() -> Unit)?,
    onCopy: (() -> Unit)?,
    onExport: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    val sheetState = rememberModalSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = name,
                fontFamily = RoundedSans,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onEdit != null) {
                    MoreMenuListRow(
                        label = stringResource(R.string.color_scheme_edit),
                        icon = Icons.Rounded.Edit,
                        onClick = {
                            onDismiss()
                            onEdit()
                        }
                    )
                }
                if (onCopy != null) {
                    MoreMenuListRow(
                        label = stringResource(R.string.action_copy),
                        icon = Icons.Rounded.ContentCopy,
                        onClick = {
                            onDismiss()
                            onCopy()
                        }
                    )
                }
                if (onExport != null) {
                    MoreMenuListRow(
                        label = stringResource(R.string.action_export),
                        icon = Icons.Rounded.Upload,
                        onClick = {
                            onDismiss()
                            onExport()
                        }
                    )
                }
                if (onDelete != null) {
                    MoreMenuListRow(
                        label = stringResource(R.string.action_delete),
                        icon = Icons.Rounded.Delete,
                        destructive = true,
                        onClick = {
                            onDismiss()
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColorSchemeSortSheet(
    selected: ColorSchemeSort,
    onOptionSelected: (ColorSchemeSort) -> Unit,
    onDismissRequest: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = stringResource(R.string.color_scheme_sort_title),
                fontFamily = RoundedSans,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp)
            )
            ColorSchemeSort.entries.forEach { option ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOptionSelected(option) }
                        .padding(horizontal = 24.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = stringResource(option.labelRes),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    if (option == selected) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    } else {
                        Spacer(modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}
