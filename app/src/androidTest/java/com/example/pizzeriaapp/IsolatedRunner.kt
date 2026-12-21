package com.example.pizzeriaapp

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner
import com.example.pizzeriaapp.persistencia.ArchivoPedidos
import com.example.pizzeriaapp.persistencia.OrderEvent
import com.example.pizzeriaapp.persistencia.PedidosRepositorio
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

// El servicio recibe un repositorio de prueba. No programa alarmas ni modifica pedidos reales.
class IsolatedRunner : AndroidJUnitRunner() {
    override fun newApplication(cl: ClassLoader, name: String, context: Context): Application =
        super.newApplication(cl, TestPizzeria::class.java.name, context)
}

class TestPizzeria : PizzeriaApplication() {
    internal val events = CopyOnWriteArrayList<OrderEvent>()
    private val directory by lazy { File(cacheDir, "instrumentation-orders").apply { mkdirs() } }
    internal override val repositorio: PedidosRepositorio by lazy {
        File(directory, "pedidos.json").delete()
        PedidosRepositorio(ArchivoPedidos(directory), contentResolver, notifyEvent = { events.add(it) })
    }
}
