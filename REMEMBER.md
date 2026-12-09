# Memoria del proyecto

Actualizado: 2026-12-09.

## Confirmado por el usuario
- Nombre: **La preperdespensa**; proyecto en esta carpeta.
- Fase 1 local, fase 2 móvil central + sincronización diaria. Central/Cliente se elegirán manualmente; transportar eventos con IDs para evitar duplicados.
- Login doméstico por miembro + PIN, sesión persistente hasta logout.
- Inventario diario o reserva de emergencia; lotes con fecha opcional, aviso inicial 7 días antes.
- Escáner de códigos y QR sin depender de Google Play Services: ML Kit integrado + CameraX.
- Splash con el GIF aportado por el usuario.
- Cinco acciones del menú, vuelta al inicio e historial de alta/resta/borrado con autor y hora.
- Reposición del mismo código: confirmar y crear lote nuevo en el producto existente.
- «Revisar BD»: tres vistas paginadas, inventario activo, movimientos y eliminados.
- GitHub público autorizado por el usuario, incluido el GIF: https://github.com/FranchuLS/LaPreperdespensa. Ramas `main` y `develop`; crear ramas de trabajo desde `develop`. Usar correo *noreply* de GitHub para los commits.
- Dirección visual aprobada: «Despensa cálida» (crema, verde bosque, terracota, tarjetas limpias).
- Antes de cualquier merge, entregar un APK para probar y esperar la confirmación del usuario. Las PR hacia `develop` o `main` generan un APK debug descargable en GitHub Actions.

## Estado real
- Fase 1 implementada en Android: Room local, UI Compose, PIN local, navegación, escáner, aviso periódico e historial.
- **No existe todavía** servidor, rol Central/Cliente configurable ni sincronización. No afirmar lo contrario.
- El primer miembro se crea localmente. Antes de fase 2 decidir cómo vincular/crear miembros en central y cómo migrar los existentes.
- `WorkManager` no garantiza una hora exacta para avisos diarios; notifica lotes vencidos y los que caducan en 7 días, si Android concede notificaciones.
- Fase 2: acordar alta de dispositivos, dirección de servidor, transporte seguro en LAN, copia de seguridad, reconciliación y pruebas de concurrencia.
- El usuario aprobó integrar el rediseño probado como versión 0.2.0 en `develop` y `main`. Próxima versión 0.2.1: nombre visible «La Preperdespensa» bajo el icono de la app y propuesta de reposición al escanear un código existente, con opción de +1 o entrada manual por caducidades distintas.

## Comandos
- Java 17+ (JBR de Android Studio), SDK Android instalado, Gradle wrapper.
- `gradlew.bat :app:assembleDebug :app:testDebugUnitTest`
