package com.example.pizzeriaapp

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.pizzeriaapp.domain.OrderStatus
import com.example.pizzeriaapp.persistencia.PedidoVisible
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AvisosPedidoService : Service() {
    private val trabajo = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val avisos by lazy { getSystemService(NotificationManager::class.java) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        crearCanales()
        val progreso = NotificationCompat.Builder(this, CANAL_PROGRESO)
            .setSmallIcon(R.drawable.ic_pizza)
            .setContentTitle("Actualizando el estado del pedido…")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID_SERVICIO, progreso, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
        } else {
            startForeground(ID_SERVICIO, progreso)
        }

        val id = intent?.getIntExtra(EXTRA_ID, 0) ?: 0
        val esperado = OrderStatus.entries.firstOrNull { it.name == intent?.getStringExtra(EXTRA_ESTADO) }
        trabajo.launch {
            try {
                if (id > 0 && esperado in setOf(OrderStatus.READY, OrderStatus.ON_THE_WAY)) {
                    val repo = (application as PizzeriaApplication).repositorio
                    repo.avanzar(id, checkNotNull(esperado))
                }
            } finally {
                if (stopSelfResult(startId)) stopForeground(STOP_FOREGROUND_REMOVE)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        trabajo.cancel()
        super.onDestroy()
    }

    private fun crearCanales() {
        if (Build.VERSION.SDK_INT >= 26) {
            avisos.createNotificationChannel(NotificationChannel(CANAL_PROGRESO, "Actualizaciones en curso", NotificationManager.IMPORTANCE_LOW))
        }
    }

    companion object {
        private const val EXTRA_ID = "id"
        private const val EXTRA_ESTADO = "estado_anterior"
        private const val CANAL_PROGRESO = "actualizacion_pedidos"
        private const val ID_SERVICIO = Int.MAX_VALUE

        internal fun avanzar(context: Context, pedido: PedidoVisible) {
            val intent = Intent(context, AvisosPedidoService::class.java)
                .putExtra(EXTRA_ID, pedido.id)
                .putExtra(EXTRA_ESTADO, pedido.estado.name)
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
