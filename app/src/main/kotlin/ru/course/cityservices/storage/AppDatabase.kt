package ru.course.cityservices.storage

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [RequestEntity::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun requestDao(): RequestDao
}

val migrateRequestsToV2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE requests_v2 (
                userId INTEGER NOT NULL,
                clientRequestId TEXT NOT NULL,
                serverId INTEGER,
                serviceId INTEGER NOT NULL,
                status TEXT NOT NULL,
                comment TEXT NOT NULL,
                address TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                delivery TEXT NOT NULL,
                PRIMARY KEY (userId, clientRequestId)
            )
            """.trimIndent()
        )
        // Только у встроенных демонстрационных заявок известны ключи сервера.
        db.execSQL(
            """
            WITH old_requests AS (
                SELECT *,
                    (userId = 1 AND id BETWEEN 100001 AND 100003)
                        OR (userId = 2 AND id = 100004) AS isDemo
                FROM requests
            )
            INSERT INTO requests_v2
            SELECT userId,
                CASE WHEN isDemo THEN 'demo-' || id ELSE 'legacy-' || id END,
                CASE WHEN isDemo THEN id ELSE NULL END,
                serviceId, status, comment, address, createdAt,
                CASE WHEN isDemo THEN 'CONFIRMED' ELSE 'LEGACY' END
            FROM old_requests
            """.trimIndent()
        )
        db.execSQL("DROP TABLE requests")
        db.execSQL("ALTER TABLE requests_v2 RENAME TO requests")
        db.execSQL("CREATE INDEX index_requests_userId_createdAt ON requests (userId, createdAt)")
    }
}
