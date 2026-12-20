package com.example.pizzeriaapp

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.flowWithLifecycle
import com.example.pizzeriaapp.domain.money
import com.example.pizzeriaapp.persistencia.ContratosPedidos
import com.example.pizzeriaapp.persistencia.EstadoPedidos
import com.example.pizzeriaapp.persistencia.PedidoVisible
import com.example.pizzeriaapp.ui.theme.PizzeriaAppTheme

abstract class PantallaActivity(private val titulo: String, private val inicio: Boolean = false) : ComponentActivity() {
    internal val modelo by viewModels<PedidosViewModel>()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.pantalla_entrada, R.anim.pantalla_salida)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.pantalla_entrada, R.anim.pantalla_salida)
        } else if (!inicio) {
            fundidoCompatible()
        }
        enableEdgeToEdge()
        setContent {
            val flujo = remember { modelo.estado.flowWithLifecycle(lifecycle) }
            val estado by flujo.collectAsState(EstadoPedidos())
            PizzeriaAppTheme {
                val app = application as PizzeriaApplication
                val account = app.session
                if (account == null) {
                    AccessScreen(app)
                    return@PizzeriaAppTheme
                }
                if (!inicio && account != DemoAccount.ADMIN) {
                    androidx.compose.runtime.LaunchedEffect(account) {
                        startActivity(Intent(this@PantallaActivity, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                    }
                    return@PizzeriaAppTheme
                }
                val entrada = remember { MutableTransitionState(!inicio).apply { targetState = true } }
                AnimatedVisibility(entrada, enter = fadeIn(tween(220))) {
                    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
                        if (inicio) TopAppBar(
                            title = { Text(account.title) },
                            actions = {
                                androidx.compose.material3.TextButton(onClick = { app.session = null }) {
                                    Text("Cerrar sesión")
                                }
                            }
                        ) else TopAppBar(
                            title = { Text(if (modelo.editId != null) "Editar pedido #${modelo.editId}" else titulo, style = MaterialTheme.typography.titleLarge) },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            ),
                            navigationIcon = {
                                IconButton(onClick = ::finish) {
                                    Icon(painterResource(R.drawable.ic_volver), contentDescription = "Volver")
                                }
                            }
                        )
                    }) { insets ->
                        val content = Modifier.fillMaxSize().padding(insets)
                        if (account == DemoAccount.ADMIN) Contenido(estado, content)
                        else PersonalOrders(account, estado, content, modelo.errorAviso, modelo::avanzar)
                    }
                }
            }
        }
    }

    override fun finish() {
        super.finish()
        if (Build.VERSION.SDK_INT < 34) fundidoCompatible()
    }

    @Suppress("DEPRECATION")
    private fun fundidoCompatible() {
        overridePendingTransition(R.anim.pantalla_entrada, R.anim.pantalla_salida)
    }

    @Composable
    internal abstract fun Contenido(estado: EstadoPedidos, modifier: Modifier)
}

class MainActivity : PantallaActivity("Pizzería", inicio = true) {
    @Composable
    internal override fun Contenido(estado: EstadoPedidos, modifier: Modifier) {
        val eventos = remember { modelo.alimentacion.flowWithLifecycle(lifecycle) }
        val alimentacion by eventos.collectAsState(null)
        InicioPizzeria(estado, alimentacion, modelo::recargar, modifier,
            pedidos = { startActivity(PedidosActivity.abrir(this)) },
            clientes = { startActivity(Intent(this, ClientesActivity::class.java)) },
            repartidores = { startActivity(Intent(this, RepartidoresActivity::class.java)) }
        )
    }
}

class PedidosActivity : PantallaActivity("Pedidos") {
    private var permisoRechazado by mutableStateOf(false)
    private var avisosHabilitados by mutableStateOf(false)
    private val formulario = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { resultado ->
        if (resultado.resultCode == RESULT_OK) {
            Toast.makeText(this, "Pedido guardado.", Toast.LENGTH_SHORT).show()
        }
    }
    private val solicitarPermiso = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        avisosHabilitados = it
        permisoRechazado = !it
    }

    override fun onResume() {
        super.onResume()
        avisosHabilitados = Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (avisosHabilitados) permisoRechazado = false
    }

    @Composable
    internal override fun Contenido(estado: EstadoPedidos, modifier: Modifier) {
        ListaPedidos(
            estado, intent.getIntExtra(EXTRA_PEDIDO, 0), modifier,
            errorAviso = modelo.errorAviso,
            permisoRechazado = permisoRechazado,
            solicitarAvisos = if (Build.VERSION.SDK_INT >= 33 && !avisosHabilitados) {
                { solicitarPermiso.launch(Manifest.permission.POST_NOTIFICATIONS) }
            } else null,
            recargar = modelo::recargar,
            nuevo = { formulario.launch(Intent(this, FormularioPedidoActivity::class.java)) },
            edit = { order ->
                formulario.launch(Intent(this, FormularioPedidoActivity::class.java).putExtra("editId", order.id))
            },
            delete = modelo::deleteOrder,
            avanzar = modelo::avanzar,
            compartir = ::compartir,
            exportar = ::exportar
        )
    }

    private fun compartir(pedido: PedidoVisible) {
        abrirSelector(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Pedido #${pedido.id}\nEstado: ${pedido.estado.label}\nTotal: ${money(pedido.totales.total)}")
        }, "Compartir pedido")
    }

    private fun exportar() {
        val uri = ContratosPedidos.uri
        abrirSelector(Intent(Intent.ACTION_SEND).apply {
            type = ContratosPedidos.mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(contentResolver, "Pedidos", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, "Exportar pedidos")
    }

    private fun abrirSelector(envio: Intent, titulo: String) {
        try {
            startActivity(Intent.createChooser(envio, titulo))
        } catch (error: ActivityNotFoundException) {
            Toast.makeText(this, "No hay una aplicación disponible para compartir.", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        private const val EXTRA_PEDIDO = "pedido"
        internal fun abrir(context: Context, pedido: Int = 0) =
            Intent(context, PedidosActivity::class.java).putExtra(EXTRA_PEDIDO, pedido)
    }
}

class FormularioPedidoActivity : PantallaActivity("Nuevo pedido") {
    @Composable
    internal override fun Contenido(estado: EstadoPedidos, modifier: Modifier) =
        FormularioPedido(modelo, estado, modifier) {
            setResult(RESULT_OK)
            finish()
        }
}

class ClientesActivity : PantallaActivity("Clientes") {
    @Composable
    internal override fun Contenido(estado: EstadoPedidos, modifier: Modifier) =
        CustomersScreen(estado, modelo, modifier)
}

class RepartidoresActivity : PantallaActivity("Repartidores") {
    @Composable
    internal override fun Contenido(estado: EstadoPedidos, modifier: Modifier) =
        DirectorioPizzeria(estado, modelo::recargar, estado.repartidores.map {
            "${it.nombre} · km ${it.km} · ${if (it.disponible) "Disponible" else "Ocupado"}"
        }, "Todavía no hay repartidores.", modifier)
}

class EnlacePedidoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pedido = intent.data?.takeIf { intent.action == Intent.ACTION_VIEW }?.let(::pedidoDelEnlace)
        if (pedido == null) {
            Toast.makeText(this, "El enlace de pedido no es válido.", Toast.LENGTH_LONG).show()
        } else {
            startActivity(PedidosActivity.abrir(this, pedido))
        }
        finish()
    }
}

internal fun pedidoDelEnlace(uri: Uri): Int? {
    val segmentos = uri.pathSegments
    if (uri.scheme != "pizzeriaeft" || uri.encodedAuthority != "pedidos" ||
        segmentos.size != 2 || segmentos.first() != "confirmacion"
    ) return null
    return segmentos.last().toIntOrNull()?.takeIf { it > 0 }
}
