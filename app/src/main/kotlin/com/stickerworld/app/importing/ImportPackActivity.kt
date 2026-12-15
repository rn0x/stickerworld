package com.stickerworld.app.importing

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stickerworld.app.MainActivity
import com.stickerworld.app.R
import com.stickerworld.core.ads.AdBreakRequests
import com.stickerworld.core.ads.AdPlacement
import com.stickerworld.core.datastore.AppLocale
import com.stickerworld.core.designsystem.component.BrandMark
import com.stickerworld.core.designsystem.theme.StickerWorldTheme
import com.stickerworld.core.model.AppResult
import com.stickerworld.domain.PackTransfer
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

@AndroidEntryPoint
class ImportPackActivity : ComponentActivity() {
    @Inject
    lateinit var packTransfer: PackTransfer

    @Inject
    lateinit var adBreakRequests: AdBreakRequests

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val uri = intent?.data
        setContent {
            StickerWorldTheme {
                ImportPackScreen(
                    uri = uri,
                    transfer = packTransfer,
                    onImported = { adBreakRequests.request(AdPlacement.IMPORT) },
                    onClose = { finish() },
                    onOpenLibrary = {
                        startActivity(Intent(this, MainActivity::class.java))
                        finish()
                    },
                )
            }
        }
    }
}

private sealed interface ImportState {
    data object Working : ImportState

    data class Ready(val name: String, val count: Int) : ImportState

    data object Failed : ImportState
}

@Composable
private fun ImportPackScreen(
    uri: Uri?,
    transfer: PackTransfer,
    onImported: () -> Unit,
    onClose: () -> Unit,
    onOpenLibrary: () -> Unit,
) {
    var state by remember { mutableStateOf<ImportState>(ImportState.Working) }

    LaunchedEffect(uri) {
        state =
            if (uri == null) {
                ImportState.Failed
            } else {
                when (val result = withContext(Dispatchers.IO) { transfer.import(uri.toString()) }) {
                    is AppResult.Success -> {
                        onImported()
                        ImportState.Ready(result.value.name, result.value.stickerCount)
                    }
                    is AppResult.Failure -> ImportState.Failed
                }
            }
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            BrandMark(modifier = Modifier.size(88.dp))
            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.import_pack_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(16.dp))

            when (val current = state) {
                is ImportState.Working -> {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.import_pack_working),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is ImportState.Ready -> {
                    Text(
                        text = stringResource(R.string.import_pack_success, current.name, current.count),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(onClick = onOpenLibrary) {
                        Text(stringResource(R.string.import_pack_open))
                    }
                }
                ImportState.Failed -> {
                    Text(
                        text = stringResource(R.string.import_pack_failed),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(onClick = onClose) {
                        Text(stringResource(R.string.import_pack_close))
                    }
                }
            }
        }
    }
}
