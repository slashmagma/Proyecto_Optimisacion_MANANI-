# Aplicación MANANI — evidencia de programación

Código fuente de la aplicación Android del Proyecto APT (Fase 2), copiado desde el
repositorio del equipo sin artefactos de compilación.

- **Lenguaje:** Kotlin 2.0.0
- **Interfaz:** Jetpack Compose + Material 3
- **Backend:** Supabase (PostgreSQL, Auth, Storage, PostgREST)
- **Servicios externos:** Resend (correo), Gemini y Groq (chatbot), WorkManager (respaldo)
- **minSdk / targetSdk:** 24 / 37
- **Gradle:** 9.6.0 (wrapper incluido)
- **Módulo único:** `app`

## Estructura

```
app/src/main/java/com/Fenix/manami/
├── MainActivity.kt              Navegación raíz (login → home)
├── Login.kt                     HU-01 / HU-02: sesión con Supabase Auth
├── Home.kt, HomeVistaModelo.kt  Panel de inicio
├── pedidos/
│   ├── data/                    Modelos, DTO y PedidoRepositorio (PostgREST)
│   └── ui/                      Crear, listar, actualizar y detalle de pedidos
├── inventario/
│   ├── data/                    Modelos, historial y inventarioRepositorio
│   └── ui/                      Alta, edición, imágenes y vista de materiales
├── calendario.kt                HU-07: calendario de entregas
├── Chatbot.kt, ChatbotVistaModelo.kt   HU-05: chatbot con IA
├── Dashboard.kt, DashboardVistaModelo.kt  HU-07 / HU-08: dashboards
├── Prediccion.kt, PrediccionModelo.kt     HU-14: regresión y proyección
├── CopiaSeguridad*.kt, RespaldoWorker.kt  Respaldo programado
└── api/                         Clientes de correo, Gemini y Groq
```

## Cómo compilar

1. Abrir la carpeta en Android Studio (Ladybug o superior) con JDK 17 o superior.
2. Crear `local.properties` con `sdk.dir` apuntando al SDK de Android.
3. Configurar las credenciales en `gradle.properties` o en variables de entorno:
   - `SUPABASE_URL` y `SUPABASE_ANON_KEY`
   - `RESEND_API_KEY`, `GEMINI_API_KEY`, `GROQ_API_KEY`
4. Sincronizar Gradle y ejecutar `./gradlew assembleDebug`.
5. Instalar el APK en un dispositivo físico o emulador.

Las claves no se versionan: la app las lee de la configuración del proyecto.

## Trazabilidad con el informe

| Historia | Implementación principal |
| --- | --- |
| HU-01 / HU-02 | `Login.kt`, `SupabaseClient.kt` |
| HU-03 / HU-13 | `pedidos/ui/*`, `pedidos/data/PedidoRepositorio.kt` |
| HU-04 | `api/CorreoApi.kt`, `AlertaStock.kt` |
| HU-05 | `Chatbot.kt`, `api/GeminiApi.kt`, `api/GroqApi.kt` |
| HU-06 / HU-09 | `inventario/ui/*`, `inventario/data/inventarioRepositorio.kt` |
| HU-07 / HU-08 | `Dashboard.kt`, `DashboardVistaModelo.kt`, `calendario.kt` |
| HU-14 | `Prediccion.kt`, `PrediccionModelo.kt`, `PrediccionVistaModelo.kt` |
| Respaldo | `CopiaSeguridad.kt`, `GeneradorRespaldo.kt`, `RespaldoWorker.kt` |

La app se ejecutó en un celular físico y en emulador; el APK se genera desde este
mismo código con `./gradlew assembleRelease`.
