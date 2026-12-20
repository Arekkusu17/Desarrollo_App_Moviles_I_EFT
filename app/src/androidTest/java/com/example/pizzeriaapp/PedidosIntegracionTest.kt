package com.example.pizzeriaapp

import com.example.pizzeriaapp.persistencia.Customer
import com.example.pizzeriaapp.persistencia.OrderFilter
import android.content.Intent
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.pizzeriaapp.domain.Cliente
import com.example.pizzeriaapp.domain.OrderStatus
import com.example.pizzeriaapp.domain.PizzaSize
import com.example.pizzeriaapp.domain.calculateTotals
import com.example.pizzeriaapp.persistencia.ArchivoPedidos
import com.example.pizzeriaapp.persistencia.ContratosPedidos
import com.example.pizzeriaapp.persistencia.PedidosRepositorio
import com.example.pizzeriaapp.persistencia.pedidosCsv
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.file.Files
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class PedidosIntegracionTest {
    private val contexto = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun conservaPedidoPrecioInventarioYRepartidorAlReabrir() = conRepositorio { archivo, repositorio ->
        val producto = repositorio.catalogo.first()
        assertTrue(repositorio.confirmar(cliente, listOf(producto), "Sin cortar"))
        val confirmado = repositorio.estado.value.pedidos.single()
        assertEquals("Repartidor A", confirmado.repartidor)
        val total = calculateTotals(listOf(producto), date = LocalDate.now()).total
        assertEquals(total, confirmado.totales.total)
        assertEquals(9, repositorio.estado.value.stock["Masa"])
        assertFalse(repositorio.confirmar(cliente, List(100) { producto }, null))
        assertEquals(1, repositorio.estado.value.pedidos.size)
        assertEquals(9, repositorio.estado.value.stock["Masa"])
        assertNull(repositorio.avanzar(1, OrderStatus.READY))

        assertEquals(OrderStatus.READY, repositorio.avanzar(1, OrderStatus.PREPARING)?.estado)
        assertEquals(OrderStatus.ON_THE_WAY, repositorio.avanzar(1, OrderStatus.READY)?.estado)

        val reabierto = PedidosRepositorio(archivo, contexto.contentResolver)
        reabierto.cargar()
        assertEquals(OrderStatus.ON_THE_WAY, reabierto.estado.value.pedidos.single().estado)
        assertFalse(reabierto.estado.value.repartidores.first().disponible)
        assertEquals("Sin cortar", reabierto.estado.value.pedidos.single().notas)
        assertEquals(OrderStatus.DELIVERED, reabierto.avanzar(1, OrderStatus.ON_THE_WAY)?.estado)
        assertTrue(reabierto.estado.value.repartidores.first().disponible)
        assertEquals(total, reabierto.estado.value.pedidos.single().totales.total)
        assertEquals("_id,estado,total_clp\n1,DELIVERED,${total.toPlainString()}\n", pedidosCsv(reabierto.exportar()))
    }

    @Test
    fun proveedorAbreCsvDeSoloLectura() {
        val resolver = contexto.contentResolver
        val uri = ContratosPedidos.uri
        assertEquals("text/csv", resolver.getType(uri))
        val csv = resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        assertNotNull(csv)
        assertTrue(checkNotNull(csv).startsWith("_id,estado,total_clp\n"))
        assertTrue(runCatching { resolver.openFileDescriptor(uri, "w")?.close() }.isFailure)
    }

    @Test
    fun validaEnlaceYReconoceEventoDeAlimentacion() {
        assertEquals(4, pedidoDelEnlace(Uri.parse("pizzeriaeft://pedidos/confirmacion/4")))
        assertNull(pedidoDelEnlace(Uri.parse("pizzeriaeft://otra/confirmacion/4")))
        assertNull(pedidoDelEnlace(Uri.parse("pizzeriaeft://pedidos/confirmacion/0")))
        var mensaje: String? = null
        val receiver = AlimentacionReceiver { mensaje = it }
        receiver.onReceive(contexto, Intent(Intent.ACTION_POWER_CONNECTED))
        assertEquals("Cargador conectado.", mensaje)
        receiver.onReceive(contexto, Intent(Intent.ACTION_POWER_DISCONNECTED))
        assertEquals("Cargador desconectado.", mensaje)
    }

    @Test
    fun localCrudAndActivity() = conRepositorio { file, repo ->
        val entry = Customer(cliente, "Sin cebolla")
        assertTrue(repo.saveCustomer(null, entry))
        assertFalse(repo.saveCustomer(null, entry))
        assertTrue(repo.saveCustomer(entry.key, entry.copy(preferences = "Sin sal")))
        val pizza = repo.catalogo.first()
        assertTrue(repo.confirmar(cliente, listOf(pizza), null))
        assertTrue(repo.confirmar(cliente, listOf(pizza, pizza), "Grande", 1, PizzaSize.FAMILY))
        assertEquals(PizzaSize.FAMILY, file.leer().pedidos.single().size)
        assertEquals(8, repo.estado.value.stock["Masa"])
        assertFalse(repo.confirmar(cliente, List(11) { pizza }, null, 1))
        assertEquals(8, repo.estado.value.stock["Masa"])
        assertEquals(PizzaSize.FAMILY, repo.estado.value.pedidos.single().size)
        assertEquals("Grande", repo.estado.value.pedidos.single().notas)
        val other = Cliente("Luis", "123", "luis@example.com", "Calle dos", 6)
        assertTrue(repo.confirmar(other, listOf(pizza), null))
        val orders = repo.estado.value.pedidos
        assertEquals(listOf(1, 2), OrderFilter(oldestFirst = true).apply(orders).map { it.id })
        assertEquals(2, OrderFilter("Napolitana").apply(orders).size)
        assertEquals(1, OrderFilter("ANA", OrderStatus.PREPARING, customerOnly = true).apply(orders).single().id)
        assertTrue(OrderFilter("ana", OrderStatus.READY).apply(orders).isEmpty())
        assertTrue(repo.deleteOrder(2, OrderStatus.PREPARING))
        assertTrue(repo.deleteOrder(1, OrderStatus.PREPARING))
        assertEquals(10, repo.estado.value.stock["Masa"])
        assertTrue(repo.estado.value.repartidores.all { it.disponible })
        assertTrue(repo.confirmar(cliente, listOf(pizza), null))
        assertEquals(3, repo.estado.value.pedidos.single().id)
        repo.avanzar(3, OrderStatus.PREPARING)
        assertFalse(repo.confirmar(cliente, listOf(pizza), null, 3))
        repo.avanzar(3, OrderStatus.READY)
        assertFalse(repo.deleteOrder(3, OrderStatus.ON_THE_WAY))
        repo.avanzar(3, OrderStatus.ON_THE_WAY)
        assertTrue(repo.deleteOrder(3, OrderStatus.DELIVERED))
        assertEquals(9, repo.estado.value.stock["Masa"])
        assertTrue(repo.deleteCustomer(entry.key))
        assertTrue(repo.deleteCustomer(other.correo))
        val reopened = PedidosRepositorio(file, contexto.contentResolver)
        reopened.cargar()
        val directory = reopened.estado.value.directory
        assertTrue(directory.customers.isEmpty())
        assertTrue(directory.events.any { it.message.contains("Promoción") })
        assertFalse(directory.events.any { it.message.contains("próximo") })
        assertTrue(directory.events.last().message.contains("eliminado"))
    }

    @Test
    fun timedReminderSurvivesReopenAndRunsOnlyOnce() = conRepositorio { file, repo ->
        assertTrue(repo.confirmar(cliente, listOf(repo.catalogo.first()), null))
        repo.avanzar(1, OrderStatus.PREPARING)
        repo.avanzar(1, OrderStatus.READY)
        val due = file.leer().events.last().remindAt
        assertTrue(due > 0)
        val alerts = mutableListOf<String>()
        var scheduled: Long? = null
        val reopened = PedidosRepositorio(file, contexto.contentResolver, { scheduled = it }, { alerts.add(it.message) })
        reopened.processReminders(due - 1)
        assertEquals(due, scheduled)
        assertTrue(alerts.isEmpty())
        reopened.processReminders(due)
        reopened.processReminders(due + 1)
        assertNull(scheduled)
        assertTrue(alerts.single().contains("próximo"))
        assertEquals(1, file.leer().events.count { it.message.contains("próximo") })
    }

    @Test
    fun deliveryCancelsReminderAndSendsOffer() = conRepositorio { file, repo ->
        repo.confirmar(cliente, listOf(repo.catalogo[1]), null)
        repo.avanzar(1, OrderStatus.PREPARING)
        repo.avanzar(1, OrderStatus.READY)
        val due = file.leer().events.last().remindAt
        repo.avanzar(1, OrderStatus.ON_THE_WAY)
        repo.processReminders(due + 1)
        assertFalse(file.leer().events.any { it.message.contains("próximo") })
        assertTrue(file.leer().events.last().message.contains("8 %"))
    }

    private fun conRepositorio(prueba: suspend (ArchivoPedidos, PedidosRepositorio) -> Unit) = runBlocking {
        val directorio = Files.createTempDirectory(contexto.cacheDir.toPath(), "pedidos-prueba").toFile()
        try {
            val archivo = ArchivoPedidos(directorio)
            prueba(archivo, PedidosRepositorio(archivo, contexto.contentResolver))
        } finally {
            directorio.deleteRecursively()
        }
    }

    private val cliente = Cliente("Ana de prueba", "123456789", "ana@example.com", "Calle de prueba", 2)
}
