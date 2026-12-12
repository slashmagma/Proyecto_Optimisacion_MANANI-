package com.Fenix.manami

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit

// =================================================
// COLORES DE LOS ESTADOS DEL PEDIDO
// gris = espera, verde claro = activo,
// verde más fuerte = terminado, verde oscuro = entregado
// =================================================

val grisEspera = Color(0xFF9E9E9E)
val verdeActivo = Color(0xFF81C784)
val verdeTerminado = Color(0xFF43A047)
val verdeEntregado = Color(0xFF1B5E20)

/** Color que le corresponde a un estado del pedido. */
fun colorEstado(estado: String?): Color = when (estado?.trim()?.lowercase()) {
    "espera" -> grisEspera
    "activo" -> verdeActivo
    "terminado" -> verdeTerminado
    "entregado" -> verdeEntregado
    else -> Color(0xFF901ACC) // morado de la app (sin estado / desconocido)
}

/**
 * Texto "Etiqueta : estado" donde la palabra del estado
 * se pinta con su color (el resto del texto va en [colorBase]).
 */
@Composable
fun TextoEstado(
    prefijo: String,
    estado: String?,
    fontSize: TextUnit,
    colorBase: Color,
    fontWeight: FontWeight? = null
) {
    val texto: AnnotatedString = buildAnnotatedString {
        withStyle(SpanStyle(color = colorBase)) { append(prefijo) }
        withStyle(
            SpanStyle(
                color = colorEstado(estado),
                fontWeight = FontWeight.SemiBold
            )
        ) { append(estado?.takeIf { it.isNotBlank() } ?: "—") }
    }
    BasicText(
        text = texto,
        style = androidx.compose.ui.text.TextStyle(
            fontSize = fontSize,
            fontWeight = fontWeight ?: FontWeight.Normal
        )
    )
}
