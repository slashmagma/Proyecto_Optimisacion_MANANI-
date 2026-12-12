# Base de datos — Proyecto MANANI

Evidencia de **almacenamiento de datos** del Proyecto APT (Fase 2).
Motor: **PostgreSQL 15 gestionado por Supabase**. La aplicación Android no tiene
base de datos local: toda lectura y escritura pasa por HTTPS hacia PostgREST y
Storage, autenticada con Supabase Auth (JWT).

## Contenido de la carpeta

| Archivo | Qué es |
| --- | --- |
| `Esquema_Manani_Supabase.sql` | Script reproducible del esquema físico: 10 tablas de negocio, claves, restricciones `CHECK`, 11 índices, políticas RLS y datos semilla del catálogo. |
| `Modelo_Datos_Manani.png` | Modelo entidad-relación con las 8 líneas de relación 1..N (PK → FK) entre tablas; exportado desde el diseño (Sprint 2, sin cambios de tablas en el Sprint 3). |
| `Diccionario_Datos_Manani.xlsx` | Diccionario de datos: 10 tablas, 52 filas de columnas y hoja `Relaciones` con cardinalidades y acciones de borrado. |
| `Datos_Origen_Fenix.xlsx` | Registro histórico real de la empresa (pedidos y medidas por persona) que se usó como origen para migrar y para probar el motor predictivo. |

## Modelo (10 tablas de negocio + `auth.users`)

- **Catálogo:** `tipo_pedido`, `personas`.
- **Medidas:** `pantalon`, `polera`, `birrete_estola` (una fila por juego de medidas).
- **Transaccional:** `pedidos` → `detalle_pedidos` (N:1, `ON DELETE CASCADE`) y
  `materiales_pedido` (consumo de insumos por pedido).
- **Inventario:** `inventario` (stock y costo unitario) e `historial_inventario`
  (serie de compras y reposiciones).
- **Autenticación:** `auth.users`, administrada por Supabase Auth. Es la tabla 11
  del modelo y la base de las políticas RLS.

Decisiones de diseño relevantes:

1. **Medidas desnormalizadas en `detalle_pedidos`.** El detalle guarda una copia de
   las medidas además de las claves foráneas. Así un pedido histórico no cambia si
   más adelante se edita el catálogo de medidas.
2. **`historial_inventario` y `materiales_pedido` guardan el nombre del material.**
   Permiten reconstruir la serie de consumo de 6 meses aunque un material se
   elimine del inventario; es la entrada del motor predictivo (HU-14).
3. **`Estado` con `CHECK`.** Restringe el estado del pedido a `pendiente`,
   `en_proceso` y `entregado`, que la app muestra como semáforo (rojo, gris y verde).
4. **Índices por fecha y por clave foránea.** Sostienen los dashboards por período
   (HU-07 y HU-08) y el filtro de pedidos próximos a vencer (HU-13).

## Seguridad

- RLS habilitado en las 10 tablas de negocio.
- Una política `acceso_autenticado` por tabla: `for all to authenticated`
  con `using (auth.uid() is not null)` y `with check (auth.uid() is not null)`.
  Sin sesión válida, PostgREST no devuelve filas.
- El cliente usa solo la **clave anónima** (`anon key`); la clave de servicio no se
  distribuye en el APK.
- Las imágenes se guardan en el bucket **`materiales`** de Storage y la tabla solo
  conserva la ruta (`imagen_m`).

## Respaldo y restauración

La app incluye una copia de seguridad programada con **WorkManager**
(`RespaldoWorker`), que serializa las tablas a JSON y la deja disponible para
exportar o compartir.

Para restaurar en un entorno nuevo:

1. Crear el proyecto en Supabase y ejecutar `Esquema_Manani_Supabase.sql` en el
   SQL Editor (crea tablas, índices, RLS y catálogo).
2. Crear el bucket `materiales` en Storage.
3. Cargar el JSON de respaldo desde la pantalla *Copia de seguridad* de la app.
4. Verificar conteos: `select count(*) from pedidos;` y
   `select count(*) from inventario;`.

## Cómo se generó este esquema

El script se reconstruyó a partir de los modelos Kotlin (`ModeloPedidos.kt`,
`ModeloInventario.kt`, `HistorialInventario.kt`, `MaterialPedido.kt`) y de las
consultas reales de `PedidoRepositorio.kt` e `inventarioRepositorio.kt`, para que
los nombres de tabla y columna coincidan exactamente con lo que consume la app.
