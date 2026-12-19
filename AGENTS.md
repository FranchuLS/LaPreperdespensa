# La preperdespensa — guía para agentes

Lee `REMEMBER.md` al comenzar; consulta `docs/ARCHITECTURE.md` antes de cambiar datos, login o sincronización.
Proyecto Android nativo de una actividad, Kotlin/Compose, Gradle Kotlin DSL.

## Reglas de trabajo
- Flujo Git: `main` para base estable, `develop` para integración; crea siempre ramas `feature/*` o `fix/*` desde `develop`. No desarrolles directamente en `main`.
- Antes de proponer o realizar un merge, entrega al usuario un APK de prueba de la rama y espera su confirmación. Las PR publican un APK debug como artefacto en GitHub Actions.
- Pregunta al usuario cuando haya decisiones de producto ambiguas; no inventes política de conflictos, credenciales ni rol central.
- No afirmes que hay sincronización: esta entrega es local. No envíes inventario/PIN a servicios externos.
- Mantén las pantallas en `ui/screens`, componentes reutilizables en `ui/components`, operaciones y transacciones en `data`, tareas diferidas en `alarm`.
- Ninguna pantalla escribe en Room directamente. Cada alta, resta o eliminación debe escribir un evento en la misma transacción.
- No borres físicamente productos ni historial; conserva la instantánea del evento y el identificador de actor.
- Sin migraciones destructivas. Exporta y conserva los esquemas Room en `app/schemas/`; escribe y prueba migraciones al cambiar el esquema.
- Al restar usa primero el lote con caducidad más próxima; nunca dejes cantidades negativas.
- Usa `collectAsStateWithLifecycle`, funciones suspendidas fuera del hilo UI y pruebas de reglas de datos antes de entregar.
- Mantén Gradle wrapper, dependencias fijadas y documentación coherentes. No generes APK locales por defecto; usa GitHub Actions. Ejecuta `gradlew.bat :app:assembleDebug :app:testDebugUnitTest` solo si están configuradas las credenciales de la firma estable; sin ellas, el build debe fallar y no usar otra firma.

## Referencias oficiales
- https://github.com/android/skills (habilidades oficiales Android para agentes)
- https://developer.android.com/topic/architecture/recommendations
- https://developer.android.com/topic/architecture/data-layer/offline-first
- https://developer.android.com/training/data-storage/room
- https://developer.android.com/develop/background-work/background-tasks/persistent
