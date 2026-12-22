package com.whisk.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertTrue
import org.junit.Test

class WhiskDatabaseMigrationTest {

    @Test
    fun testMigration2To3ExecutesFtsTableAndTriggerDdl() {
        val executedSql = mutableListOf<String>()
        val mockDb = java.lang.reflect.Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                executedSql.add(args[0] as String)
            }
            null
        } as SupportSQLiteDatabase

        WhiskDatabase.MIGRATION_2_3.migrate(mockDb)

        assertTrue("FTS virtual table DDL must be executed", executedSql.any { it.contains("CREATE VIRTUAL TABLE IF NOT EXISTS `notes_fts` USING fts4") })
        assertTrue("Insert trigger DDL must be executed", executedSql.any { it.contains("CREATE TRIGGER IF NOT EXISTS notes_ai") })
        assertTrue("Delete trigger DDL must be executed", executedSql.any { it.contains("CREATE TRIGGER IF NOT EXISTS notes_ad") })
        assertTrue("Update trigger DDL must be executed", executedSql.any { it.contains("CREATE TRIGGER IF NOT EXISTS notes_au") })
        assertTrue("FTS rebuild command must be executed", executedSql.any { it.contains("INSERT INTO `notes_fts`(`notes_fts`) VALUES('rebuild')") })
    }
}
