package com.Fenix.manami

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Fenix.manami.inventario.data.ModeloHistorial
import com.Fenix.manami.inventario.data.inventarioRepositorio
import com.Fenix.manami.pedidos.data.PedidoModelo
import com.Fenix.manami.pedidos.data.PedidoRepositorio
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Cuántos pedidos hay en un estado. */
data class ConteoEstado(
    val estado: String,
    val cantidad: Int
)

/** Lo que muestra el panel (dashboard). */
data class DashboardUiState(
    val cargando: Boolean = false,
    val error: String? = null,
    /** Pedidos agrupados por el estado tal como está en la base. */
    val conteoEstados: List<ConteoEstado> = emptyList(),
    /** Suma de los Monto de los pedidos con fecha en este mes. */
    val ingresoMes: Long = 0,
    /** Lo que se gastó en material este mes (historial de compras). */
    val gastoMes: Long = 0,
    /** Ingreso menos gasto. */
    val gananciaMes: Long = 0
)

/**
 * Panel (dashboard): cuántos pedidos hay por estado y cómo va la plata
 * del mes (ingreso, gasto y ganancia).
 */
class DashboardVistaModelo(
    private val pedidosRepositorio: PedidoRepositorio = PedidoRepositorio(),
    private val repoInventario: inventarioRepositorio = inventarioRepositorio()
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    fun cargar() {
        viewModelScope.launch {
            _uiState.value = DashboardUiState(cargando = true)
            try {
                val pedidos = pedidosRepositorio.obtenerPedidos()

                // Si el historial no se puede leer, el gráfico igual funciona
                val historial = try {
                    repoInventario.obtenerHistorial()
                } catch (e: Exception) {
                    emptyList()
                }

                _uiState.value = resumen(pedidos, historial)
            } catch (e: Exception) {
                _uiState.value = DashboardUiState(
                    error = e.localizedMessage ?: "Error al cargar el panel"
                )
            }
        }
    }

    private fun resumen(
        pedidos: List<PedidoModelo>,
        historial: List<ModeloHistorial>
    ): DashboardUiState {
        val hoy = LocalDate.now()

        // Cuántos pedidos hay en cada estado (como está guardado en la base)
        val conteoEstados = pedidos
            .groupingBy { estadoNormalizado(it.estado) }
            .eachCount()
            .map { ConteoEstado(estado = it.key, cantidad = it.value) }
            .sortedByDescending { it.cantidad }

        // Ingreso: lo que se cobra por los pedidos con fecha de este mes
        val ingresoMes = pedidos
            .filter { esDelMes(it.fecha, hoy) }
            .sumOf { (it.monto ?: 0).toLong() }

        // Gasto: compras de material registradas en el historial este mes
        val gastoMes = historial
            .filter { esDelMes(it.fecha, hoy) && (it.costo ?: 0L) > 0L }
            .sumOf { it.costo ?: 0L }

        return DashboardUiState(
            conteoEstados = conteoEstados,
            ingresoMes = ingresoMes,
            gastoMes = gastoMes,
            gananciaMes = ingresoMes - gastoMes
        )
    }

    /** El estado tal como está en la base (solo uniforma mayúsculas). */
    private fun estadoNormalizado(estado: String?): String =
        estado?.trim()?.takeIf { it.isNotBlank() } ?: "sin estado"

    /** ¿Esta fecha cae en el mismo mes y año que hoy? */
    private fun esDelMes(fecha: String?, hoy: LocalDate): Boolean {
        val fechaPedido = FechaUtils.parsearFecha(fecha) ?: return false
        return fechaPedido.year == hoy.year && fechaPedido.month == hoy.month
    }
}
