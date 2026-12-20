# Hoja de ruta

## Fase 1 — dispositivo local

Funcionalidad de inventario, lotes (mismo código → confirmar nuevo lote), historial, PIN, escáner y aviso de caducidad. Verificar compilación, tests de repositorio/DAO, pruebas manuales en móvil con permiso y sin permiso de cámara/notificaciones, restauración de proceso y accesibilidad. Edición de producto y reposición sin código añadidas en 0.7.0 (reutiliza el producto existente; no crea productos sin código).

## Fase 2 — sincronización doméstica

Central confirmado: un móvil Android dedicado (cualquier modelo), fijo en casa con cargador y Wi‑Fi; dos o tres clientes y uso offline fuera de casa. Sin inventario real que fusionar, un perfil por móvil, emparejamiento QR cifrado y rechazo explícito de la segunda resta de la última unidad. Códigos duplicados offline quedan en conflicto. Sin nube ni respaldo independiente: en 0.7.0 la recuperación del central es **manual por archivo JSON** (el central exporta su despensa —inventario, movimientos y miembros sin PIN—; un cliente puede pasar a ser central conservando sus datos y ahí se importa el archivo, contrastando siempre los movimientos y preguntando por cada producto en conflicto: conservarlo local, tomarlo del archivo o unir los lotes). El plan detallado y los criterios pendientes están en `docs/LOCAL_SYNC_PROPOSAL.md`. Implementar API de eventos versionada con idempotencia, outbox local, migraciones y pruebas con dos móviles offline.

## Mejoras

Estado de sincronización y errores visibles; búsqueda FTS cuando el catálogo crezca; selección de lote para restar; intervalos de aviso configurables; exportación y restauración probadas.
