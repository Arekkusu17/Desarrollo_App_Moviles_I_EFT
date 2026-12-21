package com.example.pizzeriaapp

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.example.pizzeriaapp.domain.*
import com.example.pizzeriaapp.persistencia.EstadoPedidos
import com.example.pizzeriaapp.persistencia.PedidoVisible
import com.example.pizzeriaapp.ui.theme.PizzeriaAppTheme
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class PedidosComposeTest {
    @get:Rule val compose = createComposeRule()
    private val pizza = Pizzeria().catalogo.first()
    private val customer = Cliente("Ana", "12345678", "ana@example.com", "Calle Uno", 1)
    private val order = PedidoVisible(83, "Ana", OrderStatus.PREPARING, "Repartidor A",
        mapOf(pizza to 1), calculateTotals(listOf(pizza)), null, customer, LocalDate.now(), PizzaSize.MEDIUM)
    private val state = EstadoPedidos(cargado = true, proceso = null, pedidos = listOf(order))

    @Composable private fun orders(modifier: Modifier = Modifier) {
        ListaPedidos(state, 0, modifier.fillMaxSize(), null, false, null,
            recargar = {}, nuevo = {}, edit = {}, delete = {}, avanzar = {}, compartir = {}, exportar = {})
    }

    @Test fun formRejectsInvalidEmailAndRequiresProduct() {
        val app = ApplicationProvider.getApplicationContext<TestPizzeria>()
        val model = compose.runOnUiThread { PedidosViewModel(app, SavedStateHandle()) }
        compose.runOnUiThread {
            model.useCustomer(com.example.pizzeriaapp.persistencia.Customer(customer))
            model.editar(DatoPedido.CORREO, "ana")
        }
        compose.setContent { PizzeriaAppTheme { FormularioPedido(model, state, Modifier.fillMaxSize()) {} } }
        compose.onNodeWithContentDescription("Agregar Napolitana").performClick()
        val columns = compose.onAllNodes(hasScrollToIndexAction())
        val form = columns[columns.fetchSemanticsNodes().lastIndex]
        form.performScrollToNode(hasText("Ingresa un correo válido."))
        compose.onNodeWithText("Ingresa un correo válido.").assertIsDisplayed()
        form.performScrollToNode(hasText("Confirmar pedido"))
        compose.onNodeWithText("Confirmar pedido").assertIsNotEnabled()
        form.performScrollToNode(hasText("Correo"))
        compose.onNode(hasText("Correo") and hasSetTextAction()).performTextReplacement("ana@example.com")
        form.performScrollToNode(hasText("Confirmar pedido"))
        compose.onNodeWithText("Confirmar pedido").assertIsEnabled()
    }

    @Test fun statusFilterHidesAndRestoresOrder() {
        compose.setContent { PizzeriaAppTheme { orders() } }
        compose.onNodeWithText("Buscar y filtrar").performClick()
        compose.onNodeWithText("Entregado").performClick()
        compose.onNodeWithText("No hay pedidos que coincidan.").assertExists()
        compose.onNodeWithText("Pedido #83").assertDoesNotExist()
        compose.onNodeWithText("Todos").performClick()
        compose.onNodeWithText("Pedido #83").assertExists()
    }

    @Test fun listAdaptsToWidthAndOrientation() {
        val config = ApplicationProvider.getApplicationContext<TestPizzeria>().resources.configuration
        val twoColumns = config.orientation == Configuration.ORIENTATION_LANDSCAPE &&
            config.screenWidthDp >= 760
        var compact by mutableStateOf(false)
        compose.setContent {
            PizzeriaAppTheme {
                orders(if (compact) Modifier.requiredWidth(390.dp) else Modifier)
            }
        }
        // Primero se verifica la ventana real del teléfono o la tablet.
        val columns = compose.onAllNodes(hasScrollToIndexAction())
        columns.assertCountEquals(if (twoColumns) 2 else 1)
        if (twoColumns) {
            val controls = compose.onNodeWithText("Acciones").assertIsDisplayed()
            val orderTitle = compose.onNodeWithText("Pedido #83").assertIsDisplayed()
            check(controls.fetchSemanticsNode().boundsInRoot.right <
                orderTitle.fetchSemanticsNode().boundsInRoot.left)
        } else {
            compose.onNodeWithText("Acciones").assertDoesNotExist()
            compose.onNodeWithText("Nuevo pedido").assertIsDisplayed()
        }
        compose.runOnIdle { compact = true }
        columns.assertCountEquals(1)
        compose.onNodeWithText("Acciones").assertDoesNotExist()
        compose.onNodeWithText("Nuevo pedido").assertIsDisplayed()
    }
}
