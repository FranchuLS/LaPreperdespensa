package es.lapreperdespensa.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `sync_outbox` (
                `id` TEXT NOT NULL, `protocolVersion` INTEGER NOT NULL,
                `productId` TEXT NOT NULL, `batchId` TEXT,
                `actorId` TEXT NOT NULL, `actorName` TEXT NOT NULL,
                `action` TEXT NOT NULL, `delta` INTEGER NOT NULL,
                `occurredAt` INTEGER NOT NULL, `productName` TEXT NOT NULL,
                `description` TEXT NOT NULL, `type` TEXT NOT NULL,
                `reserve` INTEGER NOT NULL, `barcode` TEXT,
                `expiresOn` TEXT, `deletedAt` INTEGER,
                PRIMARY KEY(`id`))""".trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_outbox_occurredAt` ON `sync_outbox` (`occurredAt`)")
    }
}
