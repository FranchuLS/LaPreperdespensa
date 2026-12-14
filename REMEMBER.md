# Memoria del proyecto

Actualizado: 2026-12-14.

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
- La sincronización LAN está en `feature/local-wifi-sync-0.4.0` como beta **sin validar en los móviles físicos**; `develop` y `main` mantienen la versión estable anterior.
- El primer miembro se crea localmente. Antes de fase 2 decidir cómo vincular/crear miembros en central y cómo migrar los existentes.
- `WorkManager` no garantiza una hora exacta para avisos diarios; comprueba lotes vencidos y notifica los que caducan en 30 días, si Android concede notificaciones. Al volver a la app también se retiran los lotes vencidos.
- Fase 2: acordar alta de dispositivos, dirección de servidor, transporte seguro en LAN, copia de seguridad, reconciliación y pruebas de concurrencia.
- Versión 0.2.0 integrada en `develop` y `main` y etiquetada `v0.2.0`. La 0.2.1 se trabaja en `fix/launcher-and-scan-replenishment`: nombre de lanzador «La Preperdespensa», icono explícito y propuesta de reposición al escanear un código existente.
- Para el +1 tras escaneo, el usuario eligió **seleccionar un lote existente** y conservar su fecha; la alternativa manual crea un lote nuevo con fecha propia. El nombre faltaba en la pantalla de inicio del móvil (el dock del launcher puede ocultar etiquetas).
- Versión 0.2.1 probada e integrada en `develop` y `main`, etiqueta `v0.2.1`. Versión 0.3.0 probada y aprobada por el usuario, integrada en `develop` y `main`, etiqueta `v0.3.0`. Alertas por lote a 30 días amarillo, 15 naranja, 7 rojo, 2 morado; si vence, retirar solo ese lote al día siguiente, mantener el producto con 0 si no quedan otros lotes. Mostrar solo dos meses de historial sin borrar eventos de la base; splash 2 segundos más.
- `feature/local-wifi-sync-0.4.0` se creó desde `develop` cuando la 0.3.0 aún estaba pendiente y recibió una copia idéntica por cherry-pick; ahora la 0.3.0 ya está integrada. Central confirmado: Samsung Galaxy S21 dedicado en casa con cargador/Wi‑Fi; 2–3 clientes que editan offline también fuera de casa. Aún sin datos reales, un perfil por móvil, QR temporal y canal cifrado para autorizar, PIN solo local, segunda resta de última unidad rechazada y conflicto visible. Ver `docs/LOCAL_SYNC_PROPOSAL.md`; transporte beta implementado pero sin validar físicamente.
- S21 con Android 16; códigos duplicados creados offline quedan en conflicto para revisión. El usuario rechaza nube y respaldo independiente: si el central falla, designará otro manualmente y comparará registros de los demás móviles. Advertir pérdida posible de cambios solo presentes en el central. No elegir central automáticamente.
- Recuperación deseada: app vacía en nuevo central; solo el central da de alta usuarios. Con un cliente, pedir confirmación y copiarlo ya como primario; con varios presentes, elegir primario desde el central y contrastar historiales de los siguientes sin sobrescribirlo. Solo en el central se confirma el stock físico ante conflictos. Antes de revincular, el central confirma la correspondencia con cada identidad histórica, sin copiar el PIN local. Mostrar última conexión de cada cliente. Al heredar un móvil, crear identidad nueva y conservar autores anteriores. Diseño y pruebas de recuperación aún pendientes.
- Requisito explícito: **todo gratuito**; no introducir servicios, suscripciones ni componentes de pago. La sincronización debe funcionar en la LAN sin nube ni servicio externo.
- Primer incremento en 0.4.0: splash 5,1 s (+1 s respecto de 0.3.0), versión 0.4.0 en rama de desarrollo, Room v2 con migración 1→2 y `sync_outbox` transaccional para ediciones manuales. Esto **NO es sincronización**; sin transporte, roles, emparejamiento ni confirmaciones, y la caducidad automática continúa local. No entregar como 0.4.0 final hasta validar flujo de dos móviles.
- Segundo incremento en 0.4.0: Room v3 y migración 2→3 con `sync_log` (secuencia aceptada) y `sync_rejections` (rechazos estables); `CentralInventoryProcessor` valida idempotencia, actor, stock y códigos en transacción. 19 tests instrumentados y tests unitarios pasaron en emulador. En ese incremento no había servicio LAN, credenciales ni QR; el procesador no se debe exponer sin autenticación fuerte. Pruebas con S21 y clientes físicos pendientes.
- Tercer incremento en rama (sin integrar aún): ticket QR temporal y caducidad, certificados TLS fijados por huella y clave de identidad en AndroidKeyStore, Room v4 con registro/revocación de claves aprobadas. Pasan compilación, tests unitarios y 26 pruebas instrumentadas (incluido handshake TLS real y migraciones) en emulador API 37. **No existe todavía UI de emparejamiento, servicio LAN ni reconciliación cliente**. No entregar como APK de sincronización funcional.
- Cuarto incremento EN CURSO y sin validar físicamente: LAN TLS autenticada, servicio del central, QR visible/escaneable, cliente, snapshot canónico y conflictos persistidos en Room v5. Compila como `0.4.0-beta`, para probar con datos ficticios. **La recuperación manual del central y el flujo de tres móviles aún no están validados**; no afirmar que la 0.4.0 completa ni integrar antes de la aprobación.
- El usuario detecta en sus móviles que central/cliente no se actualizan ni sabe si conectan. Pide puerto configurable y visible. La beta previa usaba la red predeterminada de Android (posible móvil aun con Wi‑Fi); la corrección en curso selecciona y vincula sockets a la Wi‑Fi, muestra estado/actividad y permite cambiar puerto del central detenido e IP/puerto en clientes ya pareados. Mantener todos los datos y esperar confirmación física, no merge.
- En beta-9 la primera conexión funciona, pero tras perder Wi‑Fi/esperar/cerrar la app deja de funcionar. Corregir el servicio del central para esperar reconexión de Wi‑Fi y volver a enlazar mismo puerto al cambiar la IP; la IP DHCP puede variar, clientes actualizan destino manualmente o usuario reserva dirección en router. No confundir cierre de Activity con cierre forzoso por Android/usuario; este último no garantiza reinicio. Esperar prueba física antes de merge.
- El usuario informa que cada APK de Actions exige desinstalar por «conflicto con un paquete». Confirmado con `apksigner`: beta-9 y beta-10 tienen firmas debug diferentes. CI pasará a firmar con una clave fija de prueba guardada en GitHub Secrets y respaldada fuera del repo. **Una actualización desde las betas anteriores no es posible sin su clave privada**; no pedir desinstalación si hay datos valiosos: desinstalar también elimina identidad TLS/AndroidKeyStore y emparejamiento. Acordar cómo preservar datos antes de esa única transición; futuras betas con la firma fija deberían actualizarse sin desinstalar.

## Comandos
- Java 17+ (JBR de Android Studio), SDK Android instalado, Gradle wrapper.
- `gradlew.bat :app:assembleDebug :app:testDebugUnitTest`
