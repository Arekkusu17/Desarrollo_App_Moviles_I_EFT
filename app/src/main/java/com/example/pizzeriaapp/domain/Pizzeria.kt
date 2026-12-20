package com.example.pizzeriaapp.domain

import java.math.BigDecimal

class Pizzeria(
    stockInicial: Map<String, Int> = mapOf("Masa" to 10, "Salsa" to 10, "Queso" to 20, "Pepperoni" to 5),
    private val repartidores: List<Repartidor> = listOf(
        Repartidor("Repartidor A", "Contacto de prueba A", 1),
        Repartidor("Repartidor B", "Contacto de prueba B", 5),
        Repartidor("Repartidor C", "Contacto de prueba C", 9)
    )
) {
    val catalogo = listOf(
        PromotionalPizza("Napolitana", BigDecimal("10000"), mapOf("Masa" to 1, "Salsa" to 1, "Queso" to 2)),
        Producto("Pepperoni", BigDecimal("12000"), mapOf("Masa" to 1, "Salsa" to 1, "Queso" to 2, "Pepperoni" to 1)),
        PromotionalCombo("Combo familiar", BigDecimal("22000"), mapOf("Masa" to 2, "Salsa" to 2, "Queso" to 4, "Pepperoni" to 1))
    )

    private val inventario = Inventory(stockInicial)

    fun repartidores(): List<Repartidor> = repartidores

    fun stock(): Map<String, Int> = inventario.quantities()

    fun reabastecer(ingrediente: String, cantidad: Int) {
        inventario.replenish(ingrediente, cantidad)
    }

    fun confirmar(id: Int, cliente: Cliente, productos: List<Producto>, notas: String?, size: PizzaSize = PizzaSize.MEDIUM): Pedido {
        val pedido = Pedido(id, cliente, productos, notas, size = size)
        val requisitos = requiredIngredients(pedido.productos)
        val faltantes = inventario.missingIngredients(requisitos)
        require(faltantes.isEmpty()) {
            "Stock insuficiente. Faltan " + faltantes.entries.joinToString { "${it.key}: ${it.value}" }
        }
        check(inventario.consume(requisitos))
        asignar(pedido)
        return pedido
    }

    fun avanzar(pedido: Pedido) {
        when (pedido.estado) {
            OrderStatus.PREPARING -> pedido.cambiarEstado(OrderStatus.READY)
            OrderStatus.READY -> {
                if (pedido.repartidor == null) asignar(pedido)
                check(pedido.repartidor != null) { "El pedido sigue listo hasta que haya un repartidor disponible." }
                pedido.cambiarEstado(OrderStatus.ON_THE_WAY)
            }
            OrderStatus.ON_THE_WAY -> checkNotNull(pedido.repartidor).entregarPedido(pedido)
            OrderStatus.DELIVERED -> Unit
        }
    }

    private fun asignar(pedido: Pedido) {
        nearestAvailable(repartidores, pedido.cliente)?.let(pedido::assignDeliveryPerson)
    }
}
