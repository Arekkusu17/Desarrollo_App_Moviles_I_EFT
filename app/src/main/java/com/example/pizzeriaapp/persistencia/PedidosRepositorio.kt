package com.example.pizzeriaapp.persistencia

import android.content.ContentResolver
import android.util.Log
import com.example.pizzeriaapp.domain.requiredIngredients
import java.time.LocalDate
import com.example.pizzeriaapp.domain.Cliente
import com.example.pizzeriaapp.domain.OrderStatus
import com.example.pizzeriaapp.domain.PizzaSize
import com.example.pizzeriaapp.domain.OrderTotals
import com.example.pizzeriaapp.domain.Pedido
import com.example.pizzeriaapp.domain.Pizzeria
import com.example.pizzeriaapp.domain.Producto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal const val REMINDER_DELAY_MS = 30_000L

internal data class PedidoVisible(
    val id: Int,
    val cliente: String,
    val estado: OrderStatus,
    val repartidor: String?,
    val productos: Map<Producto, Int>,
    val totales: OrderTotals,
    val notas: String?,
    val customer: Cliente,
    val date: LocalDate,
    val size: PizzaSize
) {
    val email get() = customer.correo
}

internal data class OrderFilter(
    val query: String = "",
    val status: OrderStatus? = null,
    val oldestFirst: Boolean = false,
    val customerOnly: Boolean = false
) {
    fun apply(orders: List<PedidoVisible>): List<PedidoVisible> {
        val term = query.trim()
        val matches = orders.filter { order ->
            if (status != null && order.estado != status) return@filter false
            if (term.isEmpty()) return@filter true
            val fields = if (customerOnly) listOf(order.cliente, order.email)
                else listOf("#${order.id}", order.cliente, order.email, order.repartidor.orEmpty(),
                    order.date.toString(), order.productos.keys.joinToString { it.nombre })
            fields.any { it.contains(term, ignoreCase = true) }
        }
        return if (oldestFirst) matches.asReversed() else matches
    }
}

internal data class Directory(
    val customers: List<Customer> = emptyList(),
    val events: List<OrderEvent> = emptyList()
)

internal data class RepartidorVisible(val nombre: String, val km: Int, val disponible: Boolean)

internal data class EstadoPedidos(
    val directory: Directory = Directory(),
    val cargado: Boolean = false,
    val proceso: String? = "Cargando pedidos…",
    val error: String? = null,
    val pedidos: List<PedidoVisible> = emptyList(),
    val stock: Map<String, Int> = emptyMap(),
    val repartidores: List<RepartidorVisible> = emptyList()
)

internal class PedidosRepositorio(
    private val archivo: ArchivoPedidos,
    private val resolver: ContentResolver,
    private val schedule: (Long?) -> Unit = {},
    private val notifyEvent: (OrderEvent) -> Unit = {}
) {
    val catalogo = Pizzeria().catalogo
    private val operaciones = Mutex()
    private val estadoInterno = MutableStateFlow(EstadoPedidos())
    val estado = estadoInterno.asStateFlow()

    suspend fun cargar(forzar: Boolean = false) = operaciones.withLock {
        if (!forzar && estado.value.cargado) return@withLock
        ejecutar(if (estado.value.cargado) "Actualizando pedidos…" else "Cargando pedidos…") {
            publicar(archivo.leer())
        }
    }

    suspend fun saveCustomer(original: String?, customer: Customer) = guardar("Guardando cliente…") { data ->
        val c = customer.data
        require(c.nombre.isNotBlank() && c.contacto.isNotBlank() && c.direccion.isNotBlank() &&
            android.util.Patterns.EMAIL_ADDRESS.matcher(c.correo).matches()) { "Revisa los datos del cliente." }
        require(data.customers.none { it.key == customer.key && it.key != original }) {
            "Ya existe un cliente con ese correo."
        }
        check(original == null || data.customers.any { it.key == original }) { "El cliente ya no existe." }
        data.copy(customers = data.customers.filterNot { it.key == original } + customer)
    }

    suspend fun deleteCustomer(key: String) = guardar("Eliminando cliente…") { data ->
        check(data.customers.any { it.key == key }) { "El cliente ya no existe." }
        data.copy(customers = data.customers.filterNot { it.key == key })
    }

    private fun RegistroPedidos.record(order: Pedido, message: String, remindAt: Long = 0L): RegistroPedidos {
        val event = OrderEvent(order.id, order.cliente.correo, System.currentTimeMillis(), message, remindAt)
        return copy(events = events + event)
    }

    // El archivo se relee dentro del mutex. Si falla la nueva reserva, se descarta toda la copia.
    private fun RegistroPedidos.remove(order: Pedido): RegistroPedidos {
        check(order.estado != OrderStatus.ON_THE_WAY) { "Finaliza la entrega antes de eliminar." }
        if (order.estado != OrderStatus.DELIVERED) {
            requiredIngredients(order.productos).forEach { (name, count) -> pizzeria.reabastecer(name, count) }
            order.repartidor?.releaseReservation()
        }
        return copy(pedidos = pedidos.filterNot { it.id == order.id })
    }

    suspend fun deleteOrder(id: Int, expected: OrderStatus) = guardar("Eliminando pedido…") { data ->
        val order = checkNotNull(data.pedidos.find { it.id == id && it.estado == expected }) {
            "El pedido cambió. Revisa la lista."
        }
        data.remove(order).record(order, "Pedido eliminado · ${order.estado.label}")
    }

    suspend fun confirmar(cliente: Cliente, productos: List<Producto>, notas: String?, editId: Int? = null,
        size: PizzaSize = PizzaSize.MEDIUM): Boolean =
        guardar("Guardando el pedido…") { registro ->
            val previous = editId?.let { id ->
                checkNotNull(registro.pedidos.find { it.id == id && it.estado == OrderStatus.PREPARING }) {
                    "Solo puedes editar pedidos en preparación."
                }
            }
            val base = if (previous == null) registro else registro.remove(previous)
            val id = editId ?: (base.events.maxOfOrNull { it.id } ?: 0) + 1
            val reserved = base.pizzeria.confirmar(id, cliente, productos, notas, size)
            val order = if (previous == null) reserved else Pedido(id, cliente, productos, notas,
                previous.date, reserved.estado, reserved.repartidor, size)
            val customer = Customer(cliente)
            val action = if (previous == null) "Creado" else "Editado"
            val updated = base.copy(pedidos = (base.pedidos + order).sortedBy { it.id },
                customers = (base.customers + customer).distinctBy { it.key })
            val details = order.productos.groupingBy { it.nombre }.eachCount().entries
                .joinToString { "${it.value} × ${it.key}" }
            val recorded = updated.record(order, "$action · En preparación · $details · ${size.label} · ${order.repartidor?.nombre ?: "Sin asignar"}")
            val discount = order.calcularTotal().discount
            if (discount.signum() > 0) recorded.record(order, "Promoción aplicada · Ahorro de $discount CLP")
            else recorded
        }

    suspend fun avanzar(id: Int, esperado: OrderStatus): PedidoVisible? = operaciones.withLock {
        var cambiado: PedidoVisible? = null
        guardarConBloqueo("Actualizando el estado del pedido…") { registro ->
            val pedido = registro.pedidos.firstOrNull { it.id == id }
            check(pedido?.estado == esperado) { "El pedido cambió. Revisa su estado e inténtalo de nuevo." }
            registro.pizzeria.avanzar(checkNotNull(pedido))
            cambiado = pedido.visible()
            when (pedido.estado) {
                OrderStatus.ON_THE_WAY -> registro.record(pedido, "En camino · Reparto iniciado",
                    System.currentTimeMillis() + REMINDER_DELAY_MS)
                OrderStatus.DELIVERED -> registro.record(pedido, "Entregado")
                    .record(pedido, "Promoción · 8 % de descuento en el combo familiar")
                else -> registro.record(pedido, pedido.estado.label)
            }
        }.let { if (it) cambiado else null }
    }

    // Solo el último evento de un pedido en camino puede tener un aviso pendiente.
    private fun RegistroPedidos.pending(): Map<Pedido, Long> {
        val last = events.associateBy { it.id }
        return pedidos.filter { it.estado == OrderStatus.ON_THE_WAY }
            .associateWith { last[it.id]?.remindAt ?: 0L }.filterValues { it > 0L }
    }

    suspend fun processReminders(now: Long = System.currentTimeMillis()) = operaciones.withLock {
        ejecutar("Revisando entregas…") {
            val data = archivo.leer()
            val due = data.pending().filterValues { it <= now }
            val updated = due.keys.fold(data) { current, order ->
                current.record(order, "Recordatorio · Tu pedido está próximo a llegar")
            }
            if (due.isNotEmpty()) persist(data, updated) else publicar(data)
        }
    }

    private fun persist(previous: RegistroPedidos, updated: RegistroPedidos) {
        archivo.guardar(updated)
        publicar(updated)
        updated.events.drop(previous.events.size).forEach(notifyEvent)
        resolver.notifyChange(ContratosPedidos.uri, null)
    }

    suspend fun reabastecer(ingrediente: String) = guardar("Actualizando el inventario…") {
        it.pizzeria.reabastecer(ingrediente, 1)
        it
    }

    suspend fun exportar(): List<PedidoVisible> = operaciones.withLock {
        withContext(Dispatchers.IO) { archivo.leer().pedidos.map { it.visible() } }
    }

    private suspend fun guardar(mensaje: String, cambio: (RegistroPedidos) -> RegistroPedidos) =
        operaciones.withLock { guardarConBloqueo(mensaje, cambio) }

    private suspend fun guardarConBloqueo(mensaje: String, cambio: (RegistroPedidos) -> RegistroPedidos): Boolean =
        ejecutar(mensaje) {
            // Trabaja sobre una copia leída del disco. Un error conserva el último estado confirmado.
            val previous = archivo.leer()
            persist(previous, cambio(previous))
        }

    private suspend fun ejecutar(mensaje: String, accion: () -> Unit): Boolean {
        estadoInterno.value = estado.value.copy(proceso = mensaje, error = null)
        return try {
            withContext(Dispatchers.IO) { accion() }
            true
        } catch (error: CancellationException) {
            throw error
        } catch (error: IllegalArgumentException) {
            estadoInterno.value = estado.value.copy(error = error.message)
            false
        } catch (error: IllegalStateException) {
            estadoInterno.value = estado.value.copy(error = error.message)
            false
        } catch (error: Exception) {
            Log.e("Pizzeria", "Operación de pedidos fallida", error)
            estadoInterno.value = estado.value.copy(error = if (estado.value.cargado) {
                "No pudimos completar el cambio. Inténtalo de nuevo."
            } else {
                "No pudimos cargar los pedidos. Inténtalo de nuevo."
            })
            false
        } finally {
            estadoInterno.value = estado.value.copy(proceso = null)
        }
    }

    private fun publicar(registro: RegistroPedidos) {
        schedule(registro.pending().values.minOrNull())
        estadoInterno.value = EstadoPedidos(
            cargado = true,
            directory = Directory(registro.customers, registro.events),
            proceso = estado.value.proceso,
            pedidos = registro.pedidos.asReversed().map { it.visible() },
            stock = registro.pizzeria.stock(),
            repartidores = registro.pizzeria.repartidores().map { RepartidorVisible(it.nombre, it.locationKm, it.available) }
        )
    }

    private fun Pedido.visible() = PedidoVisible(
        id, cliente.nombre, estado, repartidor?.nombre, productos.groupingBy { it }.eachCount(),
        calcularTotal(), notas, cliente, date, size
    )
}
