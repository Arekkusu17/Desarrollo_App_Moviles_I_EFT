package com.example.pizzeriaapp.persistencia

import android.util.AtomicFile
import com.example.pizzeriaapp.domain.Cliente
import com.example.pizzeriaapp.domain.OrderStatus
import com.example.pizzeriaapp.domain.PizzaSize
import com.example.pizzeriaapp.domain.Pedido
import com.example.pizzeriaapp.domain.Pizzeria
import com.example.pizzeriaapp.domain.ProductCategory
import com.example.pizzeriaapp.domain.Producto
import com.example.pizzeriaapp.domain.PromotionalCombo
import com.example.pizzeriaapp.domain.PromotionalPizza
import com.example.pizzeriaapp.domain.Repartidor
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.time.LocalDate

internal data class Customer(val data: Cliente, val preferences: String = "") {
    val key get() = data.correo.trim().lowercase()
}

internal data class OrderEvent(val id: Int, val email: String, val time: Long, val message: String,
    val remindAt: Long = 0L
)

internal data class RegistroPedidos(
    val pizzeria: Pizzeria = Pizzeria(),
    val pedidos: List<Pedido> = emptyList(),
    val customers: List<Customer> = emptyList(),
    val events: List<OrderEvent> = emptyList()
)

internal class ArchivoPedidos(directorio: File) {
    private val archivo = AtomicFile(File(directorio, "pedidos.json"))

    fun leer(): RegistroPedidos {
        val contenido = try {
            archivo.readFully().decodeToString()
        } catch (error: FileNotFoundException) {
            if (archivo.baseFile.exists()) throw error
            return RegistroPedidos()
        }
        val raiz = JSONObject(contenido)
        val repartidores = raiz.getJSONArray("repartidores").map {
            Repartidor(getString("nombre"), getString("contacto"), getInt("km"), getBoolean("disponible"))
        }
        val pizzeria = Pizzeria(raiz.getJSONObject("stock").cantidades(), repartidores)
        val pedidos = raiz.getJSONArray("pedidos").map {
            val cliente = getJSONObject("cliente").run {
                Cliente(getString("nombre"), getString("contacto"), getString("correo"), getString("direccion"), getInt("km"))
            }
            val productos = getJSONArray("productos").map {
                val nombre = getString("nombre")
                val precio = getString("precio").toBigDecimal()
                val ingredientes = getJSONObject("ingredientes").cantidades()
                val producto = when (getString("tipo")) {
                    "pizza_promocional" -> PromotionalPizza(nombre, precio, ingredientes)
                    "combo_promocional" -> PromotionalCombo(nombre, precio, ingredientes)
                    else -> Producto(nombre, precio, ingredientes, ProductCategory.valueOf(getString("categoria")))
                }
                List(getInt("cantidad")) { producto }
            }.flatten()
            Pedido(
                getInt("id"), cliente, productos, optString("notas").takeIf(String::isNotEmpty),
                LocalDate.parse(getString("fecha")), OrderStatus.valueOf(getString("estado")),
                optInt("repartidor", -1).takeIf { it >= 0 }?.let(repartidores::get),
                PizzaSize.valueOf(optString("size", PizzaSize.MEDIUM.name))
            )
        }
        // Solo migrar si falta la clave. Una lista vacía puede ser una eliminación explícita.
        val customers = if (raiz.has("customers")) raiz.getJSONArray("customers").map {
            Customer(Cliente(getString("nombre"), getString("contacto"), getString("correo"),
                getString("direccion"), getInt("km")), optString("preferences"))
        } else pedidos.asReversed().map { Customer(it.cliente) }.distinctBy { it.key }
        val events = raiz.optJSONArray("events")?.map {
            OrderEvent(getInt("id"), getString("email"), getLong("time"), getString("message"), optLong("remindAt", 0L))
        } ?: pedidos.map {
            OrderEvent(it.id, it.cliente.correo, 0, "Estado inicial · ${it.estado.label}")
        }
        return RegistroPedidos(pizzeria, pedidos, customers, events)
    }

    fun guardar(registro: RegistroPedidos) {
        val repartidores = registro.pizzeria.repartidores()
        val raiz = JSONObject()
            .put("customers", JSONArray(registro.customers.map {
                val data = it.data
                JSONObject().put("nombre", data.nombre).put("contacto", data.contacto)
                    .put("correo", data.correo).put("direccion", data.direccion)
                    .put("km", data.locationKm).put("preferences", it.preferences)
            }))
            .put("events", JSONArray(registro.events.map {
                JSONObject().put("id", it.id).put("email", it.email)
                    .put("time", it.time).put("message", it.message).put("remindAt", it.remindAt)
            }))
            .put("stock", JSONObject(registro.pizzeria.stock()))
            .put("repartidores", JSONArray(repartidores.map {
                JSONObject().put("nombre", it.nombre).put("contacto", it.contacto)
                    .put("km", it.locationKm).put("disponible", it.available)
            }))
            .put("pedidos", JSONArray(registro.pedidos.map { pedido ->
                val cliente = pedido.cliente
                JSONObject()
                    .put("size", pedido.size.name)
                    .put("id", pedido.id).put("fecha", pedido.date.toString()).put("estado", pedido.estado.name)
                    .put("repartidor", repartidores.indexOf(pedido.repartidor))
                    .put("notas", pedido.notas.orEmpty())
                    .put("cliente", JSONObject().put("nombre", cliente.nombre).put("contacto", cliente.contacto)
                        .put("correo", cliente.correo).put("direccion", cliente.direccion).put("km", cliente.locationKm))
                    .put("productos", JSONArray(pedido.productos.groupingBy { it }.eachCount().map { (producto, cantidad) ->
                        val tipo = when (producto) {
                            is PromotionalPizza -> "pizza_promocional"
                            is PromotionalCombo -> "combo_promocional"
                            else -> "normal"
                        }
                        JSONObject().put("nombre", producto.nombre).put("precio", producto.precio.toPlainString())
                            .put("ingredientes", JSONObject(producto.ingredientes)).put("categoria", producto.category.name)
                            .put("tipo", tipo).put("cantidad", cantidad)
                    }))
            }))

        val salida = archivo.startWrite()
        try {
            salida.write(raiz.toString().encodeToByteArray())
            archivo.finishWrite(salida)
        } catch (error: Exception) {
            archivo.failWrite(salida)
            throw error
        }
    }

    private fun JSONObject.cantidades() = keys().asSequence().associateWith(::getInt)

    private fun <T> JSONArray.map(leer: JSONObject.() -> T): List<T> =
        List(length()) { getJSONObject(it).leer() }
}
