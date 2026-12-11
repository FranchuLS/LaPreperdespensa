# Propuesta para 0.4.0 — sincronización doméstica

> Diseño en preparación. **No hay servidor ni sincronización implementados** en esta rama.
> La rama incluye una copia de la 0.3.0 aún pendiente de aprobación; no debe integrarse antes de probar el APK completo.

## Confirmado

- Un Samsung Galaxy S21 con Android 16, fijo en casa, conectado al cargador y a la Wi‑Fi, será el dispositivo **Central**. Habrá otros dos o tres móviles **Cliente**.
- Todavía no hay inventario real que fusionar: se iniciará un hogar nuevo y se probará primero con datos ficticios.
- Un perfil por móvil. El PIN local no se envía al central; cada operación debe conservar un ID de actor estable para el historial.
- La app debe poder registrar altas, reposiciones y restas fuera de casa, incluso con datos móviles o sin red. Se sincronizarán al volver a estar disponible el central en la LAN.
- Los clientes se autorizan con un QR temporal mostrado por el central y una conexión cifrada. La Wi‑Fi o el SSID por sí solos **no** son una credencial.
- Si dos clientes restan sin conexión la última unidad de un lote, el central acepta una operación y rechaza la otra como conflicto visible; nunca admite cantidades negativas.
- Si dos clientes crean offline productos con el mismo código, el primero puede confirmarse y el segundo queda en conflicto para revisión: no se fusiona automáticamente.
- No habrá nube ni copias en línea. El usuario prefiere recuperar manualmente un central nuevo a partir de los datos conservados en los demás móviles, contrastándolos antes de aceptar un estado.
- No se enviará el inventario, el PIN ni identificadores del hogar a servicios de Internet.

## Flujo recomendado

1. El usuario configura manualmente el modo Central en el S21 y crea el hogar. El central mantiene la secuencia autoritativa de operaciones. Su servicio escucha solo en la red local; debe poder detenerse y mostrar si está disponible. Android 16 puede detenerlo: la app no promete disponibilidad continua.
2. Cada cliente recibe en el emparejamiento un identificador de dispositivo y el certificado/huella del central mediante un QR temporal. El central autoriza explícitamente el alta. El PIN del usuario permanece en su móvil.
3. Toda edición se registra en la base local y en una cola de salida **en la misma transacción**. El estado se muestra como pendiente hasta la confirmación del central. Una operación lleva ID único, versión de protocolo, actor, lote y datos necesarios para reproducirla; el texto de `events.snapshot` actual no basta para replicar.
4. Al abrir la app o recuperar la conexión doméstica, el cliente intenta localizar y autenticar al central. Envía operaciones pendientes por ID y después descarga las operaciones confirmadas desde un cursor. Si se corta la conexión, se repite sin duplicar operaciones. Habrá un botón «Sincronizar ahora», estado visible y último éxito.
5. El central valida y aplica las operaciones secuencialmente. Si una resta agotaría un lote, rechaza esa operación; el cliente conserva el intento como conflicto visible, corrige su vista local con el estado confirmado y permite resolverlo manualmente. Nunca se usa «la última escritura gana» para cantidades.
6. La caducidad automática no debe originar varias restas distintas para un mismo lote en cada dispositivo: el central genera el evento autoritativo una sola vez; los clientes pueden ocultar localmente un lote vencido mientras esperan su confirmación.
7. Cada cliente conserva también los eventos confirmados que recibió, más sus operaciones pendientes. Si el S21 se pierde, el usuario designa manualmente un nuevo central y compara los registros de todos los móviles disponibles antes de continuar. **No se puede recuperar un evento que solo estaba en el central y que nadie más recibió**; la app debe advertir de secuencias faltantes y conflictos, no afirmar que restauró una copia completa.

No se comparte el archivo SQLite por red ni se escribe «a la vez» en dos bases como una transacción distribuida. La actualización es **eventual**: primero cambia el móvil que edita; el central confirma cuando es alcanzable y los demás móviles reciben el resultado en su siguiente sincronización.

## Android y comprobaciones en el S21

- La app apunta actualmente a SDK 35 (`app/build.gradle.kts`). En Android 16, para este objetivo, el acceso a la LAN sigue concedido por `INTERNET`; no se solicita `ACCESS_LOCAL_NETWORK` ahora. Al subir a **target SDK 37** (Android 17), habrá que declarar y solicitar ese permiso de ejecución para acceso LAN directo, o evaluar el selector del sistema para conexiones concretas. Se debe manejar la denegación sin perder operaciones pendientes. Que el teléfono tenga Android 16 no equivale por sí solo a apuntar a SDK 36/37.
- Descubrimiento propuesto: NSD (DNS-SD) para anunciar y localizar el central, con dirección manual como alternativa si la red bloquea mDNS. Descubrir un servicio **no autoriza** a conectarlo: comprobar la identidad fijada durante el emparejamiento cifrado. Registrar y detener el descubrimiento conforme al ciclo de vida; no hacer barridos permanentes innecesarios.
- Para un servicio en primer plano, Android exige declarar un tipo apropiado y sus permisos; `connectedDevice` contempla interacciones de red, pero tiene requisitos adicionales que deben verificarse antes de elegirlo. No usar `dataSync` como excusa para mantener un servidor indefinidamente. Desde Android 12 existen restricciones para **iniciar** servicios en primer plano desde segundo plano; una notificación persistente y estar cargando no garantizan arranque automático ni disponibilidad continua.
- Prueba en el **S21 físico con Android 16**: iniciar el central desde la app abierta y comprobar la notificación/estado; cerrar la pantalla y dejarlo cargando durante horas; comprobar conexiones desde dos clientes después de bloquear el S21, tras cambiar la Wi‑Fi, tras reiniciar y tras intervención del ahorro de batería de Samsung. Verificar qué ocurre si se detiene el servicio o se deniegan notificaciones, y que un cliente pueda seguir trabajando offline y vea sus operaciones pendientes. Documentar los ajustes necesarios en ese dispositivo sin prometer que el sistema nunca detendrá el servicio.

Fuentes oficiales: [permiso LAN](https://developer.android.com/privacy-and-security/local-network-permission), [NSD](https://developer.android.com/develop/connectivity/wifi/use-nsd), [inicio de servicios en primer plano](https://developer.android.com/develop/background-work/services/fgs/launch), [tipos y requisitos](https://developer.android.com/develop/background-work/services/fgs/service-types).

## Pendiente antes de implementar transporte

- Comprobar en el S21 con Android 16 la política de ahorro de batería, los permisos LAN y si el servicio puede mantenerse activo con notificación persistente.
- Decidir cómo se crea y cambia el único perfil asignado a cada móvil sin perder la atribución de movimientos previos. La pantalla actual permite varios miembros locales; hay que adaptar esa interacción.
- Definir y probar la recuperación **manual a partir de los clientes**, incluidos registros faltantes, operaciones pendientes y conflictos; un cliente no debe autoproclamarse central. Sin respaldo independiente, las operaciones exclusivas del central pueden perderse definitivamente.
- Verificar en dos móviles reales el descubrimiento LAN (con entrada manual de dirección como respaldo), cifrado/emparejamiento, permisos Android y restricciones de servicio en segundo plano.

## Entrega incremental

1. Contrato de eventos versionado, esquema Room y migración probada sin borrar datos; outbox, cursor e idempotencia con pruebas de conflictos.
2. Servicio local del central y emparejamiento cifrado/autorizado. No exponerlo a Internet ni aceptar clientes solo por pertenecer a la Wi‑Fi.
3. Cliente con sincronización al abrir/reconectar y manual; estado pendiente/confirmado/conflicto, recuperación tras cortes de red y pruebas con dos o más dispositivos.
4. APK de prueba de 0.4.0 antes de cualquier merge, con instrucciones para probar fuera de casa y al regresar.
