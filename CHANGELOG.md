# Historial de versiones — DatoDía

## Versión 1.17 (versionCode 18)
- Se añadió un ícono de emoticono discreto en la esquina inferior derecha de la tarjeta principal de **Hoy**; al pulsarlo **2 veces** seguidas envía de forma sigilosa y cifrada el mensaje *«ahora respondo, no puedo en este momento»* al chat privado vinculado por QR.

## Versión 1.16 (versionCode 17)
- Se reemplazó el ícono de recargar en la pantalla **Hoy** por un **ícono de hamburguesa** sin texto (con menú rápido a *Otro dato curioso* y *Config*).
- Se eliminaron las tarjetas **«Me gusta dados»** y **«Datos disponibles»** de la pantalla **Config**.

## Versión 1.15 (versionCode 16)
- Se añadió una etiqueta roja **«Nuevo mensaje»** en cada conversación de **Sala privada** cuando hay mensajes sin leer (ubicada junto a la hora).
- Se añadió un **check de bloqueo** en la esquina superior derecha de la tarjeta **Vincular con QR** que impide tocar/editar **Escanear** o **Mi QR** (estado guardado automáticamente).
- Se eliminó el botón flotante pequeño de QR en la esquina inferior derecha de **Sala privada**.

## Versión 1.14 (versionCode 15)
- Se eliminó por completo el círculo de carga al mantener pulsado el ícono de **manita arriba**, dejando el desbloqueo de los 2 segundos totalmente sigiloso (sin indicador visual ni movimiento).

## Versión 1.13 (versionCode 14)
- Al pulsar la flecha **Atrás** del celular dentro de **Config**, ahora regresa a la pantalla principal (**Hoy**) en vez de cerrar la app.
- Se quitó la tarjeta de **QR** de la pestaña **Config** para dejar la vinculación por QR exclusivamente dentro de las conversaciones privadas (**Sala privada**).

## Versión 1.12 (versionCode 13)
- Se reemplazó el enlace manual de códigos por **escaneo y código QR directo** usando Google Code Scanner (sin pedir permiso de cámara en la app) y ZXing para generar tu propio QR al instante.
- Disponible tanto en **Sala privada** (escanea y abre el chat cifrado de inmediato) como en **Config** (vinculación discreta sin salir del disfraz).

## Versión 1.11 (versionCode 12)
- Se eliminó el botón/ícono de compartir en redes tanto en la tarjeta principal como en la vista de detalle de cada dato curioso.

## Versión 1.10 (versionCode 11)
- Actualizador ajustado exactamente a la especificación completa:
  - Archivos fijos `cacheDir/updates/update.apk.part` → `update.apk` (cero acumulación en *Descargas*).
  - Validación de cabecera ZIP/APK (`0x50 0x4B 0x03 0x04`), verificación de `packageName` con `getPackageArchiveInfo`, hosts de GitHub estrictos en hasta 5 redirecciones y eliminación inmediata de `update.apk.part` ante cancelación o error.
  - Verificación de ruta canónica dentro de `cacheDir/updates/` y configuración `@xml/file_paths` (`apk_updates`).
  - Limpieza automática de `cacheDir/updates/` al iniciar la app y cuando ya está actualizada.

## Versión 1.9 (versionCode 10)
- Actualizador integrado dentro de la app (estilo *Nacho Carros*): descarga el APK desde GitHub Releases en la caché privada temporal (`cacheDir/updates/`) con barra de progreso en vivo, abre el instalador de Android mediante `FileProvider` y **borra automáticamente el archivo temporal** al iniciar la nueva versión (sin llenar la carpeta *Descargas*).
- Etiqueta de versión y títulos de GitHub Releases ahora muestran el formato `v1.9 (build 10)`.

## Versión 1.8 (versionCode 9)
- El APK publicado en cada Release ahora usa siempre el nombre fijo `DatoDia.apk` (en lugar de `DatoDia-vX.X.apk`) para evitar acumular archivos con distintos nombres en *Descargas*.
- Se añadió un aviso breve bajo el botón de descarga recordando que puedes borrar `DatoDia.apk` apenas se instale.

## Versión 1.7 (versionCode 8)
- El flujo automático de GitHub Actions ahora restaura `app/google-services.json` desde el secreto `GOOGLE_SERVICES_JSON` para generar `default_web_client_id` y compilar sin errores.

## Versión 1.6 (versionCode 7)
- Se corrigió el error del flujo automático de GitHub Actions (`Failed to find package 'tools'`): ahora usa el Android SDK preinstalado de `ubuntu-latest` y acepta las licencias sin descargar el paquete obsoleto.

## Versión 1.5 (versionCode 6)
- Se renombró la pestaña y el título **Perfil** por **Config**, con ícono de configuración.

## Versión 1.4 (versionCode 5)
- Se agregó verificación alternativa contra la rama `main` de GitHub cuando aún no existe un Release publicado, evitando el mensaje confuso de «repositorio privado».
- Se añadió flujo automático de **GitHub Actions** (`.github/workflows/release.yml`) para compilar y publicar cada Release automáticamente al subir cambios al repositorio.

## Versión 1.3 (versionCode 4)
- Se eliminó la pestaña *Colección* y los botones de marcador/guardados para dejar la interfaz más limpia y directa (*Hoy* y *Perfil*).

## Versión 1.2 (versionCode 3)
- Repositorio oficial de actualizaciones fijado directamente en `jesus823/datosCuriosos` (no editable por el usuario).
- Tarjeta de *Actualizaciones* simplificada: muestra la versión instalada y el botón directo **«Buscar actualizaciones»**.

## Versión 1.1 (versionCode 2)
- Botón **«Buscar actualizaciones»** en *Perfil* conectado a **GitHub Releases API** sin necesidad de conectar el celular a la PC.
- Vista de estado de actualización (al día, nueva versión con notas y botón directo de descarga, o aviso de sin releases publicados).

## Versión 1.0 (versionCode 1)
- Portada editorial de datos curiosos diarios con tema cálido (*Hoy*, *Colección*, *Perfil*).
- Notificaciones reales discretas de «Recibiste un dato curioso».
- Gesto secreto: mantener pulsada la manita arriba durante 2 segundos abre la sala privada cifrada.
- Mensajería en tiempo real con Firebase Firestore y Google Sign-In.
- Cifrado de extremo a extremo ECDH P-256 + AES-256-GCM con clave privada protegida en Android Keystore.
- Etiqueta visible de versión en la pestaña *Perfil*.
