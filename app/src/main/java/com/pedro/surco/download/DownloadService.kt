package com.pedro.surco.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.pedro.surco.MainActivity
import com.pedro.surco.R
import com.pedro.surco.SurcoApp
import com.pedro.surco.data.DownloadEntry
import com.pedro.surco.data.DownloadRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Servicio en primer plano que muestra el progreso de la cola de descargas mientras haya
 * archivos en cola o descargándose. Se detiene solo cuando la cola activa queda vacía.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        val app = application as SurcoApp
        val initial = app.downloadRepository.entries.value
        val activeNow = activeOf(initial)
        // startForeground() es obligatorio aunque la cola ya se haya vaciado antes de que el
        // sistema entregue este intent (por ejemplo, una lista M3U cuyas pistas fallan al
        // instante). Si se llama a stopSelf() sin pasar por startForeground(), Android lanza
        // ForegroundServiceDidNotStartInTimeException.
        startForegroundInternal(activeNow)
        if (activeNow.isEmpty()) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        if (collectorJob?.isActive != true) {
            collectorJob = scope.launch {
                app.downloadRepository.entries.collectLatest { entries ->
                    val active = activeOf(entries)
                    if (active.isEmpty()) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else {
                        startForegroundInternal(active)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun activeOf(entries: List<DownloadEntry>): List<DownloadEntry> = entries.filter {
        it.status == DownloadRepository.STATUS_PENDING || it.status == DownloadRepository.STATUS_RUNNING
    }

    private fun startForegroundInternal(active: List<DownloadEntry>) {
        val notification = buildNotification(active)
        // No se traga el fallo en silencio: si startForeground no puede entrar, el sistema
        // puede matar el proceso a mitad de descarga y conviene que quede en el log.
        runCatching {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        }.onFailure { Log.w(TAG, "No se pudo pasar el servicio de descargas a primer plano: ${it.message}") }
    }

    private fun buildNotification(active: List<DownloadEntry>): Notification {
        val running = active.filter { it.status == DownloadRepository.STATUS_RUNNING }
        val known = active.filter { it.totalBytes > 0L }
        val downloaded = active.sumOf { it.downloadedBytes }
        val total = active.sumOf { if (it.totalBytes > 0L) it.totalBytes else 0L }
        val title = when (active.size) {
            0 -> "Descargas de Surco"
            1 -> active[0].title
            else -> "Descargando ${active.size} archivos"
        }
        val text = when {
            active.isEmpty() -> "Preparando la cola…"
            active.size == 1 -> DownloadRepository.statusLabel(active[0])
            running.isNotEmpty() -> "${running.size} en curso · ${active.size - running.size} en cola"
            else -> "${active.size} en cola"
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_surco)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(contentIntent)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        val firstRunning = running.firstOrNull()
        when {
            active.size == 1 && firstRunning != null && firstRunning.totalBytes > 0L -> {
                val permille = ((firstRunning.downloadedBytes * 1000) / firstRunning.totalBytes).toInt().coerceIn(0, 1000)
                builder.setProgress(1000, permille, false)
            }
            known.isNotEmpty() && total > 0L -> {
                val permille = ((downloaded.coerceAtMost(total) * 1000) / total).toInt().coerceIn(0, 1000)
                builder.setProgress(1000, permille, false)
            }
            else -> builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.download_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.download_channel_description)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val TAG = "SurcoDownloadService"
        const val CHANNEL_ID = "surco_descargas"
        const val NOTIFICATION_ID = 4103

        fun ensureRunning(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
            }.onFailure {
                // En segundo plano Android puede rechazar el arranque; la descarga sigue en
                // la cola y el próximo enqueue o pump() vuelve a intentarlo ya en primer plano.
                Log.w(TAG, "No se pudo arrancar el servicio de descargas: ${it.message}")
            }
        }
    }
}
