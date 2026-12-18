package com.fpi.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import com.fpi.app.ui.theme.ThemeColor

private val Context.dataStore by preferencesDataStore(name = "fpi_settings")

enum class NotificationCategory(val label: String, val description: String) {
    GOALS("Objectifs", "Rappel hebdomadaire de tes objectifs en cours"),
    TRAINING("Entraînements", "Rappel les jours de séance programmée"),
    READINESS("Récupération", "Saisie quotidienne FPI Physical Readiness"),
    HYDRATION("Hydratation", "Un rappel par jour d'entraînement ou de match"),
    PROGRESS("Bilans de progression", "Bilan FPI Progress Index chaque lundi"),
}

data class AppSettings(
    val onboarded: Boolean = false,
    val notifications: Map<NotificationCategory, Boolean> = NotificationCategory.entries.associateWith { true },
    val privacyAccepted: Boolean = false,
)

class SettingsStore(private val context: Context) {
    private val ONBOARDED = booleanPreferencesKey("onboarded")
    private val PRIVACY = booleanPreferencesKey("privacy_accepted")
    private fun notifKey(c: NotificationCategory) = booleanPreferencesKey("notif_${c.name}")

    val settings: Flow<AppSettings> = context.dataStore.data.map { p: Preferences ->
        AppSettings(
            onboarded = p[ONBOARDED] ?: false,
            notifications = NotificationCategory.entries.associateWith { p[notifKey(it)] ?: true },
            privacyAccepted = p[PRIVACY] ?: false,
        )
    }

    suspend fun setOnboarded(v: Boolean) = context.dataStore.edit { it[ONBOARDED] = v }
    suspend fun setPrivacyAccepted(v: Boolean) = context.dataStore.edit { it[PRIVACY] = v }
    suspend fun setNotification(c: NotificationCategory, v: Boolean) = context.dataStore.edit { it[notifKey(c)] = v }
    suspend fun clear() = context.dataStore.edit { it.clear() }

    // ---- Couleurs personnalisées : « DEEP=FF123D2B;PRIMARY=… » (seules les couleurs modifiées sont stockées)
    private val THEME = stringPreferencesKey("theme_colors")

    val themeColors: Flow<Map<ThemeColor, Long>> = context.dataStore.data.map { p -> decodeColors(p[THEME]) }

    suspend fun setThemeColor(c: ThemeColor, argb: Long?) = context.dataStore.edit { p ->
        val m = decodeColors(p[THEME]).toMutableMap()
        if (argb == null || argb == c.default) m.remove(c) else m[c] = argb
        p[THEME] = encodeColors(m)
    }

    suspend fun setThemeColors(values: Map<ThemeColor, Long>) = context.dataStore.edit { it[THEME] = encodeColors(values.filter { (c, v) -> v != c.default }) }

    private fun encodeColors(m: Map<ThemeColor, Long>) = m.entries.joinToString(";") { "${it.key.name}=${java.lang.Long.toHexString(it.value and 0xFFFFFFFFL)}" }

    private fun decodeColors(s: String?): Map<ThemeColor, Long> = s.orEmpty().split(";").mapNotNull { part ->
        val (k, v) = part.split("=").takeIf { it.size == 2 } ?: return@mapNotNull null
        val c = ThemeColor.entries.firstOrNull { it.name == k } ?: return@mapNotNull null
        v.toLongOrNull(16)?.let { c to it }
    }.toMap()
}
