package com.finora.app.data.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "finora_session")

@Singleton
class SessionStore @Inject constructor(@ApplicationContext context: Context) {

    private val store = context.dataStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Read once at start-up so the first frame already knows whether the user is signed in. */
    private val initial: Preferences = runBlocking { store.data.first() }

    val token: StateFlow<String?> = store.data.map { it[TOKEN] }
        .stateIn(scope, SharingStarted.Eagerly, initial[TOKEN])

    val year: StateFlow<String> = store.data.map { it[YEAR] ?: TaxYears.DEFAULT }
        .stateIn(scope, SharingStarted.Eagerly, initial[YEAR] ?: TaxYears.DEFAULT)

    val hideAmounts: Flow<Boolean> = store.data.map { it[HIDE_AMOUNTS] ?: false }

    val displayName: Flow<String?> = store.data.map { it[NAME] }

    /** Per device, and kept on sign-out, so the tour only starts by itself the first time. */
    val tourSeen: StateFlow<Boolean> = store.data.map { it[TOUR_SEEN] ?: false }
        .stateIn(scope, SharingStarted.Eagerly, initial[TOUR_SEEN] ?: false)

    val advisorTourSeen: StateFlow<Boolean> = store.data.map { it[ADVISOR_TOUR_SEEN] ?: false }
        .stateIn(scope, SharingStarted.Eagerly, initial[ADVISOR_TOUR_SEEN] ?: false)

    /** Per device and kept on sign-out: SYSTEM, LIGHT or DARK. */
    val themeMode: StateFlow<String> = store.data.map { it[THEME_MODE] ?: "SYSTEM" }
        .stateIn(scope, SharingStarted.Eagerly, initial[THEME_MODE] ?: "SYSTEM")

    /** Per device and kept on sign-out: one of the theme's accent names, GREEN by default. */
    val accent: StateFlow<String> = store.data.map { it[ACCENT] ?: "GREEN" }
        .stateIn(scope, SharingStarted.Eagerly, initial[ACCENT] ?: "GREEN")

    suspend fun setThemeMode(mode: String) {
        store.edit { it[THEME_MODE] = mode }
    }

    suspend fun setAccent(accent: String) {
        store.edit { it[ACCENT] = accent }
    }

    suspend fun signIn(token: String, name: String?) {
        store.edit {
            it[TOKEN] = token
            if (name != null) it[NAME] = name else it.remove(NAME)
        }
    }

    private val _notice = MutableStateFlow<String?>(null)

    /** One-off message for the sign-in screen, e.g. why the user was signed out. Not persisted. */
    val notice: StateFlow<String?> = _notice

    fun setNotice(message: String?) {
        _notice.value = message
    }

    /** [notice] is shown on the sign-in screen, which the app opens instead of the welcome screen. */
    suspend fun signOut(notice: String? = null) {
        _notice.value = notice
        store.edit {
            it.remove(TOKEN)
            it.remove(NAME)
        }
    }

    suspend fun setName(name: String?) {
        store.edit { if (name != null) it[NAME] = name else it.remove(NAME) }
    }

    suspend fun setYear(year: String) {
        store.edit { it[YEAR] = year }
    }

    suspend fun setHideAmounts(hide: Boolean) {
        store.edit { it[HIDE_AMOUNTS] = hide }
    }

    suspend fun setTourSeen() {
        store.edit { it[TOUR_SEEN] = true }
    }

    suspend fun setAdvisorTourSeen() {
        store.edit { it[ADVISOR_TOUR_SEEN] = true }
    }

    private companion object {
        val TOKEN = stringPreferencesKey("token")
        val NAME = stringPreferencesKey("name")
        val YEAR = stringPreferencesKey("year")
        val HIDE_AMOUNTS = booleanPreferencesKey("hide_amounts")
        val TOUR_SEEN = booleanPreferencesKey("tour_seen")
        val ADVISOR_TOUR_SEEN = booleanPreferencesKey("advisor_tour_seen")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT = stringPreferencesKey("accent")
    }
}

object TaxYears {
    const val DEFAULT = "fy2025-26"
    val ALL = listOf("fy2023-24", "fy2024-25", "fy2025-26", "ty2026-27")

    fun label(year: String): String = when {
        year.startsWith("fy") -> "FY " + year.removePrefix("fy")
        year.startsWith("ty") -> "TY " + year.removePrefix("ty")
        else -> year
    }

    /** First calendar year of the tax year, e.g. 2024 for fy2024-25. */
    fun startYear(year: String): Int = year.drop(2).take(4).toIntOrNull() ?: 2025

    /** "Apr 2024 – Mar 2025" for fy2024-25. */
    fun period(year: String): String = startYear(year).let { "Apr $it – Mar ${it + 1}" }

    /** Employers issue Form 16 by 15 June after the year ends. */
    fun form16Month(year: String): String = "June ${startYear(year) + 1}"

    /** True while the year has not ended, so no Form 16 exists for it yet. */
    fun inProgress(year: String, today: LocalDate = LocalDate.now()): Boolean =
        today.isBefore(LocalDate.of(startYear(year) + 1, 4, 1))

    /** The known year that contains [date] (yyyy-mm-dd), if any. */
    fun forDate(date: String): String? {
        val day = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
        val start = if (day.monthValue >= 4) day.year else day.year - 1
        return ALL.firstOrNull { startYear(it) == start }
    }
}
