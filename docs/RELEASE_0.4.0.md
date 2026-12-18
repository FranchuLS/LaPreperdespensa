# Candidato 0.4.0 — sincronización LAN

Alcance confirmado por el usuario: publicar el flujo Central/Cliente ya probado en
sus móviles, con instalación por encima de beta-11 sin desinstalar. **No incluir
recuperación del central/cliente perdido en esta versión**: queda para un trabajo
posterior (posible 0.4.1). Tampoco hay localización automática cuando cambia la IP:
el central muestra su IP y los clientes pueden modificar el destino manualmente.

## Contenido

- Central Wi-Fi con TLS, puerto configurable, QR temporal, aprobación presencial y
  última actividad visible; cliente con clave autorizada, PIN únicamente local,
  sincronización manual/al abrir/periódica best-effort, cola offline y conflictos.
- Si cambia la IP Wi-Fi del central, vuelve a escuchar en el puerto elegido.
  Los clientes deben actualizar la IP o reservarla en el router.
- Android puede detener el servicio; no se garantiza conexión permanente ni
  sincronización inmediata con la app cerrada.
- **Sin recuperación guiada:** si se pierde o desinstala el central pueden
  perderse datos exclusivos de él. No presentar esto como una copia de seguridad.
  El diseño acordado para recuperación permanece en `docs/LOCAL_SYNC_PROPOSAL.md`.

## Antes de integrar

1. Construir en GitHub Actions el APK candidato, con `versionCode` superior al 6
   de beta-11, **el mismo `applicationId` y la misma firma estable**. El workflow
   verifica su certificado; no cambiar el esquema Room v5 ni borrar datos.
2. Entregar el enlace de Actions. Instalar encima de beta-11 en central y clientes,
   sin desinstalar: comprobar que se conservan inventario, historial, PIN local,
   emparejamiento y operaciones pendientes.
3. El usuario aprobó el APK candidato de Actions [run 49637455089](https://github.com/FranchuLS/LaPreperdespensa/actions/runs/49637455089)
   y autorizó su integración en `main` el 18 de diciembre.
4. Resolver la diferencia histórica entre la PR #6 y `develop`, repetir las
   pruebas, integrar primero en `develop` y después en `main`. Mantener la
   limitación explícita de recuperación/IP manual.
