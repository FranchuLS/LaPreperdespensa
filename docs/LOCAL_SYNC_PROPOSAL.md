# Propuesta para 0.4.0 — sincronización doméstica

> Implementación incremental. La rama incluye servicio LAN, emparejamiento por QR y sincronización manual/best-effort; el usuario informa de pruebas físicas con mejor resultado. **0.4.0 no incluye recuperación guiada del central perdido**: quedó expresamente fuera del alcance al preparar el candidato. Criterios de cierre en `docs/RELEASE_0.4.0.md`.
> La 0.4.0 está integrada en `develop` y `main`, etiquetada `v0.4.0`. El descubrimiento de IP de 0.5.0 sigue pendiente de prueba física y aprobación antes de integrarlo.

## Confirmado

- Un móvil Android dedicado, fijo en casa, conectado al cargador y a la Wi‑Fi, será el dispositivo **Central** (sirve cualquier modelo). Habrá otros dos o tres móviles **Cliente**.
- Todavía no hay inventario real que fusionar: se iniciará un hogar nuevo y se probará primero con datos ficticios.
- Un perfil por móvil. Solo el central da de alta usuarios; cada móvil guarda su PIN local, que no se envía al central. Cada operación conserva un ID de actor estable para el historial. Si el móvil pasa a otra persona, se crea una identidad nueva sin reasignar la autoría previa.
- La app debe poder registrar altas, reposiciones y restas fuera de casa, incluso con datos móviles o sin red. Se sincronizarán al volver a estar disponible el central en la LAN.
- Los clientes se autorizan con un QR temporal mostrado por el central y una conexión cifrada. La Wi‑Fi o el SSID por sí solos **no** son una credencial.
- Si dos clientes restan sin conexión la última unidad de un lote, el central acepta una operación y rechaza la otra como conflicto visible; nunca admite cantidades negativas.
- Si dos clientes crean offline productos con el mismo código, el primero puede confirmarse y el segundo queda en conflicto para revisión: no se fusiona automáticamente.
- No habrá nube ni copias en línea. El usuario prefiere recuperar manualmente un central nuevo a partir de los datos conservados en los demás móviles, contrastándolos antes de aceptar un estado. El central mostrará cuándo se conectó cada cliente por última vez.
- No se enviará el inventario, el PIN ni identificadores del hogar a servicios de Internet.
- Todo el software, transporte y dependencias de esta fase deben poder usarse **sin pagos, suscripciones ni servicios de pago**. La sincronización seguirá siendo local; no dependerá de un servicio externo, aunque las herramientas de desarrollo y descarga de dependencias puedan necesitar Internet.

## Flujo recomendado

1. El usuario configura manualmente el modo Central en el móvil elegido y crea el hogar. El central mantiene la secuencia autoritativa de operaciones. Su servicio escucha solo en la red local; debe poder detenerse y mostrar si está disponible. Android 16 puede detenerlo: la app no promete disponibilidad continua.
2. Cada cliente recibe en el emparejamiento un identificador de dispositivo y el certificado/huella del central mediante un QR temporal. El central autoriza explícitamente el alta. El PIN del usuario permanece en su móvil.
3. Toda edición se registra en la base local y en una cola de salida **en la misma transacción**. El estado se muestra como pendiente hasta la confirmación del central. Una operación lleva ID único, versión de protocolo, actor, lote y datos necesarios para reproducirla; el texto de `events.snapshot` actual no basta para replicar.
4. Al abrir la app o recuperar la conexión doméstica, el cliente intenta localizar y autenticar al central. Envía operaciones pendientes por ID y después descarga las operaciones confirmadas desde un cursor. Si se corta la conexión, se repite sin duplicar operaciones. Habrá un botón «Sincronizar ahora», estado visible y último éxito.
5. El central valida y aplica las operaciones secuencialmente. Si una resta agotaría un lote, rechaza esa operación; el cliente conserva el intento como conflicto visible, corrige su vista local con el estado confirmado y permite resolverlo manualmente. Nunca se usa «la última escritura gana» para cantidades.
6. La caducidad automática no debe originar varias restas distintas para un mismo lote en cada dispositivo: el central genera el evento autoritativo una sola vez; los clientes pueden ocultar localmente un lote vencido mientras esperan su confirmación.
7. Cada cliente conserva también los eventos confirmados que recibió, más sus operaciones pendientes. Si el central se pierde, el usuario designa manualmente un nuevo central y compara los registros de todos los móviles disponibles antes de continuar. **No se puede recuperar un evento que solo estaba en el central y que nadie más recibió**; la app debe advertir de secuencias faltantes y conflictos, no afirmar que restauró una copia completa.

## Recuperación manual propuesta por el usuario

1. Instalar la app en otro móvil designado como central; empieza con inventario vacío. Dar de alta allí a los usuarios. Al volver a vincular cada cliente, preservar la identidad/autoría anterior y establecer el PIN únicamente en el propio cliente; no copiar ni solicitar PIN al central.
2. Si se presenta un solo cliente, pedir confirmación antes de usar sus datos como punto de partida, **sin esperar a los demás**. Si ya hay varios, elegir **en la pantalla del central** qué cliente será el origen primario. No elegirlo automáticamente por haber conectado primero.
3. Comparar después los historiales de los demás clientes: omitir operaciones idénticas ya presentes, revisar diferencias y solicitar **en el central** confirmación del stock físico del producto cuando no se pueda resolver un conflicto. No sobrescribir silenciosamente el primario con el último que llegue.
4. Mostrar la última conexión conocida de cada cliente para ayudar a valorar qué datos podrían faltar. Un hueco de secuencia o un evento exclusivo del central perdido no se puede reconstruir mediante comparación: indicarlo como incertidumbre, sin fabricar historial ni afirmar que todas las bases estaban iguales.

5. Antes de vincular de nuevo cada cliente, confirmar **desde el central** a qué identidad histórica corresponde para conservar la autoría sin copiar PIN ni fiarse solo del nombre.

La fecha de última conexión es información auxiliar, no prueba de que el cliente tenga una copia completa. Aún falta diseñar y probar el mecanismo seguro de esta confirmación y la reconciliación de secuencias faltantes; las decisiones de producto anteriores no constituyen una recuperación ya implementada.

No se comparte el archivo SQLite por red ni se escribe «a la vez» en dos bases como una transacción distribuida. La actualización es **eventual**: primero cambia el móvil que edita; el central confirma cuando es alcanzable y los demás móviles reciben el resultado en su siguiente sincronización.

## Android y comprobaciones en el central

- La app apunta actualmente a SDK 35 (`app/build.gradle.kts`). En Android 16, para este objetivo, el acceso a la LAN sigue concedido por `INTERNET`; no se solicita `ACCESS_LOCAL_NETWORK` ahora. Al subir a **target SDK 37** (Android 17), habrá que declarar y solicitar ese permiso de ejecución para acceso LAN directo, o evaluar el selector del sistema para conexiones concretas. Se debe manejar la denegación sin perder operaciones pendientes. Que el teléfono tenga Android 16 no equivale por sí solo a apuntar a SDK 36/37.
- Descubrimiento propuesto: NSD (DNS-SD) para anunciar y localizar el central, con dirección manual como alternativa si la red bloquea mDNS. Descubrir un servicio **no autoriza** a conectarlo: comprobar la identidad fijada durante el emparejamiento cifrado. Registrar y detener el descubrimiento conforme al ciclo de vida; no hacer barridos permanentes innecesarios.
- Para un servicio en primer plano, Android exige declarar un tipo apropiado y sus permisos; `connectedDevice` contempla interacciones de red, pero tiene requisitos adicionales que deben verificarse antes de elegirlo. No usar `dataSync` como excusa para mantener un servidor indefinidamente. Desde Android 12 existen restricciones para **iniciar** servicios en primer plano desde segundo plano; una notificación persistente y estar cargando no garantizan arranque automático ni disponibilidad continua.
- Prueba en el **móvil central físico**: iniciar el central desde la app abierta y comprobar la notificación/estado; cerrar la pantalla y dejarlo cargando durante horas; comprobar conexiones desde dos clientes después de bloquearlo, tras cambiar la Wi‑Fi, tras reiniciar y tras intervención del ahorro de batería del fabricante. Verificar qué ocurre si se detiene el servicio o se deniegan notificaciones, y que un cliente pueda seguir trabajando offline y vea sus operaciones pendientes. Documentar los ajustes necesarios en ese dispositivo sin prometer que el sistema nunca detendrá el servicio.

Fuentes oficiales: [permiso LAN](https://developer.android.com/privacy-and-security/local-network-permission), [NSD](https://developer.android.com/develop/connectivity/wifi/use-nsd), [inicio de servicios en primer plano](https://developer.android.com/develop/background-work/services/fgs/launch), [tipos y requisitos](https://developer.android.com/develop/background-work/services/fgs/service-types).

## Pendiente antes de implementar transporte

- Comprobar en el móvil central la política de ahorro de batería, los permisos LAN y si el servicio puede mantenerse activo con notificación persistente.
- Diseñar el alta de usuarios **solo desde el central** y el PIN local por cliente, incluida sustitución del propietario con un ID nuevo. La pantalla actual permite varios miembros locales; hay que adaptar esa interacción sin perder autoría.
- Definir y probar los pasos de recuperación manual descritos arriba, incluidos historiales faltantes, operaciones pendientes y conflictos; un cliente no debe autoproclamarse central. Sin respaldo independiente, las operaciones exclusivas del central pueden perderse definitivamente.
- Verificar en dos móviles reales el descubrimiento LAN (con entrada manual de dirección como respaldo), cifrado/emparejamiento, permisos Android y restricciones de servicio en segundo plano.

## Entrega incremental

1. Contrato de eventos versionado, esquema Room y migración probada sin borrar datos; outbox, cursor e idempotencia con pruebas de conflictos.
2. Servicio local del central y emparejamiento cifrado/autorizado. No exponerlo a Internet ni aceptar clientes solo por pertenecer a la Wi‑Fi.
3. Cliente con sincronización al abrir/reconectar y manual; estado pendiente/confirmado/conflicto, recuperación tras cortes de red y pruebas con dos o más dispositivos.
4. APK de prueba de 0.4.0 antes de cualquier merge, con instrucciones para probar fuera de casa y al regresar.

## Primer incremento en la rama (aún no apto para sincronizar)

- Splash de la 0.4.0: 5,1 segundos, un segundo más que la 0.3.0. Versión de desarrollo `0.4.0` (`versionCode` 5).
- 0.5.1 (20 de diciembre): el splash baja 0,5 s hasta **4,6 segundos** (`versionCode` 9), petición directa del usuario para integrar en `main`.
- Room v2 añade `sync_outbox`, sin borrar ni modificar las tablas de inventario, miembros o historial; `MIGRATION_1_2` conserva los datos de la 0.3.0. Los eventos antiguos permanecen como historial **local**: no se convierten ficticiamente en operaciones replicables a partir de una instantánea de texto.
- Alta, reposición, resta y eliminación crean un registro estructurado pendiente **con el mismo ID que el evento**, dentro de su transacción Room. Incluye IDs de producto/lote/actor, datos del producto, fecha del lote, cantidad y momento de eliminación cuando procede; nunca salt ni hash del PIN.
- La cola no se vacía, confirma, transmite ni aplica desde otro móvil. Las retiradas automáticas por caducidad siguen siendo locales y **no se ponen en la cola de los clientes**, para evitar retiradas repetidas hasta que exista un central capaz de originarlas una sola vez. No mostrar todavía estas operaciones como sincronizadas.
- Siguiente paso: identidad de dispositivo y permisos del central, recepción de operaciones y reconciliación de vistas locales antes de abrir un servicio LAN. Probar en dispositivos y entregar APK de 0.4.0 **solo cuando el flujo completo sea comprobable**.

## Segundo incremento: validación central sin red

- Room v3 incorpora `sync_log` (operaciones aceptadas con secuencia) y `sync_rejections` (rechazos estables por ID), con migración 2→3. Los reintentos del mismo ID y contenido devuelven el mismo resultado; el mismo ID con otro contenido no se aplica.
- `CentralInventoryProcessor` recibe una identidad de miembro **ya autenticada por el llamador**, comprueba la coincidencia del autor y valida la operación antes de cambiar stock. No hay un llamador de red ni autenticación de dispositivos implementados: no usar directamente el ID afirmado por un cliente como credencial.
- Restas concurrentes sobre la última unidad: una se acepta y la otra se rechaza; productos creados offline con el mismo código quedan en conflicto. La secuencia y el evento se insertan en la misma transacción que el cambio de stock. La fecha de caducidad y el lote prioritario se verifican en el central.
- El contrato v1 usa una representación JSON posicional y acotada; no incorpora `salt` ni `pinHash`. **No es una garantía de sincronización:** aún falta conectar las piezas de TLS y autorización al emparejamiento, la entrega a clientes, el estado visible, la recuperación y las pruebas reales entre móviles.

## Tercer incremento: piezas de seguridad sin servicio de red

- `PairingTicket` codifica un token aleatorio de 256 bits, huella SHA-256 del certificado, IPv4 privada, puerto y caducidad de cinco minutos. El central conserva un solo ticket activo en memoria; emitir otro o reiniciar invalida el anterior. El token solo se consume tras aprobación explícita en el central; **todavía no se muestra ni escanea un QR en la interfaz**.
- `DeviceCredentials` crea claves distintas y persistentes en AndroidKeyStore para la identidad del dispositivo y el TLS del central. Una prueba de handshake real en emulador valida la huella fijada y rechaza certificados distintos; las firmas de retos no exportan la clave privada. Se añadió `INTERNET` al manifiesto para el futuro tráfico LAN, pero ningún servicio lo usa todavía.
- Room v4 añade `authorized_devices` con clave pública aprobada, miembro vinculado, última conexión y revocación; migración 3→4 no acepta por defecto ningún dispositivo antiguo. `DeviceRegistry` solo autentica firmas de claves ya registradas y bloquea reasignación o reutilización tras revocar. La operación de alta se debe llamar **únicamente después de la aprobación local en pantalla**, y el reto de autenticación ha de generarse una sola vez por conexión TLS; no hay todavía ningún llamador en red ni en UI.
- Estas piezas **no autorizan por sí solas a ningún cliente ni sincronizan inventarios**. Faltan flujo visible Central/Cliente, asociación del miembro al emparejar, servidor protegido, cliente, reconciliación, recuperación y pruebas en los tres móviles.

## Cuarto incremento en desarrollo: transporte y vista local

- Pantallas para elegir el rol, iniciar/detener el central (servicio en primer plano), mostrar QR temporal, aprobar un dispositivo y vincularlo a un miembro creado en el central. El cliente escanea el QR, fija el certificado, recibe su identidad y crea su propio PIN local. Puerto LAN inicial 46124, configurable **con el central detenido** (1024–65535). El cliente ya vinculado puede actualizar IP y puerto manualmente sin cambiar la huella TLS.
- El canal TLS recibe solamente operaciones de dispositivos cuya clave pública fue aprobada y cuya firma responde a un reto nuevo de un solo uso. Límite de tramas de 512 KiB. Subida de operaciones idempotentes, descarga de secuencias y una instantánea del stock del central; no se envían PIN, salt ni hash. El cliente aplica recibos, historial y cantidades en una transacción Room; conserva intentos rechazados en `sync_conflicts` y muestra su estado en historial/inicio. Migración Room 4→5.
- El central registra sus ediciones locales y caducidades en la secuencia compartida; la cola anterior de operaciones del central se incorpora al arrancar. Intentos de sincronización al abrir, al recuperar conectividad de la app abierta y mediante WorkManager diario, además de botón manual. Android puede aplazar o detener el trabajo/servicio.
- **Limitaciones expresas de 0.4.0:** no se recupera un central perdido ni se descubre su nueva IP automáticamente; estas funciones quedan para trabajos posteriores. La app muestra el destino para corregirlo manualmente. Antes de integrar, el usuario probará el APK candidato y confirmará que conserva datos y sincroniza.

El APK candidato de esta rama se identifica como `0.4.0` y permite probar el flujo Central/Cliente **sin recuperación tras perder el central**. No hacer merge hasta que el usuario apruebe el APK. El cliente debe empezar sin datos locales previos; no se borran datos de la 0.3.0 para convertirlo en cliente. Al actualizar desde beta-11 con la misma firma se conservan los datos.

## Incidencias de la prueba física (13 diciembre)

- El usuario observa inventario diferente en central y cliente y no puede comprobar si se han visto. El APK beta anterior elegía la red predeterminada de Android: con Wi‑Fi sin Internet o datos móviles activos, el socket podía intentar salir por datos móviles en vez de la LAN.
- Corrección en la rama: buscar una red Wi‑Fi con IPv4 privada y **vincular el socket del cliente a esa red**, sin desactivar datos móviles ni enviar nada fuera de la LAN. El central hace la misma selección de red. Al recuperar Wi‑Fi mientras la app está abierta, el callback específico de Wi‑Fi reintenta; no depende del cambio de red predeterminada.
- El central muestra y notifica IP y puerto realmente abiertos, indica «Iniciando/Detenido/Escuchando» y última autenticación/actividad del cliente. El cliente muestra destino guardado, último éxito, botón «Comprobar conexión sin enviar datos», número de cambios intercambiados y error diferenciado para IP/puerto o TLS. **Esto no demuestra aún que la prueba física funcione**: esperar al usuario, sin fusionar bases automáticamente ni borrar eventos.
- Tras la beta-9, el usuario informa que la primera conexión funciona pero deja de funcionar tras desconexión, espera o cierre de la app. El central no debe detener el servicio si falta Wi‑Fi: mantiene la notificación, escucha cambios de red y reabre el mismo puerto en la nueva IPv4 privada cuando vuelve. Si Android fuerza el cierre de la aplicación o el usuario detiene el central, no se puede prometer reinicio automático; habrá que abrir la app e iniciarlo. La IP asignada por DHCP **puede cambiar**: reservarla en el router para el central es opcional; mientras tanto, la nueva IP visible en el central se introduce manualmente en los clientes existentes. No cambiar huella TLS, identidad, inventario ni PIN. Los clientes sincronizan al abrir la app y mediante trabajo periódico best-effort, no necesariamente en el instante de volver a la Wi‑Fi con la app cerrada.
- Los APK de distintas ejecuciones de Actions hasta beta-10 se firmaban con claves debug efímeras distintas: beta-9 (`511fd6…`) y beta-10 (`5f973d…`) tienen certificados diferentes. Android rechaza su actualización directa aun con el mismo `applicationId`. Desde la siguiente beta, el CI firma con una **única clave de prueba** guardada como secretos del repositorio, nunca en Git; si faltan secretos falla sin publicar un APK incompatible. La clave local de respaldo está fuera del repositorio en `~/.android/preper-test.keystore`; su contraseña DPAPI depende del usuario Windows actual. **La transición desde un APK previo no puede conservar los datos mediante actualización in situ porque no existe la clave privada de esas firmas**. No aconsejar desinstalar a quien tenga datos que quiera conservar; primero acordar una vía de exportación/recuperación segura. AndroidKeyStore también pierde las identidades de dispositivo al desinstalar. Esta firma es solo para builds de prueba; no publicarla como clave de producción.

## 0.5.0 — IP automática (integrada, aprobada el 19 de diciembre)

- El central anuncia un servicio DNS-SD/mDNS únicamente mientras escucha en la Wi-Fi, en el puerto actual. Al cambiar de IP cierra el anuncio anterior y publica el nuevo. La red local puede bloquear mDNS; la configuración manual sigue disponible.
- Si falla el destino guardado, el cliente busca durante un tiempo limitado en su **red Wi-Fi**. Los anuncios son pistas no fiables: filtra por huella y IPv4 privada, y **solo guarda IP/puerto tras handshake TLS con certificado fijado y autenticación de su clave para el mismo miembro**. No cambia PIN, certificado, cursor ni inventario. No hay barridos permanentes ni dependencia de nube.
- Validar en los tres móviles el cambio de IP del central con datos móviles activos, el central apagado, un anuncio falso/no autorizado y un router sin mDNS. La actualización debe instalarse encima de 0.4.0 con firma estable y sin borrar datos.

## 0.6.0 en desarrollo — estado del central en vivo

- La pantalla del central muestra **dos contadores**: «Dispositivos conectados ahora» (sesiones TLS con miembro autenticado, actualizadas al conectar/desconectar y a 0 al detener el central) y «Dispositivos autorizados» (claves no revocadas en `authorized_devices`). No cuentan solicitudes de emparejamiento pendientes, que se muestran aparte.
- La pantalla de sincronización se suscribe al servidor observable (`CentralRuntime.serverState`): cuando el central arranca, se reinicia tras un cambio de red o **llega una solicitud de permiso**, los flujos de candidato/actividad/conectados se vuelven a enganchar y la UI se actualiza **sin salir de la pantalla y volver a entrar**.
- `0.6.0` usa `versionCode` 10 y la misma firma estable. Integrada el 20 de diciembre (etiqueta `v0.6.0`), aprobada por el usuario; se eliminó además toda referencia al modelo concreto del central.

## 0.7.0 en desarrollo — recuperación del central, edición y reposición sin código

Decisiones del usuario (20 de diciembre): **0.7.0** reúne tres puntos (recuperación del central perdido, edición de producto y reposición sin código de barras) y **0.8.0** traducirá todo el proyecto al inglés.

### Edición de producto (en la rama)

- `InventoryRepository.update` cambia solo metadatos (nombre, descripción, categoría, reserva y código) dentro de una transacción Room que escribe un evento **`EDIT` con delta 0** y su operación de sincronización; el stock y los lotes no se tocan. Un código ya pertenecido por otro producto se rechaza en la misma transacción.
- El central acepta la acción `EDIT` en `CentralInventoryProcessor`: exige producto existente y no eliminado, `delta` 0, sin lote y sin `deletedAt`, y verifica el código duplicado contra el resto del catálogo.
- **Se relaja `matchingProduct`**: las operaciones de cantidad (`ADD_BATCH`, `SUBTRACT`, `DELETE`) solo exigen que el producto exista y no esté eliminado, de modo que sobreviven a ediciones de metadatos hechas después de crearlas offline. Las guardas de stock, lote prioritario, caducidad y suma cero de la eliminación se mantienen.
- UI: «Editar producto» en el panel de detalle de `ListScreen` (modo inventario y búsqueda) con diálogo de metadatos; etiqueta **EDICIÓN** en `HistoryScreen`.

### Reposición sin código de barras (en la rama)

- `AddScreen` añade el panel **REPOSICIÓN SIN CÓDIGO**: buscador de productos existentes por nombre/descripción/código que, al elegir uno, fija un `replenishTarget`. Guardar llama a `addBatch` sobre ese producto en lugar de crear uno duplicado; los campos de nombre/descripción quedan deshabilitados mientras haya objetivo y el botón pasa a «Guardar reposición».
- La identificación inequívoca se resuelve **reutilizando el producto existente**: no se inventan identificadores nuevos ni se crea un producto sin código.

### Recuperación del central (implementada en la rama)

La transferencia es **por archivo JSON** (decisión del usuario del 20 de diciembre; sustituye a la transferencia por Wi-Fi con QR y anula el flujo «nuevo central vacío que copia del primario»):

- **Exportar**: desde el central, sección «RECUPERACIÓN Y MIGRACIÓN», botón **«Exportar despensa a JSON»** (`JsonExportButton` → `InventoryRepository.exportBundle` → `JsonBackup.toJson`). El archivo lleva **inventario, movimientos (entradas y salidas) y miembros sin PIN, sin salt y sin claves de dispositivo**; cada móvil conserva su PIN local. Formato `preper-export` v1 (`data/JsonBackup.kt`), con límites de tamaño y de registros al parsear.
- **Importar**: botón **«Importar JSON…»** (`JsonImportButton`) disponible (a) como herramienta suelta en cualquier móvil con la app y (b) dentro del flujo de recuperación. Lee el archivo con `ActivityResultContracts.OpenDocument`, lo parsea y contrasta.
- **Contraste obligatorio**: `InventoryRepository.detectImportConflicts` compara producto a producto (metadatos y existencias) y detecta además códigos de barras ya ocupados en el móvil (`ConflictKind.SAME_ID` / `BARCODE`). Los movimientos se **unen siempre**: nada local se borra (`eventsOnlyLocal` informa de los que solo existían aquí).
- **Conflicto de producto → se pregunta al usuario**: por cada producto, diálogo con tres opciones: **conservar el de este móvil** (`LOCAL`), **tomar el del archivo** (`JSON`) o **unir sumando los lotes** (`MERGE`). Si se elige el archivo en un conflicto de código, el código se libera en el producto local y se audita con un evento `EDIT`. Sin resolución indicada se conserva lo local por defecto.
- **Pasar a ser central**: botón «Pasar a ser central» en `ClientSyncScreen` con confirmación; `SyncSettings.becomeCentral` cambia el rol a `central`, olvida la vinculación (IP, puerto, huella, identidad) y pone el cursor a 0, **conservando inventario, historial y PIN locales**. Después se importa el JSON del central perdido.
- **Re-vincular**: botón «Re-vincular este móvil» → `SyncSettings.relinkClient` (rol `client_pending`) y de nuevo el flujo de QR; al emparejar, `InventoryRepository.adoptPairedIdentity` limpia `sync_log`, `sync_rejections` y `sync_conflicts` (conservando `events`), reasigna la identidad que el central otorgue y mueve los cambios pendientes a ese actor.
- **La secuencia `sync_log` solo se importa si el móvil es central**: un cliente mantiene una base limpia y la vuelve a bajar tras re-vincularse.

- `0.7.0` usa `versionCode` 11 y la misma firma estable. **APK de Actions y confirmación del usuario antes de cada merge.**
