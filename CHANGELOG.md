# Changelog

All notable changes to Daily Task Tracker. Version is shown in the app header
(`APP_VERSION` in `index.html`) and in `README.md`.

Rule for every release: bump `APP_VERSION`, the README version section, and
this file in the same commit.

## 1.3.0 — 2026-10-26

- Sign-in that stays until you sign out: silent re-auth on load AND
  when you return to the tab (throttled), a silent refresh 5 minutes
  before the ~1-hour token expires, and a “session expired — Sign in
  again” banner instead of a silent signed-out state. A real Sign out
  button revokes the token and sets a flag that stops silent re-auth
  until you sign in manually. The token is still never stored in
  localStorage (that was the v1.1.0 security fix — a stored token
  could be read by any script on the page). Honest limit of Google's
  implicit flow: there is no refresh token, so signing out of Google,
  clearing cookies, or leaving the OAuth app in Testing (consent
  expires after 7 days) will still make Google ask again — publish
  the app in Google Cloud to remove the 7-day expiry.
- UI reframed, same features: grouped action bar (Add/Save/Refresh,
  Lists/Undo/Redo, Export/Trash/Bulk, Due soon), a separate filter
  bar with search and all filters, larger KPI cards, roomier table
  rows, clearer focus rings, and a tip line explaining rich cells.
  No column order, IDs, or shortcuts changed.
- Rich text for Description and Deliverables: B / I / U buttons and
  Ctrl+B / Ctrl+I / Ctrl+U, plus a Link button that inserts
  [text](url). Stored in the sheet as light markdown (**bold**,
  *italic*, __underline__, `code`, [text](url)), so the sheet
  itself stays readable; rendering escapes HTML first, so pasted
  markup cannot run as code. Bare URLs and e-mails still linkify.
- Drive attachments in Deliverables: 📎 Attach uploads the file to
  your Drive (into the spreadsheet's folder when it can be found,
  otherwise your Drive root) and appends “filename: Drive link” to
  the cell. Files are NOT shared automatically — share from Drive
  if other people need them. Requires the existing drive.file scope;
  no new permission is requested.

## 1.2.0 — 2026-10-26

- Undo / Redo (Ctrl+Z / Ctrl+Y, plus toolbar buttons) and a Trash drawer:
  deletes are soft now — restore from Trash, or undo right after deleting.
  Trash lives in this browser only; emptying it deletes permanently.
- CSV export of the currently filtered tasks (Excel-ready).
- Column sorting by clicking any header (blanks always last); new
  Priority filter and date-range filter; search now covers all columns.
- Bulk actions: select tasks with checkboxes, then delete (to Trash)
  or duplicate them. Per-row ↻ Complete & repeat weekly (original
  marked Done, a copy created with its follow-up +7 days).
- Due-soon view + banner (tasks due within 7 days) and overdue-row
  highlighting; KPIs now recognise custom status names (e.g.
  “Completed”, “In-Progress”) instead of only exact “Done” /
  “In Progress”.
- Dark mode for the tracker (NovaPad keeps its own theme toggle);
  Ctrl+S to save; aria labels on the main controls; mobile layout
  improvements.
- Small bugs fixed: Google-script polling now times out with a clear
  message instead of running forever; column-fit no longer drifts the
  Description column wider on every resize; Prev/Next no longer go
  past the first/last page; Lists headerless-layout detection now
  uses a majority of rows instead of any single stray value; Notes
  Drive-file name collisions get a numbered suffix; Notes truncation
  toast now correctly says the tab copy (not the file copy) is cut.
- NovaPad moved out of its 160 KB base64 blob into a separate,
  reviewable `nova.html` (same folder, same origin, so its sync bridge
  and stored notes keep working). Index fell from ~227 KB to ~82 KB.
  Honest limit: NovaPad is still a same-origin, unsandboxed iframe —
  reviewable now, but not isolated. True sandboxing needs a
  postMessage bridge and is a future change.
- Offline: a service worker caches only the app files (never Google
  APIs), with offline/online banners and auto-save on reconnect.
  Edits still live in the tab while offline — do not close the tab
  before reconnecting.
- Repo hygiene: LICENSE (MIT) and .gitignore added; README corrected
  (no longer “single-file”, and the formula claim is now honest:
  formulas inside A–I are flattened on save).
- Version rule maintained: `APP_VERSION`, README version, and this
  changelog were bumped together.

Known limits carried forward (not fixed in 1.2.0): formulas in
columns A–I are still flattened to values on save; conflict handling
is detection, not merging; NovaPad is not sandboxed; there is no
full offline edit queue (see above).

## 1.1.0 — 2026-10-26

Critical bug fixes (commit `1b77f656`, plus this version commit):

- Safe writes: new values are PUT first, then only trailing rows are
  cleared when rows were deleted — no more clear-everything-then-write.
- Unbounded sheet ranges: task, Lists, and Notes ranges no longer cap at
  2000 / 200 / 500 rows, so large sheets are no longer truncated and
  then deleted on save.
- Token no longer stored in localStorage: it lives only in memory, with
  silent re-authentication (`prompt:'none'`) on reload and purging of
  any token an older version stored.
- IST dates: new-task dates and overdue calculations use the local
  date instead of UTC.
- External-change guard: a save stops and asks before overwriting a
  sheet that changed in Drive since it was loaded.
- Snapshot/trim failures warn instead of reporting a successful write
  as failed; deleting a row forces a snapshot on the next save.
- Sheet names with apostrophes are escaped in API ranges; connecting
  to a sheet with no usable Task Log tab now errors instead of
  silently picking (and later overwriting) another tab.
- 401 token-refresh callback is restored after the retry.
- README corrected: `index-2.html` was deleted on 2026-07-23 and no
  longer exists.

Known limits carried forward (not fixed in 1.1.0): formulas in
columns A–I are still flattened to values on save; conflict handling
is detection, not merging; NovaPad is still a same-origin,
unsandboxed, base64 blob.

## 1.0.0 — 2026-07-23

Initial version: single-file web app with Google Drive / Google Sheets
sync, Drive picker, inline add/edit/delete, KPI cards, 5-version
snapshot backup with restore, choice lists, and embedded NovaPad
notepad synced to a Notes tab and Drive files.
