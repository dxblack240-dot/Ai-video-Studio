package com.aistudio.aivideostudio.data

import android.content.Context
import com.aistudio.aivideostudio.data.local.AppDatabase
import com.aistudio.aivideostudio.data.repository.DataStorePreferencesRepository
import com.aistudio.aivideostudio.data.repository.RoomProjectRepository
import com.aistudio.aivideostudio.data.repository.RoomStyleRepository
import com.aistudio.aivideostudio.domain.repository.PreferencesRepository
import com.aistudio.aivideostudio.domain.repository.ProjectRepository
import com.aistudio.aivideostudio.domain.repository.StyleRepository

class DataContainer(context: Context) {
    private val appContext = context.applicationContext
    private val db by lazy { AppDatabase.getInstance(appContext) }

    val projectRepository: ProjectRepository by lazy {
        RoomProjectRepository(db.projectDao())
    }

    val styleRepository: StyleRepository by lazy {
        RoomStyleRepository(db.filmStyleDao())
    }

    val preferencesRepository: PreferencesRepository by lazy {
        DataStorePreferencesRepository(appContext)
    }
}
