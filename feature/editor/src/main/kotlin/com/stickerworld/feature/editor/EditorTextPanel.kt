package com.stickerworld.feature.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.stickerworld.core.model.StickerFont
import com.stickerworld.core.model.TextDirection
import com.stickerworld.core.model.TextLayer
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
            Icon(
                imageVector = Icons.Outlined.TextFields,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.editor_text_layers),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = {
                    if (layers.size >= TextLayer.MAX_LAYERS) return@TextButton
                    val id = "text-${System.nanoTime()}"
                    onAdd(TextLayer(id = id, text = defaultText, font = defaultFont))
                    onSelect(id)
                },
                enabled = layers.size < TextLayer.MAX_LAYERS,
            ) {
                Icon(imageVector = Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.editor_add_text))
            }
        }
        if (layers.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                layers.forEach { layer ->
                    FilterChip(
                        selected = layer.id == selectedLayerId,
                        onClick = { onSelect(layer.id) },
                        label = {
                            val preview = layer.text.replace('\n', ' ').trim()
                            Text(
                                text =
                                    preview.ifEmpty { stringResource(R.string.editor_text_empty) }
                                        .take(18),
                                maxLines = 1,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Suppress("LongMethod", "CyclomaticComplexMethod") // One editor card for every text property.
@Composable
fun TextLayerEditor(
    layer: TextLayer,
    onUpdate: (TextLayer) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.editor_text_content),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = layer.text,
                onValueChange = { value ->
                    onUpdate(layer.copy(text = value.take(TextLayer.MAX_TEXT_LENGTH)))
                },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.editor_text_placeholder)) },
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            Spacer(Modifier.height(10.dp))

            Text(
                text = stringResource(R.string.editor_text_font),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StickerFont.entries.forEach { font ->
                    FilterChip(
                        selected = layer.font == font,
                        onClick = { onUpdate(layer.copy(font = font)) },
                        label = { Text(stringResource(font.labelRes()), fontFamily = font.composeFamily()) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            Text(
                text = stringResource(R.string.editor_text_direction),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextDirection.entries.forEach { direction ->
                    FilterChip(
                        selected = layer.direction == direction,
                        onClick = { onUpdate(layer.copy(direction = direction)) },
                        label = { Text(stringResource(direction.labelRes())) },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            Text(
                text = stringResource(R.string.editor_text_color),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                textPalette.forEach { color ->
                    val selected = layer.color == color
                    Box(
                        modifier =
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(color))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color =
                                        if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                    shape = CircleShape,
                                )
                                .clickable {
                                    onUpdate(
                                        layer.copy(
                                            color = color,
                                            strokeColor = contrastColor(color),
                                            backgroundColor = contrastBackground(color),
                                        ),
                                    )
                                },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = layer.strokeWidth > 0f,
                    onClick = {
                        val next = if (layer.strokeWidth > 0f) 0f else DEFAULT_STROKE_WIDTH
                        onUpdate(layer.copy(strokeWidth = next, strokeColor = contrastColor(layer.color)))
                    },
                    label = { Text(stringResource(R.string.editor_text_stroke)) },
                )
                FilterChip(
                    selected = layer.shadow,
                    onClick = { onUpdate(layer.copy(shadow = !layer.shadow)) },
                    label = { Text(stringResource(R.string.editor_text_shadow)) },
                )
                FilterChip(
                    selected = layer.background,
                    onClick = {
                        onUpdate(
                            layer.copy(
                                background = !layer.background,
                                backgroundColor = contrastBackground(layer.color),
                            ),
                        )
                    },
                    label = { Text(stringResource(R.string.editor_text_background)) },
                )
            }

            if (layer.strokeWidth > 0f) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.editor_text_stroke_width),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = layer.strokeWidth,
                    onValueChange = { onUpdate(layer.copy(strokeWidth = it.coerceIn(1f, 16f))) },
                    valueRange = 1f..16f,
                )
            }

            Text(
                text = stringResource(R.string.editor_text_size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = layer.size.coerceIn(TextLayer.MIN_SIZE, 120f),
                onValueChange = { onUpdate(layer.copy(size = it)) },
                valueRange = TextLayer.MIN_SIZE..120f,
            )

            Text(
                text = stringResource(R.string.editor_text_rotation),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = layer.rotation.coerceIn(-45f, 45f),
                onValueChange = { onUpdate(layer.copy(rotation = it)) },
                valueRange = -45f..45f,
            )

            Text(
                text = stringResource(R.string.editor_text_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.editor_text_remove),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

private const val DEFAULT_STROKE_WIDTH = 5f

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
