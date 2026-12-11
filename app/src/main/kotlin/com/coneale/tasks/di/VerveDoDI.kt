package com.coneale.tasks.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.room3.Room
import com.coneale.tasks.constants.Constants
import com.coneale.tasks.logic.SettingsRepository
import com.coneale.tasks.logic.TaskRepository
import com.coneale.tasks.logic.database.TaskDao
import com.coneale.tasks.logic.database.TaskDatabase
import com.coneale.tasks.logic.datastore.DataStoreManager
import com.coneale.tasks.ui.activities.MainViewModel
import com.coneale.tasks.ui.pages.editor.EditorViewModel
import com.coneale.tasks.ui.pages.overview.OverviewViewModel
import com.coneale.tasks.ui.pages.settings.SettingsAppearanceViewModel
import com.coneale.tasks.ui.pages.settings.SettingsDataCategoryViewModel
import com.coneale.tasks.ui.pages.settings.SettingsDataViewModel
import com.coneale.tasks.ui.pages.settings.SettingsInterfaceInteractionViewModel
import com.coneale.tasks.ui.pages.tasks.TaskViewModel
import com.coneale.tasks.utils.ConfettiController
import com.coneale.tasks.utils.dataStore
import com.jsoizo.kotlincsv.csvWriter
import com.jsoizo.kotlincsv.writer.CsvWriter
import com.jsoizo.kotlincsv.writer.WriteQuoteMode
import kotlinx.serialization.json.Json
import org.koin.android.ext.koin.androidApplication
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

object VerveDoDI {
    val singleInstanceModule = module {
        singleOf(::ConfettiController)
        single<CsvWriter> { csvWriter { quoteMode = WriteQuoteMode.ALL } }
        single<Json> { Json { ignoreUnknownKeys = true } }
    }

    val databaseModule = module {
        single<TaskDatabase> {
            Room.databaseBuilder(
                context = androidApplication(),
                klass = TaskDatabase::class.java,
                name = Constants.DB_NAME
            )
                .addMigrations(
                    TaskDatabase.MIGRATION_2_3,
                    TaskDatabase.MIGRATION_3_4,
                    TaskDatabase.MIGRATION_4_5,
                    TaskDatabase.MIGRATION_5_6
                )
                .fallbackToDestructiveMigration(false)
                .build()
        }
        single<TaskDao> { get<TaskDatabase>().taskDao() }
        singleOf(::TaskRepository)
        singleOf(::SettingsRepository)
    }

    val datastoreModule = module {
        single<DataStore<Preferences>> { androidApplication().dataStore }
        singleOf(::DataStoreManager)
    }

    val viewModelModule = module {
        viewModelOf(::MainViewModel)
        viewModelOf(::OverviewViewModel)
        viewModelOf(::TaskViewModel)
        viewModel<EditorViewModel> { params ->
            EditorViewModel(
                initialTask = params.getOrNull(),
                taskRepository = get(),
                settingsRepository = get(),
                confettiController = get()
            )
        }
        viewModelOf(::SettingsAppearanceViewModel)
        viewModelOf(::SettingsDataViewModel)
        viewModelOf(::SettingsDataCategoryViewModel)
        viewModelOf(::SettingsInterfaceInteractionViewModel)
    }

    val allModules = listOf(
        singleInstanceModule,
        databaseModule,
        datastoreModule,
        viewModelModule
    )
}
