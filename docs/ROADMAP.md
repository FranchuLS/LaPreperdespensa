# Hoja de ruta

## Fase 1 — dispositivo local

Funcionalidad de inventario, lotes (mismo código → confirmar nuevo lote), historial, PIN, escáner y aviso de caducidad. Verificar compilación, tests de repositorio/DAO, pruebas manuales en móvil con permiso y sin permiso de cámara/notificaciones, restauración de proceso y accesibilidad. Edición de producto y reposición sin código añadidas en 0.7.0 (reutiliza el producto existente; no crea productos sin código).

## Fase 2 — sincronización doméstica

Central confirmado: un móvil Android dedicado (cualquier modelo), fijo en casa con cargador y Wi‑Fi; dos o tres clientes y uso offline fuera de casa. Sin inventario real que fusionar, un perfil por móvil, emparejamiento QR cifrado y rechazo explícito de la segunda resta de la última unidad. Códigos duplicados offline quedan en conflicto. Sin nube ni respaldo independiente: la recuperación del central se hará manualmente comparando registros de clientes y puede perder cambios que nunca recibieron. El plan detallado y los criterios pendientes están en `docs/LOCAL_SYNC_PROPOSAL.md`. Implementar API de eventos versionada con idempotencia, outbox local, migraciones y pruebas con dos móviles offline.

## Mejoras

Estado de sincronización y errores visibles; búsqueda FTS cuando el catálogo crezca; selección de lote para restar; intervalos de aviso configurables; exportación y restauración probadas.
