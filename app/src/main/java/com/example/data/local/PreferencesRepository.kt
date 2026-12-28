package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppColorMode
import com.example.model.ChoiceLists
import com.example.model.FilterPreset
import com.example.model.NovaFont
import com.example.model.NovaSettings
import com.example.model.NovaTheme
import com.example.model.OAuthFlowMode
import com.example.model.PlanCreateDraft
import com.example.model.QuickAddDraft
import com.example.model.TaskCreateDraft
import com.example.model.WorkspaceDrafts
import com.example.model.WorkspaceSettings
import com.example.util.NovaSyncMeta
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tracker_prefs")

data class StoredAppPreferences(
    val trackerDarkMode: Boolean = false,
    val workspaceSettings: WorkspaceSettings = WorkspaceSettings(),
    val drafts: WorkspaceDrafts = WorkspaceDrafts(),
    val oauthClientId: String = "",
    val oauthClientSecret: String = "",
    val oauthFlowMode: OAuthFlowMode = OAuthFlowMode.NATIVE_PLAY_SERVICES,
    val signedInEmail: String = "",
    val connectedSheetId: String = "",
    val connectedSheetTitle: String = "",
    val connectedTaskTabTitle: String = "Task Log",
    val signedOutExplicitly: Boolean = false,
    val choiceLists: ChoiceLists = ChoiceLists(),
    val filterPresets: List<FilterPreset> = emptyList(),
    val lastSyncedSheetValuesJson: String = "",
    /** Task changes on this phone that are not in the connected Sheet yet. */
    val hasUnsyncedTasks: Boolean = false,
    val novaActiveTabIndex: Int = 0,
    val novaUntitledSeq: Int = 1,
    val novaSettings: NovaSettings = NovaSettings(),
    val novaSyncMeta: NovaSyncMeta = NovaSyncMeta()
)

class PreferencesRepository(
    private val context: Context,
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    private object Keys {
        val TRACKER_DARK = booleanPreferencesKey("tracker_dark")
        val WORKSPACE_SETTINGS_JSON = stringPreferencesKey("workspace_settings_json")
        val TASK_CREATE_DRAFT_JSON = stringPreferencesKey("task_create_draft_json")
        val PLAN_CREATE_DRAFT_JSON = stringPreferencesKey("plan_create_draft_json")
        val TABLE_QUICK_DRAFT_JSON = stringPreferencesKey("table_quick_draft_json")
        val DAY_QUICK_DRAFT_JSON = stringPreferencesKey("day_quick_draft_json")
        val OAUTH_CLIENT_ID = stringPreferencesKey("oauth_client_id")
        val OAUTH_CLIENT_SECRET = stringPreferencesKey("oauth_client_secret")
        val OAUTH_FLOW_MODE = stringPreferencesKey("oauth_flow_mode")
        val SIGNED_IN_EMAIL = stringPreferencesKey("signed_in_email")
        val SHEET_ID = stringPreferencesKey("sheet_id")
        val SHEET_TITLE = stringPreferencesKey("sheet_title")
        val TASK_TAB_TITLE = stringPreferencesKey("task_tab_title")
        val SIGNED_OUT = booleanPreferencesKey("signed_out")
        val CHOICE_LISTS_JSON = stringPreferencesKey("choice_lists_json")
        val FILTER_PRESETS_JSON = stringPreferencesKey("filter_presets_json")
        val LAST_SHEET_VALUES_JSON = stringPreferencesKey("last_sheet_values_json")
        val UNSYNCED_TASKS = booleanPreferencesKey("unsynced_tasks")
        val NOVA_ACTIVE_TAB = intPreferencesKey("nova_active_tab")
        val NOVA_UNTITLED_SEQ = intPreferencesKey("nova_untitled_seq")
        val NOVA_THEME = stringPreferencesKey("nova_theme")
        val NOVA_FONT = stringPreferencesKey("nova_font")
        val NOVA_FONT_SIZE = intPreferencesKey("nova_font_size")
        val NOVA_LINE_HEIGHT = floatPreferencesKey("nova_line_height")
        val NOVA_TAB_SIZE = intPreferencesKey("nova_tab_size")
        val NOVA_WRAP = booleanPreferencesKey("nova_wrap")
        val NOVA_GUTTER = booleanPreferencesKey("nova_gutter")
        val NOVA_CUR_LINE = booleanPreferencesKey("nova_cur_line")
        val NOVA_QUICK_BAR = booleanPreferencesKey("nova_quick_bar")
        val NOVA_AS_DELAY = longPreferencesKey("nova_as_delay")
        val NOVA_SYNC_META_JSON = stringPreferencesKey("nova_sync_meta_json")
    }

    val preferencesFlow: Flow<StoredAppPreferences> = context.dataStore.data.map { prefs ->
        val lists = prefs[Keys.CHOICE_LISTS_JSON]?.let { raw ->
            runCatching { json.decodeFromString<ChoiceLists>(raw) }.getOrNull()
        } ?: ChoiceLists()

        val presets = prefs[Keys.FILTER_PRESETS_JSON]?.let { raw ->
            runCatching { json.decodeFromString<List<FilterPreset>>(raw) }.getOrNull()
        } ?: emptyList()

        val flowMode = prefs[Keys.OAUTH_FLOW_MODE]?.let { name ->
            OAuthFlowMode.entries.firstOrNull { it.name == name }
        } ?: OAuthFlowMode.NATIVE_PLAY_SERVICES

        val legacyDark = prefs[Keys.TRACKER_DARK] ?: false
        val workspaceSettings = prefs[Keys.WORKSPACE_SETTINGS_JSON]?.let { raw ->
            runCatching { json.decodeFromString<WorkspaceSettings>(raw) }.getOrNull()
        } ?: WorkspaceSettings(
            colorMode = if (legacyDark) AppColorMode.DARK else AppColorMode.LIGHT
        )

        val taskDraft = prefs[Keys.TASK_CREATE_DRAFT_JSON]?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString<TaskCreateDraft>(raw) }.getOrNull()
        }?.takeIf { it.hasContent() }

        val planDraft = prefs[Keys.PLAN_CREATE_DRAFT_JSON]?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString<PlanCreateDraft>(raw) }.getOrNull()
        }?.takeIf { it.hasContent() }

        val tableQuickDraft = prefs[Keys.TABLE_QUICK_DRAFT_JSON]?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString<QuickAddDraft>(raw) }.getOrNull()
        } ?: QuickAddDraft()

        val dayQuickDraft = prefs[Keys.DAY_QUICK_DRAFT_JSON]?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString<QuickAddDraft>(raw) }.getOrNull()
        } ?: QuickAddDraft()

        StoredAppPreferences(
            trackerDarkMode = workspaceSettings.colorMode == AppColorMode.DARK,
            workspaceSettings = workspaceSettings,
            drafts = WorkspaceDrafts(
                taskCreateDraft = taskDraft,
                planCreateDraft = planDraft,
                tableQuickDraft = tableQuickDraft,
                dayQuickDraft = dayQuickDraft
            ),
            oauthClientId = prefs[Keys.OAUTH_CLIENT_ID] ?: "",
            oauthClientSecret = prefs[Keys.OAUTH_CLIENT_SECRET] ?: "",
            oauthFlowMode = flowMode,
            signedInEmail = prefs[Keys.SIGNED_IN_EMAIL] ?: "",
            connectedSheetId = prefs[Keys.SHEET_ID] ?: "",
            connectedSheetTitle = prefs[Keys.SHEET_TITLE] ?: "",
            connectedTaskTabTitle = prefs[Keys.TASK_TAB_TITLE] ?: "Task Log",
            signedOutExplicitly = prefs[Keys.SIGNED_OUT] ?: false,
            choiceLists = lists,
            filterPresets = presets,
            lastSyncedSheetValuesJson = prefs[Keys.LAST_SHEET_VALUES_JSON] ?: "",
            hasUnsyncedTasks = prefs[Keys.UNSYNCED_TASKS] ?: false,
            novaActiveTabIndex = prefs[Keys.NOVA_ACTIVE_TAB] ?: 0,
            novaUntitledSeq = prefs[Keys.NOVA_UNTITLED_SEQ] ?: 1,
            novaSettings = NovaSettings(
                theme = prefs[Keys.NOVA_THEME]?.let { name ->
                    NovaTheme.entries.firstOrNull { it.name == name }
                } ?: NovaTheme.SYSTEM,
                font = prefs[Keys.NOVA_FONT]?.let { name ->
                    NovaFont.entries.firstOrNull { it.name == name }
                } ?: NovaFont.MONO,
                fontSizeSp = prefs[Keys.NOVA_FONT_SIZE] ?: 14,
                lineHeightMultiplier = prefs[Keys.NOVA_LINE_HEIGHT] ?: 1.65f,
                tabSize = prefs[Keys.NOVA_TAB_SIZE] ?: 2,
                wordWrap = prefs[Keys.NOVA_WRAP] ?: true,
                showLineNumbers = prefs[Keys.NOVA_GUTTER] ?: true,
                highlightCurrentLine = prefs[Keys.NOVA_CUR_LINE] ?: true,
                showQuickBar = prefs[Keys.NOVA_QUICK_BAR] ?: true,
                autoSaveDelayMs = prefs[Keys.NOVA_AS_DELAY] ?: 1000L
            ),
            novaSyncMeta = prefs[Keys.NOVA_SYNC_META_JSON]?.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { json.decodeFromString<NovaSyncMeta>(raw) }.getOrNull()
            } ?: NovaSyncMeta()
        )
    }

    suspend fun saveWorkspaceSettings(settings: WorkspaceSettings) {
        context.dataStore.edit {
            it[Keys.WORKSPACE_SETTINGS_JSON] = json.encodeToString(settings)
            it[Keys.TRACKER_DARK] = settings.colorMode == AppColorMode.DARK
        }
    }

    suspend fun setTrackerDarkMode(dark: Boolean) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.WORKSPACE_SETTINGS_JSON]?.let { raw ->
                runCatching { json.decodeFromString<WorkspaceSettings>(raw) }.getOrNull()
            } ?: WorkspaceSettings()
            val updated = current.copy(colorMode = if (dark) AppColorMode.DARK else AppColorMode.LIGHT)
            prefs[Keys.WORKSPACE_SETTINGS_JSON] = json.encodeToString(updated)
            prefs[Keys.TRACKER_DARK] = dark
        }
    }

    suspend fun saveTaskCreateDraft(draft: TaskCreateDraft?) {
        context.dataStore.edit {
            if (draft == null || !draft.hasContent()) {
                it.remove(Keys.TASK_CREATE_DRAFT_JSON)
            } else {
                it[Keys.TASK_CREATE_DRAFT_JSON] = json.encodeToString(draft)
            }
        }
    }

    suspend fun savePlanCreateDraft(draft: PlanCreateDraft?) {
        context.dataStore.edit {
            if (draft == null || !draft.hasContent()) {
                it.remove(Keys.PLAN_CREATE_DRAFT_JSON)
            } else {
                it[Keys.PLAN_CREATE_DRAFT_JSON] = json.encodeToString(draft)
            }
        }
    }

    suspend fun saveTableQuickDraft(draft: QuickAddDraft?) {
        context.dataStore.edit {
            if (draft == null || !draft.hasContent()) {
                it.remove(Keys.TABLE_QUICK_DRAFT_JSON)
            } else {
                it[Keys.TABLE_QUICK_DRAFT_JSON] = json.encodeToString(draft)
            }
        }
    }

    suspend fun saveDayQuickDraft(draft: QuickAddDraft?) {
        context.dataStore.edit {
            if (draft == null || !draft.hasContent()) {
                it.remove(Keys.DAY_QUICK_DRAFT_JSON)
            } else {
                it[Keys.DAY_QUICK_DRAFT_JSON] = json.encodeToString(draft)
            }
        }
    }

    suspend fun clearAllDrafts() {
        context.dataStore.edit {
            it.remove(Keys.TASK_CREATE_DRAFT_JSON)
            it.remove(Keys.PLAN_CREATE_DRAFT_JSON)
            it.remove(Keys.TABLE_QUICK_DRAFT_JSON)
            it.remove(Keys.DAY_QUICK_DRAFT_JSON)
        }
    }

    suspend fun saveOAuthConfig(clientId: String, clientSecret: String, mode: OAuthFlowMode) {
        context.dataStore.edit {
            it[Keys.OAUTH_CLIENT_ID] = clientId.replace(Regex("\\s+"), "")
            it[Keys.OAUTH_CLIENT_SECRET] = clientSecret.trim()
            it[Keys.OAUTH_FLOW_MODE] = mode.name
        }
    }

    suspend fun saveOAuthClientId(clientId: String) {
        context.dataStore.edit { it[Keys.OAUTH_CLIENT_ID] = clientId.replace(Regex("\\s+"), "") }
    }

    suspend fun saveSignedInEmail(email: String) {
        context.dataStore.edit { it[Keys.SIGNED_IN_EMAIL] = email.trim() }
    }

    suspend fun saveConnectedSheet(sheetId: String, sheetTitle: String, taskTabTitle: String) {
        context.dataStore.edit {
            it[Keys.SHEET_ID] = sheetId
            it[Keys.SHEET_TITLE] = sheetTitle
            it[Keys.TASK_TAB_TITLE] = taskTabTitle
        }
    }

    suspend fun setSignedOutExplicitly(signedOut: Boolean) {
        context.dataStore.edit { it[Keys.SIGNED_OUT] = signedOut }
    }

    suspend fun saveChoiceLists(lists: ChoiceLists) {
        context.dataStore.edit { it[Keys.CHOICE_LISTS_JSON] = json.encodeToString(lists) }
    }

    suspend fun saveFilterPresets(presets: List<FilterPreset>) {
        context.dataStore.edit { it[Keys.FILTER_PRESETS_JSON] = json.encodeToString(presets) }
    }

    suspend fun setHasUnsyncedTasks(unsynced: Boolean) {
        context.dataStore.edit { it[Keys.UNSYNCED_TASKS] = unsynced }
    }

    suspend fun saveLastSheetValuesJson(valuesJson: String) {
        context.dataStore.edit { it[Keys.LAST_SHEET_VALUES_JSON] = valuesJson }
    }

    suspend fun saveNovaState(activeIndex: Int, untitledSeq: Int, settings: NovaSettings) {
        context.dataStore.edit {
            it[Keys.NOVA_ACTIVE_TAB] = activeIndex
            it[Keys.NOVA_UNTITLED_SEQ] = untitledSeq
            it[Keys.NOVA_THEME] = settings.theme.name
            it[Keys.NOVA_FONT] = settings.font.name
            it[Keys.NOVA_FONT_SIZE] = settings.fontSizeSp
            it[Keys.NOVA_LINE_HEIGHT] = settings.lineHeightMultiplier
            it[Keys.NOVA_TAB_SIZE] = settings.tabSize
            it[Keys.NOVA_WRAP] = settings.wordWrap
            it[Keys.NOVA_GUTTER] = settings.showLineNumbers
            it[Keys.NOVA_CUR_LINE] = settings.highlightCurrentLine
            it[Keys.NOVA_QUICK_BAR] = settings.showQuickBar
            it[Keys.NOVA_AS_DELAY] = settings.autoSaveDelayMs
        }
    }

    suspend fun saveNovaSyncMeta(meta: NovaSyncMeta) {
        context.dataStore.edit {
            it[Keys.NOVA_SYNC_META_JSON] = json.encodeToString(meta)
        }
    }

    suspend fun clearNovaSyncMeta() {
        context.dataStore.edit {
            it.remove(Keys.NOVA_SYNC_META_JSON)
        }
    }

    suspend fun resetNovaSettings() {
        saveNovaState(0, 1, NovaSettings())
    }
}

