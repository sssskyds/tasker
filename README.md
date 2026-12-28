# Daily Task Tracker + NovaPad (Android)

A native Android (Kotlin + Jetpack Compose + Material 3) rewrite of **Daily Task Tracker + NovaPad — Drive Sync (`v1.3.0`)**. Works fully offline with local Room & DataStore persistence and syncs directly with **Google Drive & Google Sheets** using OAuth 2.0 PKCE.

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
  - Syntax highlighting across 15 languages (Plain Text, Markdown, JavaScript, Python, C, C++, Java, Rust, HTML, CSS, JSON, SQL, Shell, Batch, XML) + paste auto-detection
  - Live Markdown preview (side-by-side on large screens, toggleable on phones)
  - Find & Replace (`Aa` case, `W` whole word, `.*` regex), Command Palette, Go to Line, Document Statistics, Zen mode, and text transform tools
  - 4 editor themes (Light, Dark, Sepia, Nord) + System, configurable font, size, line height, tab size, word wrap, and line numbers
  - Auto-saved locally and synced to the connected Sheet's `Notes` tab & `NovaPad Notes` Drive folder

## Google Drive / Sheets Setup (Optional — Demo Mode works offline)

1. Open [Google Cloud Console](https://console.cloud.google.com) and enable **Google Sheets API** and **Google Drive API**.
2. Configure your OAuth consent screen and create an OAuth Client ID (Android or Desktop/Custom-URI capable client supporting PKCE).
3. Register the redirect URI `com.aistudio.tasktracker.nvpdtx:/oauth2redirect`.
4. Enter your OAuth Client ID in the app's **Google Drive Setup** dialog and tap **Sign in with Google**, or paste a valid OAuth access token directly.
5. Connect a Google Sheet by URL/ID or pick one from Drive (`.xlsx` files can be converted to Google Sheets in-app).

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material Design 3
- **Local Persistence**: Room + Jetpack DataStore Preferences
- **Networking & Auth**: OkHttp, Chrome Custom Tabs (`androidx.browser`) for OAuth 2.0 PKCE, `kotlinx.serialization`

## License

MIT
