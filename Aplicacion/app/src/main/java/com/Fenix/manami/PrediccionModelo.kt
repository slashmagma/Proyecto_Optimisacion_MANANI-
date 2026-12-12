package com.Fenix.manami

import com.Fenix.manami.inventario.data.ModeloHistorial
import com.Fenix.manami.inventario.data.ModeloInventario
import com.Fenix.manami.pedidos.data.MaterialPedidoModelo
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

/**
 * Sugerencia de compra para un material el próximo mes.
 */
data class PrediccionMaterial(
    val nombre: String,
    val unidad: String?,
    /** Cuánto queda hoy en el inventario. */
    val stockActual: Int,
    /** Unidades compradas por mes (promedio de los meses con compra). */
    val compraPromedioMes: Float,
    /** Unidades usadas en pedidos por mes (promedio de los meses con uso). */
    val usoPromedioMes: Float,
    /** Lo que el modelo espera que se use el próximo mes. */
    val demandaProyectada: Float,
    /** Cuánto conviene comprar de más (demanda + margen + colchón − stock). */
    val sugerenciaCompra: Float,
    /** Cuántos de los meses analizados tienen movimiento registrado. */
    val mesesConDatos: Int,
    /** Si la demanda viene subiendo, bajando o igual. */
    val tendencia: String
)

/**
 * Un material de los que más se han usado.
 */
data class MaterialUsado(
    val nombre: String,
    val unidad: String?,
    /** Imagen del material (URL de Supabase o vacía). */
    val imagen: String,
    /** Unidades usadas en la ventana analizada. */
    val usado: Float
)

/**
 * Modelo que adivina qué materiales conviene comprar el próximo mes.
 *
 * Cómo funciona (explicado con palabras, no con fórmulas raras):
 *
 *  1. Toma los últimos [MESES_A_ANALIZAR] meses y arma, mes por mes,
 *     cuánto se COMPRÓ (historial con cantidad positiva) y cuánto se USÓ
 *     (restas del historial + lo que ocuparon los pedidos).
 *  2. Sobre la serie de uso hace una **regresión lineal de mínimos cuadrados**
 *     (una recta que mejor pasa por los puntos) y proyecta la recta un mes
 *     más adelante: eso es la demanda esperada.
 *  3. Le suma el promedio de compras para no depender solo del uso
 *     (los materiales más comprados también pesan).
 *  4. Le pone un margen de seguridad del [MARGEN_SEGURIDAD] y un colchón
 *     de [STOCK_MINIMO] unidades, y le resta lo que ya hay en el inventario:
 *     lo que queda es cuánto comprar.
 *
 * Si un material nunca se usó ni se compró, no se sugiere. Si solo hay un
 * mes con datos, en lugar de recta se usa el promedio.
 */
object ModeloPrediccion {

    /** Cuántos meses hacia atrás mira. */
    const val MESES_A_ANALIZAR = 6

    /** Recargo por si la demanda sube de lo previsto. */
    const val MARGEN_SEGURIDAD = 0.20f

    /** Colchón que se quiere dejar siempre en el inventario. */
    const val STOCK_MINIMO = 5f

    /**
     * Calcula qué comprar el próximo mes.
     *
     * @param hoy fecha desde la que se cuentan los meses.
     * @return solo materiales con algo que comprar, del mayor al menor.
     */
    fun predecir(
        inventario: List<ModeloInventario>,
        historial: List<ModeloHistorial>,
        materialesPedido: List<MaterialPedidoModelo>,
        hoy: LocalDate = LocalDate.now()
    ): List<PrediccionMaterial> {

        // ===== 1. Los últimos 6 meses, del más viejo al mes actual =====
        val mesActual = YearMonth.from(hoy)
        val meses = (MESES_A_ANALIZAR - 1 downTo 0).map { mesActual.minusMonths(it.toLong()) }

        // serie[clave][indiceDelMes] = unidades
        val uso = mutableMapOf<String, FloatArray>()
        val compra = mutableMapOf<String, FloatArray>()

        fun indiceDe(fecha: String?): Int? {
            val f = FechaUtils.parsearFecha(fecha) ?: return null
            val i = meses.indexOf(YearMonth.from(f))
            return i.takeIf { it >= 0 }
        }

        fun serie(mapa: MutableMap<String, FloatArray>, clave: String): FloatArray =
            mapa.getOrPut(clave) { FloatArray(MESES_A_ANALIZAR) }

        // Compras y restas del historial (ya están en la unidad del material)
        historial.forEach { h ->
            val clave = claveDe(h.nombreMaterial)
            if (clave.isEmpty()) return@forEach
            val i = indiceDe(h.fecha) ?: return@forEach
            val cantidad = h.cantidad.toFloat()
            if (cantidad > 0f) serie(compra, clave)[i] += cantidad
            else if (cantidad < 0f) serie(uso, clave)[i] += -cantidad
        }

        // Lo que ocuparon los pedidos (pasado a la unidad del material)
        materialesPedido.forEach { m ->
            val clave = claveDe(m.nombreMaterial)
            if (clave.isEmpty()) return@forEach
            val i = indiceDe(m.fecha) ?: return@forEach
            val unidadMaterial = inventario
                .firstOrNull { claveDe(it.nombreMaterial) == clave }
                ?.unidadMedida
            val cantidad = AlertaStock.convertirAUnidadDelMaterial(
                cantidad = m.cantidad ?: 0f,
                unidadPedido = m.unidadMedida,
                unidadMaterial = unidadMaterial
            )
            if (cantidad > 0f) serie(uso, clave)[i] += cantidad
        }

        // ===== 2. Todos los materiales que se pueden comprar =====
        val nombresPorClave = linkedMapOf<String, String>()
        inventario.forEach { nombresPorClave.putIfAbsent(claveDe(it.nombreMaterial), it.nombreMaterial) }
        historial.forEach { nombresPorClave.putIfAbsent(claveDe(it.nombreMaterial), it.nombreMaterial) }
        materialesPedido.forEach { mp ->
            nombresPorClave.putIfAbsent(claveDe(mp.nombreMaterial), mp.nombreMaterial)
        }

        return nombresPorClave.mapNotNull { (clave, nombre) ->
            // Nada de material de prueba
            if (clave.isEmpty() || clave.startsWith("zz_test")) return@mapNotNull null

            val serieUso = uso[clave] ?: FloatArray(MESES_A_ANALIZAR)
            val serieCompra = compra[clave] ?: FloatArray(MESES_A_ANALIZAR)

            val mesesConDatos = (0 until MESES_A_ANALIZAR).count {
                serieUso[it] > 0f || serieCompra[it] > 0f
            }
            // Sin movimiento no hay nada que predecir
            if (mesesConDatos == 0) return@mapNotNull null

            val material = inventario.firstOrNull { claveDe(it.nombreMaterial) == clave }
            val stockActual = material?.cantidadM ?: 0

            // Promedios mensuales
            val compraPromedio = promedioDeLosMesesCon(serieCompra)
            val usoPromedio = promedioDeLosMesesCon(serieUso)

            // La serie de uso, sin los meses finales vacíos (mes en curso
            // sin datos todavía, por ejemplo): si no, la recta se hunde
            val usoRecortado = serieUso.toList().recortarCerosFinales()

            // Demanda proyectada del próximo mes
            val pronosticoUso = if (usoRecortado.any { it > 0f }) {
                proyectar(usoRecortado)
            } else 0f

            val demanda = when {
                pronosticoUso > 0f && compraPromedio > 0f ->
                    0.7f * pronosticoUso + 0.3f * compraPromedio
                pronosticoUso > 0f -> pronosticoUso
                else -> compraPromedio
            }

            // Cuánto comprar de más
            val sugerencia = (demanda * (1f + MARGEN_SEGURIDAD) + STOCK_MINIMO - stockActual)
                .coerceAtLeast(0f)

            if (sugerencia <= 0f) return@mapNotNull null

            PrediccionMaterial(
                nombre = nombre,
                unidad = material?.unidadMedida,
                stockActual = stockActual,
                compraPromedioMes = compraPromedio,
                usoPromedioMes = usoPromedio,
                demandaProyectada = demanda,
                sugerenciaCompra = sugerencia,
                mesesConDatos = mesesConDatos,
                tendencia = tendenciaDe(usoRecortado)
            )
        }.sortedByDescending { it.sugerenciaCompra }
    }

    /**
     * Los [cantidad] materiales más utilizados en los últimos
     * [MESES_A_ANALIZAR] meses (para el podio).
     *
     * Cuenta lo que usaron los pedidos y las restas del historial, ya en la
     * unidad en que está guardado cada material, y trae la imagen del
     * inventario para poder mostrarla.
     */
    fun masUtilizados(
        inventario: List<ModeloInventario>,
        historial: List<ModeloHistorial>,
        materialesPedido: List<MaterialPedidoModelo>,
        hoy: LocalDate = LocalDate.now(),
        cantidad: Int = 3
    ): List<MaterialUsado> {
        val mesActual = YearMonth.from(hoy)
        val meses = (MESES_A_ANALIZAR - 1 downTo 0)
            .map { mesActual.minusMonths(it.toLong()) }

        val uso = mutableMapOf<String, Float>()
        val nombres = linkedMapOf<String, String>()

        fun entraEnLaVentana(fecha: String?): Boolean {
            val f = FechaUtils.parsearFecha(fecha) ?: return false
            return YearMonth.from(f) in meses
        }

        // Restas del historial: cuánto se quitó de stock
        historial.forEach { h ->
            val clave = claveDe(h.nombreMaterial)
            if (clave.isEmpty() || h.cantidad >= 0) return@forEach
            if (!entraEnLaVentana(h.fecha)) return@forEach
            uso[clave] = (uso[clave] ?: 0f) + -h.cantidad
            nombres.putIfAbsent(clave, h.nombreMaterial)
        }

        // Lo que ocuparon los pedidos (a la unidad del material)
        materialesPedido.forEach { m ->
            val clave = claveDe(m.nombreMaterial)
            if (clave.isEmpty()) return@forEach
            if (!entraEnLaVentana(m.fecha)) return@forEach

            val unidadMaterial = inventario
                .firstOrNull { claveDe(it.nombreMaterial) == clave }
                ?.unidadMedida

            val cantidadUsada = AlertaStock.convertirAUnidadDelMaterial(
                cantidad = m.cantidad ?: 0f,
                unidadPedido = m.unidadMedida,
                unidadMaterial = unidadMaterial
            )
            if (cantidadUsada <= 0f) return@forEach

            uso[clave] = (uso[clave] ?: 0f) + cantidadUsada
            nombres.putIfAbsent(clave, m.nombreMaterial)
        }

        return uso.entries
            .filter { it.value > 0f && !it.key.startsWith("zz_test") }
            .sortedByDescending { it.value }
            .take(cantidad)
            .map { (clave, usado) ->
                val material = inventario.firstOrNull { claveDe(it.nombreMaterial) == clave }
                MaterialUsado(
                    nombre = material?.nombreMaterial ?: nombres[clave] ?: "",
                    unidad = material?.unidadMedida,
                    imagen = material?.imagenM ?: "",
                    usado = usado
                )
            }
    }

    // ===== Piezas del modelo =====

    /** Normaliza un nombre para poder compararlo ("Hilo Azul Rey" = "hilo azul rey"). */
    private fun claveDe(nombre: String?): String =
        (nombre ?: "")
            .trim()
            .lowercase()
            .replace(Regex("\\s+"), " ")

    /** Regresión lineal de mínimos cuadrados y proyección un mes más allá. */
    private fun proyectar(valores: List<Float>): Float {
        val n = valores.size
        if (n == 0) return 0f
        if (n == 1) return valores.first().coerceAtLeast(0f)

        val xProm = (n - 1) / 2.0
        val yProm = valores.average()

        var numerador = 0.0
        var denominador = 0.0
        for (i in 0 until n) {
            val x = i - xProm
            numerador += x * (valores[i] - yProm)
            denominador += x * x
        }
        // Todos los puntos iguales: la recta es horizontal
        if (denominador == 0.0) return yProm.toFloat().coerceAtLeast(0f)

        val pendiente = numerador / denominador
        val ordenada = yProm - pendiente * xProm

        // El valor del próximo mes (índice n)
        return (ordenada + pendiente * n).toFloat().coerceAtLeast(0f)
    }

    /** Promedio de los meses que tuvieron movimiento (ignora los meses en 0). */
    private fun promedioDeLosMesesCon(serie: FloatArray): Float {
        val conMovimiento = serie.filter { it > 0f }
        if (conMovimiento.isEmpty()) return 0f
        return conMovimiento.average().toFloat()
    }

    /**
     * Quita los meses vacíos del final.
     *
     * El mes en curso todavía no tiene datos y los meses futuros tampoco:
     * dejarlos en 0 hace que la recta parezca que la demanda se derrumba.
     * Los ceros del medio sí se respetan (son meses reales sin movimiento).
     */
    private fun List<Float>.recortarCerosFinales(): List<Float> {
        val ultimo = indexOfLast { it > 0f }
        if (ultimo < 0) return emptyList()
        return subList(0, ultimo + 1)
    }

    /** ¿La demanda sube, baja o se mantiene? */
    private fun tendenciaDe(valores: List<Float>): String {
        if (valores.size < 2) return "estable"
        val n = valores.size
        val xProm = (n - 1) / 2.0
        val yProm = valores.average()
        var numerador = 0.0
        var denominador = 0.0
        for (i in 0 until n) {
            val x = i - xProm
            numerador += x * (valores[i] - yProm)
            denominador += x * x
        }
        if (denominador == 0.0) return "estable"
        val pendiente = numerador / denominador
        return when {
            pendiente > 0.1 -> "sube"
            pendiente < -0.1 -> "baja"
            else -> "estable"
        }
    }

    /**
     * Cantidad como se muestra en pantalla, según la unidad del material:
     *
     *  - **metros o centímetros**: siempre con decimales
     *    (8 → "8.0", 12.34 → "12.34", 0.3 → "0.3").
     *  - **unidades**: siempre entero (12.4 → "12", 12.6 → "13").
     *  - **sin unidad**: como hasta ahora, sin decimales inútiles
     *    (8.0 → "8", 0.3 → "0.3").
     *
     * Siempre con punto (no depende del idioma del celular).
     */
    fun cantidadTexto(valor: Float, unidad: String? = null): String {
        val u = normalizarUnidad(unidad)
        return when {
            u.isEmpty() -> sinDecimalesInutiles(valor)
            esUnidadDeLongitud(u) -> conDecimales(valor)
            else -> valor.roundToInt().toString()
        }
    }

    /** Unidad en minúsculas y sin tildes ("Centímetros" → "centimetros"). */
    private fun normalizarUnidad(unidad: String?): String =
        java.text.Normalizer
            .normalize(unidad ?: "", java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .trim()
            .lowercase()

    /**
     * ¿La unidad mide largo? ("metros", "centímetros", "cm", "m"...).
     * Lo que se corta o se cuenta (unidades, piezas...) no entra.
     */
    private fun esUnidadDeLongitud(u: String): Boolean =
        u.contains("metro") || u.contains("cent") || u.contains("milim") ||
                u == "m" || u == "mt" || u == "cm" || u == "mm"

    /** Cantidad con decimales: mínimo uno y máximo dos (8 → "8.0"). */
    private fun conDecimales(valor: Float): String {
        val centesimas = (valor * 100f).roundToInt()
        val absolutas = kotlin.math.abs(centesimas)
        val entero = absolutas / 100
        val resto = absolutas % 100

        val texto = when {
            resto == 0 -> "$entero.0"
            resto % 10 == 0 -> "$entero.${resto / 10}"
            else -> "$entero.${resto.toString().padStart(2, '0')}"
        }
        return if (centesimas < 0) "-$texto" else texto
    }

    /** Cantidad sin decimales inútiles: 8.0 → "8", 0.3 → "0.3" (siempre con punto). */
    private fun sinDecimalesInutiles(valor: Float): String {
        val entero = valor.roundToInt()
        if (kotlin.math.abs(valor - entero) < 0.01f) return entero.toString()

        // Un solo decimal, sin depender del idioma del celular
        val decimas = (valor * 10f).roundToInt()
        val signo = if (decimas < 0) "-" else ""
        val absoluto = kotlin.math.abs(decimas)
        return "$signo${absoluto / 10}.${absoluto % 10}"
    }
}
