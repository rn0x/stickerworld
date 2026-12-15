package com.stickerworld.feature.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BorderOuter
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Rectangle
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stickerworld.core.model.StickerFont
import com.stickerworld.core.model.TextDirection
import com.stickerworld.core.model.TextLayer
import kotlin.math.roundToInt
import com.stickerworld.core.fonts.R as FontsR

private val textPalette =
    listOf(
        0xFFFFFFFF.toInt(),
        0xFF111111.toInt(),
        0xFFEF4444.toInt(),
        0xFFF97316.toInt(),
        0xFFFACC15.toInt(),
        0xFF22C55E.toInt(),
        0xFF06B6D4.toInt(),
        0xFF3B82F6.toInt(),
        0xFFA855F7.toInt(),
        0xFFEC4899.toInt(),
    )

private const val DEFAULT_STROKE_WIDTH = 5f

@Composable
fun TextLayersBar(
    layers: List<TextLayer>,
    selectedLayerId: String?,
    defaultText: String,
    defaultFont: StickerFont,
    onSelect: (String) -> Unit,
    onAdd: (TextLayer) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PanelHeader(
                icon = Icons.Outlined.TextFields,
                title = stringResource(R.string.editor_text_layers),
                subtitle =
                    stringResource(
                        R.string.editor_text_layers_count,
                        layers.size,
                        TextLayer.MAX_LAYERS,
                    ),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(
                onClick = {
                    if (layers.size >= TextLayer.MAX_LAYERS) return@FilledTonalButton
                    val id = "text-${System.nanoTime()}"
                    onAdd(TextLayer(id = id, text = defaultText, font = defaultFont))
                    onSelect(id)
                },
                enabled = layers.size < TextLayer.MAX_LAYERS,
                shape = RoundedCornerShape(13.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.editor_add_text),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }
        if (layers.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                layers.forEach { layer ->
                    LayerChip(
                        layer = layer,
                        selected = layer.id == selectedLayerId,
                        onClick = { onSelect(layer.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LayerChip(
    layer: TextLayer,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(13.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color =
            if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        border =
            BorderStroke(
                1.dp,
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                },
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(layer.color))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
            Spacer(Modifier.width(6.dp))
            val preview = layer.text.replace('\n', ' ').trim()
            Text(
                text =
                    preview.ifEmpty { stringResource(R.string.editor_text_empty) }
                        .take(18),
                style = MaterialTheme.typography.labelMedium,
                color =
                    if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun TextEmptyHint(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.TextFields,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.editor_text_no_layers_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Suppress("LongMethod", "CyclomaticComplexMethod") // One card for every text property.
@Composable
fun TextLayerEditor(
    layer: TextLayer,
    onUpdate: (TextLayer) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            SectionLabel(stringResource(R.string.editor_text_content))
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = layer.text,
                onValueChange = { value ->
                    onUpdate(layer.copy(text = value.take(TextLayer.MAX_TEXT_LENGTH)))
                },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.editor_text_placeholder)) },
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                colors =
                    OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    ),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            Spacer(Modifier.height(12.dp))
            SectionLabel(stringResource(R.string.editor_text_font))
            Spacer(Modifier.height(6.dp))
            FontPicker(
                selected = layer.font,
                onSelect = { onUpdate(layer.copy(font = it)) },
            )

            Spacer(Modifier.height(12.dp))
            SectionLabel(stringResource(R.string.editor_text_direction))
            Spacer(Modifier.height(6.dp))
            DirectionPicker(
                selected = layer.direction,
                onSelect = { onUpdate(layer.copy(direction = it)) },
            )

            Spacer(Modifier.height(12.dp))
            SectionLabel(stringResource(R.string.editor_text_color))
            Spacer(Modifier.height(8.dp))
            ColorSwatchPalette(
                selectedColor = layer.color,
                onSelect = { color ->
                    onUpdate(
                        layer.copy(
                            color = color,
                            strokeColor = contrastColor(color),
                            backgroundColor = contrastBackground(color),
                        ),
                    )
                },
            )

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StyleTogglePill(
                    selected = layer.strokeWidth > 0f,
                    onClick = {
                        val next = if (layer.strokeWidth > 0f) 0f else DEFAULT_STROKE_WIDTH
                        onUpdate(layer.copy(strokeWidth = next, strokeColor = contrastColor(layer.color)))
                    },
                    icon = Icons.Outlined.BorderOuter,
                    label = stringResource(R.string.editor_text_stroke),
                )
                StyleTogglePill(
                    selected = layer.shadow,
                    onClick = { onUpdate(layer.copy(shadow = !layer.shadow)) },
                    icon = Icons.Outlined.Layers,
                    label = stringResource(R.string.editor_text_shadow),
                )
                StyleTogglePill(
                    selected = layer.background,
                    onClick = {
                        onUpdate(
                            layer.copy(
                                background = !layer.background,
                                backgroundColor = contrastBackground(layer.color),
                            ),
                        )
                    },
                    icon = Icons.Outlined.Rectangle,
                    label = stringResource(R.string.editor_text_background),
                )
            }

            if (layer.strokeWidth > 0f) {
                Spacer(Modifier.height(6.dp))
                LabeledSlider(
                    label = stringResource(R.string.editor_text_stroke_width),
                    valueText =
                        stringResource(
                            R.string.editor_text_px_value,
                            layer.strokeWidth.roundToInt(),
                        ),
                    value = layer.strokeWidth,
                    onValueChange = { onUpdate(layer.copy(strokeWidth = it.coerceIn(1f, 16f))) },
                    valueRange = 1f..16f,
                )
            }

            LabeledSlider(
                label = stringResource(R.string.editor_text_size),
                valueText = stringResource(R.string.editor_text_px_value, layer.size.roundToInt()),
                value = layer.size,
                onValueChange = { onUpdate(layer.copy(size = it.coerceIn(TextLayer.MIN_SIZE, TextLayer.MAX_SIZE))) },
                valueRange = TextLayer.MIN_SIZE..TextLayer.MAX_SIZE,
            )

            LabeledSlider(
                label = stringResource(R.string.editor_text_rotation),
                valueText = stringResource(R.string.editor_text_rotation_value, layer.rotation.roundToInt()),
                value = layer.rotation,
                onValueChange = { onUpdate(layer.copy(rotation = CanvasGestures.normalizeRotation(it))) },
                valueRange = -180f..180f,
            )

            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.editor_text_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onDelete,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.editor_text_remove))
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun FontPicker(
    selected: StickerFont,
    onSelect: (StickerFont) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StickerFont.entries.forEach { font ->
            val isSelected = font == selected
            Surface(
                onClick = { onSelect(font) },
                shape = RoundedCornerShape(14.dp),
                color =
                    if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                border =
                    BorderStroke(
                        if (isSelected) 1.5.dp else 1.dp,
                        if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        },
                    ),
            ) {
                Text(
                    text = stringResource(font.labelRes()),
                    fontFamily = font.composeFamily(),
                    style = MaterialTheme.typography.titleSmall,
                    color =
                        if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun DirectionPicker(
    selected: TextDirection,
    onSelect: (TextDirection) -> Unit,
) {
    val labels =
        TextDirection.entries.associateWith { direction ->
            stringResource(direction.labelRes())
        }
    PillSegmentedControl(
        options = TextDirection.entries.map { it to labels.getValue(it) },
        selected = selected,
        onSelect = onSelect,
    )
}

@Composable
private fun ColorSwatchPalette(
    selectedColor: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        textPalette.forEach { color ->
            val isSelected = selectedColor == color
            Box(
                modifier =
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(color))
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color =
                                if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            shape = CircleShape,
                        ).clickable { onSelect(color) },
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = Color(contrastColor(color)),
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

@StringRes
private fun StickerFont.labelRes(): Int =
    when (this) {
        StickerFont.ARABIC_PLEX -> R.string.font_plex_arabic
        StickerFont.ARABIC_TAJAWAL -> R.string.font_tajawal
        StickerFont.ARABIC_AMIRI -> R.string.font_amiri
        StickerFont.ARABIC_DISPLAY -> R.string.font_lalezar
        StickerFont.LATIN_INTER -> R.string.font_inter
        StickerFont.LATIN_POPPINS -> R.string.font_poppins
        StickerFont.LATIN_BEBAS -> R.string.font_bebas
        StickerFont.LATIN_SCRIPT -> R.string.font_lobster
    }

@StringRes
private fun TextDirection.labelRes(): Int =
    when (this) {
        TextDirection.AUTO -> R.string.editor_direction_auto
        TextDirection.RTL -> R.string.editor_direction_rtl
        TextDirection.LTR -> R.string.editor_direction_ltr
    }

private fun StickerFont.composeFamily(): FontFamily =
    when (this) {
        StickerFont.ARABIC_PLEX -> FontFamily(Font(FontsR.font.ibm_plex_sans_arabic_bold))
        StickerFont.ARABIC_TAJAWAL -> FontFamily(Font(FontsR.font.tajawal_bold))
        StickerFont.ARABIC_AMIRI -> FontFamily(Font(FontsR.font.amiri_bold))
        StickerFont.ARABIC_DISPLAY -> FontFamily(Font(FontsR.font.lalezar_regular))
        StickerFont.LATIN_INTER -> FontFamily(Font(FontsR.font.inter_bold))
        StickerFont.LATIN_POPPINS -> FontFamily(Font(FontsR.font.poppins_bold))
        StickerFont.LATIN_BEBAS -> FontFamily(Font(FontsR.font.bebas_neue_regular))
        StickerFont.LATIN_SCRIPT -> FontFamily(Font(FontsR.font.lobster_regular))
    }

private fun luminance(color: Int): Float {
    val r = ((color shr 16) and 0xFF) / 255f
    val g = ((color shr 8) and 0xFF) / 255f
    val b = (color and 0xFF) / 255f
    return 0.299f * r + 0.587f * g + 0.114f * b
}

private fun contrastColor(fillColor: Int): Int =
    if (luminance(fillColor) > 0.55f) 0xFF111111.toInt() else 0xFFFFFFFF.toInt()

private fun contrastBackground(fillColor: Int): Int =
    if (luminance(fillColor) > 0.55f) 0xCCFFFFFF.toInt() else 0xB3000000.toInt()
