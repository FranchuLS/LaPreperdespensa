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

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sync_log` (`sequence` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `operationId` TEXT NOT NULL, `payload` TEXT NOT NULL)",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_sync_log_operationId` ON `sync_log` (`operationId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sync_rejections` (`operationId` TEXT NOT NULL, `payload` TEXT NOT NULL, `reason` TEXT NOT NULL, PRIMARY KEY(`operationId`))",
        )
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `authorized_devices` (`keyId` TEXT NOT NULL, `publicKey` TEXT NOT NULL, `memberId` TEXT NOT NULL, `lastSeenAt` INTEGER, `revokedAt` INTEGER, PRIMARY KEY(`keyId`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_authorized_devices_memberId` ON `authorized_devices` (`memberId`)")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sync_conflicts` (`operationId` TEXT NOT NULL, `payload` TEXT NOT NULL, `reason` TEXT NOT NULL, PRIMARY KEY(`operationId`))",
        )
    }
}
