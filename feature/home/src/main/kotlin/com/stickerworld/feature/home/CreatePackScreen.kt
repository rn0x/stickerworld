package com.stickerworld.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stickerworld.core.designsystem.component.BrandGradientButton
import com.stickerworld.core.designsystem.theme.GradientEnd
import com.stickerworld.core.designsystem.theme.GradientStart
import com.stickerworld.domain.PackText

private val StaticStart = Color(0xFF2563EB)
private val StaticEnd = Color(0xFF38BDF8)

@Suppress("LongMethod") // Hero, form, steps and validation live on one screen.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePackScreen(
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CreatePackViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.createdPackId) {
        state.createdPackId?.let { packId ->
            viewModel.consumeCreatedPack()
            onCreated(packId)
        }
    }

    val animated = state.animated
    val start = if (animated) GradientStart else StaticStart
    val end = if (animated) GradientEnd else StaticEnd
    val typeTitle =
        stringResource(
            if (animated) R.string.home_animated_pack_title else R.string.home_static_pack_title,
        )

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (animated) {
                                R.string.create_pack_title_animated
                            } else {
                                R.string.create_pack_title_static
                            },
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.create_pack_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 20.dp),
        ) {
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
            ) {
                Spacer(Modifier.height(6.dp))
                TypeHero(
                    animated = animated,
                    start = start,
                    end = end,
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.create_pack_locked, typeTitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onBack) {
                        Text(
                            text = stringResource(R.string.create_pack_change_type),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.create_pack_form_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(10.dp))
                TextField(
                    value = state.name,
                    onValueChange = viewModel::updateName,
                    label = { Text(stringResource(R.string.create_pack_name)) },
                    placeholder = { Text(stringResource(R.string.create_pack_name_hint)) },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Badge,
                            contentDescription = null,
                        )
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors(),
                )
                Spacer(Modifier.height(12.dp))
                TextField(
                    value = state.author,
                    onValueChange = viewModel::updateAuthor,
                    label = { Text(stringResource(R.string.create_pack_author)) },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Person,
                            contentDescription = null,
                        )
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.create_pack_text_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (state.error != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text =
                            stringResource(
                                if (state.error == CreatePackError.InvalidText) {
                                    R.string.create_pack_invalid
                                } else {
                                    R.string.create_pack_failed
                                },
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Spacer(Modifier.height(18.dp))
                StepsCard(
                    start = start,
                    animated = animated,
                )
                Spacer(Modifier.height(20.dp))
            }

            BrandGradientButton(
                text =
                    if (state.busy) {
                        stringResource(R.string.create_pack_creating)
                    } else {
                        stringResource(R.string.create_pack_button)
                    },
                onClick = viewModel::create,
                enabled =
                    !state.busy &&
                        PackText.isValidName(state.name) &&
                        PackText.isValidAuthor(state.author),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp, top = 8.dp),
            )
        }
    }
}

@Suppress("LongMethod") // Decorative layers, icon, copy and example chips in one card.
@Composable
private fun TypeHero(
    animated: Boolean,
    start: Color,
    end: Color,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(30.dp))
                .background(Brush.linearGradient(listOf(start, end)))
                .padding(20.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 40.dp, y = (-40).dp)
                    .size(150.dp)
                    .background(Color.White.copy(alpha = 0.13f), CircleShape),
        )
        Box(
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = (-32).dp, y = 48.dp)
                    .size(110.dp)
                    .background(Color.White.copy(alpha = 0.1f), CircleShape),
        )

        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier =
                        Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(19.dp))
                            .background(Color.White.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (animated) Icons.Outlined.Animation else Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(31.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        text =
                            stringResource(
                                if (animated) {
                                    R.string.home_badge_animated
                                } else {
                                    R.string.home_badge_static
                                },
                            ),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                    Text(
                        text =
                            stringResource(
                                if (animated) {
                                    R.string.home_animated_pack_title
                                } else {
                                    R.string.home_static_pack_title
                                },
                            ),
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text =
                    stringResource(
                        if (animated) {
                            R.string.create_pack_animated_desc
                        } else {
                            R.string.create_pack_static_desc
                        },
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.92f),
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (animated) {
                    ExampleChip(stringResource(R.string.create_pack_example_video))
                    ExampleChip(stringResource(R.string.create_pack_example_gif))
                    ExampleChip(stringResource(R.string.create_pack_example_sound))
                } else {
                    ExampleChip(stringResource(R.string.create_pack_example_photos))
                    ExampleChip(stringResource(R.string.create_pack_example_png))
                    ExampleChip(stringResource(R.string.create_pack_example_jpeg))
                }
            }
        }
    }
}

@Composable
private fun ExampleChip(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.18f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun StepsCard(
    start: Color,
    animated: Boolean,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(16.dp),
    ) {
        Text(
            text = stringResource(R.string.create_pack_steps_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        Step(
            number = "1",
            text = stringResource(R.string.create_pack_step_1),
            start = start,
        )
        Step(
            number = "2",
            text =
                stringResource(
                    if (animated) {
                        R.string.create_pack_step_2_animated
                    } else {
                        R.string.create_pack_step_2_static
                    },
                ),
            start = start,
        )
        Step(
            number = "3",
            text = stringResource(R.string.create_pack_step_3),
            start = start,
        )
    }
}

@Composable
private fun Step(
    number: String,
    text: String,
    start: Color,
) {
    Row(
        modifier = Modifier.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(start.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelSmall,
                color = start,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun fieldColors() =
    TextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
    )
