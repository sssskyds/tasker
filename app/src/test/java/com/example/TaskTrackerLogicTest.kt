package com.example

import com.example.data.remote.GoogleDriveSheetsApi
import com.example.data.remote.GoogleOAuthManager
import com.example.model.NovaLanguage
import com.example.model.TaskDateUtils
import com.example.model.TaskItem
import com.example.model.TaskMerge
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
    fun clientIdSanitizationAndValidationHandleWhitespaceAndBadFormats() {
        val rawWithSpaces = "  123456789012-abcDEF\n.apps.googleusercontent.com  "
        assertEquals(
            "123456789012-abcDEF.apps.googleusercontent.com",
            GoogleOAuthManager.sanitizeClientId(rawWithSpaces)
        )
        assertTrue(GoogleOAuthManager.isValidGoogleClientId(rawWithSpaces))
        assertFalse(GoogleOAuthManager.isValidGoogleClientId(""))
        assertFalse(GoogleOAuthManager.isValidGoogleClientId(".apps.googleusercontent.com"))
        assertFalse(GoogleOAuthManager.isValidGoogleClientId("not-a-google-client-id"))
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

        val merged = TaskMerge.merge(emptyList(), remote, local)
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

    @Test
    fun calendarPlannerIndexesPlansFollowupsAndOverdueAccurately() {
        val today = "2026-12-07"
        val sameDayTask = TaskItem(
            id = "t1",
            date = "2026-12-07",
            followUp = "2026-12-07",
            status = "Planned",
            priority = "High",
            project = "Pump validation"
        )
        val splitTask = TaskItem(
            id = "t2",
            date = "2026-12-07",
            followUp = "2026-12-10",
            status = "In Progress",
            priority = "Medium",
            project = "Driver bring-up"
        )
        val overdueTask = TaskItem(
            id = "t3",
            date = "2026-12-01",
            followUp = "2026-12-04",
            status = "Planned",
            priority = "High",
            project = "Legacy review"
        )
        val doneOverdue = TaskItem(
            id = "t4",
            date = "2026-12-01",
            followUp = "2026-12-02",
            status = "Done",
            priority = "Low",
            project = "Finished item"
        )

        val allTasks = listOf(sameDayTask, splitTask, overdueTask, doneOverdue)

        // ALL filter merges same-day plan+followup into BOTH, splits distinct dates into PLAN + FOLLOWUP
        val allIndex = com.example.model.CalendarPlannerUtils.buildDateIndex(
            allTasks,
            com.example.model.CalendarDateFilter.ALL,
            today
        )
        val dec7All = allIndex["2026-12-07"].orEmpty()
        assertEquals(2, dec7All.size)
        assertEquals(com.example.model.CalendarEntryKind.BOTH, dec7All.first { it.task.id == "t1" }.kind)
        assertEquals(com.example.model.CalendarEntryKind.PLAN, dec7All.first { it.task.id == "t2" }.kind)
        assertEquals(1, allIndex["2026-12-10"]?.size)
        assertEquals(com.example.model.CalendarEntryKind.FOLLOWUP, allIndex["2026-12-10"]?.first()?.kind)

        // PLANS filter excludes follow-up-only entries
        val plansIndex = com.example.model.CalendarPlannerUtils.buildDateIndex(
            allTasks,
            com.example.model.CalendarDateFilter.PLANS,
            today
        )
        assertNull(plansIndex["2026-12-10"])
        assertEquals(2, plansIndex["2026-12-07"]?.size)

        // FOLLOWUPS filter indexes strictly by followUp date
        val followIndex = com.example.model.CalendarPlannerUtils.buildDateIndex(
            allTasks,
            com.example.model.CalendarDateFilter.FOLLOWUPS,
            today
        )
        assertEquals(1, followIndex["2026-12-07"]?.size)
        assertEquals(1, followIndex["2026-12-10"]?.size)
        assertTrue(followIndex["2026-12-04"]?.first()?.overdue == true)

        // Overdue carry-over panel includes open overdue tasks not on selected day, excludes Done
        val overdueCarry = com.example.model.CalendarPlannerUtils.overdueCarryOverTasks(allTasks, dec7All, today)
        assertEquals(listOf("t3"), overdueCarry.map { it.id })
    }

    @Test
    fun calendarGridNavigationAndMonthClampingWork() {
        val decCells = com.example.model.CalendarPlannerUtils.buildMonthCells("2026-12-07", "2026-12-07")
        assertTrue(decCells.size == 35 || decCells.size == 42)
        // Monday-first grid: Dec 1 2026 is Tuesday -> index 0 is Nov 30 (Monday)
        assertEquals("2026-11-30", decCells.first().iso)
        assertTrue(decCells.any { it.iso == "2026-12-07" && it.isToday && it.inCurrentMonth })

        val weekCells = com.example.model.CalendarPlannerUtils.buildWeekCells("2026-12-09", "2026-12-07")
        assertEquals(7, weekCells.size)
        assertEquals("2026-12-07", weekCells.first().iso)
        assertEquals("2026-12-13", weekCells.last().iso)
        assertTrue(weekCells[5].isWeekend && weekCells[6].isWeekend)

        assertEquals(
            "2026-02-28",
            com.example.model.CalendarPlannerUtils.shiftAnchorDate("2026-01-31", com.example.model.CalendarRangeMode.MONTH, 1)
        )
        assertEquals(
            "2026-12-14",
            com.example.model.CalendarPlannerUtils.shiftAnchorDate("2026-12-07", com.example.model.CalendarRangeMode.WEEK, 1)
        )
        assertEquals(
            "2026-12-08",
            com.example.model.CalendarPlannerUtils.shiftAnchorDate("2026-12-07", com.example.model.CalendarRangeMode.DAY, 1)
        )
    }

    @Test
    fun responsiveLayoutMetricsAdaptToAspectRatioFontScaleAndOrientation() {
        // Tall narrow phone in portrait with normal font scale
        val narrowPhone = com.example.ui.theme.ResponsiveMetrics.compute(
            widthDp = 360f,
            heightDp = 800f,
            fontScale = 1.0f
        )
        assertFalse(narrowPhone.isLandscape)
        assertFalse(narrowPhone.useNavigationRail)
        assertTrue(narrowPhone.compactTopHeader)
        assertEquals(3, narrowPhone.kpiColumns)
        assertEquals(1, narrowPhone.listGridColumns)
        assertEquals(1, narrowPhone.calendarWeekColumns)
        assertFalse(narrowPhone.calendarDayTwoPane)
        assertTrue(narrowPhone.segmentedSwitcherCompact)
        assertFalse(narrowPhone.novaSplitPreview)

        // Medium phone with large system font scale (like 1.35x display/font scaling)
        val largeFontPhone = com.example.ui.theme.ResponsiveMetrics.compute(
            widthDp = 412f,
            heightDp = 915f,
            fontScale = 1.35f
        )
        assertTrue(largeFontPhone.effectiveWidthDp < 320f)
        assertTrue(largeFontPhone.compactTopHeader)
        assertEquals(3, largeFontPhone.kpiColumns)
        assertTrue(largeFontPhone.segmentedSwitcherCompact)
        assertEquals(12f, largeFontPhone.horizontalPaddingDp)
        assertTrue(largeFontPhone.kanbanColumnWidthDp in 244f..300f)

        // Phone rotated to landscape (20:9 wide aspect ratio)
        val landscapePhone = com.example.ui.theme.ResponsiveMetrics.compute(
            widthDp = 820f,
            heightDp = 380f,
            fontScale = 1.0f
        )
        assertTrue(landscapePhone.isLandscape)
        assertTrue(landscapePhone.useNavigationRail)
        assertFalse(landscapePhone.compactTopHeader)
        assertEquals(5, landscapePhone.kpiColumns)
        assertEquals(2, landscapePhone.listGridColumns)
        assertEquals(2, landscapePhone.calendarWeekColumns)
        assertTrue(landscapePhone.calendarDayTwoPane)
        assertFalse(landscapePhone.segmentedSwitcherCompact)
        assertTrue(landscapePhone.novaSplitPreview)

        // Unfolded foldable / tablet in landscape
        val tablet = com.example.ui.theme.ResponsiveMetrics.compute(
            widthDp = 1120f,
            heightDp = 760f,
            fontScale = 1.0f
        )
        assertTrue(tablet.useNavigationRail)
        assertFalse(tablet.compactTopHeader)
        assertEquals(5, tablet.kpiColumns)
        assertEquals(3, tablet.listGridColumns)
        assertEquals(7, tablet.calendarWeekColumns)
        assertTrue(tablet.calendarDayTwoPane)
        assertTrue(tablet.novaSplitPreview)
    }

    @Test
    fun workspaceSettingsDefaultsDarkResolutionAndParsingWork() {
        val defaults = com.example.model.WorkspaceSettings()
        assertEquals(com.example.model.DefaultOpeningView.CALENDAR, defaults.defaultOpeningView)
        assertEquals(com.example.model.CalendarRangeMode.MONTH, defaults.defaultCalendarMode)
        assertEquals(com.example.model.AppColorMode.LIGHT, defaults.colorMode)
        assertEquals(com.example.model.GlassThemeId.GOOGLE_GLASS, defaults.themeId)
        assertEquals(com.example.model.SurfaceStyle.GLASS, defaults.surfaceStyle)
        assertEquals(com.example.model.UiDensity.COMFORTABLE, defaults.density)
        assertTrue(defaults.autoSaveDrafts)

        assertFalse(defaults.copy(colorMode = com.example.model.AppColorMode.LIGHT).resolveDarkTheme(true))
        assertTrue(defaults.copy(colorMode = com.example.model.AppColorMode.DARK).resolveDarkTheme(false))
        assertTrue(defaults.copy(colorMode = com.example.model.AppColorMode.SYSTEM).resolveDarkTheme(true))
        assertFalse(defaults.copy(colorMode = com.example.model.AppColorMode.SYSTEM).resolveDarkTheme(false))

        assertEquals(com.example.model.GlassThemeId.AERO_SAGE, com.example.model.GlassThemeId.fromIdOrName("aero-sage"))
        assertEquals(com.example.model.GlassThemeId.GRAPHITE_PRO, com.example.model.GlassThemeId.fromIdOrName("graphite-pro"))
        assertEquals(com.example.model.DefaultOpeningView.NOVAPAD, com.example.model.DefaultOpeningView.fromIdOrName("nova"))
    }

    @Test
    fun glassThemeCatalogResolvesAllFiveThemesSurfacesAndDensities() {
        assertEquals(5, com.example.model.GlassThemeId.entries.size)
        for (themeId in com.example.model.GlassThemeId.entries) {
            for (dark in listOf(false, true)) {
                val swatches = com.example.ui.theme.GlassThemeCatalog.swatchesFor(themeId, dark)
                assertTrue(swatches.accent != swatches.canvas)

                val glassComfortable = com.example.ui.theme.GlassThemeCatalog.resolve(
                    themeId = themeId,
                    dark = dark,
                    surfaceStyle = com.example.model.SurfaceStyle.GLASS,
                    density = com.example.model.UiDensity.COMFORTABLE
                )
                val solidCompact = com.example.ui.theme.GlassThemeCatalog.resolve(
                    themeId = themeId,
                    dark = dark,
                    surfaceStyle = com.example.model.SurfaceStyle.SOLID,
                    density = com.example.model.UiDensity.COMPACT
                )

                assertTrue(glassComfortable.isGlass)
                assertFalse(solidCompact.isGlass)
                assertTrue(glassComfortable.surfaceBg.alpha < 1f)
                assertEquals(1f, solidCompact.surfaceBg.alpha, 0.001f)
                assertTrue(glassComfortable.cardPadding > solidCompact.cardPadding)
                assertTrue(glassComfortable.cardCornerRadius > solidCompact.cardCornerRadius)
            }
        }
    }

    @Test
    fun workspaceDraftsTrackContentAndActiveCountIndependently() {
        val emptyDrafts = com.example.model.WorkspaceDrafts()
        assertFalse(emptyDrafts.hasTaskCreateDraft)
        assertFalse(emptyDrafts.hasPlanCreateDraft)
        assertEquals(0, emptyDrafts.activeDraftCount)

        val populated = com.example.model.WorkspaceDrafts(
            taskCreateDraft = com.example.model.TaskCreateDraft(project = "Power rail check"),
            planCreateDraft = com.example.model.PlanCreateDraft(title = "Weekly sync"),
            tableQuickDraft = com.example.model.QuickAddDraft(text = "Order samples"),
            dayQuickDraft = com.example.model.QuickAddDraft(customer = "Advik")
        )
        assertTrue(populated.hasTaskCreateDraft)
        assertTrue(populated.hasPlanCreateDraft)
        assertEquals(3, populated.activeDraftCount) // the day quick-add is not counted on purpose

        val whitespaceOnly = com.example.model.WorkspaceDrafts(
            taskCreateDraft = com.example.model.TaskCreateDraft(project = "   ", description = "\n"),
            planCreateDraft = com.example.model.PlanCreateDraft(title = "  "),
            tableQuickDraft = com.example.model.QuickAddDraft(text = " "),
            dayQuickDraft = com.example.model.QuickAddDraft(text = "")
        )
        assertEquals(0, whitespaceOnly.activeDraftCount)
    }

    @Test
    fun appReleaseNotesExposeCurrentVersionAndPreviousEntries() {
        assertEquals(BuildConfig.VERSION_NAME, com.example.model.AppReleaseNotes.CURRENT_VERSION)
        assertEquals(BuildConfig.VERSION_NAME, com.example.model.AppReleaseNotes.latest.version)
        assertTrue(com.example.model.AppReleaseNotes.latest.highlights.size >= 4)
        assertTrue(com.example.model.AppReleaseNotes.previous.isNotEmpty())
    }

    @Test
    fun isoCalendarWeekAndMonthRangeFormatAccurately() {
        // 2026-12-07 is Monday of ISO week 50 -> CL 50.1
        val mon = com.example.model.CalendarPlannerUtils.isoCalendarWeek("2026-12-07")
        assertEquals(2026, mon.year)
        assertEquals(50, mon.week)
        assertEquals(1, mon.dayOfWeek)
        assertEquals("CL 50.1", mon.code)
        assertEquals("CL 50", mon.weekCode)

        // 2026-12-11 is Friday -> CL 50.5; 2026-12-13 is Sunday -> CL 50.7
        assertEquals("CL 50.5", com.example.model.CalendarPlannerUtils.isoCalendarWeek("2026-12-11").code)
        assertEquals("CL 50.7", com.example.model.CalendarPlannerUtils.isoCalendarWeek("2026-12-13").code)

        // 2026-12-31 is Thursday of ISO week 53 -> CL 53.4; 2027-01-01 is Friday of ISO week 53 (2026) -> CL 53.5
        assertEquals("CL 53.4", com.example.model.CalendarPlannerUtils.isoCalendarWeek("2026-12-31").code)
        assertEquals("CL 53.5", com.example.model.CalendarPlannerUtils.isoCalendarWeek("2027-01-01").code)
        assertEquals("CL 01.1", com.example.model.CalendarPlannerUtils.isoCalendarWeek("2027-01-04").code)

        // Month/Week/Day calendarWeekCode helper
        assertEquals("CL 49–53", com.example.model.CalendarPlannerUtils.monthCalendarWeekRange("2026-12-11"))
        assertEquals(
            "CL 49–53",
            com.example.model.CalendarPlannerUtils.calendarWeekCode("2026-12-11", com.example.model.CalendarRangeMode.MONTH)
        )
        assertEquals(
            "CL 50",
            com.example.model.CalendarPlannerUtils.calendarWeekCode("2026-12-11", com.example.model.CalendarRangeMode.WEEK)
        )
        assertEquals(
            "CL 50.5",
            com.example.model.CalendarPlannerUtils.calendarWeekCode("2026-12-11", com.example.model.CalendarRangeMode.DAY)
        )
    }

    @Test
    fun calendarNavSwitcherLabelsReflectRelativeDatesAcrossAllModes() {
        val today = "2026-12-11"

        // Day mode: Today / Tomorrow / Yesterday / formatted date
        val dayToday = com.example.model.CalendarPlannerUtils.navSwitcherLabel("2026-12-11", com.example.model.CalendarRangeMode.DAY, today)
        assertEquals("Today", dayToday.label)
        assertTrue(dayToday.isCurrent)

        val dayTomorrow = com.example.model.CalendarPlannerUtils.navSwitcherLabel("2026-12-12", com.example.model.CalendarRangeMode.DAY, today)
        assertEquals("Tomorrow", dayTomorrow.label)
        assertFalse(dayTomorrow.isCurrent)

        val dayYesterday = com.example.model.CalendarPlannerUtils.navSwitcherLabel("2026-12-10", com.example.model.CalendarRangeMode.DAY, today)
        assertEquals("Yesterday", dayYesterday.label)
        assertFalse(dayYesterday.isCurrent)

        val dayOther = com.example.model.CalendarPlannerUtils.navSwitcherLabel("2026-12-14", com.example.model.CalendarRangeMode.DAY, today)
        assertEquals("Mon, Dec 14", dayOther.label)
        assertFalse(dayOther.isCurrent)

        // Week mode: This Week / Next Week / Last Week / CL WW
        val thisWeek = com.example.model.CalendarPlannerUtils.navSwitcherLabel("2026-12-08", com.example.model.CalendarRangeMode.WEEK, today)
        assertEquals("This Week", thisWeek.label)
        assertTrue(thisWeek.isCurrent)

        val nextWeek = com.example.model.CalendarPlannerUtils.navSwitcherLabel("2026-12-15", com.example.model.CalendarRangeMode.WEEK, today)
        assertEquals("Next Week", nextWeek.label)
        assertFalse(nextWeek.isCurrent)

        val lastWeek = com.example.model.CalendarPlannerUtils.navSwitcherLabel("2026-12-02", com.example.model.CalendarRangeMode.WEEK, today)
        assertEquals("Last Week", lastWeek.label)
        assertFalse(lastWeek.isCurrent)

        val farWeek = com.example.model.CalendarPlannerUtils.navSwitcherLabel("2026-12-23", com.example.model.CalendarRangeMode.WEEK, today)
        assertEquals("CL 52", farWeek.label)
        assertFalse(farWeek.isCurrent)

        // Month mode: This Month / Next Month / Last Month / MMM yyyy
        val thisMonth = com.example.model.CalendarPlannerUtils.navSwitcherLabel("2026-12-01", com.example.model.CalendarRangeMode.MONTH, today)
        assertEquals("This Month", thisMonth.label)
        assertTrue(thisMonth.isCurrent)

        val nextMonth = com.example.model.CalendarPlannerUtils.navSwitcherLabel("2027-01-15", com.example.model.CalendarRangeMode.MONTH, today)
        assertEquals("Next Month", nextMonth.label)
        assertFalse(nextMonth.isCurrent)

        val lastMonth = com.example.model.CalendarPlannerUtils.navSwitcherLabel("2026-11-20", com.example.model.CalendarRangeMode.MONTH, today)
        assertEquals("Last Month", lastMonth.label)
        assertFalse(lastMonth.isCurrent)

        val farMonth = com.example.model.CalendarPlannerUtils.navSwitcherLabel("2027-03-05", com.example.model.CalendarRangeMode.MONTH, today)
        assertEquals("Mar 2027", farMonth.label)
        assertFalse(farMonth.isCurrent)
    }

    @Test
    fun novaSyncMergerHandlesThreeWayTextAndTabMergesWithoutOverwriting() {
        // 1. Default seed local + non-empty remote -> adopts remote cleanly without pushing
        val welcomeSeed = listOf(
            com.example.model.NovaTab(
                id = "seed-1",
                name = "Welcome",
                content = "# Welcome to NovaPad\nDefault content",
                savedContent = "# Welcome to NovaPad\nDefault content",
                langId = NovaLanguage.MARKDOWN.id
            )
        )
        val webRemote = listOf(
            com.example.model.NovaTab(
                id = "rem-1",
                name = "Sprint Notes",
                content = "Line 1\nLine 2\nLine 3",
                savedContent = "Line 1\nLine 2\nLine 3",
                langId = NovaLanguage.MARKDOWN.id,
                updatedAt = "2026-12-11T10:00:00Z"
            )
        )
        val adoptResult = com.example.util.NovaSyncMerger.mergeTabSets(
            base = null,
            local = welcomeSeed,
            remote = webRemote,
            localDirty = false
        )
        assertTrue(adoptResult.changedLocally)
        assertFalse(adoptResult.shouldPush)
        assertEquals(listOf("Sprint Notes"), adoptResult.mergedTabs.map { it.name })

        // 2. Mobile-only edit -> pushes without overwriting local
        val baseTabs = listOf(
            com.example.model.NovaTab(
                id = "tab-a",
                name = "Work",
                content = "alpha\nbeta\ngamma",
                savedContent = "alpha\nbeta\ngamma",
                langId = NovaLanguage.TEXT.id
            ),
            com.example.model.NovaTab(
                id = "tab-b",
                name = "Ideas",
                content = "idea 1",
                savedContent = "idea 1",
                langId = NovaLanguage.MARKDOWN.id
            )
        )
        val mobileEdited = listOf(
            baseTabs[0].copy(content = "alpha-mobile\nbeta\ngamma"),
            baseTabs[1]
        )
        val mobilePush = com.example.util.NovaSyncMerger.mergeTabSets(
            base = baseTabs,
            local = mobileEdited,
            remote = baseTabs,
            localDirty = true
        )
        assertFalse(mobilePush.changedLocally)
        assertTrue(mobilePush.shouldPush)
        assertEquals("alpha-mobile\nbeta\ngamma", mobilePush.mergedTabs.first { it.name == "Work" }.content)

        // 3. Web-only edit -> pulls cleanly and keeps local tab ID stable
        val webEdited = listOf(
            baseTabs[0].copy(id = "remote-id-1", content = "alpha\nbeta\ngamma-web"),
            baseTabs[1].copy(id = "remote-id-2")
        )
        val webPull = com.example.util.NovaSyncMerger.mergeTabSets(
            base = baseTabs,
            local = baseTabs,
            remote = webEdited,
            localDirty = false
        )
        assertTrue(webPull.changedLocally)
        assertFalse(webPull.shouldPush)
        val pulledWork = webPull.mergedTabs.first { it.name == "Work" }
        assertEquals("tab-a", pulledWork.id)
        assertEquals("alpha\nbeta\ngamma-web", pulledWork.content)

        // 4. Simultaneous edits to different tabs & non-overlapping lines in the same tab -> conflict-free merge
        val webBothEdited = listOf(
            baseTabs[0].copy(id = "r1", content = "alpha\nbeta\ngamma-web"),
            baseTabs[1].copy(id = "r2", content = "idea 1\nidea 2 from web")
        )
        val cleanConcurrent = com.example.util.NovaSyncMerger.mergeTabSets(
            base = baseTabs,
            local = mobileEdited,
            remote = webBothEdited,
            localDirty = true
        )
        assertEquals(0, cleanConcurrent.conflictCount)
        assertTrue(cleanConcurrent.changedLocally)
        assertTrue(cleanConcurrent.shouldPush)
        assertEquals("alpha-mobile\nbeta\ngamma-web", cleanConcurrent.mergedTabs.first { it.name == "Work" }.content)
        assertEquals("idea 1\nidea 2 from web", cleanConcurrent.mergedTabs.first { it.name == "Ideas" }.content)

        // 5. Conflicting edits on the exact same line -> preserves both with conflict markers
        val conflictMerge = com.example.util.NovaSyncMerger.mergeTextThreeWay(
            base = "header\nshared line\nfooter",
            local = "header\nmobile line\nfooter",
            remote = "header\nweb line\nfooter"
        )
        assertTrue(conflictMerge.hadConflict)
        assertTrue(conflictMerge.text.contains("<<<<<<< Mobile"))
        assertTrue(conflictMerge.text.contains("mobile line"))
        assertTrue(conflictMerge.text.contains("======="))
        assertTrue(conflictMerge.text.contains("web line"))
        assertTrue(conflictMerge.text.contains(">>>>>>> Web"))

        // 6. Remote tab rename while local left it unchanged -> adopts rename without duplicating
        val remoteRenamed = listOf(
            baseTabs[0],
            baseTabs[1].copy(id = "r-renamed", name = "Product Ideas")
        )
        val renameResult = com.example.util.NovaSyncMerger.mergeTabSets(
            base = baseTabs,
            local = baseTabs,
            remote = remoteRenamed,
            localDirty = false
        )
        assertEquals(2, renameResult.mergedTabs.size)
        assertTrue(renameResult.mergedTabs.any { it.name == "Product Ideas" && it.id == "tab-b" })
        assertFalse(renameResult.mergedTabs.any { it.name == "Ideas" })
        assertTrue(renameResult.changedLocally)
        assertFalse(renameResult.shouldPush)
    }

    @Test
    fun v230SyncAndDateFixesWorkAsSpecified() {
        // Bug A-05: real user notes in "Welcome" tab (< 4000 chars) are NOT treated as pristine seed
        val editedWelcome = listOf(
            com.example.model.NovaTab(
                id = "w1",
                name = "Welcome",
                langId = NovaLanguage.MARKDOWN.id,
                content = "My real meeting notes for Q4",
                savedContent = "My real meeting notes for Q4"
            )
        )
        assertFalse(com.example.util.NovaSyncMerger.isDefaultSeedTabs(editedWelcome))
        val defaultWelcome = listOf(
            com.example.model.NovaTab(
                id = "w2",
                name = "Welcome",
                langId = NovaLanguage.MARKDOWN.id,
                content = com.example.model.NovaDefaults.WELCOME_CONTENT,
                savedContent = com.example.model.NovaDefaults.WELCOME_CONTENT
            )
        )
        assertTrue(com.example.util.NovaSyncMerger.isDefaultSeedTabs(defaultWelcome))

        // Bug A-07: native 45,000-char Google Sheets chunking round-trip
        val longContent = "A".repeat(45_000) + "B".repeat(5_000)
        val longTabs = listOf(
            com.example.model.NovaTab(
                id = "tab-long",
                name = "BigNote.md",
                langId = NovaLanguage.MARKDOWN.id,
                content = longContent,
                savedContent = longContent,
                updatedAt = "2026-12-20T00:00:00Z"
            )
        )
        val (encodedRows, chunked) = com.example.util.NovaSyncMerger.encodeNovaTabsToSheetRows(longTabs)
        assertTrue(chunked)
        assertEquals(3, encodedRows.size) // header + 2 chunks
        val (decodedTabs, latestTs) = com.example.util.NovaSyncMerger.decodeNovaSheetRows(encodedRows.drop(1))
        assertEquals(1, decodedTabs.size)
        assertEquals("BigNote.md", decodedTabs[0].name)
        assertEquals("tab-long", decodedTabs[0].id)
        assertEquals(longContent, decodedTabs[0].content)
        assertEquals("2026-12-20T00:00:00Z", latestTs)

        // Feature 1: conflict marker resolution
        val conflicted = "top\n<<<<<<< Mobile\nmobile edit\n=======\nweb edit\n>>>>>>> Web\nbottom"
        assertTrue(com.example.util.NovaSyncMerger.hasConflictMarkers(conflicted))
        assertEquals("top\nmobile edit\nbottom", com.example.util.NovaSyncMerger.resolveConflictMarkers(conflicted, "mobile"))
        assertEquals("top\nweb edit\nbottom", com.example.util.NovaSyncMerger.resolveConflictMarkers(conflicted, "web"))
        assertEquals("top\nmobile edit\nweb edit\nbottom", com.example.util.NovaSyncMerger.resolveConflictMarkers(conflicted, "both"))

        // Bug A-14: deterministic date parsing & ID-based task merge
        assertEquals("2026-12-19", TaskDateUtils.normalizeIso("19/12/2026"))
        assertEquals("2026-12-19", TaskDateUtils.normalizeIso("2026-12-19T14:30:00Z"))
        val remoteTask = TaskItem(id = "task-123", date = "2026-12-19", description = "Old desc", updatedAt = "2026-12-19T10:00:00Z")
        val localEdited = TaskItem(id = "task-123", date = "2026-12-20", description = "New desc", updatedAt = "2026-12-19T12:00:00Z")
        val mergedTasks = TaskMerge.merge(emptyList(), listOf(remoteTask), listOf(localEdited))
        assertEquals(1, mergedTasks.size)
        assertEquals("New desc", mergedTasks[0].description)
    }
}




