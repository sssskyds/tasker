package com.example.model

import kotlinx.serialization.Serializable

@Serializable
enum class DefaultOpeningView(val id: String, val label: String) {
    CALENDAR("calendar", "Calendar"),
    LIST("table", "Tasks"),
    BOARD("board", "Board"),
    TIMELINE("timeline", "Timeline"),
    NOVAPAD("nova", "NovaPad");

    companion object {
        fun fromIdOrName(raw: String?): DefaultOpeningView =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: CALENDAR
    }
}

@Serializable
enum class AppColorMode(val id: String, val label: String) {
    LIGHT("light", "Light"),
    DARK("dark", "Dark"),
    SYSTEM("system", "System");

    companion object {
        fun fromIdOrName(raw: String?): AppColorMode =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: LIGHT
    }
}

@Serializable
enum class GlassThemeId(
    val id: String,
    val displayName: String,
    val tagline: String
) {
    GOOGLE_GLASS(
        id = "google-glass",
        displayName = "Google Glass",
        tagline = "Luminous frosted glass with Google Blue focus accents"
    ),
    AERO_SAGE(
        id = "aero-sage",
        displayName = "Sage Frost",
        tagline = "Botanical mint glass with calm emerald highlights"
    ),
    WARM_SAND(
        id = "warm-sand",
        displayName = "Sandstone Glass",
        tagline = "Warm alabaster glass with golden ochre contrast"
    ),
    IRIS_MIST(
        id = "iris-mist",
        displayName = "Iris Mist",
        tagline = "Soft periwinkle frost with crisp indigo controls"
    ),
    GRAPHITE_PRO(
        id = "graphite-pro",
        displayName = "Graphite Studio",
        tagline = "Ultra-neutral monochrome glass for distraction-free focus"
    );

    companion object {
        fun fromIdOrName(raw: String?): GlassThemeId =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: GOOGLE_GLASS
    }
}

@Serializable
enum class SurfaceStyle(val id: String, val label: String) {
    GLASS("glass", "Glassy"),
    SOLID("solid", "Solid");

    companion object {
        fun fromIdOrName(raw: String?): SurfaceStyle =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: GLASS
    }
}

@Serializable
enum class UiDensity(val id: String, val label: String) {
    COMFORTABLE("comfortable", "Comfortable"),
    COMPACT("compact", "Compact");

    companion object {
        fun fromIdOrName(raw: String?): UiDensity =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: COMFORTABLE
    }
}

@Serializable
data class WorkspaceSettings(
    val defaultOpeningView: DefaultOpeningView = DefaultOpeningView.CALENDAR,
    val defaultCalendarMode: CalendarRangeMode = CalendarRangeMode.MONTH,
    val colorMode: AppColorMode = AppColorMode.LIGHT,
    val themeId: GlassThemeId = GlassThemeId.GOOGLE_GLASS,
    val surfaceStyle: SurfaceStyle = SurfaceStyle.GLASS,
    val density: UiDensity = UiDensity.COMFORTABLE,
    val autoSaveDrafts: Boolean = true
) {
    fun resolveDarkTheme(systemInDarkTheme: Boolean): Boolean = when (colorMode) {
        AppColorMode.DARK -> true
        AppColorMode.LIGHT -> false
        AppColorMode.SYSTEM -> systemInDarkTheme
    }
}

/**
 * Persistent auto-saved draft for Create New Task modal.
 */
@Serializable
data class TaskCreateDraft(
    val date: String = "",
    val status: String = "Planned",
    val customer: String = "",
    val project: String = "",
    val ic: String = "",
    val description: String = "",
    val deliverables: String = "",
    val priority: String = "Medium",
    val followUp: String = "",
    val updatedAtMs: Long = 0L
) {
    fun hasContent(): Boolean =
        project.isNotBlank() ||
            description.isNotBlank() ||
            deliverables.isNotBlank() ||
            customer.isNotBlank() ||
            ic.isNotBlank()
}

/**
 * Persistent auto-saved draft for Calendar Create Plan modal.
 */
@Serializable
data class PlanCreateDraft(
    val title: String = "",
    val planDate: String = "",
    val followUpDate: String = "",
    val status: String = "Planned",
    val priority: String = "Medium",
    val customer: String = "",
    val ic: String = "",
    val description: String = "",
    val updatedAtMs: Long = 0L
) {
    fun hasContent(): Boolean =
        title.isNotBlank() ||
            description.isNotBlank() ||
            customer.isNotBlank() ||
            ic.isNotBlank()
}

/**
 * Persistent auto-saved draft for inline Quick-Add bars (Tasks List & Calendar Day view).
 */
@Serializable
data class QuickAddDraft(
    val text: String = "",
    val customer: String = "",
    val priority: String = "Medium",
    val updatedAtMs: Long = 0L
) {
    fun hasContent(): Boolean = text.isNotBlank() || customer.isNotBlank()
}

@Serializable
data class WorkspaceDrafts(
    val taskCreateDraft: TaskCreateDraft? = null,
    val planCreateDraft: PlanCreateDraft? = null,
    val tableQuickDraft: QuickAddDraft = QuickAddDraft(),
    val dayQuickDraft: QuickAddDraft = QuickAddDraft()
) {
    val hasTaskCreateDraft: Boolean get() = taskCreateDraft?.hasContent() == true
    val hasPlanCreateDraft: Boolean get() = planCreateDraft?.hasContent() == true
    val activeDraftCount: Int
        get() = listOf(
            hasTaskCreateDraft,
            hasPlanCreateDraft,
            tableQuickDraft.hasContent()
        ).count { it }
}

data class ReleaseNoteEntry(
    val version: String,
    val date: String,
    val headline: String,
    val summary: String,
    val highlights: List<String>
)

object AppReleaseNotes {
    const val CURRENT_VERSION = "2.4.3"

    val entries: List<ReleaseNoteEntry> = listOf(
        ReleaseNoteEntry(
            version = "2.4.3",
            date = "2026-12-28",
            headline = "Data-Safety Fixes Restored & Preview/Export Repairs",
            summary = "Brings back the 2.3.2 sync fixes that were missing from 2.4.0–2.4.2 and repairs the new Markdown preview and the Word and PDF export.",
            highlights = listOf(
                "Offline edits, tasks added before connecting a Sheet, and merges with the web app are safe again.",
                "Notes can no longer run their own code in the Markdown preview through a specially written footnote.",
                "Maths with <, > or & and \\left / \\right displays correctly, and prices like $5 and $10 are no longer treated as maths.",
                "Word export keeps link addresses and follows the standard file layout; PDF export waits for diagrams and maths to finish.",
                "Ticking a checklist box keeps your place in the preview, syntax colours no longer flicker while typing, and the Quick Tools bar can be turned off in NovaPad settings."
            )
        ),
        ReleaseNoteEntry(
            version = "2.4.2",
            date = "2026-12-22",
            headline = "Interactive Preview Checklists & Fully Formatted Word (.docx) Export",
            summary = "Makes Markdown checklist checkboxes clickable live in Preview and upgrades Word (.docx) export to resolve tables, callouts, math, [TOC], footnotes, checklists, and inline styles.",
            highlights = listOf(
                "Interactive Checklists: tap any checkbox in Markdown Preview to toggle [ ] / [x] live in your note and sync to Google Sheets.",
                "Rich Word (.docx) export: renders real Word tables with shaded headers & alignment, colored callout boxes, bold/italic/highlight/code/kbd/sup/sub runs, Unicode LaTeX math, [TOC], footnotes, and <details>."
            )
        ),
        ReleaseNoteEntry(
            version = "2.4.1",
            date = "2026-12-22",
            headline = "Butter-Smooth 60 FPS Markdown Editor & Instant Studio Preview",
            summary = "Eliminates ANR freezes and blank white preview on large or rich Markdown documents with off-thread parsing, async KaTeX/Mermaid loading, and a single-Canvas line gutter.",
            highlights = listOf(
                "Fixed infinite parser loop on single-line $$ math / malformed blocks and moved Markdown HTML rendering off the UI thread.",
                "Instant WebView preview paint (<30 ms): removed render-blocking CDN scripts from <head> and stopped background polls from reloading the preview.",
                "Replaced hundreds of line-number Text composables with a single Canvas and moved syntax highlighting off the UI thread so 15,000+ char Markdown files scroll at 60 FPS."
            )
        ),
        ReleaseNoteEntry(
            version = "2.4.0",
            date = "2026-12-22",
            headline = "NovaPad v3.1.1 Studio: AMOLED Black, Quick Tools, Mermaid/LaTeX & DOCX/PDF Export",
            summary = "Brings NovaPad v3.1.1 Markdown Studio to Android with AMOLED Black theme, context-aware Quick Tools bar, WebView Markdown preview with Mermaid v11 & KaTeX math, and DOCX/PDF/HTML export.",
            highlights = listOf(
                "6 NovaPad themes including pure AMOLED Black plus Mermaid (.mmd) syntax highlighting.",
                "Context-aware Quick Tools bar above the keyboard adapting to Markdown, Mermaid, C/C++, JS, Python, HTML, CSS, JSON, SQL, Shell, XML, and Plain Text.",
                "Upgraded Markdown Studio Preview supporting YAML frontmatter, [TOC], footnotes, ==highlights==, GitHub callouts, aligned tables, KaTeX math, and Mermaid v11 diagrams.",
                "Added File → Export as DOCX, Export / Print PDF, and Studio HTML export alongside live 2.5s Google Sheets sync."
            )
        ),
        ReleaseNoteEntry(
            version = "2.3.2",
            date = "2026-12-28",
            headline = "Data-Safety Fixes for Drive Sync",
            summary = "Fixes cases where offline edits, tasks added before connecting a Sheet, or changes from the web app could be lost.",
            highlights = listOf(
                "Edits made offline are remembered when the app closes and are synced next time, instead of being replaced by the Sheet.",
                "Tasks added before you connect a Google Sheet are kept and uploaded.",
                "Merging now combines edits from phone and web, and no longer brings back tasks you deleted on the other device.",
                "If the Sheet cannot be read, the save stops instead of overwriting it, and demo tasks can no longer replace a connected Sheet."
            )
        ),
        ReleaseNoteEntry(
            version = "2.3.1",
            date = "2026-12-20",
            headline = "Live 2.5s Sync, Dual-Device Conflict Picker & NovaPad File Manager",
            summary = "Delivers near-instant cross-device sync with Web, asks which changes to keep when both devices edit simultaneously, and adds full NovaPad file management.",
            highlights = listOf(
                "Live 2.5s NovaPad polling & 6s Tracker polling with 650ms push debounce and periodic fallback check.",
                "Interactive dual-device conflict prompt: when both Phone and Web edit the same note or task, choose Keep Phone, Keep Web / Drive, or Keep Both.",
                "NovaPad File Manager: pinned Last Tab & All Files switcher, Draft badges, Minimize on × without deleting, and Rename + Save to Drive without downloading."
            )
        ),
        ReleaseNoteEntry(
            version = "2.3.0",
            date = "2026-12-20",
            headline = "Bulletproof Web ↔ Android Sync, Native Chunking & NovaPad Polish",
            summary = "Eliminates Notepad sync stalls, keystroke drops, and Google Sheets quota errors while keeping full two-way compatibility with Daily Task Tracker Web.",
            highlights = listOf(
                "Eager DataStore preferences and Mutex-protected sync queue prevent cancelled pushes, stale sheet IDs, and dropped keystrokes while typing.",
                "Drive modifiedTime change detection cuts Sheets polling quota by >90% and silently refreshes Tasks and Notes on resume or network reconnect.",
                "Native Google Sheets chunking (A:E with Tab ID) preserves notes over 45,000 characters without truncation, and Room v2 persists tab/task timestamps across restarts.",
                "Task Log writes now use RAW mode (preventing formula corruption) with stable Task IDs in Column J and safe backup snapshots on fresh sheets.",
                "Added one-tap Conflict Resolver banner, always-visible Sync status pill, aligned wrapped line numbers, and a mobile formatting bar in NovaPad.",
                "Hardened OAuth token refresh with Play Services 401 token clearing, Keystore AES-256-GCM encryption, and backup exclusion rules."
            )
        ),
        ReleaseNoteEntry(
            version = "2.2.0",
            date = "2026-12-11",
            headline = "Google Glassy & Pebble Design, ISO Calendar Weeks & Live NovaPad Sync",
            summary = "Brings the luminous Google Glassy & Pebble visual system to both Task Tracker and NovaPad, alongside dynamic Today/Tomorrow navigation with ISO calendar weeks (CL WW.D) and conflict-free live NovaPad sync.",
            highlights = listOf(
                "Google Glassy & Pebble aesthetic across Task Tracker and NovaPad — frosted translucent cards, pill controls, circular utility buttons, and 5 curated themes.",
                "Dynamic Today / Tomorrow / Yesterday date switcher with ISO-8601 calendar week notation (e.g. CL 50.1 for Monday) right after the date.",
                "Conflict-free live NovaPad ↔ Google Sheets \"Notes\" tab 3-way merge synchronization with case-insensitive tab matching, instant manual Sync, and non-blocking Drive mirroring.",
                "Auto-saved Create Plan & New Task drafts survive outside clicks, tab switches, and app restarts until saved or explicitly discarded.",
                "Settings drawer lets you choose your Default Opening View, Default Calendar Range, Light/Dark/System mode, 5 Google Glassy themes, Glassy/Solid surfaces, and Compact/Comfortable density.",
                "Includes Version Info → About this update card inside Settings."
            )
        ),
        ReleaseNoteEntry(
            version = "2.1.0",
            date = "2026-12-06",
            headline = "Day, Week & Month Calendar Planner",
            summary = "Added an interactive Calendar workspace with Month, 7-day Week, and Day agenda views, quick-plan creation, and an Overdue Follow-ups panel.",
            highlights = listOf(
                "Month grid, 7-day Week view, and Day agenda with inline quick-add and mini month picker.",
                "One-tap +1d rescheduling, All/Plans/Follow-ups filtering, and overdue carry-over actions.",
                "Adaptive layouts across portrait phones, landscape displays, foldables, and tablets."
            )
        ),
        ReleaseNoteEntry(
            version = "2.0.1",
            date = "2026-12-03",
            headline = "Native Google Sign-In & Drive Sheets Sync",
            summary = "Direct Google Drive & Sheets integration with Android Play Services AuthorizationClient, Desktop loopback, and offline Room persistence.",
            highlights = listOf(
                "Seamless Google Sign-In without backend servers, keeping access tokens strictly in memory.",
                "Automatic backup snapshots on save (last 5 kept) and two-way Task Log, Lists, and NovaPad Notes sync."
            )
        )
    )

    val latest: ReleaseNoteEntry get() = entries.first()
    val previous: List<ReleaseNoteEntry> get() = entries.drop(1)
}
