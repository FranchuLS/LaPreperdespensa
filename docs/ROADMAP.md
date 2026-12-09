# Hoja de ruta

## Fase 1 — dispositivo local

Funcionalidad de inventario, lotes (mismo código → confirmar nuevo lote), historial, PIN, escáner y aviso de caducidad. Verificar compilación, tests de repositorio/DAO, pruebas manuales en móvil con permiso y sin permiso de cámara/notificaciones, restauración de proceso y accesibilidad. Añadir edición de producto y reposición sin código tras definir identificación inequívoca.

## Fase 2 — sincronización doméstica

Antes de programar: confirmar modelo del móvil viejo y versión Android; si estará cargando y con Wi‑Fi permanente; elección Central/Cliente, IP fija o descubrimiento, PIN de cada miembro y alta autorizada, seguridad/pareado, política de conflictos, respaldos. Implementar API de eventos versionada con idempotencia, importación inicial, outbox local, cambios de esquema con migraciones y pruebas con dos móviles offline.

## Mejoras

Estado de sincronización y errores visibles; búsqueda FTS cuando el catálogo crezca; selección de lote para restar; intervalos de aviso configurables; exportación y restauración probadas.
