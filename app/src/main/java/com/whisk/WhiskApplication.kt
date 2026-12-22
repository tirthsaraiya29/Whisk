package com.whisk

import android.app.Application
import com.whisk.ai.LocalGemmaManager
import com.whisk.data.local.PreferencesManager
import com.whisk.data.local.SecureStorageManager
import com.whisk.data.local.WhiskDatabase
import com.whisk.data.rag.embedding.EmbeddingModelManager
import com.whisk.data.rag.repository.IndexingRepository
import com.whisk.data.rag.repository.VectorRepository
import com.whisk.data.repository.NotesRepository
import com.whisk.tasks.TaskSchedulerManager
import com.whisk.vault.EnhancedMultiVaultManager

class WhiskApplication : Application() {

    lateinit var database: WhiskDatabase
        private set

    lateinit var preferencesManager: PreferencesManager
        private set

    lateinit var multiVaultManager: EnhancedMultiVaultManager
        private set

    lateinit var secureStorageManager: SecureStorageManager
        private set

    lateinit var localGemmaManager: LocalGemmaManager
        private set

    lateinit var notesRepository: NotesRepository
        private set

    lateinit var vectorRepository: VectorRepository
        private set

    lateinit var indexingRepository: IndexingRepository
        private set

    lateinit var embeddingModelManager: EmbeddingModelManager
        private set

    lateinit var taskSchedulerManager: TaskSchedulerManager
        private set

    lateinit var appUpdateManager: com.whisk.data.update.AppUpdateManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        database = WhiskDatabase.getDatabase(this)
        preferencesManager = PreferencesManager(this)
        multiVaultManager = EnhancedMultiVaultManager(preferencesManager)
        secureStorageManager = SecureStorageManager(this)
        localGemmaManager = LocalGemmaManager(this)
        taskSchedulerManager = TaskSchedulerManager(this)

        vectorRepository = VectorRepository(database.documentChunkDao(), database.embeddingVectorDao(), database)
        indexingRepository = IndexingRepository(database.indexingStateDao(), database.documentChunkDao())
        embeddingModelManager = EmbeddingModelManager(this)

        notesRepository = NotesRepository(
            database.noteDao(),
            database.folderDao(),
            database.taskDao(),
            vectorRepository,
            indexingRepository,
            taskSchedulerManager,
            multiVaultManager,
        )
        appUpdateManager = com.whisk.data.update.AppUpdateManager(this, preferencesManager)
    }

    companion object {
        lateinit var instance: WhiskApplication
            private set
    }
}
