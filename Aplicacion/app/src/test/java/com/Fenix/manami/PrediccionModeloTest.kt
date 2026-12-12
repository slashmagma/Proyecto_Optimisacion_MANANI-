package com.Fenix.manami

import com.Fenix.manami.inventario.data.ModeloHistorial
import com.Fenix.manami.inventario.data.ModeloInventario
import com.Fenix.manami.pedidos.data.MaterialPedidoModelo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Pruebas del modelo que predice qué comprar el próximo mes.
 *
 * Usa los mismos datos que hay hoy en Supabase (fecha fija para que el
 * resultado sea siempre el mismo).
 */
class PrediccionModeloTest {

    /** Fecha congelada: 15/11/2026 → el modelo mira junio a noviembre. */
    private val hoy = LocalDate.of(2026, 11, 15)

    private fun inventario(
        nombre: String,
        stock: Int,
        unidad: String = "uds"
    ) = ModeloInventario(
        nombreMaterial = nombre,
        cantidadM = stock,
        unidadMedida = unidad,
        imagenM = ""
    )

    private fun compra(nombre: String, cantidad: Int, fecha: String) =
        ModeloHistorial(
            nombreMaterial = nombre,
            fecha = fecha,
            cantidad = cantidad,
            unidadMedida = "uds",
            costo = if (cantidad > 0) 1000L else null
        )

    private fun usoEnPedido(nombre: String, cantidad: Float, fecha: String) =
        MaterialPedidoModelo(
            nombreMaterial = nombre,
            cantidad = cantidad,
            unidadMedida = "uds",
            fecha = fecha
        )

    @Test
    fun sinHistoria_noSugiereNada() {
        val resultado = ModeloPrediccion.predecir(
            inventario = listOf(inventario("algodon rojo", stock = 20)),
            historial = emptyList(),
            materialesPedido = emptyList(),
            hoy = hoy
        )
        assertTrue("Sin datos no hay nada que predecir", resultado.isEmpty())
    }

    @Test
    fun stockAlto_noLoSugiere() {
        // Compró 10 en octubre pero le quedan 30: no hace falta comprar
        val resultado = ModeloPrediccion.predecir(
            inventario = listOf(inventario("pique", stock = 30, unidad = "metros")),
            historial = listOf(compra("pique", 10, "2026-10-14")),
            materialesPedido = emptyList(),
            hoy = hoy
        )
        assertTrue("Con stock de sobra no se sugiere", resultado.isEmpty())
    }

    @Test
    fun loQueSeUsaEnPedidos_seConvierteEnSugerencia() {
        // Usó 16 botones en octubre y solo le quedan 2
        val resultado = ModeloPrediccion.predecir(
            inventario = listOf(inventario("boton negro", stock = 2, unidad = "unidades")),
            historial = listOf(compra("boton negro", 15, "2026-10-14")),
            materialesPedido = listOf(
                usoEnPedido("boton negro", 10f, "2026-10-14"),
                usoEnPedido("boton negro", 6f, "2026-10-14")
            ),
            hoy = hoy
        )

        assertEquals("Debe salir un material", 1, resultado.size)
        val sugerido = resultado.first()
        assertEquals("boton negro", sugerido.nombre)
        assertTrue("Debe sugerir comprar más de lo que falta", sugerido.sugerenciaCompra > 0f)
        assertTrue("La demanda proyectada debe ser positiva", sugerido.demandaProyectada > 0f)
        assertEquals(2, sugerido.stockActual)
        assertEquals(1, sugerido.mesesConDatos)
    }

    @Test
    fun masUso_queStock_sugerenciaOrdenadaDeMayorAMenor() {
        val resultado = ModeloPrediccion.predecir(
            inventario = listOf(
                inventario("hilo", stock = 5),
                inventario("boton", stock = 2),
                inventario("cierre", stock = 0)
            ),
            historial = listOf(
                compra("hilo", 10, "2026-10-14"),
                compra("boton", 15, "2026-10-14")
            ),
            materialesPedido = listOf(
                usoEnPedido("hilo", 10f, "2026-10-14"),
                usoEnPedido("boton", 30f, "2026-10-14"),
                usoEnPedido("cierre", 8f, "2026-10-14")
            ),
            hoy = hoy
        )

        assertEquals(3, resultado.size)

        // De mayor a menor sugerencia
        val sugerencias = resultado.map { it.sugerenciaCompra }
        assertEquals(sugerencias, sugerencias.sortedDescending())

        // El que más se usa y menos stock tiene va primero
        assertEquals("boton", resultado.first().nombre)
    }

    @Test
    fun mesesDePrueba_yNombresDiferentes_seIgnoran() {
        val resultado = ModeloPrediccion.predecir(
            inventario = listOf(inventario("ZZ_TEST_NEGATIVO", stock = 0)),
            historial = listOf(compra("ZZ_TEST_NEGATIVO", -1, "2026-10-14")),
            materialesPedido = emptyList(),
            hoy = hoy
        )
        assertTrue("Los materiales de prueba no se sugieren", resultado.isEmpty())
    }

    @Test
    fun demandaEnCrecimiento_proyectaAlAlza() {
        // Un material que se usa cada mes más: 1, 2, 3... la recta debe subir
        val inventario = listOf(inventario("hilo", stock = 0))
        val uso = listOf(
            usoEnPedido("hilo", 1f, "2026-06-15"),
            usoEnPedido("hilo", 2f, "2026-07-15"),
            usoEnPedido("hilo", 3f, "2026-08-15"),
            usoEnPedido("hilo", 4f, "2026-09-15"),
            usoEnPedido("hilo", 5f, "2026-10-15")
        )

        val resultado = ModeloPrediccion.predecir(
            inventario = inventario,
            historial = emptyList(),
            materialesPedido = uso,
            hoy = hoy
        )

        assertEquals(1, resultado.size)
        val sugerido = resultado.first()
        // Con recta perfecta, el próximo mes toca 6 (y se le suma margen + colchón)
        assertTrue("Esperaba al menos 6 de demanda: ${sugerido.demandaProyectada}",
            sugerido.demandaProyectada >= 5.9f)
        assertTrue("La tendencia debe ser 'sube'", sugerido.tendencia == "sube")
        assertEquals(5, sugerido.mesesConDatos)
    }

    @Test
    fun cantidadTexto_noPoneDecimalesDeMas() {
        assertEquals("8", ModeloPrediccion.cantidadTexto(8f))
        assertEquals("8", ModeloPrediccion.cantidadTexto(7.999f))
        assertEquals("0.3", ModeloPrediccion.cantidadTexto(0.3f))
    }

    @Test
    fun cantidadTexto_metrosYCentimetros_seQuedanConDecimales() {
        assertEquals("8.0", ModeloPrediccion.cantidadTexto(8f, "metros"))
        assertEquals("0.3", ModeloPrediccion.cantidadTexto(0.3f, "metros"))
        assertEquals("12.34", ModeloPrediccion.cantidadTexto(12.34f, "centímetros"))
        assertEquals("4.5", ModeloPrediccion.cantidadTexto(4.5f, "Centímetros"))
        // También con las abreviaturas
        assertEquals("3.2", ModeloPrediccion.cantidadTexto(3.2f, "cm"))
        assertEquals("7.0", ModeloPrediccion.cantidadTexto(7f, "m"))
    }

    @Test
    fun cantidadTexto_unidades_seRedondeaAEntero() {
        assertEquals("12", ModeloPrediccion.cantidadTexto(12.4f, "unidades"))
        assertEquals("13", ModeloPrediccion.cantidadTexto(12.6f, "unidades"))
        assertEquals("5", ModeloPrediccion.cantidadTexto(5f, "unidades"))
        assertEquals("0", ModeloPrediccion.cantidadTexto(0.2f, "uds"))
    }

    @Test
    fun podio_losMasUtilizados_salenDeMayorAMenorYConSuImagen() {
        val resultado = ModeloPrediccion.masUtilizados(
            inventario = listOf(
                inventario("hilo", stock = 5).copy(imagenM = "https://nube/hilo.png"),
                inventario("boton", stock = 2),
                inventario("cierre", stock = 0)
            ),
            historial = listOf(
                // Una compra sola no es uso: no debería entrar al podio
                compra("algodon", 40, "2026-10-14")
            ),
            materialesPedido = listOf(
                usoEnPedido("hilo", 10f, "2026-10-14"),
                usoEnPedido("boton", 30f, "2026-10-14"),
                usoEnPedido("cierre", 8f, "2026-10-14")
            ),
            hoy = hoy
        )

        assertEquals(3, resultado.size)
        assertEquals(listOf("boton", "hilo", "cierre"), resultado.map { it.nombre })
        assertEquals(30f, resultado[0].usado, 0.01f)
        assertEquals(10f, resultado[1].usado, 0.01f)
        // La imagen sale del inventario
        assertEquals("", resultado[0].imagen)
        assertEquals("https://nube/hilo.png", resultado[1].imagen)
    }

    @Test
    fun podio_soloTomaTresMateriales() {
        val resultado = ModeloPrediccion.masUtilizados(
            inventario = listOf(
                inventario("a", stock = 0),
                inventario("b", stock = 0),
                inventario("c", stock = 0),
                inventario("d", stock = 0)
            ),
            historial = emptyList(),
            materialesPedido = listOf(
                usoEnPedido("a", 1f, "2026-10-14"),
                usoEnPedido("b", 2f, "2026-10-14"),
                usoEnPedido("c", 3f, "2026-10-14"),
                usoEnPedido("d", 4f, "2026-10-14")
            ),
            hoy = hoy
        )

        assertEquals(3, resultado.size)
        assertEquals(listOf("d", "c", "b"), resultado.map { it.nombre })
    }
}
