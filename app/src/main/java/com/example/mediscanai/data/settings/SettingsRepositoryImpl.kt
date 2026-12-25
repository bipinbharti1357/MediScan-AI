package com.example.mediscanai.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.mediscanai.domain.model.AppSettings
import com.example.mediscanai.domain.model.ThemeMode
import com.example.mediscanai.domain.repository.SettingsRepository
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

class SettingsRepositoryImpl @Inject constructor(
    private val store: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map(::read)

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        store.edit { p ->
            val s = transform(read(p))
            p[ONBOARDED] = s.onboardingComplete
            p[THEME] = s.themeMode.name
            p[ENHANCE] = s.enhanceImages
            p[KEEP_PAGES] = s.keepPageImages
            p[BLOCK_SCREENSHOTS] = s.blockScreenshots
            if (s.activePersonId == null) p.remove(ACTIVE_PERSON) else p[ACTIVE_PERSON] = s.activePersonId
        }
    }

    private fun read(p: Preferences): AppSettings = AppSettings().let { d ->
        AppSettings(
            onboardingComplete = p[ONBOARDED] ?: d.onboardingComplete,
            themeMode = ThemeMode.entries.find { it.name == p[THEME] } ?: d.themeMode,
            enhanceImages = p[ENHANCE] ?: d.enhanceImages,
            keepPageImages = p[KEEP_PAGES] ?: d.keepPageImages,
            blockScreenshots = p[BLOCK_SCREENSHOTS] ?: d.blockScreenshots,
            activePersonId = p[ACTIVE_PERSON],
        )
    }

    private companion object {
        val ONBOARDED = booleanPreferencesKey("onboarding_complete")
        val THEME = stringPreferencesKey("theme_mode")
        val ENHANCE = booleanPreferencesKey("enhance_images")
        val KEEP_PAGES = booleanPreferencesKey("keep_page_images")
        val BLOCK_SCREENSHOTS = booleanPreferencesKey("block_screenshots")
        val ACTIVE_PERSON = longPreferencesKey("active_person_id")
    }
}
