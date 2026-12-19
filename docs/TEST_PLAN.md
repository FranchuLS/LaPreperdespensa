# Plan de validación

## Automatizado

Los APK de prueba se generan en GitHub Actions, no localmente. Solo si se
dispone de la clave estable y las tres variables `PREPER_TEST_STORE_*`,
ejecutar `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin`;
sin esas credenciales Gradle falla antes de producir un APK.

Los tests instrumentados de Room requieren móvil/emulador conectado:
`.\gradlew.bat :app:connectedDebugAndroidTest`.

## En un teléfono real

1. Primera apertura: GIF visible; crear primer miembro con PIN. Cerrar y reabrir: entra sin volver a pedir PIN. Cerrar sesión y comprobar que pide credenciales.
2. Añadir varios miembros; entrar como otro y comprobar que el historial guarda el actor correcto.
3. Alta de producto con código, dos cantidades y fecha. Reponer el mismo código con fecha anterior: confirmar nuevo lote, verificar cantidad total y dos lotes.
4. Restar una unidad: cancelar (ningún cambio); confirmar (resta del lote que caduca antes), repetir con cero unidades (no permite negativos).
5. Buscar por fragmento de nombre/descripción y por código; filtros diario/reserva y tipo; 21 productos y navegación por páginas.
6. «Revisar BD»: alternar entre Inventario, Movimientos y Eliminados. Eliminar producto: confirmar, desaparece del inventario y aparece en las otras dos vistas con nombre, autor y hora; el registro permanece al cerrar la app.
7. Escanear EAN/QR sin conexión de datos y sin Google Play Services; denegar permiso de cámara y comprobar entrada manual.
8. En Android 13+: conceder/rechazar notificaciones. Forzar Worker desde pruebas o esperar su ejecución flexible; comprobar que retira los lotes vencidos y avisa sobre los que caducan dentro de 30 días.
9. Girar pantalla, matar/restaurar proceso y revisar accesibilidad con TalkBack. Estas validaciones manuales completas siguen pendientes.
10. En 0.2.1: escanear un código registrado antes de escribir el nombre; elegir un lote para +1 y comprobar que conserva su fecha y registra actor y evento. Repetir con «seguir añadiendo a mano» y una fecha diferente; comprobar que crea otro lote. Revisar la etiqueta «La Preperdespensa» en el escritorio (en el dock Android puede ocultar los nombres).
11. En 0.3.0: comprobar las franjas de 30, 15, 7 y 2 días y que hoy se mantiene activo; al día siguiente retirar únicamente el lote vencido, dejar los demás y el producto activos, comprobar evento «Sistema» y evitar un segundo evento al repetir la tarea. Comprobar que movimientos de más de dos meses se ocultan sin borrarse de Room. Reabrir tras el cambio de día y comprobar stock.

## Resultados observados

- Compilación de APK y tests unitarios: correctos.
- En 0.2.1 pasan seis tests instrumentados en emulador Android API 37 (reposiciones en lote elegido, protección ante lote ajeno y producto eliminado, búsquedas, resta y etiqueta/icono del lanzador).
- En 0.3.0 pasan nueve tests instrumentados en emulador Android API 37, incluyendo retirada idempotente por lote, stock cero, actor «Sistema», ventana de historial y conservación de eventos antiguos.
- En el primer incremento de 0.4.0 pasan doce tests instrumentados en emulador Android API 37: migración Room 1→2 con inventario, miembros e historial preservados y cola nueva vacía; operaciones manuales estructuradas con mismo ID que el evento; intentos inválidos sin nuevas entradas. También pasan compilación y tests unitarios. **No se ha probado sincronización entre móviles porque todavía no existe.**
- En el segundo incremento de 0.4.0 pasan 19 tests instrumentados en emulador API 37: migración 1→3 y 2→3, rechazo de segunda resta de la última unidad (también simultánea), código duplicado, autor no autorizado, colisión de UUID, reintentos idempotentes y preservación de la cola existente. Todavía no hay conexión entre dispositivos.
- En el tercer incremento pasan 26 tests instrumentados API 37: migración 1/2/3→4, firma de identidad persistente, alta y revocación de claves públicas autorizadas y handshake TLS en bucle local con huella válida/inválida. Compilación y tests unitarios pasan. No se han conectado dos móviles; no hay servidor ni cliente.
- En el cuarto incremento pasan 30 tests instrumentados API 37, incluyendo migración 4→5, conflicto de código offline, corrección de stock tras la confirmación y protección ante edición local durante una descarga. Compilación y tests unitarios pasan. **No equivale a probar tres móviles ni la recuperación manual del central.**
- Instalación y apertura del APK: la pantalla inicial de registro apareció sin excepciones AndroidRuntime.
- Pendiente la prueba de cámara/QR y notificaciones en un teléfono físico.

## Candidato 0.4.0

El usuario probó la sincronización con mejor resultado y excluyó expresamente la
recuperación manual del central de 0.4.0. Comprobar la actualización desde beta-11
**sin desinstalar**, con la misma firma y preservando inventario, historial, PIN
local, emparejamiento y operaciones pendientes; después probar sincronización de
ida y vuelta y reconexión. Véase `docs/RELEASE_0.4.0.md`. El usuario aprobó
el APK candidato de Actions (run 49637455089) para integrarlo en `main`.
