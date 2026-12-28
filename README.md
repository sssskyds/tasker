# Daily Task Tracker + NovaPad (Android)

A native Android (Kotlin + Jetpack Compose + Material 3) rewrite of **Daily Task Tracker + NovaPad — Drive Sync (`v1.3.0`)**. Works fully offline with local Room & DataStore persistence and syncs directly with **Google Drive & Google Sheets** using OAuth 2.0 PKCE.

**Current version: 2.4.3** — also shown in Settings → Version Info. Full history in [CHANGELOG.md](CHANGELOG.md).

## What's New in v2.4.3

- **All the data-safety fixes from v2.3.2 are back**; they were missing from v2.4.0–v2.4.2.
- **Safer Markdown preview**: a note can no longer run its own code in it.
- **Better exports**: Word files keep their links and follow the standard layout, and PDFs wait for diagrams and maths.
- **Smoother editing**: ticking a checklist box keeps your place, and syntax colours no longer flicker.

## What's New in v2.4.0–v2.4.2

- **NovaPad Studio**: AMOLED Black theme, Quick Tools bar for each language, Mermaid diagrams and KaTeX maths, clickable checklists, and Word, PDF and HTML export.

## What's New in v2.3.2

- **Offline edits are safe**: they are remembered when the app closes and synced next time.
- **Tasks added before connecting a Sheet are kept** and uploaded.
- **Better merging with the web app**: edits from both devices are combined and deleted tasks stay deleted.
- **The app compiles again** from a fresh clone, and release builds can use your own signing key.

## Features

- **Daily Task Tracker**:
  - Live KPI summary cards (**Total**, **Done**, **In Progress**, **% Complete**, **Overdue Follow-ups**)
  - **Due-soon banner** for tasks due within 7 days + overdue highlighting
  - Search across all fields, multi-facet filters (Status, Priority, Customer, IC/Device, Due soon), and column sorting (blanks always last)
  - Inline status chip updates, task creation/editing sheet with Material date pickers, choice dropdowns, rich-text Markdown toolbar (`**bold**`, `*italic*`, `__underline__`, `` `code` ``, `[text](url)`), and Drive file attachments (`OpenDocument` -> Drive upload)
  - Complete & repeat weekly (`+7` days), bulk selection (duplicate / soft-delete), Undo / Redo stacks, and a restorable **Trash** sheet
  - **Choice Lists** editor synced with the spreadsheet's `Lists` tab
  - **Version History** (last 5 Drive `Backup ...` tabs + local snapshots) with one-tap restore
  - **CSV export** via Android share sheet (`FileProvider`) and tracker dark mode toggle
- **NovaPad (Multi-tab Code & Markdown Editor)**:
  - Multi-tab bar with create, rename, reorder, close confirmation, and unsaved dot indicators
  - Syntax highlighting across 16 languages (Plain Text, Markdown, Mermaid, JavaScript, Python, C, C++, Java, Rust, HTML, CSS, JSON, SQL, Shell, Batch, XML) + paste auto-detection
  - Live Markdown preview (side-by-side on large screens, toggleable on phones)
  - Find & Replace (`Aa` case, `W` whole word, `.*` regex), Command Palette, Go to Line, Document Statistics, Zen mode, and text transform tools
  - 5 editor themes (Light, Dark, AMOLED Black, Sepia, Nord) + System, configurable font, size, line height, tab size, word wrap, and line numbers
  - Auto-saved locally and synced to the connected Sheet's `Notes` tab & `NovaPad Notes` Drive folder

## Google Drive / Sheets Setup (Optional — Demo Mode works offline)

1. Open [Google Cloud Console](https://console.cloud.google.com) and enable **Google Sheets API** and **Google Drive API**.
2. Configure your OAuth consent screen and create an OAuth Client ID (Android or Desktop/Custom-URI capable client supporting PKCE).
3. Register the redirect URI `com.aistudio.tasktracker.nvpdtx:/oauth2redirect`.
4. Enter your OAuth Client ID in the app's **Google Drive Setup** dialog and tap **Sign in with Google**, or paste a valid OAuth access token directly.
5. Connect a Google Sheet by URL/ID or pick one from Drive (`.xlsx` files can be converted to Google Sheets in-app).

## Build

Needs JDK 17 or newer and the Android SDK (platform 36).

```bash
./gradlew testDebugUnitTest   # unit tests
./gradlew assembleDebug       # app/build/outputs/apk/debug/
./gradlew assembleRelease
```

To sign release builds with your own key, set these in `~/.gradle/gradle.properties` or as environment variables (never commit them):
`RELEASE_STORE_FILE` (full path), `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`.
Without them the release build uses the debug key, which is not suitable for publishing. After changing the key, add its SHA-1 to your Android OAuth client in Google Cloud Console and uninstall the old app before installing the new one. Sync your tasks first, because uninstalling deletes the data on the phone.

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material Design 3
- **Local Persistence**: Room + Jetpack DataStore Preferences
- **Networking & Auth**: OkHttp, Chrome Custom Tabs (`androidx.browser`) for OAuth 2.0 PKCE, `kotlinx.serialization`

## License

MIT
