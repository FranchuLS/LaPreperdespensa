package es.lapreperdespensa

import android.app.Application
import androidx.room.Room
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import es.lapreperdespensa.alarm.ExpiryWorker
import es.lapreperdespensa.alarm.LanSyncWorker
import androidx.work.Constraints
import androidx.work.NetworkType
import es.lapreperdespensa.data.InventoryDatabase
import es.lapreperdespensa.data.InventoryRepository
import es.lapreperdespensa.data.MIGRATION_1_2
import es.lapreperdespensa.data.MIGRATION_2_3
import es.lapreperdespensa.data.MIGRATION_3_4
import es.lapreperdespensa.data.MIGRATION_4_5
import es.lapreperdespensa.data.SessionStore
import es.lapreperdespensa.data.SyncSettings
import es.lapreperdespensa.data.CentralRuntime
import es.lapreperdespensa.data.SyncCoordinator
import es.lapreperdespensa.i18n.AppLocales
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

class PreperApp : Application() {
    val database by lazy {
        Room.databaseBuilder(this, InventoryDatabase::class.java, "preperdespensa.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .build()
    }
    val repository by lazy {
        InventoryRepository(database) { syncSettings.configuration.first().role == "central" }
    }
    val session by lazy { SessionStore(this, repository) }
    val syncSettings by lazy { SyncSettings(this) }
    val centralRuntime by lazy { CentralRuntime() }
    val syncCoordinator by lazy { SyncCoordinator(this, syncSettings, repository) }

    override fun onCreate() {
        super.onCreate()
        AppLocales.applyStoredLanguage(this)
        val request = PeriodicWorkRequestBuilder<ExpiryWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("expiry-check", ExistingPeriodicWorkPolicy.KEEP, request)
        val sync = PeriodicWorkRequestBuilder<LanSyncWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("lan-sync", ExistingPeriodicWorkPolicy.KEEP, sync)
    }
}
