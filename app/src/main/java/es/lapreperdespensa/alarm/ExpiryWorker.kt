package es.lapreperdespensa.alarm

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import es.lapreperdespensa.PreperApp
import es.lapreperdespensa.MainActivity
import es.lapreperdespensa.R
import java.time.LocalDate
import kotlinx.coroutines.flow.first

class ExpiryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        val today = LocalDate.now()
        val app = applicationContext as PreperApp
        val repository = app.repository
        if (app.syncSettings.configuration.first().role != "client") repository.expireOverdue(today)
        val batches = repository.expiring(today)
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("expiry", applicationContext.getString(R.string.expiry_channel), NotificationManager.IMPORTANCE_DEFAULT))
        if (batches.isNotEmpty() &&
            (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
        ) {
            val text = batches.take(3).joinToString(", ") { "${it.productName} (${it.expiresOn})" }
            val openApp = PendingIntent.getActivity(
                applicationContext, 1001,
                Intent(applicationContext, MainActivity::class.java).putExtra("open_alerts", true),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(applicationContext, "expiry")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(applicationContext.getString(R.string.expiry_notification_title, batches.size))
                .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(openApp).setAutoCancel(true).build()
            manager.notify(1001, notification)
        } else {
            manager.cancel(1001)
        }
        Result.success()
    } catch (e: Exception) {
        Result.retry()
    }
}
