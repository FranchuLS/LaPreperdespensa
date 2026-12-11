package es.lapreperdespensa.alarm

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import es.lapreperdespensa.PreperApp
import kotlinx.coroutines.flow.first

/** Best-effort daily attempt. Android may defer it; pending edits stay local. */
class LanSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as PreperApp
        if (app.syncSettings.configuration.first().role != "client") return Result.success()
        return if (app.syncCoordinator.synchronize()) Result.success() else Result.retry()
    }
}
