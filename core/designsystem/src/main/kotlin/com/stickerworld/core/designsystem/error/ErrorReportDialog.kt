package com.stickerworld.core.designsystem.error

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stickerworld.core.designsystem.R

/**
 * Shows the technical log behind a failure with two one-tap exits: copy it, or
 * hand it to the mail app already written.
 */
@Composable
fun ErrorReportDialog(
    title: String,
    log: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        icon = {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = { Text(text = title) },
        text = { ReportBody(log = log) },
        confirmButton = {
            Button(
                onClick = { sendByEmail(context, title, log) },
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.MailOutline,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.error_report_email),
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { copyLog(context, log) }) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.error_report_copy),
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.error_report_close))
                }
            }
        },
    )
}

@Composable
private fun ReportBody(log: String) {
    Column {
        Text(
            text = stringResource(R.string.error_report_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            modifier =
                Modifier
                    .padding(top = 10.dp)
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 200.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        RoundedCornerShape(12.dp),
                    ).verticalScroll(rememberScrollState())
                    .padding(10.dp),
        ) {
            SelectionContainer {
                Text(
                    text = log,
                    style =
                        TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            // Logs are English on every locale; keep them LTR.
                            textDirection = TextDirection.Ltr,
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun copyLog(
    context: Context,
    log: String,
) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    if (clipboard == null) {
        toast(context, R.string.error_report_copy_failed)
        return
    }
    clipboard.setPrimaryClip(
        ClipData.newPlainText(context.getString(R.string.error_report_clip_label), log),
    )
    toast(context, R.string.error_report_copied)
}

private fun sendByEmail(
    context: Context,
    title: String,
    log: String,
) {
    val address = context.getString(R.string.support_email)
    val subject = context.getString(R.string.error_report_email_subject)
    val body = "$title\n\n$log"
    val mail =
        Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:$address")
            putExtra(Intent.EXTRA_EMAIL, arrayOf(address))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
    if (canHandle(context, mail)) {
        context.startActivity(mail)
        return
    }

    // No mail app at all: offer any sharing target so the report still escapes.
    val share =
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, "$body\n\n$address")
        }
    if (canHandle(context, share)) {
        context.startActivity(Intent.createChooser(share, context.getString(R.string.error_report_email)))
        return
    }
    toast(context, R.string.error_report_no_email)
}

private fun canHandle(
    context: Context,
    intent: Intent,
): Boolean = context.packageManager.queryIntentActivities(intent, 0).isNotEmpty()

private fun toast(
    context: Context,
    @StringRes message: Int,
) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
