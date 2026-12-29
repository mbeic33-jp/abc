package com.example.di

import android.content.Context
import com.example.data.ExportManager
import com.example.data.ImageManager
import com.example.data.MtzDatabase
import com.example.data.ProjectRepository
import com.example.data.SettingsDataStore

/**
 * Manual dependency container for clean constructor injection across repositories,
 * image management, export, and settings without annotation-processor overhead.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: MtzDatabase = MtzDatabase.getInstance(appContext)
    val imageManager: ImageManager = ImageManager(appContext)
    val projectRepository: ProjectRepository = ProjectRepository(
        dao = database.projectDao(),
        imageManager = imageManager
    )
    val settingsDataStore: SettingsDataStore = SettingsDataStore(appContext)
    val exportManager: ExportManager = ExportManager(
        context = appContext,
        imageManager = imageManager
    )
}
