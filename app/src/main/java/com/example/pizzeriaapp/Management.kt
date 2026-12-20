package com.example.pizzeriaapp

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.pizzeriaapp.domain.Cliente
import com.example.pizzeriaapp.domain.OrderStatus
import com.example.pizzeriaapp.persistencia.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun Cliente.fields(notes: String) = mapOf(
    DatoPedido.NOMBRE to nombre, DatoPedido.CONTACTO to contacto, DatoPedido.CORREO to correo,
    DatoPedido.DIRECCION to direccion, DatoPedido.DISTANCIA to locationKm.toString(), DatoPedido.NOTAS to notes
)

@Composable
internal fun CustomerPicker(customers: List<Customer>, select: (Customer) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton({ open = true }) { Text("Usar cliente registrado") }
        DropdownMenu(open, { open = false }) {
            customers.sortedBy { it.data.nombre }.forEach { customer ->
                DropdownMenuItem(text = { Text("${customer.data.nombre} · ${customer.key}") },
                    onClick = { select(customer); open = false })
            }
        }
    }
}

@Composable
private fun DeleteDialog(title: String, explanation: String, dismiss: () -> Unit, confirm: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(title) }, text = { Text(explanation) },
        confirmButton = {
            TextButton({ confirm(); dismiss() }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
        }, dismissButton = { TextButton(dismiss) { Text("Cancelar") } })
}

@Composable
internal fun EventLog(events: List<OrderEvent>, title: String, initial: Boolean = false) {
    if (events.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(initial) }
    val format = remember { SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault()) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton({ open = !open }) { Text(if (open) "Ocultar · $title" else "$title (${events.size})") }
        androidx.compose.animation.AnimatedVisibility(open) {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(events.asReversed()) { event ->
                    Column {
                        Text("#${event.id}  ·  " + if (event.time == 0L) "Registro anterior" else format.format(Date(event.time)),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(event.message, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
internal fun OrderActions(order: PedidoVisible, events: List<OrderEvent>, enabled: Boolean,
    edit: (PedidoVisible) -> Unit, delete: (PedidoVisible) -> Unit) {
    var deleting by remember { mutableStateOf(false) }
    EventLog(events, "Historial")
    Row {
        if (order.estado == OrderStatus.PREPARING) {
            OutlinedButton({ edit(order) }, enabled = enabled) { Text("Editar") }
        }
        if (order.estado != OrderStatus.ON_THE_WAY) {
            TextButton({ deleting = true }, enabled = enabled) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
        }
    }
    if (deleting) DeleteDialog("¿Eliminar pedido #${order.id}?",
        if (order.estado == OrderStatus.DELIVERED) "Se conservará el historial de entrega."
        else "Se devolverán los ingredientes y se liberará la reserva de reparto.",
        { deleting = false }, { delete(order) })
}

@Composable
internal fun CustomersScreen(state: EstadoPedidos, model: PedidosViewModel, modifier: Modifier) {
    var search by rememberSaveable { mutableStateOf("") }
    var reverse by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<BorradorPedido?>(null) }
    var original by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<Customer?>(null) }
    val enabled = state.cargado && state.proceso == null
    val matches = state.directory.customers.filter {
        listOf(it.data.nombre, it.key, it.data.contacto, it.preferences, it.data.direccion)
            .any { field -> field.contains(search.trim(), true) }
    }.sortedBy { it.data.nombre.lowercase() }
    LazyColumn(modifier.imePadding(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Button({ original = null; editing = BorradorPedido() }, Modifier.fillMaxWidth(), enabled = enabled) {
                Text("Nuevo cliente")
            }
            OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), label = { Text("Buscar cliente") }, singleLine = true)
            TextButton({ reverse = !reverse }) { Text(if (reverse) "Nombre · Z a A" else "Nombre · A a Z") }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (matches.isEmpty() && enabled) Text("No hay clientes para mostrar.")
        }
        items(if (reverse) matches.asReversed() else matches, key = { it.key }) { customer ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(customer.data.nombre, style = MaterialTheme.typography.titleLarge)
                    Text(customer.key)
                    Text("${customer.data.contacto} · ${customer.data.direccion} · ${customer.data.locationKm} km")
                    if (customer.preferences.isNotBlank()) Text(customer.preferences)
                    EventLog(state.directory.events.filter { it.email.equals(customer.key, true) }, "Historial del cliente")
                    Row {
                        OutlinedButton({
                            original = customer.key
                            editing = BorradorPedido(customer.data.fields(customer.preferences))
                        }, enabled = enabled) { Text("Editar") }
                        TextButton({ deleting = customer }, enabled = enabled) {
                            Text("Eliminar", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
    deleting?.let { customer ->
        DeleteDialog("¿Eliminar a ${customer.data.nombre}?", "Los pedidos conservarán sus datos originales.",
            { deleting = null }, { model.deleteCustomer(customer) })
    }
    editing?.let { draft ->
        AlertDialog(onDismissRequest = { if (enabled) editing = null },
            title = { Text(if (original == null) "Nuevo cliente" else "Editar cliente") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DatoPedido.entries.forEach { field ->
                        val error = draft.error(field).takeIf { field in draft.datos }
                        OutlinedTextField(draft.valor(field), {
                            editing = draft.copy(datos = draft.datos + (field to it))
                        }, label = { Text(if (field == DatoPedido.NOTAS) "Preferencias" else field.etiqueta) },
                            enabled = enabled, singleLine = true, isError = error != null,
                            supportingText = error?.let { { Text(it) } })
                    }
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }, confirmButton = {
                Button({
                    model.saveCustomer(original, Customer(draft.cliente(), draft.valor(DatoPedido.NOTAS).trim())) {
                        editing = null
                    }
                }, enabled = enabled && DatoPedido.entries.none { draft.error(it) != null }) { Text("Guardar") }
            }, dismissButton = { TextButton({ editing = null }, enabled = enabled) { Text("Cancelar") } })
    }
}
