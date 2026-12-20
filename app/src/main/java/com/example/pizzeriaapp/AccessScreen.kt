package com.example.pizzeriaapp

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.pizzeriaapp.domain.OrderStatus
import com.example.pizzeriaapp.domain.money
import com.example.pizzeriaapp.persistencia.EstadoPedidos
import com.example.pizzeriaapp.persistencia.PedidoVisible
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items

@Composable
internal fun AccessScreen(app: PizzeriaApplication) {
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val store = remember { app.getSharedPreferences("demo_access", 0) }
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var resetting by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val account = DemoAccount.find(email)

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.safeDrawingPadding().imePadding(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PizzeriaBanner()
                Text(if (resetting) "Recuperar acceso" else "Iniciar sesión", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), enabled = !busy && !resetting,
                    label = { Text("Correo") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                if (resetting) {
                    Text("Ingresa la clave de recuperación local de $email incluida en la guía de demostración.")
                    OutlinedTextField(code, { code = it.trim().take(12) }, Modifier.fillMaxWidth(),
                        enabled = !busy, label = { Text("Clave de recuperación") }, singleLine = true)
                }
                OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), enabled = !busy,
                    label = { Text(if (resetting) "Nueva contraseña" else "Contraseña") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                androidx.compose.animation.AnimatedVisibility(message.isNotEmpty()) {
                    Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = {
                    focus.clearFocus()
                    when {
                        account == null -> message = "Usa el correo de una cuenta de demostración."
                        resetting && code.length != 12 -> message = "La clave de recuperación tiene 12 caracteres."
                        resetting && password.trim().length < 8 -> message = "Usa al menos 8 caracteres."
                        else -> {
                            busy = true
                            val input = password
                            scope.launch {
                                val validRecovery = !resetting || withContext(Dispatchers.Default) {
                                    DemoPassword.matches(code, account.recoveryHash)
                                }
                                val ok = validRecovery && withContext(Dispatchers.IO) {
                                    if (resetting) {
                                        store.edit().putString(account.email, DemoPassword.encode(input)).commit()
                                    } else DemoPassword.matches(input, store.getString(account.email, null))
                                }
                                busy = false
                                when {
                                    !validRecovery -> message = "Clave de recuperación incorrecta."
                                    !ok -> message = if (resetting) "No se pudo guardar la clave." else "Contraseña incorrecta."
                                    resetting -> {
                                        resetting = false
                                        code = ""
                                        password = ""
                                        message = "Contraseña actualizada. Inicia sesión."
                                    }
                                    else -> app.session = account
                                }
                            }
                        }
                    }
                }, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
                    Text(if (busy) "Procesando…" else if (resetting) "Guardar contraseña" else "Entrar")
                }
                TextButton(onClick = {
                    focus.clearFocus()
                    message = ""
                    code = ""
                    password = ""
                    if (resetting) resetting = false
                    else if (account == null) message = "Primero ingresa un correo de demostración."
                    else resetting = true
                }, enabled = !busy) { Text(if (resetting) "Volver al inicio de sesión" else "Olvidé mi contraseña") }
                if (!resetting) {
                    Text("Perfiles de prueba · Clave inicial " + DemoPassword.INITIAL, style = MaterialTheme.typography.titleSmall)
                    DemoAccount.entries.forEach { demo ->
                        Surface(onClick = { email = demo.email; password = ""; message = "" },
                            enabled = !busy, shape = MaterialTheme.shapes.medium,
                            color = if (account == demo) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(demo.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                                Text(demo.email, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PersonalOrders(
    account: DemoAccount, state: EstadoPedidos, modifier: Modifier,
    error: String?, advance: (PedidoVisible) -> Unit
) {
    val orders = state.pedidos.filter { account.canView(it.email, it.repartidor) }
    val events = remember(state.directory.events, account) {
        state.directory.events.filter { account.isDriver || it.email.equals(account.email, true) }
    }
    val byOrder = remember(events) { events.groupBy { it.id } }
    LazyColumn(modifier, contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Mis pedidos", style = MaterialTheme.typography.headlineMedium) }
        if (account == DemoAccount.CUSTOMER) item {
            EventLog(events, "Avisos y promociones", true)
        }
        state.proceso?.let { item { Text(it) } }
        (state.error ?: error)?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        if (state.cargado && orders.isEmpty()) item {
            Text(if (account == DemoAccount.CUSTOMER) "Aún no hay pedidos para ${account.email}."
                else "Todavía no tienes entregas asignadas.")
        }
        items(orders, key = { it.id }) { order ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pedido #${order.id} · ${order.estado.label}", style = MaterialTheme.typography.titleMedium)
                    DeliveryProgress(order.estado)
                    Text(order.size.label + " · " + order.productos.entries.joinToString { "${it.value} × ${it.key.nombre}" })
                    Text("${order.cliente} · ${money(order.totales.total)}")
                    if (account.isDriver) {
                        Text(order.customer.direccion)
                        order.notas?.let { Text("Indicaciones · $it") }
                    }
                    EventLog(byOrder[order.id].orEmpty(), "Historial")
                    if (account.isDriver && order.estado in listOf(OrderStatus.READY, OrderStatus.ON_THE_WAY)) {
                        Button({ advance(order) }, enabled = state.proceso == null) {
                            Text(if (order.estado == OrderStatus.READY) "Iniciar reparto" else "Confirmar entrega")
                        }
                    }
                }
            }
        }
    }
}
