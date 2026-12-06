package com.example

import com.example.data.remote.GoogleDriveSheetsApi
import com.example.data.remote.GoogleOAuthManager
import com.example.model.CalendarDateFilter
import com.example.model.CalendarItemKind
import com.example.model.CalendarMode
import com.example.model.FilterPreset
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
    fun calendarEntriesMapPlanFollowUpAndBothCorrectly() {
        val today = "2026-12-08"
        val tBoth = TaskItem(id = "t1", date = "2026-12-08", followUp = "2026-12-08", status = "Planned", project = "Same Day")
        val tSplit = TaskItem(id = "t2", date = "2026-12-07", followUp = "2026-12-09", status = "In Progress", project = "Split Dates")
        val tOverdue = TaskItem(id = "t3", date = "2026-12-05", followUp = "2026-12-06", status = "Blocked", priority = "High", project = "Late FollowUp")
        val tDone = TaskItem(id = "t4", date = "2026-12-08", followUp = "", status = "Done", project = "Finished")

        val allMap = TaskDateUtils.calendarEntriesByDate(listOf(tBoth, tSplit, tOverdue, tDone), CalendarDateFilter.ALL, today)

        // 2026-12-08 should contain tBoth (BOTH) before tDone (PLAN, done=true)
        val dec8 = allMap["2026-12-08"]!!
        assertEquals(2, dec8.size)
        assertEquals(CalendarItemKind.BOTH, dec8[0].kind)
        assertEquals("t1", dec8[0].task.id)
        assertEquals(CalendarItemKind.PLAN, dec8[1].kind)
        assertTrue(dec8[1].done)

        // Split task appears as PLAN on 12-07 and FOLLOWUP on 12-09
        assertEquals(CalendarItemKind.PLAN, allMap["2026-12-07"]!!.single().kind)
        assertEquals(CalendarItemKind.FOLLOWUP, allMap["2026-12-09"]!!.single().kind)

        // Overdue follow-up is flagged overdue=true on 12-06
        val dec6 = allMap["2026-12-06"]!!.single()
        assertEquals(CalendarItemKind.FOLLOWUP, dec6.kind)
        assertTrue(dec6.overdue)

        // FOLLOWUPS filter excludes tasks without followUp
        val followOnly = TaskDateUtils.calendarEntriesByDate(listOf(tBoth, tSplit, tOverdue, tDone), CalendarDateFilter.FOLLOWUPS, today)
        assertEquals(1, followOnly["2026-12-08"]!!.size)
        assertEquals("t1", followOnly["2026-12-08"]!![0].task.id)
    }

    @Test
    fun calendarGridAndPeriodShiftingMatchMondayFirstWeeks() {
        val cells = TaskDateUtils.monthGridCells("2026-12-08", "2026-12-08")
        assertTrue(cells.size == 35 || cells.size == 42)
        // First cell must be a Monday
        assertEquals("Mon", TaskDateUtils.formatShortDayOfWeek(cells.first().iso))
        assertTrue(cells.any { it.iso == "2026-12-08" && it.isToday && it.inCurrentMonth })

        val week = TaskDateUtils.weekDates("2026-12-08", "2026-12-08")
        assertEquals(7, week.size)
        assertEquals("2026-12-07", week.first().iso)
        assertEquals("2026-12-13", week.last().iso)

        assertEquals("2026-12-09", TaskDateUtils.shiftCalendarAnchor("2026-12-08", CalendarMode.DAY, 1))
        assertEquals("2026-12-15", TaskDateUtils.shiftCalendarAnchor("2026-12-08", CalendarMode.WEEK, 1))
        assertEquals("2027-01-08", TaskDateUtils.shiftCalendarAnchor("2026-12-08", CalendarMode.MONTH, 1))
        assertEquals("December 2026", TaskDateUtils.formatCalendarHeading("2026-12-08", CalendarMode.MONTH))
        assertEquals("Dec 7 – 13, 2026", TaskDateUtils.formatCalendarHeading("2026-12-08", CalendarMode.WEEK))
    }

    @Test
    fun blockedStatusAndBuiltInPresetsWork() {
        assertTrue(TaskDateUtils.isBlockedStatus("Blocked"))
        assertTrue(TaskDateUtils.isBlockedStatus("Waiting on vendor"))
        assertTrue(TaskDateUtils.isBlockedStatus("Stuck in QA"))
        assertFalse(TaskDateUtils.isBlockedStatus("In Progress"))
        assertFalse(TaskDateUtils.isBlockedStatus("Done"))

        assertEquals(5, FilterPreset.BUILT_IN_PRESETS.size)
        assertTrue(FilterPreset.BUILT_IN_PRESETS.all { it.builtIn })
        assertTrue(FilterPreset.BUILT_IN_PRESETS.any { it.id == FilterPreset.ID_OPEN && it.openOnly })
        assertTrue(FilterPreset.BUILT_IN_PRESETS.any { it.id == FilterPreset.ID_OVERDUE && it.overdueOnly })
    }

    @Test
    fun csvCellEscapingNeutralizesFormulaInjection() {
        assertEquals("'=SUM(A1:A5)", TaskDateUtils.escapeCsvCell("=SUM(A1:A5)"))
        assertEquals("'+cmd|' /C calc", TaskDateUtils.escapeCsvCell("+cmd|' /C calc"))
        assertEquals("'-1+1", TaskDateUtils.escapeCsvCell("-1+1"))
        assertEquals("'@HYPERLINK", TaskDateUtils.escapeCsvCell("@HYPERLINK"))
        assertEquals("\"'=A1,B1\"", TaskDateUtils.escapeCsvCell("=A1,B1"))
        assertEquals("\"Hello, \"\"World\"\"\"", TaskDateUtils.escapeCsvCell("Hello, \"World\""))
        assertEquals("Normal text", TaskDateUtils.escapeCsvCell("Normal text"))
    }

    @Test
    fun threeWayConflictSummaryAndMergePreserveLocalAndRemoteAdditions() {
        val base = listOf(
            listOf("2026-12-01", "Planned", "Acme", "Alpha", "IC1", "Original", "", "Medium", ""),
            listOf("2026-12-02", "Planned", "Beta", "OldTask", "IC2", "Will be removed remotely", "", "Low", "")
        )
        val remote = listOf(
            listOf("2026-12-01", "Planned", "Acme", "Alpha", "IC1", "Original", "", "Medium", ""),
            listOf("2026-12-03", "In Progress", "Gamma", "RemoteNew", "IC3", "Added in web", "", "High", "2026-12-10")
        )
        val local = listOf(
            listOf("2026-12-01", "Done", "Acme", "Alpha", "IC1", "Original", "", "Medium", ""),
            listOf("2026-12-04", "Planned", "Delta", "LocalNew", "IC4", "Added on Android", "", "High", "2026-12-12")
        )

        val summary = TaskDateUtils.computeConflictSummary(base, remote, local)
        assertEquals(1, summary.addedRemote.size)
        assertEquals("RemoteNew", summary.addedRemote[0][3])
        assertEquals(1, summary.removedRemote.size)
        assertEquals("OldTask", summary.removedRemote[0][3])
        assertEquals(2, summary.modifiedLocal.size)

        val merged = TaskDateUtils.mergeRowsThreeWay(base, remote, local)
        assertEquals(3, merged.size)
        assertTrue(merged.any { it[3] == "Alpha" && it[1] == "Done" })
        assertTrue(merged.any { it[3] == "LocalNew" })
        assertTrue(merged.any { it[3] == "RemoteNew" })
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
