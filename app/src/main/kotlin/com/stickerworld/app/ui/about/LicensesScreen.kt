package com.stickerworld.app.ui.about

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.stickerworld.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface LicenseState {
    data object Loading : LicenseState

    data class Ready(val text: String) : LicenseState

    data object Failed : LicenseState
}

private val licenseAssets =
    listOf(
        "Inter" to "licenses/OFL-Inter.txt",
        "IBM Plex Sans Arabic" to "licenses/OFL-IBM-Plex.txt",
        "Tajawal" to "licenses/OFL-Tajawal.txt",
        "Amiri" to "licenses/OFL-Amiri.txt",
        "Lalezar" to "licenses/OFL-Lalezar.txt",
        "Poppins" to "licenses/OFL-Poppins.txt",
        "Bebas Neue" to "licenses/OFL-BebasNeue.txt",
        "Lobster" to "licenses/OFL-Lobster.txt",
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by produceState<LicenseState>(initialValue = LicenseState.Loading) {
        val text = withContext(Dispatchers.IO) { readLicenses(context) }
        value = if (text == null) LicenseState.Failed else LicenseState.Ready(text)
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.licenses_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            contentAlignment = Alignment.Center,
        ) {
            when (val current = state) {
                is LicenseState.Loading -> CircularProgressIndicator()
                is LicenseState.Failed ->
                    Text(
                        text = stringResource(R.string.licenses_error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                is LicenseState.Ready ->
                    SelectionContainer {
                        Text(
                            text = current.text,
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(20.dp),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
            }
        }
    }
}

private fun readLicenses(context: Context): String? =
    runCatching {
        licenseAssets.joinToString(separator = "\n\n${"=".repeat(64)}\n\n") { (family, asset) ->
            val body = context.assets.open(asset).bufferedReader().use { it.readText() }
            "$family\n\n$body"
        }
    }.getOrNull()
