package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.mtzSettingsStore by preferencesDataStore(name = "mtz_settings")

/**
 * Persists client-side analytical preferences with Jetpack DataStore.
 */
class SettingsDataStore(private val context: Context) {

    private object Keys {
        val DEFAULT_HALF_RANGE = doublePreferencesKey("default_half_range")
        val SNAP_THRESHOLD = doublePreferencesKey("snap_threshold_world")
        val COLLISION_TOLERANCE = doublePreferencesKey("collision_tolerance")
        val SHOW_LABELS = booleanPreferencesKey("show_coordinate_labels")
        val SHOW_GRID = booleanPreferencesKey("show_grid_by_default")
        val EXPORT_WIDTH = intPreferencesKey("export_width_px")
        val EXPORT_HEIGHT = intPreferencesKey("export_height_px")
        val AUTO_SAVE = booleanPreferencesKey("auto_save_enabled")
    }

    val settingsFlow: Flow<AppSettings> = context.mtzSettingsStore.data.map { prefs ->
        AppSettings(
            defaultHalfRange = prefs[Keys.DEFAULT_HALF_RANGE] ?: 20.0,
            snapThresholdWorld = prefs[Keys.SNAP_THRESHOLD] ?: 0.85,
            collisionTolerance = prefs[Keys.COLLISION_TOLERANCE] ?: 0.12,
            showCoordinateLabels = prefs[Keys.SHOW_LABELS] ?: true,
            showGridByDefault = prefs[Keys.SHOW_GRID] ?: true,
            exportWidthPx = prefs[Keys.EXPORT_WIDTH] ?: 2400,
            exportHeightPx = prefs[Keys.EXPORT_HEIGHT] ?: 1600,
            autoSaveEnabled = prefs[Keys.AUTO_SAVE] ?: true
        )
    }

    suspend fun updateSettings(settings: AppSettings) {
        context.mtzSettingsStore.edit { prefs ->
            prefs[Keys.DEFAULT_HALF_RANGE] = settings.defaultHalfRange.coerceIn(5.0, 100.0)
            prefs[Keys.SNAP_THRESHOLD] = settings.snapThresholdWorld.coerceIn(0.1, 5.0)
            prefs[Keys.COLLISION_TOLERANCE] = settings.collisionTolerance.coerceIn(0.01, 1.0)
            prefs[Keys.SHOW_LABELS] = settings.showCoordinateLabels
            prefs[Keys.SHOW_GRID] = settings.showGridByDefault
            prefs[Keys.EXPORT_WIDTH] = settings.exportWidthPx.coerceIn(1200, 4000)
            prefs[Keys.EXPORT_HEIGHT] = settings.exportHeightPx.coerceIn(800, 3000)
            prefs[Keys.AUTO_SAVE] = settings.autoSaveEnabled
        }
    }
}
