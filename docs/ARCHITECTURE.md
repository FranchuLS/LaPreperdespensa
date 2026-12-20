# Arquitectura y decisiones

## Evaluación tecnológica (9 diciembre 2026)

La estructura propuesta encaja, adaptada al dominio: `data` (entidades, DAO, repositorio, sesión), `ui/screens`, `ui/viewmodel`, `ui/components`, `ui/theme`, `alarm`. No se crean capas `domain` ni módulos Gradle artificiales antes de necesitarlos. La sesión se expone mediante `SessionViewModel` + `StateFlow`; las listas consumen Flows de Room conscientes del ciclo de vida. Los formularios simples usan estado Compose local; convertir su lógica a ViewModels de pantalla si crece.

Kotlin 2.0 era correcto pero no reciente: Kotlin 2.5.0 es estable (diciembre 2026). El proyecto fija 2.2.21 con AGP 8.13.2 por compatibilidad y por el SDK instalado; actualizar el bloque AGP/Gradle/Kotlin/KSP/compileSdk en conjunto. Compose Compiler se configura con el plugin de Kotlin 2.x; Compose BOM fija versiones UI. Room 2.8.5 + KSP2 y exportación de esquemas; nunca migración destructiva. WorkManager sirve para comprobaciones **aproximadas**, no alarmas exactas. Navigation Compose 2.9.x es estable; Navigation 3 es recomendación nueva de Android para navegación Compose y se puede adoptar después de fijar la versión de herramientas compatible. Material 3 para UI. ML Kit integrado frente a Google Code Scanner porque este último depende de Play Services.

## Modelo local

- `members`: UUID, nombre único y derivado PBKDF2 del PIN con salt aleatorio. El primer miembro se crea en inicio; otros se añaden desde el menú autenticado. Es un bloqueo local doméstico, **no** autenticación fuerte ni autoridad de red. Con un PIN de 4–8 cifras y acceso físico al almacenamiento, no promete resistencia a extracción.
- `products`: UUID, nombre, descripción, tipo, reserva/diario, código opcional, fecha de eliminación lógica.
- `batches`: UUID, ID de producto, cantidad entera no negativa y fecha ISO `yyyy-MM-dd` opcional. Alta inicial crea un lote; si el código ya existe, se confirma crear otro lote del mismo producto. En ese caso prevalecen los metadatos del producto existente; editar la ficha queda pendiente. Al escanear un código existente, se puede sumar una unidad a un lote elegido (sin cambiar su fecha) o continuar a mano para crear otro lote con fecha distinta. Ambas reposiciones se auditan en la misma transacción.
- `events`: UUID de operación, producto/lote, ID y nombre de actor, acción, delta, milisegundos UTC e instantánea legible. Alta, resta y eliminación se confirman atómicamente con los datos mediante `RoomDatabase.withTransaction`.
- Caducidad: un lote se considera disponible durante toda su fecha; desde el día siguiente deja de contar para stock y no se puede restar ni reponer rápidamente. La tarea periódica y la apertura de la app ponen a cero los lotes vencidos con evento `EXPIRE`, identificador de actor `system:expiry`, nombre «Sistema», cantidad y fecha en la instantánea, en una misma transacción; solo afecta a ese lote. Los eventos se conservan; la pantalla de movimientos muestra únicamente los dos últimos meses naturales según la zona horaria del dispositivo.
- El historial actual sirve para auditoría local, **no es aún un protocolo de replicación**: en fase 2 habrá que versionar un payload estructurado (metadatos y fechas de lote), cursors y confirmaciones.
- Lecturas vienen de Room como fuente local; pantallas no acceden al DAO. El borrado no destruye lotes ni eventos; se oculta del inventario.
- «Revisar BD» ofrece tres proyecciones paginadas: activos (20 por página), movimientos recientes (20) y productos eliminados (20, con autor del evento de borrado). La pantalla de alertas muestra lotes con fecha entre hoy y 30 días: 16–30 amarillo, 8–15 naranja, 3–7 rojo y 0–2 morado.

## Fase 2: transporte y reconciliación en desarrollo, recuperación NO implementada

Un móvil designado manualmente Central alojaría un servicio LAN; otros son Clientes. Nada de compartir el archivo SQLite por red. El contrato de sincronización propuesto envía eventos con UUID idempotente y cursor de servidor; el central asigna secuencia monotónica, confirma operaciones y devuelve deltas. Operaciones de cantidad por lote, no «última escritura gana» para contadores; tombstones para borrados. Si dos dispositivos restan simultáneamente la última unidad, el central debe rechazar o compensar el excedente y comunicar el conflicto. Subida al reconectar y descarga al abrir además de comprobación diaria flexible. TLS/pareado y autenticación de miembros deben diseñarse antes de exponer el servicio, incluso en Wi‑Fi doméstica. Requiere política explícita para disponibilidad, copias de seguridad y recuperación del móvil central.

Incrementos 0.4.0: esquema Room v2 con `sync_outbox` y migración 1→2; Room v3 con `sync_log`/`sync_rejections` y migración 2→3. Las ediciones locales manuales insertan evento y operación estructurada con el mismo UUID en una transacción. `CentralInventoryProcessor` valida cambios recibidos de un llamador autenticado, aplica cantidades secuencialmente y conserva recibos idempotentes, **aún sin transporte ni control de identidad de dispositivo**. El PIN y su hash se quedan en `members` local; las expiraciones automáticas permanecen locales hasta definir el evento autoritativo del central. La 0.3.0 sigue siendo completamente local y sus eventos antiguos no se reinterpretan como operaciones sincronizables.

Room v4 añade `authorized_devices` y migración 3→4; el registro de claves públicas se inicia vacío y permite revocar sin borrar la identidad histórica. La clave privada del móvil y la del certificado TLS del central se crean en AndroidKeyStore. El cliente debe fijar la huella recibida por QR y autenticarse con una firma sobre un reto fresco y de un solo uso emitido por el central; la aprobación del alta y la vinculación a un miembro son acciones presenciales en el central, no solicitudes automáticas de la red. Solo están implementadas y probadas estas piezas aisladas: faltan servidor, cliente y flujo de UI. Nunca usar el ID del actor ni el PIN como credencial LAN.

Room v5 añade `sync_conflicts` y migración 4→5. El transporte TLS del central verifica la clave aprobada tras el handshake, acepta operaciones y devuelve log secuenciado e instantánea canónica. El cliente corrige el stock tras subir su cola, conserva los eventos de intentos rechazados y los identifica como conflictos. Si se edita durante una sincronización, descarta esa respuesta y reintenta, sin sobrescribir datos nuevos. Se implementaron UI, servicio en primer plano y sincronización manual/best-effort, **pero no se han probado en tres móviles**; falta recuperación manual y validación de disponibilidad del central. Las descripciones anteriores corresponden a incrementos históricos, no a una garantía de fase completada.

## Referencias

- https://kotlinlang.org/docs/releases.html
- https://developer.android.com/topic/architecture/recommendations
- https://developer.android.com/topic/architecture/data-layer/offline-first
- https://developer.android.com/guide/navigation/navigation-3
- https://developer.android.com/jetpack/androidx/releases/room
- https://developer.android.com/develop/ui/compose/compiler
- https://developers.google.com/ml-kit/vision/barcode-scanning/android
- https://github.com/android/skills
- https://developer.android.com/tools/agents/android-cli
