package com.stickerworld.core.common.report

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class ErrorReportTest {
    private val zone = ZoneId.of("Asia/Riyadh")

    private fun report(
        detail: String? = null,
        cause: String? = null,
    ) = ErrorReport(
        occurredAt = 1_797_170_465_000,
        appVersion = "1.0.0 (12)",
        device = "Xiaomi 2311DRK48G",
        system = "Android 15 (SDK 35)",
        locale = "ar",
        screen = "editor",
        issue = "editor_message_save_failed",
        detail = detail,
        cause = cause,
    )

    @Test
    fun `starts with the header and the user's device context`() {
        val text = ErrorReportFormatter.format(report(), zone)
        val lines = text.lines()
        assertEquals("Sticker World — error log", lines[0])
        assertEquals("App: 1.0.0 (12)", lines[2])
        assertEquals("Device: Xiaomi 2311DRK48G", lines[3])
        assertEquals("System: Android 15 (SDK 35)", lines[4])
        assertEquals("Locale: ar", lines[5])
        assertEquals("Screen: editor", lines[6])
        assertEquals("Issue: editor_message_save_failed", lines[7])
    }

    @Test
    fun `formats the timestamp in the requested zone`() {
        val text = ErrorReportFormatter.format(report(), zone)
        assertTrue(text.lines()[1], text.lines()[1].startsWith("Time: 2026-12-13T17:01:05+03:00"))
    }

    @Test
    fun `adds the detail line only when present`() {
        assertTrue("Detail:" !in ErrorReportFormatter.format(report(), zone))
        val text = ErrorReportFormatter.format(report(detail = "Storage(ENOENT)"), zone)
        assertTrue(text.contains("Detail: Storage(ENOENT)"))
    }

    @Test
    fun `truncates a long stack trace`() {
        val cause = (1..40).joinToString("\n") { "line $it" }
        val lines = ErrorReportFormatter.format(report(cause = cause), zone).lines()
        val stack = lines.dropWhile { it != "Stack:" }.drop(1)
        assertEquals(ErrorReportFormatter.MAX_CAUSE_LINES + 1, stack.size)
        assertTrue(stack.last().startsWith("… "))
    }

    @Test
    fun `keeps a short stack trace intact`() {
        val text = ErrorReportFormatter.format(report(cause = "boom\nat a\nat b"), zone)
        assertTrue(text.endsWith("Stack:\nboom\nat a\nat b"))
    }
}
