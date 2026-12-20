package com.example.pizzeriaapp

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pizzeriaapp.domain.OrderStatus
import com.example.pizzeriaapp.persistencia.EstadoPedidos

@Composable
private fun PizzaMark(modifier: Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2
        drawCircle(Color(0x440E0803), r, center + Offset(0f, r * .07f))
        drawCircle(Color(0xFFD98239), r)
        drawCircle(Color(0xFFFFBB61), r * .96f)
        drawCircle(Color(0xFFC74221), r * .84f)
        drawCircle(Color(0xFFFFD379), r * .78f)
        repeat(8) { i ->
            rotate(45f * i + 12f) {
                drawLine(Color(0x66A64E24), center, center.copy(y = 0f), r * .018f)
                drawCircle(Color(0xFFAC5129), r * .028f, center + Offset(r * .12f, -r * .89f))
                val topping = center + Offset(r * .21f, -r * .51f)
                drawCircle(Color(0xFFAE2E18), r * .151f, topping)
                drawCircle(Color(0xFFEA4F27), r * .124f, topping)
                drawCircle(Color(0xFFFFAE6A), r * .026f, topping + Offset(r * .04f, r * .04f))
                if (i % 2 == 0) {
                    drawOval(Color(0xFF32623C), center + Offset(r * .06f, -r * .34f), Size(r * .12f, r * .22f))
                } else {
                    drawCircle(Color(0xFFFFF1C8), r * .09f, center + Offset(r * .09f, -r * .25f))
                }
            }
        }
    }
}

@Composable
internal fun PizzeriaBanner(state: EstadoPedidos? = null, wide: Boolean = false) {
    Surface(shape = RoundedCornerShape(24.dp), contentColor = Color(0xFFFFF7E8)) {
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(
            listOf(Color(0xFF572019), Color(0xFFA2351C)))).padding(if (wide) 28.dp else 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("PIZZERÍA", letterSpacing = 3.sp, color = Color(0xFFFFCF92),
                        style = MaterialTheme.typography.labelLarge)
                    Text("La Masa", style = MaterialTheme.typography.headlineLarge)
                }
                PizzaMark(Modifier.size(if (wide) 126.dp else 84.dp))
            }
            if (state != null && state.cargado) {
                HorizontalDivider(color = Color.White.copy(alpha = .28f))
                Row {
                    OrderStatus.entries.forEachIndexed { index, status ->
                        Column(Modifier.weight(1f)) {
                            AnimatedContent(state.pedidos.count { it.estado == status }, label = "Cantidad") {
                                Text(it.toString(), style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold)
                            }
                            Text(listOf("En cocina", "Listos", "En ruta", "Entregados")[index],
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DeliveryProgress(status: OrderStatus) {
    val progress by animateFloatAsState((status.ordinal + 1f) / OrderStatus.entries.size,
        animationSpec = tween(360), label = "Avance del pedido")
    val colors = MaterialTheme.colorScheme
    val active = if (status == OrderStatus.DELIVERED) colors.secondary else colors.primary
    Canvas(Modifier.fillMaxWidth().height(5.dp)) {
        val gap = 5.dp.toPx()
        val width = (size.width - gap * 3) / 4
        repeat(4) { index ->
            val start = Offset(index * (width + gap), 0f)
            drawRect(colors.surfaceVariant, start, Size(width, size.height))
            drawRect(active, start, Size(width * (progress * 4 - index).coerceIn(0f, 1f), size.height))
        }
    }
}
