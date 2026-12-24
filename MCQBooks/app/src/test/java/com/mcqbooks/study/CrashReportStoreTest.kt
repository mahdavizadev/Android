package com.mcqbooks.study

import org.junit.Assert.assertTrue
import org.junit.Test

class CrashReportStoreTest {
    @Test fun reportContainsDeviceContextAndFullStackTrace() {
        val cause = IllegalStateException("chapter render failed")
        val error = RuntimeException("Facts chapter tap", cause)
        val report = CrashReportStore.formatReport(
            timestamp = "2026-12-24 18:00:00 +0330",
            threadName = "main",
            appVersion = "1.2 (10)",
            device = "Test device; Android 17 (API 37)",
            error = error,
        )
        assertTrue(report.contains("MCQ Books crash report"))
        assertTrue(report.contains("Facts chapter tap"))
        assertTrue(report.contains("chapter render failed"))
        assertTrue(report.contains("IllegalStateException"))
        assertTrue(report.contains("Thread: main"))
        assertTrue(report.contains("com.mcqbooks.study 1.2 (10)"))
    }
}
