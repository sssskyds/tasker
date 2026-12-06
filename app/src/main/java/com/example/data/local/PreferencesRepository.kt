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
import com.example.model.ChoiceLists
import com.example.model.FilterPreset
import com.example.model.NovaFont
import com.example.model.NovaSettings
import com.example.model.NovaTheme
import com.example.model.OAuthFlowMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tracker_prefs")

data class StoredAppPreferences(
    val trackerDarkMode: Boolean = false,
    val oauthClientId: String = "",
    val oauthClientSecret: String = "",
    val oauthFlowMode: OAuthFlowMode = OAuthFlowMode.ANDROID_CUSTOM_URI,
    val signedInEmail: String = "",
    val connectedSheetId: String = "",
    val connectedSheetTitle: String = "",
    val connectedTaskTabTitle: String = "Task Log",
    val signedOutExplicitly: Boolean = false,
    val choiceLists: ChoiceLists = ChoiceLists(),
    val filterPresets: List<FilterPreset> = emptyList(),
    val lastSyncedSheetValuesJson: String = "",
    val novaActiveTabIndex: Int = 0,
    val novaUntitledSeq: Int = 1,
    val novaSettings: NovaSettings = NovaSettings()
)

class PreferencesRepository(
    private val context: Context,
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    private object Keys {
        val TRACKER_DARK = booleanPreferencesKey("tracker_dark")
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
        val NOVA_AS_DELAY = longPreferencesKey("nova_as_delay")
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
        } ?: OAuthFlowMode.ANDROID_CUSTOM_URI

        StoredAppPreferences(
            trackerDarkMode = prefs[Keys.TRACKER_DARK] ?: false,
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
                autoSaveDelayMs = prefs[Keys.NOVA_AS_DELAY] ?: 1000L
            )
        )
    }

    suspend fun setTrackerDarkMode(dark: Boolean) {
        context.dataStore.edit { it[Keys.TRACKER_DARK] = dark }
    }

    suspend fun saveOAuthConfig(clientId: String, clientSecret: String, mode: OAuthFlowMode) {
        context.dataStore.edit {
            it[Keys.OAUTH_CLIENT_ID] = clientId.trim()
            it[Keys.OAUTH_CLIENT_SECRET] = clientSecret.trim()
            it[Keys.OAUTH_FLOW_MODE] = mode.name
        }
    }

    suspend fun saveOAuthClientId(clientId: String) {
        context.dataStore.edit { it[Keys.OAUTH_CLIENT_ID] = clientId.trim() }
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
            it[Keys.NOVA_AS_DELAY] = settings.autoSaveDelayMs
        }
    }

    suspend fun resetNovaSettings() {
        saveNovaState(0, 1, NovaSettings())
    }
}
