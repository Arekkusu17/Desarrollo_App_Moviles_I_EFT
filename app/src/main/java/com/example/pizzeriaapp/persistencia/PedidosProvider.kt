package com.example.pizzeriaapp.persistencia

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.example.pizzeriaapp.PizzeriaApplication
import kotlinx.coroutines.runBlocking
import java.io.FileNotFoundException

class PedidosProvider : ContentProvider() {
    override fun onCreate() = true

    override fun getType(uri: Uri): String? = ContratosPedidos.mime.takeIf { uri == ContratosPedidos.uri }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        require(uri == ContratosPedidos.uri) { "URI de pedidos desconocida." }
        val columnas = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(columnas).apply {
            addRow(columnas.map { columna ->
                when (columna) {
                    OpenableColumns.DISPLAY_NAME -> "pedidos.csv"
                    else -> null
                }
            })
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (uri != ContratosPedidos.uri || mode != "r") throw FileNotFoundException("Archivo de solo lectura.")
        val app = requireNotNull(context).applicationContext as PizzeriaApplication
        val csv = try {
            runBlocking { pedidosCsv(app.repositorio.exportar()) }
        } catch (error: Exception) {
            throw FileNotFoundException("No se pudieron leer los pedidos.").apply { initCause(error) }
        }
        return openPipeHelper(uri, ContratosPedidos.mime, Bundle.EMPTY, csv) { salida, _, _, _, datos ->
            ParcelFileDescriptor.AutoCloseOutputStream(salida).bufferedWriter().use { it.write(datos) }
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri = soloLectura()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        soloLectura()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = soloLectura()

    private fun soloLectura(): Nothing = throw UnsupportedOperationException("Exportación de solo lectura.")
}
