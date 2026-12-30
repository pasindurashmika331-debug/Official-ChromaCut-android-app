package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore by preferencesDataStore(name = "chromacut_prefs")

data class StudioPreferences(
    val isDarkTheme: Boolean = true,
    val autoSaveEnabled: Boolean = true,
    val snapToGrid: Boolean = true,
    val defaultPhotoFormat: PhotoExportFormat = PhotoExportFormat.JPEG,
    val defaultPhotoQuality: Int = 92,
    val defaultVideoResolution: VideoResolutionOption = VideoResolutionOption.R1080P,
    val defaultVideoFps: Int = 30,
)

class PreferencesManager(private val context: Context) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val AUTO_SAVE = booleanPreferencesKey("auto_save")
        val SNAP_TO_GRID = booleanPreferencesKey("snap_to_grid")
        val PHOTO_FORMAT = stringPreferencesKey("photo_format")
        val PHOTO_QUALITY = intPreferencesKey("photo_quality")
        val VIDEO_RES = stringPreferencesKey("video_res")
        val VIDEO_FPS = intPreferencesKey("video_fps")
    }

    val preferences: Flow<StudioPreferences> = context.studioDataStore.data.map { p ->
        StudioPreferences(
            isDarkTheme = p[Keys.DARK_THEME] ?: true,
            autoSaveEnabled = p[Keys.AUTO_SAVE] ?: true,
            snapToGrid = p[Keys.SNAP_TO_GRID] ?: true,
            defaultPhotoFormat = PhotoExportFormat.entries.firstOrNull {
                it.name == p[Keys.PHOTO_FORMAT]
            } ?: PhotoExportFormat.JPEG,
            defaultPhotoQuality = p[Keys.PHOTO_QUALITY] ?: 92,
            defaultVideoResolution = VideoResolutionOption.entries.firstOrNull {
                it.name == p[Keys.VIDEO_RES]
            } ?: VideoResolutionOption.R1080P,
            defaultVideoFps = p[Keys.VIDEO_FPS] ?: 30,
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setAutoSave(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.AUTO_SAVE] = enabled }
    }

    suspend fun setSnapToGrid(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.SNAP_TO_GRID] = enabled }
    }

    suspend fun setDefaultPhotoFormat(format: PhotoExportFormat) {
        context.studioDataStore.edit { it[Keys.PHOTO_FORMAT] = format.name }
    }

    suspend fun setDefaultPhotoQuality(quality: Int) {
        context.studioDataStore.edit { it[Keys.PHOTO_QUALITY] = quality.coerceIn(10, 100) }
    }

    suspend fun setDefaultVideoResolution(res: VideoResolutionOption) {
        context.studioDataStore.edit { it[Keys.VIDEO_RES] = res.name }
    }

    suspend fun setDefaultVideoFps(fps: Int) {
        context.studioDataStore.edit { it[Keys.VIDEO_FPS] = fps }
    }
}
