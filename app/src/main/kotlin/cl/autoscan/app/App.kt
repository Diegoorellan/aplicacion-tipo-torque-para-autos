package cl.autoscan.app

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import cl.autoscan.core.GarageStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class App : Application() {
    val engine by lazy { Engine(this) }
    override fun onCreate() {
        super.onCreate()
        Notify.channels(this)
        runCatching { WorkManager.getInstance(this).enqueueUniquePeriodicWork("mantenciones", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<MaintenanceWorker>(1, TimeUnit.DAYS).setInitialDelay(6, TimeUnit.HOURS).build()) }
    }
}

object Notify {
    fun channels(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(
        NotificationChannel("link", "Conexión con el auto", NotificationManager.IMPORTANCE_LOW),
        NotificationChannel("alert", "Alertas del motor", NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) },
        NotificationChannel("maint", "Mantenciones", NotificationManager.IMPORTANCE_DEFAULT)))
    private fun allowed(c: Context) = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    fun build(c: Context, ch: String, title: String, text: String): Notification = NotificationCompat.Builder(c, ch).setSmallIcon(R.drawable.ic_note).setContentTitle(title).setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(ch != "link").setOngoing(ch == "link")
        .setContentIntent(PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)).build()
    private fun show(c: Context, id: Int, n: Notification) { if (allowed(c)) try { NotificationManagerCompat.from(c).notify(id, n) } catch (e: SecurityException) { } }
    fun alert(c: Context, t: String) = show(c, 2, build(c, "alert", "Alerta del auto", t))
    fun maintenance(c: Context, id: Int, car: String, t: String) = show(c, id, build(c, "maint", "Mantención: $car", t))
}

class LinkService : Service() {
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val n = Notify.build(this, "link", "AutoScan Pro", "Conectado al adaptador del auto")
        try { if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) else startForeground(1, n) } catch (e: Exception) { stopSelf(); return START_NOT_STICKY }
        // El servicio se detiene solo: pararlo desde fuera antes de que muestre su notificación cerraría la app.
        val e = (application as App).engine
        if (watch == null) watch = e.scope.launch { e.link.first { it == Link.Off || it is Link.Failed }; stopSelf() }
        return START_NOT_STICKY
    }
    private var watch: Job? = null
    override fun onDestroy() { watch?.cancel(); super.onDestroy() }
    override fun onTaskRemoved(i: Intent?) { val e = (application as App).engine; if (e.trip.value == null) e.disconnect() }
    companion object {
        fun start(c: Context) { runCatching { ContextCompat.startForegroundService(c, Intent(c, LinkService::class.java)) } }
    }
}

class MaintenanceWorker(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result {
        val now = System.currentTimeMillis()
        GarageStore(applicationContext.filesDir).load().cars.forEachIndexed { i, car ->
            val due = car.maintenance.filter { it.used(car.km, now) >= 0.95 }
            if (due.isNotEmpty()) Notify.maintenance(applicationContext, 100 + i, car.title, due.joinToString(", ") { it.name } + if (due.size == 1) " está por vencer o vencida." else " están por vencer o vencidas.")
        }
        return Result.success()
    }
}
