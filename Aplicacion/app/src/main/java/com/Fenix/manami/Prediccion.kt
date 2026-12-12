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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Fenix.manami.inventario.ui.ImagenMaterial

private val Morado = Color(0xFF901ACC)
private val Verde = Color(0xFF2E7D32)
private val Rojo = Color(0xFFD32F2F)
private val Naranja = Color(0xFFB26A00)
private val GrisTexto = Color(0xFF616161)

/**
 * Predicción de compras: qué materiales conviene comprar el próximo mes,
 * según lo que se compró y lo que se usó en los pedidos.
 */
@Composable
fun Prediccion(
    onNavigate: (String) -> Unit = {},
    onCerrarSesion: () -> Unit = {},
    vistaModelo: PrediccionVistaModelo = viewModel()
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
            titulo = "Predicción",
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
                            text = "No se pudo calcular la predicción",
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
                ContenidoPrediccion(uiState = uiState)
            }
        }
    }
}

@Composable
private fun ContenidoPrediccion(uiState: PrediccionUiState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // ===== Podio: los 3 materiales más utilizados =====
        PodioMateriales(masUsados = uiState.masUsados)

        Spacer(modifier = Modifier.height(24.dp))

        // ===== Título =====
        Text(
            text = "Comprar para ${uiState.mesObjetivo}",
            color = Morado,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Modelo entrenado con los últimos ${uiState.mesesAnalizados} meses: " +
                    "lo que se compró en el inventario y lo que se usó en los pedidos.",
            fontSize = 11.sp,
            color = GrisTexto
        )

        Spacer(modifier = Modifier.height(14.dp))

        // ===== Lista =====
        if (uiState.sugerencias.isEmpty()) {
            TarjetaInfo(
                titulo = "Nada que comprar por ahora",
                texto = "Con la historia de los últimos ${uiState.mesesAnalizados} meses, " +
                        "todos los materiales alcanzan para el próximo mes."
            )
        } else {
            uiState.sugerencias.forEach { sugerencia ->
                TarjetaMaterial(sugerencia = sugerencia)
                Spacer(modifier = Modifier.height(10.dp))
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Sugerencia = demanda proyectada + 20% de margen + 5 de colchón − stock actual.",
            fontSize = 10.sp,
            color = GrisTexto,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

// ===== Podio de los 3 materiales más utilizados =====

/** Colores de las posiciones (oro, plata, bronce). */
private val ColorOro = Color(0xFFFFB300)
private val ColorPlata = Color(0xFF90A4AE)
private val ColorBronce = Color(0xFFA1662F)

private fun colorPosicion(posicion: Int): Color = when (posicion) {
    1 -> ColorOro
    2 -> ColorPlata
    else -> ColorBronce
}

/**
 * Podio con los materiales más utilizados:
 * al medio (y más grande) el 1°, a la derecha el 2° y a la izquierda el 3°.
 */
@Composable
private fun PodioMateriales(masUsados: List<MaterialUsado>) {
    Text(
        text = "Más utilizados",
        color = Morado,
        fontSize = 18.sp,
        fontWeight = FontWeight.Medium
    )

    Spacer(modifier = Modifier.height(4.dp))

    Text(
        text = "Los últimos ${ModeloPrediccion.MESES_A_ANALIZAR} meses, según la cantidad usada en pedidos.",
        fontSize = 11.sp,
        color = GrisTexto
    )

    Spacer(modifier = Modifier.height(14.dp))

    if (masUsados.isEmpty()) {
        TarjetaInfo(
            titulo = "Todavía no hay uso registrado",
            texto = "Cuando crees un pedido con materiales, acá van a aparecer los que más se usan."
        )
        return
    }

    // De izquierda a derecha: 3° (más chico), 1° (el más grande), 2°
    val lugares: List<Pair<Int, MaterialUsado>> = when {
        masUsados.size >= 3 -> listOf(
            3 to masUsados[2],
            1 to masUsados[0],
            2 to masUsados[1]
        )
        masUsados.size == 2 -> listOf(2 to masUsados[1], 1 to masUsados[0])
        else -> listOf(1 to masUsados[0])
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        lugares.forEach { (posicion, material) ->
            // El 1° es un poco más ancho también
            val ancho = if (posicion == 1) 1.15f else 1f

            LugarPodio(
                posicion = posicion,
                material = material,
                modifier = Modifier.weight(ancho)
            )
        }
    }
}

/** Un escalón del podio: tarjeta con la foto y la base con el puesto. */
@Composable
private fun LugarPodio(
    posicion: Int,
    material: MaterialUsado,
    modifier: Modifier = Modifier
) {
    // Tamaños según el puesto: el 1° es el más grande
    val (tamanoImagen, alturaBase, fuenteNombre) = when (posicion) {
        1 -> Triple(96.dp, 64.dp, 15.sp)
        2 -> Triple(78.dp, 44.dp, 13.sp)
        else -> Triple(66.dp, 30.dp, 12.sp)
    }

    val color = colorPosicion(posicion)
    val unidad = material.unidad?.takeIf { it.isNotBlank() } ?: ""

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // ===== Tarjeta con la imagen =====
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 2.dp,
                        color = color,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ImagenMaterial(
                    url = material.imagen,
                    modifier = Modifier
                        .size(tamanoImagen)
                        .clip(CircleShape)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = material.nombre,
                    fontSize = fuenteNombre,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "${ModeloPrediccion.cantidadTexto(material.usado, material.unidad)} $unidad".trim(),
                    fontSize = 11.sp,
                    color = GrisTexto,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // ===== Base del podio (con el puesto) =====
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(alturaBase)
                .background(
                    color = color,
                    shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "$posicion°",
                fontSize = if (posicion == 1) 20.sp else 16.sp,
                fontWeight = FontWeight.Bold,
                color = if (posicion == 1) Color(0xFF4E2600) else Color.White
            )
        }
    }
}

/** Una fila de dato dentro de la tarjeta (uso, compra, stock...). */
@Composable
private fun DatoFila(
    etiqueta: String,
    valor: String,
    colorValor: Color = Color.Black
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = etiqueta,
            fontSize = 12.sp,
            color = GrisTexto,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = valor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = colorValor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Tarjeta con un material y cuánto conviene comprar. */
@Composable
private fun TarjetaMaterial(sugerencia: PrediccionMaterial) {
    val unidad = sugerencia.unidad?.takeIf { it.isNotBlank() } ?: ""

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = Morado.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(14.dp)
        ) {
            // Nombre + tendencia
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = sugerencia.nombre,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextoTendencia(tendencia = sugerencia.tendencia)
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Lo que hay que comprar (lo importante)
            Row(
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = "Comprar",
                    fontSize = 12.sp,
                    color = GrisTexto
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = ModeloPrediccion.cantidadTexto(sugerencia.sugerenciaCompra, sugerencia.unidad),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = Naranja
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = unidad,
                    fontSize = 12.sp,
                    color = GrisTexto,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            DatoFila(
                etiqueta = "Stock actual",
                valor = "${sugerencia.stockActual} $unidad".trim(),
                colorValor = if (sugerencia.stockActual <= AlertaStock.UMBRAL_STOCK_BAJO) Rojo else Color.Black
            )
            DatoFila(
                etiqueta = "Se espera usar el próximo mes",
                valor = "${ModeloPrediccion.cantidadTexto(sugerencia.demandaProyectada, sugerencia.unidad)} $unidad".trim()
            )
            DatoFila(
                etiqueta = "Promedio de uso por mes",
                valor = "${ModeloPrediccion.cantidadTexto(sugerencia.usoPromedioMes, sugerencia.unidad)} $unidad".trim()
            )
            DatoFila(
                etiqueta = "Promedio de compra por mes",
                valor = "${ModeloPrediccion.cantidadTexto(sugerencia.compraPromedioMes, sugerencia.unidad)} $unidad".trim()
            )
            DatoFila(
                etiqueta = "Meses con datos",
                valor = "${sugerencia.mesesConDatos} de ${ModeloPrediccion.MESES_A_ANALIZAR}"
            )
        }
    }
}

/** Etiqueta de color según la tendencia de la demanda. */
@Composable
private fun TextoTendencia(tendencia: String) {
    val (texto, color) = when (tendencia) {
        "sube" -> "▲ sube" to Verde
        "baja" -> "▼ baja" to Rojo
        else -> "→ igual" to GrisTexto
    }

    Text(
        text = texto,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        color = color
    )
}

/** Mensaje cuando no hay nada que comprar. */
@Composable
private fun TarjetaInfo(titulo: String, texto: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = GrisTexto.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = titulo,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Verde,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = texto,
                fontSize = 12.sp,
                color = GrisTexto,
                textAlign = TextAlign.Center
            )
        }
    }
}
