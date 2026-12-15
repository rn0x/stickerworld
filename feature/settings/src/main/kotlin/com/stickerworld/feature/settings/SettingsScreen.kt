package com.stickerworld.feature.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Whatsapp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stickerworld.core.datastore.AppLocale
import com.stickerworld.core.datastore.ThemeMode
import com.stickerworld.core.designsystem.component.BrandMark
import com.stickerworld.core.designsystem.R as DesignR

private data class ThemeOption(
    val mode: ThemeMode,
    @param:StringRes val label: Int,
    val icon: ImageVector,
)

private val themeOptions =
    listOf(
        ThemeOption(ThemeMode.DARK, R.string.settings_theme_dark, Icons.Outlined.DarkMode),
        ThemeOption(ThemeMode.LIGHT, R.string.settings_theme_light, Icons.Outlined.LightMode),
        ThemeOption(ThemeMode.SYSTEM, R.string.settings_theme_system, Icons.Outlined.SettingsBrightness),
    )

private data class LanguageOption(
    val tag: String,
    @param:StringRes val label: Int,
)

private val languageOptions =
    listOf(
        LanguageOption(AppLocale.SYSTEM_TAG, R.string.settings_language_system),
        LanguageOption("ar", R.string.language_name_ar),
        LanguageOption("en", R.string.language_name_en),
        LanguageOption("fr", R.string.language_name_fr),
        LanguageOption("es", R.string.language_name_es),
        LanguageOption("tr", R.string.language_name_tr),
        LanguageOption("hi", R.string.language_name_hi),
        LanguageOption("id", R.string.language_name_in),
        LanguageOption("ur", R.string.language_name_ur),
    )

private val WhatsAppGreen = Color(0xFF25D366)

@Suppress("LongMethod", "LongParameterList") // Sections, pickers and links share one settings surface.
@Composable
fun SettingsScreen(
    appVersion: String,
    onAboutClick: () -> Unit,
    onLicensesClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val selectedTheme by viewModel.themeMode.collectAsStateWithLifecycle()
    val languageTag by viewModel.languageTag.collectAsStateWithLifecycle()
    val privacyOptionsRequired = remember { viewModel.privacyOptionsRequired() }
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val activity = remember(context) { context.findActivity() }
    var showLanguagePicker by remember { mutableStateOf(false) }

    val currentLanguage =
        languageOptions.firstOrNull { it.tag == languageTag } ?: languageOptions.first()

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(R.string.settings_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(22.dp))
        SettingsSection(
            icon = Icons.Outlined.Palette,
            title = stringResource(R.string.settings_appearance),
            tint = MaterialTheme.colorScheme.primary,
        ) {
            ThemePicker(
                selected = selectedTheme,
                onSelect = viewModel::setThemeMode,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.settings_appearance_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp),
            )
        }

        Spacer(Modifier.height(20.dp))
        SettingsSection(
            icon = Icons.Outlined.Translate,
            title = stringResource(R.string.settings_language),
            tint = MaterialTheme.colorScheme.secondary,
        ) {
            SettingsCard {
                SettingsRow(
                    icon = Icons.Outlined.Translate,
                    tint = MaterialTheme.colorScheme.secondary,
                    title = stringResource(R.string.settings_language_dialog_title),
                    subtitle =
                        stringResource(
                            if (languageTag == AppLocale.SYSTEM_TAG) {
                                R.string.settings_language_system_value
                            } else {
                                currentLanguage.label
                            },
                        ),
                    onClick = { showLanguagePicker = true },
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        SettingsSection(
            icon = Icons.Outlined.SupportAgent,
            title = stringResource(R.string.settings_support),
            tint = MaterialTheme.colorScheme.tertiary,
        ) {
            SettingsCard {
                SettingsRow(
                    icon = Icons.Outlined.Mail,
                    tint = MaterialTheme.colorScheme.secondary,
                    title = stringResource(R.string.settings_email),
                    subtitle = stringResource(DesignR.string.support_email),
                    onClick = {
                        runCatching {
                            uriHandler.openUri("mailto:${context.getString(DesignR.string.support_email)}")
                        }
                    },
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Whatsapp,
                    tint = WhatsAppGreen,
                    title = stringResource(R.string.settings_whatsapp),
                    subtitle = stringResource(R.string.support_whatsapp_display),
                    onClick = {
                        runCatching {
                            uriHandler.openUri(context.getString(R.string.support_whatsapp_url))
                        }
                    },
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.GraphicEq,
                    tint = MaterialTheme.colorScheme.tertiary,
                    title = stringResource(R.string.settings_sound_support_title),
                    subtitle = stringResource(R.string.settings_sound_support_hint),
                    onClick = {
                        runCatching {
                            uriHandler.openUri("https://play.google.com/store/apps/details?id=com.whatsapp")
                        }
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.settings_support_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }

        Spacer(Modifier.height(20.dp))
        SettingsSection(
            icon = Icons.Outlined.Info,
            title = stringResource(R.string.settings_about_section),
            tint = MaterialTheme.colorScheme.primary,
        ) {
            SettingsCard {
                SettingsRow(
                    icon = Icons.Outlined.Info,
                    tint = MaterialTheme.colorScheme.primary,
                    title = stringResource(R.string.settings_about),
                    onClick = onAboutClick,
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Description,
                    tint = MaterialTheme.colorScheme.secondary,
                    title = stringResource(R.string.settings_licenses),
                    onClick = onLicensesClick,
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Tag,
                    tint = MaterialTheme.colorScheme.tertiary,
                    title = stringResource(R.string.settings_version),
                    value = appVersion,
                )
                // Only shown where the ad privacy message requires a permanent entry.
                if (privacyOptionsRequired) {
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.PrivacyTip,
                        tint = MaterialTheme.colorScheme.primary,
                        title = stringResource(R.string.settings_privacy_options),
                        subtitle = stringResource(R.string.settings_privacy_options_hint),
                        onClick = { activity?.let(viewModel::showPrivacyOptions) },
                    )
                }
            }
        }

        Spacer(Modifier.height(26.dp))
        BrandMark(
            modifier =
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(40.dp),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.settings_footer),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(24.dp))
    }

    if (showLanguagePicker) {
        LanguagePickerDialog(
            selectedTag = languageTag,
            onDismiss = { showLanguagePicker = false },
            onSelect = { tag ->
                showLanguagePicker = false
                if (tag != languageTag) {
                    viewModel.setLanguage(tag)
                    activity?.recreate()
                }
            },
        )
    }
}

@Composable
private fun SettingsSection(
    icon: ImageVector,
    title: String,
    tint: Color,
    content: @Composable () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = tint,
                fontWeight = FontWeight.Bold,
            )
        }
        content()
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            content()
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
        modifier = Modifier.padding(start = 64.dp, end = 14.dp),
    )
}

@Suppress("LongMethod", "LongParameterList") // Icon, copy, value and trailing affordance share one row.
@Composable
private fun SettingsRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String? = null,
    value: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(enabled = onClick != null) { onClick?.invoke() }
                .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (onClick != null) 3 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (value != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = if (onClick != null) tint else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (onClick != null) {
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun ThemePicker(
    selected: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
) {
    Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        themeOptions.forEach { option ->
            ThemeTile(
                option = option,
                selected = option.mode == selected,
                onClick = { onSelect(option.mode) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ThemeTile(
    option: ThemeOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.985f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "themeTileScale",
    )
    val surfaceColor by animateColorAsState(
        targetValue =
            if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            },
        animationSpec = tween(durationMillis = 180),
        label = "themeTileSurface",
    )
    val borderColor by animateColorAsState(
        targetValue =
            if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            } else {
                Color.Transparent
            },
        animationSpec = tween(durationMillis = 180),
        label = "themeTileBorder",
    )
    Column(
        modifier =
            modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(RoundedCornerShape(16.dp))
                .background(surfaceColor)
                .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = option.icon,
            contentDescription = null,
            tint =
                if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            modifier = Modifier.size(21.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(option.label),
            style = MaterialTheme.typography.labelMedium,
            color =
                if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            maxLines = 1,
        )
    }
}

@Suppress("LongMethod") // Title, description and the language list share one dialog.
@Composable
private fun LanguagePickerDialog(
    selectedTag: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f)),
        ) {
            Column(modifier = Modifier.padding(vertical = 18.dp)) {
                Text(
                    text = stringResource(R.string.settings_language_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_language_dialog_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(Modifier.height(14.dp))
                LazyColumn(
                    modifier =
                        Modifier
                            .heightIn(max = 420.dp)
                            .padding(horizontal = 10.dp),
                ) {
                    items(languageOptions, key = { it.tag }) { option ->
                        LanguageRow(
                            option = option,
                            selected = option.tag == selectedTag,
                            onClick = { onSelect(option.tag) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageRow(
    option: LanguageOption,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val background by animateColorAsState(
        targetValue =
            if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            } else {
                Color.Transparent
            },
        animationSpec = tween(durationMillis = 150),
        label = "languageRowBackground",
    )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(background)
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(option.label),
                style = MaterialTheme.typography.bodyLarge,
                color =
                    if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
            if (option.tag == AppLocale.SYSTEM_TAG) {
                Text(
                    text = stringResource(R.string.settings_language_system_value),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
