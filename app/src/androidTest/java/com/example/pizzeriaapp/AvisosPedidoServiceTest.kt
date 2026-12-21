package com.example.pizzeriaapp

import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.pizzeriaapp.domain.Cliente
import com.example.pizzeriaapp.domain.OrderStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class AvisosPedidoServiceTest {
    private val app get() = ApplicationProvider.getApplicationContext<TestPizzeria>()

    @Test fun serviceStartsRouteAndConfirmsDelivery() {
        ActivityScenario.launch(MainActivity::class.java).use {
            runBlocking {
                val repo = app.repositorio
                val customer = Cliente("Ana", "12345678", "ana@example.com", "Calle Uno", 1)
                assertTrue(repo.confirmar(customer, listOf(repo.catalogo.first()), null))
                val id = repo.estado.value.pedidos.first().id
                val ready = requireNotNull(repo.avanzar(id, OrderStatus.PREPARING))
                suspend fun waitFor(status: OrderStatus) = withTimeout(10000L) {
                    repo.estado.first { state ->
                        state.proceso == null && state.pedidos.any { it.id == id && it.estado == status }
                    }.pedidos.single { it.id == id }
                }
                AvisosPedidoService.avanzar(app, ready)
                val onRoute = waitFor(OrderStatus.ON_THE_WAY)
                assertTrue(app.events.any { it.id == id && it.remindAt > it.time })
                AvisosPedidoService.avanzar(app, onRoute)
                waitFor(OrderStatus.DELIVERED)
                assertTrue(app.events.any { it.id == id && it.message == "Entregado" })
                assertTrue(app.events.last().message.startsWith("Promoción"))
                assertTrue(repo.estado.value.repartidores.first().disponible)
            }
        }
    }
}
