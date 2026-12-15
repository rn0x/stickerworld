package com.stickerworld.core.designsystem.error

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.LocaleList
import com.stickerworld.core.common.report.ErrorReport
import com.stickerworld.core.common.report.ErrorReportFormatter

/**
 * Gathers the device and app context around a failure so a user can send one
 * self-contained report instead of describing what happened.
 */
fun collectErrorReport(
    context: Context,
    screen: String,
    issue: String,
    detail: String? = null,
    cause: Throwable? = null,
): String =
    ErrorReportFormatter.format(
        ErrorReport(
            occurredAt = System.currentTimeMillis(),
            appVersion = appVersion(context),
            device = deviceName(),
            system = "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
            locale = LocaleList.getDefault().toLanguageTags(),
            screen = screen,
            issue = issue,
            detail = detail,
            cause = cause?.stackTraceToString(),
        ),
    )

@Suppress("DEPRECATION") // The old versionCode call is the only option below API 28.
private fun appVersion(context: Context): String =
    runCatching {
        val info =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
        val code =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                info.versionCode.toLong()
            }
        "${info.versionName} ($code)"
    }.getOrDefault("unknown")

private fun deviceName(): String =
    listOf(Build.MANUFACTURER.orEmpty(), Build.MODEL.orEmpty())
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .replaceFirstChar { it.uppercase() }
