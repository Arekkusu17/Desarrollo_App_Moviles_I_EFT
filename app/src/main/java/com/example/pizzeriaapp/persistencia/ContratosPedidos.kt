package com.example.pizzeriaapp.persistencia

import android.net.Uri
import com.example.pizzeriaapp.BuildConfig

internal object ContratosPedidos {
    const val autoridad = BuildConfig.APPLICATION_ID + ".pedidos"
    val uri: Uri = Uri.parse("content://$autoridad/pedidos.csv")
    const val mime = "text/csv"
    val columnas = arrayOf("_id", "estado", "total_clp")
}

internal fun pedidosCsv(pedidos: List<PedidoVisible>): String = buildString {
    appendLine(ContratosPedidos.columnas.joinToString(","))
    pedidos.forEach { pedido ->
        appendLine("${pedido.id},${pedido.estado.name},${pedido.totales.total.toPlainString()}")
    }
}
