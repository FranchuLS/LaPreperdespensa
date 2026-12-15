# Cierre de 0.4.0 — recuperación y actualización sin pérdida de datos

Estado: **en preparación**, no versión final. El usuario ha probado de forma aproximada
la sincronización de la beta, pero ha confirmado que **la recuperación manual del central
debe entrar en 0.4.0**, no aplazarse a 0.4.1. En los móviles hay beta-11 y se deben
conservar inventario, historial, sesión y emparejamiento al actualizar.

Ya existe una primera regla aislada y probada (`RecoveryHistoryComparison`): compara
operaciones por UUID y payload, detecta huecos en la secuencia y enumera pendientes
sin aplicar automáticamente ninguno. **No está conectada a transporte, Room ni UI
de recuperación**; instalar esta rama aún no permite recuperar un central.

## Condiciones para publicar el candidato

1. **Actualización:** incrementar `versionCode`, usar la misma firma de prueba persistente
   de beta-11 (`1e36ddfa…`), instalar por encima de beta-11 sin desinstalar y verificar
   datos, PIN local e identidad TLS. No generar otra firma ni cambiar `applicationId`.
   Probar migración Room desde v5 y registrar el nuevo esquema exportado. No copiar
   keystores ni PIN entre móviles.
2. **Recuperación iniciada solo por una persona:** en un móvil nuevo y vacío, elegir
   explícitamente que será el central sustituto. La pantalla debe explicar que cambios
   exclusivos del S21 perdido podrían faltar; no elegir central ni cliente primario
   automáticamente. El emparejamiento de recuperación usa el QR/TLS del **nuevo**
   central, aprobación presencial y verificación de la identidad histórica que el
   usuario confirma en pantalla. El cliente conserva sus datos y PIN local; nunca
   se confía en un nombre o ID afirmado por la red como autorización.
3. **Datos de cada candidato:** obtener por canal autenticado el inventario completo,
   eventos históricos, operaciones aceptadas con su ID/payload y secuencia, cola
   pendiente y conflictos; conservar la autoría original. No transmitir `salt` ni
   `pinHash`. Permitir transporte paginado/acotado (las tramas actuales tienen límite
   de 512 KiB). Guardar candidatos y su estado de revisión de forma transaccional,
   recuperable tras matar el proceso, sin modificar el inventario canónico al recibirlos.
4. **Elección de origen:** con un solo cliente disponible, mostrar vista previa y pedir
   confirmación para usarlo **sin esperar a otros**. Con varios, elegir manualmente en
   el nuevo central cuál es el primario; no gana el primero que conecte. Importar su
   estado e historial en una transacción. Antes de confirmar, mostrar si su secuencia
   contiene huecos y advertir qué no se puede reconstruir. Conservar IDs de operación
   y actor; no inventar eventos para rellenar huecos.
5. **Contraste de los demás:** comparar por UUID **y contenido**, no por nombre ni solo
   por número de secuencia. Duplicados idénticos no se aplican dos veces; diferencias,
   huecos y pendientes se muestran en el central. Cuando no puede determinarse el
   estado correcto, el usuario confirma allí el stock físico por producto/lote; la
   resolución escribe un evento auditable con actor y operación en la misma transacción.
   No sobrescribir silenciosamente el primario ni dejar cantidades negativas.
6. **Revinculación:** después de confirmar la correspondencia de identidad histórica,
   vincular explícitamente cada cliente al certificado del nuevo central. Mantener el
   PIN y la base local del cliente; actualizar su cursor/época de sincronización sin
   reutilizar una secuencia incompatible del central perdido. Un cliente aún no revisado
   no debe reemplazar la copia primaria mediante una sincronización normal.

## Pruebas que bloquean la versión

- Migración desde beta-11/v5 sin borrar ningún producto, lote, evento, miembro,
  outbox, conflicto o dispositivo autorizado del central original.
- Recuperación desde un cliente solo, y después desde dos clientes en cualquier
  orden de conexión. Repetir importación, cortar la Wi-Fi en cada fase y matar la
  app: no duplicar ni perder operaciones.
- Dos restas offline de la última unidad, productos con el mismo código, mismo UUID
  con payload diferente, lote caducado, evento exclusivo del central ausente de
  todos los clientes y secuencia con huecos. Resolver discrepancias solo en el
  central, con historial y cantidades no negativas.
- Revincular sin copiar el PIN; confirmar identidad histórica presencialmente;
  rechazar certificado/dispositivo no aprobado. Cliente ausente durante recuperación
  se incorpora después y no sustituye el estado confirmado.
- Instalar APK candidato **encima de beta-11** en los móviles reales; comprobar firma
  con `apksigner`, ejecutar `:app:assembleDebug :app:testDebugUnitTest` y pruebas
  instrumentadas de migración/reglas. Ensayar S21 bloqueado, Wi-Fi recuperada,
  IP cambiada y cliente fuera de casa.

## Secuencia de entrega

Implementar primero almacenamiento/migración y pruebas de reconciliación; después
transporte paginado y aprobación, UI de elección/contraste/resolución y revinculación.
Publicar un APK **candidato 0.4.0** desde la rama, probar actualización y recuperación
física con el usuario. La PR #6 sigue en borrador y tiene conflicto con `develop`:
resolverlo y fusionar **solo después de que el usuario apruebe el APK**. No cambiar
`versionName` de beta a 0.4.0 hasta que funcione el flujo completo.
