package com.whisk.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

import com.whisk.data.local.rag.DocumentChunkDao
import com.whisk.data.local.rag.DocumentChunkEntity
import com.whisk.data.local.rag.EmbeddingVectorDao
import com.whisk.data.local.rag.EmbeddingVectorEntity
import com.whisk.data.local.rag.IndexingStateDao
import com.whisk.data.local.rag.IndexingStateEntity

@Database(
    entities = [
        NoteEntity::class,
        FtsNoteEntity::class,
        FolderEntity::class,
        CanvasEntity::class,
        TaskEntity::class,
        ChatSessionEntity::class,
        ChatMessageEntity::class,
        PropertyDefinitionEntity::class,
        NotePropertyValueEntity::class,
        ObjectTypeDefinitionEntity::class,
        ObjectRelationshipEntity::class,
        DatabaseViewEntity::class,
        DailyNoteMetadataEntity::class,
        ActivityEventEntity::class,
        DocumentChunkEntity::class,
        EmbeddingVectorEntity::class,
        IndexingStateEntity::class,
    ],
    version = 16,
    exportSchema = true,
)
abstract class WhiskDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun folderDao(): FolderDao
    abstract fun canvasDao(): CanvasDao
    abstract fun taskDao(): TaskDao
    abstract fun chatDao(): ChatDao
    abstract fun propertyDao(): PropertyDao
    abstract fun objectTypeDao(): ObjectTypeDao
    abstract fun relationshipDao(): RelationshipDao
    abstract fun databaseViewDao(): DatabaseViewDao
    abstract fun dailyNoteDao(): DailyNoteDao
    abstract fun activityEventDao(): ActivityEventDao
    abstract fun documentChunkDao(): DocumentChunkDao
    abstract fun embeddingVectorDao(): EmbeddingVectorDao
    abstract fun indexingStateDao(): IndexingStateDao

    companion object {
        @Volatile
        private var INSTANCE: WhiskDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN aliases TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE notes ADD COLUMN status TEXT DEFAULT 'DRAFT'")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS `notes_fts` USING fts4(`id`, `title`, `body`, `tags`, content=`notes`) ")
                db.execSQL("CREATE TRIGGER IF NOT EXISTS notes_ai AFTER INSERT ON notes BEGIN INSERT INTO notes_fts(rowid, id, title, body, tags) VALUES (new.rowid, new.id, new.title, new.body, new.tags); END;")
                db.execSQL("CREATE TRIGGER IF NOT EXISTS notes_ad AFTER DELETE ON notes BEGIN INSERT INTO notes_fts(notes_fts, rowid, id, title, body, tags) VALUES('delete', old.rowid, old.id, old.title, old.body, old.tags); END;")
                db.execSQL("CREATE TRIGGER IF NOT EXISTS notes_au AFTER UPDATE ON notes BEGIN INSERT INTO notes_fts(notes_fts, rowid, id, title, body, tags) VALUES('delete', old.rowid, old.id, old.title, old.body, old.tags); INSERT INTO notes_fts(rowid, id, title, body, tags) VALUES (new.rowid, new.id, new.title, new.body, new.tags); END;")
                db.execSQL("INSERT INTO `notes_fts`(`notes_fts`) VALUES('rebuild')")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chat_sessions` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `provider` TEXT,
                        `model` TEXT,
                        `contextRef` TEXT,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_sessions_timestamp` ON `chat_sessions` (`timestamp`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chat_messages` (
                        `id` TEXT NOT NULL,
                        `sessionId` TEXT NOT NULL,
                        `role` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `contextPreview` TEXT,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`sessionId`) REFERENCES `chat_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_sessionId` ON `chat_messages` (`sessionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_timestamp` ON `chat_messages` (`timestamp`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `property_definitions` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `description` TEXT,
                        `optionsJson` TEXT,
                        `position` INTEGER NOT NULL,
                        `isArchived` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `note_property_values` (
                        `id` TEXT NOT NULL,
                        `noteId` TEXT NOT NULL,
                        `propertyDefinitionId` TEXT NOT NULL,
                        `textValue` TEXT,
                        `numberValue` REAL,
                        `booleanValue` INTEGER,
                        `listValueJson` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`propertyDefinitionId`) REFERENCES `property_definitions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )

                db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_property_values_noteId` ON `note_property_values` (`noteId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_property_values_propertyDefinitionId` ON `note_property_values` (`propertyDefinitionId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_note_property_values_noteId_propertyDefinitionId` ON `note_property_values` (`noteId`, `propertyDefinitionId`)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN typeId TEXT NOT NULL DEFAULT 'note'")
                db.execSQL("ALTER TABLE notes ADD COLUMN description TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE notes ADD COLUMN icon TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE notes ADD COLUMN coverImage TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_typeId` ON `notes` (`typeId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `object_type_definitions` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT,
                        `icon` TEXT,
                        `isBuiltIn` INTEGER NOT NULL,
                        `configurationJson` TEXT,
                        `position` INTEGER NOT NULL,
                        `isArchived` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `object_relationships` (
                        `id` TEXT NOT NULL,
                        `sourceObjectId` TEXT NOT NULL,
                        `targetObjectId` TEXT NOT NULL,
                        `relationshipType` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`sourceObjectId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`targetObjectId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )

                db.execSQL("CREATE INDEX IF NOT EXISTS `index_object_relationships_sourceObjectId` ON `object_relationships` (`sourceObjectId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_object_relationships_targetObjectId` ON `object_relationships` (`targetObjectId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_object_relationships_source_target_type` ON `object_relationships` (`sourceObjectId`, `targetObjectId`, `relationshipType`)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `database_views` (
                        `id` TEXT NOT NULL,
                        `targetTypeId` TEXT,
                        `name` TEXT NOT NULL,
                        `viewType` TEXT NOT NULL,
                        `visiblePropertiesJson` TEXT,
                        `filterConfigJson` TEXT,
                        `sortConfigJson` TEXT,
                        `groupPropertyId` TEXT,
                        `datePropertyId` TEXT,
                        `cardSize` TEXT NOT NULL,
                        `position` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_note_metadata` (
                        `noteId` TEXT NOT NULL,
                        `dateKey` TEXT NOT NULL,
                        `timezone` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`noteId`),
                        FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )

                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_daily_note_metadata_dateKey` ON `daily_note_metadata` (`dateKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_daily_note_metadata_noteId` ON `daily_note_metadata` (`noteId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `activity_events` (
                        `id` TEXT NOT NULL,
                        `eventType` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `dateKey` TEXT NOT NULL,
                        `relatedObjectId` TEXT,
                        `relatedObjectTitle` TEXT,
                        `metadata` TEXT,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )

                db.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_events_dateKey` ON `activity_events` (`dateKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_events_timestamp` ON `activity_events` (`timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_events_relatedObjectId` ON `activity_events` (`relatedObjectId`)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `document_chunks` (
                        `id` TEXT NOT NULL,
                        `sourceObjectId` TEXT NOT NULL,
                        `sourceObjectType` TEXT NOT NULL,
                        `sourceTitle` TEXT NOT NULL,
                        `headingPath` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `contentHash` TEXT NOT NULL,
                        `sequence` INTEGER NOT NULL,
                        `startOffset` INTEGER NOT NULL,
                        `endOffset` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_document_chunks_sourceObjectId` ON `document_chunks` (`sourceObjectId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_document_chunks_sourceObjectType` ON `document_chunks` (`sourceObjectType`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `embedding_vectors` (
                        `chunkId` TEXT NOT NULL,
                        `sourceObjectId` TEXT NOT NULL,
                        `modelId` TEXT NOT NULL,
                        `dimensions` INTEGER NOT NULL,
                        `vectorBlob` BLOB NOT NULL,
                        `contentHash` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`chunkId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_embedding_vectors_sourceObjectId` ON `embedding_vectors` (`sourceObjectId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_embedding_vectors_modelId` ON `embedding_vectors` (`modelId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `indexing_states` (
                        `objectId` TEXT NOT NULL,
                        `objectType` TEXT NOT NULL,
                        `contentHash` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `chunkCount` INTEGER NOT NULL,
                        `lastIndexedAt` INTEGER NOT NULL,
                        `failureReason` TEXT,
                        PRIMARY KEY(`objectId`)
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chat_messages ADD COLUMN status TEXT NOT NULL DEFAULT 'COMPLETED'")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notes ADD COLUMN deletedAt INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE notes ADD COLUMN accentColor TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notes_isPinned ON notes(isPinned)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notes_deletedAt ON notes(deletedAt)")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN isLocked INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE notes SET isLocked = 1 WHERE tags LIKE '%locked%' OR tags LIKE '%secret%'")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN vaultId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE folders ADD COLUMN vaultId TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Notes created before multi-vault support belong to the original personal vault.
                db.execSQL("UPDATE notes SET vaultId = 'vault_personal' WHERE vaultId IS NULL OR TRIM(vaultId) = ''")
                db.execSQL("UPDATE folders SET vaultId = 'vault_personal' WHERE vaultId IS NULL OR TRIM(vaultId) = ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notes_vaultId ON notes(vaultId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_folders_vaultId ON folders(vaultId)")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE canvases ADD COLUMN vaultId TEXT NOT NULL DEFAULT 'vault_personal'")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_canvases_vaultId ON canvases(vaultId)")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE canvases ADD COLUMN drawingsJson TEXT NOT NULL DEFAULT '[]'")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE daily_note_metadata ADD COLUMN vaultId TEXT NOT NULL DEFAULT 'vault_personal'")
                db.execSQL("DROP INDEX IF EXISTS index_daily_note_metadata_dateKey")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_daily_note_metadata_dateKey_vaultId ON daily_note_metadata(dateKey, vaultId)")
            }
        }

        private fun createFtsTriggersAndPopulate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS `notes_fts` USING fts4(`id`, `title`, `body`, `tags`, content=`notes`) ")
            db.execSQL("CREATE TRIGGER IF NOT EXISTS notes_ai AFTER INSERT ON notes BEGIN INSERT INTO notes_fts(rowid, id, title, body, tags) VALUES (new.rowid, new.id, new.title, new.body, new.tags); END;")
            db.execSQL("CREATE TRIGGER IF NOT EXISTS notes_ad AFTER DELETE ON notes BEGIN INSERT INTO notes_fts(notes_fts, rowid, id, title, body, tags) VALUES('delete', old.rowid, old.id, old.title, old.body, old.tags); END;")
            db.execSQL("CREATE TRIGGER IF NOT EXISTS notes_au AFTER UPDATE ON notes BEGIN INSERT INTO notes_fts(notes_fts, rowid, id, title, body, tags) VALUES('delete', old.rowid, old.id, old.title, old.body, old.tags); INSERT INTO notes_fts(rowid, id, title, body, tags) VALUES (new.rowid, new.id, new.title, new.body, new.tags); END;")
            db.execSQL("INSERT INTO `notes_fts`(`notes_fts`) VALUES('rebuild')")
        }

        fun getDatabase(context: Context): WhiskDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    WhiskDatabase::class.java,
                    "whisk_database",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16)
                    .addCallback(object : RoomDatabase.Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            createFtsTriggersAndPopulate(db)
                        }

                        override fun onOpen(db: SupportSQLiteDatabase) {
                            super.onOpen(db)
                            createFtsTriggersAndPopulate(db)
                        }
                    })
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
