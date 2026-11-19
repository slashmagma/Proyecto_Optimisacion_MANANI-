package com.Fenix.manami

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Fenix.manami.inventario.data.inventarioRepositorio
import com.Fenix.manami.pedidos.data.PedidoRepositorio
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Lo que muestra la pantalla de predicción. */
data class PrediccionUiState(
    val cargando: Boolean = false,
    val error: String? = null,
    /** Mes al que apunta la predicción ("diciembre 2026"). */
    val mesObjetivo: String = "",
    /** Materiales sugeridos a comprar, del mayor al menor. */
    val sugerencias: List<PrediccionMaterial> = emptyList(),
    /** Los 3 materiales más utilizados (para el podio). */
    val masUsados: List<MaterialUsado> = emptyList(),
    /** Cuántos meses de historia se usaron para predecir. */
    val mesesAnalizados: Int = ModeloPrediccion.MESES_A_ANALIZAR
)

/**
 * Predice qué materiales conviene comprar el próximo mes.
 *
 * Junta tres fuentes: el inventario (stock actual), el historial de compras
 * y lo que ocuparon los pedidos, y se las pasa al [ModeloPrediccion].
 */
class PrediccionVistaModelo(
    private val repoInventario: inventarioRepositorio = inventarioRepositorio(),
    private val repoPedidos: PedidoRepositorio = PedidoRepositorio()
) : ViewModel() {

    private val _uiState = MutableStateFlow(PrediccionUiState())
    val uiState: StateFlow<PrediccionUiState> = _uiState.asStateFlow()

    fun cargar() {
        viewModelScope.launch {
            _uiState.value = PrediccionUiState(cargando = true)
            try {
                val inventario = repoInventario.obtenerInventario()

                // Si algo de esto falla, igual se intenta con lo que haya
                val historial = try {
                    repoInventario.obtenerHistorial()
                } catch (e: Exception) {
                    emptyList()
                }

                val materialesPedido = try {
                    repoPedidos.obtenerTodosLosMaterialesPedido()
                } catch (e: Exception) {
                    emptyList()
                }

                val sugerencias = ModeloPrediccion.predecir(
                    inventario = inventario,
                    historial = historial,
                    materialesPedido = materialesPedido
                )

                val masUsados = ModeloPrediccion.masUtilizados(
                    inventario = inventario,
                    historial = historial,
                    materialesPedido = materialesPedido
                )

                _uiState.value = PrediccionUiState(
                    mesObjetivo = proximoMes(),
                    sugerencias = sugerencias,
                    masUsados = masUsados
                )
            } catch (e: Exception) {
                _uiState.value = PrediccionUiState(
                    error = e.localizedMessage ?: "No se pudo calcular la predicción"
                )
            }
        }
    }

    /** "diciembre 2026" (el mes al que apunta la compra). */
    private fun proximoMes(): String {
        val mes = LocalDate.now().plusMonths(1)
        val texto = mes.month
            .getDisplayName(TextStyle.FULL, Locale.forLanguageTag("es"))
            .replaceFirstChar { it.uppercase() }
        return "$texto ${mes.year}"
    }
}
