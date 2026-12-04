package com.startune.music.presentation.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.startune.music.R
import com.startune.music.data.preferences.AppColorScheme
import com.startune.music.data.preferences.ColorRoleKeys
import com.startune.music.data.preferences.SchemeRoles
import com.startune.music.presentation.components.ExpressiveScrollBar
import com.startune.music.presentation.components.HsvColorPicker
import com.startune.music.presentation.components.MiniPlayerHeight
import com.startune.music.presentation.components.ToggleSegmentButton
import com.startune.music.presentation.utils.getSegmentedItemShape
import com.startune.music.presentation.viewmodel.ColorSchemeViewModel
import com.startune.music.presentation.viewmodel.EditorInitial
import com.startune.music.ui.theme.LocalStartuneDarkTheme
import com.startune.music.ui.theme.RoundedSans
import com.startune.music.ui.theme.colorToHex
import com.startune.music.ui.theme.hexToColor
import com.startune.music.ui.theme.isValidHex
import com.startune.music.ui.theme.normalizeHex
import com.startune.music.ui.theme.rainbowColors
import com.startune.music.ui.theme.roleColor
import com.startune.music.ui.theme.toColorScheme

private enum class ColorRole(val labelRes: Int) {
    PRIMARY(R.string.color_scheme_role_primary),
    SECONDARY(R.string.color_scheme_role_secondary),
    TERTIARY(R.string.color_scheme_role_tertiary),
    BACKGROUND(R.string.color_scheme_role_background),
    SURFACE(R.string.color_scheme_role_surface),
    ERROR(R.string.error)
}

private data class AdvancedRole(val key: String, val labelRes: Int)

private data class AdvancedGroup(val headerRes: Int, val roles: List<AdvancedRole>)

private val ADVANCED_GROUPS = listOf(
    AdvancedGroup(
        R.string.color_scheme_group_containers,
        listOf(
            AdvancedRole(ColorRoleKeys.PRIMARY_CONTAINER, R.string.color_scheme_role_primary_container),
            AdvancedRole(ColorRoleKeys.ON_PRIMARY_CONTAINER, R.string.color_scheme_role_on_primary_container),
            AdvancedRole(ColorRoleKeys.SECONDARY_CONTAINER, R.string.color_scheme_role_secondary_container),
            AdvancedRole(ColorRoleKeys.ON_SECONDARY_CONTAINER, R.string.color_scheme_role_on_secondary_container),
            AdvancedRole(ColorRoleKeys.TERTIARY_CONTAINER, R.string.color_scheme_role_tertiary_container),
            AdvancedRole(ColorRoleKeys.ON_TERTIARY_CONTAINER, R.string.color_scheme_role_on_tertiary_container),
            AdvancedRole(ColorRoleKeys.ERROR_CONTAINER, R.string.color_scheme_role_error_container),
            AdvancedRole(ColorRoleKeys.ON_ERROR_CONTAINER, R.string.color_scheme_role_on_error_container)
        )
    ),
    AdvancedGroup(
        R.string.color_scheme_role_surface,
        listOf(
            AdvancedRole(ColorRoleKeys.SURFACE_VARIANT, R.string.color_scheme_role_surface_variant),
            AdvancedRole(ColorRoleKeys.SURFACE_DIM, R.string.color_scheme_role_surface_dim),
            AdvancedRole(ColorRoleKeys.SURFACE_BRIGHT, R.string.color_scheme_role_surface_bright),
            AdvancedRole(ColorRoleKeys.SURFACE_CONTAINER_LOWEST, R.string.color_scheme_role_surface_container_lowest),
            AdvancedRole(ColorRoleKeys.SURFACE_CONTAINER_LOW, R.string.color_scheme_role_surface_container_low),
            AdvancedRole(ColorRoleKeys.SURFACE_CONTAINER, R.string.color_scheme_role_surface_container),
            AdvancedRole(ColorRoleKeys.SURFACE_CONTAINER_HIGH, R.string.color_scheme_role_surface_container_high),
            AdvancedRole(ColorRoleKeys.SURFACE_CONTAINER_HIGHEST, R.string.color_scheme_role_surface_container_highest)
        )
    ),
    AdvancedGroup(
        R.string.color_scheme_group_text,
        listOf(
            AdvancedRole(ColorRoleKeys.ON_PRIMARY, R.string.color_scheme_role_on_primary),
            AdvancedRole(ColorRoleKeys.ON_SECONDARY, R.string.color_scheme_role_on_secondary),
            AdvancedRole(ColorRoleKeys.ON_TERTIARY, R.string.color_scheme_role_on_tertiary),
            AdvancedRole(ColorRoleKeys.ON_BACKGROUND, R.string.color_scheme_role_on_background),
            AdvancedRole(ColorRoleKeys.ON_SURFACE, R.string.color_scheme_role_on_surface),
            AdvancedRole(ColorRoleKeys.ON_ERROR, R.string.color_scheme_role_on_error),
            AdvancedRole(ColorRoleKeys.ON_SURFACE_VARIANT, R.string.color_scheme_role_on_surface_variant)
        )
    ),
    AdvancedGroup(
        R.string.color_scheme_role_outline,
        listOf(
            AdvancedRole(ColorRoleKeys.OUTLINE, R.string.color_scheme_role_outline),
            AdvancedRole(ColorRoleKeys.OUTLINE_VARIANT, R.string.color_scheme_role_outline_variant)
        )
    ),
    AdvancedGroup(
        R.string.color_scheme_group_fixed,
        listOf(
            AdvancedRole(ColorRoleKeys.PRIMARY_FIXED, R.string.color_scheme_role_primary_fixed),
            AdvancedRole(ColorRoleKeys.PRIMARY_FIXED_DIM, R.string.color_scheme_role_primary_fixed_dim),
            AdvancedRole(ColorRoleKeys.ON_PRIMARY_FIXED, R.string.color_scheme_role_on_primary_fixed),
            AdvancedRole(ColorRoleKeys.ON_PRIMARY_FIXED_VARIANT, R.string.color_scheme_role_on_primary_fixed_variant),
            AdvancedRole(ColorRoleKeys.SECONDARY_FIXED, R.string.color_scheme_role_secondary_fixed),
            AdvancedRole(ColorRoleKeys.SECONDARY_FIXED_DIM, R.string.color_scheme_role_secondary_fixed_dim),
            AdvancedRole(ColorRoleKeys.ON_SECONDARY_FIXED, R.string.color_scheme_role_on_secondary_fixed),
            AdvancedRole(ColorRoleKeys.ON_SECONDARY_FIXED_VARIANT, R.string.color_scheme_role_on_secondary_fixed_variant),
            AdvancedRole(ColorRoleKeys.TERTIARY_FIXED, R.string.color_scheme_role_tertiary_fixed),
            AdvancedRole(ColorRoleKeys.TERTIARY_FIXED_DIM, R.string.color_scheme_role_tertiary_fixed_dim),
            AdvancedRole(ColorRoleKeys.ON_TERTIARY_FIXED, R.string.color_scheme_role_on_tertiary_fixed),
            AdvancedRole(ColorRoleKeys.ON_TERTIARY_FIXED_VARIANT, R.string.color_scheme_role_on_tertiary_fixed_variant)
        )
    ),
    AdvancedGroup(
        R.string.color_scheme_group_inverse,
        listOf(
            AdvancedRole(ColorRoleKeys.INVERSE_SURFACE, R.string.color_scheme_role_inverse_surface),
            AdvancedRole(ColorRoleKeys.INVERSE_ON_SURFACE, R.string.color_scheme_role_inverse_on_surface),
            AdvancedRole(ColorRoleKeys.INVERSE_PRIMARY, R.string.color_scheme_role_inverse_primary)
        )
    ),
    AdvancedGroup(
        R.string.color_scheme_group_other,
        listOf(
            AdvancedRole(ColorRoleKeys.SCRIM, R.string.color_scheme_role_scrim),
            AdvancedRole(ColorRoleKeys.SURFACE_TINT, R.string.color_scheme_role_surface_tint)
        )
    )
)

private sealed interface PickerTarget {
    val isDark: Boolean
    val labelRes: Int
    val hex: String

    data class Base(
        override val isDark: Boolean,
        val role: ColorRole,
        override val hex: String
    ) : PickerTarget {
        override val labelRes: Int get() = role.labelRes
    }

    data class Override(
        override val isDark: Boolean,
        val key: String,
        override val labelRes: Int,
        override val hex: String
    ) : PickerTarget

    data class Rainbow(
        override val isDark: Boolean,
        val index: Int,
        override val hex: String
    ) : PickerTarget {
        override val labelRes: Int get() = R.string.color_scheme_rainbow
    }
}

private val PRESET_COLORS = listOf(
    "#F44336", "#E91E63", "#9C27B0", "#673AB7",
    "#3F51B5", "#2196F3", "#03A9F4", "#00BCD4",
    "#009688", "#4CAF50", "#8BC34A", "#CDDC39",
    "#FFEB3B", "#FFC107", "#FF9800", "#FF5722",
    "#795548", "#9E9E9E", "#607D8B", "#000000",
    "#FFFFFF", "#E6B450", "#88C0D0", "#CBA6F7"
)

private fun SchemeRoles.withRole(role: ColorRole, hex: String): SchemeRoles = when (role) {
    ColorRole.PRIMARY -> copy(primary = hex)
    ColorRole.SECONDARY -> copy(secondary = hex)
    ColorRole.TERTIARY -> copy(tertiary = hex)
    ColorRole.BACKGROUND -> copy(background = hex)
    ColorRole.SURFACE -> copy(surface = hex)
    ColorRole.ERROR -> copy(error = hex)
}

private fun SchemeRoles.roleHex(role: ColorRole): String = when (role) {
    ColorRole.PRIMARY -> primary
    ColorRole.SECONDARY -> secondary
    ColorRole.TERTIARY -> tertiary
    ColorRole.BACKGROUND -> background
    ColorRole.SURFACE -> surface
    ColorRole.ERROR -> error
}

private fun SchemeRoles.withOverride(key: String, hex: String): SchemeRoles =
    copy(overrides = overrides + (key to hex))

private fun SchemeRoles.withoutOverride(key: String): SchemeRoles =
    copy(overrides = overrides - key)

private fun SchemeRoles.withRainbow(index: Int, hex: String, isDark: Boolean): SchemeRoles {
    val effective = rainbowColors(isDark).map { colorToHex(it.container) }
    val padded = effective.toMutableList()
    while (padded.size <= index) padded.add(effective.getOrElse(padded.size) { "#000000" })
    padded[index] = hex
    return copy(rainbow = padded)
}

private fun SchemeRoles.withoutRainbow(): SchemeRoles = copy(rainbow = emptyList())

@Composable
fun ColorSchemeEditorScreen(
    themeId: String,
    onBack: () -> Unit,
    viewModel: ColorSchemeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    var initial by remember { mutableStateOf<EditorInitial?>(null) }
    var notFound by remember { mutableStateOf(false) }

    LaunchedEffect(themeId) {
        initial = viewModel.loadEditorInitial(themeId)
        if (initial == null) notFound = true
    }
    LaunchedEffect(notFound) {
        if (notFound) onBack()
    }

    val loaded = initial
    if (loaded == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }

    ColorSchemeEditorContent(
        loaded = loaded,
        initialDarkTab = LocalStartuneDarkTheme.current,
        onBack = onBack,
        onSave = { scheme ->
            viewModel.saveCustomScheme(scheme)
            onBack()
        },
        newSchemeId = viewModel::newSchemeId,
        onShowNameRequired = {
            Toast.makeText(
                context,
                context.getString(R.string.color_scheme_name_required),
                Toast.LENGTH_SHORT
            ).show()
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ColorSchemeEditorContent(
    loaded: EditorInitial,
    initialDarkTab: Boolean,
    onBack: () -> Unit,
    onSave: (AppColorScheme) -> Unit,
    newSchemeId: () -> String,
    onShowNameRequired: () -> Unit
) {
    var name by remember(loaded) { mutableStateOf(loaded.name) }
    var light by remember(loaded) { mutableStateOf(loaded.light) }
    var dark by remember(loaded) { mutableStateOf(loaded.dark) }
    var editingDark by remember { mutableStateOf(initialDarkTab) }
    var showAdvanced by remember { mutableStateOf(false) }
    var pickerTarget by remember { mutableStateOf<PickerTarget?>(null) }

    val activeRoles = if (editingDark) dark else light
    val lazyListState = rememberLazyListState()

    fun handleSave() {
        if (name.isBlank()) {
            onShowNameRequired()
            return
        }
        onSave(
            AppColorScheme(
                id = loaded.id ?: newSchemeId(),
                name = name.trim(),
                light = light,
                dark = dark
            )
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(
                            if (loaded.id == null) R.string.color_scheme_new
                            else R.string.color_scheme_edit_title
                        ),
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
                    Button(
                        onClick = ::handleSave,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_save),
                            fontWeight = FontWeight.SemiBold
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
                    bottom = MiniPlayerHeight + ListExtraBottomGap
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "live_preview") {
                    LiveThemePreviewCard(
                        themeName = name.ifBlank { stringResource(R.string.color_scheme_name_placeholder) },
                        roles = activeRoles,
                        isDark = editingDark
                    )
                }

                item(key = "mode_toggle") {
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
                                    .height(42.dp),
                                active = !editingDark,
                                activeColor = MaterialTheme.colorScheme.primary,
                                inactiveColor = Color.Transparent,
                                activeContentColor = MaterialTheme.colorScheme.onPrimary,
                                inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                activeCornerRadius = 50.dp,
                                onClick = { editingDark = false },
                                text = stringResource(R.string.color_scheme_light)
                            )
                            ToggleSegmentButton(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                                active = editingDark,
                                activeColor = MaterialTheme.colorScheme.primary,
                                inactiveColor = Color.Transparent,
                                activeContentColor = MaterialTheme.colorScheme.onPrimary,
                                inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                activeCornerRadius = 50.dp,
                                onClick = { editingDark = true },
                                text = stringResource(R.string.color_scheme_dark)
                            )
                        }
                    }
                }

                item(key = "name_field") {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.color_scheme_name_label)) },
                        placeholder = { Text(stringResource(R.string.color_scheme_name_placeholder)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        shape = RoundedCornerShape(20.dp),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.Transparent
                        )
                    )
                }

                item(key = "core_colors") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.color_scheme_core_colors),
                            fontFamily = RoundedSans,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        val rows = ColorRole.entries.chunked(2)
                        rows.forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { role ->
                                    val hex = activeRoles.roleHex(role)
                                    CoreColorSwatchCard(
                                        label = stringResource(role.labelRes),
                                        hex = hex,
                                        onClick = {
                                            pickerTarget = PickerTarget.Base(
                                                isDark = editingDark,
                                                role = role,
                                                hex = hex
                                            )
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "rainbow_strip") {
                    RainbowStripCard(
                        roles = activeRoles,
                        isDark = editingDark,
                        onPick = { index, hex ->
                            pickerTarget = PickerTarget.Rainbow(
                                isDark = editingDark,
                                index = index,
                                hex = hex
                            )
                        },
                        onReset = {
                            if (editingDark) dark = dark.withoutRainbow()
                            else light = light.withoutRainbow()
                        }
                    )
                }

                item(key = "advanced_section") {
                    val overrideCount = activeRoles.overrides.size
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showAdvanced = !showAdvanced }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.color_scheme_advanced),
                                        fontFamily = RoundedSans,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (overrideCount > 0) {
                                            stringResource(R.string.color_scheme_advanced_customized, overrideCount)
                                        } else {
                                            stringResource(R.string.color_scheme_advanced_auto)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = if (showAdvanced) Icons.Rounded.ExpandLess
                                    else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            AnimatedVisibility(visible = showAdvanced) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 12.dp, bottom = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    AdvancedRolesSection(
                                        roles = activeRoles,
                                        isDark = editingDark,
                                        onPick = { key, labelRes, hex ->
                                            pickerTarget = PickerTarget.Override(
                                                isDark = editingDark,
                                                key = key,
                                                labelRes = labelRes,
                                                hex = hex
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ExpressiveScrollBar(
                listState = lazyListState,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(
                        top = scaffoldPadding.calculateTopPadding() + 12.dp,
                        bottom = MiniPlayerHeight + 24.dp,
                        end = 10.dp
                    )
            )
        }
    }

    pickerTarget?.let { target ->
        val pickerTitle = when (target) {
            is PickerTarget.Rainbow -> stringResource(R.string.color_scheme_rainbow_slot, target.index + 1)
            else -> stringResource(target.labelRes)
        }
        val showReset = when (target) {
            is PickerTarget.Base -> false
            is PickerTarget.Override -> {
                val roles = if (target.isDark) dark else light
                roles.overrides.containsKey(target.key)
            }
            is PickerTarget.Rainbow -> {
                val roles = if (target.isDark) dark else light
                roles.rainbow.isNotEmpty()
            }
        }
        ColorPickerDialog(
            title = pickerTitle,
            currentHex = target.hex,
            showResetToAuto = showReset,
            onResetToAuto = {
                when (target) {
                    is PickerTarget.Override -> {
                        if (target.isDark) dark = dark.withoutOverride(target.key)
                        else light = light.withoutOverride(target.key)
                    }
                    is PickerTarget.Rainbow -> {
                        if (target.isDark) dark = dark.withoutRainbow()
                        else light = light.withoutRainbow()
                    }
                    is PickerTarget.Base -> Unit
                }
                pickerTarget = null
            },
            onDismiss = { pickerTarget = null },
            onConfirm = { pickedHex ->
                when (target) {
                    is PickerTarget.Base -> {
                        if (target.isDark) dark = dark.withRole(target.role, pickedHex)
                        else light = light.withRole(target.role, pickedHex)
                    }
                    is PickerTarget.Override -> {
                        if (target.isDark) dark = dark.withOverride(target.key, pickedHex)
                        else light = light.withOverride(target.key, pickedHex)
                    }
                    is PickerTarget.Rainbow -> {
                        if (target.isDark) dark = dark.withRainbow(target.index, pickedHex, isDark = true)
                        else light = light.withRainbow(target.index, pickedHex, isDark = false)
                    }
                }
                pickerTarget = null
            }
        )
    }
}

@Composable
private fun LiveThemePreviewCard(
    themeName: String,
    roles: SchemeRoles,
    isDark: Boolean
) {
    val previewScheme = remember(roles, isDark) { roles.toColorScheme(dark = isDark) }
    MaterialTheme(colorScheme = previewScheme) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Mini Library header + action pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = themeName,
                            fontFamily = RoundedSans,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(
                                if (isDark) R.string.color_scheme_dark
                                else R.string.color_scheme_light
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.color_scheme_preview_shuffle),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }

                // Mini song row card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.color_scheme_preview_track),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.color_scheme_preview_artist),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoreColorSwatchCard(
    label: String,
    hex: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(hexToColor(hex))
                    .border(
                        width = 1.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = CircleShape
                    )
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = hex,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun RainbowStripCard(
    roles: SchemeRoles,
    isDark: Boolean,
    onPick: (Int, String) -> Unit,
    onReset: () -> Unit
) {
    val palette = remember(roles, isDark) { roles.rainbowColors(isDark) }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.color_scheme_rainbow),
                        fontFamily = RoundedSans,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.color_scheme_rainbow_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (roles.rainbow.isNotEmpty()) {
                    TextButton(
                        onClick = onReset,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                    ) {
                        Text(text = stringResource(R.string.color_scheme_reset_auto))
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                palette.forEachIndexed { index, genreColor ->
                    val hex = colorToHex(genreColor.container)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(genreColor.container)
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape
                            )
                            .clickable { onPick(index, hex) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdvancedRolesSection(
    roles: SchemeRoles,
    isDark: Boolean,
    onPick: (key: String, labelRes: Int, hex: String) -> Unit
) {
    val derived = remember(roles, isDark) { roles.toColorScheme(dark = isDark) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ADVANCED_GROUPS.forEach { group ->
            Text(
                text = stringResource(group.headerRes),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                group.roles.forEachIndexed { index, role ->
                    val isAuto = !roles.overrides.containsKey(role.key)
                    val effectiveHex = colorToHex(derived.roleColor(role.key))
                    AdvancedRoleRow(
                        label = stringResource(role.labelRes),
                        hex = effectiveHex,
                        isAuto = isAuto,
                        shape = getSegmentedItemShape(index, group.roles.size),
                        onClick = { onPick(role.key, role.labelRes, effectiveHex) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdvancedRoleRow(
    label: String,
    hex: String,
    isAuto: Boolean,
    shape: Shape,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 58.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(hexToColor(hex))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = CircleShape
                    )
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            )
            if (isAuto) {
                Text(
                    text = stringResource(R.string.color_scheme_auto),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
            Text(
                text = hex,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ColorPickerDialog(
    title: String,
    currentHex: String,
    showResetToAuto: Boolean,
    onResetToAuto: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var hex by remember { mutableStateOf(currentHex) }
    val normalized = normalizeHex(hex)
    val valid = isValidHex(normalized)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontFamily = RoundedSans, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(if (valid) hexToColor(normalized) else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape
                            )
                    )
                    OutlinedTextField(
                        value = hex,
                        onValueChange = { hex = it },
                        label = { Text(stringResource(R.string.color_scheme_hex_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        isError = hex.isNotBlank() && !valid,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent
                        )
                    )
                }
                if (hex.isNotBlank() && !valid) {
                    Text(
                        text = stringResource(R.string.color_scheme_hex_invalid),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                HsvColorPicker(
                    color = if (valid) hexToColor(normalized) else MaterialTheme.colorScheme.primary,
                    onColorChange = { picked -> hex = colorToHex(picked) },
                    modifier = Modifier.fillMaxWidth()
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PRESET_COLORS.chunked(8).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { preset ->
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(hexToColor(preset))
                                        .border(
                                            width = 1.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant,
                                            shape = CircleShape
                                        )
                                        .clickable { hex = preset }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { onConfirm(normalized) }
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            Row {
                if (showResetToAuto) {
                    TextButton(onClick = onResetToAuto) {
                        Text(stringResource(R.string.color_scheme_reset_auto))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        }
    )
}
