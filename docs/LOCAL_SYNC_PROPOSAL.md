# Propuesta para 0.4.0 — sincronización doméstica

> Diseño en preparación. **No hay servidor ni sincronización implementados** en esta rama.
> La rama incluye una copia de la 0.3.0 aún pendiente de aprobación; no debe integrarse antes de probar el APK completo.

## Confirmado

- Un Samsung Galaxy S21, fijo en casa, conectado al cargador y a la Wi‑Fi, será el dispositivo **Central**. Habrá otros dos o tres móviles **Cliente**.
- Todavía no hay inventario real que fusionar: se iniciará un hogar nuevo y se probará primero con datos ficticios.
- Un perfil por móvil. El PIN local no se envía al central; cada operación debe conservar un ID de actor estable para el historial.
- La app debe poder registrar altas, reposiciones y restas fuera de casa, incluso con datos móviles o sin red. Se sincronizarán al volver a estar disponible el central en la LAN.
- Los clientes se autorizan con un QR temporal mostrado por el central y una conexión cifrada. La Wi‑Fi o el SSID por sí solos **no** son una credencial.
- Si dos clientes restan sin conexión la última unidad de un lote, el central acepta una operación y rechaza la otra como conflicto visible; nunca admite cantidades negativas.
- No se enviará el inventario, el PIN ni identificadores del hogar a servicios de Internet.

## Flujo recomendado

1. El usuario configura manualmente el modo Central en el S21 y crea el hogar. El central mantiene la secuencia autoritativa de operaciones; hará falta definir y probar una copia de seguridad exportable antes de depender de él. Su servicio escucha solo en la red local; debe poder detenerse y mostrar si está disponible. Android puede detenerlo: la app no promete disponibilidad continua.
2. Cada cliente recibe en el emparejamiento un identificador de dispositivo y el certificado/huella del central mediante un QR temporal. El central autoriza explícitamente el alta. El PIN del usuario permanece en su móvil.
3. Toda edición se registra en la base local y en una cola de salida **en la misma transacción**. El estado se muestra como pendiente hasta la confirmación del central. Una operación lleva ID único, versión de protocolo, actor, lote y datos necesarios para reproducirla; el texto de `events.snapshot` actual no basta para replicar.
4. Al abrir la app o recuperar la conexión doméstica, el cliente intenta localizar y autenticar al central. Envía operaciones pendientes por ID y después descarga las operaciones confirmadas desde un cursor. Si se corta la conexión, se repite sin duplicar operaciones. Habrá un botón «Sincronizar ahora», estado visible y último éxito.
5. El central valida y aplica las operaciones secuencialmente. Si una resta agotaría un lote, rechaza esa operación; el cliente conserva el intento como conflicto visible, corrige su vista local con el estado confirmado y permite resolverlo manualmente. Nunca se usa «la última escritura gana» para cantidades.
6. La caducidad automática no debe originar varias restas distintas para un mismo lote en cada dispositivo: el central genera el evento autoritativo una sola vez; los clientes pueden ocultar localmente un lote vencido mientras esperan su confirmación.

No se comparte el archivo SQLite por red ni se escribe «a la vez» en dos bases como una transacción distribuida. La actualización es **eventual**: primero cambia el móvil que edita; el central confirma cuando es alcanzable y los demás móviles reciben el resultado en su siguiente sincronización.

## Pendiente antes de implementar transporte

- Confirmar versión exacta de Android del S21, política de ahorro de batería y si el servicio puede mantenerse activo con notificación persistente.
- Definir el comportamiento si dos clientes crean offline productos con el mismo código; no fusionarlos automáticamente sin una regla acordada.
- Decidir cómo se crea y cambia el único perfil asignado a cada móvil sin perder la atribución de movimientos previos. La pantalla actual permite varios miembros locales; hay que adaptar esa interacción.
- Definir exportación/copia de seguridad y recuperación si el S21 se pierde o se reemplaza; un cliente no debe autoproclamarse central.
- Verificar en dos móviles reales el descubrimiento LAN (con entrada manual de dirección como respaldo), cifrado/emparejamiento, permisos Android y restricciones de servicio en segundo plano.

## Entrega incremental

1. Contrato de eventos versionado, esquema Room y migración probada sin borrar datos; outbox, cursor e idempotencia con pruebas de conflictos.
2. Servicio local del central y emparejamiento cifrado/autorizado. No exponerlo a Internet ni aceptar clientes solo por pertenecer a la Wi‑Fi.
3. Cliente con sincronización al abrir/reconectar y manual; estado pendiente/confirmado/conflicto, recuperación tras cortes de red y pruebas con dos o más dispositivos.
4. APK de prueba de 0.4.0 antes de cualquier merge, con instrucciones para probar fuera de casa y al regresar.
