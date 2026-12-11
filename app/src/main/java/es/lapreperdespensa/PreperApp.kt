package es.lapreperdespensa

import android.app.Application
import androidx.room.Room
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import es.lapreperdespensa.alarm.ExpiryWorker
import es.lapreperdespensa.data.InventoryDatabase
import es.lapreperdespensa.data.InventoryRepository
import es.lapreperdespensa.data.MIGRATION_1_2
import es.lapreperdespensa.data.MIGRATION_2_3
import es.lapreperdespensa.data.MIGRATION_3_4
import es.lapreperdespensa.data.SessionStore
import java.util.concurrent.TimeUnit

class PreperApp : Application() {
    val database by lazy {
        Room.databaseBuilder(this, InventoryDatabase::class.java, "preperdespensa.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .build()
    }
    val repository by lazy { InventoryRepository(database) }
    val session by lazy { SessionStore(this, repository) }

    override fun onCreate() {
        super.onCreate()
        val request = PeriodicWorkRequestBuilder<ExpiryWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("expiry-check", ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
