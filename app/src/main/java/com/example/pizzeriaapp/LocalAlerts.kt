package com.example.pizzeriaapp

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.pizzeriaapp.persistencia.OrderEvent
import kotlinx.coroutines.*

private const val ACTION_REMINDER = "com.example.pizzeriaapp.eft.CHECK_DELIVERY"

internal class LocalAlerts(private val app: PizzeriaApplication) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val alarms = app.getSystemService(AlarmManager::class.java)
    private val notifications = app.getSystemService(NotificationManager::class.java)
    private val pending by lazy {
        PendingIntent.getBroadcast(app, 0, Intent(app, ReminderReceiver::class.java).setAction(ACTION_REMINDER),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
    private var timer: Job? = null

    // Una sola alarma para el próximo vencimiento. Android puede retrasarla en reposo.
    // El temporizador en proceso permite mostrar la demostración sin permisos de alarma exacta.
    fun schedule(next: Long?) {
        timer?.cancel()
        if (next != null) {
            timer = scope.launch {
                delay((next - System.currentTimeMillis()).coerceAtLeast(0L))
                withContext(NonCancellable) { app.repositorio.processReminders() }
            }
        }
        try {
            if (next == null) alarms.cancel(pending)
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
        } catch (error: RuntimeException) {
            Log.w("Pizzeria", "El recordatorio queda disponible dentro de la app", error)
        }
    }

    fun post(event: OrderEvent) {
        if (Build.VERSION.SDK_INT >= 33 &&
            app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        try {
            val promotion = event.message.startsWith("Promoción")
            val channel = if (promotion) "promociones" else "estados_pedidos"
            if (Build.VERSION.SDK_INT >= 26) {
                notifications.createNotificationChannel(NotificationChannel(channel,
                    if (promotion) "Promociones" else "Estados de pedidos", NotificationManager.IMPORTANCE_DEFAULT))
            }
            val open = PendingIntent.getActivity(app, event.id, PedidosActivity.abrir(app, event.id),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val detail = event.message.substringBefore(" · En preparación").let {
                if (it == "Creado" || it == "Editado") "$it · En preparación" else it
            }
            val notification = NotificationCompat.Builder(app, channel)
                .setSmallIcon(R.drawable.ic_pizza)
                .setContentTitle("La Masa · Pedido #${event.id}")
                .setContentText(detail).setStyle(NotificationCompat.BigTextStyle().bigText(detail))
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(open).setAutoCancel(true).build()
            notifications.notify(channel, event.id, notification)
        } catch (error: RuntimeException) {
            Log.w("Pizzeria", "Aviso guardado en el historial, sin notificación de Android", error)
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != ACTION_REMINDER) return
        val pending = goAsync()
        val app = context.applicationContext as PizzeriaApplication
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.repositorio.processReminders()
            } finally {
                pending.finish()
            }
        }
    }
}
