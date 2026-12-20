package com.example.pizzeriaapp

import android.app.Application
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.pizzeriaapp.domain.Cliente
import com.example.pizzeriaapp.domain.OrderStatus
import com.example.pizzeriaapp.domain.PizzaSize
import com.example.pizzeriaapp.domain.Producto
import com.example.pizzeriaapp.persistencia.PedidoVisible
import kotlinx.coroutines.launch
import com.example.pizzeriaapp.persistencia.Customer

internal enum class DatoPedido(val etiqueta: String) {
    NOMBRE("Nombre"),
    CONTACTO("Teléfono o contacto"),
    CORREO("Correo"),
    DIRECCION("Dirección"),
    DISTANCIA("Ubicación en km (0 a 100)"),
    NOTAS("Notas (opcional)")
}

internal data class BorradorPedido(
    val datos: Map<DatoPedido, String> = emptyMap(),
    val cantidades: Map<Int, Int> = emptyMap()
) {
    fun valor(dato: DatoPedido) = datos[dato].orEmpty()

    fun error(dato: DatoPedido): String? {
        val valor = valor(dato).trim()
        return when (dato) {
            DatoPedido.NOMBRE, DatoPedido.CONTACTO, DatoPedido.DIRECCION ->
                "Completa este campo.".takeIf { valor.isBlank() }
            DatoPedido.CORREO -> "Ingresa un correo válido.".takeUnless {
                android.util.Patterns.EMAIL_ADDRESS.matcher(valor).matches()
            }
            DatoPedido.DISTANCIA -> "Ingresa un número entero entre 0 y 100.".takeUnless {
                valor.toIntOrNull() in 0..100
            }
            DatoPedido.NOTAS -> null
        }
    }

    fun cliente() = Cliente(
        valor(DatoPedido.NOMBRE).trim(), valor(DatoPedido.CONTACTO).trim(),
        valor(DatoPedido.CORREO).trim(), valor(DatoPedido.DIRECCION).trim(),
        valor(DatoPedido.DISTANCIA).trim().toInt()
    )
}

internal class PedidosViewModel(app: Application, savedState: SavedStateHandle) : AndroidViewModel(app) {
    private val pizzeria = app as PizzeriaApplication
    private val repositorio = pizzeria.repositorio
    val estado = repositorio.estado
    val alimentacion = pizzeria.alimentacion
    val catalogo = repositorio.catalogo

    var pizzaSize by mutableStateOf(PizzaSize.MEDIUM)
    val editId = savedState.get<Int>("editId")

    var borrador by mutableStateOf(restaurar(savedState.get<Bundle>("borrador")))
        private set
    var guardando by mutableStateOf(false)
        private set
    var guardado by mutableStateOf(false)
        private set
    var errorAviso by mutableStateOf<String?>(null)
        private set

    init {
        savedState.get<Bundle>("borrador")?.getString("size")?.let { pizzaSize = PizzaSize.valueOf(it) }
        savedState.setSavedStateProvider("borrador") {
            Bundle().apply {
                putString("size", pizzaSize.name)
                borrador.datos.forEach { (dato, valor) -> putString(dato.name, valor) }
                putIntArray("cantidades", IntArray(catalogo.size) { borrador.cantidades[it] ?: 0 })
            }
        }
        viewModelScope.launch {
            repositorio.cargar()
            if (editId != null && !savedState.contains("borrador")) {
                estado.value.pedidos.find { it.id == editId }?.let { order ->
                    pizzaSize = order.size
                    borrador = BorradorPedido(order.customer.fields(order.notas.orEmpty()),
                        catalogo.indices.associateWith { index ->
                            order.productos.entries.firstOrNull { it.key.nombre == catalogo[index].nombre }?.value ?: 0
                        })
                }
            }
        }
    }

    fun useCustomer(customer: Customer) {
        borrador = borrador.copy(datos = customer.data.fields(customer.preferences))
    }

    fun saveCustomer(key: String?, customer: Customer, onSaved: () -> Unit) {
        viewModelScope.launch { if (repositorio.saveCustomer(key, customer)) onSaved() }
    }

    fun deleteCustomer(customer: Customer) {
        viewModelScope.launch { repositorio.deleteCustomer(customer.key) }
    }

    fun deleteOrder(order: PedidoVisible) {
        viewModelScope.launch { repositorio.deleteOrder(order.id, order.estado) }
    }

    fun editar(dato: DatoPedido, valor: String) {
        borrador = borrador.copy(datos = borrador.datos + (dato to valor))
    }

    fun cantidad(indice: Int, cantidad: Int) {
        borrador = borrador.copy(cantidades = borrador.cantidades + (indice to cantidad))
    }

    fun seleccion(): List<Producto> = catalogo.flatMapIndexed { indice, producto ->
        List(borrador.cantidades[indice] ?: 0) { producto }
    }

    fun confirmar() {
        if (guardando || guardado || DatoPedido.entries.any { borrador.error(it) != null }) return
        val productos = seleccion()
        if (productos.isEmpty()) return
        val cliente = borrador.cliente()
        val notas = borrador.valor(DatoPedido.NOTAS).trim().ifBlank { null }
        guardando = true
        viewModelScope.launch {
            try {
                guardado = repositorio.confirmar(cliente, productos, notas, editId, pizzaSize)
            } finally {
                guardando = false
            }
        }
    }

    fun avanzar(pedido: PedidoVisible) {
        errorAviso = null
        when (pedido.estado) {
            OrderStatus.PREPARING -> viewModelScope.launch { repositorio.avanzar(pedido.id, pedido.estado) }
            OrderStatus.READY, OrderStatus.ON_THE_WAY -> {
                try {
                    AvisosPedidoService.avanzar(pizzeria, pedido)
                } catch (error: IllegalStateException) {
                    errorAviso = "No pudimos iniciar la actualización. Vuelve a intentarlo desde esta pantalla."
                } catch (error: SecurityException) {
                    errorAviso = "Android bloqueó el servicio de pedidos. Vuelve a intentarlo."
                }
            }
            OrderStatus.DELIVERED -> Unit
        }
    }

    fun reabastecer(ingrediente: String) {
        viewModelScope.launch { repositorio.reabastecer(ingrediente) }
    }

    fun recargar() {
        viewModelScope.launch { repositorio.cargar(forzar = true) }
    }

    private fun restaurar(datos: Bundle?): BorradorPedido = BorradorPedido(
        datos = DatoPedido.entries.mapNotNull { dato -> datos?.getString(dato.name)?.let { dato to it } }.toMap(),
        cantidades = datos?.getIntArray("cantidades")?.mapIndexed { indice, cantidad -> indice to cantidad }
            ?.toMap().orEmpty()
    )
}
