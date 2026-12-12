package com.Fenix.manami.pedidos.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Fenix.manami.AlertaStock
import com.Fenix.manami.MedidasUtils
import com.Fenix.manami.inventario.data.ModeloInventario
import com.Fenix.manami.inventario.data.inventarioRepositorio
import com.Fenix.manami.pedidos.data.BirreteEstolaInsertDto
import com.Fenix.manami.pedidos.data.DetallePedidoCompleto
import com.Fenix.manami.pedidos.data.MaterialPedidoEnMemoria
import com.Fenix.manami.pedidos.data.MaterialPedidoInsertDto
import com.Fenix.manami.pedidos.data.PantalonInsertDto
import com.Fenix.manami.pedidos.data.PedidoEdicionDto
import com.Fenix.manami.pedidos.data.PedidoModelo
import com.Fenix.manami.pedidos.data.PedidoRepositorio
import com.Fenix.manami.pedidos.data.PoleraInsertDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Estados posibles de un pedido (lista fija en la app). */
val ESTADOS_PEDIDO = listOf("espera", "activo", "terminado", "entregado")

/** Una medida editable dentro de un trabajo. */
data class MedidaCampo(
    val campo: String,     // columna en la base: "ancho", "alto_talle"...
    val etiqueta: String,  // texto visible: "Ancho", "Alto talle"...
    val valorTexto: String
)

/**
 * Las medidas de un trabajo, listas para editar en el modo edición.
 *
 * OJO: la tabla detalle_pedidos no tiene columna "id", así que el trabajo
 * se identifica con "clave" = "pantalon:3" (tipo + id de su fila de medidas).
 */
data class MedidasEdicion(
    val clave: String?,
    val idDetalle: Int?,
    val tipo: String?,   // "pantalon" | "polera" | "birrete+estola"
    val idTabla: Int?,   // pantalon_id / polera_id / birrete_estola_id
    val campos: List<MedidaCampo>
)

data class DetallePedidoUiState(
    val pedido: PedidoModelo? = null,
    val detalles: List<DetallePedidoCompleto> = emptyList(),
    val cargando: Boolean = false,
    val modoEdicion: Boolean = false,
    val costoTexto: String = "",
    val estadoTexto: String = "",
    val fechaTexto: String = "",
    val medidasEdicion: List<MedidasEdicion> = emptyList(),
    val guardando: Boolean = false,
    val error: String? = null,

    // ===== Materiales que usa el pedido =====
    val materiales: List<MaterialPedidoEnMemoria> = emptyList(),
    val materialesCargados: List<ModeloInventario> = emptyList(),
    val cargandoMateriales: Boolean = false,
    val guardandoMateriales: Boolean = false,
    val avisoMateriales: String? = null
)

class DetallePedidoVistaModelo(
    private val repositorio: PedidoRepositorio = PedidoRepositorio(),
    private val repositorioInventario: inventarioRepositorio = inventarioRepositorio()
) : ViewModel() {

    private val _uiState = MutableStateFlow(DetallePedidoUiState())
    val uiState: StateFlow<DetallePedidoUiState> = _uiState.asStateFlow()

    fun cargarDetalle(pedidoId: Int) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(cargando = true, error = null)
            try {
                val pedido = repositorio.obtenerPedidoPorId(pedidoId)
                val detalles = repositorio.obtenerDetallesCompletos(pedidoId)
                val materialesGuardados = repositorio.obtenerMaterialesPedido(pedidoId)

                _uiState.value = DetallePedidoUiState(
                    pedido = pedido,
                    detalles = detalles,
                    costoTexto = pedido?.monto?.toString() ?: "",
                    estadoTexto = pedido?.estado?.takeIf { it.isNotBlank() } ?: ESTADOS_PEDIDO.first(),
                    fechaTexto = pedido?.fecha ?: "",
                    medidasEdicion = detalles.map { construirMedidasEdicion(it) },
                    materiales = materialesGuardados.map {
                        MaterialPedidoEnMemoria(
                            idMaterial = it.idMaterial,
                            nombreMaterial = it.nombreMaterial,
                            cantidadTexto = it.cantidad?.let { c ->
                                if (c % 1f == 0f) c.toInt().toString() else "$c"
                            } ?: "",
                            unidadMedida = it.unidadMedida
                        )
                    }
                )

                cargarMaterialesInventario()
            } catch (e: Exception) {
                _uiState.value = DetallePedidoUiState(error = e.localizedMessage ?: "Error al cargar")
            }
        }
    }

    // ===== Materiales del inventario (para el dropdown) =====

    private fun cargarMaterialesInventario() {
        if (_uiState.value.materialesCargados.isNotEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(cargandoMateriales = true) }
            try {
                val lista = repositorioInventario.obtenerInventario()
                _uiState.update { it.copy(cargandoMateriales = false, materialesCargados = lista) }
            } catch (e: Exception) {
                _uiState.update { it.copy(cargandoMateriales = false) }
            }
        }
    }

    /** Agrega una fila vacía a la lista de materiales. */
    fun agregarMaterial() {
        _uiState.update {
            it.copy(materiales = it.materiales + MaterialPedidoEnMemoria())
        }
    }

    fun eliminarMaterial(index: Int) {
        _uiState.update { estado ->
            if (index in estado.materiales.indices) {
                estado.copy(materiales = estado.materiales.filterIndexed { i, _ -> i != index })
            } else estado
        }
    }

    /** Elige un material del inventario en la fila "index". */
    fun seleccionarMaterial(index: Int, material: ModeloInventario?) {
        _uiState.update { estado ->
            if (index !in estado.materiales.indices) {
                estado
            } else {
                val nuevos = estado.materiales.toMutableList()
                nuevos[index] = MaterialPedidoEnMemoria(
                    idMaterial = material?.id,
                    nombreMaterial = material?.nombreMaterial ?: "",
                    cantidadTexto = nuevos[index].cantidadTexto,
                    unidadMedida = material?.unidadMedida
                )
                estado.copy(materiales = nuevos)
            }
        }
    }

    fun onCantidadMaterialChange(index: Int, valor: String) {
        _uiState.update { estado ->
            if (index !in estado.materiales.indices) {
                estado
            } else {
                val nuevos = estado.materiales.toMutableList()
                val limpio = MedidasUtils.filtrarDecimal(valor)
                nuevos[index] = nuevos[index].copy(cantidadTexto = limpio)
                estado.copy(materiales = nuevos)
            }
        }
    }

    /**
     * Guarda los materiales del pedido: descuenta del inventario y manda
     * el correo de alerta si algo quedó con poco stock o faltó.
     */
    fun guardarMateriales(pedidoId: Int) {
        viewModelScope.launch {
            val estado = _uiState.value

            val conMaterial = estado.materiales.filter { it.idMaterial != null }
            if (conMaterial.isEmpty()) {
                _uiState.update { it.copy(error = "Agrega al menos un material del inventario") }
                return@launch
            }

            val sinCantidad = conMaterial.any { MedidasUtils.parseDecimal(it.cantidadTexto) == null }
            if (sinCantidad) {
                _uiState.update { it.copy(error = "Escribe la cantidad de cada material") }
                return@launch
            }

            _uiState.update { it.copy(guardandoMateriales = true, error = null, avisoMateriales = null) }

            try {
                // ===== Guarda la lista en la base de datos =====
                val hoy = java.time.LocalDate.now().toString()

                repositorio.eliminarMaterialesPedido(pedidoId)
                repositorio.guardarMaterialesPedido(
                    pedidoId = pedidoId,
                    materiales = conMaterial.map { m ->
                        MaterialPedidoInsertDto(
                            idMaterial = m.idMaterial,
                            nombreMaterial = m.nombreMaterial,
                            cantidad = MedidasUtils.parseDecimal(m.cantidadTexto),
                            unidadMedida = m.unidadMedida,
                            fecha = hoy
                        )
                    }
                )

                // ===== Descuenta del inventario y revisa el stock =====
                val revisados = conMaterial.map { m ->
                    val resultado = AlertaStock.descontarMaterial(
                        repositorio = repositorioInventario,
                        materialId = m.idMaterial,
                        cantidadPedida = MedidasUtils.parseDecimal(m.cantidadTexto) ?: 0f,
                        unidadPedido = m.unidadMedida
                    )
                    AlertaStock.MaterialRevisado(
                        nombre = m.nombreMaterial,
                        unidad = m.unidadMedida,
                        cantidadPedida = MedidasUtils.parseDecimal(m.cantidadTexto) ?: 0f,
                        resultado = resultado
                    )
                }

                // ===== Correo con todos los materiales =====
                AlertaStock.enviarAlertaStockBajo(revisados = revisados)

                val faltaron = revisados.filter { it.resultado?.alcanzaba == false }

                _uiState.update {
                    it.copy(
                        guardandoMateriales = false,
                        avisoMateriales = if (faltaron.isEmpty()) {
                            "✓ Materiales guardados y stock descontado."
                        } else {
                            "⚠️ A ${faltaron.size} material(es) le faltó stock: " +
                                    faltaron.joinToString(", ") { f -> f.nombre } +
                                    ". Se envió un correo con el detalle."
                        }
                    )
                }

                // Recarga el inventario para que muestre los nuevos valores
                cargarMaterialesInventario()

            } catch (e: Exception) {
                _uiState.update {
                    it.copy(guardandoMateriales = false, error = e.localizedMessage ?: "Error al guardar")
                }
            }
        }
    }

    fun limpiarAvisoMateriales() {
        _uiState.update { it.copy(avisoMateriales = null, error = null) }
    }

    fun alternarModoEdicion() {
        _uiState.update { estado ->
            // Al entrar prepara los campos con los valores actuales;
            // al salir descarta lo que se haya escrito sin guardar.
            estado.copy(
                modoEdicion = !estado.modoEdicion,
                costoTexto = estado.pedido?.monto?.toString() ?: "",
                estadoTexto = estado.pedido?.estado?.takeIf { it.isNotBlank() } ?: ESTADOS_PEDIDO.first(),
                fechaTexto = estado.pedido?.fecha ?: "",
                medidasEdicion = estado.detalles.map { construirMedidasEdicion(it) },
                error = null
            )
        }
    }

    fun onCostoChange(valor: String) {
        _uiState.update { it.copy(costoTexto = valor) }
    }

    fun onEstadoChange(valor: String) {
        _uiState.update { it.copy(estadoTexto = valor) }
    }

    fun onFechaChange(valor: String) {
        _uiState.update { it.copy(fechaTexto = valor) }
    }

    /** Cambia una medida (por clave del trabajo + nombre de columna). */
    fun onMedidaChange(clave: String?, campo: String, valor: String) {
        val limpio = MedidasUtils.filtrarDecimal(valor)
        _uiState.update { estado ->
            estado.copy(
                medidasEdicion = estado.medidasEdicion.map { med ->
                    if (clave != null && med.clave == clave) {
                        med.copy(
                            campos = med.campos.map { c ->
                                if (c.campo == campo) c.copy(valorTexto = limpio) else c
                            }
                        )
                    } else med
                }
            )
        }
    }

    /**
     * Guarda TODO lo editable en el modo edición: monto, estado, fecha
     * del pedido y las medidas de cada trabajo.
     */
    fun guardarCambios(pedidoId: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(guardando = true, error = null) }
            try {
                val estado = _uiState.value

                repositorio.actualizarPedidoEdicion(
                    pedidoId,
                    PedidoEdicionDto(
                        monto = estado.costoTexto.trim().toIntOrNull(),
                        estado = estado.estadoTexto.trim().ifEmpty { null },
                        fecha = estado.fechaTexto.trim().ifEmpty { null }
                    )
                )

                estado.medidasEdicion.forEach { guardarMedidas(it) }

                val pedidoActualizado = repositorio.obtenerPedidoPorId(pedidoId)
                val detallesActualizados = repositorio.obtenerDetallesCompletos(pedidoId)
                _uiState.update {
                    it.copy(
                        pedido = pedidoActualizado,
                        detalles = detallesActualizados,
                        medidasEdicion = detallesActualizados.map { d -> construirMedidasEdicion(d) },
                        modoEdicion = false,
                        guardando = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(guardando = false, error = e.localizedMessage ?: "Error al guardar")
                }
            }
        }
    }

    /** Escribe las medidas de un trabajo en su tabla (pantalon/polera/birrete_estola). */
    private suspend fun guardarMedidas(med: MedidasEdicion) {
        val id = med.idTabla ?: return

        fun v(campo: String): Float? =
            MedidasUtils.parseDecimal(med.campos.firstOrNull { it.campo == campo }?.valorTexto)

        when (med.tipo?.lowercase()) {
            "pantalon" -> repositorio.actualizarPantalon(
                id,
                PantalonInsertDto(
                    ancho = v("ancho"),
                    alto = v("alto"),
                    altoTalle = v("alto_talle"),
                    cintura = v("cintura"),
                    cadera = v("cadera"),
                    tiro = v("tiro")
                )
            )
            "polera" -> repositorio.actualizarPolera(
                id,
                PoleraInsertDto(
                    espalda = v("espalda"),
                    ancho = v("ancho"),
                    alto = v("alto"),
                    cisa = v("cisa"),
                    altoTalle = v("alto_talle"),
                    largoManga = v("largo_manga"),
                    cintura = v("cintura"),
                    cadera = v("cadera"),
                    tiro = v("tiro")
                )
            )
            "birrete+estola" -> repositorio.actualizarBirreteEstola(
                id,
                BirreteEstolaInsertDto(
                    birrete = v("birrete"),
                    estola = v("estola")
                )
            )
        }
    }

    fun eliminarTrabajo(detalle: DetallePedidoCompleto, pedidoId: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(cargando = true, error = null) }
            try {
                repositorio.eliminarTrabajoDetalle(detalle)
                cargarDetalle(pedidoId)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(cargando = false, error = e.localizedMessage ?: "Error al eliminar")
                }
            }
        }
    }
}

// ============================================
// MEDIDAS DE LOS TRABAJOS (MODO EDICIÓN)
// ============================================

/** Columnas de la base y su etiqueta visible, según el tipo de trabajo. */
private fun columnasMedidas(tipo: String?): List<Pair<String, String>> = when (tipo?.lowercase()) {
    "pantalon" -> listOf(
        "ancho" to "Ancho",
        "alto" to "Alto",
        "alto_talle" to "Alto talle",
        "cintura" to "Cintura",
        "cadera" to "Cadera",
        "tiro" to "Tiro"
    )
    "polera" -> listOf(
        "espalda" to "Espalda",
        "ancho" to "Ancho",
        "alto" to "Alto",
        "cisa" to "Cisa",
        "alto_talle" to "Alto talle",
        "largo_manga" to "Largo manga",
        "cintura" to "Cintura",
        "cadera" to "Cadera",
        "tiro" to "Tiro"
    )
    "birrete+estola" -> listOf(
        "birrete" to "Birrete",
        "estola" to "Estola"
    )
    else -> emptyList()
}

/** Valores actuales de las medidas de un trabajo, por columna. */
private fun valoresMedidas(detalle: DetallePedidoCompleto): Map<String, Float?> {
    val p = detalle.pantalon
    val o = detalle.polera
    val b = detalle.birreteEstola
    return when (detalle.tipoPedido?.lowercase()) {
        "pantalon" -> if (p == null) emptyMap() else mapOf(
            "ancho" to p.ancho,
            "alto" to p.alto,
            "alto_talle" to p.altoTalle,
            "cintura" to p.cintura,
            "cadera" to p.cadera,
            "tiro" to p.tiro
        )
        "polera" -> if (o == null) emptyMap() else mapOf(
            "espalda" to o.espalda,
            "ancho" to o.ancho,
            "alto" to o.alto,
            "cisa" to o.cisa,
            "alto_talle" to o.altoTalle,
            "largo_manga" to o.largoManga,
            "cintura" to o.cintura,
            "cadera" to o.cadera,
            "tiro" to o.tiro
        )
        "birrete+estola" -> if (b == null) emptyMap() else mapOf(
            "birrete" to b.birrete,
            "estola" to b.estola
        )
        else -> emptyMap()
    }
}

private fun textoMedida(v: Float?): String {
    if (v == null) return ""
    return if (v % 1f == 0f) v.toInt().toString() else v.toString()
}

/**
 * Identifica un trabajo SIN usar "id" (detalle_pedidos no lo tiene):
 * combina el tipo de trabajo con el id de su fila de medidas.
 */
fun claveMedidas(detalle: DetallePedidoCompleto): String? {
    val id = detalle.pantalonId ?: detalle.poleraId ?: detalle.birreteEstolaId ?: return null
    return "${detalle.tipoPedido?.lowercase()}:$id"
}

/** Arma la fila de medidas de un trabajo para mostrarla/editarla. */
fun construirMedidasEdicion(detalle: DetallePedidoCompleto): MedidasEdicion {
    val valores = valoresMedidas(detalle)
    val columnas = columnasMedidas(detalle.tipoPedido)

    // Solo las medidas que existen en la base (las nulas no se muestran,
    // igual que en modo vista). Si ninguna tiene valor, se muestran todas
    // para poder cargarlas.
    val visibles = if (valores.isEmpty()) {
        emptyList()
    } else {
        val conValor = columnas.filter { (columna, _) -> valores[columna] != null }
        if (conValor.isEmpty()) columnas else conValor
    }

    return MedidasEdicion(
        clave = claveMedidas(detalle),
        idDetalle = detalle.idDetalle,
        tipo = detalle.tipoPedido,
        idTabla = when (detalle.tipoPedido?.lowercase()) {
            "pantalon" -> detalle.pantalonId
            "polera" -> detalle.poleraId
            "birrete+estola" -> detalle.birreteEstolaId
            else -> null
        },
        campos = visibles.map { (columna, etiqueta) ->
            MedidaCampo(
                campo = columna,
                etiqueta = etiqueta,
                valorTexto = textoMedida(valores[columna])
            )
        }
    )
}
