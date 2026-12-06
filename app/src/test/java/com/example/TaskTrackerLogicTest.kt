package com.example

import com.example.data.remote.GoogleDriveSheetsApi
import com.example.data.remote.GoogleOAuthManager
import com.example.model.NovaLanguage
import com.example.model.TaskDateUtils
import com.example.model.TaskItem
import com.example.model.TimelineBucket
import com.example.util.NovaEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskTrackerLogicTest {

    @Test
    fun oauthRedirectMatchesBothSingleSlashAndDoubleSlashSchemes() {
        // RFC 8252 single-slash: com.aistudio.tasktracker.nvpdtx:/oauth2redirect?code=abc
        assertTrue(
            GoogleOAuthManager.isOAuthRedirect(
                scheme = "com.aistudio.tasktracker.nvpdtx",
                host = null,
                path = "/oauth2redirect"
            )
        )
        // Double-slash: com.aistudio.tasktracker.nvpdtx://oauth2redirect?code=abc
        assertTrue(
            GoogleOAuthManager.isOAuthRedirect(
                scheme = "com.aistudio.tasktracker.nvpdtx",
                host = "oauth2redirect",
                path = ""
            )
        )
        // Wrong scheme or path must be rejected
        assertFalse(
            GoogleOAuthManager.isOAuthRedirect(
                scheme = "https",
                host = "oauth2redirect",
                path = "/oauth2redirect"
            )
        )
        assertFalse(
            GoogleOAuthManager.isOAuthRedirect(
                scheme = "com.aistudio.tasktracker.nvpdtx",
                host = "other",
                path = "/other"
            )
        )
    }

    @Test
    fun spreadsheetIdExtractionHandlesUrlsAndRawIds() {
        val sampleId = "1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms"
        assertEquals(
            sampleId,
            GoogleDriveSheetsApi.extractSpreadsheetIdFromInput(
                "https://docs.google.com/spreadsheets/d/$sampleId/edit#gid=0"
            )
        )
        assertEquals(
            sampleId,
            GoogleDriveSheetsApi.extractSpreadsheetIdFromInput("  $sampleId  ")
        )
        assertNull(GoogleDriveSheetsApi.extractSpreadsheetIdFromInput("not-a-valid-id"))
    }

    @Test
    fun timelineBucketsClassifyTasksAccurately() {
        val today = "2026-08-10"
        val overdueTask = TaskItem(id = "1", status = "In Progress", followUp = "2026-08-09")
        val todayTask = TaskItem(id = "2", status = "Planned", followUp = "2026-08-10")
        val nextWeekTask = TaskItem(id = "3", status = "Planned", followUp = "2026-08-17")
        val laterTask = TaskItem(id = "4", status = "Blocked", followUp = "2026-08-25")
        val unscheduledTask = TaskItem(id = "5", status = "Planned", followUp = "")
        val doneTask = TaskItem(id = "6", status = "Done", followUp = "2026-08-01")

        assertEquals(TimelineBucket.OVERDUE, TaskDateUtils.timelineBucketFor(overdueTask, today))
        assertEquals(TimelineBucket.TODAY, TaskDateUtils.timelineBucketFor(todayTask, today))
        assertEquals(TimelineBucket.NEXT_7_DAYS, TaskDateUtils.timelineBucketFor(nextWeekTask, today))
        assertEquals(TimelineBucket.LATER, TaskDateUtils.timelineBucketFor(laterTask, today))
        assertEquals(TimelineBucket.UNSCHEDULED, TaskDateUtils.timelineBucketFor(unscheduledTask, today))
        assertNull(TaskDateUtils.timelineBucketFor(doneTask, today))
    }

    @Test
    fun mergeTasksPreservesUniqueRemoteAndLocalAndPrefersLocalEdits() {
        val remote = listOf(
            TaskItem(
                id = "r1",
                date = "2026-08-10",
                status = "Planned",
                customer = "Acme",
                project = "Alpha",
                ic = "IC1",
                description = "Shared task"
            ),
            TaskItem(
                id = "r2",
                date = "2026-08-10",
                status = "In Progress",
                customer = "Beta",
                project = "RemoteOnly",
                ic = "IC2",
                description = "Added on web"
            )
        )
        val local = listOf(
            TaskItem(
                id = "l1",
                date = "2026-08-10",
                status = "Done",
                customer = "Acme",
                project = "Alpha",
                ic = "IC1",
                description = "Shared task"
            ),
            TaskItem(
                id = "l2",
                date = "2026-08-11",
                status = "Planned",
                customer = "Gamma",
                project = "LocalOnly",
                ic = "IC3",
                description = "Added on Android"
            )
        )

        val merged = TaskDateUtils.mergeTasks(remote, local)
        assertEquals(3, merged.size)
        val shared = merged.first { it.description == "Shared task" }
        assertEquals("Done", shared.status)
        assertTrue(merged.any { it.description == "Added on web" })
        assertTrue(merged.any { it.description == "Added on Android" })
    }

    @Test
    fun novaEngineStatsFindAndTransformsWork() {
        val sample = "hello world\nhello android"
        val stats = NovaEngine.computeStats(sample)
        assertEquals(4, stats.words)
        assertEquals(2, stats.lines)

        val matches = NovaEngine.findMatches(sample, "hello", matchCase = false, wholeWord = true, useRegex = false)
        assertEquals(2, matches.size)
        assertEquals(0, matches[0].start)
        assertEquals(5, matches[0].end)

        assertEquals("Hello World", NovaEngine.titleCase("hello world"))
        assertEquals("// test", NovaEngine.toggleLineComment("test", NovaLanguage.JAVA))
        assertEquals("test", NovaEngine.toggleLineComment("// test", NovaLanguage.JAVA))
    }
}
