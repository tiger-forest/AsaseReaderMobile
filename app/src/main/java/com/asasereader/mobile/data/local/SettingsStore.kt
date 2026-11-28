package com.asasereader.mobile.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.asasereader.mobile.data.model.ReaderStyle
import com.asasereader.mobile.data.model.RestorePolicy
import com.asasereader.mobile.data.model.ShelfSource
import com.asasereader.mobile.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "asase_settings")

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val readerStyle: ReaderStyle = ReaderStyle.STANDARD,
    val restorePolicy: RestorePolicy = RestorePolicy.CLEAR_AND_PULL,
    val shelfSource: ShelfSource = ShelfSource.APP_WEBDAV,
    val localShelfPath: String = "",
    val webdavUrl: String = "",
    val webdavUsername: String = "",
    val lastSyncTime: String = "",
    val lastSyncSummary: String = ""
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val READER_STYLE = stringPreferencesKey("reader_style")
        val RESTORE_POLICY = stringPreferencesKey("restore_policy")
        val SHELF_SOURCE = stringPreferencesKey("shelf_source")
        val LOCAL_SHELF_PATH = stringPreferencesKey("local_shelf_path")
        val WEBDAV_URL = stringPreferencesKey("webdav_url")
        val WEBDAV_USER = stringPreferencesKey("webdav_user")
        val LAST_SYNC_TIME = stringPreferencesKey("last_sync_time")
        val LAST_SYNC_SUMMARY = stringPreferencesKey("last_sync_summary")
    }

    private val secretPrefs: SharedPreferences by lazy {
        runCatching {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "asase_webdav_secrets",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrElse {
            context.getSharedPreferences("asase_webdav_secrets_fallback", Context.MODE_PRIVATE)
        }
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            readerStyle = prefs[Keys.READER_STYLE]?.let { runCatching { ReaderStyle.valueOf(it) }.getOrNull() }
                ?: ReaderStyle.STANDARD,
            restorePolicy = prefs[Keys.RESTORE_POLICY]?.let {
                runCatching { RestorePolicy.valueOf(it) }.getOrNull()
            } ?: RestorePolicy.CLEAR_AND_PULL,
            shelfSource = prefs[Keys.SHELF_SOURCE]?.let {
                runCatching { ShelfSource.valueOf(it) }.getOrNull()
            } ?: ShelfSource.APP_WEBDAV,
            localShelfPath = prefs[Keys.LOCAL_SHELF_PATH].orEmpty(),
            webdavUrl = prefs[Keys.WEBDAV_URL].orEmpty(),
            webdavUsername = prefs[Keys.WEBDAV_USER].orEmpty(),
            lastSyncTime = prefs[Keys.LAST_SYNC_TIME].orEmpty(),
            lastSyncSummary = prefs[Keys.LAST_SYNC_SUMMARY].orEmpty()
        )
    }

    fun getWebDavPassword(): String = secretPrefs.getString("webdav_password", "").orEmpty()

    fun saveWebDavPassword(password: String) {
        secretPrefs.edit().putString("webdav_password", password).apply()
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setReaderStyle(style: ReaderStyle) {
        context.dataStore.edit { it[Keys.READER_STYLE] = style.name }
    }

    suspend fun setRestorePolicy(policy: RestorePolicy) {
        context.dataStore.edit { it[Keys.RESTORE_POLICY] = policy.name }
    }

    suspend fun setShelfSource(source: ShelfSource) {
        context.dataStore.edit { it[Keys.SHELF_SOURCE] = source.name }
    }

    suspend fun setLocalShelfPath(path: String) {
        context.dataStore.edit { it[Keys.LOCAL_SHELF_PATH] = path.trim() }
    }

    suspend fun saveWebDavConfig(url: String, username: String, password: String) {
        saveWebDavPassword(password)
        context.dataStore.edit {
            it[Keys.WEBDAV_URL] = url.trim()
            it[Keys.WEBDAV_USER] = username.trim()
        }
    }

    suspend fun recordSyncResult(time: String, summary: String) {
        context.dataStore.edit {
            it[Keys.LAST_SYNC_TIME] = time
            it[Keys.LAST_SYNC_SUMMARY] = summary
        }
    }
}
