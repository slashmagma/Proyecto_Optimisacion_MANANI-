package com.Fenix.manami

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private val Morado = Color(0xFF901ACC)
private val Verde = Color(0xFF2E7D32)
private val Rojo = Color(0xFFD32F2F)
private val GrisTexto = Color(0xFF616161)

/** Colores que van rotando en las barras del gráfico. */
private val PaletaBarras = listOf(
    Morado, Color(0xFF1565C0), Verde, Color(0xFFFFA000),
    Rojo, Color(0xFF00897B), Color(0xFF6A1B9A)
)

/**
 * Panel (dashboard):
 *  - gráfico con cuántos pedidos hay por estado (tal como están en la base);
 *  - ingreso mensual y ganancia mensual.
 */
@Composable
fun Dashboard(
    onNavigate: (String) -> Unit = {},
    onCerrarSesion: () -> Unit = {},
    vistaModelo: DashboardVistaModelo = viewModel()
) {
    val uiState by vistaModelo.uiState.collectAsState()

    LaunchedEffect(Unit) {
        vistaModelo.cargar()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        HeaderFenix(
            titulo = "Dashboard",
            onNavigate = onNavigate,
            onCerrarSesion = onCerrarSesion
        )

        when {
            uiState.cargando -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Morado)
                }
            }

            uiState.error != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "No se pudo cargar el panel",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = GrisTexto
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = uiState.error ?: "",
                            fontSize = 12.sp,
                            color = Rojo,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { vistaModelo.cargar() },
                            colors = ButtonDefaults.buttonColors(containerColor = Morado)
                        ) {
                            Text("Reintentar", color = Color.White, fontSize = 13.sp)
                        }
                    }
                }
            }

            else -> {
                ContenidoPanel(uiState = uiState)
            }
        }
    }
}

@Composable
private fun ContenidoPanel(uiState: DashboardUiState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // ===== Gráfico: pedidos por estado =====
        Text(
            text = "Pedidos por estado",
            color = Morado,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (uiState.conteoEstados.isEmpty()) {
            AvisoCard(texto = "No hay pedidos registrados")
        } else {
            GraficoEstados(conteo = uiState.conteoEstados)
        }

        // ===== Plata del mes =====
        Spacer(modifier = Modifier.height(28.dp))

        Text(
            text = tituloDelMes(),
            color = Morado,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TarjetaDinero(
                titulo = "Ingreso mensual",
                valor = uiState.ingresoMes,
                color = Morado,
                modifier = Modifier.weight(1f)
            )
            TarjetaDinero(
                titulo = "Ganancia mensual",
                valor = uiState.gananciaMes,
                color = if (uiState.gananciaMes >= 0) Verde else Rojo,
                detalle = "gasto en material: ${formatoMoneda(uiState.gastoMes)}",
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Ingreso = pedidos con fecha de este mes · " +
                    "Ganancia = ingreso − gasto en material",
            fontSize = 10.sp,
            color = GrisTexto,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

// ===== Gráfico de barras =====

@Composable
private fun GraficoEstados(conteo: List<ConteoEstado>) {
    val maximo = conteo.maxOf { it.cantidad }.coerceAtLeast(1)
    val alturaMaxima = 120.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(175.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Bottom
    ) {
        conteo.forEachIndexed { indice, item ->
            val colorBarra = PaletaBarras[indice % PaletaBarras.size]
            val altura = (alturaMaxima.value * item.cantidad / maximo).dp

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = item.cantidad.toString(),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Morado
                )

                Spacer(modifier = Modifier.height(6.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(altura.coerceAtLeast(4.dp))
                        .background(
                            color = colorBarra,
                            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)
                        )
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = item.estado.replaceFirstChar { it.uppercase() },
                    fontSize = 11.sp,
                    color = GrisTexto,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ===== Piezas =====

/** Tarjeta con un monto grande. */
@Composable
private fun TarjetaDinero(
    titulo: String,
    valor: Long,
    color: Color,
    modifier: Modifier = Modifier,
    detalle: String? = null
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = color.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(horizontal = 10.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = titulo,
                fontSize = 12.sp,
                color = GrisTexto,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = formatoMoneda(valor),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (detalle != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = detalle,
                    fontSize = 10.sp,
                    color = GrisTexto,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Mensaje cuando no hay nada que mostrar. */
@Composable
private fun AvisoCard(texto: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = GrisTexto.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = texto,
                fontSize = 12.sp,
                color = GrisTexto,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** "Noviembre 2026" */
private fun tituloDelMes(): String {
    val hoy = LocalDate.now()
    val mes = hoy.month
        .getDisplayName(TextStyle.FULL, Locale.forLanguageTag("es"))
        .replaceFirstChar { it.uppercase() }
    return "$mes ${hoy.year}"
}

/** Formatea un monto como plata: $60.000 */
private fun formatoMoneda(valor: Long): String =
    "$" + String.format(Locale.getDefault(), "%,d", valor)
