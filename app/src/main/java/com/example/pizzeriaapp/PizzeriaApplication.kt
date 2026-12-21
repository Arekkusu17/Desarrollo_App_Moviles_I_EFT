package com.example.pizzeriaapp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.example.pizzeriaapp.persistencia.ArchivoPedidos
import com.example.pizzeriaapp.persistencia.PedidosRepositorio
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

open class PizzeriaApplication : Application() {
    internal var session by androidx.compose.runtime.mutableStateOf<DemoAccount?>(null)
    private val alerts by lazy { LocalAlerts(this) }
    internal open val repositorio: PedidosRepositorio by lazy {
        PedidosRepositorio(ArchivoPedidos(filesDir), contentResolver, alerts::schedule, alerts::post)
    }
    private val alimentacionInterna = MutableStateFlow<String?>(null)
    internal val alimentacion = alimentacionInterna.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(this, AlimentacionReceiver { mensaje ->
            alimentacionInterna.value = mensaje
        }, IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
    }
}

internal class AlimentacionReceiver(private val informar: (String) -> Unit) : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_POWER_CONNECTED -> informar("Cargador conectado.")
            Intent.ACTION_POWER_DISCONNECTED -> informar("Cargador desconectado.")
        }
    }
}
