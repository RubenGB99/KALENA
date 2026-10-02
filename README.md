# Kalena — tu música de Jellyfin, a tu manera

Kalena es una app **Android nativa** (Kotlin + Jetpack Compose + Media3) para escuchar la música de tu
servidor **Jellyfin**. Jellyfin es el backend; Kalena pone la experiencia: portadas grandes, fondos
generados a partir de la carátula, letras sincronizadas, información real de calidad de audio,
cola, playlists, favoritos, Android Auto y cambio automático entre tu red de casa y los datos móviles.

> Es una app de uso personal: no tiene vídeo, películas, series ni descargas offline.

---

## 1. Requisitos

| Qué | Mínimo |
| --- | --- |
| Móvil o tablet | Android 8.0 (API 26) o superior |
| Servidor | Jellyfin **10.9** o superior (recomendado 10.11 o 12.x: letras palabra por palabra y ganancia de álbum) |
| Para compilar | Android Studio (versión 2024.2 «Ladybug» o posterior) **o** una cuenta de GitHub (compilación automática) |

---

## 2. Cómo abrir el proyecto

1. Instala [Android Studio](https://developer.android.com/studio).
2. `File → Open…` y elige la carpeta del proyecto (la que contiene `settings.gradle.kts`).
3. Espera a que termine «Gradle sync» (la primera vez descarga dependencias; tarda unos minutos).

---

## 3. Cómo compilar

**Desde Android Studio:** `Build → Build App Bundle(s) / APK(s) → Build APK(s)`.

**Desde la terminal** (en la carpeta del proyecto):

```bash
./gradlew assembleDebug        # APK de pruebas
./gradlew assembleRelease      # APK optimizado
./gradlew bundleRelease        # AAB (formato para Google Play)
./gradlew testDebugUnitTest    # tests automáticos
```

En Windows usa `gradlew.bat` en lugar de `./gradlew`.

**Con GitHub (sin instalar nada):** cada vez que se sube código al repositorio, GitHub Actions compila
automáticamente. Entra en la pestaña **Actions** del repositorio, abre la última ejecución y descarga
el archivo `sonora-build-N` (contiene el APK de depuración, el APK release y el AAB).
Si creas una etiqueta `v1.0.0`, además se publica una *Release* con los archivos.

---

## 4. Dónde está el APK / AAB

| Archivo | Ubicación |
| --- | --- |
| APK de pruebas | `app/build/outputs/apk/debug/Kalena-VERSIÓN-debug.apk` |
| APK para instalar | `app/build/outputs/apk/release/Kalena-VERSIÓN-release.apk` (en GitHub se publica como `Kalena-VERSIÓN.apk`) |
| AAB | `app/build/outputs/bundle/release/Kalena-VERSIÓN-release.aab` |

La versión *debug* se instala como una app separada («Kalena» con id `com.rubengb.sonora.debug`),
así puedes tener ambas a la vez.

---

## 5. Cómo instalar el APK

1. Copia el `.apk` al móvil (cable, Google Drive, Telegram…) o descárgalo directamente desde GitHub.
2. Ábrelo desde el gestor de archivos. Android pedirá permiso para «instalar apps desconocidas»
   desde esa app: concédelo.
3. Pulsa **Instalar**.

Con cable y depuración USB activada también puedes usar: `adb install -r Kalena-2.0.5.apk`

### Cómo actualizar

Instala el APK nuevo **encima** del anterior (mismo proceso). Tus ajustes, sesión y cola se
conservan. Para que Android acepte la actualización, **ambos APK deben estar firmados con la misma
clave** (ver [Firmar la app](#firmar-la-app)). Si no coinciden, Android dirá «La app no está
instalada»: desinstala la anterior e instala la nueva.

---

## 6. Cómo configurar Jellyfin

1. En Jellyfin, crea (o revisa) una biblioteca de tipo **Música**.
2. Usa tu usuario habitual; si es administrador podrás además subir portadas de playlists al servidor.
3. **Letras** (recomendado): coloca archivos `.lrc` junto a cada canción con el mismo nombre
   (`01 Canción.flac` + `01 Canción.lrc`) o instala el plugin **LrcLib** desde
   *Panel → Plugins → Catálogo*. Los `.lrc` «mejorados» (con `<mm:ss.xx>` por palabra) activan
   la letra palabra por palabra (Jellyfin 10.11+).
4. **Normalización de volumen**: Jellyfin lee las etiquetas ReplayGain de tus archivos o calcula el
   volumen (LUFS) con la tarea programada de análisis de audio. Kalena usa ese dato si lo activas.
5. Tras añadir música, lanza «Escanear biblioteca». Kalena recibe los cambios **en tiempo real**
   (no hace falta reiniciar la app).

---

## 7. Configurar la dirección de casa (LAN)

Es la dirección de tu servidor dentro de tu Wi-Fi, por ejemplo:

```
http://192.168.1.100:8096
```

Puedes verla en Jellyfin: *Panel → Redes* o en la app/web de Jellyfin. Si tu servidor es una
Raspberry Pi, suele ser su IP local con el puerto 8096.

## 8. Configurar la dirección exterior (WAN)

Es la dirección para cuando estás fuera de casa (datos móviles), por ejemplo:

```
https://midominio.example/jellyfin
```

Necesitas exponer Jellyfin a Internet (proxy inverso como Nginx/Caddy con HTTPS, Cloudflare Tunnel,
Tailscale…). **Usa HTTPS** para la dirección exterior: con HTTP tu token viajaría sin cifrar por
Internet (Kalena te avisa en Ajustes). La WAN es opcional: sin ella la app funciona solo en casa.

### Cómo elige Kalena la dirección

- **Automático** (por defecto): con Wi-Fi prueba primero la de casa y, si no responde, la exterior;
  con datos móviles usa la exterior. Cada dirección se verifica pidiendo el identificador del
  servidor, así que un Wi-Fi ajeno con la misma IP no engaña a la app.
- **Siempre casa** / **Siempre exterior**: solo aparecen si esa dirección está configurada.
- Si cambias de Wi-Fi a datos (o al revés) **mientras suena una canción**, la app detecta el cambio,
  elige la dirección correcta y continúa en el mismo punto. El búfer de hasta 2 minutos cubre el
  cambio en la mayoría de los casos.

---

## 9. Cómo usar la app

- **Inicio**: accesos rápidos a lo último que has escuchado, tus mezclas (del día, favoritas, por
  género, por década), estados de ánimo, «Vuelve a escuchar», «Hace tiempo que no suenan», «Aún por
  descubrir», añadidos, playlists… Todo sale de tu servidor (elige las secciones en Ajustes →
  Pantalla de inicio). Desliza hacia abajo para actualizar.
- **Modos de pantalla** (Ajustes → Apariencia): Móvil (vertical), Tablet (horizontal, mini-reproductor a la izquierda y navegación a la derecha) y Coche (horizontal: playlists, reproductor y perfil).
- **Barra inferior**: solo iconos; Perfil, con tu foto, siempre a la derecha; las otras tres posiciones se eligen en Ajustes →
  Barra de navegación (Inicio, Buscar, Biblioteca, Canciones, Álbumes, Artistas, Géneros, Playlists
  o Favoritos). La app se abre en la posición 1. Si Jellyfin deja de responder durante unos
  segundos, la barra muestra solo **Sin conexión** y **Perfil** (con lo guardado en el móvil) y vuelve
  sola a tus secciones cuando regresa la conexión.
- **Buscar dentro de una sección**: lupa en la cabecera (junto al botón de visualización); en
  Playlists, el **+** de la cabecera crea una playlist nueva.
- **Visualización**: en la biblioteca, el botón de cuadrícula elige cómo se ve cada sección (lista,
  lista compacta, solo texto, cuadrículas, tarjetas, apaisadas…), con columnas y espaciado propios.
- **Sin conexión**: en una canción, álbum o playlist → «Descargar para escuchar sin conexión».
  Lo descargado aparece en «Descargas» (icono ✓ de la cabecera de la Biblioteca) y lleva una marca ✓.
  Calidad de descarga, «solo Wi-Fi», caché automática y precarga en Ajustes → Caché y descargas.
- **Buscar**: canciones, álbumes, artistas, playlists y géneros agrupados.
- **Biblioteca**: pestañas Canciones / Álbumes / Artistas / Géneros / Playlists con búsqueda,
  ordenación y filtros (favoritos, género, año). En tablet, lista a la izquierda y detalle a la derecha.
- **Gestos en listas**: desliza una canción a la derecha → añadir a la cola; a la izquierda →
  favorito. Mantén pulsado → todas las opciones (también con TalkBack).
- **Mini-reproductor**: tócalo o deslízalo hacia arriba para abrir el reproductor; deslízalo de lado
  para cambiar de canción; mantenlo pulsado para ir al álbum/artista.
- **Reproductor**: toca la portada para ir al álbum; desliza la portada para cambiar de canción;
  desliza hacia abajo para cerrarlo. Botones de **letra** (comillas) y **cola**. El indicador bajo
  la barra (p. ej. `FLAC • 24-bit/96 kHz • Hi-Res`) abre el **panel de calidad**.
- **Perfil**: foto (se sube a Jellyfin si el servidor lo permite; si no, se guarda en el móvil),
  nombre visible, estado de conexión, estadísticas y cerrar sesión.

---

## 10. Solución de problemas

| Problema | Qué hacer |
| --- | --- |
| «No se puede contactar con tu servidor» | Comprueba que Jellyfin está encendido y que la dirección (con `http://` o `https://` y el puerto) es correcta. Desde el navegador del móvil abre `http://IP:8096`. |
| «Usuario o contraseña incorrectos» | Revisa mayúsculas. Prueba a iniciar sesión en la web de Jellyfin. |
| «Esa dirección pertenece a otro servidor» | La LAN y la WAN apuntan a servidores Jellyfin distintos. Corrige una de las dos. |
| Funciona en casa pero no fuera | Falta la dirección exterior o no es accesible desde Internet. Pruébala con los datos móviles en el navegador. |
| «Tu sesión ha caducado» | Se cerró la sesión desde el panel de Jellyfin o se cambió la contraseña: vuelve a escribirla. |
| No aparece la letra | Jellyfin no tiene letra para esa canción: añade `.lrc`, instala el plugin LrcLib o activa «Buscar letras en LRCLIB» en Ajustes. |
| «No se puede decodificar el formato original» | Tu móvil no soporta ese códec (p. ej. DSD, APE). Kalena lo reproduce transcodificado automáticamente. |
| No se ven los cambios hechos en Jellyfin | Perfil → «Reconectar». Si la sincronización en tiempo real no está disponible, desliza hacia abajo en Inicio. |
| La notificación no aparece (Android 13+) | Ajustes de Android → Apps → Kalena → Notificaciones → Permitir. |
| La actualización no se instala | Firma distinta: ver «Cómo actualizar». |

---

## Firmar la app

Para poder **actualizar** instalando encima, firma siempre con la misma clave:

```bash
keytool -genkeypair -v -keystore sonora.jks -keyalg RSA -keysize 4096 -validity 10000 -alias sonora
```

Guarda `sonora.jks` y sus contraseñas en un lugar seguro (si la pierdes no podrás actualizar, solo
reinstalar). Luego crea `keystore.properties` en la carpeta del proyecto (este archivo **no** se sube
a git):

```properties
storeFile=/ruta/a/sonora.jks
storePassword=********
keyAlias=sonora
keyPassword=********
```

Para GitHub Actions añade estos *secrets* al repositorio: `SONORA_KEYSTORE_BASE64`
(el `.jks` en base64: `base64 -w0 sonora.jks`), `SONORA_KEYSTORE_PASSWORD`, `SONORA_KEY_ALIAS`,
`SONORA_KEY_PASSWORD`.

Sin clave propia, las versiones se firman con `keystore/sonora-debug.keystore`, una clave **no
secreta** incluida en el repositorio para que cualquier compilación (tuya o de GitHub) pueda
actualizar la anterior. Es suficiente para uso personal con el repositorio privado; si algún día
publicas la app, cambia a una clave propia (tendrás que desinstalar una vez).

---

## Qué hace Kalena de verdad (y qué no)

Kalena sigue una regla: **nunca muestra como cierto algo que no puede verificar**.

| Función | Estado real |
| --- | --- |
| Calidad (códec, bits, kHz, bitrate) | Datos que Jellyfin obtiene del archivo con ffprobe. Lo desconocido se muestra como «No reportado». Hi-Res solo si es sin pérdida y ≥ 24 bits o > 48 kHz. |
| Dolby Atmos | Solo si Jellyfin detecta Atmos en el perfil del archivo (E-AC-3 JOC, TrueHD). Multicanal ≠ Atmos. Que suene como Atmos depende de tu dispositivo; el panel muestra la salida real. |
| Stream y salida | El panel separa: archivo (Jellyfin), stream (lo recibido por ExoPlayer), salida (AudioTrack de Android) y procesamiento activo. |
| Bit-perfect | Solo posible en **Android 14+ con DAC USB** que ofrezca el modo bit-perfect. Por Bluetooth nunca lo es. Se marca «verificado» solo si Android confirma el modo y el formato coincide. |
| Gapless | Nativo de ExoPlayer con calidad «Original» (FLAC, ALAC, WAV, Opus, MP3 con cabecera LAME, AAC con iTunSMPB). Con transcodificación no se garantiza. |
| Normalización | Usa `NormalizationGain` / `AlbumNormalizationGain` de Jellyfin. Solo atenúa (sin datos de pico no se amplifica). No modifica archivos. |
| Crossfade | Con un segundo reproductor temporal. No se aplica entre pistas seguidas del mismo álbum (opcional), ni con «repetir una». Saltar/pausar cancela el fundido. |
| Ecualizador | El del sistema Android (bandas y presets que reporta tu dispositivo). Si tu dispositivo no ofrece uno, se indica. |
| Letras | Normales, por línea y palabra por palabra **solo** si Jellyfin devuelve tiempos por palabra. LRCLIB opcional (desactivado por defecto). Se guardan en el móvil para leerlas sin conexión (Ajustes → Letras). Modo karaoke opcional: exacto con tiempos por palabra, aproximado con tiempos por línea. |
| Recomendaciones | «Mezcla instantánea» de Jellyfin (por géneros). No se inventan recomendaciones. «Tus más escuchadas» usa tu contador de reproducciones. |
| Singles y EPs | Jellyfin no guarda el tipo de lanzamiento: se deduce del título y del número de pistas. |
| Scrobbling | Jellyfin registra las reproducciones; los plugins de Jellyfin (Last.fm, ListenBrainz) pueden enviarlas. La app tiene un punto de extensión para añadir otros servicios. |
| Chromecast | No incluido (la arquitectura lo permite más adelante). No hay botones falsos. |
| Caché automática | Guarda lo que suena (calidad «Original») hasta el límite elegido; al llenarse borra lo más antiguo. **Nunca** borra descargas: están en un almacén aparte. Las transcodificaciones HLS en streaming no se guardan (cada sesión es distinta). |
| Precarga | Descarga la siguiente canción de la cola mientras suena la actual (solo calidad «Original»). Con datos móviles solo si lo permites. |
| Descargas | «Original» guarda el archivo tal cual. 320–96 kbps: la conversión la hace **Jellyfin** (MP3 de bitrate constante); el móvil no recodifica nada. |
| Sin conexión | Si Jellyfin deja de responder, no se saltan canciones: se reintenta y, si la siguiente está en el móvil, sigue sonando esa. Si fallan varias seguidas, se pausa en lugar de recorrer la cola. |

Más detalles técnicos en [`docs/TECNICO.md`](docs/TECNICO.md).
