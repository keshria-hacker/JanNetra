package app.jannetra.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.store: DataStore<Preferences> by preferencesDataStore(name = "jannetra")

object Keys {
    val onboarded = booleanPreferencesKey("onboarded")
    val alias = stringPreferencesKey("alias")
    val theme = stringPreferencesKey("theme")
    val home = stringPreferencesKey("home")
    val readAlerts = stringSetPreferencesKey("readAlerts")
    val saved = stringSetPreferencesKey("saved")
    val follow = stringSetPreferencesKey("follow")
    val confirmed = stringSetPreferencesKey("confirmed")
    val blockShots = booleanPreferencesKey("blockShots")
    val bigText = booleanPreferencesKey("bigText")
    val autoUpdate = booleanPreferencesKey("githubStartupCheck")
    val autoHide = booleanPreferencesKey("autoHide")
    val draft = stringPreferencesKey("draft")
}

data class UserPrefs(
    val onboarded: Boolean = false,
    val alias: String = "",
    val theme: String = "auto",
    val home: String = NO_PLACE,
    val readAlerts: Set<String> = emptySet(),
    val saved: Set<String> = emptySet(),
    val follow: Set<String> = emptySet(),
    val confirmed: Set<String> = emptySet(),
    val blockShots: Boolean = true,
    val bigText: Boolean = false,
    val autoUpdate: Boolean = false,
    val autoHide: Boolean = false,
)

class PrefsStore(private val ctx: Context) {
    val flow: Flow<UserPrefs> = ctx.store.data.map { p ->
        UserPrefs(
            onboarded = p[Keys.onboarded] ?: false,
            alias = p[Keys.alias] ?: "",
            theme = p[Keys.theme] ?: "auto",
            home = p[Keys.home] ?: NO_PLACE,
            readAlerts = p[Keys.readAlerts].orEmpty(),
            saved = p[Keys.saved] ?: emptySet(),
            follow = p[Keys.follow] ?: emptySet(),
            confirmed = p[Keys.confirmed] ?: emptySet(),
            blockShots = p[Keys.blockShots] ?: true,
            bigText = p[Keys.bigText] ?: false,
            autoUpdate = p[Keys.autoUpdate] ?: false,
            autoHide = p[Keys.autoHide] ?: false,
        )
    }

    suspend fun draft(): String = ctx.store.data.first()[Keys.draft] ?: ""

    suspend fun edit(block: MutablePreferences.() -> Unit) {
        ctx.store.edit { it.block() }
    }
}
