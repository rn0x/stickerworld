package com.stickerworld.core.common.report

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Everything a user needs to send when something fails, in one plain-text
 * block. The text is deliberately kept in English so it stays readable in a
 * support inbox, whatever the app language is.
 */
data class ErrorReport(
    val occurredAt: Long,
    val appVersion: String,
    val device: String,
    val system: String,
    val locale: String,
    val screen: String,
    val issue: String,
    val detail: String? = null,
    val cause: String? = null,
)

object ErrorReportFormatter {
    /** A full stack trace is long; the first frames identify the failure. */
    const val MAX_CAUSE_LINES = 14

    fun format(
        report: ErrorReport,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val lines = mutableListOf<String>()
        lines += "Sticker World — error log"
        val time = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(Instant.ofEpochMilli(report.occurredAt).atZone(zone))
        lines += "Time: $time"
        lines += "App: ${report.appVersion}"
        lines += "Device: ${report.device}"
        lines += "System: ${report.system}"
        lines += "Locale: ${report.locale}"
        lines += "Screen: ${report.screen}"
        lines += "Issue: ${report.issue}"
        report.detail?.takeIf { it.isNotBlank() }?.let { lines += "Detail: $it" }
        report.cause?.takeIf { it.isNotBlank() }?.let { cause ->
            val frames = cause.lines()
            lines += "Stack:"
            lines += frames.take(MAX_CAUSE_LINES)
            if (frames.size > MAX_CAUSE_LINES) lines += "… ${frames.size - MAX_CAUSE_LINES} more lines"
        }
        return lines.joinToString(separator = "\n")
    }
}
