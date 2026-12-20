package com.example.pizzeriaapp

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.pizzeriaapp.persistencia.OrderFilter
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.annotation.DrawableRes
import com.example.pizzeriaapp.domain.ORDER_QUANTITY_RANGE
import com.example.pizzeriaapp.domain.OrderStatus
import com.example.pizzeriaapp.domain.PizzaSize
import com.example.pizzeriaapp.domain.OrderTotals
import com.example.pizzeriaapp.domain.calculateTotals
import com.example.pizzeriaapp.domain.money
import com.example.pizzeriaapp.domain.promotion
import com.example.pizzeriaapp.persistencia.EstadoPedidos
import com.example.pizzeriaapp.persistencia.PedidoVisible
import java.time.LocalDate

@Composable
internal fun InicioPizzeria(
    estado: EstadoPedidos,
    alimentacion: String?,
    recargar: () -> Unit,
    modifier: Modifier,
    pedidos: () -> Unit,
    clientes: () -> Unit,
    repartidores: () -> Unit
) {
    val esquema = MaterialTheme.colorScheme
    val accesos: LazyListScope.(Boolean) -> Unit = { amplio ->
        item { Text("Gestionar", style = MaterialTheme.typography.titleLarge) }
        item { Acceso("Pedidos", "Crear y seguir pedidos", R.drawable.ic_pedidos, pedidos, amplio) }
        item { Acceso("Clientes", "Gestionar datos y preferencias", R.drawable.ic_clientes, clientes, amplio) }
        item { Acceso("Repartidores", "Ver disponibilidad y ubicación", R.drawable.ic_repartidores, repartidores, amplio) }
    }
    val estadoInicio: LazyListScope.() -> Unit = {
        alimentacion?.let { mensaje ->
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = esquema.secondaryContainer,
                    contentColor = esquema.onSecondaryContainer
                ) {
                    Text(mensaje, Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
        }
        if (estado.cargado) item {
            TextButton(recargar, enabled = estado.proceso == null) { Text("Actualizar datos") }
        }
    }
    ColumnasPizzeria(
        modifier = modifier,
        pesoIzquierdo = 1f,
        compacto = {
            item { ResumenInicio(estado) }
            mensajes(estado, recargar)
            accesos(false)
            estadoInicio()
        },
        izquierda = {
            item { ResumenInicio(estado, amplio = true) }
            mensajes(estado, recargar)
            estadoInicio()
        },
        derecha = { accesos(true) }
    )
}

@Composable
private fun ResumenInicio(estado: EstadoPedidos, amplio: Boolean = false) {
    PizzeriaBanner(estado, amplio)
}

@Composable
private fun Acceso(
    titulo: String,
    descripcion: String,
    @DrawableRes icono: Int,
    abrir: () -> Unit,
    amplio: Boolean
) {
    val esquema = MaterialTheme.colorScheme
    Surface(
        onClick = abrir,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = esquema.surface,
        border = BorderStroke(1.dp, esquema.outlineVariant)
    ) {
        Row(
            modifier = Modifier.heightIn(min = if (amplio) 104.dp else 0.dp)
                .padding(if (amplio) 20.dp else 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = RoundedCornerShape(12.dp), color = esquema.primaryContainer,
                contentColor = esquema.onPrimaryContainer) {
                Box(Modifier.size(if (amplio) 56.dp else 44.dp), contentAlignment = Alignment.Center) {
                    Icon(painterResource(icono), contentDescription = null)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(titulo, style = if (amplio) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium)
                Text(descripcion, style = MaterialTheme.typography.bodyMedium, color = esquema.onSurfaceVariant)
            }
            Icon(painterResource(R.drawable.ic_siguiente), contentDescription = null, tint = esquema.primary)
        }
    }
}

@Composable
internal fun FormularioPedido(
    modelo: PedidosViewModel,
    estado: EstadoPedidos,
    modifier: Modifier,
    finalizado: () -> Unit
) {
    val borrador = modelo.borrador
    val seleccion = modelo.seleccion()
    val habilitado = estado.cargado && estado.proceso == null && !modelo.guardando && !modelo.guardado
    BackHandler(enabled = modelo.guardando) {}
    LaunchedEffect(modelo.guardado) {
        if (modelo.guardado) finalizado()
    }

    var mostrarStock by rememberSaveable { mutableStateOf(false) }
    val progreso: LazyListScope.() -> Unit = {
        if (!modelo.guardando) {
            mensajes(estado.copy(error = estado.error.takeUnless { estado.cargado }), modelo::recargar)
        }
    }
    val catalogo: LazyListScope.() -> Unit = {
        item { Text("Catálogo", style = MaterialTheme.typography.titleLarge) }
        items(modelo.catalogo.size) { indice ->
            val producto = modelo.catalogo[indice]
            val cantidad = borrador.cantidades[indice] ?: 0
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(producto.nombre, style = MaterialTheme.typography.titleMedium)
                        Text(producto.ingredientes.keys.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                        Text(money(producto.precio), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        producto.promotion()?.let {
                            Text("${it.percentage} % de descuento", color = MaterialTheme.colorScheme.secondary,
                                style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    TextButton(
                        enabled = habilitado && cantidad > 0,
                        onClick = { modelo.cantidad(indice, cantidad - 1) },
                        modifier = Modifier.semantics { contentDescription = "Quitar ${producto.nombre}" },
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) { Text("−") }
                    Text(cantidad.toString(), style = MaterialTheme.typography.titleMedium)
                    TextButton(
                        enabled = habilitado && cantidad < ORDER_QUANTITY_RANGE.last,
                        onClick = { modelo.cantidad(indice, cantidad + 1) },
                        modifier = Modifier.semantics { contentDescription = "Agregar ${producto.nombre}" },
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) { Text("+") }
                }
            }
        }
        item {
            Text("Tamaño del pedido", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PizzaSize.entries.forEach { size ->
                    androidx.compose.material3.FilterChip(modelo.pizzaSize == size,
                        { modelo.pizzaSize = size }, label = { Text(size.label) }, enabled = habilitado)
                }
            }
        }
        if (seleccion.isNotEmpty()) item {
            Panel { Resumen(calculateTotals(seleccion, date = estado.pedidos.find { it.id == modelo.editId }?.date ?: LocalDate.now())) }
        }
    }
    val datos: LazyListScope.(Boolean) -> Unit = { amplio ->
        item {
            Text("Datos del cliente", style = MaterialTheme.typography.titleLarge)
            if (estado.directory.customers.isNotEmpty()) {
                CustomerPicker(estado.directory.customers, modelo::useCustomer)
            }
        }
        items(DatoPedido.entries) { dato ->
            val error = borrador.error(dato).takeIf { dato in borrador.datos }
            OutlinedTextField(
                value = borrador.valor(dato),
                onValueChange = { modelo.editar(dato, it) },
                label = { Text(dato.etiqueta) },
                enabled = habilitado,
                singleLine = dato != DatoPedido.NOTAS,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(keyboardType = when (dato) {
                    DatoPedido.CONTACTO -> KeyboardType.Phone
                    DatoPedido.CORREO -> KeyboardType.Email
                    DatoPedido.DISTANCIA -> KeyboardType.Number
                    else -> KeyboardType.Text
                }),
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (seleccion.isEmpty()) Text("Selecciona al menos un producto.")
                if (estado.error != null) MensajeError(estado.error)
                Button(
                    onClick = modelo::confirmar,
                    modifier = Modifier.fillMaxWidth().heightIn(min = if (amplio) 64.dp else 0.dp),
                    enabled = habilitado && seleccion.isNotEmpty() && DatoPedido.entries.none { borrador.error(it) != null }
                ) { Text(if (modelo.editId == null) "Confirmar pedido" else "Guardar cambios") }
                if (modelo.guardando) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Guardando el pedido…", modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
        }
    }
    val inventario: LazyListScope.() -> Unit = {
        item {
            TextButton(onClick = { mostrarStock = !mostrarStock }) {
                Text(if (mostrarStock) "Ocultar inventario" else "Ver inventario")
            }
            if (mostrarStock) {
                estado.stock.forEach { (ingrediente, cantidad) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$ingrediente: $cantidad", Modifier.weight(1f))
                        TextButton(
                            enabled = habilitado && cantidad < Int.MAX_VALUE,
                            onClick = { modelo.reabastecer(ingrediente) }
                        ) { Text("Agregar 1") }
                    }
                }
            }
        }
    }
    ColumnasPizzeria(
        modifier = modifier.imePadding(),
        pesoIzquierdo = 1f,
        compacto = {
            progreso()
            if (estado.cargado) {
                catalogo()
                datos(false)
                inventario()
            }
        },
        izquierda = {
            progreso()
            if (estado.cargado) {
                catalogo()
                inventario()
            }
        },
        derecha = { if (estado.cargado) datos(true) }
    )
}

@Composable
internal fun ListaPedidos(
    estado: EstadoPedidos,
    pedidoInicial: Int,
    modifier: Modifier,
    errorAviso: String?,
    permisoRechazado: Boolean,
    solicitarAvisos: (() -> Unit)?,
    recargar: () -> Unit,
    nuevo: () -> Unit,
    edit: (PedidoVisible) -> Unit,
    delete: (PedidoVisible) -> Unit,
    avanzar: (PedidoVisible) -> Unit,
    compartir: (PedidoVisible) -> Unit,
    exportar: () -> Unit
) {
    var pedidoActivo by rememberSaveable(pedidoInicial) { mutableStateOf(pedidoInicial) }
    val habilitado = estado.cargado && estado.proceso == null
    var query by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf<OrderStatus?>(null) }
    var oldest by rememberSaveable { mutableStateOf(false) }
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    var customerOnly by rememberSaveable { mutableStateOf(false) }
    val pedidos = if (pedidoActivo == 0) OrderFilter(query, status, oldest, customerOnly).apply(estado.pedidos)
        else estado.pedidos.filter { it.id == pedidoActivo }

    val acciones: LazyListScope.(Boolean) -> Unit = { amplio ->
        mensajes(estado, recargar)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    nuevo,
                    modifier = Modifier.fillMaxWidth().heightIn(min = if (amplio) 64.dp else 0.dp),
                    enabled = habilitado
                ) { Text("Nuevo pedido") }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (estado.pedidos.isNotEmpty()) {
                        if (amplio) {
                            OutlinedButton(exportar, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = habilitado) {
                                Text("Exportar pedidos (CSV)")
                            }
                        } else {
                            TextButton(exportar, enabled = habilitado) { Text("Exportar pedidos (CSV)") }
                        }
                    }
                    if (solicitarAvisos != null) {
                        TextButton(solicitarAvisos) { Text("Habilitar avisos de pedidos") }
                    }
                }
                if (permisoRechazado) Text("Activa las notificaciones en los ajustes de Android para recibir avisos.")
                if (pedidoActivo == 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (pedidos.size == 1) "1 pedido" else "${pedidos.size} pedidos", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TextButton({ filtersOpen = !filtersOpen }) {
                            Text(if (filtersOpen) "Ocultar filtros" else if (query.isNotEmpty() || status != null)
                                "Filtros activos" else "Buscar y filtrar")
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(filtersOpen) {
                        Column {
                            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(),
                                label = { Text(if (customerOnly) "Nombre o correo" else "Buscar en pedidos") }, singleLine = true)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                androidx.compose.material3.FilterChip(customerOnly, { customerOnly = !customerOnly },
                                    label = { Text("Solo cliente") })
                                (listOf(null) + OrderStatus.entries).forEach { value ->
                                    androidx.compose.material3.FilterChip(status == value, { status = value },
                                        label = { Text(value?.label ?: "Todos") })
                                }
                            }
                            TextButton({ oldest = !oldest }) { Text(if (oldest) "Más antiguos primero" else "Más recientes primero") }
                        }
                    }
                    EventLog(estado.directory.events, "Historial de actividad")
                }
                if (pedidoActivo != 0) TextButton(onClick = { pedidoActivo = 0 }) { Text("Ver todos los pedidos") }
            }
        }
    }
    val listado: LazyListScope.(Boolean) -> Unit = { amplio ->
        if (errorAviso != null) item { MensajeError(errorAviso) }
        if (estado.cargado && pedidos.isEmpty()) {
            item {
                Panel {
                    Text(
                        if (pedidoActivo == 0) "No hay pedidos que coincidan."
                        else "El pedido #$pedidoActivo no está registrado en este dispositivo.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        items(pedidos, key = { it.id }) { pedido ->
            Column {
                TarjetaPedido(pedido, habilitado, avanzar, compartir, amplio)
                OrderActions(pedido, estado.directory.events.filter { it.id == pedido.id }, habilitado, edit, delete)
            }
        }
    }
    ColumnasPizzeria(
        modifier = modifier,
        pesoIzquierdo = 0.58f,
        compacto = {
            acciones(false)
            listado(false)
        },
        izquierda = {
            item { Text("Acciones", style = MaterialTheme.typography.titleLarge) }
            acciones(true)
        },
        derecha = {
            if (estado.cargado) item {
                Text(
                    if (pedidoActivo == 0) "Pedidos registrados: ${pedidos.size}" else "Detalle del pedido",
                    style = MaterialTheme.typography.titleLarge
                )
            }
            listado(true)
        }
    )
}

@Composable
private fun TarjetaPedido(
    pedido: PedidoVisible,
    habilitado: Boolean,
    avanzar: (PedidoVisible) -> Unit,
    compartir: (PedidoVisible) -> Unit,
    amplio: Boolean
) {
    var mostrarDesglose by rememberSaveable { mutableStateOf(false) }
    val esquema = MaterialTheme.colorScheme
    Panel {
        Text("Pedido #${pedido.id}", style = MaterialTheme.typography.labelLarge, color = esquema.onSurfaceVariant)
        Text(pedido.cliente, style = MaterialTheme.typography.titleLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            androidx.compose.animation.AnimatedContent(pedido.estado, label = "Estado") { EstadoPedido(it) }
            Text(pedido.repartidor ?: "Por asignar", Modifier.padding(vertical = 5.dp),
                color = esquema.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        DeliveryProgress(pedido.estado)
        Text(pedido.productos.entries.joinToString { (producto, cantidad) -> "${producto.nombre} × $cantidad" })
        Text("${pedido.size.label} · ${pedido.date} · ${pedido.customer.direccion}")
        pedido.notas?.let { Text(it, color = esquema.onSurfaceVariant) }
        HorizontalDivider(color = esquema.outlineVariant)
        androidx.compose.animation.Crossfade(mostrarDesglose, label = "Detalle de precios") { expanded ->
            if (expanded) Resumen(pedido.totales)
            else Importe("Total", money(pedido.totales.total), destacado = true)
        }
        TextButton(onClick = { mostrarDesglose = !mostrarDesglose }) {
            Text(if (mostrarDesglose) "Ocultar desglose" else "Ver desglose")
        }
        if (pedido.estado != OrderStatus.DELIVERED) {
            Button(
                onClick = { avanzar(pedido) },
                modifier = Modifier.fillMaxWidth().heightIn(min = if (amplio) 64.dp else 0.dp),
                enabled = habilitado
            ) {
                Text(when (pedido.estado) {
                    OrderStatus.PREPARING -> "Marcar como listo"
                    OrderStatus.READY -> "Enviar pedido"
                    else -> "Confirmar entrega"
                })
            }
        }
        OutlinedButton(
            onClick = { compartir(pedido) },
            modifier = Modifier.fillMaxWidth().heightIn(min = if (amplio) 56.dp else 0.dp)
        ) {
            Text("Compartir pedido")
        }
    }
}

@Composable
private fun EstadoPedido(estado: OrderStatus) {
    val esquema = MaterialTheme.colorScheme
    val (fondo, tinta) = when (estado) {
        OrderStatus.PREPARING -> esquema.tertiaryContainer to esquema.onTertiaryContainer
        OrderStatus.READY -> esquema.primaryContainer to esquema.onPrimaryContainer
        OrderStatus.ON_THE_WAY -> esquema.primary to esquema.onPrimary
        OrderStatus.DELIVERED -> esquema.secondaryContainer to esquema.onSecondaryContainer
    }
    Surface(shape = RoundedCornerShape(14.dp), color = fondo, contentColor = tinta) {
        Text(estado.label, Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Panel(contenido: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            contenido()
        }
    }
}

@Composable
internal fun DirectorioPizzeria(
    estado: EstadoPedidos,
    recargar: () -> Unit,
    filas: List<String>,
    vacio: String,
    modifier: Modifier
) {
    ListaPizzeria(modifier) {
        mensajes(estado, recargar)
        if (estado.cargado && filas.isEmpty()) item {
            Panel { Text(vacio, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(filas) { fila ->
            Panel { Text(fila, style = MaterialTheme.typography.titleMedium) }
        }
    }
}

@Composable
private fun ColumnasPizzeria(
    modifier: Modifier,
    pesoIzquierdo: Float,
    compacto: LazyListScope.() -> Unit,
    izquierda: LazyListScope.() -> Unit,
    derecha: LazyListScope.() -> Unit
) {
    val horizontal = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
        if (!horizontal || maxWidth < 760.dp) {
            ListaPizzeria(Modifier.fillMaxSize(), compacto)
        } else {
            Row(
                modifier = Modifier.widthIn(max = 1360.dp).fillMaxSize().padding(horizontal = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                val relleno = PaddingValues(top = 20.dp, bottom = 24.dp)
                LazyColumn(
                    modifier = Modifier.weight(pesoIzquierdo),
                    contentPadding = relleno,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = izquierda
                )
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = relleno,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = derecha
                )
            }
        }
    }
}

@Composable
private fun ListaPizzeria(modifier: Modifier, contenido: LazyListScope.() -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        LazyColumn(
            Modifier.widthIn(max = 680.dp).fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = contenido
        )
    }
}

private fun LazyListScope.mensajes(estado: EstadoPedidos, recargar: () -> Unit) {
    val proceso = estado.proceso
    if (proceso != null) item {
        Column(
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(proceso)
        }
    }
    val error = estado.error
    if (error != null) item {
        MensajeError(error)
        if (!estado.cargado) TextButton(recargar) { Text("Reintentar") }
    }
}

@Composable
private fun MensajeError(mensaje: String) {
    Text(mensaje, color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
private fun Resumen(totales: OrderTotals) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Importe("Subtotal", money(totales.subtotal))
        Importe("Descuento", money(totales.discount))
        Importe("Impuesto (19 %)", money(totales.tax))
        HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Importe("Total", money(totales.total), destacado = true)
    }
}

@Composable
private fun Importe(etiqueta: String, monto: String, destacado: Boolean = false) {
    val estilo = if (destacado) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(etiqueta, Modifier.weight(1f), style = estilo)
        Text(monto, style = estilo, color = if (destacado) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
