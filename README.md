# La preperdespensa

Inventario doméstico Android, offline primero. Kotlin, Jetpack Compose, Room y Gradle.

## Primera entrega

- Splash animado y acceso local por nombre/PIN (sesión conservada hasta cerrar sesión).
- Añadir producto, descripción, categoría, reserva/diario, código/QR y lote con cantidad y caducidad opcional.
- Si se escanea primero un código ya registrado, se puede sumar una unidad a un lote elegido (mantiene su caducidad) o seguir a mano para crear un lote con fecha diferente.
- Búsqueda aproximada por nombre o descripción, exacta por código; filtros por tipo y reserva.
- Inventario paginado en bloques de 20; detalle por lote. En «Revisar BD» se elige entre inventario, movimientos y eliminados.
- Restar una unidad con confirmación (prioriza lote que antes caduca); eliminación lógica completa con confirmación.
- Historial persistente de acciones con autor, fecha y snapshot del producto.
- Escáner de cámara integrado offline y recordatorio diario flexible de caducidades dentro de 30 días.
- Menú de alertas por lote: amarillo (30 días), naranja (15), rojo (7) y morado (2). Los lotes vencidos se retiran del stock al día siguiente con movimiento auditable. Se muestran dos meses de movimientos; los eventos antiguos se conservan en la base.

**No incluye aún la sincronización ni un servidor central.** Los PIN de esta fase son locales, no credenciales de red.

El splash usa una copia local del GIF proporcionado por el usuario en `app/src/main/res/raw/splash.gif`; no se descarga al abrir la aplicación.

## Ramas

- `main`: versión base estable y rama predeterminada.
- `develop`: rama de integración.
- `feature/*` y `fix/*`: trabajo nuevo; se crean **desde `develop`** y regresan a `develop` mediante revisión.

La interfaz usa la paleta «Despensa cálida»: crema, verde bosque y acentos terracota.

## Abrir y firmar

Abrir la carpeta raíz en Android Studio con Android SDK 35 y JDK 17+. Los APK
de prueba se generan y entregan **solo mediante GitHub Actions**. No generar
ni instalar APK locales como procedimiento habitual.

Si excepcionalmente se compila localmente, proporcionar
`PREPER_TEST_STORE_FILE`, `PREPER_TEST_STORE_PASSWORD` y
`PREPER_TEST_KEY_PASSWORD` desde un gestor seguro, fuera del repositorio.
Gradle comprueba la huella del certificado estable **antes de compilar** y
falla si faltan las credenciales o la clave no coincide; no usa la firma
debug automática del ordenador. Nunca subir el keystore ni sus contraseñas a
Git. La clave actual es para pruebas; una firma de producción requiere
una decisión y custodia separadas. Permisos de cámara y notificaciones se piden cuando se usan.

## Probar antes de integrar

Cada pull request hacia `develop` o `main` compila y ejecuta las pruebas unitarias, y publica un **APK debug** en la pestaña **Actions** de la PR (artefacto `LaPreperdespensa-PR-<número>-debug`). Abre la ejecución correcta, descarga y descomprime el artefacto, e instala `app-debug.apk` en tu Android. El enlace caduca a los 30 días. No se integra una PR hasta entregar su APK y recibir confirmación tras probarlo.

Es una compilación de prueba, no una versión de producción. Desde beta-11,
Actions comprueba siempre la misma firma para permitir actualizaciones sin
desinstalar. Los APK anteriores con otra firma **no pueden actualizarse
directamente**: no desinstales una app con datos que quieras conservar.

## Documentación

- `AGENTS.md`: instrucciones para asistentes de desarrollo.
- `REMEMBER.md`: acuerdos y progreso persistentes.
- `docs/ARCHITECTURE.md`: modelo, decisiones, limitaciones y próxima fase.
- `docs/ROADMAP.md`: entrega siguiente y criterios.
- `docs/TEST_PLAN.md`: comprobaciones automatizadas y manuales.
