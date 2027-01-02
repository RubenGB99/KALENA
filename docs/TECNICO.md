# Kalena — documentación técnica

> La app se llamó «Sonora» hasta la 1.4.0. Desde la 1.5.0 la marca es **Kalena**. Desde la 2.2.0 el
> código vive en el paquete `com.rubengb.kalena` (namespace, `KalenaApp`, `MainActivity`,
> `KalenaDownloadService`, `Theme.Kalena`). Se mantienen a propósito el **`applicationId`
> `com.rubengb.sonora`** (cambiarlo haría que Android tratase Kalena como otra app: no se
> actualizaría la instalada y se perderían sesión, ajustes y descargas), el alias del Keystore, los
> nombres de los almacenes de datos y las claves internas de intents/extras.

## Arquitectura

```
app/src/main/java/com/rubengb/kalena/
├── KalenaApp.kt / MainActivity.kt
├── di/AppContainer.kt          ← inyección de dependencias manual (un grafo por proceso)
├── core/                       ← errores comprensibles (AppError), utilidades de tiempo
├── domain/
│   ├── model/                  ← Song, Album, Artist, Playlist, Lyrics, FileAudioInfo…
│   └── mapper/                 ← DTO de Jellyfin → modelos de dominio
├── data/
│   ├── jellyfin/               ← API REST (Retrofit + kotlinx.serialization), DTOs, URLs, cabecera de auth
│   ├── network/                ← host virtual, interceptores, monitor de red, EndpointManager (LAN/WAN)
│   ├── session/                ← login, token cifrado con Android Keystore (AES-GCM)
│   ├── settings/               ← ajustes (DataStore)
│   ├── cache/                  ← caché JSON en disco (stale-while-revalidate)
│   ├── repository/             ← biblioteca, playlists, letras, usuario, favoritos, paginación
│   └── sync/                   ← WebSocket de Jellyfin (LibraryChanged, UserDataChanged)
├── player/
│   ├── PlaybackService.kt      ← MediaLibraryService: ExoPlayer + MediaSession + Android Auto
│   ├── PlayerConnection.kt     ← MediaController para la UI (StateFlow)
│   ├── StreamResolver.kt       ← original vs transcodificado (HLS)
│   ├── BrowseTree.kt           ← árbol de navegación de Android Auto
│   ├── ArtworkProvider.kt      ← portadas como content:// (notificación, Auto)
│   ├── QueuePersistence.kt, PlaybackReporter.kt
│   ├── audio/                  ← crossfade, normalización, EQ, diagnóstico de salida y bit-perfect
│   └── scrobble/               ← punto de extensión para scrobbling
└── ui/                         ← Compose: theme, components, navigation y una carpeta por pantalla
```

Patrón: pantallas Compose + ViewModel + `StateFlow`; repositorios como única fuente de datos;
la UI nunca toca ExoPlayer (usa `MediaController`), así app, notificación, Bluetooth y Android Auto
controlan el mismo reproductor.

## API de Jellyfin utilizada (verificada contra el código de Jellyfin 12.1)

| Uso | Endpoint |
| --- | --- |
| Descubrir/verificar servidor | `GET /System/Info/Public` (Id del servidor) |
| Login | `POST /Users/AuthenticateByName` `{Username, Pw}` → `AccessToken` |
| Auth en cada petición | `Authorization: MediaBrowser Client=…, Device=…, DeviceId=…, Version=…, Token=…` |
| Usuario | `GET /Users/Me`, `POST /UserImage` (foto) |
| Biblioteca | `GET /Items` (`includeItemTypes`, `sortBy`, `filters`, `genreIds`, `years`, `searchTerm`, paginación) |
| Artistas / géneros | `GET /Artists/AlbumArtists`, `GET /Artists`, `GET /MusicGenres` |
| Relacionados | `GET /Items/{id}/Similar`, `GET /Items/{id}/InstantMix` |
| Favoritos | `POST/DELETE /UserFavoriteItems/{id}` |
| Playlists | `POST /Playlists`, `GET/POST/DELETE /Playlists/{id}/Items`, `POST /Playlists/{id}/Items/{entryId}/Move/{index}`, `POST /Playlists/{id}` |
| Portadas | `GET /Items/{id}/Images/Primary?tag=…`; subida `POST /Items/{id}/Images/Primary` (admin) |
| Streaming original | `GET /Audio/{id}/stream?static=true` |
| Transcodificación | `GET /Audio/{id}/master.m3u8` (HLS, AAC) |
| Letras | `GET /Audio/{id}/Lyrics` → `Lyrics[].Start` (ticks) y `Cues[]` por palabra (10.11+) |
| Reproducción | `POST /Sessions/Playing`, `/Sessions/Playing/Progress`, `/Sessions/Playing/Stopped` |
| Tiempo real | WebSocket `/socket` (`ForceKeepAlive` ↔ `KeepAlive`, `LibraryChanged`, `UserDataChanged`) |

Metadata técnica: `MediaSources[].MediaStreams[Type=Audio]` → `Codec`, `Profile`, `BitRate`,
`BitDepth`, `SampleRate`, `Channels`, `ChannelLayout`, `AudioSpatialFormat` (Jellyfin lo deriva del
perfil de ffprobe: «Dolby Atmos» / «DTS:X»). Normalización: `NormalizationGain` (pista, de
REPLAYGAIN_TRACK_GAIN o `-18 − LUFS`) y `AlbumNormalizationGain` (álbum, Jellyfin 12).

## Red: LAN/WAN sin reiniciar nada

Todas las URLs de la app (API, audio, imágenes, WebSocket) usan el host virtual
`sonora-server.invalid`. `EndpointInterceptor` lo sustituye por el endpoint activo (incluido un
prefijo de ruta como `/jellyfin`). `EndpointManager`:

1. Escucha la red por defecto (`ConnectivityManager.registerDefaultNetworkCallback`).
2. Ordena candidatos según red y modo (`EndpointPolicy`).
3. Verifica cada candidato con `/System/Info/Public` **y compara el Id del servidor**.
4. Si una petición falla por conectividad, re-resuelve una sola vez por generación y el
   interceptor reintenta la petición idempotente en el nuevo endpoint.
5. Estando en WAN con Wi-Fi, comprueba cada 60 s si la LAN vuelve.

El reproductor usa un búfer de hasta 120 s / 48 MB y una política de reintentos de ~40 s; si aun así
falla por red, el servicio espera a que haya endpoint y hace `prepare()` en la misma posición.

## Tests

`./gradlew testDebugUnitTest`

- `EndpointPolicyTest`, `EndpointManagerTest`: Wi-Fi → datos, datos → Wi-Fi, servidor LAN caído,
  otro servidor en la misma IP, pérdida y recuperación de conexión, reintentos, vuelta a LAN.
- `InterceptorFailoverTest` (MockWebServer): una petición que falla en LAN se reintenta en WAN con el
  prefijo y la cabecera de auth; el token nunca se envía a otros hosts; detección de 401.
- `JellyfinApiContractTest`: rutas y parámetros de biblioteca, favoritos, playlists, letras, informes.
- `AudioQualityTest`, `LyricsTest`, `MappersAndAudioTest`: etiquetas de calidad verificables,
  Atmos ≠ multicanal, sincronización de letras, normalización sin amplificación, reglas de crossfade,
  persistencia de la cola, decisión original/transcodificado.

Las pruebas de reproducción real, MediaSession, Bluetooth y Android Auto necesitan un dispositivo;
ver la lista de comprobación manual más abajo.

## Lista de comprobación manual (dispositivo real)

1. Login con LAN y WAN → ambas verificadas.
2. Reproducir un álbum FLAC; comprobar gapless entre pistas de un directo.
3. Durante una canción: apagar el Wi-Fi → sigue sonando (WAN). Volver a encenderlo → vuelve a LAN.
4. Bloquear pantalla, usar la notificación y los botones de unos auriculares Bluetooth.
5. Desconectar auriculares → pausa. Reconectar (con la opción activada) → continúa.
6. Android Auto (o *Desktop Head Unit*): navegar por playlists/álbumes/artistas y reproducir.
7. Marcar un favorito desde la web de Jellyfin → se refleja en la app sin reiniciar.
8. Cerrar la app por completo y abrirla → la cola y la posición siguen ahí.

## Versionado

- `versionName` (en `app/build.gradle.kts`) sigue MAJOR.MINOR.PATCH y se incrementa con cada entrega de cambios: MINOR para funciones o rediseños, PATCH para correcciones.
- `versionCode` lo pone CI con el número de compilación (`SONORA_VERSION_CODE`), así cada APK puede instalarse encima del anterior.
- Versionado (petición de Rubén, desde la 1.9.0). Cada cifra va de 0 a 9 y al pasar de 9 se
  suma 1 a la de la izquierda:
  - muchas mejoras: siguiente versión «.0» (1.9.0 → 2.0.0, 2.0.0 → 2.1.0);
  - actualización moderada: la última cifra pasa al siguiente 5 o 0 (1.0.0 → 1.0.5, 1.0.1 → 1.0.5,
    1.0.5 → 1.1.0, 1.0.7 → 1.1.0), para que las versiones medianas y grandes acaben en 5 o en 0;
  - actualización pequeña: +0.0.1 (1.9.0 → 1.9.1, 1.9.9 → 2.0.0).
- La numeración se reinició en **1.0.0** (octubre de 2026) después de la 2.2.3. Android y el
  actualizador comparan el número interno de compilación (`versionCode`, siempre creciente), así que
  el número visible puede volver a empezar sin romper las actualizaciones.
- Historial: 1.0.0 primera versión · 1.1.0 rediseño de Inicio, cristal líquido, paletas, tipografías y corrección de letras · 1.2.0 barra configurable, modos de visualización, caché y descargas, personalización · 1.2.1 los APK llevan nombre y versión · 1.2.2 vuelve antes a la dirección de casa al recuperar el Wi-Fi · 1.3.0 selector de dispositivos, textos de tarjetas sin cortar, calidad junto a los tiempos · 1.4.0 «Sin conexión» contextual, vinilo, búsqueda con lupa, «+» de nueva playlist · 1.5.0 nueva identidad: Kalena (nombre, logotipo e icono) · 1.6.0 «Kalena», logo con el color del tema, barra solo con iconos y tu foto, Ajustes por categorías, letras sin conexión, portada del vinilo más grande · 1.7.0 lenguaje visual redondeado (formas centrales `KalenaShapes`, movimiento `KalenaMotion`), encabezado de Inicio configurable, transiciones del reproductor y de pantallas, skeletons de carga, indicador sin conexión, foto de perfil al iniciar · 1.8.0 transformación mini-reproductor ⇄ reproductor que sigue al dedo, vista previa de letra, transiciones tipo One UI, detección de conexión tolerante, foto de perfil inmediata, Inicio conserva su posición. · 1.8.1 la portada en tránsito coincide exactamente con la real (escala al pausar, giro del vinilo, sombra): sin parpadeo al arrastrar. · 1.9.0 modo karaoke (opcional, Ajustes → Letras) en la letra completa y en la vista previa de una línea. · 2.0.0 modos de pantalla Móvil (vertical), Tablet y Coche (horizontal). · 2.0.5 vista previa de letra en dos líneas y centrada entre portada y título, Kalena Connect muestra siempre el dispositivo real, animaciones de los controles (anterior/siguiente, play/pausa, favorito, aleatorio, repetir). · 2.0.6 avanzar/retroceder con la canción en pausa (también tras reabrir la app), la portada recupera su tamaño con la vista previa de letra, animación propia del botón aleatorio y flecha de «Atrás» animada. · 2.1.1 karaoke con movimiento: las letras suben al cantarse y las notas sostenidas crecen y brillan (letra completa y vista previa); en la pantalla de letra los controles se apartan al deslizar hacia arriba o tras 1,5 s sin tocar y vuelven al deslizar hacia abajo. · 2.1.2 «•••» en las pausas instrumentales (letra completa y vista previa). · 2.2.0 actualizaciones desde la propia app (Ajustes → Acerca de → Buscar actualizaciones); en modo Tablet, el reproductor se puede ver a pantalla completa o como panel lateral; en modo Coche, playlists mucho más grandes que aprovechan toda la pantalla; Biblioteca, Artistas, Álbumes, Playlists y demás categorías siempre a pantalla completa; icono nuevo con fondo negro; karaoke más suave y sin letras oscurecidas de más; identidad técnica Kalena (paquete com.rubengb.kalena). · 2.2.1 nueva clave de firma privada con rotación (sin claves en el repositorio); las actualizaciones desde la app aceptan la clave nueva. · 2.2.2 Acerca de muestra solo el número de versión. · 2.2.3 las actualizaciones se publican en un repositorio público aparte (solo la APK); el código queda privado. · 1.0.0 nueva numeración: primera versión con firma propia, código privado y actualizaciones desde la app; solo se mantiene publicada la última versión. · 1.0.1 las actualizaciones se buscan en la cuenta de GitHub renombrada (RubenGB99). · 1.0.5 en modo Móvil, la barra de navegación se contrae al desplazarte por el contenido (quedan Inicio y Buscar a los lados, con el minirreproductor entre ellos) y vuelve al desplazarte hacia atrás; estilos para la barra de progreso del reproductor (Ajustes → Reproductor → Estilo de la barra de progreso: Clásica, Cápsula, Con punto y Onda); en modo Tablet, la navegación pasa a la izquierda y el minirreproductor a la derecha. · 1.0.6 notificación «Hay una nueva versión de Kalena disponible para instalar» cuando sale una versión nueva, aunque la app esté cerrada; al tocarla se abre la ventana de actualización. · 1.1.0 primera pantalla con más presencia de marca: logo y nombre más grandes, nueva tipografía para «Kalena» y animación de entrada; se quita «Transparencia del cristal» de Ajustes (el cristal lo decide el diseño); el botón atrás de cada categoría de Ajustes queda fijo arriba. · 1.2.0 cristal esmerilado en barras, minirreproductor y paneles (igual en Oscuro y Negro) y diálogos sobre la pantalla desenfocada; en Tablet, el minirreproductor abre siempre el reproductor integrado y la pantalla completa solo se abre desde él y vuelve a él, con la portada creciendo desde el panel; barra inferior centrada junto al panel; Kalena ya no pasa a «sin conexión» si hay red y Jellyfin solo va lento; el logo, dentro de la app y en el icono, pasa a su color oficial verde azulado. · 1.3.0 nueva pantalla de actualización con todas las versiones y sus cambios (novedades, mejoras y correcciones); descarga e instalación a pantalla completa con un anillo de progreso; la notificación de versión nueva incluye el botón «Novedades». · 1.3.5 nueva paleta «Kalena» (#3D7F7E) predeterminada y logo con el color de la paleta; animación de entrada al abrir Kalena y tipografía Manrope para el nombre; en Tablet, el reproductor integrado crece desde el minirreproductor como en Móvil y queda separado del contenido; Perfil sin barra inferior y con flecha atrás. · 1.3.6 los botones de la pantalla de actualización ya no quedan cortados por la barra de navegación. · 1.3.7 el nombre «Kalena» usa el diseño oficial; en Tablet, al minimizar el reproductor integrado ya no tiembla la pantalla ni parpadea el minirreproductor. · 1.3.8 en Tablet, el reproductor integrado entra y sale deslizándose desde el borde derecho y el contenido ya no rellena ese lado de golpe al minimizar. · 1.3.9 en Tablet, al minimizar, el reproductor integrado se encoge hacia abajo hasta el minirreproductor (como Spotify) y al abrirse aparece con un fundido. · 1.4.0 en Tablet, el reproductor integrado crece desde la píldora del minirreproductor y vuelve a ella como en Móvil (portada que viaja, textos que se funden), sin temblores ni parpadeos. · 1.4.1 reproductor de Móvil más compacto: la frase de la letra queda pegada a la portada y el bloque portada + letra se centra en el espacio libre. · 1.4.2 la frase de la letra tiene un hueco fijo de dos líneas. · 1.4.3 la letra completa llega hasta el borde inferior de la pantalla y ya no muestra la línea «Letra: … · sincronizada…». · 1.4.4 el gesto de minimizar el reproductor solo arranca si el dedo se mueve claramente en vertical (los movimientos laterales ya no lo encogen). · 1.5.0 «Identificar canción» (fase de prueba con AudD). · 1.5.1 la pantalla de identificar ya no cierra la app (el círculo usaba `hazeChild` dentro del contenido, que es la fuente de Haze; ahora `liquidGlass(state = null)`). Regla: dentro del contenido de las pantallas, `liquidGlass` siempre con `state = null`. · 1.5.5 historial de canciones identificadas (`IdentifyHistory`, `files/recognition/history.json`, máx. 200, sin duplicados por ISRC o título+artista; solo guarda el enlace de Spotify si se ofreció). · 1.6.0 vista previa (~30 s) del resultado y del historial: URL de `apple_music.previews[0].url` (o `spotify.preview_url`), reproducida en streaming por `PreviewPlayer` (ExoPlayer aparte, con foco de audio; se para al salir, en segundo plano y al empezar a escuchar); el contenido de la pantalla se desplaza bajo la barra (el margen inferior va dentro del scroll). · 1.6.1 karaoke solo con `LyricsSync.WORD` (las letras por líneas no se rellenan por estimación; `karaokeWords` sigue existiendo para las pausas); en `KaraokeText` las letras cantadas van enteras iluminadas, las no alcanzadas apagadas y solo la que se canta lleva el borde suave (4 dp, detrás de la voz); `SkipIcon` y `ShuffleIcon` se dibujan opacos en una capa offscreen que aplica la transparencia entera (sin puntos donde se solapan los trazos). · 1.6.5 orden de playlists (`PlaylistSort` + `PlaylistSortStore`, DataStore «playlist_sort», una clave por playlist; «Añadidas recientemente» = orden de la playlist invertido; editar siempre muestra el orden propio); en Tablet el contenido y el reproductor integrado son dos ventanas como en Spotify: ambas empiezan bajo la barra de estado (`TABLET_TOP_GAP` 4 dp, esquinas superiores redondeadas `TabletWindowShape`) y llegan al borde inferior de la pantalla; de borde a borde en los lados (solo los insets laterales del sistema) y `PANEL_GAP` entre ellas; la ventana de contenido consume solo el inset superior y la barra flota dentro; el panel añade `navigationBarsPadding` a su contenido; tarjetas de estado de ánimo 132×138 dp con ilustración (`res/drawable-nodpi/mood_*.webp`, 720 px, de las originales 1200×1255 de Rubén), degradado inferior, icono + nombre + flecha dibujados por Kalena y el logo oficial blanco arriba a la derecha. · 1.6.6 en Tablet se quita el margen lateral de 12 dp: el contenido y el reproductor integrado llegan a los bordes izquierdo y derecho (la barra y el minirreproductor siguen a `TABLET_BAR_INSET` 20 dp del borde). · 1.7.0 portadas de álbumes y playlists con la marca de Kalena (`CoverMark` + `CoverMarkOverlay`, parámetro `mark` de `Artwork`): logo oficial blanco arriba a la derecha sin círculo (sombra suave desde la esquina y sombra del propio logo en Android 12+) y el nombre abajo cuando la portada mide ≥ 96 dp (si no, solo el logo; < 36 dp nada); se dibuja encima (nunca se graba en la imagen), sin semántica propia; en portadas redondas el logo va arriba al centro; en «Superposición apaisada» solo el logo; en la cabecera de álbum y playlist (`DetailHero(titleOnCover = true)`) el título va solo en la portada y debajo queda un nodo de encabezado para TalkBack; las tarjetas de estado de ánimo usan el mismo logo integrado. · 1.7.1 artistas sin foto: iniciales (`monogramOf`, hasta dos palabras) sobre un degradado cuyo tono sale del nombre (`Artwork(monogram = …)`, en tarjetas, Biblioteca, accesos de Inicio y cabecera del artista); las imágenes «sin foto» que sirve el servidor (figura sobre fondo transparente: las cuatro esquinas transparentes, `isNoPhotoPicture`) se tratan como falta de foto (esas peticiones usan bitmap no hardware para poder leer los píxeles); `CoverMark` (nombre + logo) queda solo para playlists: los álbumes vuelven a su portada sin marca y con el título debajo en su cabecera; ajuste «Nombre en las portadas de las playlists» (`AppSettings.playlistCoverName`, clave `playlist_cover_name`, por defecto activado, llega a la UI como `VisualPrefs.playlistCoverName`): apagado, la portada lleva solo el logo y la cabecera de la playlist vuelve a mostrar el título debajo. · 1.7.5 historial de identificación compartido entre dispositivos a través de la cuenta de Jellyfin (`IdentifyHistorySync`): se guarda en las «display preferences» del usuario (`GET/POST DisplayPreferences/kalena-identify-history?client=kalena`), en `CustomPrefs` troceado en partes de 4000 caracteres (`identifyHistory.parts` + `identifyHistory.part.N`), conservando el resto de preferencias del cliente; `IdentifyHistory` guarda ahora un `Snapshot` (canciones + `removed` + `clearedAt`; lee el formato antiguo de lista) y `IdentifyHistory.merge` une dos copias (cada canción una vez con su identificación más reciente, sin lo quitado o vaciado después); se sincroniza al abrir Identificar, al volver a la pantalla, cada 30 s mientras se ve y tras identificar, quitar o vaciar; los fallos (sin conexión) son silenciosos. Solo se guarda lo que muestra el historial; nunca audio ni el token de AudD. · 1.7.6 la zona tras el logo y el nombre de `CoverMarkOverlay` (sombra de la esquina y banda inferior, antes negras) toma el color predominante de cada portada (`rememberArtworkColors(ref, localPath).dominant`, ya oscurecido para que el texto blanco se lea; acepta la portada local o descargada; `rememberImageColors` para las ilustraciones de estado de ánimo); el nombre va sobre una banda de ese color con borde superior suave, como las etiquetas de Spotify; la imagen, el logo y el texto no cambian. · 1.7.7 se vuelve a la sombra oscura de 1.7.5 tras el logo y el nombre; ahora es el logo el que toma el color más vivo de cada portada (`logoTintOf(vibrant)`: saturación ≥ 70 %, luminosidad 68 %, para leerse sobre la sombra; `CoverMarkOverlay(logoTint = …)`, `CoverLogo(tint = …)`), empezando en blanco hasta conocer el color (`LogoFallbackColors`) y blanco si no hay portada; el nombre sigue blanco. Igual en las tarjetas de estado de ánimo (color de su ilustración). · 1.7.8 se quita de Inicio la sección «Mezclas de Jellyfin» (`HomeSection.MIXES`, `MixSeed`, `MixCard`; también desaparece de la lista de secciones de Ajustes); esa sección no se publicó por separado: va en 1.8.0. · 1.8.0 «Reproducción automática» (como el Autoplay de Spotify; ajuste `continueWithInstantMix`, ahora «Reproducción automática», activado por defecto): cuando suena la última canción de la cola y la repetición está apagada, `PlayerConnection.maybeAutoplay` pide la Mezcla instantánea de Jellyfin con esa canción como semilla y añade hasta 25 canciones que no estén en la cola ni hayan salido hace poco (memoria de 300), con el contexto `PlaybackContext.Autoplay` (MIX, id «autoplay»); una petición por canción que llega al final; la cola las agrupa bajo «Reproducción automática». Sustituye a la mezcla que solo se añadía al poner una canción suelta. Solo usa la biblioteca del usuario. · 1.8.5 historial de escucha propio para Kalena Recap: `ListeningLogSink` (un `ScrobbleSink` más en `PlaybackService`) guarda cada escucha de ≥ 10 s en `ListeningLog` (`files/listening/yyyy-MM.json`: canción, artistas, álbum, géneros, año, portada, inicio y milisegundos oídos = mínimo entre posición final, duración y tiempo real) y `ListeningLogSync` sube el mes de este dispositivo a la cuenta de Jellyfin (display preferences `kalena-listen-<dispositivo>-<yyyy-MM>`, en partes de 4000 caracteres; índice de dispositivos en `kalena-listen-index`; como mucho cada 5 min) y lee los meses de los demás dispositivos; `RecapStats.compute` calcula el año (solo escuchas de ese año; para rankings cuentan las de ≥ 30 s o media canción): minutos, tops de canciones, artistas, álbumes y géneros, minutos y artista por mes, día con más música, día de la semana favorito, racha más larga y década predominante. Vista temporal en Ajustes → Acerca de → «Kalena Recap (pruebas)». · 1.8.6 la edad sonora deja de ser la década predominante (`soundDecade`) y pasa a `RecapStats.soundAge`, de 1 a 100: año de lanzamiento medio de lo escuchado (ponderado por tiempo oído, solo escuchas que cuentan y años entre 1900 y el del Recap) → `año del Recap − año medio + FORMATIVE_AGE` (22), redondeado; música actual ≈ 22, de 2018 ≈ 30, de los 70 ≈ 70; null si nada tiene año. · 1.9.0 contorno de las playlists: `CoverMark(outline = true)` dibuja en `CoverMarkOverlay` un borde interior del color de la K (`logoTint`, animado al conocerse; alfa 0,9; grosor 1,1 % del ancho entre 1 y 3 dp; con la forma de la portada, parámetro `shape`), dentro del borde de la imagen para no tocar la tarjeta vecina; activo en tarjetas de playlist (Inicio), Biblioteca en cuadrículas y superposición, Coche y cabecera de la playlist; no en Lista/Lista compacta, accesos rápidos de Inicio, Sin conexión ni el selector «Añadir a playlist»; los álbumes y mezclas no llevan marca. `ListeningLogSync` recuerda los meses pendientes de subir (sin conexión o esperando el intervalo de 5 min) y `flush()` los sube al volver a conectar con el servidor (y, la primera vez tras arrancar, el mes actual y el anterior); los meses vacíos no se suben. · 1.9.5 ajuste «Nombre de las playlists» (`AppSettings.playlistNames: PlaylistNameStyle`, clave `playlist_names`; llega a la UI como `VisualPrefs.playlistNames`): `COVER_AND_BELOW`, `COVER_COUNT_BELOW`, `COVER_ONLY`, `BELOW_ONLY`, cada una con `onCover` / `nameBelow` / `countBelow`; sustituye al booleano `playlist_cover_name` (si no hay valor nuevo, activado → `COVER_AND_BELOW`, desactivado → `BELOW_ONLY`). Por vista (playlists = elementos con `mark`): cuadrícula y cuadrícula de tarjetas siguen las cuatro opciones (nombre y número debajo según la opción; en la redonda, el número solo si no va el nombre); «Cuadrícula de imágenes» escribe siempre el nombre en la portada (`CoverMark.alwaysName`); «Superposición apaisada» mantiene su texto como nombre y el ajuste solo decide el número de canciones; Lista, Lista compacta, Solo texto y Cuadrícula apaisada no cambian (título al lado). Igual en las tarjetas de playlist de Inicio y de Coche. Si el nombre no va escrito debajo, el elemento lleva `contentDescription` con él para TalkBack. La cabecera de la playlist sigue mostrando el nombre solo en la portada salvo con «Solo debajo». Prueba `PlaylistNamesTest` (cada vista con cada opción, capturas `sonora_playlist_names_*`). · 2.0.0 Perfil → «Actualizaciones» (Móvil, Tablet y Coche): fila `UpdatesAction` entre «Cambiar nombre visible» y «Ajustes» con «Versión X · estado» y un punto si `UpdateManager.latest` (la versión más nueva encontrada en la última comprobación, también si se eligió «No recordar») es más nueva que la instalada; abre `UpdatesRoute` → `UpdatesScreen`: tarjeta con la versión instalada, el estado (`updateStatusText`) y «Buscar actualizaciones» (`checkNow`, que abre la pantalla de actualización si hay versión nueva; «Ver la versión X» la vuelve a abrir) y debajo el historial con el mismo `Timeline` de la pantalla de actualización (más nueva desplegada, el resto plegadas). El historial va dentro del APK: la tarea Gradle `bundleChangelog` copia docs/changelog.json a los assets como `kalena-changelog.json` (`UpdateManager.bundledChangelog()`); GitHub solo se consulta para buscar versión nueva. `ChangelogVersion.blocks()`: desde `UpdateRules.TWO_BLOCKS_FROM` (2.0.0) los cambios se muestran en «Novedades» (novedad + mejora) y «Arreglos» (corrección o arreglo, nuevo tipo `"arreglo"`); las versiones anteriores, en un solo bloque «Cambios» con sus notas tal cual (también en el resumen de la pantalla de actualización). «Buscar actualizaciones» sale de Ajustes → Acerca de. · 2.0.5 Ajustes → Acerca de: descripción (`ABOUT_DESCRIPTION`), Versión, «Créditos» (`CreditsSheet`: RubenGB y JorgeLion, ilustraciones de los estados de ánimo, Jellyfin y AudD) y «Licencias» (`LicensesSheet`); la fila temporal del Recap sigue al final. Las licencias se generan al compilar con la tarea Gradle propia `generateLicenses` (sin bibliotecas nuevas): recorre `releaseRuntimeClasspath`, descarga el POM de cada módulo (`ArtifactResolutionQuery` + `MavenPomArtifact`), toma nombre y `<licenses>` (subiendo hasta 4 POM padre si hace falta) y escribe `kalena-licenses.json` en los assets generados. «Servidor» pasa al final del grupo de Ajustes → Conexión (el perfil sigue mostrándolo en su tarjeta). · 2.1.0 rediseño de «Identificar canción» (Móvil y Tablet, según el boceto de Jorge; Coche no tiene acceso a esta pantalla): título una sola vez (`TopRow`, con el chip «Fase de prueba · AudD» arriba a la derecha en Tablet y bajo la descripción en Móvil); `IdentifyOrb` = el círculo es el botón (230 dp Tablet, 150 dp Móvil; descripción «Empezar a identificar») con tres arcos de 70° a cada lado (nunca círculos completos), quietos en reposo; al escuchar se encienden de dentro afuera (ciclo de 1,2 s) con brillo y grosor según `level`; con «Reducir movimiento», encendidos fijos. `RecognitionState.Listening` lleva ahora `totalMs` y `level` (0–1, RMS del bloque de 100 ms ×4, `loudness()`; el audio sigue sin guardarse) y se emite en cada bloque; `StateText` muestra un mensaje propio por estado, barra recta de progreso de los 10 s y «Cancelar». `FoundCard`: portada grande sobre un degradado del color vivo de la portada (`rememberUrlColors`), título, artista · álbum, «Escuchar 30 s», «Abrir en Spotify» (solo con enlace válido) e «Identificar otra canción»; copiar el enlace queda en el menú del historial. Historial agrupado por fecha (Hoy, Ayer, Esta semana, Este mes, Antes), portadas de 56 dp y la canción recién encontrada resaltada con «Nueva». En Tablet la lista tiene el margen inferior del minirreproductor. Icono nuevo `IdentifyIcon` (nota con una onda a cada lado) en la barra de navegación. · 2.1.5 Tablet, marco inferior: la ventana de contenido y el panel toman también el inset inferior (`WindowInsetsSides.Vertical`) más `TABLET_TOP_GAP` abajo, así que acaban justo encima de la barra de gestos (que cae en la franja oscura `gutter`); `TabletWindowShape` redondea las cuatro esquinas y el contenido se recorta con ella; la barra y el minirreproductor flotan dentro con la misma separación (`BAR_MARGIN + TABLET_TOP_GAP` desde el borde de la pantalla) y el `contentPadding` inferior de las pantallas ya no suma la barra de gestos. Móvil y Coche no cambian. · 2.2.0 Tablet, deslizar para cerrar: `PullDownToClose` (`NestedScrollConnection` en el `PlayerSidePanel`) acumula lo que sobra tras desplazar el contenido hacia abajo (solo entrada del usuario) y cierra el panel (`playerExpanded = false`, la misma animación que el botón; con «Reducir movimiento», la de 160 ms) al pasar de 96 dp (`PULL_TO_CLOSE`) o con un gesto rápido hacia abajo (> 1800 px/s) desde arriba; la letra o la cola solo lo cierran si están arriba del todo. Primera versión simple: la portada no sigue al dedo. · 2.3.0 Kalena Recap, fase 2 (historias): `RecapActivity` (actividad propia con `screenOrientation="portrait"`, así la tablet gira solo para el Recap y la principal no se toca; el modo Coche no tiene acceso) calcula `RecapStats` del año con `ListeningLogSync.year` y muestra `Recap2026` (diseño aprobado del vídeo de muestra; cada año tendrá el suyo, con su paleta `Recap2026Palette` y la tipografía Plus Jakarta). Historias (las que no tienen datos se saltan): intro («tus últimos meses» si el primer día con música no es de enero), minutos (contador), géneros (top 5), edad sonora, juego «¿Adivinas cuál fue tu n.º 1?» (se responde solo a los 4,8 s), top 5 de canciones del 5 al 1 cada 5 s (aparecen desde un desenfoque en Android 12+), canción del año, 5 artistas en burbujas (foto o iniciales), mes a mes (barras con el artista que mandaba, desde el primer mes con música), racha (calendario) y despedida. Tocar a la derecha avanza, a la izquierda vuelve, mantener pulsado pausa; barras de progreso arriba, logo y cerrar. Fondos geométricos dibujados (`EqualizerBars`, `VinylGrooves`, `Waves`, `RotatingArcs`); con «Reducir movimiento», quietos y los textos sin entrada. Entrada provisional: Ajustes → Acerca de → «Kalena Recap (pruebas)» → «Ver las historias». Prueba `RecapStoriesTest` (capturas `sonora_recap_NN_*`). Pendiente fase 3: música por historia, compartir, playlist del año e icono de Inicio. · 2.3.5 portadas animadas: `coil-gif` con `ImageDecoderDecoder` (Android 9+; en 8/8.1, `GifDecoder`, sin WebP animado); `Artwork(animate = true)` solo en la portada del reproductor (`FullPlayer` y `PlayerSidePanel`) y en `DetailHero`; `AnimatedCovers.animatedUrl` lee los primeros 32 bytes del original (`JellyfinUrls.originalImage`, sin redimensionar, cabecera `Range`) y, si es WebP con chunk `VP8X` y bit de animación o un GIF, carga el original (lo redimensionado de Jellyfin sale fijo); la respuesta se recuerda por imagen (id + tag). Mientras, se ve la copia redimensionada; el color (Palette) sale de esa copia. Nunca con «Reducir movimiento», con el ajuste «Portadas animadas» apagado (`AppSettings.animatedCovers`, clave `animated_covers`, `VisualPrefs.animatedCovers`) ni con portadas guardadas en el dispositivo. · 2.4.0 Kalena Recap, fase 3: `RecapMusic` (ExoPlayer propio de `PlayerFactory.createRecap`, con foco de audio; no toca la cola, el historial de escucha ni lo que cuenta Jellyfin) pausa la reproducción de Kalena con un `MediaController` propio al abrir el Recap y la reanuda al cerrarlo si sonaba; cada `Story` lleva `song(t)`: intro, minutos, géneros, edad, juego y mes a mes usan canciones del top distintas de la n.º 1 (el juego nunca la pone), el top 5 la del puesto que se acaba de mostrar, canción del año y despedida la n.º 1, artistas y racha la más escuchada del artista (`RecapStats.songOfArtist`); el fragmento empieza al 30 % de la canción (dejando 35 s), entra y sale con fundido, en bucle, y se pausa al mantener pulsado o con el Recap en segundo plano; botón de silencio arriba. «Compartir esta historia»: la historia (fondo, contenido y marca, sin botones) se graba en una `GraphicsLayer` y se comparte como PNG por `FileProvider` (`${applicationId}.recapshare`, solo `cache/recap-share/`). «Crear playlist» en la despedida: `PlaylistRepository.create("Kalena Recap <año>", RecapStats.yearSongs)` (hasta 50 canciones, la n.º 1 primero); se recuerda por año (`AppSettings.recapPlaylists`, clave `recap_playlists`). Icono de Inicio (opción D, `RecapHomeIcon`): anillo de 64 dp con degradado de la paleta, portada de la canción del año y etiqueta del año, del 1 de diciembre al 15 de enero (`RecapSeason.yearShown`), solo en Inicio de Móvil y Tablet (Coche tiene su propio Inicio); la portada va borrosa (velo en Android < 12) hasta ver la última historia (`AppSettings.recapSeen`, clave `recap_seen`). · 2.4.1 historias del Recap más largas (Rubén las veía demasiado rápidas): intro 8 s, minutos 9, géneros 10, edad 9, juego 12 (se responde solo a los 8 s), top 5 cada 5 s + 4 s al final, canción del año 10, artistas 11, mes a mes 10, racha 9 y despedida 8. · 2.4.2 textos del Recap con voz propia (rebobinar, en bucle, cara A / cara B), en prueba con Rubén. · 2.5.0 Kalena Connect entre dispositivos (`connect/KalenaConnect.kt`): capacidades `SupportsMediaControl = true` + comandos de volumen (`ClientCapabilitiesDto`); `SyncManager.remoteCommands` reenvía «Play», «Playstate» y «GeneralCommand» del socket y `KalenaConnect` los ejecuta con un `MediaController` propio en el hilo principal (Play: PlayNow/PlayShuffle con índice y posición, PlayNext/PlayLast; Playstate: Stop y Pause pausan, Unpause, PlayPause, Next/PreviousTrack, Seek, Rewind −10 s, FastForward +30 s; volumen de STREAM_MUSIC). Lista `GET /Sessions?controllableByUserId` (sin la propia, con `SupportsRemoteControl` y audio); controlar = `PlayerConnection.showRemote` (el `state`/`position` de la UI pasan a ser los del otro dispositivo, consultado cada 1,5 s e interpolado cada 250 ms; play/pausa, siguiente/anterior, barra y saltar en la cola van a `POST /Sessions/{id}/Playing[/{orden}]`); `localState`/`localPositionNow` siguen siendo los de este. Pasar la música: `transferTo` envía hasta 100 ids desde 10 antes de la actual con `startIndex` y `startPositionTicks` y pausa aquí; `transferHere` lee la cola del otro (`NowPlayingQueue`, que Kalena ahora informa en cada progreso con hasta 100 ids en orden de reproducción) y la pone aquí en el mismo segundo, y pausa allí. `PlaybackReporter` informa también al saltar (`DISCONTINUITY_REASON_SEEK`). Nombre del dispositivo: `DeviceIdentity.deviceName` = `DeviceNames.withOwner(Settings.Global.DEVICE_NAME, nombre)` (sin «Galaxy», sin repetir el nombre), también en la cabecera de Jellyfin; los Bluetooth del selector igual. Selector: tarjeta «Controlando…» con volumen y «Dejar de controlarlo», sección «Otros dispositivos»; el chip del reproductor dice «En …». Recap: botón «Rebobinar» en la intro (`LocalRewind`, sonido `res/raw/recap_rewind.ogg` sintetizado por Claude, 1,25 s; la historia corre hacia atrás con líneas de cinta y ◀◀ y pasa a la siguiente; con «Reducir movimiento» solo 0,4 s; sin sonido si está silenciado). · 2.5.5 resumen del Recap (`RecapSummaryScreen` + `SummaryCard` en `Recap2026.kt`): al acabar la despedida (o tocar a la derecha en ella) `summary = true` y sale una tarjeta en proporción 0,58 (crema, banda coral con el año de pie, foto del artista n.º 1 sobre formas de la paleta, «Tus artistas» y «Tus canciones» 1–5, «Minutos en bucle», «Tu género», franja con la marca), grabada en su propia `GraphicsLayer` para «Compartir»; «Ver otra vez» vuelve a la primera historia y la flecha a la despedida; suena la canción n.º 1. Captura `sonora_recap_12_summary`. · 2.6.0 Kalena Connect como Spotify Connect (vídeos de Rubén con Spotify en móvil y tablet a la vez): `KalenaConnect.watch()` funciona solo con Kalena en primer plano (`ProcessLifecycleOwner`); sin nada sonando aquí (`localBusy`: reproduciendo o cargando con `playWhenReady`) mira `GET /Sessions` cada 3 s y, si otro Kalena del usuario suena (no «caducado»: `LastPlaybackCheckIn` de hace más de 90 s), lo sigue solo (`control`); siguiéndolo, lo lee cada 1,5 s e interpola cada 250 ms, y vuelve a este dispositivo tras 4 lecturas sin él, caducado o sin canción. El segundo se ancla sin depender de los relojes (`settle`: el mismo informe conserva su instante; uno nuevo tiene como mucho la antigüedad desde la lectura anterior; el primero, la del check-in hasta 12 s); tras cada orden, `HOLD_MS` 3,5 s sin que las lecturas la deshagan. `RemoteControl` añade `play` (PlayNow/PlayShuffle, hasta 100 ids alrededor de la elegida), `enqueue` (PlayNext/PlayLast), `setShuffle` (`SetShuffleQueue`) y `cycleRepeat` (`SetRepeatMode`): `PlayerConnection.play/playNext/addToQueue/setShuffle/cycleRepeat` van al otro dispositivo mientras se sigue; quitar/mover/vaciar la cola no actúan sobre él (`isRemote`). Kalena obedece `SetShuffleQueue` y `SetRepeatMode` (nuevos en `SupportedCommands`), PlayShuffle activa el aleatorio después de la cola (como al reproducir aquí) y `PlaybackReporter` informa al cambiar aleatorio o repetición; el estado remoto lee `PlayState.RepeatMode`/`PlaybackOrder`. Empezar a sonar aquí siguiendo otro (`localState.isPlaying` pasa a true) deja de seguirlo y lo pausa. «Desconectar» (`disconnect`) no vuelve a seguir ese dispositivo hasta que cambie de canción. Elegir otro dispositivo mientras se sigue uno pasa la música del seguido al nuevo (`moveBetween`). Selector (`DevicePickerSheet`): título «Kalena Connect», `CurrentDeviceCard` (dispositivo donde suena, etiqueta, canción con `EqualizerBars`, icono en el color de acento; la flecha despliega el volumen —del otro con `SetVolume`, de este con STREAM_MUSIC— y «Desconectar»), filas simples `ConnectRow` («Este teléfono»/«Esta tablet» según `smallestScreenWidthDp` ≥ 600, salidas conectadas, «Automático» solo si se forzó una salida, otros dispositivos, Bluetooth vinculados) y botón fijo «Buscar dispositivos Bluetooth» (pide el permiso o abre el selector de salida de Android). El chip del reproductor muestra el dispositivo seguido con su icono y nombre en el color de acento (también con el chip de salida desactivado). · 2.6.1 Kalena Connect fiable y fluido: los cambios de dispositivo se lanzaban con el `rememberCoroutineScope` del selector y se cancelaban al cerrarlo (a veces no pasaba nada o se quedaba a medias); ahora `KalenaConnect.moveTo`/`bringHere` corren en su propio ámbito (`moveLock`), avisan por `notices` (los muestra `SonoraRoot`) y se confirman con `expect` (`Pending`: las lecturas que aún no reflejan una orden se ignoran hasta que la reflejan o vence el plazo, 4 s; empezar canción, 10 s); si el destino no empieza en 10 s, la música sigue aquí («… no respondió»). `transferHere` pausa primero el otro y toma el segundo tras la pausa, sin dejar de mostrarlo hasta que suena aquí. Sincronía: con administrador, `SyncManager.watchSessions` envía `SessionsStart` («0,1000») y Jellyfin empuja «Sessions» en cada cambio (`sessionsPush`, filtrado por usuario, procesado como mucho cada 200 ms); sin empujes recientes (4 s) se lee `GET /Sessions` cada 1 s siguiendo y cada 3 s sin seguir. Reloj propio de la posición (`retime`/`clockPosition`): canción nueva, pausa u orden saltan; diferencias de 120 ms a 3 s se absorben acelerando o frenando el reloj durante max(1 s, 2,5×error) (nunca retrocede); `RemoteControl.positionNow` hace que `currentPositionNow` (letra y karaoke, cada fotograma) lo lea en vivo en vez de a saltos de 250 ms. En el dispositivo que obedece, un único `MediaController` se reutiliza 60 s (`withService`; antes uno nuevo por orden y 1,5 s de espera con el candado cogido, así que las órdenes seguidas se retrasaban). `SyncManager.reconnectNow` reconecta el socket al volver Kalena a pantalla sin esperar el reintento (hasta 60 s). · 2.6.5 inicio del Recap (`RecapStartScreen`): antes de las historias (`started = false`, sin barras ni temporizador) una pantalla tinta con carretes de arcos de la paleta que giran, «<Nombre>, tus últimos meses ya están grabados.» y un botón lima de 132 dp con ◀◀ en el centro, obligatorio; suena en bucle `res/raw/recap_ambient.ogg` (16 s, acordes suaves con siseo de cinta, sintetizado por Claude; `RecapMusic.playAmbient/stopAmbient` con `MediaPlayer`, volumen 0,7, respeta silencio, pausa y segundo plano). Al pulsar: se apaga el ambiente, suena `recap_rewind.ogg`, los carretes giran hacia atrás y el botón da una vuelta (1,25 s; 0,4 s con «Reducir movimiento») y empieza la intro («<Nombre>, ya está rebobinado.»). El botón deja de estar dentro de la intro. Capturas `sonora_recap_00_start` y `00b_rewinding`. · 2.6.5 la música sigue a los auriculares (`KalenaConnect.handoff`): al pausarse por «becoming noisy» (`PlaybackService.onPlayWhenReadyChanged`) el dispositivo escribe en las display preferences del usuario `kalena-handoff` (`CustomPrefs` device + at); un `AudioDeviceCallback` (en el hilo principal, sin contar los ya conectados al arrancar) detecta auriculares nuevos (A2DP, BLE, cable, USB) y, con `AppSettings.followHeadphones` (clave `follow_headphones`, activado), lee la nota (hasta 4 intentos cada 1,5 s; válida 20 s y de otro dispositivo), pone aquí su cola desde `NowPlayingQueue` en su posición con un `MediaController` propio (solo si aquí no suena nada), borra la nota y manda al otro `GeneralCommand` «DisplayMessage» con cabecera `kalena-handoff` y el id de este dispositivo; al recibirlo, el otro pasa a controlar este (`control`). «DisplayMessage» añadido a los comandos admitidos. · 2.7.0 nota de Jorge: iconos propios de la barra (`ui/navigation/NavIcons.kt`, rejilla 24 × 24, trazo redondeado; `TopLevel.selectedIcon` con la versión rellena en la pantalla activa, también en el botón Inicio de la barra plegada); Identificar con la nota de Jorge sin redibujar (`IdentifyIcon` / `IdentifyIconFilled`, trazado propio 0–520 × 0–1023 en un viewport de 1409 para que mida lo mismo que los demás, dos ondas a la izquierda del palo), también en el botón central; animación de `IdentifyOrb`: por lado 4 arcos verdes a la vez que nacen junto al botón cada recorrido/4 (2,2 s izquierda, 2,5 s derecha), se desplazan en línea recta 1,05 radios sin crecer ni cambiar de grosor, aparecen rápido y se desvanecen hasta el final; largo al azar entre 25 % y 100 % de 116° (dos seguidos nunca a menos del 25 %) multiplicado por el nivel del micrófono (`Listening.level`); el botón respira (+6 %, 0,9 s) con resplandor que late; con «Reducir movimiento» arcos fijos y botón quieto, en reposo arcos fijos tenues. Barra de navegación (Ajustes): sin la fila «Posición 4» y con la nota de que Identificar y el perfil van fijos al final. `DeviceNames.withOwner` deja el nombre de Android tal cual si ya lleva dueño («… de X», «X's …»). La 2.6.6 (música del Recap más animada) se revirtió: el Recap está aparcado y esa música espera en el commit f261299. · 2.8.0 «Editar» (`data/edit/SongEditor.kt`, `LrcWriter.kt`, `ui/edit/SongEditDialog.kt`): desde `SongActionsSheet` (no en Coche; visible si `UserProfile.isAdministrator` o `canManageLyrics` = `Policy.EnableLyricManagement`). Datos: `GET /Items/{id}` como JSON entero, se cambian Name, Artists/ArtistItems, AlbumArtist/AlbumArtists, Album, Genres/GenreItems, ProductionYear, IndexNumber, ParentIndexNumber y `LockData = true`, y `POST /Items/{id}` (Jellyfin reemplaza todos los campos que recibe). Letra: `LrcWriter` la escribe en LRC (con `<mm:ss.xx>` por palabra si los tiene) y `POST /Audio/{id}/Lyrics?fileName=<archivo>.lrc` (texto plano); después se bloquea la canción y se lee de vuelta: si Jellyfin sigue mostrando otra (un .lrc junto a la canción gana si «Guardar letras en carpetas de medios» está desactivado o la carpeta es de solo lectura) → `LyricsSaveResult.Shadowed` y se explica qué activar. Copia en DisplayPreferences `kalena-edits` (cliente `kalena`): `info:`/`lyrics:` lo editado e `info-original:`/`lyrics-original:` lo de antes (se guarda una vez; `\u0000` = no tenía letra) para «Recuperar…»; `LyricsRepository.reconcile` vuelve a subir la letra editada solo si Jellyfin devuelve otra vez la original (respeta cambios posteriores hechos en otro sitio). Prueba previa con Jellyfin 12.2 (`.github/workflows/edit-probe.yml`, `e2e/probe-edit-persistence.py`, `e2e/probe-embedded-lyrics.py`): bloqueada, la edición aguanta escaneo, archivo cambiado y «reemplazar todos»; sin bloquear se pierde con los dos últimos; letras incrustadas (FLAC, M4A, MP4 E-AC-3) se sustituyen y, bloqueadas, aguantan «reemplazar todos»; no administrador → 403, con «Gestionar letras» puede subir letras. · 2.8.1 artistas al estilo Spotify (`ui/components/ArtistLinks.kt`): `ArtistLinksText` pinta los artistas de la canción con un `LinkAnnotation.Clickable` por cada uno que tiene id (subrayado al pulsar) en el reproductor completo; `ArtistPickerSheet` (hoja esmerilada con foto redonda) para «Ir a los artistas» en `SongActionsSheet` y para el subtítulo de `SongScreen` y `AlbumScreen` cuando hay más de un artista con página (`withPages()`); con uno solo se abre directamente como antes. · 2.8.2 orden por título: el `SortName` que Jellyfin guarda para las canciones es «disco - pista - título» («0001 - 0002 - Árbol»; sin disco, «0002 - Árbol»), así que `SongSort.TITLE` (y los desempates de las listas de canciones y favoritas) usan `ItemQuery.NAME` («Name»: Jellyfin compara el título sin tildes ni mayúsculas); álbumes, artistas y géneros siguen con `SortName`. Comprobado con `e2e/probe-sort.py` (Jellyfin 12.2, FLAC y .m4a mezclados). Deslizar en `SongRow`: `SwipeToDismissBox` se asentaba por velocidad (un toque rápido de pocos píxeles bastaba), ahora `confirmValueChange` solo actúa si al soltar la fila está desplazada al menos `SWIPE_FRACTION` (40 %) de su ancho (`requireOffset()` + `onSizeChanged`), con vibración al cruzar ese punto; prueba en `EndToEndTest` («swipe to queue»: un toque rápido no añade, un deslizamiento largo sí). `e2e/probe-m4a.py`: Jellyfin 12.2 indexa .m4a (AAC, ALAC, AC-3, E-AC-3/Atmos, con carátula, fragmentado) pero ignora .mp4 en bibliotecas de música, y se editan igual que los FLAC. · 2.9.0 logo Dolby Atmos: `compactLabel` devuelve solo `AudioQualityFormatter.DOLBY_ATMOS` («Dolby Atmos») para las canciones con Atmos (el códec queda en el panel de calidad) y `QualityBadge` dibuja `res/drawable/ic_dolby_atmos.xml` (vector trazado del logo oficial, 3778×537, teñido con el color del chip, 12 dp de alto, bajado la mitad del rabo de la «y» (`ATMOS_DESCENDER`) para que las letras queden centradas en la píldora, descripción «Dolby Atmos») en vez del icono y el texto; captura `23e_atmos_badge` en `EndToEndTest`. Panel de calidad (`QualitySheet`) reducido a lo necesario: «Archivo» (códec, frecuencia, bits, bitrate, canales, formato inmersivo si lo hay) y «Reproducción» (entrega original o transcodificada con motivo, dispositivo, procesamiento, bit-perfect solo con salida USB); fuera contenedor, perfil, sin pérdida/Hi-Res (ya en la etiqueta), tamaño, stream de ExoPlayer, AudioTrack, mezclador, fuentes y textos explicativos (la ficha de la canción conserva `FileInfoRows`). Captura `23f_quality_sheet`. Sin géneros: fuera `GenreScreen`, `GenreRoute`/`GenresRoute`, `NavSection.GENRES`, `ViewSection.GENRES`, `LibraryTab.GENRES`, el filtro `LibraryFilter.genre`, `Genre`/`GenreDetail`/`toGenre`, `SearchResults.genres`, `ContextType.GENRE`, `Song`/`Album`/`Artist.genres`, `ItemQuery.F_GENRES`, `BaseItemDto.genres`, `SongInfo.genres` (el editor ya no escribe `Genres`/`GenreItems`: Jellyfin conserva los suyos), las mezclas por género de «Tus mezclas», `ListeningLog.Play.genres` y la historia y cifra de géneros del Recap (en la tarjeta resumen, «Canciones distintas»). Se mantiene «Según tu estado de ánimo», que por dentro sigue usando `MusicGenres` y `MixSource.Genres` sin mostrar ningún género (subtítulo vacío; se reproduce como `ContextType.MIX`). Los datos guardados con géneros (ajustes, colas, registros, copias del editor) se siguen leyendo: el JSON ignora claves desconocidas y los nombres de sección desconocidos se descartan. Botón de play/pausa del reproductor (`TransportControls`): al mantenerlo pulsado el círculo entero se oscurece (`PressedPlayColor`, como en Spotify) en lugar de la onda; `clickable` sin `indication` sobre el propio círculo. `SongEditor` relee la copia `kalena-edits` de Jellyfin justo antes de escribirla (`backup(fresh = true)` en `remember`/`forget`), porque también escriben en ella otros dispositivos y el complemento «Kalena Letras». Kalena Connect (`KalenaConnect.ingest`): las sesiones empujadas por Jellyfin y las leídas con `GET /Sessions` no siempre coincidían (la lectura filtraba por `activeWithinSeconds=960`, el empuje no), y la lista parpadeaba al alternarse; ahora la lectura no filtra por actividad (Rubén quiere ver también los dispositivos inactivos), de varias sesiones de un mismo dispositivo se queda la más reciente, y `devices` conserva `DEVICE_GRACE_MS` (12 s) un dispositivo que una lectura deja fuera (`seenAt`); `applyReading` no cuenta como «perdido» al seguido mientras siga en la lista. Auriculares: `resumeOnHeadsetReconnect` activado por defecto (clave nueva `resume_on_reconnect_v2` para que se aplique a todos), reanuda solo si vuelven antes de `RESUME_WINDOW_MS` (30 min), reconoce `TYPE_BLE_HEADSET` (26) y no reanuda si ya suena o la cola está vacía; la pausa sigue siendo la de ExoPlayer (`setHandleAudioBecomingNoisy`). Portadas animadas (elegido por Rubén sitio a sitio): `Artwork(animate = true)` solo en el reproductor (`ArtworkView` y `PlayerSidePanel`, también en pausa) y en las cabeceras de álbum y canción (`DetailHero(animateCover = true)` desde `AlbumScreen` y `SongScreen`); playlists y artistas, fijas. Álbumes en Atmos (solo en su página, como Tidal y Apple Music; Rubén no lo quiere en las listas): `summarizeQuality` marca `AlbumQuality.atmos` si alguna canción tiene `AudioSpatialFormat=DolbyAtmos`, y la cabecera añade un `QualityBadge` con el logo cuando la etiqueta del álbum no es ya «Dolby Atmos» (p. ej. «Calidad mixta» + logo). «Sincronizar palabras con IA» (`lyricsai/`): motor en Kotlin puro (`AiText`, `Ctc` = Viterbi CTC, tiempos por palabra y ajuste fino por energía, `Timing` = líneas con vecinas, coros y voz completa, `Dsp` = STFT/iSTFT como torch y remuestreo sinc-Kaiser, `Pipeline` = separación por trozos de 8 s con ventana de Hamming, emisiones MMS en ventanas de 30 s + 2 s de contexto, `alignAudio`) idéntico a `kalena-addons/movil/referencia.py` (comprobado: mismos tiempos palabra a palabra y demix a 3e-8); `OnnxAiModels` con ONNX Runtime Android 1.19.2 (solo arm64-v8a y x86_64; `largeHeap`), un modelo de separación cargado a la vez; `AiModelStore` descarga `manifiesto.json` y los `.onnx` de la versión `modelos-movil-v1-<variante>` de `RubenGB99/kalena-addons` con `bareClient` (sin credenciales) y verifica SHA-256; `AudioLoader` decodifica el original de Jellyfin (`staticStream`) con MediaCodec a 44,1 kHz estéreo (5.1/7.1 plegados); `LyricsAiWorker` (WorkManager acelerado, primer plano `dataSync`) guarda la petición y el resultado en `files/ia/`; `AiSyncCard` en la pestaña Letra ofrece Aplicar/Descartar y el guardado sigue siendo el de `SongEditor`. Pruebas: `LyricsAiTest`. Medido en `kalena-addons` (workflow «Modelos para el móvil», canción sintética): int8 da los mismos tiempos que fp32 (0,86 GB frente a 3,1 GB); con los trozos del modelo (801 fotogramas, 8 s) la memoria llegaba a 8,8-15 GB por la atención temporal, así que se exporta con trozos de 256 fotogramas (2,55 s) solapados a la mitad: 2,6 GB de memoria máxima, 28/28 palabras con error mediano 28 ms y máximo 43 ms (con 401 fotogramas salió peor: 4 GB y errores de 0,5 s). Publicado como `modelos-movil-v1-int8`. · 2.9.1 IA más fresca: ONNX Runtime con la mitad de los núcleos (máx. 4), un hilo entre operadores y sin espera activa (`session.intra_op.allow_spinning`/`inter_op` = 0, los hilos duermen en vez de girar); `Cooling` (lyricsai) consulta `PowerManager.getThermalHeadroom(10)` (API 30+, o `currentThermalStatus` ≥ LIGHT en API 29) antes de cada trozo y, por encima de 0,75, descansa (máx. 3 min) hasta bajar de 0,6; la etapa «enfriando» se ve en la notificación y en el editor. Mismos cálculos, mismo resultado. · 2.9.5 IA más precisa: `Ctc.skipSilence` (igual que `align.skip_silence` de Kalena Letras 0.1.8) se aplica antes de `refineStart`: si los primeros 30 ms de la palabra están por debajo del 40 % (en dB) entre el mínimo y el pico de su tramo (≥ 15 dB de diferencia), el comienzo pasa al primer par de fotogramas de 10 ms por encima (si se mueve ≥ 60 ms; como mucho hasta 60 ms antes del final); medido con `precision.yml` de kalena-addons (antes/ahora en la misma máquina): en la canción sintética da exactamente lo mismo (allí ninguna palabra empieza en silencio; el −584 ms de «ciudad» es otro caso: la IA la empieza mientras aún suena la palabra anterior); falta medirlo con canciones reales (`ia-canciones.yml`, letras corregidas a mano como verdad). Ojo: la separación int8 cambia algo de un procesador a otro (en otra máquina «ciudad» salía a +111 ms). `Numbers` pasa las cifras a palabras antes de tokenizar (español; inglés y años a la inglesa si `isEnglish` cuenta más palabras inglesas que españolas en la letra; más de 9 cifras, dígito a dígito). «Consejos» desplegables en `AiSyncCard`. · 2.10.0 editor de letras en tres pasos (`ui/edit/LyricsEditor.kt`, estado del paso y de las líneas «dudosas» en `SongEditDialog`): Escribir (un solo campo; `LyricTiming.mergeText` conserva los tiempos de las líneas iguales por LCS y `LrcWriter.retext` las cambiadas en su sitio; LRC pegado se toma tal cual), Sincronizar (`AiSyncCard` + «Sincronizar tocando», `TapSyncScreen`: posición de `currentPositionNow()` al tocar, por líneas o palabras, `PlayerConnection.setSpeed` 0,75×/1×, «Atrás 3 s» olvida lo marcado después) y Revisar (karaoke con `Lyrics.karaokeWords`, `AiSyncResult.doubtful` = líneas con letra que la IA dejó como estaban, panel de línea en bucle desde 1 s antes hasta `lineEnd`+0,4 s; ±0,05 s o «Marcar» en la palabra o la línea con `LyricTiming.moveWord/setWordStart/startLineAt`). Pruebas: `LyricTimingTest`. Batería (2.10.0): `FileSeparationCache` (cacheDir/ia/voces, clave canción + bytes del archivo + variante, las 3 últimas, ~30 MB cada una) guarda las dos voces de la separación karaoke (16 kHz mono) y sus emisiones MMS, y `alignAudio` las reutiliza (el modelo de alineación se carga después de la separación, `by lazy`); `Cooling` también espera, sin límite, con batería < 20 % y sin cargar (sigue al enchufarlo o al pasar del 25 %); «Solo mientras se carga» (`LyricsAi.onlyWhileCharging`, preferencias `lyrics_ai`) encola el trabajo con `setRequiresCharging(true)` en vez de urgente, y la tarjeta muestra «Esperando a que pongas el móvil a cargar…». · 2.10.1 `SongEditDialog` con `decorFitsSystemWindows = false` (el diálogo a pantalla completa se colocaba bajo la barra de estado con toda la altura y se cortaba por abajo en el S26; ahora los márgenes los ponen `statusBarsPadding`/`navigationBarsPadding`); `SeekBar`: la etiqueta de calidad centrada en la barra (no entre los tiempos, cuyo ancho cambiaba cada segundo) y cifras tabulares (`tnum`). · 2.11.0 (nota de Jorge del 9-oct): `PlaylistOrderStore` (criterio, orden a mano y última escucha de cada playlist, en SharedPreferences y en las DisplayPreferences de Jellyfin «kalena-playlist-order», gana el `modified` más nuevo y la última escucha se fusiona por máximo; la escucha la apunta `PlayerConnection.onPlayContext` al reproducir una playlist); nombre con `Collator` es-ES; arrastrar con `GridReorder`/`Modifier.reorderable` (pulsación larga, `animateItem`, scroll en los bordes) en la Biblioteca y en Coche (botón «Orden» en su cabecera); `AppSettings.favorites` → `VisualPrefs.favorites` oculta corazones (`FavoriteIconButton`, reproductor, `SongRow`, menú), sección y mezcla de Inicio, filtro y pestaña de la barra, notificación (`setCustomLayout` vacío) y carpeta de Android Auto; fuente `KalenaTitleFamily` (res/font kalena_zuneki_*, 138 caracteres) con `titleStyle()`, que la usa solo si el título entero cabe; portadas animadas en la cuadrícula de Álbumes (`ModeGrid(animatedCovers)`, `Artwork(paused)` para/arranca el `Animatable` al hacer scroll, `rememberPowerSaveMode`), ficha de canción fija; nota del botón de Identificar al 73 % del círculo; en móvil Spotify al menú y título a dos líneas. · 2.12.0 «Karaoke para toda la biblioteca» (Ajustes → Letras, `LibraryLyrics` + `LibraryLyricsWorker`): fase 1 recorre todas las canciones (`songsByPlays`, más escuchadas primero) y a las que no tienen letra con tiempos les pone la de LRCLIB (`LyricsRepository.findSynced`: `/api/get` y, si no, `/api/search` con la misma duración ±2 s; una a una con 400 ms de pausa) guardada en Jellyfin con `saveLyrics(keepCopy = false)` (sin copia en «kalena-edits», que se reenvía entera en cada guardado); fase 2 opcional, la IA (`AiSongSync`, extraído de `LyricsAiWorker`) sobre las que están por líneas, solo cargando y con Wi-Fi (restricciones de WorkManager), guardando sola lo que coloca; máximo 5 h de IA cada 24 h (límite de 6 h de Android 15 para servicios en primer plano) y espera si corre la IA del editor; estado por canción en `filesDir/letras-biblioteca/estado.json` (EXACT, LINES, AI_DONE, PLAIN, NONE; sin letra se reintenta a los 30 días) y repaso diario con el móvil cargando; karaoke estimado por sílabas (grupos de vocales, 230 ms por sílaba, respiro en la puntuación); umbral de la IA medido con ia-canciones (diagnóstico aceptando todas las líneas): `MIN_LINE_CONFIDENCE_SYNCED` 0,10 con tiempos de línea (de 0,10 en adelante, error mediano de línea ~45 ms frente a ~270 ms por debajo) y `MIN_LINE_CONFIDENCE` 0,20 sin ellos; `FULL_VOICE_BELOW` 0,45 aparte (igual que antes); lo mismo en Kalena Letras 0.1.9. · 2.12.1 «Escribir» deja a la vista pegar LRC (Rubén: «me has quitado lo de añadir la letra en bruto con las marcas de tiempo»; seguía funcionando por `LyricTiming.mergeText`, pero escondido desde 2.10.0): el texto de ayuda y el del campo lo explican, al detectar tiempos pasa a vista LRC y confirma cuántas líneas los tienen, y «Siguiente: revisar» salta la sincronización. · 2.12.2 (encargo de rediseño de letras, fase 0; Rubén: «no sobrescribas letras existentes ni guardes automáticamente resultados generados»): «Karaoke para toda la biblioteca» solo rellena canciones sin ninguna letra (`LibraryLyricsRules.decide`: EXACT/KEEP/FILL/NOTHING) y valida el candidato de LRCLIB (`usable`: ≥ 3 líneas con tiempo, no todas iguales, ninguna negativa ni pasada la duración + 2 s, palabras que no acaban antes de empezar); `saveLyrics(keepCopy = false)` apunta solo que no tenía letra (`lyrics-original:` = sin letra) para que «Recuperar original» la deje sin letra; la IA solo pasa por las que rellenó Kalena y deja el resultado en `filesDir/ia/resultados` con `fromLibrary` y `base` (LRC de partida), estado `AI_PENDING`, nunca en Jellyfin; `AiSyncCard` lo indica y avisa si la letra cambió («Aplicar igualmente»); el editor abre en «Sincronizar» si hay un resultado pendiente; `Timing.MIN_LINE_CONFIDENCE(_SYNCED)` vuelven a 0,30 provisionales (kalena-addons sigue con 0,10/0,20 hasta decidir con datos). · 2.12.3 (fase 1 del encargo: medir sin cambiar la IA): `AiTimings` en `AiSyncResult.timings` (fases por `AiStopwatch` a partir de las etapas de `alignAudio`: separar la voz, alineación, segunda separación, final; carga de modelos medida en `OnnxAiModels.loadMs`; descansos de `Cooling`; memoria máxima nativa + Java muestreada cada 1 s; descarga de modelos aparte), «Detalles» y «Copiar» en `AiSyncCard`, registro `KalenaIA`; `e2e/ia_canciones.py`: `--audios` (están y qué letra tienen, sin descargar), umbral fijado por `UMBRAL` (0,30 por defecto, igual con y sin tiempos de línea), tabla de tiempos por fase, curva cobertura/precisión por umbral, canciones sin referencia por palabra (solo tiempos y cobertura) y `resultados.json`; `ia-canciones.yml` con una máquina por canción, `umbral`, `solo_audios` y los resultados como artefacto (solo cifras). Métricas: cobertura = líneas con tiempos por palabra / líneas comparables; precisión = palabras a ≤ 150 ms de la referencia / palabras comparadas. · 2.12.4 capa de datos de «Buscar letra y tiempos» (sin interfaz todavía): `data/lyrics/` con `LrclibSource` (el código de LRCLIB de `LyricsRepository` movido sin cambios: mismas peticiones, mismos resultados, comprobado comparando el código antiguo y el nuevo en 440 casos; `candidates()` nuevo para el editor), `LiriqoSource` (una petición `/v1/lyrics?title&artist&duration&debug=1`, solo título, artista y duración, sin cabeceras de Jellyfin, sin reintentos; 429/5xx/sin red/respuesta ilegible = error recuperable, nunca «sin letra»; tiempos en ms, o en s si caben en la canción), `CandidateCheck` (nivel medido en los datos: línea/palabra/sílaba; estimado si la fuente es `wordsync` o la mediana de la variación del tiempo por letra es < 0,08; tiempos rotos, otra canción u otra duración ±2 s; coincidencia con tu letra; orden: reales, misma grabación, por palabra, Apple Music, coincidencia) y `TimingTransfer` (tu texto no cambia ni un carácter: palabras comparadas sin tildes, mayúsculas ni signos, en orden; si el emparejamiento más temprano y el más tardío no coinciden, la línea se queda sin tiempo; tiempos por palabra solo si todas las palabras encajan y son reales; si no, tiempo de línea cuando su primera palabra abre una línea de la versión y encaja el 60 %; las sílabas se unen en la palabra; las versiones estimadas solo dan tiempos de línea; nunca tiempos hacia atrás) · 2.13.0 «Buscar letra y tiempos» en Editar → Letra: `LyricsSearchEntry` en «Escribir» y «Sincronizar», `LyricsSearchScreen` (encima del editor, como «Sincronizar tocando»; consulta `AppContainer.lyricsSources`, LRCLIB siempre y LiriQo solo con `liriqoLyrics`, cada uno en segundo plano; estado por proveedor con «Reintentar» si el error es recuperable; versiones en grupos «Sincronización real», «Solo texto», «Estimadas · menos fiables» y «Con tiempos rotos»; al abrir una, comparación línea a línea con la mejor otra versión, en naranja > 0,15 s; «Usar solo los tiempos» = `TimingTransfer.transfer`, «Usar también su letra…» con confirmación = `adopt`) y `LyricsSearchNote` en «Revisar» con `LyricsSearchModel.summary`. La lógica de la pantalla es pura (`LyricsSearchModel`: estados, grupos, comparación, textos) y se prueba sin Android; `LyricsSearchScreenTest` (instrumentada, proveedores falsos, capturas `sonora_lyrics_search_*`). Ajuste `liriqoLyrics` (desactivado de serie). Nada se guarda sin «Guardar»; sin cambios en reproductor, biblioteca, IA ni formato · 2.13.1 editor de canción a pantalla completa de verdad (`WholeScreenWindow`: ventana del diálogo MATCH_PARENT y, en Android 11+, `fitInsetsTypes = 0`; antes 11–10 `FLAG_LAYOUT_IN_SCREEN`; en el S26 el diálogo seguía encajado entre las barras con la altura de la pantalla y se cortaba abajo) y última palabra del karaoke sin tiempo de fin: dura lo que marca el ritmo de la línea (mediana de ms por letra de las palabras anteriores, 80 ms por letra si no hay; entre 0,25 y 1,2 s; nunca pasa de la línea siguiente) en vez de estirarse hasta la línea siguiente (`Lyrics.lastWordEnd`); sigue contando como fin supuesto (`endKnown` falso: ni nota sostenida ni pausa) · 2.13.2 el título de la canción del reproductor (`FullPlayer`) vuelve a la fuente de la app; KalenaZuneki solo en títulos de pantalla y de sección (Rubén) · 2.13.3 la última palabra de una línea con fin igual al comienzo de la línea siguiente se trata como fin desconocido (`Lyrics.karaokeWords`): es lo que pone `LrcLyricParser` de Jellyfin cuando la letra no trae etiqueta de fin; con etiqueta de fin (`…palabra<mm:ss.xx>`, como escribe `LrcWriter` si se conoce) Jellyfin conserva el fin real y se respeta · 2.13.4 `SongEditDialog`: todo el contenido (editor, «Sincronizar tocando», «Buscar letra y tiempos») dentro de un `Box` con `onScreen()`, que mide con `getLocationOnScreen` y la altura de la pantalla (`maximumWindowMetrics`) qué parte de la ventana está en pantalla y, si la ventana se sale por abajo (S26: colocada bajo la barra de estado con la altura de toda la pantalla; `WholeScreenWindow` de la 2.13.1 no bastó), le da al contenido esa altura; registro `KalenaEditor` con las medidas · 2.13.5 `KaraokeWord.glowUntilMs`: la última palabra con fin desconocido se llena al ritmo de la línea (`endMs`) pero conserva el brillo de nota sostenida (`heldAmount`) hasta la línea siguiente, como antes de la 2.13.3 (Rubén lo echó de menos) · 2.13.6 (Rubén: brillo solo en las palabras sostenidas y más cuanto más largas) sin `glowUntilMs`: el brillo (`heldAmount`) solo con fin conocido y gradual, de 0 a 0,7 s a pleno a los 3 s (antes pleno a 1,3 s), por la lentitud por letra · 2.14.0 vuelta a las letras de antes de la 2.8.0 (Rubén: «elimina todo lo que hemos hecho sobre la letra estos días y empezamos de nuevo»): fuera el editor de letras, la IA (lyricsai, ONNX Runtime), «Karaoke para toda la biblioteca», LiriQo y la búsqueda de versiones; al arrancar se cancelan sus trabajos y se borran sus modelos y datos; se queda «Editar información», el karaoke del reproductor, las letras comprobadas con Jellyfin (al día entre dispositivos) y KalenaZuneki solo en «Buscar», «Biblioteca» e «Identificar canción» · 2.14.1 portadas animadas fijas en el modo Coche (VisualPrefs.animatedCovers apagado en Coche); en Móvil y Tablet solo en Álbumes, la cabecera del álbum y la carátula del reproductor (nota de Jorge del 10-oct) · 2.14.2 portadas animadas solo donde tocan: las demás se decodifican siempre fijas (`BitmapFactoryDecoder` en `Artwork` y `ArtworkBackdrop`), porque Jellyfin devuelve el archivo original animado cuando la imagen es más pequeña que el tamaño pedido y el decodificador animado de Coil es global · 2.14.3 álbumes y singles con la regla de Rubén: todo disco es álbum salvo «- Single» / «EP» en el título (`releaseKind()` ya no cuenta canciones, porque Jellyfin solo sabe las que hay en la biblioteca); la cabecera del disco pone lo mismo (Álbum / Single / EP) · 2.15.0 fuentes: fuera KalenaZuneki (3 `.ttf`); ZunekiKalena Regular (`res/font/zuneki_kalena_regular.ttf`, sin negrita simulada) solo en el título de arriba de cada pantalla o panel con `headerStyle()` de `ui/theme/TitleFont.kt` (Buscar, Biblioteca y sus apartados, Descargas, Ajustes y sus páginas, Ecualizador, Actualizaciones, Identificar canción, Kalena Connect y Cola); un título con letras que no tiene (ø, æ, œ, ß…) queda entero con la fuente de la app · 2.16.0 letras de internet: `OnlineLyrics` (LyricsPlus V2 → Apple Music con sílabas y coros aparte en `LyricLine.background`, QQ, Musixmatch; KuGou KRC palabra a palabra; LRCLIB por líneas), solo si coinciden título y duración (± 3 s / 3 %) y `Lyrics.sameSong` con la de Jellyfin; `LyricsRepository.better()/improve()` (en pantalla y al reproducir), caché `filesDir/lyrics-online` (30 días; «nada» 3 días) y subida a Jellyfin (`POST Audio/{id}/Lyrics`, LRC por palabras de `LrcWriter`) solo si es de un nivel mejor y el usuario puede gestionar letras, una vez por canción (`OnlineEntry.savedLevel`); `Lyrics.level`/`syllables`; ajustes «Buscar letras mejores en internet» y «Guardar en Jellyfin» (sustituyen a LRCLIB); el brillo de notas largas solo con sílabas (`KaraokeText(glow)`) · 2.16.1 lo de Apple Music (LyricsPlus) cuenta como karaoke aunque venga por palabras enteras (`syllables`), la caché de internet se vuelve a pedir si es de un formato anterior (`OnlineEntry.format`, `ONLINE_FORMAT` = 2) y el brillo va por palabra entera (`wholeWords`, las sílabas juntas), desde 0,25 s y pleno a 0,85 s, sin el factor por letra (antes 0,7–3 s y lento por letra); LyricsPlus se pide hasta de 3 formas (título tal cual, con el otro apóstrofo ’/', duración con decimales) hasta dar con karaoke, porque su respuesta cambia según eso (visto con «Ain't In LA» de ADÉLA: Apple, QQ o solo texto) · 2.16.2 créditos fuera de todas las letras (`Lyrics.withoutCredits()`/`isCredit`: líneas que empiezan como un crédito —Produced by, Written by, Letra, 作词…— y llevan dos puntos), en Jellyfin, internet y copias del móvil (`ONLINE_FORMAT` = 3); «Editar letra» (`LyricsEditDialog`, para quien puede gestionar letras; no en Coche): borrar líneas y corregir texto (`LrcWriter.retext` mantiene los tiempos de las palabras si hay las mismas), `LyricsRepository.saveEdited()` sube el LRC con `[by:Kalena · editada]` (`Lyrics.edited`, leído de `Metadata.By`) y las letras editadas nunca se cambian por las de internet; en este móvil se guardan con sus sílabas · 2.17.0 páginas de artista y álbum como Apple Music (logo, foto fundida con su color, página teñida; AppleLooks lee las páginas públicas de Apple Music), «Fotos y logos de Apple Music» para administradores (ArtistPhotos sube Primary, Backdrop y Logo a Jellyfin) y coros en el karaoke · 2.17.1 coros: botón «Coro» en Editar letra; LrcWriter los escribe como línea entre paréntesis tras la suya y Lyrics.withBackgroundLines (cleaned) los vuelve a juntar al leer · 2.17.2 SongRow toma el color de la página teñida (parámetro background) y UpdateManager reintenta con la última versión si la descarga falla · 2.17.3 DetailHero(fullBleed) calca la página de álbum de Apple Music 2026 (portada 0,78:1 fundida, textos y botones centrados encima, RoundAction, notas plegadas, barra al bajar; solo móvil) y pageTone más claro (V 0,32) · 2.17.4 «Mantener al día con Apple Music»: ArtistPhotos recuerda lo que subió (filesDir/apple-uploads: url de Apple + etiqueta de Jellyfin) y solo vuelve a subir si falta, si Apple lo cambió o si otro lo sustituyó; ArtistPhotosWorker semanal (Wi-Fi) y syncOne al abrir un artista (administradores); todos los artistas (LibraryRepository.artistsWithMusic), los secundarios reconocidos por sus canciones (lookup entity=song) o, si Apple solo tiene uno con ese nombre y no es corto, por el nombre · 2.17.5 withMainArtist (Mappers): el artista del álbum delante cuando la canción no lo trae (no en «Varios artistas»); e2e/diag_artistas.py, diagnóstico de solo lectura del Jellyfin real (solo cifras) · 2.18.0 Kalena en el reloj, fase 1 (módulo :wear, misma identidad y firma; habla con el móvil por Wear Data Layer: WearBridgeService responde a /kalena/*, protocolo compartido en wearlink/; se publica aparte como Kalena-Reloj-X.apk sin bloquear el del móvil), temporizador de apagado (SleepTimer, compartido con el reloj) y animación de entrada nueva (opción E: logo en tres piezas, sin salto con la pantalla de arranque de Android) · 2.19.0 nota de Jorge del 12 de octubre: barra inferior de Móvil con la opción F (`CollapsingTabBar`, cambio temporizado de 520 ms en tres pasos), ZunekiKalena en nombres y títulos (`nameStyle`), Identificar canción sin flecha ni píldora, sombra de dos capas en el logo de las portadas (`CoverLogo`), valor de Ajustes debajo (`SettingClick`), franja tras los botones de Android (`WindowInsets.tappableElement`), artistas con una ficha por biblioteca en Jellyfin (si da 404, la del mismo nombre que se puede abrir: `openableArtist`) y reloj 1.1.0 (portadas, ficha de playlist por páginas, progreso, volumen con el bisel, pantalla limpia; rutas `/kalena/playlist` y `/kalena/cover`) · 2.20.0 letras como Apple Music (medido en las grabaciones de Apple Music de Rubén del 12 de octubre, sin otras referencias): relleno con borde suave de 0,8 em que adelanta un 40 %, lo no cantado al 34 % y 0,055 em más abajo, cada palabra sube como bloque (400–700 ms); palabra sostenida (desde 650 ms, plena a 1,35 s): crece un 10 % desde su línea base (en el 27 % de la nota, máx. 1,6 s) y sus letras cantadas toman un halo blanco (en el 45 % de la nota, máx. 3 s), y ambos se asientan en el 30 % de la nota (0,5–1,8 s); cambio de línea en cascada (`LineCascade`, 500 ms con frenada larga + 35 ms por línea); la línea activa a 24 dp del borde (`ACTIVE_LINE_TOP`) con desvanecido arriba de 40 dp, escala 1,02 desde la izquierda, separación 16 dp; tamaño 35 sp en «Normal» (`baseSizeFor`, antes 26; sin tiempos 27, antes 20); profundidad por distancia en líneas mostradas (`depthAlpha` 0,34 × 0,8^(d−1); sin desenfoque por decisión de Rubén); coros siempre con la fuente pequeña (`lyricsStyle(secondary)`); una línea con la última palabra aún sostenida sigue encendida con la siguiente y la vista la espera (`Lyrics.sungEnds`, `Lyrics.heldFrom`, máx. 2 atrás); solo el dedo (`DragInteraction`) cuenta como lectura propia: 4 s después vuelve (antes `isScrollInProgress` también contaba el desplazamiento automático); fuente de las letras Inter (OFL, `docs/licencias/Inter-OFL.txt`; `lyricsStyle` en `ui/theme/LyricsFont.kt`): Inter Display (Bold/ExtraBold) desde 20 sp e Inter (Bold) por debajo, sin espaciado extra; la letra grande de Apple coincide con Inter Display ExtraBold en ancho y altura de mayúsculas; Ajustes → Letras → «Tipografía de las letras» (`LyricsFontSetting`, independiente de la «Tipografía» de Apariencia: carpetas `fonts/lyrics` y `fonts/custom` separadas) cambia cada una por un archivo del móvil (`LyricsFontStore`: `filesDir/fonts/lyrics/{grande|pequena}.{ttf|otf}` + `.name`, validado con `Typeface.Builder`, máx. 30 MB; `LocalLyricsFamilies` desde `SonoraRoot`; un archivo sirve para Bold y ExtraBold, sin negrita sintética) · 2.21.0 reloj 1.2.0 (nota de Jorge del 12-oct): una sola pantalla continua (`MainScreen`: `LazyColumn` con `rotaryScrollable` y `PositionIndicator`; carátula de alto pantalla − 26 dp, controles, Buscar y playlists; vuelve arriba al abrir (`onNewIntent`) o al reproducir desde ficha o resultado), hora sobre la carátula con color de la portada y contraste mínimo 3,5 (`ClockColor`, probado en `ClockColorTest`) y sombra en dos capas (2/28 y 7/28), volumen por botón (`VolumeScreen`, se cierra a los 3,5 s), icono en la esfera con actividad en curso (`NowPlayingIcon` con `androidx.wear:wear-ongoing`; el móvil avisa con `WearPaths.NOW_PLAYING` desde `PlaybackService` vía `WearNowPlayingNotifier`, capacidad `kalena_watch`; permiso de notificaciones pedido una vez) e icono de la app en #3D7F7E con el logo oficial al 55 % del círculo; quitados la pantalla limpia, el doble toque y el volumen con el bisel · 2.22.0 letras comparadas lado a lado con Apple Music (grabaciones del 13-oct, mismo móvil): crecimiento limitado por el hueco con las palabras vecinas (`maxGrow`, `SWELL_GAP_SHARE` 0,35 por lado), halo `HALO_RADIUS` 0,07 de la altura de línea (antes 0,5: Apple se apaga a ~14 px), `FILL_SOFTNESS` 0,45 (borde de 50–58 px en Apple), `LIFT` 0,045, letra 33 sp Bold con interlineado 1,3 (trazo/altura de mayúscula de Apple = Bold; misma altura de mayúscula), sin margen izquierdo (alineada con la portada) y cambio de línea con `CubicBezierEasing(0.33, 0, 0.22, 1)` en 400 ms (ajustada a la curva de Apple a 60 fps); LyricsPlus también sin duración (`lyricsPlusVariants`: con duración, sin ella, con el otro apóstrofo y con decimales), porque rechaza archivos unos segundos más largos que la versión de Apple (Midnight Sun: 193 s frente a 189,9 s; caía a KuGou); `ONLINE_FORMAT` 4 para volver a buscar lo guardado; siempre la de Apple (`Lyrics.appleTimed`, `Lyrics.preference`: Apple con tiempos por encima de cualquier nivel; en `better()` sustituye a otra versión de la misma canción aunque tenga igual o mejor nivel y se guarda en Jellyfin una vez, marcada con `savedLevel`; nunca las editadas); respaldo de Apple: `appleViaPaxSenix` (búsqueda de iTunes `itunes.apple.com/search`, España y luego EE. UU., `pickAppleTrack` por título, artista y duración; letra en `lyrics.paxsenix.org/apple-music/lyrics?id=`, sin clave, un reintento si falla; `parsePaxSenixApple`: `part` une sílabas, `backgroundText` coros), solo cuando LyricsPlus no dio el karaoke de Apple; después, si no hay versión de Apple con tiempos ni otra por sílabas, AMLL TTML DB (`amllTtmlDb`: `raw.githubusercontent.com/amll-dev/amll-ttml-db/main/am-lyrics/<id de Apple>.ttml`, mismo id de iTunes; `parseTtml` lee TTML con `DocumentBuilder`: `span` por sílaba, espacio entre palabras, `x-bg` coros, sin traducciones ni romanizaciones; solo datos, ningún código de AMLL); «Versión de la letra» (`LyricsVersionsSheet` desde `SongActions`): `OnlineLyrics.all` pide a la vez todas las fuentes, `LyricsRepository.versions/choose/chooseAutomatic`; la elegida se guarda como editada (`saveEdited`, marca de Jellyfin) o, sin permiso, solo en el móvil (`OnlineEntry` editada); `revision` hace que letra y vista previa se recarguen; fondo de la letra `LyricsBackdrop` (portada de 96 px desenfocada 70 dp, saturación 1,25, oscurecida 0,32, dos copias girando en sentidos opuestos 90 s / 120 s; quieta con «Reducir movimiento»; solo con «Portada desenfocada»); con la letra abierta no hay `TopBar`: `MiniHeader` con favorito y «⋮» y el gesto de cerrar; página de artista con aspecto de Apple: logo centrado y debajo `HeroRoundButton` (aleatorio), `HeroPlayButton` (76 dp, color del logo con `rememberLogoColor`/`logoColor`: media de los píxeles visibles de una copia de 96 px; sin logo `keyTone` o blanco) y `HeroRoundButton` con `FavoriteIcon` (antes el corazón iba en `topActions`) · 2.23.0 reloj 1.2.1 (nota de Jorge del 12-oct, tarde): barra inferior — `AppNavigator.openTab` quita antes y después de cambiar de pestaña las páginas abiertas encima (`dropPages`, `isPage`: Identificar, Perfil, Ajustes, Actualizaciones, Ecualizador), que se guardaban en el estado de la pestaña con `saveState` y volvían al restaurarla; `openPage` vuelve a una página ya abierta en vez de apilar otra; Ajustes y sus subpantallas sin barra ni minirreproductor (`onProfile = !miniAllowed` en `MainScaffold`, hueco inferior `barSpace` animado, sin animación con «Reducir movimiento»); `TabBarCollapse` sigue al dedo (`progress` proporcional a lo desplazado sobre `distancePx`, al soltar `onPostFling` → `settle()` con muelle `spring(0.9, StiffnessMediumLow)` hacia donde iba o al extremo más cercano; con «Reducir movimiento» salto directo); login con la marca fuera del `verticalScroll` (`BoxWithConstraints`, logo al 14 % del alto libre entre 36 y 112 dp, nombre y hueco en proporción, 16 dp bajo la barra de estado); toda la app en ZunekiKalena (`FontChoice.ZUNEKI` predeterminada, clave nueva `app_font` para pasar a todos una vez; `ZunekiFamily`: Regular en todos los pesos desde 400, sin negrita sintetizada, y Light de Kalena Zuneki 1.000 en 100–300; `zunekiTypography`: todo a 400 y títulos +1 sp; textos `textSecondary`/`textTertiary` con `fontWeight = Sonora.lightWeight` o `Sonora.lightFor(texto)`, que usa la Regular si el texto lleva letras que la Light no tiene: àâãäåçèêëìîïòôõöùûýÿ, ºª…; `LocalLightSecondary` falso en Coche; contadores en Regular, cuyas cifras son todas de 620 unidades; las letras siguen con `lyricsStyle`; reloj con `Typography(defaultFontFamily)` solo Regular). Licencia de ZunekiKalena sin confirmar (los archivos no traen ninguna) · 2.23.1 letras sin corte a la izquierda: la capa `Offscreen` del difuminado superior de `LyricsView` recortaba lo que salía de la lista (halo y crecimiento de la primera letra, la «f» de «faster» en el vídeo de Rubén del 12-oct); la lista se mide `SIDE_BLEED` (20 dp) más ancha por cada lado (`bleedSideways`) y su `contentPadding` lo compensa, así el texto no se mueve; interruptor `kalenaFontEverywhere` (clave `kalena_font_everywhere`, encendido por defecto): apagado, `SonoraRoot` usa `fontFamilyFor(font)` en lugar de `ZunekiFamily`, sin Light ni tipografía de Zuneki, y `nameStyle` devuelve el estilo tal cual (`KalenaNames.inZuneki`, estado que pone `SonoraRoot` con `SideEffect`); `headerStyle` sigue siempre con ZunekiKalena; Coche no hace caso del interruptor (`kalenaEverywhere = kalenaFontEverywhere || carMode`); `FontChoice.ZUNEKI` quitado y la tipografía vuelve a la clave `font`, así reaparece la elegida antes · 2.24.0 (vídeo de Apple Music de Rubén del 12-oct): portada animada a pantalla completa en el reproductor de Móvil en vertical con el panel cerrado (`FullScreenCover`: `Artwork` XL recortada, sin esquinas, con sombra arriba y degradado abajo; `rememberAnimatedCoverUrl`, sacado de `Artwork`, decide si la portada se mueve con las mismas condiciones; el cuadrado de `ArtworkView` queda invisible con `hidden` para tocar, deslizar y servir de destino a la animación de apertura; sin vista previa de la letra en ese modo); `GoToSheet` al tocar el título (`NowPlayingInfo` y `MiniHeader`): «Ir al artista» por cada artista con id (foto redonda con iniciales de respaldo) e «Ir al álbum»; sin ninguno, «Ver canción»; página de artista: la sección de canciones siempre «Canciones» y sin subtítulo, y «Artistas similares» sin subtítulo en columnas de 4 (`SONGS_PER_COLUMN`) en un `LazyRow` con `rememberSnapFlingBehavior`, filas compactas con «artista · año», 20 canciones (`TOP_SONGS` en `LibraryRepository.artist`, antes 10), cada columna del ancho menos 56 dp (`NEXT_COLUMN_PEEK`) para que asome la siguiente, y sin acciones de deslizar en esas filas (`ArtistHero` sigue 1:1) y recuento en singular («1 álbum», «1 single o EP») con `pluralEs`; coros como Apple Music (vídeos de Rubén del 13-oct): `Lyrics.unwrapBackground` quita los paréntesis que los rodean solo al mostrarlos y mueve con ellos las posiciones del karaoke (lo guardado no cambia: `LrcWriter` los sigue escribiendo entre paréntesis), `BACKGROUND_SIZE` 0,65 de la línea en Inter SemiBold (`inter_semibold.ttf` añadida, misma licencia OFL; `lyricsStyle` la usa para `secondary` cuando se pide SemiBold) e interlineado 1,3, `BACKGROUND_GAP` 14 dp y `BACKGROUND_AFTER` 4 dp (antes 4 dp, 0,68 y Bold), apagado 0,28 y encendido 0,47 de blanco (`BACKGROUND_DIM`/`BACKGROUND_LIT`, medidos en el vídeo de Apple Music sobre el fondo; antes 0,32/0,85), y al aparecer se abre el hueco en 350 ms y el texto entra 150 ms después · 2.24.1 portada animada a pantalla completa: arriba a todo el ancho con alto `min(ancho × 1,2, 62 % del alto)` (`FULL_COVER_RATIO`, `FULL_COVER_SHARE`, medidos en Apple Music), nítida hasta el 72 % (`FULL_COVER_FADE_FROM`) y luego desvanecida con una máscara `DstIn` sobre un fondo casi negro (`colors.dark` al 75 % hacia el negro) (antes recortada a toda la pantalla: demasiado zoom); `rememberAnimatedCoverUrl` se llama siempre en `FullPlayer` (antes solo con el panel cerrado, y al volver de la letra empezaba en null: asomaba la portada pequeña) y parte de `AnimatedCovers.knownAnimatedUrl`, lo ya sabido, para no parpadear al cambiar de canción; `PlayerMorph.fullArtFades` (lo pone `ArtworkView` con `hidden`; `MiniHeader` lo quita): la portada que viaja desde el minirreproductor se desvanece en la segunda mitad del recorrido en lugar de entregar al cuadrado invisible; columnas de «Canciones» del artista como mucho de 420 dp (`MAX_COLUMN_WIDTH`) para Tablet y horizontal; «Canciones» del artista en `HorizontalPager` con `PageSize.Fixed` (una columna por gesto; antes `LazyRow` con `rememberSnapFlingBehavior`, que con un gesto fuerte saltaba varias), filas `SongRow(bare = true)` sin duración, corazón ni descargado, y `HorizontalDivider` de 0,5 dp desde el texto (74 dp) entre filas · 2.24.2 fondo bajo la portada animada a pantalla completa = color del borde inferior de la portada (`rememberBottomEdgeColor`: media del 6 % de abajo de la imagen de 160 px, solo la parte central que se ve, 1/1,2 del ancho; `readableUnderWhite` lo oscurece solo si pasa de luminancia 0,3, para el texto blanco; probado en `CoverEdgeTest` con los cuatro colores medidos en Apple Music: azul, casi negro, verde azulado y rosa), en lugar de `colors.dark` casi negro para todas; mientras la portada se mueve, `rememberLiveBottomEdgeColor` vuelve a leer ese borde en el fotograma actual en cada fotograma de pantalla (`withFrameNanos`) (dibuja la franja central de abajo de una copia propia de la animación a 64 px, cargada aparte y arrancada cuando `Artwork` avisa con `onAnimated` de que la de pantalla empieza, en un bitmap de 24×4 y hace la media con `averageOpaque`; nunca dibuja la de pantalla, que podría saltarse fotogramas), sin suavizar (devuelve un `State` que solo lee el `drawBehind` del fondo, así no recompone la pantalla en cada fotograma; solo el color quieto de una canción nueva entra en 600 ms); si no se puede dibujar, se queda el color de la imagen quieta; página de artista según la captura de Apple Music de Rubén (13-oct): `ArtistHero` en Móvil a `HERO_TALL` 1,24 (máx. 720 dp) con degradado transparente hasta el 58 % y página al 55 % en el 80 %, `HeroPlayButton` blanco de 72 dp con triángulo negro (ya no del color del logo), `HeroRoundButton` de 48 dp y 24 dp entre botones; el logo pegado a los botones (16 dp) y sin el recuento de álbumes en medio, así su centro queda al ~72 % del alto de la foto (Apple ~74 %) y no tapa la cara; `LatestSongCard` con la canción del artista añadida la última (`ArtistDetail.latest`: canciones del artista por `DateCreated` descendente, 1; sin fecha, Rubén la quitó), tocar abre el álbum y el play pequeño la pone; Tablet: `ArtistHero` a `WIDE_HERO_RATIO` 2:1 (antes 16:7, máx. 560 dp) y recorte con `BiasAlignment(0, -0,6)` (`WIDE_KEEP_TOP`, nuevo parámetro `alignment` de `Artwork`) para conservar la parte de arriba; `LatestCards`: la canción añadida la última y el álbum añadido el último (`ArtistDetail.latestAlbum`: álbumes del artista por `DateCreated` descendente, 20, el primero que `releaseKind()` da como álbum; su play carga `albumSongs` con contexto ALBUM), dos `LatestCard` iguales, en tablet en una `Row` con `weight(1f)`, 12 dp entre ellos y 20 dp a los lados (misma altura con `IntrinsicSize.Min`); en móvil en un `HorizontalPager` de páginas fijas (ancho menos 20 dp y 34 dp del siguiente asomando, 10 dp entre ellas, 112 dp de alto) · 2.25.0 reloj 1.3.0 (nota de Jorge): el móvil empuja el estado (`WearStatePusher`: en cuanto cambian canción, reproducción, aleatorio, repetir, favorito, temporizador o volumen —`WearVolumeWatcher`, `VOLUME_CHANGED_ACTION`—, 120 ms después, `MessageClient.sendMessage` a `/kalena/statenow` con el `WearState` entero, solo si cambió algo que el reloj enseña; nodos del reloj guardados 60 s), arrancado y parado con `PlaybackService`; el estado se arma en `WearStates.build` (también para las respuestas), con `volumeStep`/`volumeMax` (pasos del propio Android, para los topes exactos), `output` (nombre del altavoz o auriculares Bluetooth: `getAudioDevicesForAttributes` en Android 13+, si no el primer A2DP/BLE) y `last` (`WearLast`: la canción de la cola guardada por `QueuePersistence` cuando no hay nada cargado); nuevas órdenes `SEEK` (`WearControl.positionMs`) y `RESUME` (conecta el reproductor, espera a que cargue la cola guardada, comprueba el servidor con `awaitConnected` y le da a play; si no arranca en 5 s, «Abre Kalena en el móvil»); carátulas del reloj siempre quietas (`stillJpeg`: si `AnimatedCovers` dice que es animada, se reproduce el original 1,5 s dibujándolo en un bitmap y se toma ese fotograma, más tarde si está casi negro; si no, `BitmapFactoryDecoder`); en el reloj, `NowPlayingListener` recibe `/kalena/statenow` → `LiveState` (para la pantalla) y `LastSong` (última canción y su carátula en archivos propios del reloj); `WatchUi.last` muestra la última canción en pausa (play = `RESUME`; anterior, siguiente, cola y favorito apagados); `SnapToCoverOrControls` encaja al parar en 0 o en los controles centrados: con el dedo el más cercano, con el bisel el siguiente en el sentido del giro (`onPreRotaryScrollEvent`; si no, un clic del bisel nunca pasaba de la mitad y volvía siempre a la carátula) (280 ms, sin animación con «Reducir movimiento», `ANIMATOR_DURATION_SCALE` 0); los estados empujados guardados de antes de abrir Kalena solo se usan si tienen menos de 10 s (`LiveState.FRESH_MS`); carátula a toda la pantalla con el título al 10 % del alto desde abajo y márgenes del círculo (`sideInset`); `SeekRing` (zona de 31 a 44 dp de radio, gesto consumido para no desplazar, salto al soltar, `TextHandleMove` cada 10 s, acciones de accesibilidad ±10 s, sin duración no se arrastra); volumen sin número, arco animado 220 ms, icono por nivel (`volumeIconFor`), − y + apagados en los topes; `ClockColor` pide contraste 6 sobre fondos claros (luminancia ≥ 0,45); Buscar abre el teclado (`RemoteInputIntentHelper`) y guarda 5 búsquedas recientes (`RecentSearches`); barras de «sonando» en la segunda línea de `ItemRow`; estado pedido cada 5 s en vez de 3 (el resto llega empujado); pulsación propia en toda la app (`KalenaPress`, `IndicationNodeFactory` dado como `LocalIndication` en el tema: escala 0,96 y opacidad −28 % mientras se pulsa, 90 ms al entrar y muelle 0,55/700 al soltar, sin escala con «Reducir movimiento»), el ripple de Material apagado (`LocalRippleConfiguration` a null) y sus botones, menús, chips y pestañas sustituidos por los de `PressableMaterial.kt` (mismos nombres y parámetros, con `Modifier.indication`), salvo los que ya llevaban `pressScale`, que siguen con el de Material sin ripple; `FullScreenCover` también con portadas fijas (`fullCover` = móvil en vertical, sin panel, con portada y animada o sin vinilo `ArtworkMotion.SPIN`); con ella no hay vista previa de letra · 2.26.0 Sonando (solo Móvil) en tres capas: color sólido (`CoverBackdrop.solidColour`: grupo dominante del cuarto inferior, saturación ×1,2 ≤ 0,85, luminosidad 0,10–0,55, contraste con blanco ≥ 4,5:1, `animateColorAsState` 600 ms), portada desenfocada (copia de 48 px con 3 pasadas de box blur, reescalada bilineal, alineada con la nítida y continuada por su reflejo hasta el 80 %, opaca hasta el 62 %) y portada nítida (todo el ancho, ampliada solo hasta el 50 %, opaca hasta el 48 %, fundida al 60 % o a su borde); animadas: fotograma pequeño cada 450 ms fuera del hilo principal y fundido entre desenfoques; título al 60 % (`TITLE_AT`) y controles centrados con pesos, subiendo el título de 16 en 16 dp si los huecos bajan de 12 dp; sin RenderEffect. ZunekiKalena solo en cabeceras (`headerStyle`) y nombres de playlist sobre la carátula (`overCoverStyle`, palabras sin partir), fuera «ZunekiKalena en toda la app» (clave borrada) y su Light; reloj 1.4.0: pantalla de artista (`/kalena/artist`, `artistSongsNewestFirst`, `WearPlayRequest.newestFirst`), `FitText` (títulos sin partir), `fitRound` (listas que se estrechan en el borde redondo), carátulas animadas con tiempo máximo, caché y otra imagen fija del álbum · 2.26.1 Sonando en dos capas (nota de Jorge, Samsung Music): fondo ambiental (`CoverBackdrop`: la carátula entera a 48 px con 3 pasadas de box blur, reducida a 10 px y ampliada con filtrado alto a toda la pantalla, centrada; negro encima con `ambientDim`, que mira la mancha más clara de la mitad inferior para dar 4,5:1 al texto blanco, entre 0,3 y 0,85) y carátula nítida a todo el ancho (ampliada solo hasta el 50 %), opaca hasta el 55 % de su alto y transparente en su borde inferior; fundido de 600 ms entre fondos; fuera la capa intermedia, el color sólido y la sombra del título · 2.27.0: Sonando en Móvil con la portada vertical: `TallCovers` busca entre los «Fondo» (Backdrop) del álbum uno animado y vertical (`AnimatedCovers.sizeOf` lee ancho y alto de los primeros bytes del WebP/GIF) y `FullScreenCover` lo usa con el fundido de Apple (50 %→75 % de la pantalla); `fullCover` vuelve a ser solo para portadas animadas (las fijas, el reproductor de antes de la 2.25.0). · 2.28.0 (reloj 1.5.0): páginas de listas una a la vez (`pageJob`) y `mergePage` por posición y por id; listas del puente sin repetidos (`distinctBy { it.id }`); `/kalena/album` y `/kalena/queue` con `WearItem.track/disc/queueIndex` y `WearAction.SKIP_TO`; `WearStatePusher` con `NodeClient.connectedNodes`, sin guardar listas vacías y con reintento; carátula del reloj en su propia corrutina con `ArtCache` en disco y `WearState.artColor` mientras llega; primer fotograma no negro (`firstFrame`) con caché en disco en el móvil (`wear_art`); `NO_BRIDGING` en el reloj y el icono nuevo en la actividad en curso; `fitRound` con escala uniforme; `forKalenaFont` (quita caracteres de formato y aplica NFKC si la fuente no los tiene). · 2.28.1: con portada vertical, la capa de abajo de `FullScreenCover` es `CoverBackdrop.strip` (12 partes del 8 % inferior de la portada, difuminadas, que bajan fundiéndose en `edge` hasta el 80 % de la pantalla; `edgeStrip`/`edgeColor`, oscurecidas solo hasta 4,5:1 con blanco), recalculada cada `TALL_FRAME_EVERY_MS` (100 ms) con fundido de 120 ms. · 2.29.0: botón «Subir archivo de letra (.lrc)» en la cabecera de `LyricsEditDialog` (`OpenDocument`, máx. 512 KB, UTF-8): `LrcParser.fromFile` (LRC por línea/palabra o texto plano) y `LyricsRepository.saveFile` → `saveEdited` (sube a Jellyfin con `POST /Audio/{id}/Lyrics`, marcada como editada). · 2.29.1: «Tipografía de las letras» abre el selector con `*/*` (Android asigna a .otf `application/vnd.oasis.opendocument.formula-template`) y `LyricsFontStore.fontKind` reconoce la fuente por sus 4 primeros bytes (OTTO / 0x00010000 / true / ttcf); `import` ya no borra su propio `slot.incoming` al quitar la fuente anterior (por eso fallaba siempre). · 2.30.0: `QualityTag` (píldora de 24 dp, relleno 7 % y borde 22 %, cuadradito de 16 dp: `ic_hires_audio` oficial / disco / `tagChip`; logo Hi-Res oficial —SVG de Wikipedia pasado a PNG 192 px en drawable-nodpi— + `AudioQualityFormatter.tagText`/`tagIsHiRes`) en lugar de `QualityBadge` en el reproductor; `drawClassic` 5→12 dp sin punto y con brillo (3 copias más anchas, 35 %); tiempos del `SeekBar` a blanco al arrastrar; logo de Dolby Atmos con `atmosTint` (blanco, negro si la luminancia del fondo > 0,5) en `QualityTag` y `QualityBadge`. · 2.31.0: `LyricsBackdrop` también detrás de la portada fija en Móvil (`stillCover`: Móvil vertical, con portada, sin animada ni vertical), con el fondo «Difuminado» y `dynamicBackground`, a `PLAYER_SPEED` (2,5×). · 2.31.1: `QualityBadge` sustituido por `QualityPill`/`QualityTag`/`AtmosTag` (color `content`) en álbum (`AlbumQuality.file/allHiRes/allLossless`), canción, `QualitySheet` y `OfflineBadge`; `QualitySheet` sin la sección «Reproducción»; «Calidad mixta» con `MixedQualitySheet` (`AlbumDetail.songFiles`); `ArtistHero` en tablet sin `EdgeSides`: la foto entera se funde en el color de la página (`EDGE_FADE` 22 %, smoothstep); brillo `drawGlow` (4 dp, 8 capas) también en `drawCapsule`; `ArtistLinks` sin subrayado al pulsar; `PlayerSidePanel` = `FullPlayer(docked = DockedPanel(...))` con `LocalDockedPanel` y `LayoutClass.COMPACT` (sin BackHandler ni statusBars; portada reporta `morph.panelArt`; deslizar 96 dp cierra; sin cola, `showQueue`); `LyricsBackdrop` también en la tablet a pantalla completa (`tabletFull`), donde `ArtworkView(animate = false)`. · 2.31.1 (cont.): portada fija propia = la «Miniatura» (Thumb) del álbum: `ArtworkRef.stillTag` + `still()`; `ItemQuery.images()` pide también Thumb; álbumes de `ImageTags.Thumb`, canciones de `ParentThumbItemId/ParentThumbImageTag` solo si es el propio álbum (sin ella Jellyfin hereda la del artista); `Artwork` (sin animación), `OfflineArtwork`, `ArtworkProvider.uriFor` (notificación y Auto) y `WearStates.makeStill`/`artKey` usan `still()` · 2.31.1 (cont.): `ArtistHero` en Móvil con el logo al pie de la foto (`PHONE_LOGO_BOTTOM` 8 dp) y los botones debajo de la foto; Tablet sin cambios · 2.31.1 (cont.): fondo de álbum y artista = `pageTone(ArtworkColors.tone)`; `tone` = `pickTone` (muestra de Palette con más población × (0,15 + croma)); artista: de la foto mostrada (`heroApplePicture`/`heroJellyfinPicture`, la de Apple a 96 px con `rememberUrlColors`), el `bgColor` de Apple solo hasta leerla; álbum: de su portada fija (`still()`), sin pedir ya el aspecto de Apple; quitado `pageTone(hex, fallback)` · 2.31.2 `TopBar` del reproductor: hueco de 48 dp a la derecha cuando hay `onToggleView` (Tablet) para centrar «Reproduciendo desde»; `ItemsPagingSource` descarta los ids ya cargados en esa lista (con `RANDOM` las páginas se repetían y una clave repetida en Lazy* cierra la app); `ArtistLook.wideVideo` (`AppleVideo`: HLS `motionArtistWide16x9`/`Fullscreen16x9` de `wideVideoArtwork` + `previewFrame`), clave de caché `artist2.2` (`FIELDS`); `HeroVideo` en la cabecera de Tablet: ExoPlayer propio, mudo, sin pista de audio ni foco, `REPEAT_MODE_ONE`, `TextureView` 16:9 colocada como la foto, pausa en ON_STOP y se libera al salir; `AppSettings.artistVideoPhone` (apagado) + `ArtistLook.squareVideo` (`videoArtwork`/`motionArtistSquare1x1`), `heroVideo(look, wide, phoneVideo)` · 2.31.3 minirreproductor: la línea de progreso recta sin `padding(bottom = 3.dp)`, pegada al borde inferior (se probó por el contorno curvo y se descartó) · 2.31.4 cabecera de artista en Tablet (foto entera): lados lisos con `sideColours` (media del 5 % exterior de cada lado, 70 % superior, copia de 96 px) en vez del color de página · 2.31.5 `TopBar`: sin hueco a la derecha; el título se desplaza `TITLE_SHIFT` (24 dp) a la izquierda con todo el ancho, etiqueta en una línea, nombre con 24 dp de margen y el botón de ampliar con `zIndex` encima · 2.31.6 «Reiniciar reproducciones» (`PlaysReset`): canciones con `IsPlayed` o `PlayCount` > 0 → `DELETE UserPlayedItems/{id}` (Jellyfin pone `PlayCount` a 0), 6 a la vez; luego `ListeningLogSync.resetEverywhere` (marca `resetAt` en el índice `kalena-listen-index`, vacía los meses compartidos de cada dispositivo desde 2025-01 y `ListeningLog.clearBefore`); los demás dispositivos borran lo anterior en `flush` y `year` lo filtra; botón oculto con `AppSettings.playsResetDone` o si el índice tiene `resetAt`; mover canciones de playlist: `PlaylistRepository.reorder` + `PlaylistMoves` (simula cómo mueve cada Jellyfin: 10.11+ `CURRENT`, 10.10 posterior `PRIOR_PLUS_ONE` con fallos, 10.9/10.10.0 `PLAIN`; elige el modelo por `System/Info/Public`, hasta dos movimientos, relee el orden y prueba el siguiente modelo si no cuadra; un movimiento a la vez con `Mutex`); `AppSettings.immersiveMode` («Modo inmersivo», apagado): con él `ArtistHero(immersive)` (vídeo, logo al pie en Móvil, lados `sideColours` en Tablet) y color de página por `ArtworkColors.tone` en artista y álbum; sin él, `pageTone(bgColor de Apple, dominant)` y la cabecera de la 2.31.1 (vuelve `pageTone(hex, fallback)` y la búsqueda del aspecto de álbum en Apple); «Estilo del reproductor» `AppSettings.playerStyle` (`PlayerStyle.IMMERSIVE` = «Kalena inmersivo», de serie / `GALAXY` = «Modo soso», clave `player_style`, tarjetas con miniatura en `PlayerStyleSetting`): `GalaxyBackdrop` (`ui/theme`, fondo `GalaxyBlack` y tres degradados radiales con los colores `ArtworkColors.glows` = `glowColours` de la paleta: los de más presencia y color, separados ≥ 28° de tono, saturación ≤ 0,62 y valor 0,42–0,72; sin color, `GalaxyNeutral`); posiciones de los lienzos de Jorge en `GalaxyLayout` (PHONE, TABLET, PAGE, PAGE_WIDE), movimiento `glowAt` con ciclos de 13/17/21 s ida y vuelta, redibujado cada 66 ms y nada con «Reducir movimiento»; en `FullPlayer` (no Coche) sustituye el fondo con `Crossfade` y deja la portada en su tarjeta; en `DetailHero(galaxy)` y `ArtistHero(galaxy)` (`GalaxyArtistHero`: foto en círculo de 220 dp con sombra, logo y botones) los brillos quietos se funden en 60 dp hasta el borde superior de los botones (medido con `onGloballyPositioned`) y la página es `GalaxyBlack` · 2.31.7 `Artwork`: lista de candidatas (animada, archivo local, `OfflineArtwork`, `still()`, Primary) y `onError` pasa a la siguiente; si fallan todas, un reintento desde las del servidor a los 4 s (`ARTWORK_RETRY_MS`); sin portada (icono por defecto `MusicNote`): `NO_COVER_GRAPHITE` + `kalena_logo_white` al 28 %, borde blanco 6 %; `PlayerStyle.GALAXY` = «Kalena Galaxy»; «Separar colaboraciones» (`data/library/CollaborationSplitter` + `Collaborations`, solo administradores): lee `Library/VirtualFolders` (bibliotecas `music`), busca en `/Artists` los nombres con algún delimitador (los de Jellyfin `/ | ; \\` y la coma), propone «un solo artista» los conocidos («Tyler, The Creator»…) y los de la lista blanca; al confirmar guarda en `Library/VirtualFolders/LibraryOptions` las opciones completas con `UseCustomTagDelimiters`, `CustomTagDelimiters` (+ `,`) y `DelimiterWhitelist`; `Items/{id}/Refresh` de las canciones de esos artistas (`artistIds` y `albumArtistIds`, `FullRefresh` + `replaceAllMetadata`, sin imágenes) y luego de sus álbumes (sin reemplazar, toman los artistas de las canciones); espera hasta 10 min a que no queden canciones con el artista junto y lanza `Library/Refresh` para crear las páginas nuevas y quitar las juntas; `Collaborations.split` reproduce `SplitWithCustomDelimiter` de Jellyfin para la vista previa; `openableArtist`: si ninguna ficha con ese nombre se puede abrir (404), usa la ficha tal como la da `Items?ids` (`listed`, con `Overview`) en vez de fallar (Lola Indigo: su única ficha estaba en una biblioteca que el usuario no puede abrir); diagnóstico de solo lectura `LiveArtistDiagTest` + `diag-artista.yml` (solo cifras y códigos) · 2.31.8 `ic_hires_audio.png` en su versión monocroma (blanco con transparencia, alfa sacada de la luminancia del logo dorado) y pintado con `Icon(tint = content)` como `AtmosTag`; `songArtists` (Mappers): los artistas de una canción en el orden de `Artists`, con su `ArtistItems` si lo tienen y si no `ArtistRef(null, nombre)`; `CollaborationSplitter` espera (`pending`) a que ninguna canción afectada conserve un artista junto antes de `Library/Refresh` y a que todas tengan `ArtistItems` completos después (si no, un segundo escaneo); además recorre las canciones de cada biblioteca de música (`songsOf`) y toma las que tengan en `Artists`/`AlbumArtists` un nombre que se parta (nombres solo en canciones: candidatos `song:`) · 2.31.9 `CollaborationSplitter` lee canciones y artistas solo de las bibliotecas de `UserViews` (otra biblioteca responde 401 a `Items?parentId` y Kalena lo tomaba por sesión caducada); las opciones se guardan en todas · 2.31.10 `LrcParser.parse` marca `syllables` si alguna palabra va en varios trozos (`OnlineLyrics.splitsWords`, que ya no cuenta como sílabas dos palabras seguidas cuyo trozo acaba en espacio) · 2.32.0 «Traducir letras»: `data/lyrics/LyricsTranslator` (Gemini `v1beta/models/{gemini-flash-latest|gemini-flash-lite-latest}:generateContent` con `x-goog-api-key`, respuesta JSON `{language, lines}` con tantas líneas como la letra, temperatura 0,3, filtros de seguridad en `BLOCK_NONE`; `align` coloca cada traducción bajo su línea; idioma `es` → no traduce; clave mala → rechazada, 429 → día agotado), caché en `filesDir/lyrics-translations` y en `DisplayPreferences` `kalena-tr-<canción>` (clave = canción + hash de la letra); clave en `GeminiKeyStore` cifrada con Keystore (`kalena_gemini_key`), nunca en registros; botón `Translate` en `MiniHeader` en lugar del corazón; `TranslatedLine` en `LyricsView` (60 % del tamaño, color de acento aclarado, alfa de su línea) · 2.32.1 `Lyrics.fromJellyfin` marca `syllables` como `LrcParser` (`Lyrics.splitsWords`: hay cortes dentro de una palabra, sin espacios en el corte); antes las letras por sílabas de la API de Jellyfin nunca brillaban · 2.32.2 prompt de `LyricsTranslator`: las líneas que mezclan español y otro idioma se traducen enteras (antes Gemini las devolvía tal cual por «si ya está en español»); `CACHE_VERSION` en la clave de caché para volver a pedir las traducciones guardadas · 2.32.3 `glow` de `KaraokeText` con `sync == WORD` (antes solo `syllables`): las letras palabra por palabra también brillan en las notas largas; las estimadas siguen sin brillo (`endKnown = false`); `Lyrics.preference` = nivel × 2 + Apple (antes Apple por encima de todo): sílabas primero; `OnlineLyrics.find` sigue buscando (Pax, AMLL, KuGou) mientras no haya sílabas; en `better` Apple solo reemplaza a igual o mejor nivel · 2.32.4 `rememberColors` (ArtworkColors) con `BitmapFactoryDecoder`: con el decodificador animado de la app, una portada animada llegaba como `AnimatedImageDrawable` (no `BitmapDrawable`) y se quedaban los colores por defecto (morado / gris) · 2.33.0 `ListReorder` (arrastre por asa en listas, autodesplazamiento, `arrange`/`saveOrder` en `PlaylistViewModel`, vuelve atrás si falla; las flechas tenían `LocalContentColor` del fondo); `PlaylistRepository.addSongs` → `Added` sin repetidas (por id), `contents`, `removeSong`; ✓ en `AddToPlaylistSheet`; `AppSettings.appleLooks/immersiveMode` = estilo Inmersivo, `dynamicBackground`/`playerBackground`/`backgroundBlur` fijos (propiedades calculadas; claves borradas al arrancar); `NavSection.NONE` («Nada») con `sanitize`/`shown`; Galaxy: `LocalGalaxyPlayer`/`LocalPlayerGap` en `FullPlayer`, `drawGalaxyWaves` (barra con ondas), `GalaxyLayout.player` + `playerTones` (G5), `GalaxyCoverGlow` (G6, anclado con `localBoundingBoxOf`, quieto al moverse en pantalla), `SkipIcon(through)`, `rememberPressFlash`/`flashCircle` (G7); `TabBarCollapse` por umbral + `tween(560)`; `IdentifyOrb` con `REST_GROWTH`; `SwipeAction` (`swipeRight`/`swipeLeft`) en `SongRow`; `ApplePicture` (`applePictures`) y `ArtistPhotos.Who` en `start`/`sync`, `ApplePhotosDialog`; widget `widget/KalenaWidget` (Glance 1.1.1, `SizeMode.Responsive` con 5 tamaños, `ControlAction`/`PlayPlaylistAction`), `WidgetStore` (SharedPreferences `widget` + PNG en `files/widget`) y `WidgetUpdater` (escucha `player.state`, solo con widget puesto); reloj 1.6.0: `WearState.positionAt`, `WearPaths.ART` con la clave (`WearStates.refForKey`), `ArtCache` en `art2` (`dropOld`), `shownPosition` (se para a los 45 s sin noticias), `WearStatePusher` reenvía cada 20 s y al saltar la posición; `WearState.style` (`WearStyle`, guardado en el reloj) elige `GalaxyMainScreen` (`GalaxySteps` 0–2, `settleTarget`, `NestedScrollConnection` para volver desde las playlists) o `MainScreen`; `SeekRing` con `tone` (`drawGalaxyProgress`); `WearAction.VOLUME_SET` con `WearControl.volumeStep` y `VolumeScreen` nuevo (`arcFraction`, envíos cada 250 ms); nota del 19-oct: `SharedTransitionLayout` + `sharedCover` (carátula ⇄ `MiniHeader`, solo Inmersivo), fuera `FullScreenCover`/`TallCovers`/`CoverBackdrop`, `QueuePanel` nuevo (`ModeButton`, Historial/`clearPlayed`, `reorderHandle(immediate)`, `SwipeToDismissBox`), `PlaybackService.ACTION_MOVE` + `moveInOrder` (mover en aleatorio), `SongActionsSheet(fromPlayer)`, `LibItem.titleFont`/`DetailHero.titleFont`, marca de letra editada sin tiempos en DisplayPreferences (`kalena-ed-`), `LyricsTranslator` (`normalized`, reintentos, `retryAfterMs`, 90 s), `Dispatcher` propios (API 16, imágenes 10, streaming, WebSocket), `AnimatedCovers` en disco, `ArtistPhotoByName` (`/Artists/{name}`), `isGreyFigure` · 2.33.1 `CrashLog` (error guardado en el móvil y enseñado al abrir, sin Compose; `KalenaApp` no arranca el contenedor mientras se ve), `-dontobfuscate`, `mapping.txt` en `ci-logs` · 2.33.2 `PlayerConnection.positionOnMain` / `localPositionNow` seguro fuera del hilo principal (el reloj de `WearStatePusher` cerraba Kalena) · 2.34.0 widget cuadrado al estilo Spotify (`LogoBadge`: logo blanco grande, contexto en `WidgetStore.Song`, `context.png`, `MainActivity.EXTRA_OPEN_KIND/ID` → `AppContainer.openRequests`, play retoma la cola guardada), `CrashLog` solo de la misma versión; nota de Jorge del 19-oct: `VisualPrefs.galaxy` (ZunekiKalena en álbumes solo en Galaxy; Inmersivo solo cabeceras), `PlaybackService.refreshFromJellyfin` + `MediaItems.withSong/changed`, `diskCachePolicy` sin etiqueta, `PullToRefresh`, `AppContainer.clearShownCache`, `WaveLayer`/`GALAXY_LAYERS`; reloj 1.6.1 `WatchUi.artKey`/`shownArt`, `LastSong.artKey`, `ArtCache` art3, reintentos de carátula, hora blanca en controles; `artistsPager` con `/Artists` (también artistas solo de canciones), `ControlAction`/`PlayPlaylistAction` en el hilo principal (Glance las llama en Dispatchers.Default) · 2.35.0 / reloj 1.7.0 (incluye la 2.34.1 sin publicar) widget avisado por `PlaybackService` (`WidgetUpdater.fromService`, con `Mutex`), `SizeMode.Exact` (sin tamaños fijos), portada al 43 % del ancho real (56–110 dp), textos bajo la portada, `SongActionsSheet` sin «Mezcla instantánea» ni favoritos en ningún sitio (fuera `fromPlayer`), `WidgetStore.bitmap` descodificado una vez, `QueueRow(lift)` tarjeta redondeada al arrastrar (sin `draggedRow`: spring 0.55, degradado y sombra del `vibrant`, borde de luz, resto al 55 %) y «Sonando» sin recuadro en Inmersivo (`immersive`); Ajustes reordenados (`SettingsCategory`: SOUND, PLAYBACK, LYRICS, CACHE, APPEARANCE, PLAYER, HOME, CONNECTION, ABOUT; fuera ADVANCED_AUDIO y NAV_BAR), `CacheSettings` con sus grupos y un solo «Borrar caché» (`clearShownCache` + carpeta artwork), Recap de pruebas solo con `BuildConfig.DEBUG`; `AlbumEditDialog` + `SongEditor.albumInfo/saveAlbum/restoreAlbum` (lleva título, artista y año a cada canción, copia en «kalena-edits»), `CoverPicker`, `SongEditor.setCover/useAlbumCover` (sube la portada y bloquea el elemento), `CustomSongCovers` (canciones con portada propia: `toSong` la usa antes que la del álbum; en `custom_covers.txt` y en Jellyfin), `JellyfinApi.deletePrimaryImage`; reloj 1.7.0 altavoz del reloj: `WearPaths.HANDOFF` + `WearHandoff`/`WearHandoffSong` y `WearAction.PLAY_AT` (el móvil pausa y entrega cola, posición, servidor en uso y cabecera de sesión; la vuelta con `queueIndex`+posición), `WatchSpeaker` (ExoPlayer HLS AAC 160 kbps, cabecera solo en memoria, estado como `WearState` con `output = "Reloj"`) + `WatchPlaybackService` (MediaSessionService), `WatchViewModel.switchOutput` y controles/cola locales, botón «Móvil ⇄ / Reloj ⇄» en `VolumeScreen` (Inmersivo); la barra de arriba del reproductor se recoge con `PANEL_MS`/`PANEL_EASING`, como la portada compartida (antes 180 ms: tic) y la vista previa de la letra entra con `animateEnterExit` (fundido tras `PANEL_MS`); estados de ánimo: `Mood.matches` por palabras enteras, `Mood.fits` deja fuera las canciones con un género contrario (`opposites`; en Romántico y Melancolía solo los de energía y baile), `MixSource.Genres(ids, mood)` pide 3× canciones con `Genres` y filtra, INTERNET y `network_security_config` en el reloj; lista de Jorge del 20-oct: `ArtworkRef.still()` solo usa la «Miniatura» si `AnimatedPrimaries` sabe que la Primaria es animada (`AnimatedCovers.isKnownAnimated`/`warmUp`) y el widget guarda la clave `art` para volver a guardar la portada; `rememberChangeCover` (galería → aviso → `SongEditor.setCover`) en los menús de canción y álbum, `PlaybackService.ACTION_REFRESH` + `PlayerConnection.refreshNowPlaying()`; `StartIntro` con la K a `FRAME_OF_SCREEN` 0.34 en `GROW_MS` 450 y latidos (`BEAT_MS` 1100), `StartIntroState.markReady()` también en Biblioteca/Playlists; `EndpointManager.awaitEndpointBlocking` espera `NOT_CONFIGURED_GRACE_MS` (3 s), `LibraryRepository.playlists()` con caché `PLAYLISTS_KEY` y `LibraryViewModel.loadPlaylists` con 3 intentos y recarga al reconectar; barra compacta con `SectionPill` (sección actual, `ScrollToTop`/`ScrollToTopOnRequest`) y `PlayPausePill`, el miniplayer pliega su play; Galaxy: `SkipIcon(swallow)` recortado en el borde de la barra y disparado con `PressInteraction.Press`, `ArtworkColors.bars` (`barTones`: 4 tonos vivos), `drawGalaxyWaves` con 4 capas translúcidas, `CREST_OF_BAR` 2.5 y botón con aro blanco; reloj: `ControlIcons.kt` (`SkipIcon`, `PlayPauseIcon`, `OptimisticPlaying`) y `GalaxyButton` que se ilumina al pulsar · 2.36.0 / reloj 1.8.0 letras editadas: la marca en «kalena-ed-<id>» para todas las letras (no solo sin tiempos), por palabras (`LyricsRepository.wordsMark`, sin espacios, líneas vacías ni paréntesis; la anterior `legacyWordsMark` se sigue reconociendo) y con copia LRC (`EditMark.lrc`); si Jellyfin tiene otra o ninguna, se enseña la copia y se vuelve a subir (`restore`, una vez por sesión); si la marca no se puede leer (`unknownMarks`), `better` no sustituye ni guarda nada; `onDevice` prefiere la copia editada a la de internet; `StartIntro`: reloj propio que avanza como mucho `MAX_STEP_MS` (34 ms) por fotograma, zoom `SETTLE_FRAMES` (2) fotogramas después de `ready` y sin esperar a `VIBRATION_END` (quitado), `GROW_MS` = `ZOOM_FROM` (600); reloj 1.8.0 Inmersivo (Rubén, 21-oct, del reloj de Spotify): `SeekRing(onDragging)` gira alrededor del centro de la pantalla y `BigSeekRing` lo enseña a pantalla completa; `OutputButton`/`OutputScreen` (`outputOf`: reloj, móvil, auriculares o altavoz por palabras del nombre BT; volumen con barra, ±, corona; `switchOutput`); «Añadir a lista»: `WearPaths.SAVED`/`SAVE` (`WearSaved`, `WearSave`; el móvil mira `PlaylistRepository.contents` de 4 en 4 y guarda con `setFavorite`/`addSongs`/`removeSong`), `SaveSheet.changes` solo manda lo cambiado, `SaveButton`/`SaveScreen`; inicio por secciones: `WearPaths.HOME` (`WearHome`/`WearSection` desde `homeFeed`: playlists, `smartMixes`, `moods`, `recentAlbums`, `recentArtists`, `recentlyAdded`), `WearKind.MIX` (se reproduce con `mixSongs`, portada de `SmartMix.covers`), `StartShortcuts` + `SectionTitle` + `LibraryScreen`; lista de Jorge del 21-oct: `CoverImages` (`animatedMime`: WebP VP8X con bandera de animación o GIF con NETSCAPE2.0/varios fotogramas) sube la portada animada tal cual con su tipo, `SongEditor.setCover(CoverImage)`, aviso si pasa de 8 MB (`CoverInfo.big`) en `CoverPicker` y `rememberChangeCover`; Galaxy: `GALAXY_LAYERS` sin «respiración», todas con `speed` positiva (hacia el botón) y tonos `lerp(color, White, light)`; reloj Galaxy: `GalaxyButton(onHold)` con `HOLD_MS` 400, `SCRUB_RATE` 5 / `SCRUB_FAST_RATE` 8 tras 3 s, `SeekRing(shownMs)` y el anillo ya no se arrastra en Galaxy; «Reproducir en…»: `WearPaths.DEVICES`/`PLAY_ON` (`KalenaConnect.moveTo`/`bringHere`), `WearState.device/deviceKind` y volumen del aparato controlado (`setRemoteVolume`), `WearStates.deviceKind`; reloj por su cuenta: `WearPaths.SERVERS`/`AUTHORIZE` (`JellyfinApi.quickConnectAuthorize`), `WatchAccount` (Conexión rápida, `SecureStore` con clave AES-GCM del Android Keystore), `WatchSpeaker` con pistas propias (`startDownloaded`, archivo local si está descargada, sesión propia), `Downloads` (índice `downloads.json`, MP3 `stream.mp3?audioBitRate=`, `DownloadWorker` de WorkManager con carga y almacenamiento, `WifiOnly` pide la wifi y enlaza el proceso, `plan` antes de empezar, poda de canciones que salen de las listas, actualización cada 12 h), `WatchSettingsScreen`, `DownloadButton`, `DownloadAskOverlay`, `ConnectingOverlay`; Inmersivo según el vídeo de Rubén del 21-oct: `PlayerPages` (HorizontalPager: `ControlsPage` sobre `CoverBehind` y `CoverPage` con doble toque para saltar), `SnapToPlayer`, cúpula en `OutputScreen` y «Conectar un dispositivo» (`ACTION_BLUETOOTH_SETTINGS`), cola con `ItemRow` (portada de la canción: el móvil la saca del álbum), `LibraryScreen` como menú + `PlaylistsScreen`/`DownloadsScreen`/`LibraryListScreen` con `WearPaths.LIBRARY` (`albumArtistsPage`/`albumsPage`), resultados con «Tipo • subtítulo» · 2.36.1 animación de entrada sin parón: el vídeo de Rubén (21-oct) mostraba ~670 ms sin fotogramas mientras crecía el K (primer montaje de Inicio debajo, hilo principal ocupado). `StartIntro` espera ahora, con el logo quieto donde estaba el de Android, a `StartIntroState.ready` (como mucho `STILL_WAIT_MS` 1,5 s) y `SETTLE_FRAMES`+1 fotogramas antes de poner en marcha su reloj; si tarda más sigue como antes (latidos y zoom al estar listo). Perfil de arranque `app/src/main/baseline-prof.txt` (todo `com/rubengb/kalena`, con comodines) que `profileinstaller` instala para compilar el código de antemano; reloj 1.8.1: en Inmersivo la carátula con la hora va encima de los controles en la lista principal (ítem «cover» de alto completo, `PlayerCover`; los controles `PlayerControls` en `PLAYER_INDEX` 1, donde se abre y adonde vuelve `toTop`; en Galaxy sigue el 0), sin `HorizontalPager`; `SnapToPlayer` encaja entre carátula, controles e inicio; `CoverClock` blanco salvo el tono que le pasa Galaxy; textos que iban con `TextStyle` sin familia (artista, título de la cola) en `kalenaStyle`; widget 2.36.1: con la sesión de Glance viva (dura un rato tras dibujar) `updateAll` solo relee su estado de Glance, no `WidgetStore`, y el play/pausa no cambiaba; `WidgetStore.changes` (StateFlow que sube en `saveSong`/`savePlaylists`) lo observa `provideContent` con `key(change)`; `fromService` guarda el último cambio en `latest` y lo aplica bajo el Mutex (sin desorden entre corrutinas); revisión de la 2.36.0 (en 2.36.1 / 1.8.1): `chooseAutomatic` quita la marca antes de subir la automática (con `force`) y la repone si la subida falla; `ChangeCover` con `checked` y sin pisar una elección más nueva; `CoverImages.info` mide con `openAssetFileDescriptor` o leyendo si el móvil no da el tamaño; `WearStates` 0-100 siempre con otro aparato; `homeFeed` del puente solo es fresco si la última respuesta (de Jellyfin) llega y es buena, si no se reintenta al minuto (`HOME_RETRY_MS`); `Downloads.pass` limpia `_progress` en finally, borra `.part` y portadas sin canción al empezar; `fetch` borra su `.part` si falla; el widget aplica siempre el último cambio (`latest`, también desde la app) y sube `WidgetStore.changes` una vez por cambio; `StartIntro` descuenta la espera quieta de `READY_CAP_MS`; el reloj se coloca en los controles una sola vez (`rememberSaveable`) y Galaxy vuelve al 0 al cambiar de estilo · 2.36.2 mover filas a mano (`ListReorder`, cola y playlists): el intercambio era al pasar el borde de la otra fila y dejaba el centro justo en la frontera, así que un temblor de un píxel lo deshacía (vídeo de Rubén en la tablet, la canción volvía a su sitio). `reorderTarget` cambia al pasar la mitad de la otra (la más lejana si se pasan varias), con medio fila de margen; probado en `ReorderTargetTest`. La cola solo descarta su orden movido cuando no hay ninguna fila cogida, y si el reproductor no acepta el movimiento en 2 s (`MOVE_WAIT_MS`) muestra la cola como está. Animación de entrada (2.36.2), causa medida con trazas Perfetto en emulador (`e2e/startup-probe.sh`, flujo `startup-probe.yml`, `IntroTrace` solo en debug): bajo el fondo opaco Skia descarta lo de Inicio, y al aclararse (z≈1050) compilaba de golpe sus sombreadores (FillRect, CircularRRect, Circle, Texture), ~0,5 s; también al desvanecerse el logo (z≈1220) y con los anillos. `StartIntro.warmUp()`: `WARM_FRAMES` fotogramas quietos con el fondo a 0,996 y logo y anillo a 0,004 antes de moverse. Además el logo espera también a `playerReady` y, mientras se mueve (`StartIntroState.moving`), `heldDuringIntro` deja quietos Inicio, el reproductor, el mini-reproductor y los colores. Píldora de la cola: sin `shadow` bajo la tarjeta translúcida (se veía a través), `outerGlow` solo por fuera; toque recortado redondeado · 2.36.3 transiciones de Álbum, Artista y Playlist (`AppNavHost`: `detailIn/Out`, `underIn/Out`): la de debajo a −30 % y alpha 0,6, curva `CubicBezier(0.3, 0.3, 0.5, 1)` de 420 ms casi lineal al principio, porque Android reproduce la transición según el progreso del gesto de atrás y la `Decelerate` de antes movía la página un 45 % con el 5 % del gesto; medido en emulador (`PROBE_BACK_TRACES`, `e2e/back-trace-report.py`): sin fotogramas de más de 40 ms al abrir un álbum y volver. `runtime-tracing` solo en debug · 2.36.4 Inmersivo: reproductor como tarjeta (PlayerMorph.sheet: sube desde el mini-reproductor, velo oscuro detrás, sigue al dedo al bajar; Galaxy y Tablet sin cambios) · 2.37.0 / reloj 1.9.0 lista de Jorge del 22-oct: entrada con la K al tamaño de Android y latido mientras espera (StartIntro), Galaxy: play translúcido, calidad en el menú (AudioQualityFormatter.menuLine), MarqueeText, barra con el color dominante (barTones) y ondas por ancho de barra, letra con controles fijos y sin letra en el panel de tablet; reloj Galaxy: dispositivos en vez de favorito, anillo pegado al play (SeekRing stroke), un solo inicio, GalaxyMovingText, tamaños proporcionales, CurvedClock y edgeShrink · 2.37.1 traducción de letras por adelantado: LyricsTranslator corre en appScope (no se cancela con la vista), deduplica por clave, máximo 2 a la vez, thinkingBudget 0 (sin él si el modelo lo rechaza), working para el aro del botón; AppContainer traduce la actual y la siguiente con la traducción activada; LyricsView solo pide traducción con la letra definitiva · 2.38.0 pie del álbum como Apple Music (AlbumFooterInfo: Album.releaseDate de PremiereDate, AppleLooks.albumFooter con ℗ y fecha de la búsqueda de iTunes y la discográfica de containerDetailTracklistFooterLockup; no en Galaxy) · Windows 1.0.0 Kalena para Windows (módulo desktop: Compose Desktop; Jellyfin con OkHttp; token cifrado con DPAPI; sonido con mpv por su canal JSON en una tubería con nombre, Atmos a estéreo, panel multimedia de Windows y teclas multimedia con --media-controls; diseño de Jorge en Galaxy e Inmersivo: ventana con barra propia, biblioteca, álbum, artista, playlists, buscar, ajustes, panel, reproductor completo con letra y cola, minirreproductor encima; MSI en windows.yml) · 2.38.1 reproductor de Inmersivo como BitChord: tarjeta opaca que recorre toda la pantalla (travelPx = sheetHeight), contenido visible desde el inicio, portada que viaja con la tarjeta (q = 1-(1-p)²) y SheetSpec (muelle rígido, ~0,3 s); reloj 1.9.1, Inmersivo calcado del Spotify del reloj (Rubén, 23-oct): SeekRing con accent = coverRing(artColor) (color de la portada avivado; gris → #DDDDDD), punto blanco en la cabeza y pista al 30 %; BigSeekRing con el mismo tono y pista al 55 %; play blanco solo en pausa (sonando, círculo transparente); salida en blanco, cola con Icons.Rounded.Menu y SavedMark (⊕ / círculo del tono con ✓; se quita SaveButton); además, Buscar quita artistas repetidos (por id y, si Jellyfin tiene dos fichas con el mismo nombre, se queda la que tiene foto) · 2.38.2 tarjeta de Inmersivo como el vídeo de BitChord: la portada que viaja (de redonda a cuadrada, como antes): su tamaño y su sitio en la tarjeta van con p^0,7 (SHEET_COVER_LEAD, medido en el vídeo) y su borde inferior nunca baja del de la portada del miniplayer (antes, con 1-(1-p)², se salía de la pantalla a media animación); y el fondo del reproductor (backdrop y LyricsBackdrop) tiene alpha = p² en modo tarjeta, con portada, textos y botones opacos · reloj 1.10.0 actualizador propio (WatchUpdater.kt + WatchUpdateUi.kt): al abrir (repeatOnLifecycle STARTED, como mucho cada 12 h, SharedPreferences watch_update) lee releases/latest de kalena-releases y busca Kalena-Reloj-X.Y.Z.apk (solo https://github.com/); descarga a cacheDir/update pidiendo el wifi del reloj (WifiOnly, 30 s; si no, por el Bluetooth del móvil), comprueba paquete, versionCode mayor y firma (con historial de rotación) como el móvil, e instala con PackageInstaller + WatchInstallReceiver (STATUS_PENDING_USER_ACTION abre la confirmación; la primera vez Android pide permitir instalar desde Kalena); REQUEST_INSTALL_PACKAGES; punto en el botón de Ajustes, tarjeta en Ajustes y progreso en el borde de la pantalla · 2.38.3 tarjeta de Inmersivo medida en el vídeo de BitChord (OpenCV, plantilla de la portada a varias escalas y el asa de la tarjeta, 120 fps): progreso p de la tarjeta = muelle críticamente amortiguado, ω≈15/s al abrir (SheetOpenSpec, rigidez 225) y ω≈12/s al cerrar (SheetCloseSpec, 144), specFor(expand); tamaño y borde izquierdo de la portada lineales con p, su centro con p^2,4 (SHEET_COVER_RISE) en coordenadas de pantalla; fondo alpha p^1,6; oscurecido de detrás 0,25·p (error de la portada medido < 11 px de 780) · reloj 1.11.0 Inmersivo medido en los vídeos de Spotify (480 px): WatchScreensRenderTest (Robolectric, pantalla redonda 226 dp a 340 dpi, portada por WATCH_ART fuera del repositorio) dibuja controles y portada y se comparan con los fotogramas por manchas brillantes, bandas de texto y perfil radial de oscurecido; ControlsPage y CoverPage en coordenadas de 480 px (u = ancho/480): reloj y 26, título 92 (37 px), artista 136 (28), anterior/siguiente 65×71 en x 90/392 (PlayerGlyph dibujado), sin disco detrás (quitado el 24-oct: lo «oscuro» medido era la chaqueta negra de la portada, no un disco; en la de Scarface se ve la portada), anillo r 68 de 8 px, pausa 2×19×71, play 48×52 recortado en un disco blanco de 136 (PlayDisc: Path.combine Difference, se ve la portada por el triángulo, medido con portadas claras; sin anillo en pausa), salida en 110/352 (iconos dibujados en WatchGlyphs.kt: OutputGlyph con los 8 aparatos en contorno de 5 px y el altavoz del volumen aparte arriba a la izquierda, sin tocarlo; SaveGlyph ⊕ / ✓; WatchIconsRenderTest los dibuja todos), cola en 241/407 (QueueGlyph como la de Spotify, medida en dos portadas: caja redondeada 55×20 de trazo 5 y dos barras 50×6 de extremos rectos a 14 y 30 px debajo), guardado 60 px en 364/364, tres puntos de 12 px en x 469; oscurecido 0,4→0,5 sonando y 0,5→0,58 en pausa (antes 0,53→0,87); portada sin oscurecer sonando y 0,6 en pausa, sin franja inferior, textos con sombra y al 65 % en pausa · reloj 1.11.0 pantallas separadas (Rubén, 24-oct): MainScreen de Inmersivo deja la lista continua y usa ImmersivePage (COVER, CONTROLS, START; estado en WatchActivity, toTop vuelve a CONTROLS): deslizar más de 28 dp o 90 px de bisel cambia de página; portada ⇄ controles es un fundido sobre la portada fija con los controles bajando un 7 % (medido en el vídeo: 33 px de 480), 260 ms; controles → Inicio desliza; en Inicio, pasar de su principio (dedo por NestedScrollConnection o bisel) vuelve a los controles; ImmersivePagesTest lo comprueba con deslizamientos · 2.38.4 cierre «IllegalStateException» en placeSelf con BoundsAnimation (informe de Rubén, 2.38.2, Android 17): «Error: Placement happened before lookahead.» de SharedTransitionLayout/sharedElement de Compose 1.7.6; se quita SharedTransitionLayout y el viaje de la portada entre su sitio y la de MiniHeader lo hace PanelCoverTravel (las dos portadas dan su rectángulo en la raíz, se ocultan mientras viaja y TravellingCover interpola posición, escala y esquinas con PANEL_MS y PANEL_EASING, igual que el boundsTransform de antes); siguiente paso acordado: actualizar Compose por pasos en una versión aparte · 2.39.0 / reloj 1.12.0 / Windows 1.2.0 «Actualiza todo» (sin cambios visibles): Gradle 9.8.2, AGP 9.4.1 (Kotlin integrado: sin plugin kotlin-android, kotlin { compilerOptions } en vez de kotlinOptions, wearlink como carpeta de Kotlin, carpetas de assets generadas como File), Kotlin 2.4.21, compileSdk 37 (targetSdk sin tocar: 35 móvil, 34 reloj), Compose BOM 2026.09.00 (Compose 1.12.1), Compose Multiplatform 1.12.2, media3 1.11.1, wear compose 1.7.1, lifecycle 2.11, navigation 2.10.2, activity 1.13, work 2.12, datastore 1.3, paging 3.5.3, glance 1.2, coroutines 1.11, serialization 1.12, OkHttp 5.5.1, Retrofit 3.0.0, Coil 3.6.3 (paquetes coil3, red por coil-network-okhttp con el mismo cliente, AnimatedImageDecoder, resultados con image.asDrawable para que las portadas animadas sigan siendo Animatable), Haze 2.0.1 (pedido por Rubén: el cristal de liquidGlass pasa a hazeSource + hazeBlur(HazeInput.Sources) con HazeBlurStyle y los mismos valores de antes: radio, tinte, ruido 0,05, fondo y tinte de reserva; puede verse algo distinto y se ajustará), Robolectric 4.17; capturas del reloj iguales antes y después con dos portadas (solo cambia la hora) · 2.40.0 reforma de Inmersivo (Rubén, 26-oct; Galaxy, Coche y el reloj sin tocar: LocalReform = estilo Inmersivo y no Coche; PlayerMorph.reform = no Coche): 1) tarjeta del móvil que sube desde la altura del mini (travelPx = distancia al mini) con alpha ≈ p² en toda la tarjeta, sin oscurecer detrás, muelles críticos 540/380 (≈ 300/350 ms), portada que crece con 1-(1-p)³ apoyada en el mini (min(apoyada, sitio + desplazamiento de la tarjeta)) y, con letra o cola, TravellingHeader en vez de portada; Coche conserva la tarjeta de BitChord (225/144, p^2.4, 25 % de oscuro); 2) Tablet: UnfoldShape (primero a lo ancho, luego a lo alto) de mini a integrada y de integrada a completa, biblioteca que se estrecha con el panel, bloques del panel con DockedPanel.blockAlpha, controles que viajan desde el panel y Letra/Cola que entran al final; pestañas con indicador con rebote y AnimatedContent lateral; 3) TransportControls(accent): píldora de ArtworkColors.signature (barTones[0] animado 600 ms), icono deepTone que gira (PlayPauseIcon spin), latido al pulsar; botones en lighterTone; ajuste coverColorControls; 4) cinta del título (animateEnterExit, artista 70 ms después, rememberSongDirection); 5) cover flow (CoverFlowState, rotationY 48°, previousSong = seekToPreviousMediaItem); 6) barra «punta difuminada» (ProgressTrack fadedTip) y sin elegir estilo en Inmersivo (Coche sí); 7) FavoriteIcon burst (dos latidos y anillo); 8) Modifier.jelly y RepeatModeIcon; 9) KalenaSheet / KalenaMenu (hoja teñida deepTone+28 % del color vivo, cabecera con imagen; azul fijo sin imagen; DropdownMenuItem como fila dentro); 10) NowPlayingCard en la cola de Tablet completa, filas que se levantan (1,06, sombra) y stepAside con rebote escalonado; 11) LocalGlassPills (relleno 20 %, sin borde), pillEntrance escalonada, OutputPill con SwapIcon y onda al conectar. Reloj 1.12.1 y arreglo: AGP 9 quitaba al reducir recursos el array android_wear_capabilities (kalena_phone / kalena_watch) pese al tools:keep en values/wear.xml, y el reloj no encontraba el móvil (2.39.0); ahora res/raw/keep.xml en los dos módulos y el CI comprueba con aapt2 que sigue en los APK. Incluye el arreglo de 2.39.1 (ArtistLinksText con TextLinkStyles propios: Material 3 1.4 pinta los LinkAnnotation sin estilo) · 2.40.5 anterior, play/pausa (píldora blanca, símbolo negro) y siguiente siempre blancos (Rubén); el color de la portada solo en aleatorio, repetir y la barra; KalenaSheet de cristal esmerilado en vez de teñido (GlassTint al 55 % con FrostedBackdrop de 40 dp y poco velo; al 94 % sin desenfoque entre ventanas); con letra o cola el reproductor se abre/cierra con la forma medida de BitChord (PlayerMorph.smallHeader: la cabecera en la tarjeta, que recorre de la portada pequeña a la del mini; portada headerCoverGrowth ≈ p^0.45; tarjeta ≈ √p) a la velocidad de la tarjeta; cola sin sombra de fila (líneas) y tarjeta levantada casi opaca, la fila soltada se asienta con un muelle; repaso de suavidad (colores animados, sin rebotes exagerados, pestañas sin hueco, despliegue de Tablet solapado, vecinos del cover flow precargados); álbumes, artistas y playlists se abren desde la tarjeta tocada y vuelven a ella (CardTransform propio, no SharedTransitionLayout: 380 ms al abrir, 320 ms al volver, contenido en la segunda mitad, lo de detrás se oscurece un poco sin moverse; si la tarjeta ya no está en pantalla, se desvanece hacia el centro) · 2.40.6 al volver de segundo plano (≥ 30 s) vuelve a comprobar los servidores sin cortar la conexión que funciona (EndpointManager.refreshPreservingCurrent, PR #65); tarjeta → página: el gesto de atrás cancelado a medias vuelve a crecer en vez de saltar, y volver muy rápido a una página no la abre otra vez desde la tarjeta; al cambiar de pestaña no se encoge hacia la tarjeta, si la tarjeta ya no está se desvanece hacia el centro, una tarjeta medio cortada no deforma la portada y las portadas de los menús no cuentan como tarjetas; la comprobación al volver solo conserva la conexión la primera ronda y no si una petición ya falló (dos pruebas nuevas); la cola ya no hace parpadear las filas al mover o quitar (sin fundidos: la clave de cada fila lleva su posición); portadas vecinas del cover flow con key por lado · 2.40.7 lista 24-oct de Jorge (Leo): «Cambiar carátula» fuera de los menús y «Editar canción»; Galaxy: `GalaxyTransportArrangement` (22 dp entre anterior, play y siguiente, solo Móvil), letra con hueco inferior `BOTTOM_FADE + 8 dp` (la última línea se queda abajo), `GalaxyOverlayWide` en «Superposición apaisada» (nombre 22-32 sp, número de canciones fuera de la portada), ondas más claras (saturación 0.55/0.35/0.18, opacidad 0.6/0.5/0.42, subida de 44 dp con smootherstep) · reloj 1.13.0 (Galaxy): controles en fracciones de la esfera (anillo 72/240, trazo 3, anterior/siguiente 43, fila 24; adiós a `G4_SCALE`), color del anillo de la carátula calculado en el reloj (`ClockColor.vivid`), `GalaxyRowGlyphs` (volumen, cola y dispositivos dibujados a juego), «Dónde suena» sin panel de volumen y botones de la playlist al 17 % con el play del color de la portada · Windows 1.3.0 (lista 2 de Jorge): Galaxy con Windows 11 (`Win11.kt`, `Win11Pages.kt`: acento de Windows, `GlassBackdrop` con el fondo de pantalla, `SectionBar`, `PlayerBar` como el Reproductor multimedia, reproductor completo con la letra a la derecha, Visualización por sección, portadas de playlist con marco y logo, lista de canciones de Windows 11); general: perfil (`Route.Profile`), Ajustes «Inicio y barra» y «Minirreproductor», y el mini es la misma ventana (la grande se oculta) · 2.41.0 reforma de Inmersivo del 27-oct, fase 1: lenguaje de Inmersivo en ui/theme/ImmersiveDesign.kt (ImmersiveMotion: muelles de iOS, smooth = respuesta 0,5 s, rigidez (2π/0,5)² ≈ 158, damping 1, según WWDC23 «Animate with springs»; EaseInOut 0,42/0/0,58/1 de iOS; ImmersiveShapes; ImmersiveLayout). Los números de la fase 1 son los del encargo de Rubén, no medidos de vídeo. Fondo: LyricsBackdrop con su propio reloj, leído solo al dibujar (antes recomponía en cada fotograma). El ritmo va a 0 en pausa en 1,8 s y vuelve en 1,2 s, y PLAYER_SPEED/1 se interpola. La canción nueva entra sobre la anterior en 1,2 s y el color base con animateColorAsState. immersiveVignette es una elipse ajustada a la pantalla (radialGradient en un cuadrado del alto, escalado al ancho; empieza al 45 % y llega a negro 55 %). En Inmersivo va detrás de todo el reproductor (móvil, también en horizontal, panel integrado y tablet completa). Portada: CoverSwap sustituye al cover flow 3D (sin rotationY ni vecinas visibles; las vecinas siguen compuestas a alpha 0 para precargarse). El cambio se anota en la misma composición en que cambia la canción, para que nunca se vea un fotograma de la nueva entera. La saliente va encima: crece de su escala a 1,08 y se desvanece donde se soltó, con la velocidad del gesto (≈ v·0,12 s). La entrante pasa de 0,94 a 1 con EaseInOut y es opaca al 60 %, todo en 420 ms. Con «Reducir movimiento» es un fundido de 160 ms. Si no pasa el umbral, vuelve con smooth y la velocidad del dedo. En pausa (con «Encoger al pausar») la portada baja a 0,97 y su sombra al 10 %; PlayerMorph.fullArtShadow lleva la sombra a la portada en tránsito. La escala y la sombra se pasan al morph con snapshotFlow, sin recomponer. Título y artista: fundido (sale en 180 ms, entra en 300 ms tras 120 ms, el artista 60 ms después) en lugar de la cinta; rememberSongDirection eliminado. Móvil: huecos proporcionales a la altura (ImmersiveLayout.GAP = 1,2 %, por LocalPlayerGap como Galaxy). El hueco de la línea de letra se reserva siempre que la letra está activa en Ajustes, y la línea cambia con un fundido. La fila de tiempos tiene el alto de las píldoras de calidad (SeekBar.timesMinHeight), así que nada se mueve al cargar ni al cambiar de canción. Tablet completa: la portada sin el tope fijo de 420 dp, proporcional a su columna. Incluye lo que no salió en la 2.40.7 de Claude: una sola comprobación en vivo del desenfoque entre ventanas (rememberCrossWindowBlurEnabled en Glass.kt) para KalenaSheet y FrostedBackdrop (FLAG_BLUR_BEHIND se quita al cerrar el menú), la prueba de emulador EndpointResumeTest (se lanza a mano con el input test_class de e2e.yml) y run-emulator-tests.sh con logcat limitado a 20 s · 2.41.5 reforma de Inmersivo, fase 2, medida en las capturas oficiales de Apple: support.apple.com/guide/iphone, «Use the music player controls» (Now Playing) y «Queue up your music» (la cola), PNG de 490 × 1008 con una pantalla de 445 px = 393 pt, así que 1 pt = 1,132 px. Se sacaron con Playwright, pidiendo cada recurso con fetch de Node y el certificado del proxy, y se midieron con OpenCV. Barra: 7 pt de grueso, a 31,4 y 32,2 pt de los bordes, y el resto en blanco al 27 %. Al tocarla mide 12 pt y crece con un muelle de 0,25 s y vuelve con uno de 0,5 s, sin rebote; estos tres valores son de SliderControl (github.com/AlexChekel1337/SliderControl, que recrea la barra de Música), no de una medida de Apple. Tiempos: altura de mayúscula 8,8 pt (12 sp), blanco ≈ 50 %. Pausa: dos barras de 11,5 × 39,7 pt separadas 6,2 pt. Anterior y siguiente: dos triángulos de 38,9 × 22,1 pt, centrados a ±107 pt del medio (0,325 del ancho de la fila). Fila de abajo: iconos de ≈ 21 pt, a ±114,5 pt del medio (0,348). Lo activado: círculo de 38,5 pt, blanco ≈ 54 % y el icono negro ≈ 78 %. El nombre de la salida va debajo: altura de mayúscula 7,9 pt (11 sp), blanco ≈ 80 %, con su parte de arriba 28,3 pt bajo el centro del icono, es decir 9 pt bajo el círculo. Título, barra y controles a 32 pt de los bordes (SIDE_MARGIN). Iconos propios (ApplePlayPauseIcon y AppleSkipIcon) con la forma de los PNG de Apple. Dibujados con ImmersiveRenderTest (Robolectric, KALENA_RENDER=1) y comparados por IoU con los de Apple: play 0,967, pausa 0,926, siguiente 0,881. Para llegar ahí: esquinas al 14 % (play) y 8 % (pausa) de la altura, triángulos dibujados un poco mayores para compensar lo que quita el redondeo (PLAY_ROUNDING_FILL, SKIP_ROUNDING_FILL) y los dos de siguiente compartiendo el 5 % de su ancho. Medido en el dibujo de Kalena (393 dp): barra de 6,7 dp de 32,0 a 360,7 dp; pausa de 11,7 × 40 dp en ±9 dp; triángulos de 39,3 × 22 dp en ±106,5 dp; círculo de 38 dp en +114,2 dp. Rubén eligió como Apple frente a su documento: el nombre debajo del icono y no en una píldora al lado; el círculo claro con el icono oscuro y no un recuadro de cristal; los iconos de Apple; aleatorio y repetir solo en la cola (las medidas de Apple no dejan sitio en la fila; el ajuste «Botones aleatorio y repetir» se oculta en Inmersivo). Icono de letra: Rounded.Lyrics, el bocadillo como el de Apple. Sin medir, porque no hay grabación: el estiramiento de la barra (4 dp), el desplazamiento de los tiempos (4 dp) y las duraciones de los fundidos y del morph. Se quitaron ColouredTransport, LocalPlayerAccent, drawFadedTip, jelly, SpinningPlayPause, OutputPill y la píldora de cristal de la salida. outputShowsName tiene su prueba (OutputPillTest) · 2.41.5 también arregla la tarjeta → página (CardPage), medida fotograma a fotograma: CardTransformRenderTest con Robolectric, NavHost real, clic, botón atrás y gesto predictivo cancelado y completado, 16 ms por fotograma; las imágenes van a app/build/card-frames. Encontró cuatro fallos. (1) Al abrir no había animación: la capa leía el progreso después de un return temprano (en el primer fotograma aún no conocía sus límites), así que Compose no la volvía a dibujar y la página salía entera al final. Ahora el progreso se lee lo primero y, mientras no conoce sus límites, la página no se ve. (2) El origen (la tarjeta) se averiguaba en la transición del NavHost, después de la primera composición de la página; ahora CardPage lo busca en su primera composición (previousBackStackEntry). (3) OpenEasing (0,05; 0,7; 0,1; 1) recorría el 40 % en el 10 % del tiempo y el primer fotograma visible ya estaba al 40 %; ahora es la estándar (0,2; 0; 0; 1), con un primer paso de 8 dp. Al cerrar se usa (0,3; 0,3; 0,5; 1), la de las otras páginas de detalle, que sigue al dedo. (4) Navigation 2.10 tiene sus propias predictivePopEnter/ExitTransition (scaleOut a 0,7 y fadeIn) que sustituían las de Kalena en el gesto de atrás de todas las pantallas desde la 2.39.0; AppNavHost ahora le pasa las mismas popEnter/popExit. Además, el diseño pasa a ser el zoom de iOS: la página entera, sin cambiar su maquetación, se escala al ancho de una caja que va de la tarjeta a la pantalla (cardFrame) y se recorta a ella con las esquinas de la tarjeta. La portada de la tarjeta la cubre al principio y se funde en el primer 35 %; se coloca con layout, ya no con escala de capa, que no se aplicaba. Desaparecen la ventana que destapaba la página fija y la portada que viajaba sola (heroOf y TravellingPicture). Medido: al abrir, de (40,300)-(200,460) dp a pantalla completa en 25 fotogramas sin saltos; al cerrar llega exacta a la tarjeta con su portada encima. CardFrameTest comprueba que la caja solo crece y siempre cubre la tarjeta · 2.42.0 (reforma, fase 3: letra y cola; incluye la 2.41.6, que no llegó a publicarse) cola medida en la captura oficial de Apple «Queue up your music» (support.apple.com, 490 × 1008 px, pantalla 445 px = 393 pt): píldoras de 38 pt de alto y 13 pt entre ellas a 32 pt de los bordes (cuatro en Apple, con Automix; aquí las tres pedidas, de 101 dp), blanco al 11 % apagadas y al 62 % encendidas con el icono negro al 65 %, dibujo del icono ≈ 19 pt (QUEUE_PILL_ICON 26 dp da 17–18,7); filas de 58 pt con carátula de 48 y 13 pt hasta el texto, título 17 pt y artista 13 pt al 68 %; asa de tres rayas de 21 × 1,3 pt a 4,9 pt, blanco al 28 %; lo de AutoPlay al 43 % bajo «∞ AutoPlay / Similar music will keep playing» al 70 %. Todo en ImmersiveShapes (QUEUE_*, HANDLE_*); QueueRenderTest lo dibuja a 393 dp y se midió: píldoras 32–133, 146–247, 260–361 dp × 38, filas cada 58 dp, rayas cada 5 dp. `reorderHandle(onHold)`: mantener y soltar sin mover llama a onHold (opciones), arrastrar mueve (HoldToMoveTest). `PlayerConnection.setContinuous`: guarda el ajuste, al encender en la última canción pide la mezcla al momento y al apagar quita `autoplayStillToPlay` (las de reproducción automática después de la que suena, en el orden de reproducción, también en aleatorio; AutoplayStillToPlayTest); lo que llega de Jellyfin con el ajuste ya apagado no se añade. Letra: `LyricsChrome`/`LyricsChromeBox` guardan el alto de los controles (heightIn mientras están ocultos), así el hueco de la letra no cambia; la letra se alarga por debajo (extendLyricsBelow + contentPadding) y `coveredBelow` dibuja su fundido de 56 dp justo encima de los controles según `shown` (solo en el dibujo). Fundido y bajada de 16 dp en 350 ms EaseInOut (no medido: el 0,35 s habitual de iOS; con «Reducir movimiento», solo el fundido corto). LyricsChromeRenderTest: 100 fotogramas de esconder, mostrar e interrumpir a medias, ninguna línea se mueve; al invertir a medias tarda 2 fotogramas en cambiar de sentido, sin salto. Brillo de la fila levantada (Rubén, 27-oct: «que no aparezcan líneas» al mover): `outerGlow` eran 12 anillos con trazo de paso + 0,5 px, y cada solape dejaba una línea más clara cada 1,3 dp (medido en el render: 62, 59, 59, 64, 68, 64, 64, 71…); ahora es un solo `drawRoundRect` con `BlurMaskFilter` (radio = alcance, 16 dp) recortado por fuera de la tarjeta, que sube sin escalones (49, 49, 50, 50, 51…); en Android 8 (sin desenfoque al dibujar con hardware hasta la API 28) no hay brillo. Mover en la cola (Rubén, 27-oct: «mira si hay algún bug al mover»), grabado fotograma a fotograma con la cola de verdad y un reproductor de prueba que mueve como moveMediaItem de Media3 (QueueDragRenderTest, `QueueList` + `QueueActions`, separados de `QueuePanel` para eso). Tres fallos medidos: (1) la fila sujeta tenía también la animación de sitio de las demás (animateItem de stepAside) y caía 52 dp atrás al pasar cada fila para alcanzarlas después; ahora la sujeta y la que se coloca van sin ella; (2) al soltar, `end()` ponía el desplazamiento a 0 antes de que la fila lo guardara y saltaba 34 dp de golpe; ahora `ListReorder` la desliza a su sitio (`settling`, muelle 520 sin rebote, `offsetOf`); (3) la clave de cada fila llevaba su índice, que cambia en todas las filas entre los dos sitios del movimiento, y al responder el reproductor la fila se rehacía y perdía su animación; ahora `QueueEntry.key` es la canción y su número de copia (`withStableKeys`). Además, la fila sujeta se dibuja contra donde la lista la tiene en ese fotograma (`place`, `offsetOf`): en el primer cambio la lista se recolocaba un fotograma después y la fila caía 52 dp durante 16 ms. Ahora avanza 5,45 dp por fotograma sin saltos y se coloca de forma continua; el test lo comprueba arrastrando con el asa hacia abajo y manteniendo la fila hacia arriba · 2.41.6 páginas guardadas (Rubén, 27-oct: el artista volvía a cargar con un destello oscuro cada vez): LibraryRepository guarda en memoria las últimas 40 páginas de álbum, artista y playlist ya montadas (`shown`, LruCache) y los ViewModel empiezan con ellas (`keptAlbum`/`keptArtist`/`keptPlaylist`), así que la página sale en el primer fotograma y Jellyfin se consulta por detrás; cada copia va con `JsonDiskCache.generation`, que sube con `clear`/`remove`, y tras una edición o un cambio en Jellyfin no se usa. El artista se guarda además en disco como el álbum (`ArtistItems`, los DTO de Jellyfin de cada sección). `AppleLooks.keptArtist`/`keptAlbum`/`keptAlbumFooter` dan lo ya encontrado sin esperar (mapa sincronizado). La primera vez, la página del artista entra con un fundido de 260 ms sobre el esqueleto (`Crossfade`). KeptPagesTest · 2.42.5 (reforma de Inmersivo, fase 4: abrir/cerrar y minirreproductor; Galaxy, Coche, el reloj y Windows sin tocar) Mini medido en las capturas oficiales de Apple (support.apple.com), sacadas con Playwright y medidas con OpenCV: «Use the music player controls on iPhone» (guide/iphone/iph676daac9b, la biblioteca con el MiniPlayer, 814 × 1008 px, pantalla 445,5 px = 393 pt, 1 pt = 1,134 px) para Móvil y «Play music on iPad» (guide/ipad/ipadcdc3376e, 665 × 931 px, pantalla 598 px = 820 pt, 1 pt = 0,729 px) para Tablet. iPhone: cápsula de 351,5 × 48,5 pt a 20,7 pt de los lados y 8,8 pt sobre la barra de pestañas; portada de 30 pt con esquinas de ≈ 5 pt a 17 pt del borde; la tinta del título empieza 7,9 pt tras la portada; «C» del título 9,7 pt y «H» del artista 8,8 pt, los dos en el color del texto; pausa de 15 × 19,4 pt (barras de 0,30 del alto y 0,14 entre ellas, más anchas que las de Now Playing, 0,29 y 0,156) con el centro a 73,2 pt del final; siguiente de 24,7 × 14,1 pt a 28,7 pt; portada, textos y botones centrados al 0,518 del alto (25,1 de 48,5). iPad: cápsula de 65,8 pt, portada de 46,6 pt (esquinas ≈ 5,5 pt), «C» 11,0 pt, «H» 9,6 pt, pausa de 24,7 × 32,9 pt (barras de 9,9 y 4,6), siguiente de 28,8 × 16,4 pt, 44,5 pt entre pausa y siguiente (igual que en el iPhone), contenido al 0,53 del alto. Rubén eligió el 27-oct, a la vista de las medidas: cápsula como Apple (no los 14 dp del encargo), sin línea de progreso, 48 dp de alto en Móvil y, al abrir, solo oscurecer lo de detrás, sin encogerlo. Tablet: 64 dp (el iPad mide 65,8). Todo en ImmersiveShapes (MINI_*). MiniPlayer.kt: MiniStyle, LocalMiniStyle (lo da MainScaffold) y miniPlayerHeight() (CLASSIC = Galaxy y Coche, como estaban); ImmersiveMiniContent con los mismos fundidos de portada (MiniCover: la que se va crece a 1,08, la nueva entra desde 0,94, 420 ms) y de textos que el reproductor; ApplePlayPauseIcon(barShare, gapShare). Las letras se ajustaron con la fuente de la app (Figtree) para que sus mayúsculas midan como las de Apple: título 13,5 sp en seminegrita y artista 12,75 sp (Tablet 15,25 y 13,9), hueco de 7,1 dp. Medido en el dibujo de MiniRenderTest (KALENA_RENDER=1, 393 dp a 3×), Kalena / Apple: cápsula 351,7 × 48,0 / 351,5 × 48,5; portada 30 × 30 a 17,0 / 30 a 16,8; tinta del texto 7,7 / 7,9; «C» 9,7 / 9,7; «H» 9,0 / 8,8; centro de la pausa a 73,2 / 73,2; siguiente 25,0 × 14,0 a 28,8 / 24,7 × 14,1 a 28,7; centros en 25,0–25,2 / 25,1 (en la captura de Apple 1 px = 0,88 pt). Tablet / iPad: «C» 11,0 / 11,0, «H» 9,5 / 9,6, pausa 33 / 32,9 con barras de 9,5 / 9,9, siguiente 29 × 16,5 / 28,8 × 16,4. Cambio de canción fotograma a fotograma: los textos viejos se van entre 64 y 224 ms y los nuevos entran desde 256 ms, nunca los dos enteros. La portada que viaja empieza con las esquinas del mini (PlayerMorph.miniArtCornerPx y miniCornerAt, con MiniCornerTest), redonda en Galaxy y Coche como antes. Abrir en el móvil (§8): lo de detrás se oscurece con negro al 24 % por el progreso de la tarjeta (ImmersiveLayout.SHEET_DIM), medido en el vídeo oficial de la WWDC25 «Build a SwiftUI app with the new design» (developer.apple.com/videos/play/wwdc2025/323, 6:20): el fondo agrupado de iOS (242, 242, 247) se ve a (183, 182, 187) bajo la hoja; 1 − 183/242 = 0,24. Sin medir: la curva (lineal con el progreso); no se encontró un vídeo descargable de Apple Music abriendo Now Playing (YouTube no deja descargar desde el entorno). Tablet (§8, despliegue continuo): la ventana de la biblioteca y TabletBottomBar (barra y mini) se colocan con el progreso del propio panel durante el layout, sin recomponer. Antes la barra iba con su propio tween de 340 ms, el margen derecho cambiaba de golpe al abrir y cerrar, y el hueco de la cámara (inset final) saltaba. TabletUnfoldRenderTest (1280 × 800 dp, el panel con PlayerMorph.Spec; abrir, cerrar y volver a medias) mostró además que la barra se metía bajo el mini desde el 10 % del recorrido (también antes): ahora el mini se queda en su sitio mientras el panel crece de él, el borde izquierdo de la barra va con el panel desde el principio y el derecho espera a PANEL_HANDOFF y sale suave; cada borde se redondea por separado (había bailes de 1 px). Medido: cada borde se mueve en un solo sentido en las cuatro fases y la barra guarda sus 20 px con el mini mientras se ve; comprobado también con el modelo para 1280, 1024 y 800 dp de ancho y paneles de 340 a 440 dp · 2.46.0 (lista de Jorge del 26-oct y dos fallos de la biblioteca; reloj 1.13.1, Windows 1.4.0) Radio en directo (#86): emisoras de Radio Browser (API pública, espejos de1/de2/fi1/nl1, sin nada de Jellyfin) como `Song` con id `radio:<uuid>` (`data/radio/Radio.kt`, `RadioStore`); `StreamResolver` les da su dirección (HLS si `.m3u8`, sin caché), y se las saltan `PlaybackReporter`, Instant Mix, letras y favoritos; logo por `ArtworkProvider` (`radio/<uuid>`, cliente sin token); título en directo por ICY/ID3 (`RadioLive`), reconexión 2-32 s sin cambiar de emisora; `NavSection.RADIO`, `SettingsCategory.RADIO`, carpeta en Auto y botón en Coche; test `RadioTest`. G1 (#82): carrusel plano de Galaxy en `ArtworkView` (vecinas a un 4 % de la portada, gesto propio sobre `CoverSwap` de la reforma de Inmersivo, umbral `SWAP_THRESHOLD`/`SWAP_FLING`). G4 (#81): ondas de One UI (`CREST_OF_BAR` 2, crestas 4.5/3.6/5.2, saturación 0.9/0.65/0.4). Punto 2 (#80): `AppSettings.collapseBars`. Biblioteca (#90): `LibraryReload.needed` no recarga los `Pager` si solo cambian playlists o en los 20 s tras un cambio hecho desde Kalena (`LibraryReloadTest`). (#92): `rememberSaveableStateHolder` por pestaña en `LibraryScreen` y esqueleto en `PagedState` mientras la lista restaurada vuelve. Reloj 1.13.1: icono en curso `drawable/ic_now_playing` (#79); Galaxy `EDGE_GAP` 18 y `ROW_OF_FACE` 30 (#78). Windows 1.4.0 (lista 3 de Jorge y actualizador): `Updater.install` espera a Kalena y a su mpv, `msiexec /l*v` e `install-result.txt` leído una vez al abrir (#87); `WindowChrome` (WM_NCCALCSIZE/WM_NCHITTEST con JNA, HTMAXBUTTON para los diseños de ajuste; vuelve a la barra nativa si falla) y `GalaxyTopBar` con logo y «Kalena» centrados, 4 secciones (`NAV_PLACES`), `Route.Updates` (#93); `PlayerBar` con controles mayores y aro de 4.5 dp en la misma altura de 120 (#94); `WithSidePicture` y nombre de playlist mayor (#95); `PlaylistOrder` compartido con el móvil en `DisplayPreferences` `kalena-playlist-order` y `PlaylistMoves` (#96); radio con mpv `loadfile` sin cabeceras de Jellyfin e `icy-title` (#98); `WindowsTaskbar` con `ITaskbarList3` (botones) y miniatura icónica de DWM (#99) · 2.46.1 (antes 2.42.6; vídeo de Rubén del 27-oct, barra plegada de Móvil) Arreglo: al cerrar el reproductor con la barra plegada, la copia del mini que se desvanece dentro del reproductor (MiniPlayer ghost) no sabía que la barra estaba plegada y enseñaba play y siguiente unos 600 ms (fotogramas 6–24 y 102–132 del vídeo, a 42 fps). Ahora el mini de verdad deja su estado de pliegue en PlayerMorph.miniCompact y la copia usa ese, en Galaxy y en Inmersivo (no cambia el aspecto). Inmersivo, como Apple Music (su barra plegada en las HIG, «Tab bars», tab-bar-with-accessory-collapsed: pestaña actual, el mini con su play y Buscar): el play se queda en el mini y a la derecha va Buscar (SearchPill, marcado si estás en Buscar) en lugar del botón blanco de play (Rubén lo eligió el 27-oct). En Buscar, la de la izquierda es Inicio (sin dos botones iguales). Galaxy conserva su botón de play. Al plegar, solo «siguiente» se va: su hueco se estrecha durante el layout, centrado y sin recortes (antes, al recortarlo, parecía otro símbolo un momento), y se desvanece y encoge a 0,85 desde el centro antes del 35 % del pliegue (ImmersiveMotion.MINI_NEXT_GONE_AT y MINI_NEXT_GONE_SCALE, no medidos: no hay grabación del pliegue de Apple). Medido en MiniRenderTest.foldFrames (la cápsula de 351,6 a 233 dp con la curva y los 560 ms de la barra): el play pasa de 73,2 a 28,5 dp del final de la cápsula (Apple, unos 29 pt en su imagen de la barra plegada), siempre hacia el mismo lado, como mucho 3,7 dp por fotograma · 2.47.0 (antes 2.43.0; Inicio en Inmersivo; Rubén eligió el 27-oct el diseño A del lienzo «Kalena · Inicio en Inmersivo», como Apple Music, y que las secciones cambien cada vez que se entra) Medido en la captura oficial de Home de Apple Music (support.apple.com, «Get personalized recommendations in Music on iPhone», guide/iphone/iph2b1748696, 490 × 1008 px, pantalla 445,5 px = 393 pt): márgenes de 20 pt, títulos de sección de 20 pt en negrita (altura de mayúscula 14,1 pt), 17,6 pt de las mayúsculas del título a las tarjetas, 37,1 pt de una sección a las mayúsculas del siguiente título, tarjetas grandes de 241,7 × 322,9 pt con esquinas de ≈ 14 pt y 10,6 pt entre ellas, estanterías de 157 pt con esquinas de ≈ 6 pt (7 px) y 11,5 pt entre ellas, textos de 13 pt. Todo en ImmersiveHome (ImmersiveDesign.kt); sin medir: el hueco de la portada al texto (7 dp; en la captura lo tapa el minirreproductor). ui/home/ImmersiveHome.kt: HomeShelf, HomeSectionTitle (con flecha si abre algo), FeaturedMixCard («Tus mezclas»: las portadas en 2 × 2 sobre el color de la primera, oscurecido un 35 %, el logo oficial en la esquina y el nombre abajo), ShelfItem y ShelfArtist; se reutilizan MoodCard, PlaylistCard y QuickAccessGrid (margen de 20 dp en Inmersivo). Medido en HomeRenderTest (393 dp, Figtree), Kalena / Apple: mayúsculas 14,0 / 14,1 pt, a 20,3 / 20,7 del borde; título a tarjetas 17,7 / 17,6; tarjeta grande 323 de alto con esquinas de 14; entre secciones 37,3 / 37,1 (TITLE_ABOVE_CAPS = 4,9 dp, medido en el dibujo); esquinas de las estanterías 6 / 6,2. Rotación (HomeRotation.kt): HomeSession guarda una semilla nueva al abrir Kalena y al volver tras 30 min fuera (ProcessLifecycleOwner, instalado en KalenaApp); con la misma semilla, el mismo orden y las mismas elecciones, así que ir a otra pestaña o refrescar no cambia nada. homeOrder: «Tus mezclas» y «Accesos rápidos» primero (si están activadas) y el resto barajado con la semilla; una sesión nueva lleva Inicio arriba. Secciones nuevas, solo en Inmersivo (Galaxy deja su Inicio como estaba; las ocultas se guardan por nombre, así que aparecen solas): «Un día como hoy» (LibraryRepository.datedAlbums: todos los álbumes con fecha, una vez al día en un único archivo de caché, DatedAlbumsCache, porque Jellyfin no filtra por día y mes de cualquier año; onThisDay: hasta 3 días alrededor de hoy en otros años, también cruzando el año nuevo y con el 29 de febrero en el 28; «Cumple N años» el mismo día, «Hace N años» si no), «Para esta hora» (dayPeriod: mañana 6–14, tarde 14–19, tarde-noche 19–22, noche 22–2 y madrugada 2–6, cada una con tres estados de ánimo), «Artista a fondo» (un artista de los recientes y de lo más escuchado, elegido con la semilla; library.artist, con su caché, así que su página luego abre al momento: la tarjeta del artista, 8 canciones y 6 álbumes) y «Porque escuchaste «…»» (uno de los 8 álbumes recientes; LibraryRepository.similarAlbums, Items/{id}/Similar). HomeViewModel.ensureExtras las carga una vez por sesión. Las secciones entran con Modifier.animateItem: fundido de 300 ms y las de debajo se apartan con el muelle .smooth; con «Reducir movimiento», solo un fundido de 160 ms. Comprobado en HomeRenderTest.lateSectionFrames: la sección de debajo baja 264 dp siempre hacia el mismo lado, como mucho 19 dp por fotograma, y la nueva aparece en unos 200 ms. HomeRotationTest: orden, semillas, partes del día, ventana de «Un día como hoy», año nuevo, 29 de febrero y sesiones de 30 min · 2.48.0 (antes 2.44.0; Biblioteca en Inmersivo; Rubén eligió el 27-oct la A del lienzo «Kalena · Biblioteca en Inmersivo» con las píldoras de la B): medido en la captura de la Biblioteca de iPhone de support.apple.com (iphone_mini_library.png, 393 pt = 445,5 px, pantalla desde x 21,5 e y 20 px): título 34 pt (L de 23,8 pt de mayúscula) centrado con la cápsula de 44 pt; de las mayúsculas del título a los fijados 29,6 pt; fijados de 110 pt, 3 columnas, 11,5 pt entre ellos, esquinas ≈ 7 pt (artista redondo), nombre a 13 pt con las mayúsculas 6,7 pt bajo la portada y 148,6 pt de fila a fila; de los últimos nombres a la primera fila 47,6 pt; filas de 52,06 pt con icono centrado en 31,7 pt, texto y separador desde 61,3 pt, separador hasta 16,8 pt del borde, flecha de 10,6 pt a 22,9 pt; de la última línea a «Añadido recientemente» 31 pt; esa cuadrícula a 2 columnas con 11,5 pt. Tokens en ImmersiveDesign.ImmersiveLibrary; columnas por ancho (fijados ≥ 110 pt, recientes ≥ 160 pt: 6 y 4 en una tablet de 840 dp). Comprobado en LibraryRenderTest (KALENA_RENDER): título 23,67 de mayúscula, fijados a 53,34 de las mayúsculas del título (Apple 53,4), nombres a 7,0 (6,7), fila a fila 149,0 (148,6), a la lista 47,66 (47,6), separadores cada 52 de 61,33 a 376,33 (61,3–376,2), flecha 364,3–370,0 (363,9–370,1), «Añadido recientemente» a 31,0 (31,0). Fijados: Pin/Pins/PinStore (DataStore library_pins, JSON; cualquier mezcla y número, en el orden fijado; se refrescan nombre y portada al abrir su página; borrar una playlist la quita); «Fijar en Biblioteca» en el «⋯» de álbum, playlist y artista (nuevo en artista), solo fuera de Galaxy; mantener pulsado un fijado: mover antes/después o dejar de fijar. Secciones: LibrarySectionRoute (empuje, no pestaña) con LibraryScreen (onBack, titleFollowsTab); DownloadsRoute para «Descargadas» con botón de volver. Cabecera de sección: volver y cápsula (Buscar, Ordenar y filtrar u Nueva playlist, Visualización) arriba, título grande debajo (cambia con un fundido corto), y SectionPills: tres capas (cristal, relleno, nombres) para que el relleno pase sobre el cristal y bajo los nombres; el relleno y el desplazamiento de la fila usan el mismo muelle .smooth, así que en pantalla va recto a su sitio (antes, con el desplazamiento por defecto, retrocedía 10 dp al empezar: medido fotograma a fotograma en pillFrames). Reducir movimiento: al momento. Ordenar y filtros (favoritos, año) en un menú con marca en el elegido; los filtros activos salen como chips para quitarlos. PinsTest. Galaxy, Coche, reloj y Windows sin cambios. · 2.49.0 (antes 2.45.0; menús «⋯» de Inmersivo; Rubén eligió el 27-oct la A del lienzo «Kalena · Menús «⋯» en Inmersivo»): medido en la foto de soporte de Apple con el menú «Más» de un álbum abierto (support.apple.com/111118, ios-27-iphone-17-pro-music-album-favorite.png, 402 pt = 586 px, pantalla desde x 87 e y 82 px): panel de 252 pt con su parte de arriba y su lado exterior en los del botón (61,7 y 16,1 pt), esquinas ≈ 28 pt (ajuste de círculo al borde inferior), acciones rápidas con iconos centrados a 28,5 pt y mayúsculas de su nombre a 47,4 pt, primera línea a 78,9 pt, filas de 44 pt con icono centrado a 40,4 pt y texto a 17 pt desde 65,5 pt (A de 11,7 pt), grupos de 62 pt entre líneas, líneas a 26 pt de los lados. Movimiento: WWDC25 «Build a UIKit app with the new design» (sesión 284, 13:31 «the button morphs into the overlay… Menus get this behavior automatically»), menú de adjuntar de Notas en 13:45–13:48 a 29,97 fps: la altura del panel fue 0,21, 0,43, 0,63, 0,79, 0,90, 0,97, 1,00, 1,01, 1,01 del recorrido; el mejor muelle por mínimos cuadrados (inicio libre dentro de un fotograma) es rigidez 250 (respuesta 0,40 s) y amortiguación 0,78, residuo 0,0002; el texto aparece al final (contraste 0,23 al 89 %, 0,62 al 96 %, 0,85 al 99 %): opciones de 85 % a 100 % del crecimiento. Cierre sin referencia: mismo muelle sin rebote. Implementación: MenuHost/MenuOverlay en la caja raíz de MainScaffold (misma ventana, el cristal es liquidGlass con Haze y difumina la página; la página no se oscurece ni difumina, como en iOS); KalenaMenu ancla el panel en la caja del botón (parentLayoutCoordinates), crece de ese rectángulo al final en la fase de layout (sin recomposición por fotograma), las opciones a tamaño final recortadas por la forma que crece; abre hacia abajo desde arriba y hacia arriba desde abajo, siempre dentro de la pantalla; atrás o tocar fuera lo cierra. MenuQuick (acciones rápidas), KalenaMenuDivider, PopupMenuRow; isMenuPanel para no repetir las rápidas como filas. Dentro de otra ventana (hoja) sigue la hoja de cristal; Galaxy y Coche el menú de antes, sin cambios. Comprobado en MenuRenderTest (402 dp): panel 134,0–386,0 × desde 61,7 (Apple 133,9–385,9 y 61,7), iconos rápidos a 28,5 (28,5), mayúsculas a 47,3 (47,4), línea a 79,0 (78,9), texto desde 66,0 (66,4) con A de 12,0 (11,7), icono a 40,3 (40,4); la curva de crecimiento sigue a la de Apple (0,61 a 112 ms, 0,92 a 192 ms) con un 2 % de paso; empieza a moverse el fotograma siguiente a pedirlo (snapshotFlow, sin esperar recomposición). MenuGeometryTest. · 2.50.0 (antes 2.46.0; Buscar en Inmersivo; Rubén eligió el 27-oct la A del lienzo «Kalena · Buscar en Inmersivo» y, por sus géneros mal puestos en Jellyfin, usar los de Apple Music): medido en la foto de la guía de iPhone de iOS 26 «Search for music» (support.apple.com/guide/iphone/iph4b506b24d/26, 393 pt = 445 px, pantalla desde x 21,5 e y 20 px): título 34 pt, de sus mayúsculas a las tarjetas 21,3 pt; tarjetas en dos columnas a 10,6 pt, filas cada 109,5 pt (98,6 de alto, proporción 0,567), esquinas ≈ 14 pt (ajuste de círculo), nombre a 17 pt negrita con sus mayúsculas a 14 pt del lado y 16,8 pt del fondo; barra en Buscar: círculo de Inicio de 48 pt y campo de 48 pt a 12,5 pt. Tokens en ImmersiveDesign.ImmersiveSearch. Comprobado en SearchRenderTest: de las mayúsculas a las tarjetas 21,33 (21,3), tarjeta de 97,0 de alto para 171,2 de ancho (0,567), mayúscula del nombre de 11,67 (11,5) a 16,66 del fondo (16,8). Géneros: AppleGenres (data/artwork), por artista: búsqueda musicArtist con el mismo nombre (dos candidatos como mucho) y lookup de sus álbumes (entity=album, limit 200) con primaryGenreName; se toma el artista que comparte un álbum (o el único con ese nombre si no es corto); cada álbum por su nombre sin extras (mismo o contenido); el que no está toma el género del artista; artista no encontrado o recopilatorio («Various Artists»…): el primer género de Jellyfin. País del dispositivo (España: géneros en español, p. ej. «Música latina», «Hip-Hop/Rap»). Una pregunta cada 3,1 s (el buscador público admite unas 20 por minuto); 403/429 para y sigue después; se guarda cada 10 artistas en apple-genres/genre-index (GenreIndex con versión); artistas revisados al mes; AppleGenresWorker (OneTime, KEEP, con red, reintento lineal de 2 min) al abrir Kalena. Tarjetas: géneros con 2 o más álbumes, más álbumes primero, sin «Otros»; color fijo por nombre (12 tonos con texto blanco legible) y la portada del primer álbum inclinada 12° a la derecha con el color de la tarjeta corriendo sobre su parte izquierda. GenreRoute/GenreScreen: sus álbumes (artista, año) y aleatorio (albumIds). Barra: SearchBarState compartido (LocalSearchBar); en el móvil Inmersivo en Buscar la barra cruza (muelle .smooth) a SearchModeBar, sube con imePadding, el minirreproductor se aparta mientras se escribe y la barra no se pliega; al salir de Buscar se cierra el teclado. Tablet: el campo bajo el título. Resultados: GlassPills (las píldoras de Biblioteca hechas genéricas) y resultRows («Todo»: mejor artista, 5 canciones, 5 álbumes, 3 artistas más, 3 playlists). Ánimos de Inicio: con 20 o más álbumes con género de Apple, cada ánimo son los álbumes cuyo género encaja (MixSource.Albums) y si no, como antes; palabras añadidas: «electrónica», «latina», «cantautores»; Galaxy no usa los de Apple. AppleGenresTest y ResultRowsTest; 350 pruebas en verde. Galaxy, Coche, reloj y Windows sin cambios. · 2.51.0 (antes 2.47.0; fase 5, páginas en Inmersivo; Rubén eligió el 27-oct la A del lienzo «Kalena · Páginas en Inmersivo»: como Apple Music de iOS 26.4/27; solo el móvil de Inmersivo, tablet y Galaxy sin cambios): DetailHero gana `centered` → CenteredHero (fila de botones arriba, portada centrada min(ancho×0,667; 300) con radio 10 y sombra, título 20,5 sp seminegrita, subtítulo al 85 %, meta 12 sp, insignias, fila de botones y notas plegables a 2 líneas); medidas en ImmersiveDetail y comprobadas en DetailRenderTest a 402 dp (portada 268, portada→mayúsculas del título 26,0, título→subtítulo 28,3, subtítulo→meta 25,33, meta→botones 25,0). AlbumScreen: centrada si no hay portada animada (AnimatedPrimaries.isAnimated); con ella sigue fullBleed. PlaylistScreen: centrada en COMPACT fuera de Galaxy, fondo pageTone(colors.tone), botones Aleatorio (RoundAction), Reproducir y Descargar (rememberOfflineQuick). RoundAction gana `size`. Artista: HeroRoundButton y HeroPlayButton ganan `size` (44 y 68 en el móvil de Inmersivo, 48/72 en el resto), ArtistName `size` (32 sp), fila con NAME_TO_BUTTONS_PAD 6,1 y BUTTONS_TO_CARD_PAD 18,4; LatestCards gana `ios27` (márgenes 19, alto 116, portada 92, relleno 11,7, radio 20); medido en ArtistRenderTest a 402 dp: base del nombre→botones 22,0-22,3, botones→tarjeta 22,7, tarjeta 116,0 (objetivo 22,4/22,4/116). · 2.51.1 (antes 2.47.1; vídeos de Rubén del 27-oct en la tablet en horizontal, medidos fotograma a fotograma): CardTransform. (1) cardFrame escalaba la página al ancho de la caja; con la página más ancha que alta, cerca de la tarjeta la caja era más alta que la página escalada: abajo quedaba sin página (corte recto, sin esquinas, la tarjeta de debajo asomando) y la portada saltaba al terminar. Ahora la escala es max(ancho, alto) de la caja / página, la página la cubre centrada a lo ancho y desde arriba, y CardFrame lleva `window` (la parte de la página que se ve, en sus unidades); de pie en el móvil no cambia (sigue mandando el ancho). (2) La portada encima se maquetaba con el tamaño de la caja y devolvía un tamaño mayor que sus restricciones: Compose la recentraba y subía; ahora devuelve el de la página y se coloca centrada en `window`, como recorta Artwork. (3) En su primer fotograma (la página sin colocar) la portada se maquetaba al tamaño de la tarjeta en píxeles y se quedaba dibujada así toda la apertura (una esquina roja en la prueba; en el aparato no se veía); ahora usa ya la ventana inicial. (4) opensFromCard solo aceptaba toques a 96 dp de la portada: tocar el nombre de un chip de Inicio en la tablet (portada a la izquierda) abría deslizando; ahora vale también cualquier toque a lo largo de su fila (±8 dp, TAP_ROW_SLACK_DP). Pruebas: CardTransformRenderTest gana un chip tocado por su extremo y una tercera apertura; CardTransformLandscapeRenderTest (960×600 dp); CardFrameTest.sidewaysThePageCoversTheWholeBox; los mapas de bits de los fotogramas se liberan (en tablet agotaban la memoria). · 2.52.0 (menús de canción en Inmersivo; vídeo de Rubén del 27-oct): MenuHost guarda dónde baja el dedo (Modifier.menuTouches en la caja raíz de MainScaffold, pase Initial). AnchoredMenu (MenuPopup.kt) abre el mismo MenuRequest sin botón propio: crece de la portada bajo el dedo si la hay (CardTransform.coverAt, con su radio: MenuRequest.anchorRadius) o de un círculo de ImmersiveMenu.TOUCH_ANCHOR (36 dp) centrado en el dedo; un toque de más de 1,5 s (TalkBack) crece desde abajo en el centro; al salir de la composición se encoge (open = false) en vez de desaparecer. SongActionsSheet, con LocalMenuHost y tintedMenus() (ahora internal): SongMenuPanel con MenuQuick Siguiente · Al final · Playlist y grupos Descargar | Ir al álbum, Ir al artista(s) | Editar canción, Versión de la letra, Editar letra, Información | acciones extra (temporizador del reproductor); las hojas que salen de él (playlist, artistas, editores) siguen siendo hojas. Galaxy, Coche y dentro de otras hojas (LocalMenuHost null), la hoja de siempre. SongMenuRenderTest: apertura y cierre fotograma a fotograma. · 2.53.0 (vídeos de Rubén del 27/28-oct en la tablet): KalenaSheet en Inmersivo como las hojas de iOS 26 (ImmersiveSheet: flotante a 8 dp de los bordes y sobre la barra de navegación, radio 34 dp en las cuatro esquinas, barrita 36 × 5 a 5 dp, barra de 52 dp con X de cristal de 44 dp a la izquierda y título 17 sp seminegrita centrado con subtítulo; la X cierra con sheetState.hide()); la cabecera con foto pasa a esa barra (SheetHeaderRow quitada). SheetRenderTest dibuja la ventana de la hoja (WindowManagerGlobal.mViews). AppNavigator.go: álbum, artista, playlist y canción ya no usan launchSingleTop (un artista similar reutilizaba la entrada del artista: sin transición, con el desplazamiento del anterior y fuera de la pila); solo no se abre si es la misma página (isShowing). Biblioteca (LibraryHomeCache: fijados y «Añadido recientemente») y GenreScreen (GenreAlbumsCache) muestran lo último en memoria desde el primer fotograma: vacías al recomponerse, la página que volvía no encontraba su tarjeta (encogía hacia el centro y saltaba) y el género volvía arriba. · 2.53.1 (Rubén, 28-oct): homeOrder fija primero QUICK_ACCESS (las 8 píldoras) y luego SMART_MIXES («Tus mezclas»); el resto sigue barajado por sesión; solo Inmersivo (HomeRotationTest actualizado). · 2.54.0 (fase 6, menús contextuales; Rubén 28-oct): CollectionMenu.kt con MenuTarget (OfAlbum, OfPlaylist, OfArtist) y rememberCardMenu(target), que devuelve la pulsación larga (null en Galaxy, Coche o dentro de hojas) y compone el AnchoredMenu mientras está abierto: MenuQuick Reproducir · Aleatorio · Fijar (rememberPinQuick) y filas Reproducir a continuación, Añadir a la cola | Descargar / Eliminar descarga (downloadCollection con las canciones) | Ir al artista (álbumes). Conectado en AlbumCard, ArtistCard, PlaylistCard, ShelfItem de las estanterías de álbumes de Inicio, ShelfArtist, GridAlbum y los LibItem de Álbumes, Artistas y Playlists (ModeGrid.toItem pasa a @Composable; en Playlists no mientras se reordena). SongMenuRenderTest.cardLongPress. · 2.55.0: AppleGenres gana Source.USER, setGenre(albumIds, genre|null) y knownGenres(); refresh no pisa los USER; shelves enseña un género USER aunque tenga un solo álbum (AppleGenresTest). AlbumGenreSheet (ui/search/GenreSheet.kt): campo para uno nuevo, «Usar el de Apple Music» y la lista de los conocidos; se abre desde el «⋯» del álbum (panel), el menú contextual de álbum (CollectionMenu, «Género») y el de canción («Género del álbum»). homeOrder quita MOODS (HIDDEN) y Ajustes → Inicio no lo ofrece fuera de Galaxy (HomeRotationTest). IdentifyScreen (⋯ de cada resultado) y RadioSettings (país) usan KalenaMenu en vez de DropdownMenu: panel en Inmersivo, desplegable en Galaxy; CarHomeScreen conserva el suyo (Coche no se toca). · 2.56.0 (28-oct, Rubén deja atrás Apple Music): git revert -m 1 de los merges #109, #108, #107, #106, #105, #104 (el código queda idéntico a la 2.46.0 de main, 0203d12), #88, #85 y #84 (conflictos solo en documentos y versión, más FullPlayer en la 2.41.5: se queda TransportControls con el «anterior» de la radio); la 2.41.0 (#83) no se revierte porque el carrusel de Galaxy (G1, Leo) se apoya en su código: FullPlayer pone reform = false. Documentos y changelog conservan el historial. Pruebas: todas pasan. · 2.57.0 (repaso de Jorge de la 2.46.0 y de Windows 1.4.0; reloj 1.14.0, Windows 1.5.0) Radio: al volver de pausa, al directo (`PlaybackService.radioAfterPause`, #112); `RadioLive.tidy` pone espacio tras la coma (#113); Editar nombre y logo y «Añadir con dirección» (`RadioStation.customName/customLogo/byAddress`, `RadioEdit.kt`, `Radio.soundsLikeRadio`, #114); «Emisoras de Kalena» (`KalenaStations`, `assets/kalena-radio.json`, publicada por `radio.yml` en la release fija «radio» con --latest=false tras `check_radio.py`; `RadioStore.refresh` sustituye a `seedDefaults` y cambia una vez las de Radio Browser por las de la lista publicada, #119); reproductor de radio propio en Galaxy (`RadioPlayer.kt`, #122). Galaxy: ondas que siguen la música (`AudioLevelMeter` con `TeeAudioProcessor` en `PlayerFactory`, #118); carrusel sin tirón (#115) y con bajada de volumen al arrastrar (`VolumeMixer.dip`, `CarouselDip`, `ACTION_DIP`, vigilante de 2 s, #120). Barra de dos páginas (`BarPages`, `HorizontalPager` en `TabBarItems`, amago en `kalena_hints`; `NavSection.RADIO` fuera de las elegibles, #121). Ajustes: Diseño, Apariencia, Estilo, Opciones del reproductor (#117). Reloj 1.14.0: logo de la radio por clave sin dirección (`Radio.coverKey`, `radioRefForKey`) y reintento de carátulas (`ART_ASK_AGAIN_MS`, #111); `SKIP_OF_FACE` 48 y `ROW_OF_FACE` 36 (#116); `setColor` en la notificación en curso para que la esfera no ponga aro gris (#123). Windows 1.5.0, nueva distribución de Galaxy (maqueta «Kalena Windows · Biblioteca»): `Route.Home` y secciones fijas Biblioteca/Radio con `AppState.section`, fondo `GalaxyBlack`, barra superior transparente con `GalaxyBackButton`, `SectionTab`, `KalenaWordmark` y búsqueda en píldora (`galaxyGlass`), portada `GalaxyHome` (#124); `GalaxyPlaylistPage`, `GalaxyArtistPage`, `GalaxyAlbumPage`, `GalaxySongRow` y aurora `PageGlow`/`PageGlowLayer` (#125); reproductor completo `GalaxyFullPlayerContent` con letra centrada y `FullPlayerAurora` (#126); barra de abajo `GalaxyBar.kt` superpuesta con `LocalBottomInset`, `TimeBar`, `SkipButton`, `PlayButton`, `VolumePill`, y Stop de la radio en `Player.togglePause` (#127); perfil centrado (#128). Se quita «Barra de secciones» de Ajustes de Windows. Pruebas: KalenaStationsTest, CarouselDipTest, AudioLevelMeterTest, SettingsModelsTest, RadioTest y PlayerTest.aStationStopsAndComesBackLive; el CI de Android y de Windows en verde en cada PR. · 2.58.0 (repaso de Jorge de la 2.57.0; reloj 1.15.0, Windows 1.6.0) Barra de tiempo de Galaxy al estilo One UI: tonos OKLCH de la carátula (`ArtworkColors.barTone`, `oklchOf`/`rgbOfOklch`), capas L 0,76/0,78/0,94, `CREST_OF_BAR` 2,0, punto sin aro y `REST_ALPHA` 0,42 (#133). Barra de pestañas: sin los puntitos de página y la segunda página repartida (#131); de 1 a 8 accesos, 4 por página, Radio e Identificar canción elegibles como cualquier sección (#132). Conexión al volver a Kalena: el sondeo usa su propio `ConnectionPool(0, 1, s)`, `AppContainer.forgetIdleConnections()` al volver (en IO, desde `MainActivity`) si estuvo parada (`stoppedAtElapsedRealtime`), las páginas reintentan al reconectar (`PagedState`) y `ConnectionLog` guarda los últimos intentos, visibles en Ajustes (#134). ✓ de playlist tras el ⋮ de cada canción (`PlaylistMembership`, `LocalPlaylistSongIds`, `SongRow.showInPlaylist`, no dentro de una playlist, #137). Coche: el perfil abre con `navigator.openProfile()` (#138); reproductor completo de Galaxy con `GalaxyLayout.TABLET` (no en radio) e inicio con `GalaxyBlack` y píldoras (#139). Radio: la lista «Emisoras de Kalena» lleva logos propios en docs/radio (#145), Europa FM y LOS40 con la emisión de Granada (`EFM_GRANADAAAC`, `LOS40_ASO_GRANADAAAC`; `"spain_only": true` hace que `check_radio.py` cuente el 403 como bloqueo por país, #144) y se quita Radio Browser en móvil y Windows: `KalenaStations.onlyKalena` (el móvil conserva las añadidas con dirección), fuera `radioKalenaMigrated` (#146). Reloj 1.15.0: variantes del icono de la esfera para probar el aro gris (`NowPlayingIcon`: Círculo, Círculo grande, Cuadrado grande, Del aviso; #135); K del icono +15 % con fondo en degradado (#136); controles del tablero (`GalaxyMainScreen`: RING 82, SKIP 60, ROW 50, `CONTROLS_TEXT_SCALE`, menú con `curvedTop`, iconos trazados en `GalaxyRowGlyphs`, #147). Windows 1.6.0: el actualizador vuelve a instalar (error 1622 de Windows Installer al no poder abrir `install.log`, #130); barra de abajo esmerilada con Haze (`LocalBarHaze`, 30 dp, tinte 0,62, #140); carátula ≤ 380 y textos 48/26 (#141); carátula ampliada al pulsarla (`CoverZoom.kt`, `ZoomedPicture`, inclinación 9°, Esc, #142); «Emisoras de Kalena» también en Windows (`desktop/data/KalenaStations.kt`, la lista del móvil copiada en `processResources`, #143). · Windows 1.0.1 (lista 1 de Jorge) · Windows 1.0.1 (lista 1 de Jorge): ventana con la barra de Windows (DWM en colores de Kalena: arrastrar, doble clic, ajustar, Win + flechas), maximizada la primera vez y luego como se dejó (prefs.json: windowBounds/maximized; recolocada si el monitor ya no está); listas con barra fina (ScrollList/ScrollGrid) y teclado (flechas, Re Pág/Av Pág, Inicio/Fin vía AppState.scrollKeys, animado en el scope de la pantalla); Cover vuelve a la imagen de la canción nueva al cambiar (produceState conservaba la anterior); artistas sin repetir en Buscar y en la pestaña Artistas; failureText: las cancelaciones no se muestran y ningún error en inglés llega a la pantalla. · Windows 1.1.0 actualizador propio: el CI sube kalena-windows.json (versión, nombre del MSI, SHA-256, tamaño) después del MSI a la release «windows»; Kalena lo mira 8 s después de abrir y cada 12 h (Ajustes → «Actualizaciones de Kalena» para buscar a mano), descarga el MSI a %TEMP%\Kalena-update comprobando el SHA-256 (si no coincide se borra), y al «Reiniciar ahora» lanza PowerShell oculto (-EncodedCommand) que espera 2 s, ejecuta msiexec /i /passive /norestart (instalación por usuario, sin administrador) y vuelve a abrir Kalena (jpackage.app-path). Diseño Fluent de Windows 11 (ui/Fluent.kt: Segoe UI Variable, iconos Segoe Fluent Icons/MDL2, color de acento de Windows leído de AccentPalette, botones, barra de progreso, InfoBar arriba y página tipo Windows Update), igual en Galaxy e Inmersivo y sin nada del diseño de Android. Las versiones anteriores a la 1.1.0 no tienen actualizador: hay que instalar la 1.1.0 a mano una vez · 3.0.0 estilo Material (sustituye a Inmersivo): Material 3 Expressive oscuro con el esquema de la portada (Material Color Utilities en Kotlin, spec 2021, igual que el prototipo; ui/material), Google Sans Flex, barra y pestañas fijas, reproductor con grupo de botones, Buscar, Radio propia, Perfil con «Tu mes», fijados en Biblioteca, widget Material, traducción por streaming (Gemini SSE) y capturas fotograma a fotograma con Robolectric (-Pshots). · 3.0.1 (repaso de Jorge de la 3.0.0, OK de Rubén pasado por Jorge; reloj 1.15.1) Fluidez de Material (#159): `rememberCoverColorScheme` da el mismo `ColorScheme` mientras no cambian los colores (MaterialTheme lo lee como local estático) y cambia en 12 pasos; `SonoraRoot` solo lee la carátula (`CoverReader`); carátula MEDIUM bajo la LARGE en las páginas; desenfoques de artista y letra en `graphicsLayer.renderEffect`. `MSym` centrado con la línea natural de la fuente (#162). Ajustes iguales (`settingsHomeGroups`, #151); barra única por posición (`NavSection.pages(slots, keep)`, `identifyInSearch` nulo = Buscar en Material, barra en Galaxy, #154); Visualización y buscador en la Biblioteca de Material (`nativeConfig`, `gridMinWidth`, `searchInBar`, #156); ✓ de playlist en Material (`MaterialInPlaylistMark`, #155); Galaxy con el Perfil del mes (#152) y la Radio de Material (#153); logos sin icono detrás (#157) y dentro del APK (`bundleRadioLogos`, `Radio.bundledLogoUri`, #158); carátula de lo que suena en la radio (`LiveCover`: biblioteca y luego iTunes, #161); mini con progreso de lado a lado y deslizar sin atascos (#160); reloj: variantes «Fondo negro» y «Ninguno» del icono de la esfera (#149). · 3.0.2 la lista de 21 puntos de Rubén del 3-nov: en tablet, el reproductor Material en el panel lateral y a pantalla completa, abriéndose desde el mini como en el móvil; menú ⋮ y pulsación larga en las canciones de álbumes, playlists, artistas, Biblioteca, Buscar y «Tu semana»; la cola se reordena arrastrando; gesto de atrás predictivo que encoge y desvanece la página; la cabecera de álbumes se asienta al deslizar; animaciones de aleatorio y repetir; letra sin «…» ni brillo; traducción con Google Translate (Gemini solo si falla); portada en directo de la radio en el reproductor y el mini, sin la K detrás de los logos; foto de artista sin recortes; logos oficiales de Dolby Atmos y Hi-Res; hojas Material de playlist, temporizador, calidad y ecualizador; sin «Dónde suena» ni aviso en la mezcla de un artista · 3.0.3 (reloj 1.15.2, Windows 1.6.1): repaso de Jorge de la 3.0.2 (#165–#182) — entrada «Aurora» de Galaxy con la paleta, paleta y tipografía propias de Material, apartados de Biblioteca, vídeo del artista y carátulas animadas en Material, Perfil unificado, ondas de Galaxy, tablet (barra, Material, radio sin pantalla completa), cola de radio que no se borra, reloj «Sesión de música» y controles retocados, atrás del perfil en Windows · 3.0.4 (reloj 1.15.2 → 1.15.3): más del repaso de Jorge (#184–#193) — barra de Galaxy con el color más vivo y aro blanco, barras de la tablet de Galaxy centradas con el tamaño de Material, contraste de la K en la entrada, entrada de Material desde el logo de Android hasta la K de Inicio, «Logo de Kalena» en Material, karaoke de Material, vuelta a la tarjeta, franja del artista en tablet, Perfil y Radio sin botones sobrantes, reloj con una sola entrada en «Sesión de música» · 3.0.5 (reloj 1.15.3 sin cambios): tablet (#195) — el gesto de atrás hace las mismas animaciones que el botón (antes la página se encogía a 0,7 y se quedaba parada), la foto del artista de Material sin la inicial mientras carga; entrada de Material (#196) que decide cuándo volar en tiempo real · 3.0.6 karaoke en la vista previa de la letra y cambios de línea sin parpadeo, «Editar letra», «Versión de la letra» y «Editar canción» en el menú de canción de Material, logo del artista en su página de Material (Apple Music o Jellyfin), y el gesto de atrás hacia la tarjeta sigue al dedo: la página se encoge poco a poco y entra en su tarjeta, sin desaparecer de golpe al empezar ni volver de golpe al cancelar · 3.0.10 Material: álbumes, artistas y playlists se abren desde su portada y se cierran hacia ella (la ventana se recoge hasta la portada y la portada viaja a su tarjeta); de internet solo letras por sílabas: nueva fuente lrc.red (con voces de fondo) y fuera KuGou y LRCLIB (sin sílabas, la de Jellyfin); las canciones sin letra por sílabas la vuelven a buscar; página de artista sin la línea clara bajo la foto al deslizar · 3.1.0 Material: «Estadísticas de escucha» como las de Spotify: semana, mes y año con minutos, artista, canción y álbum top (con lo que suben o bajan), sus listas, la gráfica de minutos y los periodos anteriores; se abren desde un icono arriba a la derecha del Perfil de Material, que deja de tener «Tu mes en Kalena»; fotos de artistas sin iniciales mientras llegan y reintento de imágenes que fallan hasta que cargan; portadas de las píldoras de Inicio leídas por adelantado y sin fundido para las que ya están en el móvil; letra completa de Material con el borde de arriba difuminado · 3.1.1 Galaxy al día: estadísticas de escucha en Galaxy, barra de letra en su reproductor, el artista del reproductor lleva a su página, K de playlists igual en los dos estilos · 3.1.2 fotos de artistas: la que no carga ya no deja un cuadrado vacío (fallo de la 3.1.0) y la foto de Apple Music por delante de la de Jellyfin; coros en la letra completa de Material; lrc.red como primera fuente de letras (también sobre la de Jellyfin, y se guarda allí); gráfica de minutos que se toca · 3.1.3 pantallas que quedaban en Galaxy, a Material: «Sin conexión» (sin la explicación bajo el título), Actualizaciones, la página de una canción, Identificar y las secciones de Biblioteca fijadas en la barra; en la tablet, Estadísticas y esas pantallas en una columna centrada; subidas en verde y bajadas en rojo; el relleno de la letra sin tirones; «Mejorar todas las letras» · 3.1.4 retoques de Galaxy (Leo) · 3.1.5 reloj 1.16.0, Galaxy y fotos de artistas a mano (Leo) · 3.1.6 «Mejorar todas las letras» sin pararse (trabajo en primer plano con notificación de progreso; una canción que falla no frena las demás); el aviso sin conexión, chip de Material; lrc.red también sobre las letras editadas; «Reproducir» sin cortar; el ⋮ de las tarjetas sobre un degradado; una sola animación al volver (siempre a la portada) · 3.1.7 «Sin poder revisar»: qué canciones no pudo revisar «Mejorar todas las letras», para hacerlo a mano; editores, ventana de versión nueva, Radio y hojas a Material; el artista se abre con la foto de su tarjeta viajando, sin recuadro oscuro; barra de progreso fluida y con la onda de Material 3 · 3.1.10 letras solo de lrc.red (por sílabas, palabras o líneas) y fuera «Versión de la letra»; la portada vuela solo desde la tarjeta pulsada · 3.1.11 la de lrc.red siempre (también sobre la mejor sincronizada de Jellyfin y las editadas antes) · 3.1.12 la página de artista de Material con las colaboraciones y todos los artistas de cada canción; lrc.red se busca sin lo que va entre paréntesis

## Caché, precarga y descargas (1.2.0)

- `player/cache/MediaCaches`: dos `SimpleCache` separados. `media-auto` (cacheDir, evictor LRU con
  límite ajustable) y `media-offline` (filesDir, `NoOpCacheEvictor`: solo se borra a mano).
- `player/cache/CachingDataSources`: descargas (solo lectura) → caché automática (escribe si está
  activada) → Jellyfin. Solo pasan por la caché las claves estables (`orig:{id}`, `dl{bitrate}:{id}`);
  el HLS transcodificado va directo a la red como antes. `FLAG_IGNORE_CACHE_ON_ERROR` garantiza que un
  fallo de caché nunca impide reproducir.
- `player/cache/Preloader`: `CacheWriter` de la siguiente pista (5 s después de empezar la actual).
- `offline/OfflineManager` + `SonoraDownloadService`: `DownloadManager` de Media3. Requisito de red
  `NETWORK_UNMETERED` con «solo Wi-Fi». Metadatos de cada descarga en `DownloadRequest.data`;
  álbumes/playlists en `files/offline/collections.json`. Portadas en `files/offline/artwork`
  (usadas automáticamente por `Artwork`) y letras en `files/offline/lyrics`.
- Diseño: `ui/theme/Shapes.kt` (radios: portadas con radio adaptativo al tamaño, contenedores 28 dp,
  píldoras) y `ui/theme/Motion.kt` (curvas y duraciones). Las pantallas no definen radios propios.
- Sin conexión: `EndpointManager.awaitEndpointBlocking` deja de esperar a los 1,5 s sin red o 3 s
  con el servidor sin responder, así las pantallas muestran enseguida lo guardado (caché de
  metadatos, descargas, letras). Un aviso discreto aparece tras 2 s sin conexión.
- Reproductor: `ui/player/PlayerMorph.kt` lleva el progreso 0–1 de la transformación
  mini-reproductor ⇄ reproductor (animación o dedo). `MainScaffold.PlayerOverlay` recorta el
  reproductor a un panel que crece desde la cápsula; `MorphingCover` lleva la portada desde la
  redonda pequeña hasta la grande; textos y controles se funden.
- Conexión: una ronda de sondeo fallida no basta para declarar «sin conexión»; se repite con
  tiempos más generosos. Un timeout de una petición («lento») vuelve a comprobar en segundo plano
  sin dejar de estar conectado; solo «conexión rechazada / sin ruta / host desconocido» corta.
- Perfil: `UserRepository` guarda el último perfil (`metadata`) y se refresca cada vez que la
  conexión con Jellyfin queda lista, así la foto de la barra aparece al iniciar.
- Modos de pantalla (Ajustes → Apariencia → Modo de pantalla, `AppSettings.screenMode`; sin elegir:
  Móvil en teléfonos y Tablet en pantallas grandes). `MainActivity` fija la orientación (Móvil →
  vertical; Tablet/Coche → horizontal por sensor, aunque el giro automático esté desactivado).
  `SonoraRoot` crea un `MainScaffold` por modo: Móvil = la interfaz de siempre; Tablet = contenido
  a todo el ancho con barra (izquierda) y mini-reproductor (derecha) abajo; Coche = `CarHomeScreen`
  (playlists) con mini-reproductor y perfil abajo. La reproducción no se toca al cambiar de modo.
- Controles animados: `ui/components/ControlAnimations.kt` (`SkipIcon` dibujado para poder mover
  la flecha, `PlayPauseIcon`, `FavoriteIcon`, `ShuffleIcon` (las flechas se cruzan de nuevo),
  `BackArrowIcon` (entra deslizando y se inclina a la izquierda al pulsar), `popOnChange`, `pressScale`).
  Respetan «Reducir movimiento».
- Posición: `PlayerConnection.seekTo` usa «ir al elemento + posición», que se acepta también con el
  reproductor sin preparar (cola restaurada y en pausa); `SeekBar` mantiene la posición pedida hasta
  que el reproductor la confirma.
- Kalena Connect: `AudioOutputInspector.preferredDeviceId` = salida elegida; el nombre mostrado es
  el de ese dispositivo (Android seguiría nombrando la ruta anterior). Se revisa además al
  inicializar el AudioTrack y cada 4 s; si el dispositivo elegido desaparece, vuelve a automático.
- Karaoke animado: `ui/player/KaraokeText.kt` dibuja cada letra por separado (medidas con
  `TextMeasurer`, colocadas donde las pone la línea completa): las pendientes esperan un poco más
  abajo y suben al cantarse; una palabra sostenida (`KaraokeWord.endKnown` y duración larga y lenta
  por letra) crece ligeramente y brilla (sombra difuminada) mientras dura. Las palabras con final
  estimado (sincronía por línea, o última palabra sin marca de fin) nunca brillan.
- Pausas instrumentales: `Lyrics.gaps()` (antes de la primera línea si empieza tarde, en líneas
  vacías y, si se conoce el final de la última palabra, en silencios largos). `InterludeDots`
  enciende los tres puntos a lo largo de la pausa, respira y se desvanece justo antes de la línea
  siguiente. Las líneas vacías ya no se muestran («♪»).
- Actualizaciones: `data/update/UpdateManager.kt` lee la última release pública de GitHub
  (`BuildConfig.UPDATE_REPO` = `RubenGB99/kalena-releases`, público y solo con las APK, sin token), descarga el APK por HTTPS con un cliente sin
  interceptores (nunca viaja la sesión de Jellyfin) a la caché privada, comprueba que es Kalena, más
  nueva y con la misma firma, y lo entrega a `PackageInstaller`: Android siempre pide confirmación
  (y la primera vez, permiso de «instalar apps desconocidas»). «No recordar» guarda la versión en
  `skippedUpdate`. Las novedades salen del historial de este documento (CI las pone en la release
  entre `<!-- kalena-notes -->`). El código está en un repositorio privado; CI publica la APK firmada en ese repositorio público con el secreto `RELEASES_TOKEN` (token con permiso solo sobre él).
- Cristal esmerilado (`LiquidGlass.kt`): desenfoque real (Haze) + tinte `frostedBase` (un único
  tono para Oscuro y Negro; en Claro, blanco con un 5 % del acento), grano fino, borde de 1 dp más
  claro arriba y un brillo superior muy discreto. Diálogos y hojas: `frostedSurface` (igual en
  Oscuro y Negro) y `FrostedBackdrop()` (Android 12+: desenfoca la pantalla de detrás si el
  dispositivo lo permite).
- Reproductor en Tablet (`MainScaffold`): MINI → INTEGRADA (panel lateral, ~30 % del ancho,
  340–440 dp) → COMPLETA. `tabletFull` indica la completa; el minirreproductor (toque o deslizar)
  solo abre el panel; cerrar la completa (botón, atrás, deslizar o navegar) vuelve al panel. La
  transformación (`PlayerMorph.fromPanel`) parte del panel y de su portada (`panelBounds`,
  `panelArt`); la completa aparece con un fundido sobre el panel. Con el panel abierto la barra
  inferior se centra en el espacio libre (70 %, máx. 520 dp). El ajuste `tabletPlayerView` ya no
  se usa.
- Modo sin conexión (`rememberOfflineMode`): cuenta desde que se perdió la conexión; sin red, 6 s;
  con red y el servidor sin responder, 25 s; con red y el servidor lento o con error temporal,
  60 s. Mientras se comprueba no decide.
- Logo: sigue el acento de la paleta; la paleta predeterminada `AccentPalette.KALENA` usa el color
  oficial #3D7F7E (`KalenaLogoColor`), igual que el icono (`ic_launcher_foreground` sobre negro).
  Migración única (`palette_default_kalena`): quien tenía Atardecer (el antiguo valor por
  defecto) pasa a Kalena.
- Nombre «Kalena»: imagen oficial de Rubén (`res/drawable-nodpi/kalena_wordmark.png`, recorte
  exacto en máscara blanca) dibujada con `KalenaName` en el color del texto; no se usa ninguna
  tipografía. Apertura (2.18.0, opción E de Jorge): `StartIntro`, solo en arranque en frío. El
  logo son las tres piezas oficiales (`kalena_logo_nota`, `_brazo_superior`, `_brazo_inferior`,
  recortadas de un marco común de 1313 × 1198 px; sus posiciones y los puntos de giro están en
  `StartIntro.kt`). En Android 12+ la pantalla de arranque del sistema usa `kalena_splash_icon`
  (las mismas piezas, el marco ocupa la mitad central del icono; `values-v31/themes.xml`) y
  `StartIntroState.onActivityCreated` lee dónde la pintó Android (`setOnExitAnimationListener`)
  para empezar justo encima y quitarla dos fotogramas después: sin salto. Golpe de la nota,
  brazos en diapasón, dos aros y zoom por el hueco de la K hasta Inicio, que entra desde el 114 %
  (`StartIntroState.contentScale`). El zoom espera a `StartIntroState.ready` (Inicio o Coche con
  contenido, o el inicio de sesión; como mucho 4 s). Con «Reducir movimiento», fundido de 200 ms.
  La comprobación de actualizaciones y la entrada del inicio de sesión esperan a que termine
  (`StartIntroState.done`).
- Tablet, mini ⇄ integrada (igual que el reproductor de Móvil): `panelMorph` (0–1, muelle
  `PlayerMorph.Spec`). El panel, en su sitio, se recorta con `SheetShape` desde la píldora del
  minirreproductor hasta su tamaño; la portada viaja de la redonda pequeña a la del panel
  (`PanelTravellingCover`); el contenido del panel aparece en la segunda mitad. El contenido de
  Kalena cambia de ancho una sola vez al empezar cada transición (sin recolocarse en cada
  fotograma). Por debajo del 25 % el minirreproductor real está debajo y el panel se funde con él
  (sin parpadeo). Con el panel, el contenido es una superficie redondeada con borde fino y un
  canal (`PANEL_GAP`) negro (gris claro en Claro). Integrada → completa: la completa crece desde
  el rectángulo del panel (`PlayerMorph.fromPanel`).
- Perfil: sin barra inferior (Móvil y Tablet) y con `SettingsBackButton`; se abre como página
  (`AppNavigator.openProfile`), así atrás vuelve a la pantalla exacta de antes.
- Reproductor de Móvil (`FullPlayer`, panel NONE): portada y vista previa de letra forman un bloque
  (14 dp entre ambas) centrado en el espacio libre, con el mismo hueco arriba y abajo; la portada
  mantiene su tamaño salvo en pantallas muy bajas. La frase ocupa un hueco fijo de dos líneas
  (`previewSlot`, del estilo titleMedium), alineada arriba.
- Letra completa: sin pie de origen/sincronización; `extendLyricsBelow` mide la lista más alta que
  su hueco (barra de navegación y margen inferior) para que llegue al borde de la pantalla; el
  `AnimatedContent` del panel no recorta (`SizeTransform(clip = false)`).
- Identificar canción (prueba con AudD): `data/recognition/`. `RecognitionProvider` (contrato:
  `availability()` + `identify(AudioClip)`, una petición) ← `AuddRecognitionProvider` (OkHttp sobre
  `bareClient`, `retryOnConnectionFailure(false)`, timeouts 10/30/30 s, total 45 s; multipart
  `api_token` + `return=apple_music,spotify` + `market=es` + `file=clip.wav`). `AuddEndpoint` decide
  URL y credenciales: hoy `DirectAuddEndpoint` (token de `AuddTokenStore`, DataStore «audd» cifrado
  con `KeystoreCipher("kalena_audd_key")`); el futuro Worker es otra implementación. Parser
  (`AuddResponseParser`) solo con campos oficiales: título, artista, álbum, fecha, sello, `timecode`,
  `song_link`, `apple_music` (ISRC, duración, portada `{w}x{h}`→600), `spotify` (id,
  `external_urls.spotify`, nombre, artistas, álbum, `external_ids.isrc`). Errores AudD: 900/903/904/905
  token, 901/902 cuota (se recuerda y no se envía nada más), 611 límite, 300/400/500 audio. 
  `SongRecognitionService`: disponibilidad → permiso → Internet → graba 10 s (44,1 kHz mono 16-bit,
  `MicrophoneCapture`, se cierra al completar) → WAV en memoria (`AudioClip`) → una petición →
  `SpotifyLinks.check` → borra muestras; registra cada intento en `RecognitionTrialLog`
  (`files/recognition/trial-log.jsonl`, máx. 300, solo metadatos). `SpotifyCheck`: `IsrcMatch` y
  `TitleArtistMatch` se ofrecen; `Mismatch`/`InvalidUrl`/`Absent` no. UI `ui/identify/`: estado
  inicial Idle (nunca escucha sola), token, permiso, escuchando (cuenta atrás), identificando,
  resultado, sin resultado, error; sección «Fase de prueba» (copiar/borrar registro, cambiar token).
  Navegación: acceso fijo `IdentifyTab` (icono `Hearing`) entre los 3 configurables y Perfil (no en
  «Sin conexión» ni en Coche). `RECORD_AUDIO` en el manifiesto.
- Primera pantalla (`LoginScreen`): `LoginBrand` = logo oficial (112 dp, color de la paleta)
  sobre «Kalena» en Manrope Bold. Entrada con `rememberLoginIntro` (1,1 s; logo → nombre → lema → formulario;
  con «Reducir movimiento» solo un fundido corto).
- Cristal: la intensidad es fija (`GLASS_INTENSITY` en `SonoraRoot`); el ajuste guardado
  `glassIntensity` ya no se usa ni se muestra.
- Pantalla de actualización (`ui/update/UpdateScreen.kt`, Móvil y Tablet; Coche mantiene
  `UpdateDialog`; se dibuja dentro de la app, no como ventana de diálogo, para respetar las barras
  del sistema): cabecera, resumen (instalada → nueva, nº de versiones nuevas y recuento por
  tipo) y línea de tiempo de versiones (Última, Instalada, «Versiones anteriores»), cada una
  desplegable con sus cambios agrupados (Novedades, Mejoras, Correcciones; «Mostrar todos» a
  partir de 4). En pantallas anchas, resumen y botones a la izquierda e historial a la derecha.
  Al descargar, pantalla de progreso con anillo; al instalar, logo latiendo. El historial sale
  de `docs/changelog.json`, que CI publica como `kalena-changelog.json` junto a la APK
  (`AppUpdate.changelogUrl`); sin él se muestran solo las notas de la versión nueva.
- Aviso de versión nueva (`data/update/UpdateCheckWorker.kt`, WorkManager): cada 30 min con conexión,
  también con la app cerrada, consulta la última release (`UpdateManager.findInBackground`: nunca
  en compilaciones de prueba ni para la versión marcada «No recordar») y publica una notificación
  en el canal «Actualizaciones» («Actualización de Kalena disponible», con botón «Novedades»), una sola vez por versión (`kalena_updates/notified_version`). Si
  Kalena está en pantalla no notifica (ya sale la ventana al abrir). Al tocarla, `MainActivity`
  recibe `EXTRA_SHOW_UPDATE` y llama a `checkNow()`. No descarga ni instala nada por su cuenta.
- Firma: clave privada solo en los secrets de GitHub. CI firma la APK con `apksigner` añadiendo la
  prueba de rotación `keystore/kalena-signing.lineage` (clave antigua → nueva, la antigua sin
  capacidad de *rollback*; `--rotation-min-sdk-version 28`). `UpdateManager.verify` acepta una APK
  cuya historia de certificados incluye el de la app instalada.
- Móvil, barra que se contrae (`ui/navigation/CollapsingTabBar.kt`): `TabBarCollapse` escucha el
  desplazamiento vertical real del contenido (`NestedScrollConnection.onPostScroll`, solo lo que
  la lista ha movido) y lleva un progreso 0–1 que sigue al dedo a lo largo de 80 dp; al soltar (y
  tras el fling) se asienta en el estado más cercano según la dirección. `CollapsingTabBar` coloca
  minirreproductor, barra y botón Buscar con un único `Layout`: la cápsula de la barra se encoge
  hacia la izquierda hasta ser el botón Inicio, Buscar aparece a la derecha y el minirreproductor
  baja entre ambos (pliega el botón «siguiente», parámetro `compact`). Cada pantalla nueva empieza
  con la barra entera; sin conexión no se contrae. «Reducir movimiento»: cambia de estado tras un
  desplazamiento corto con un fundido rápido. Tablet y Coche siguen usando `FloatingTabBar`.
- Barra de progreso (`AppSettings.progressStyle`, `ui/player/ProgressStyles.kt`): `SeekBar` mantiene
  posición, toques, arrastre y accesibilidad; `ProgressTrack` solo dibuja el estilo (Clásica,
  Cápsula, Con punto, Onda). La onda solo se mueve mientras suena (plana en pausa o al arrastrar,
  quieta con «Reducir movimiento»). El diálogo de Ajustes muestra una muestra de cada estilo.
- Tablet: navegación a la izquierda y minirreproductor a la derecha (desde la 1.0.5).
- Tablet, vistas del reproductor (`TabletPlayerView`): pantalla completa (la de siempre) o panel
  lateral (`PlayerSidePanel`) acoplado a la derecha; el botón junto a la flecha alterna entre ambas
  y la elección se guarda. Con el panel abierto se sigue navegando a la izquierda.
- Coche: `CarHomeScreen` calcula columnas y filas a partir del espacio real (1 fila en móvil, 2 en
  tablet; menos columnas si hay pocas playlists) para que las tarjetas llenen la pantalla.
- Pantalla de letra (móvil): `FullPlayer` observa los gestos sin consumirlos; arriba o 1,5 s sin
  tocar ocultan los controles de reproducción, abajo los muestra.
- Karaoke: `Lyrics.karaokeWords()` da el tiempo de cada palabra (cues reales de Jellyfin / LRC
  mejorado; con sincronización por línea, estimado por longitud sin pasar de la línea siguiente,
  y la vista lo indica como «aproximado»). `KaraokeText` pinta el relleno con una máscara por
  línea visual leída en la fase de dibujo (cada fotograma, sin recomponer).
- Letras sin conexión: `LyricsRepository` lee primero lo guardado (descargas → `files/offline/lyrics`,
  resto → `files/lyrics-cache`, `JsonDiskCache` con límite de 3000 entradas, se borran las menos
  usadas). `PlaybackService` guarda 4 s después de cada cambio de pista la letra de la actual y la
  siguiente (`prefetch`: solo Jellyfin, solo si `HasLyrics`, nunca dos veces). Ajustes → Letras.
- `StreamResolver`: si una canción está descargada o entera en la caché, se reproduce desde el móvil
  sea cual sea la calidad de streaming.
- `PlaybackService`: ante un fallo de red espera 15 s a Jellyfin; si la canción actual no está en el
  móvil y alguna posterior sí, continúa con esa. Máximo dos saltos automáticos por minuto; al tercero
  pausa (evita cascadas).

## Preferencias de interfaz (1.2.0)

- Barra inferior: `NavSection` (3 posiciones + Perfil fijo), rutas `SongsRoute`, `AlbumsRoute`…
  que reutilizan `LibraryScreen` con una sola pestaña.
- Modos de visualización: `ViewSection` / `ViewMode` / `ViewConfig`, guardados por sección en
  `view_configs`. Solo se ofrecen los modos compatibles con cada sección.
- Reproductor, controles y letras: campos de `AppSettings` leídos por `FullPlayer`, `PlayerControls`
  y `LyricsView`. Tema «Negro» (AMOLED) y color dinámico (Material You, Android 12+).; cabecera de artista (`HeroPhoto`): en móvil la cabecera toma la forma de la foto (`aspectRatio(shape.coerceIn(1/1,24, 1))`, la forma se lee al cargarla y hasta entonces se supone cuadrada), así la foto la llena entera y sin nada añadido; en tablet, si la foto mide menos de `WIDE_FIT_BELOW` 1,5 de ancho/alto (leído con `onPicture` de `Artwork` o `onSuccess` de Coil; hasta que carga se supone 16:9 para la ancha de Apple o el fondo de Jellyfin y 1 para la foto), se dibuja entera a todo el alto de la franja (`fillMaxHeight` + `aspectRatio`) con los lados fundidos (máscara `DstIn` en capa `Offscreen`), y a los lados `EdgeSides`: la foto leída a 200 px (`EDGE_SOURCE_PX`), y por cada fila el color medio de su 3 % exterior de cada lado (`EDGE_COLUMN`), promediado con 10 filas arriba y abajo (`EDGE_SMOOTH`; `edgeColours`, probado en `EdgeColoursTest`), pintado en rectángulos hasta el borde de la pantalla y bajo el borde fundido de la foto (`SIDE_FADE` 0,08 con curva de salida rápida); las anchas se recortan como antes (`WIDE_KEEP_TOP`); el degradado (`drawHeroFade`, en la capa propia de la cabecera): desde `SHADOW_FROM` 0,4 el color de la página con `BlendMode.Luminosity` (la foto baja a su luminosidad sin perder tono ni saturación) y desde `TINT_FROM` 0,75 el color de la página normal, ambos con smoothstep de `FADE_STEPS` 10 paradas (`smoothFrom`); sin `Luminosity` (antes de Android 10) solo el color de la página desde `FADE_FROM` 0,5

## 3.24.0 — Galaxy en negro (2-ene)
Jorge: «parece que ha vomitado un unicornio… lo digo en general» → su idea: «el fondo negro», las tarjetas grises de «Novedades para ti», las de «Radios para ti» con la aurora; colores medidos de los Ajustes de SmartThings (#010101, #161616, líneas #323232); formas del panel rápido. Bocetos aprobados: `docs/bocetos/galaxy-oneui-panel.html`, `galaxy-tablet.html` (el reproductor, la Radio, Ajustes y las barras no se tocan).
- `OneUi.page` #010101, `OneUi.card` #161616, `OneUi.line` #323232. Sin `CoverAurora` de fondo en Inicio, Biblioteca ni Identificar.
- `CoverAurora(top = true)`: el velo de Ajustes (0,35 → 0,78 → 0,93) de arriba abajo de la ventana; `GalaxyCoverGround` (álbum, artista, playlist) y `DetailSkeleton` lo usan.
- `oneUiTone` ya no colorea: gris #161616 fijo. `OneUiAuroraCard(art)`: la aurora dentro de la tarjeta protagonista («Radios para ti» en Inicio, Playlists en Biblioteca). `OneUiWideCard` en gris.
- `Modifier.oneUiGroupRow(first, last, card)`: filas en grupo gris con líneas; canciones de álbum y playlist (en tablet, la tarjeta derecha es gris #161616 en vez de cristal y solo se pintan las líneas). Artista: cada columna de canciones en un grupo gris.
- Emisoras (`OneUiStations…`) y «Esenciales» sin tarjeta.
- Biblioteca: `PillWidget` (Canciones rellena del acento, Descargadas de cristal) + `AlbumsWidget` 3×2 al lado; `ArtistsWidget` sin tarjeta; `PlaylistsWidget` con aurora y 2×2 grande. Fuera `SquareWidget` y los tonos de 1-ene.

## 3.23.5 — Galaxy: el vídeo de la tablet del 1-ene (1-ene)
- `MarqueeText.kt`: en `SyncedMarquee` la vuelta de cada línea larga es la de la más larga (`turn = max(own, overflows.max)`, hueco `turn - width`): van en paralelo y acaban a la vez.
- `GalaxyWidgets.kt`: `OneUiWeekWidget(wide)`, portada `min(alto, ancho - 170 dp × fontScale)` y columna 1,25: la Nº 1 con su texto entero.
- `States.kt`: `DetailSkeleton` en `galaxyNew` dibuja `CoverAurora` de lo que suena y bloques claros (`DetailSkeletonBlocks`).
- `ArtistScreen.kt`: `fillUp` (dos paneles, ≤ `SONGS_PER_COLUMN` canciones y ≤ 3 álbumes/sencillos) muestra «Aparece en» y «Artistas similares» en Galaxy.
- `LibraryRepository.album`: si ≤ `SHORT_ALBUM` (8) canciones y < 3 de «Más de», `Items/{id}/Similar` → `AlbumDetail.similar` («Álbumes parecidos», todos los estilos). Portada de reserva: la de la primera canción que tenga (`album` y `fallbackCover`, en memoria; `AlbumCard` la pide si falta).
- `GalaxyLibraryHome.kt`: disposición B (boceto `docs/bocetos/biblioteca-disposicion.html`): fila de arriba Álbumes 2×2 (peso 1,6) + `SquareWidget` de Canciones y Descargadas, con el tono de la primera playlist girado (`shifted`: −40° y +15°); `ArtistsWidget` y `PlaylistsWidget` como tiras (`StripTitle`, 118 dp o peso 0,62 con `fill`); fuera `TwoByTwo`.
- `libraryOverview` se guarda en `JsonDiskCache` (`library-overview`, no se borra al refrescar); `savedOverview()` en `GalaxyLibraryHome` antes de pedirlo.
- `recentFirst`: `recentlyHeard()` guarda 2 min las 400 canciones oídas (antes, en cada letra de la búsqueda con «Recientes»).

## 3.23.0 — Galaxy: la segunda lista del 31-dic (31-dic)
- `MarqueeText.kt`: `SyncedMarquee` como cinta (texto + hueco de 1/3 + copia sin semántica; `MarqueeSync.overflows` guarda la vuelta entera; sin rebobinar ni `MARQUEE_END_WAIT_MS`).
- `GalaxyWidgets.kt`: `OneUiSongStrip` (2–3 por página en ancho), tira de portadas en `OneUiRadioWide` (≥ 560 dp), `OneUiWeekWidget(wide)` en dos columnas con `Big`, `StationsTwoRows` (alto ≥ 240 dp), `OneUiQuickIcons` con `LoopText`, Nº 1 del móvil sin `clip`. Boceto: `docs/bocetos/huecos.html`.
- `MainScaffold.kt`: barra de tablet Galaxy con pestañas primero.
- `LibraryScreen.kt`: cabecera deslizante en Galaxy (`NestedScrollConnection` + `layout`, `headOffset`), no junto a los widgets ni buscando. `OneUiSegmented` con el nombre centrado (sin relleno de fuente). `GalaxyLibraryHome.kt`: `TwoByTwo` para Artistas y Playlists con `fill`.
- `SongRow.kt`: en Galaxy, número/duración en `textSecondary`, marcas blancas de 18 dp. `AlbumScreen.kt`: `marquee` en Galaxy (≤ 40 pistas).

## 3.22.0 — Galaxy: la lista del 31-dic (31-dic)
- Aurora (`CoverAurora.kt`): tres trozos 46/52/58 s, base blur 76 sat 1.4 brillo 0.92, trozos blur 64 sat 1.5 alfa 0.75, sin manchas vivas; velo según `ArtworkColors.brightness` (arriba 0.24→0.52, abajo 0.44→0.66); `side = true` para Ajustes (velo horizontal 0.35→0.78→0.93); mientras carga, `known.dark`.
- Tablet: marco negro (`MainScaffold`, `PANEL_GAP` alrededor de la ventana y del panel). `OfflineChip` 5 s en Galaxy.
- Equilibrio de tarjetas (`docs/bocetos/equilibrio.html`): `Modifier.oneUiTone(art)` en `GalaxyWidgets.kt` (tarjeta de color con el tono de la portada); Radios y Esenciales de color; Biblioteca Álbumes oscura / Artistas cristal / Playlists y Canciones color / Descargadas cristal / Todo oscura (`Kind`); Buscar Recientes cristal / Géneros oscura / Identificadas color / Explorar sin tarjeta (`GalaxySearchBlock(colour, bare)`); «Más de» del álbum color; píldora del reproductor oscura.
- Ajustes Galaxy (`ui/settings/GalaxySettings.kt`): `GalaxySettings` (aurora lateral, colores oscuros con acento de la aurora aclarado), índice con «Buscar un ajuste», `GalaxyCategoryRow`, paneles en tablet (`settingsBeside()` + `LocalSettingsBeside`), `SettingsTopBar` con ‹, `SettingsGroup`/`SettingDivider` en tarjeta oscura (solo en páginas oscuras). Sin ⌕ ni «¿Buscas algo más?» (paridad, norma del 18-nov). Identificar en Galaxy nuevo, página oscura en los dos temas.
- Identificar Galaxy (opción A): `CoverAurora` detrás en vez de los brillos, `GalaxyIdentifyButton` con ondas (tres aros, 2,4 s; quietos con «Reducir movimiento»), `GalaxySongWindow` con Reproducir/Ver álbum y «Está en tu biblioteca», `HistorySection` por días en bloques cristal/color.
- Biblioteca: `GalaxyLibraryWidgets(fill)` llena la pantalla sin fijados ni «Todo» (Álbumes 4 filas, 5 caras, 8 novedades en el resumen); sin `OneUiSegmented` con `tabletHome`.
- Inicio: Radios antes que Descubre; `OneUiAlbumBento` solo páginas completas; `OneUiWeekWidget` en móvil con la nº 1 a la izquierda y las cuatro siguientes al lado.
- Material sin cambios de aspecto: el bucle de las cuadrículas (`GridLine`) y el fundido de 20 dp solo en Galaxy.
- Arreglos: `SongRow` transparente en Galaxy; `MarqueeText` mide con la fuente del tema y fundido de 20 dp; `TabItem` mide su etiqueta; `GalaxyActionsPill` del ancho de la tarjeta; cola en cristal; una sola línea en `MiniPlayer(bare)`.

## 3.21.0 — Galaxy: Biblioteca, Buscar, barras y reproductor nuevos (30-dic)
Lista cerrada con Jorge (docs/RELEVO.md, 18 puntos), bocetos aprobados (bocetos/ en la sesión; aurora en `docs/bocetos/aurora-nueva.html`).
- `ui/theme/CoverAurora.kt`: base (portada entera, blur 60, sat 1.8) + `Pieces` (cuatro cuartos, blur 34, sat 1.9, `drift` ida y vuelta 23/29/26/31 s) + dos manchas `ArtworkColors.vivid` (`auroraVivid`: S≥0,45, V≥0,35, 12 tramos de tono). Reloj por tiempo absoluto (`withInfiniteAnimationFrameMillis`), dibujo en coordenadas de la ventana (`onPlaced` + `layout`): página, panel y huecos de la tablet (MainScaffold) son una sola aurora. `GalaxyCoverGround` en álbum, artista y playlist; sus cabeceras ya no pintan brillos en Galaxy.
- Inicio: `AutoTurn` (6 s, 12 s quieto tras tocar, quieto con Reducir movimiento/TalkBack); `OneUiWeekWidget(wide)`; `OneUiStations` elige fila o cuadrado por su ancho (≥300 dp); esenciales en fila si caben; `OneUiHeroPages` con `turns` (en vista de una en una cada ~15 s con fundido de 1,6 s; fuera de vista al instante); fuera `oneUiTopMask` y el difuminado de Biblioteca.
- `SyncedLines` (MarqueeText.kt): título y artista con un `MarqueeSync`; en SongRow (fila que suena), AlbumCard, PlaylistCard, SongCard, MaterialAlbumCard/MaterialSongCard, minis y reproductor de Material, widgets de Galaxy.
- Biblioteca: `GalaxyLibraryHome.kt` (`GalaxyLibraryWidgets`, `LibraryRepository.libraryOverview`), `home` en LibraryScreen (móvil: widgets + fijados + «Todo» con `GalaxyAllTab(header)`; tablet: widgets a la izquierda y apartado en tarjeta a la derecha). Álbum/artista/playlist en tablet: `twoPane` (cabecera en columna de 380 dp como móvil, lista en tarjeta).
- Buscar: bloques `GalaxySearchBlock`, `GalaxyTopHit` con Reproducir/Abrir, canciones en bloque (5), `rememberVoiceSearch` (RecognizerIntent; `<queries>` en el Manifest) en los dos estilos; TopHit de Material con ▶ que reproduce.
- Barras: `GalaxyDock` (móvil) y fila única en tablet; `TabItem` con nombre en Galaxy; `MiniPlayer(bare)` y `FloatingTabBar(bare)`.
- Reproductor: `GalaxyLyricsBareLook`, `GalaxyControlsCard`, `GalaxyActionsPill`.

## 3.20.5 — Galaxy: la aurora C, la portada desenfocada (30-dic)
Jorge, 30-dic: «la aurora hay que darle una vuelta… de todas las que hay»; de cuatro bocetos (luz suave, boreal, portada en movimiento, sin aurora), tras verla moverse con sus portadas en Inicio, Biblioteca y reproductor: «nos quedamos con la aurora C».
- `CoverAurora(art, light, paused, fallback)` (`ui/theme/CoverAurora.kt`): dos copias de la portada (`ArtSize.SMALL`) a 2,3–2,6×, giro de 38 s y 52 s en sentidos contrarios, respiración de 19 s, desenfoque `BlurEffect` 55 dp en Android 12+ (antes, la portada pequeña estirada); `Crossfade` de 1,6 s al cambiar; velo oscuro (o blanco en tema claro). Transición infinita (se para con «Reducir movimiento», con `paused` bajo el reproductor completo y en las pruebas).
- Revisión: la portada nueva solo aparece sobre la anterior cuando ya está cargada (sin destellos), sin relleno gris de carga, escala 2,6× (cubre las esquinas al girar), velo 0,36 arriba, no cuenta como «carta» para abrir álbumes (`LocalArtSpots` a null), pausa con `derivedStateOf`.
- Inicio y Biblioteca (sin nada sonando, el degradado de la 3.19.50), reproductor de Galaxy (Coche sigue con el suyo) y escenario de la Radio de Galaxy (el logo de la emisora; se funde con la página abajo).

## 3.20.0 — Galaxy: Inicio en widgets (30-dic)
Jorge, 30-dic: aclara la norma («las mismas secciones/apartados pero diseño/forma diferente a Material»), aprueba el boceto de Inicio en widgets («sí»; «Ahora suena» fuera: Material no lo tiene) y las capturas de la app junto al boceto («ok»).
- `GalaxyWidgets.kt`: `OneUiQuickIcons` (accesos como iconos de apps, 4×2 / 8 en tablet), `OneUiSongSquare` (Favoritos olvidados: deslizador de canciones, ▶ o toque las pone, pulsación larga = menú), `OneUiMixSquare` (Descubre a todo color), `OneUiRadioWide` (Radios para ti, color de la radio mostrada, deslizador), `OneUiAlbumBento` (Novedades: una grande y dos pequeñas por página; dos páginas a la vista en tablet), `OneUiWeekWidget` (Tu semana: nº 1 grande y 2–5 en dos columnas), `OneUiEssentialRound` (Esenciales en círculo), `OneUiDaySquare`, `OneUiStationsSquare` (hasta cuatro logos; «+N» abre Radio), `OneUiPlaylistTiles` (a foto completa, número de canciones arriba). `OneUiRow`/`OneUiPair` con alto fijo (nunca intrínseco: los deslizadores no lo admiten).
- `oneUiWidgetHome` (`HomeScreen.kt`, `galaxyHome(widgets = oneUi)`): móvil, cuadrados de dos en dos y anchos; tablet, filas de cuatro partes (dos cuadrados + uno doble). El resto de secciones, con su tarjeta de la 3.19.50, en el orden de Galaxy.
- Fuera `OneUiNowPlaying` de Inicio. Degradado de `OneUiHealthBackdrop` más visible (V 0,19 / 0,29 / 0,31 / 0,15).
- Norma aclarada en `CLAUDE.md` §2.

## 3.19.50 — Galaxy: Inicio como Samsung Health (30-dic)
Jorge, 30-dic (tras bocetos con sus portadas): «el 3 y el 4 me gusta», «no lo pondría todo cristal, haría como en Samsung Health, y manteniendo las secciones», «pon alguna más de cristal», «Hecho para ti… mantener esto, sobre todo en tablet», filas en tarjeta (no bloques que reproducen todo), «cuando termine, publica».
- `OneUiHealthBackdrop(color)` (`GalaxyHealthLook.kt`): degradado vertical de cuatro tonos del color de lo que suena (azul noche arriba, el color en medio, oscuro abajo; pálido en claro). Inicio y Biblioteca (sustituye a la aurora de la 3.19.40; el reproductor sigue con la suya).
- `OneUiNowPlaying`: tarjeta de cristal arriba de Inicio con lo que suena (abrir reproductor, anterior, pausa, siguiente); solo si hay algo en cola; título en dos líneas fijas (sin saltos), aparece y se va con `animateItem`, emisoras con `Radio.shown` y «anterior» = emisora anterior.
- `homePanel(card)`: en One UI cada sección en tarjeta oscura (`OneUi.card`, márgenes 12/24 dp, esquinas 28). Sin tarjeta (ya son cristal o foto): accesos, «Hecho para ti», canciones (recientes, más escuchadas, Tu semana), playlists, artista del día. La banda de Favoritos olvidados, ahora tarjeta con márgenes.

## 3.19.45 — Letras solo de Jellyfin en Material y limpieza (Rubén, 29-dic; publicada el 30-dic)
- «Ya no quiero lrc.red, usaré letras puestas manualmente, puedes dejarlo porque otras personas que usan
  Galaxy si lo usan»: `AppSettings.lyricsFromInternet` (el ajuste, y nunca en Material) manda en
  `LyricsRepository`, `LyricsUpgradeWorker` y Ajustes. En Material no hay grupo «De dónde salen» ni «Mejorar
  todas las letras». El ajuste guardado no se toca: al pasar a Galaxy vuelve. «Buscar la letra», dentro de
  «Editar letra», sigue: es a mano.
- En Material manda lo que hay en Jellyfin: una edición antigua de este aparato no pisa un archivo puesto después
  en el servidor. La copia del aparato se sigue leyendo (no pide nada a nadie) para la segunda voz y las sílabas.
- «Mejorar todas las letras» se para si a mitad se cambia a Material, sin dar por hechas las que quedan.
- Limpieza (`leo/limpieza`): unas 1.800 líneas sin uso. Sin cambios de aspecto (unas 600 capturas comparadas).

## 3.19.40 — Galaxy: aurora en toda la pantalla (29-dic)
Jorge, 29-dic: «pon el fondo completo de aurora» (Inicio, Biblioteca, reproductor; la Radio, no), «que no tenga zonas negras, y la aurora que tenga varios tonos del mismo color», «vamos a probar así».
- `pageAurora(main, dark)` (`GalaxyBackdrop.kt`): fondo del propio color (oscuro V 0,24 / pálido V 0,97) y cinco tonos del mismo color (tono ±8°, distinta saturación y brillo), uno por mancha.
- `OneUiAuroraPage` (`GalaxyHomeLook.kt`): página entera, quieta al desplazar, en Inicio y Biblioteca (color de lo que suena, el mismo en las dos). Parada con el reproductor a pantalla completa.
- `GalaxyBackdrop(full = true)` en el reproductor (no en Coche): sin el negro de arriba, con `pageAurora`; colores calculados una vez (`remember`).
- Revisión: sin franjas del color de página encima (Inicio se difumina arriba con máscara, `oneUiTopMask`; la banda del artista del día, también con máscara); tonos con brillo como máximo 0,65 en oscuro y suaves en claro, para leer los textos; `GalaxyLibraryShots.downloadedFilter` con el reloj a mano.
- La página de la derecha de la Biblioteca partida (tablet) sigue con su fondo. Pruebas: `GalaxyBibliotecaShots.inicio` y `.reproductor`.

## 3.19.35 — Radio de Galaxy como Material, cristal y portadas que cambian (29-dic)
Jorge, 29-dic: «la radio como en Material, pero la parte de color del fondo pon una aurora y los botones como los del reproductor, quita también la parte de tus emisoras de ambos estilos»; «el cristal que tienen todas las tarjetas que sea como el que tienen las barras inferiores y con su borde finito»; «Mezcla de INNA, que también vaya cambiando la imagen». «Publica lo que ya tenías».
- **Radio:** `MaterialRadioScreen` usa `RadioDial` también con `galaxyNew`. En `Stage`, Galaxy pinta una aurora (`drawAurora` + `playerTones` del color de la emisora, `GALAXY_PLAYER_AURORA_PACE`) como fuente de `HazeState`, y `DialControls` usa `TransportControls` del reproductor con `LocalGalaxyPlayer` y `LocalPlayerHaze`. Página opaca `Sonora.colors.background`. Título en negrita. Fuera «Tus emisoras» (Material y Galaxy).
- **`oneUiGlass`:** el velo de `liquidGlass` en Galaxy (`#66666C` al 40 % / blanco 62 %), luz arriba y borde fino; `GlassPart` para dibujar un solo borde alrededor de varias filas.
- **`OneUiHero`:** cada tarjeta pasa por las portadas de su mezcla cada 5 s (`Crossfade` 800 ms), cada una a su hora; quieta con «Reducir movimiento» o TalkBack. La siguiente se lee antes de cambiar (nunca un fotograma sin carátula).
- **Revisión:** página de la Radio `GalaxyBlack` en los dos temas (los textos de Galaxy van en esquema oscuro); el velo bajo el reloj del color de la página; aurora parada con el reproductor encima y tonos guardados (`AuroraTones`); `TransportControls(gaps = false)` y 236 dp para caber en 360 dp; captura `galaxy_radio_claro`.

## 3.19.30 — Seleccionar varias canciones (29-dic)
Material; en Galaxy falta su aspecto (lo elige Jorge). Rubén, 29-dic: «3», de tres aspectos vistos en capturas.
- **`ui/material/SongPicking.kt`:** `SongSelection` (una en toda la app, la da `MainScaffold`, que quita la barra mientras tanto) y `PickScope` (la de cada lista). Una página se envuelve con `PickableSongs(canciones, quitar)`; Biblioteca usa `rememberPickScope` + `PickOverlay` en su columna. Las filas usan `PickLead` (círculo), `PickTail` (⋮) y `pickClicks`.
- «Seleccionar» solo sale en el menú si la lista lo permite (`LocalPickScope`). «Todas» no sale en Biblioteca › Canciones, que se lee por partes.
- Lo elegido se identifica por la entrada de la playlist (la misma canción dos veces son dos). Al quitar varias, de 80 en 80 (`PlaylistViewModel.removeAll`).
- `SettingTilesTest.oneTabAlwaysStays` espera a que se guarde el ajuste: falló una vez en GitHub (run 52420492128) por ir más lenta la máquina.
- Pruebas y capturas: `PickShots`, `PickPlacesShots`.

## 3.19.25 — Galaxy: sin aurora, cristal y retoques de Jorge (29-dic)
Jorge, 29-dic (en la tablet): «quita la aurora de Inicio y de Biblioteca»; «Tu semana» en horizontal «que no se vea ese hueco vacío negro»; en Favoritos olvidados «cuenta el que está en medio, quítale un poquito de desenfoque al fondo y que no se corten los textos»; «en las playlists añade tarjeta de cristal»; en Ajustes › Biblioteca «aquí añade Todo»; «Visualización»: «esta sección quítala y deja como establecida la que está seleccionada, lo mismo en Álbumes y Artistas»; «en Todo cambia los cuadros grises por cristal»; «en la página de artistas las fotos ponlas cuadradas»; «cuando esté todo publicado…».
- Inicio y Biblioteca sin `OneUiAurora`/`OneUiWash` (página lisa `OneUi.page`).
- `OneUiSongList` en tablet: las canciones repartidas en tantas tarjetas como quepan (340 dp), que llenan el ancho; muchas, de cuatro que se deslizan. Índices con `starts`.
- `OneUiSongBand`: el «frente» es la tarjeta más cercana al centro; difuminado 8 (era 14); sin `clip` en la columna de la tarjeta ni en `OneUiEssential` (cortaba la primera letra).
- «Tus playlists» (One UI): cada `PlaylistCard` dentro de `oneUiGlass` (esquina 24, margen 10).
- `LibrarySection.ALL` («Todo», `materialOnly`: Material y Galaxy): `hasAll` lo exige en las dos Bibliotecas; encendido por defecto (lo guardado son las ocultas). Ajustes en el orden de Material también en Galaxy.
- `ViewOptionsSheet` (Galaxy): sin «Modo» en Playlists, Álbumes y Artistas; se queda el guardado.
- «Todo» de Galaxy: filas y avisos en `oneUiGlass` en vez de `OneUi.block`; artistas cuadrados (también en las vistas de Artistas con Galaxy).
- Revisión independiente, arreglado: el cristal de las filas de «Todo» solo velo (`edge = false`), una tarjeta y no franjas; columnas de «Tu semana» por el ancho final (`settled`); reparto parejo (nunca una tarjeta con una sola); sin bucle, al principio la primera y al final la última; artistas cuadrados y «Modo» solo con `galaxyNew` (Coche igual).

## 3.19.20 — Buscar perdona errores y continuación a medida (29-dic)
Los dos estilos; sin cambios de aspecto.
- **Buscar (`data/search/SearchIndex.kt`):** índice en memoria de canciones, álbumes y artistas, sacado de `liteSongs()`. Cada palabra distinta se compara una vez (igual, principio, trozo, o 1-2 letras de diferencia); las aproximaciones solo si hay menos de 3 resultados seguros. `LibraryRepository.search` lo junta con lo que encuentra Jellyfin (`searchServer`) y lee por id lo que falta; si el índice no está listo, no se espera. `SearchResults.bestArtist()` decide el mejor resultado.
- **`files/songs-lite.json.gz`:** la lista ligera se guarda por cuenta, para no bajar la biblioteca cada vez que se abre Kalena; se borra al cerrar sesión.
- **Reproducción automática (`data/repository/KeepGoing.kt`):** parte de las 5 últimas canciones; suma por playlist compartida, género, artista, la mezcla de Jellyfin, época y gusto. Fuera lo oído en 6 h y lo saltado 3 veces (`data/recap/SkipLog.kt`, solo en este aparato). Si falla o pasa de 8 s, la mezcla de Jellyfin de siempre. Con red de pago no se lee la biblioteca.
- Pruebas: `SearchIndexTest`, `SearchLibraryTest`, `KeepGoingTest`, `SkipLogTest`.

## 3.19.15 — Kalena fuera de casa (28-dic)
Los dos estilos; sin cambios de aspecto.
- **Escuchas sin conexión (`player/scrobble/PendingPlays.kt`):** `files/plays-pending.json`, por cuenta y con su hora. `JellyfinPlaybackSink` guarda la que no llega; se envían al conectar y tras la siguiente escucha con `POST UserPlayedItems/{id}?datePlayed=` (con fecha, Jellyfin suma una: `BaseItem.MarkPlayed`). Si se perdió la respuesta (`unsure`) se mira antes `LastPlayedDate`. «Reiniciar reproducciones» olvida las anteriores.
- **Playlists descargadas (`OfflineManager.syncPlaylist`, `playlistChange`):** siguen a `PlaylistMembership.contents` (sin peticiones nuevas si nada cambia). Las quitadas pasan a sueltas: nunca se borra nada solo. `OfflineCollection.excluded`: las descargas borradas a mano no vuelven.
- **Cortes (`player/ConnectionWait.kt`):** espera hasta 9,5 min (Media3 deja el servicio en primer plano 10 min tras pararse), con `WakeLock` parcial; después, pausa de verdad.
- **Precarga (`player/cache/Preloader.kt`):** `AHEAD = 3`, una tras otra, cuando la que suena tiene 20 s por delante, con reintentos y sin pasar de media caché. Con calidad limitada se pide el MP3 entero (`StreamResolver.converted`, clave `dl<bitrate>:`) y ocupa el sitio del HLS en la cola (`replaceKeepingOrder` conserva el orden aleatorio).
- **Descargas (`offline/DownloadsWorker.kt`):** WorkManager en turnos de 8 min, sin servicio: Android 12+ no deja arrancarlo con la app cerrada. Las fallidas se reintentan al reconectar (cada 10 min como mucho).
- Revisión independiente (28-dic), arreglado: la fecha de última escucha no va hacia atrás; una escucha que falla no atasca las demás; `OfflineState.letGo` (las sueltas por la sincronización vuelven a la playlist); la descarga con el servidor apagado se reintenta, con tope; la precarga no repite lo que no cabe; al volver la conexión no se pisa otra app que suene (`isMusicActive`). Sabido: una escucha con la respuesta perdida puede no contarse si la canción se repite antes de enviarla (nunca se cuenta dos veces).
- Pruebas: `PendingPlaysTest`, `ConnectionWaitTest`, `PlaylistChangeTest`, `PreloaderTest`. Sin comprobar en un móvil: el corte real con la pantalla apagada y la descarga con Kalena cerrada.

## 3.19.13 — Biblioteca partida en tablet y retoques de Inicio (Galaxy, 29-dic)
Jorge, 29-dic: «era poner el fondo un poco más alto/grande, no las tarjetas más anchas». `HomeBlock`: la foto de 170 pasa a `bandTall` (250 móvil / 300 tablet), el título a `bandTall − 52`; las tarjetas de `OneUiSongBand` vuelven a cuadradas de 150 (fuera la 16:9 con los lados difuminados).
- **Biblioteca partida en tablet (Galaxy)** («la biblioteca en tablet que esté partida como en Material»): en `LibraryScreen` con `oneUi`, `hasAll`, tablet y ancho final ≥ `PANE_FROM` (1080; ahora `internal`), la lista ocupa `paneListWidth` y a la derecha va el mismo `LibraryPane` de Material, que en Galaxy pinta `AlbumScreen`/`ArtistScreen`/`PlaylistScreen` (`showBack` solo si hay otra debajo) y «Favoritas» con `LibraryScreen(lockFavorites)`, sobre el fondo de Galaxy. Lo que abre la lista va al panel; el primero de «Todo» se abre solo.
- **«Hecho para ti»:** el degradado vuelve a negro (con el borde fino); una mezcla sin portadas toma una de las otras (todas con foto).

## 3.19.12 — Inicio de Galaxy: bucle, aurora y tarjetas (28-dic)
Jorge, 28-dic: «estas dos cosas que sean en bucle», «la zona de color de arriba que sea una aurora», «el difuminado inferior negro que no se fusione con el fondo, quiero que se note la forma entera de la tarjeta como en Samsung TV Plus», «favoritos olvidados ponlo más ancho»; visto en capturas: «saca solo eso». Solo Galaxy One UI.
- **Bucle:** `OneUiHero` y `OneUiSongBand` con `LOOP_ROUNDS` (1000) vueltas, empezando en la del medio sobre la primera; índice `% size`; el avance automático ya no vuelve a 0.
- **`OneUiAurora`:** en lugar de `OneUiWash` en Inicio (Biblioteca sigue con el color liso): `drawAurora` con `playerTones` del color de lo que suena, a `GALAXY_PLAYER_AURORA_PACE`, quieta con «Reducir movimiento» y mientras no se ve; fundida abajo con `DstIn`.
- **Tarjetas de «Hecho para ti»:** el degradado de abajo en `c.dark` (no negro) y borde blanco 0,16.
- **«Favoritos olvidados»:** tarjetas 16:9 (240 / 300 en tablet): la portada entera en el centro sobre ella misma difuminada.
- Revisión independiente, arreglado: bucle solo si no caben todas (tablet: más de 4 / 5) y nunca con TalkBack; `key(size, loop)` para que un feed nuevo no salte a otra tarjeta; el «frente» con la lista al día (`rememberUpdatedState`); la aurora solo pide fotogramas mientras se ve; antes de Android 12 (sin difuminado) el tono de la portada a los lados; capturas con la aurora real.

## 3.19.11 — La banda solo en Favoritos olvidados (28-dic)
Jorge, 28-dic: «el aspecto del mundo del fútbol solo en favoritos olvidados, las canciones que vayan independientes y conforme vas deslizando va cambiando la imagen»; visto en capturas: «Sí, publica».
- **`OneUiSongBand`:** `HomeBlock` con la portada de la canción del frente (`derivedStateOf`: la primera visible, o la siguiente si ya pasó de la mitad), tarjetas sueltas de 150 (esquina 18, nombre y artista debajo, `padding(bottom = 6)` dentro del recorte), fila con `snap`.
- Revisión independiente, arreglado: al final de la fila la última pasa al frente (`!canScrollForward`); una canción sin portada deja la anterior (la banda no aparece ni desaparece); sin fundido con «Reducir movimiento»; «Reproducir» al tocar.
- **`HomeBlock`:** la foto con `Crossfade` de 450 ms al cambiar. Esenciales, Tu semana, Escuchado recientemente y Más escuchadas vuelven a `Column(homePanel)`.

## 3.19.10 — Fluidez (28-dic) · reloj 1.17.1
Rubén, 28-dic: «que moverte entre pantallas y las animaciones vayan más fluidas, siento que van a 30fps», «en general». Medido con `FluidityShots` (qué se compone en cada fotograma, y la pila del hilo principal): los movimientos apenas componen (0-7 piezas), pero la pantalla nueva se construye entera en el primer fotograma (en este ordenador, en caliente: álbum 82 ms, volver 97, reproductor 42, el resto 1-2).
- **`steady` (`Steady.kt`):** un hueco de más de 40 ms entre dos fotogramas cuenta como uno normal (hasta 120 ms devueltos): la animación no se salta el arranque. En pestañas, páginas, volver con la flecha y el reproductor; nunca en el gesto de atrás, que va con el dedo. `CardPage` ya limitaba su avance por fotograma.
- **`IconButton48`** sin `Crossfade` cuando es un botón simple (el ⋮ de cada fila): álbum 82 → 54 ms, volver 97 → 74.
- **`ScreenMotion`:** la línea de progreso del mini pide 60 Hz mientras suena, y nadie pedía más; mientras se toca o cambia la página (y 1,5 s después) pide el máximo.
- **Perfil al instalar (`.dm`):** Android compila al instalar solo si el APK va con su perfil (README de ART Service: con él «speed-profile», sin él «verify»). La publicación sube `Kalena-X.dm` y `Kalena-Reloj-X.dm` (los genera AGP en `baselineProfiles/0`, Android 12+), y los actualizadores los meten en la misma sesión con el nombre del APK; si el sistema no lo admite, se reintenta sin él. El reloj estrena `baseline-prof.txt`. **Vale desde la actualización que instale ya esta versión.**
- Sin comprobar aquí: los fotogramas reales en un aparato, y la compilación al instalar en One UI.
## 3.19.5 — Inicio de Galaxy al estilo de Samsung TV Plus (28-dic)
Jorge, 28-dic, tras la 3.19.0: «Inicio no está mal pero es muy parecido a Material»; propuso «la sección de fútbol de Samsung TV Plus» o «cristal de One UI» en lugar de las tarjetas grises, y mandó dos vídeos de TV Plus («me gusta el estilo»: las tarjetas altas y «El mundo del fútbol»). Visto en capturas: «Sí». Solo Galaxy (`GalaxyHomeLook.ONEUI`).
- **`OneUiHero`:** una sola foto (`LARGE`) en vez de cuatro en cuadrado; 3:4 (`w × 1,33`, hasta 500; 320 en tablet), esquina 22, título `ExtraBold` y descripción pequeña.
- **`HomeBlock(cover)`:** la banda: foto ancha de 170 arriba (la primera portada, atenuada) fundida en su fondo (`0xFF151518` / `0xFFE6E6EB`), título a 118 sobre ella y la fila debajo. En Esenciales, Tu semana, Favoritos olvidados, Escuchado recientemente y Más escuchadas. Sin portada, como las demás.
- **`Modifier.oneUiGlass`:** velo blanco translúcido (0,09 / 0,58) con borde de luz arriba, en `OneUiSongList` y en los accesos (`QuickTile`), en lugar de `OneUi.block`/`OneUi.tile`.
- Arreglo: `OneUiEssential` recortaba con su esquina la primera letra del subtítulo (`padding(bottom = 6)` dentro del recorte).
- Revisión independiente, arreglado: degradado del destacado más oscuro bajo el texto (0,35 → 0,6 al 55 % → 0,9); la foto de la banda en `MEDIUM` con desenfoque 14, sin logo mientras carga (`transparentPlaceholder`) y al ancho definitivo (`requiredWidth(maxWidth + LocalWidthToCome)`, sin saltos al abrir el panel); en Claro, borde fino en el cristal fuera de banda; Esenciales calculados una vez.

## 3.19.0 — Galaxy: Inicio más sólido y Biblioteca en One UI (28-dic)
Jorge, 28-dic: Material «más sólido» y Galaxy «no está a la par»; eligió «Formas propias, más sólidas» con Samsung TV Plus de referencia, y para Biblioteca «que si cambio de estilo solo note diferencia de diseño no de uso». Solo Galaxy (`galaxyNew`); Kalena, Coche y Material, igual.
- **Inicio (`GalaxyHomeLook.kt`):** `OneUiHero` (pager de tarjetas altas, ancho `maxWidth-56` / 400 en tablet, alto ×1,12 hasta 470, avance cada 6 s salvo con movimiento reducido o TalkBack) para «Hecho para ti»; `OneUiTwoRows` (Novedades); `OneUiSongList(numbered)` («Tu semana», una sola tarjeta con ≤5); `OneUiArtistBand` (artista del día); `OneUiEssential` (Esenciales: foto limpia, sin el degradado de color); `OneUiPoster` con `LocalCollectionMenu`. Subtítulos de sección como Material. Fuera `OneUiBanner`.
- **Biblioteca (`LibraryScreen.kt`, `GalaxyLibraryLook.kt`):** con `oneUi` (Galaxy, varias pestañas) las pestañas van en `ONE_UI_ORDER` (el de Material) como `OneUiSegmented`, con «Todo» (si `hasAll`: sin Favoritos fijado ni búsqueda inicial, y alguna sección que no sea Canciones) y «Descargadas» (`onlyDown`). «Todo» usa el `LibraryAllViewModel` y `libraryEverything` de Material (`rememberGalaxyAll`; los fijados no van primero porque Galaxy ya los tiene en su fila) y su orden y vista se guardan en las mismas claves (`all`, `all_view`). `GalaxyAllTab`: filas en tarjetas de 8 (`OneUi.block`, esquina 26, línea fina) o cuadrícula (3 en móvil, 4–6 en tablet), márgenes 16/24. «Descargadas»: chip «Mostrar» (`ShowChip`) para Todo o un tipo; `AllBar` con el orden de «Todo». Deslizar recorre Todo…Descargadas. Fondo `OneUi.page` y `OneUiWash` con el color de lo que suena.
- Pruebas: `GalaxyBibliotecaShots.oneui/oneuiClaro` (y tablet), `GalaxyInicioShots`.
- Revisión independiente (28-dic), arreglado: «Añadido recientemente» de Buscar abría «Todo» (ahora Álbumes); el destacado se quedaba quieto al final en tablet (`canScrollForward`) y avanzaba con el dedo encima; portadas grandes a `LARGE`/`XL`; título, píldoras y orden a 24 en tablet; «Favoritas» contada una vez (`favCount` en `LibraryScreen`); «Descargadas» guarda su propia posición (`down$tab`); píldoras de 48 para tocar y `selectableGroup`.

## 3.18.10 — Reloj 1.17.0: el Material actual (28-dic)
Rubén, 28-dic: «renovar todo al Material actual porque lo tengo bastante desactualizado»; de tres propuestas eligió la 2 (la portada entera, fundida en su color). Todo lo que no es Galaxy; Galaxy sale idéntico (28 capturas comparadas píxel a píxel con la 1.16.3).
- **`WatchLook`:** `material` (el móvil no está en Galaxy) y `tones` (`CoverTones`: `ground`, `deep`, `tone`, `ink`), de `artColor`/`accentColor` del móvil o de la propia portada sin él. Las pantallas compartidas solo preguntan `material`: `kalenaStyle` da Bricolage, `WatchColors.Accent/Surface/OnAccent` los colores. El último color se guarda (`materialTone`).
- **Reproductor (`MaterialPlayer.kt`):** medidas en 226 partes de la pantalla; anillo 62 con `inner` propio. Dónde suena y «Añadir a lista» pasan a la Cola (`materialQueueHead`).
- **Listas (`MaterialLists.kt`):** `CoverCard` en Inicio y `MaterialPage` (álbum, playlist, artista) con su portada y su color (`LocalPageTones`).
- **Portadas grandes:** `bigCover`, claves `big:`, 450 px, las 16 últimas en memoria; el móvil da hasta 480 (antes 240: con un móvil sin actualizar se ven a 240).
- **`roundFitTowardsCentre`:** en Material lo que no cabe en el círculo encoge hacia el centro (al centro de sí mismo dejaba huecos negros entre tarjetas).
- Pruebas: `WatchLookTest`; capturas y película en `WatchLookShots` (`WATCH_COVERS=<carpeta>`).

## 3.18.5 — Barra y minirreproductor nuevos, Biblioteca más ancha (27-dic)
Rubén, 27-dic: barra «la A, pero lo blanco sea de colores de la portada en reproducción» y minirreproductor «la 8»; vista en vídeo, «sí, lo veo bien». Solo Material; Galaxy y Coche, igual.
- **Medidas (`BarCard` en `MaterialGlass.kt`):** tarjetas `surfaceContainerHigh` sin borde, esquina 24 (20 recogida); pieza elegida y pausa 60×46 con esquina 17, en `primary`/`onPrimary`; portada 52 (44 recogida). Barra 60 y mini 74; en tablet, los dos 74 y juntos (hueco 8).
- **Recogerse:** los mismos tres pasos y tiempos de antes (`CiderBottomArea`), con el mini pasando de 74 a 60 (`narrow`, `PlayerMorph.miniNarrow` para que el reproductor salga de esas esquinas). La pausa se encoge por su lado derecho (centrada, salía cortada en recto).
- **Iconos de la barra:** toman la tinta de la pieza cuando la pieza llega (`under`), no antes: oscuro sobre oscuro, desaparecía dos fotogramas.
- **Fundido:** detrás de las tarjetas la página se funde en su fondo (`drawBehind` de `CiderBottomArea`), hasta el borde de la pantalla.
- **Biblioteca en tablet (`paneListWidth`):** la lista ocupa el 40 % (entre 420 y 600 dp; antes 420 fijos). Mientras entra el reproductor los anchos no menguan (`LocalPlayerBeside`): el álbum saltaba a la izquierda y su título se partía en dos. Las celdas que corta el borde del panel no se ven hasta que se va (`besidePane`).
- **De la revisión:** el ancho final se cuenta desde el primer momento al abrir y cerrar el reproductor (`toCome`); con 1512 dp o más, el álbum se estrecha y no queda debajo. Textos del mini, letra × 1,15 como mucho. Al pasar la barra a su otra página, ninguna pestaña queda encendida (`turned`).
- Pruebas: `LibraryListTabletShots.paneStaysAsThePlayerOpens`, `LibraryListHugeShots`, `BarStillShots`, `BarFilmShots` (vídeo). El modelo de prueba `LibraryListShots.coverColours` pone el color de lo que suena, como la app.

## 3.18.0 — Inicio de Galaxy en One UI (27-dic)
Jorge, 27-dic: «Galaxy se está quedando obsoleta y aburrida»; «Galaxy tiene que representar One UI: si Samsung
tuviera un servicio de música como Apple Music, ¿cómo sería?»; «eso es One UI 5, no es actual» (y un vídeo de su
móvil: Galaxy Themes, Samsung Health, Galería, Ajustes); «Color arriba, Más movimiento»; «me gustaría que tuviera
las mismas secciones que Material». Descartadas por el camino (capturas en la rama): aurora arriba, paneles de
cristal, cielo de estrellas, One UI 5 con el título centrado.
- `ui/home/GalaxyHomeLook.kt`: `GalaxyHomeLook {TODAY, ONEUI}` por `LocalGalaxyHomeLook` (ONEUI cuando
  `Sonora.visual.galaxyNew`; el coche y los otros estilos, TODAY). Piezas: `OneUi` (colores de página, tarjeta,
  selección, borde; oscuro y claro), `OneUiWash` (el color de lo que suena arriba, fundido; se dibuja desde la
  cabecera bajo lo demás y se va con la página), `rememberScrolledFrom` + `OneUiScrolledBar` (al bajar, el borde de
  arriba difumina la página; la píldora de iconos solo si hay iconos: en Inicio no, Material no tiene botones ahí),
  `oneUiAppear` (cada sección entra con un salto de 28 dp, muelle; nada con «Reducir movimiento»), `OneUiBanner`
  («Hecho para ti»: banner con sus colores, tres portadas en abanico y «1/n»; pasan solos cada 6 s, con imán),
  `OneUiPoster` (Novedades y Viaje en el tiempo), `OneUiWideCard` (Radios para ti), `OneUiSongList` (canciones en
  tarjetas de cuatro filas, todas, de lado si hay más). `SectionHeader`: en ONEUI título 21 sp en negrita, sin subtítulo.
  Accesos rápidos en recuadros `OneUi.tile`. Artistas recientes a 150 dp.
- `galaxyHome` + `GalaxyHomeOrder`: Inicio de Galaxy con el orden y los nombres de `materialHome` («Descubre» va
  dentro de «Hecho para ti», con su interruptor); comentario en `materialHome` para cambiar los dos a la vez.
- La barra de abajo y la cabecera (logo según Ajustes) siguen como estaban: la «Floating Pill» ya es la de One UI 8.5.
- `GalaxyLibraryLook.kt` (`GalaxyLibraryOneUi`): la Biblioteca en One UI, solo en capturas; va en la próxima versión con «Todo».
- Pruebas: `GalaxyInicioShots` (hoy, One UI oscuro y claro, móvil y tablet, fotogramas del movimiento),
  `GalaxyBibliotecaShots` (hoy y la propuesta).

## 3.17.0 — Ajustes por dentro y pestañas de Biblioteca (27-dic)
Rubén, 27-dic: de tres propuestas (lista limpia, mosaico, elegir ahí mismo), «¿mix de 1 y 2?»; visto el mix, «por ahora lo veo bien». Solo Material; Galaxy y Coche, igual.
- **Piezas (`MaterialSettingLines.kt`):** `MaterialSettingsSection` (título como la lista de fuera, en una línea si cabe a 18 sp o más), `MaterialSettingLine` (símbolo, nombre, valor al final; si no caben juntos, el valor debajo), `MaterialSwitchTile`/`MaterialSettingTiles` (cuadros: 4, 2 o 1 por fila, los que quepan sin partir una palabra; el que lleva explicación, la fila entera). Encendido: `primary` al 20 %, así que sigue a la portada que suena.
- **Cuadros solo donde hay interruptores seguidos sin explicación:** pestañas de Biblioteca y Reproductor. Inicio (23 secciones con explicación), en lista.
- `SettingClick`: `toldInside` (lo explica la ventana: `ChoiceDialog(note)`), `opens = false` (solo informa), `arrow = false` (se hace al momento, sin flecha). `SettingDivider`: sin líneas en Material.
- **Símbolos (`SettingSymbols.kt`):** uno por opción; `SettingSymbolsTest` comprueba que no falta ninguno y que están en la fuente (el que no está sale escrito como texto).
- **Radio** en Ajustes: mismo título que se encoge, ancho y encabezados que las demás.
- **Biblioteca:** orden de Rubén («Todo | Artistas | Álbumes | Canciones | Playlists | Descargadas»). `down` (la pestaña elegida) y `onlyDown` (la lista en pantalla). «Todo» de Descargadas se calcula aparte (`workedDown`) y no entra hasta estar listo (0,4 s como mucho): nunca se ve la otra lista. «Canciones» lleva a las sueltas. Órdenes, solo los que el teléfono sabe (`downloadedOrder`). En Favoritos, solo las canciones favoritas descargadas. Al volver de un álbum, `LibraryAllViewModel.shownDown` la tiene ya puesta y en su sitio.
- **Galaxy (`DownloadedTab`):** la búsqueda y el orden funcionan también en su «Descargadas», y en Favoritos salen solo las favoritas (`ui/library/DownloadedOrder.kt`, común a los dos). Su aspecto no cambia.
- Pruebas: `SettingSectionShots`, `SettingTilesTest`, `LibraryListShots` (`hisTabs`, `songsOfDescargadas`, `onlyLooseSongs`, `descargadasNeverShowsTheOther`, `oneSectionKeepsDescargadas`).

## 3.16.16 — Arreglos de sus vídeos (27-dic)
- **Volumen:** Android tiene 15 niveles (7 %, 13 %, 20 %…); la barra enseñaba el 10 % del dedo y, al soltar, la lectura real la llevaba sola al 7 % o al 13 %. `OutputPlaces.steps`: la barra y el número van de nivel en nivel ya durante el arrastre, con un toque de vibración. Otro aparato: libre, como antes. La hoja de Galaxy, igual.
- **Parpadeo al soltar (Cola de Material):** la fila de la lista, tapada por `HeldSong`, seguía en color de «cogida» y se apagaba otra vez al destaparse. Prueba: `PlayerQueueTest.theCardFadesOnlyOnce`.
- **Soltada abajo:** su sitio quedaba detrás de los controles que vuelven. La lista sube con ellos (`dropped`). Prueba: `leftLowItStaysInSight`.
- **«Reproduciendo desde»:** nunca este mismo aparato (`PlayerConnection.ownName`); lo enviado a otro y traído de vuelta conserva su origen (`KalenaConnect.sent`).
- **Tarjeta:** el hueco de «Desconectar» solo cuenta para los otros aparatos (con «MOMENTUM 4 de RubenGB», el que suena salía del tamaño de los demás); la ayuda entra hacia abajo, no de lado.

## 3.16.15 — La tarjeta de dónde suena (27-dic)
Rubén, 26-dic, con un vídeo de Apple Music: eligió la 2 de tres propuestas; al ver la animación, «me gusta mientras no tenga fallos de ningún tipo».
- **Datos (`OutputPlaces`):** los mismos sitios y condiciones que `DevicePickerSheet` (la hoja, que Galaxy y Coche conservan). Algo que suena por una salida
  que no está en la lista sale igualmente (`unlisted`). Un arrastre del volumen es del aparato donde empezó. Lo pedido a otro aparato se mantiene 5 s
  (una lectura de antes lo devolvía); si no dice su volumen, no se escribe el porcentaje.
- **Tarjeta (`OutputCard`):** crece desde el botón (`CardShape`); abrir, muelle 0,86/240 (≈0,55 s); cerrar, 1/520 (≈0,3 s), medido en su vídeo. Orden fijo
  mientras está abierta. `going`: el elegido hasta que llega, y no antes de que termine de moverse (`KalenaConnect.moving`). Filas que aparecen o se van,
  poco a poco. Sorda hasta la mitad de su camino (doble toque en el botón). Con ella abierta, el lector de pantalla solo lee la tarjeta.
- **Textos (Rubén, 27-dic: «suena demasiado ambiguo»; eligió la A):** la grande dice solo «Volumen 55 %»; «En pausa» o «Sin música» delante si no suena. Otro aparato con su música: «En uso».
- **Tamaños (`nameSizes`; Rubén, 27-dic: «¿por qué hay textos más grandes que otros según el dispositivo?»):** todos los nombres a un tamaño, el mayor con el que caben enteros (en grande, contando siempre el hueco de «Desconectar»); lo que es cada uno encoge a la vez. Un nombre larguísimo encoge solo.
- **Reproductor:** la portada se encoge sobre la tarjeta (`overCard`); si no hay sitio, se va (`coverStays`). Radio: `OutputCardDialog`.
- **Kalena Connect:** traer la música con otro cambio en marcha espera a ese y la trae; `clearRemoteOnceHere` deja lo que se ve hasta que la canción está aquí (3 s como mucho).
- Pruebas: `OutputCardTest` (móvil, tablet y móvil pequeño con letra grande).

## 3.16.10 — La Cola se atascaba en el borde (26-dic)
Rubén, con vídeo (21:05): «se queda atascado a veces y no se mueve más».
- **Causa:** con el dedo moviéndose en el borde, un cambio de sitio podía llegar entre dos fotogramas; el siguiente paso del
  desplazamiento volvía a medir la lista con el orden viejo, LazyColumn se agarraba a la fila que cedía el sitio y el hueco de la cogida
  quedaba fuera de la pantalla. Sin hueco, `follow` y `edgeSpeed` no hacían nada: todo quieto.
- **Arreglo (`ListReorder`):** no se desplaza con un cambio sin colocar (`waiting`); y si el hueco se pierde por lo que sea, toma el de
  la fila que tiene debajo (`bringBack`). Vale para todas las listas con ☰, en los dos estilos.
- De la revisión: volver a la altura donde se cogió también hace avanzar la lista (`roamed`); un tirón del móvil no deshace el cambio
  (`waitFrames`); soltar con el hueco perdido la deja donde está el dedo.
- Las pruebas de antes dejaban el dedo quieto en el borde. Ahora: `upWithAFingerNeverStill`, `downWithAFingerNeverStill` (fallaban en la
  canción 20 de 60) y `upAndDownWithoutLettingGo`, en Material, Galaxy y tablet.
- **Como en Apple Music (Rubén, 21:19, con otro vídeo: «así tiene que funcionar en general la cola, si no funciona así, es desastre»):**
  - Los grupos no se mezclan (cambia lo de la 3.16.5): `canMoveOver` = la misma parte; `passes` = todas las que vienen, así que la lista
    sigue avanzando fuera de su parte, con el hueco fuera de la vista (`lost`, `seenAt`, `pin`). Al soltar vuelve a su parte. Los dos estilos.
  - Material: la canción cogida se dibuja aparte (`HeldSong`, `ListReorder.free`), encima de títulos, portada y botones.
  - `SwipeAway`: deslizar poco deja un ⊖ rojo (72 dp), más de media fila la quita; se llena, se cierra el hueco (180 + 220 ms) y entonces se
    quita. Una abierta cada vez; desplazar o tocar la cierra. Sin ✕. En Galaxy, deslizar sigue como estaba (aspecto, lo decide Jorge).
  - De la revisión: quitar va en el ámbito de la lista y por clave (`QueueOrder.take`), así que no vuelve si la fila sale de la pantalla;
    `closed` devuelve abajo lo que se cierra para que la lista no baje; `PlaceCache` para colas de miles; la cogida no para toques;
    en la hoja y en la tarjeta de la tablet la canción no sale de su lista (`free` solo en el panel).
  - Pruebas: `QueueSwipeTest`, `anAutoplaySongStaysInItsPart`, `oneOfYoursStaysAmongYours`, `itGoesOverTheHeading`.

## 3.16.5 — Ajustes: la lista y el orden (26-dic)
Rubén, de tres propuestas (recuadros, a mano, lista limpia): «la 3 con todo bien ordenado en su categoría».
- **Lista (Material):** `SettingsList`/`SettingsLine`: símbolo, nombre y `SettingsHomeRow.value` al final; sin cajas ni explicaciones.
  Galaxy sigue con su fila y su `summary`.
- **Tablet tumbada** (`settingsBeside()`, desde 1100 dp de pantalla): `MaterialSettingsPanes`, la lista a la izquierda y la sección al
  lado, sin flecha propia (`LocalSettingsBeside`). La sección elegida es estado de la página, no una ruta nueva: «atrás» sale de Ajustes.
- **Orden (los dos estilos):** Escuchar (Sonido, Reproducción, Letras, Radio), Tu música (Biblioteca, Descargas y espacio), Aspecto
  (Diseño, Reproductor, Inicio y barra) y Kalena (Servidor, Acerca de). A Biblioteca: Favoritos (de Reproducción), Nombre de las
  playlists (de Inicio y barra) y Reiniciar reproducciones (de Servidor). A Letras: Letras sin conexión (de Descargas). En Diseño,
  grupo «Portadas y vídeos». Ninguna opción quitada ni cambiada; el buscador dice el sitio nuevo.
- Pruebas: `SettingsPanesTest`, `SettingsIndexTest`. Propuestas en `leo/ajustes-propuesta`.
- **La Cola (Rubén, 26-dic: «va bugueada al mover canciones, me gustaría que se comportara como la de Apple Music»):**
  - `ListReorder` guarda dónde está la fila en pantalla (`top`), no cuánto se ha movido; `draggedRow` la dibuja ahí al colocarla, en el
    mismo fotograma. Toma un sitio al cubrir el 60 % de la fila (antes una fila entera de dedo). Bordes: velocidad según lo cerca que
    esté (90–900 dp/s, por fotograma). `requestScrollToItem` si se mueve la primera fila visible (LazyColumn la seguía). La fila queda
    fijada (`LocalPinnableContainer`) y al soltar va a su sitio con un muelle. Lo usan también playlists, «Ordenar a mano» y emisoras.
  - `rememberQueueOrder` (`ui/player/QueueOrder.kt`), una para Material y Galaxy: `QueueNames` da a cada fila un nombre que no cambia
    al moverla (antes llevaba su número y se rehacían todas al soltar); «A continuación» / «Reproducción automática» se parten por
    posición, en una sola lista (`rows`, null = el título): en dos, la fila se rehacía al cruzarlo y el dedo la perdía.
  - Al cambiar de canción la lista avanza sola solo si estaba en la que suena y no hay ninguna cogida.
  - Cola de otro aparato (Connect): sin ☰ ni ✕, porque desde aquí no se podía cambiar (se movía y volvía sola).
  - `endOfYours`: «Añadir a la cola» va antes de las canciones automáticas, también en aleatorio.
  - Pruebas: `QueueDragTest` (Material, Galaxy y tablet, fotograma a fotograma; las seis fallaban antes, hasta 267 px lejos del dedo),
    `QueueNamesTest`, `ReorderTargetTest`.
- **La Cola dentro del reproductor (Material; Rubén, 26-dic, con un vídeo de Apple Music: «la canción que suena arriba con la portada en pequeño,
  hace una animación de volar hacia arriba… y al salir de la cola vuelve a su tamaño»):** `MaterialQueuePane`, en el reparto de una columna
  (móvil, panel de la tablet y tablet de pie). `toQueue` (0 reproductor, 1 cola; muelle sin rebote, ~0,4 s, medido en su vídeo).
  - La portada es la misma `CoverCarousel` escalada y movida (las animadas siguen vivas); al 50 % se recorta a su forma para que las esquinas
    no encojan. `onArt` dice dónde está quieta, para el vuelo al minirreproductor.
  - `room`: con una canción cogida, los botones se van y la lista ocupa su sitio. `filler`: hueco para que lo que viene quede arriba con historial.
  - Título de la parte a la vista fijo (Historial / A continuación / Reproducción automática). Aleatorio y Repetir solo si no están abajo.
  - Tablet tumbada a pantalla completa: sin cambios (pestañas «Letra»/«Cola» al lado de la portada).
  - `ListReorder.moreBeyond`/`upToTheEnd`: en el primer y el último sitio la lista se queda quieta. `LocalQueueMove`: solo para las pruebas.
  - Pruebas: `PlayerQueueTest` (14 usos en móvil, móvil pequeño con letra grande y tablet tumbada y de pie); vídeos: `PlayerQueueShots`, `TabletQueueFilm`.

## 3.16.0 — Radio nueva en Material: el dial (26-dic)
Rubén, de tres propuestas: «¿no se puede hacer un mix del 1 y 2?» (lo que suena arriba con su color + deslizar entre
emisoras). Solo Material: `MaterialRadioScreen` se bifurca al principio; lo de debajo (tarjeta, `Hero`) es ya solo de Galaxy.
- **`RadioDial.kt`:** página sin estado propio del reproductor (`RadioDialData` + órdenes), para poder probarla. `Stage`:
  `HorizontalPager` con una página por emisora (la que suena sin ser tuya va la primera), `Ruler` (marcas que pasan bajo la
  aguja) y los botones del reproductor (`MaterialTransport`). El fondo mezcla los `playerGround()` de las dos emisoras
  vecinas al dibujar, según el dedo (sin recomponer); textos y botones cambian con `rememberCoverColorScheme`.
- **Sintonizar:** solo si se movió con el dedo (`byHand`) y ya está quieto y en su sitio; lo que cambia desde fuera mueve el
  dial sin volver a sintonizar. Con la radio sonando, suena la nueva; parada o en pausa, solo queda delante (`picked`).
  `tuning`: hasta que el reproductor confirma (o 5 s).
- `PlayerConnection.pauseHere()`: ⏸ para también mientras conecta. `PlayerSharedState.radioReconnecting`: mientras se
  reintenta tras un corte, «Conectando…» con ⏸; si no hay manera, «No se pudo conectar» con ▶.
- Logos de las emisoras de Kalena: recuadro oscuro también en el tema claro (`Artwork`, solo Material y solo los suyos). Medido:
  en claro se perdía el 100 % de Cadena SER, el 66 % de Melodía FM, el 60 % de LOS40 Dance y el 37 % de Kiss FM; en oscuro, 0.
- Pruebas: `RadioDialTest` (móvil y tablet) y su vídeo `film`; capturas `RadioShots`.
- **Perfil (Material):** de tres propuestas, Rubén eligió «la 3 sin portadas» (26-dic). `ProfileCard` (fondo `playerGround()` del
  esquema de la app, foto en la «galleta», línea de estado y `MaterialProfileStats` ya sin cuadros de colores) y `Tile`. Desde
  1100 dp de pantalla, tarjeta y opciones una al lado de la otra; por debajo, en una columna de 640. Pruebas: `ProfileShots` (`everythingIsThere`).
  Descartadas: 1 (tú), 2 (tu música), A (portadas en la tarjeta) y B (fila de música), en la rama `leo/perfil-propuesta`.
- Descartadas en Radio: 1 (solo el color), 2 (solo el dial) y 3 (lista), en la rama `leo/radio-propuesta`.

## 3.15.5 — El fondo del reproductor con el color de la portada (25-dic)
Rubén, tras usar la 3.15.0: «tiene como mucho efecto desenfoque por debajo de la portada, me deja borroso algunos títulos»,
«no quiero borroso por arriba, queda muy feo», «deja las portadas como estaban». De lo que se le enseñó eligió «con su color».
- **Fuera el fundido:** `CoverDissolve.kt` quitado (y `growingBlur` de las cabeceras). `MaterialPlayer.kt` vuelve a la portada
  de la 3.14.5; se conserva de la 3.15.0 el arreglo de `sideArea` (arrastrar en la cola de la tablet no cierra).
- **`PlayerGround.kt`:** `ColorScheme.playerGround()` (degradado de tres paradas) y `onPlayerGround()` (los grises del
  reproductor en ese tono). El tono sale de `inversePrimary` del esquema de la canción: va con él, sin otra consulta ni
  otra animación, y no hay fotograma sin color. Saturación con tope (32 en oscuro, 20 en claro); portada gris, fondo gris.
- La caja que crece desde el minirreproductor pinta el mismo degradado, parada por parada (si no, se veía como una ventana).
- Las hojas (cola en móvil, calidad, dispositivos) siguen en los grises de Kalena. La letra entera, como estaba.
- Sin portada, el color de reposo de siempre (verde musgo o la paleta de Ajustes). Una portada que no se pudo leer ya no se
  guarda como «sin color»: se vuelve a pedir y, mientras, gris; antes quedaba el color de la canción anterior.
- `ThemeStatusIcons`: con el reproductor abierto, el reloj del móvil va con el tema (en claro quedaba blanco si debajo
  había un álbum o un artista).
- `coverShadow`: sombra propia de la portada (y de la que vuela); la de Android deja un hueco cuadrado que se veía sobre el color.
- Vídeo: `GroundVideoShots`. Prueba: `PlayerGroundTest` (contraste de textos y botones con 219 colores, en oscuro y claro).
- Descartado: portada entera con su reflejo alrededor, y franja lisa o negra arriba (rama `leo/portada-nitida`).

## 3.15.0 — Reproductor de borde a borde y herramientas al día (25-dic)
- **Herramientas:** Compose 1.13.1 (BOM 2026.12.00), Kotlin 2.5.0, AGP 9.5.3, Gradle 9.9.4, Media3 1.11.2, Coil 3.7.0, Haze 2.3.0, Compose Multiplatform 1.13.0, serialization 1.13.0, core 1.20.0, lifecycle 2.11.1 y Wear Compose 1.7.2. `compileSdk` 37.1 (lo pide Compose 1.13); `targetSdk` igual. Antes y después comparados en 481 capturas de los dos estilos: solo cambian datos de prueba.
- **Sonido de los toques:** Compose 1.13 hace sonar cada toque si el móvil tiene los sonidos puestos. `android:soundEffectsEnabled=false` en los temas (app y reloj); prueba `TouchSoundTest`.
- **Reproductor (Material):** `CoverCarousel` mide el ancho entero × hasta la letra (0,7 a 1,3 veces el ancho); en la tablet a pantalla completa, la mitad izquierda. Las portadas se deslizan una junto a otra bajo `coverDissolve`, que no se mueve. La que vuela desde el minirreproductor va ahora debajo del contenido (`MaterialPlayerOverlay`: fondo, portada, reproductor) y lleva el mismo fundido, así que aterriza igual que queda. La radio conserva su logo de siempre.
- **`CoverDissolve.kt`:** `growingBlur` usa el difuminado progresivo de Compose 1.13 (Android 13+). `CoverDissolve.blurs` lo prueba una vez y, si no se puede compilar, queda solo la sombra: en Robolectric nunca se puede (robolectric#9691), así que las capturas usan `bands`, que lo imita (`KALENA_BLUR=1`).
- **Portadas animadas que no salían (Rubén, 25-dic: «hay portadas animadas que no cargan […] se queda la estática»).** Medido el 25-dic con 240 álbumes de 22 artistas en la tienda de España (79 con animada):
  - **El mismo álbum repetido** con el mismo nombre y solo uno se mueve (11 obras). `albumVideo` se quedaba con el primero. Ahora, si no tiene vídeo, mira hasta 3 ediciones más del mismo artista (las de igual nombre, antes): `editions`, `otherEdition`. Clave `albumvideo4`: se vuelve a buscar todo.
  - **La primera imagen del vídeo no es la portada** (Midnights 89, MAÑANA SERÁ BONITO 23, con el límite en 15). `AppleVideo.cover` guarda la portada quieta de ese álbum en Apple y `isOf` acepta si la del usuario coincide con una de las dos. Short n' Sweet (Deluxe) sigue protegida. Guardar animadas en Jellyfin (`MotionCovers`) sigue exigiendo la primera imagen.
  - **Apple rechaza (403) la cuarta pregunta seguida** a su buscador y un álbum difícil necesita hasta cinco; cada intento empezaba de cero. Ahora `answers` guarda lo contestado (24 preguntas), `paceSearch` espacia a 3 cada 4 s y `AppleAlbumMotion` reintenta a los 6, 20, 45 y 90 s mientras se ve la portada. `HeroVideo` reintenta un vídeo cortado a los 2, 8 y 32 s.
  - Comprobado contra Apple con 16 álbumes: 13 salían con la 3.14.5; ahora, los 16. Pruebas: `AppleAlbumSearchTest`.

## 3.14.5 — «Favoritas» como las playlists, Material (25-dic)
- Rubén: «la 1 pero reformada la imagen, que pegue más con el diseño actual» y, de tres (`leo/favoritas-propuesta`), «A».
- `FavoritesArt.kt`: dibujo con el corazón y siete ecos; salen al abrir una vez (1,1 s) y se quedan quietos; con «Reducir movimiento», quietos desde el principio. Sirve también para la página estrecha al lado de la lista de Biblioteca.
- `MaterialFavoritesScreen` con `MaterialAlbumPage(playlist, heart)`; colores de `FAVORITES_SEED` (`MaterialPageTheme(seed)`). `LocalHeartMarks`: ahí las filas no llevan corazón; una recién quitada lo lleva vacío.
- La tarjeta de Biblioteca (`FavoritesCover`), el mismo dibujo quieto (Rubén: «también se cambia»).
- Pruebas: `FavoritesPageShots`.
- **Vuelo de «Favoritas»:** `FavoriteSongsRoute` es ahora `detailScreen` y cuenta como detalle solo en Material. Su tarjeta (`FavoritesCover`) y su cabecera se registran con `LIBRARY_FAVORITES`. Como no es una foto, `MaterialCardPage` dibuja `FavoritesArt`: `place` (0 tarjeta, 1 página) lo da lo abierta que está la página, y al abrir los ecos se recogen en el corazón y salen otra vez en la página. La cabecera sale ya mientras se leen las canciones (`FavoritesContent`).
- **Explorar (Material):** `ExplorePageContent` usa `MaterialAlbumPage(pictures = …)` con las cuatro portadas; Galaxy conserva la suya. `PageKind.EXPLORE` sustituye a `COLLECTION`: la portada que vuela va a la primera de las cuatro. `cardShell(over)`: la sombra y el nombre del género viajan sobre la imagen; `cardShell(whole)`: la tarjeta de la década viaja entera.
- **Panel de Biblioteca (tablet):** `MaterialAlbumPage` con `LocalLibraryPane`; quitado `CollectionPane`. `MaterialCollectionPage` ya solo la usan pruebas antiguas.
- Pruebas: `FavoritesCardShots`, `ExploreCardShots` (género y década), `FavoritesPageShots` (panel).

## 3.14.0 — Playlist y artista como el álbum, Material (24-dic)
- Rubén: «2 y B si queda bien y no queda borrosa, si no la A».
- Playlist: `MaterialAlbumPage(playlist = true)`: K en su galleta junto a «Playlist» (sin marco dentro de la página), filas con portada (`SongCover`, sin registrarse en `LocalArtSpots`: el vuelo iba a la miniatura), orden (`tools`) y Descargar (`third`; descargada, pide confirmación). `PageKind.ALBUM`. Al lado de la lista de Biblioteca, la página estrecha de antes.
- Artista: nombre o logo a la izquierda; `ArtistButtons` (Reproducir en el color del logo, Rubén 15-dic). La foto se desvanece al plegarse la cabecera. Fuera el círculo de la tablet (`ArtistHeaderTrial`).
- Tablet tumbada, dos formas elegidas por artista al abrir y guardadas mientras la página está (`beside`, `ArtistLayouts`): banda ancha si `wideArt` mide al menos 1.600 px (`ArtistLayouts.SHARP`), si no `ArtistBeside` (foto a la izquierda). Medido el 24-dic en Apple Music: Louis Tomlinson, ancha de 2.880 de alto; Dua Lipa, vídeo 16:9 de 2.160; Tate McRae, ninguna ancha (902 px la que hay). Primera visita sin respuesta de Apple aún: manda si hay fondo ancho en Jellyfin.
- La ancha se pide al ancho de la pantalla (2.000–2.880 px; antes 2.000).
- Rubén, vídeo del 24-dic: «el nombre en blanco, ahí color no»: artista del álbum, «Playlist» y nombre del artista en `onSurface`.
- **Vista previa de la letra (los dos estilos), Housewife otra vez:** enseñaba el coro apagado 8 s en vez de la frase. No era lo de la 3.6.6x: con la letra de Jellyfin el coro lleva la hora de su frase + 10 ms (`LrcWriter`) y Jellyfin pierde el final de la última palabra, así que `previewLineIndex` (que pedía un final conocido) la daba por acabada. Ahora vale el final calculado. Prueba con los tiempos medidos: `KaraokeTest.thePreviewKeepsTheLineWhoseEndJellyfinLost`.
- **Todas las frases, no solo esa** (Rubén, 25-dic): dos causas más. (1) El turno de cada frase se calcula una vez para toda la letra (`Lyrics.previewTurns`): cada una tiene el suyo y solo van hacia delante; vale también para letras solo por frases. Medido con 83 letras reales de lrc.red, tal cual y como las devuelve Jellyfin (23.950 frases): ninguna sin salir, ninguna vuelta atrás (`KaraokeTest.noLineOfRealLyricsIsLeftOut`, con `KALENA_LYRICS=<carpeta de .ttml>`; las letras no van al repositorio). (2) Una frase que no cabía ni a 14 sp se descartaba y quedaba solo la siguiente, apagada: ahora sale a su tamaño y sube fila a fila con la voz (`longLift`; `LyricsMotionShots.longLinesShow`, de 75 a 210 letras, los dos estilos).
- Pruebas: `ListPageShots` y variantes, `CardCoverShots`.

## 3.13.15 — Página de álbum «Portada viva», Material (24-dic)
- Rubén eligió la opción 1 de tres (rama `leo/album-propuesta`). `ui/material/MaterialAlbum.kt` (`MaterialAlbumPage`): portada cuadrada y entera de borde a borde (`albumCoverRect`: ancho de la página; tablet tumbada, el 46 % izquierdo), fuera de la lista, que sube a la mitad de velocidad; el degradado se dibuja 2 dp más allá de la portada (si no, una línea suya se veía al pie a medio píxel). Filas `AlbumTrackRow`: sin caja, artista solo si no es el del álbum.
- Vuelo: `PageKind.ALBUM` en `CardTransform.kt` con el mismo `albumCoverRect` y esquina 0; `LocalPageOpen` dice cuánto está abierta la página y los textos entran (y se van) por él (`comesIn`). Playlists y Explorar siguen con `PageKind.COLLECTION`.
- Al lado de la lista de Biblioteca (`LocalLibraryPane`) sigue la página estrecha de 3.13.0.
- Portadas animadas: el vídeo va sobre la portada, dentro de la página; en el vuelo viaja la foto quieta de la tarjeta, que se cruza con él (`standAlpha`). Material pide hasta 1080 px (antes 768/960), también en el reproductor para guardar un solo archivo. Galaxy, igual que antes.
- Pruebas: `AlbumPageShots` (página, vuelo y vuelo con una portada que se mueve), `CardCoverShots` (el álbum con la página nueva; las playlists con la suya), `AnimatedHeaderShots`, `AlbumParityShots`.

## 3.13.10 — Ventana de la canción en Identificar, Galaxy (24-dic)
Jorge, 24-dic, sobre las tres ideas de Rubén: «ninguna pega con el aspecto de Galaxy». Dos propuestas propias en la app
(capturas reales): «Cristal sobre aurora» y «Como el reproductor»; eligió «Cristal».
- `ui/identify/GalaxySongWindow.kt`: lo mismo que `MaterialSongWindow` (mismos datos: `songFacts`, ahora `internal`,
  `libraryMatches`/`askLibrary`, `releaseDay`, `largeArtwork`) con aspecto de Galaxy: fondo `GalaxyBackdrop` con los
  `glows` de la portada (`rememberKnownUrlColors`), portada con resplandor de su color, vista previa en cápsula de cristal con
  la barra de onda del reproductor (`ProgressTrack(..., galaxy = bars)`), datos en pastillas de cristal (la del álbum lo
  abre si es tuyo), «Reproducir completa» en el color de acento. Cristal propio (`winGlass`, blanco 10 %): la ventana es
  siempre oscura. Sube desde abajo (móvil) o aparece centrada con escala (tablet); se cierra tirando hacia abajo.
- `IdentifyScreen`: `windows = material || galaxy`. En Galaxy la lista sigue siendo la suya (`HistorySection`) con
  `onOpen`: tocar una fila abre la ventana; sin botón de vista previa ni Spotify en las filas (como Material). La pausa de
  la música al escuchar, también en Galaxy.
- Pruebas: `GalaxySongWindowShots` (móvil, tablet horizontal y vertical; completa, «No está en tu biblioteca», desde la lista).
- Fuera (Jorge, 24-dic: «vamos a quitar las estadísticas de escucha» y «Kalena Recap también, los vamos a rehacer más adelante»):
  - Estadísticas de escucha: `ui/stats/*`, `MaterialStats.kt`, `ListeningStats`, `ListeningHistory`, `StatsRoute`/`StatsListRoute`,
    `openStats*` y el botón de Perfil en los dos estilos (en Material la fila del título guarda sus 48 dp). Se queda la cifra
    «horas este mes» de Perfil.
  - Kalena Recap: `ui/recap/*`, `RecapActivity` del manifiesto, la entrada de Inicio (icono en Galaxy, tarjeta en Material) y la de
    pruebas de Ajustes. Se quedan los datos para rehacerlo: `ListeningLog`, `ListeningLogSync`, `RecapStats`, `PlaysReset`, y el
    `FileProvider` `recapshare` (lo usa el informe de la biblioteca).

## 3.13.5 — Ventana de la canción en Identificar (24-dic)
Rubén, 24-dic: «al darle se abre una ventana y ves información sobre la canción y quitar lo de Spotify… mostrar de una
manera más estética la vista previa, más de app música premium»; de tres diseños, «A». «Me gusta como busca actualmente»:
la búsqueda no cambia. «Lo de Galaxy que lo decida él»: todo va tras `Sonora.visual.material`.
- `MaterialSongWindow`: ventana propia (`Dialog`), desde abajo en el móvil y centrada en tablet (portada y textos lado a lado
  en horizontal). La portada ocupa lo que dejan los textos (al menos el 34 %), para que el botón se vea sin deslizar. Color:
  `windowTone`, nunca tan claro que el blanco no se lea. En el tema claro también es oscura.
- En Material, `Found` abre la ventana y detrás la pantalla queda en reposo; al cerrar, `IdentifyViewModel.seen()`.
- Datos: `AppleLooks.songFacts` (una pregunta al buscador de Apple, por título y artista; el del mismo álbum primero). Solo se
  recuerda en memoria. Lo que no se sabe no sale. «Reproducir completa» y abrir el álbum, solo si está en la biblioteca.
- `PreviewPlayer`: pausa, posición y fundidos (420 ms al entrar, 220 al salir), usados solo por la ventana. La onda es un
  dibujo fijo por canción (`waveOf`), no el sonido.
- Pantalla (Rubén, 24-dic: «un cambio que pegue bien con lo que acabamos de hacer»): `MaterialIdentified`, filas como las de
  «Todo», sin caja; textos cortos. ✓ junto al artista; «No la tienes» a la derecha (entonces el título puede ir en dos
  líneas) y «No está en tu biblioteca» en el sitio del botón («un mix del 2 y el 3»). Solo cuando Jellyfin ha contestado.
  `askLibrary`: se vuelve a preguntar al añadir o quitar canciones y al volver la conexión; al cambiar de cuenta se olvida todo.
- La ventana crece desde la portada tocada o el botón (`GrowFrom`, `SeenShape`: el recorte va de la portada a la ventana
  entera; 520 ms); los textos entran al final. Con «Reducir movimiento», sin animación.
- `PlayerConnection.hushWhileListening` / `endHush`: la música de este dispositivo para mientras escucha el micrófono y sigue
  después, solo si la paró Kalena, nadie la tocó y siguen las mismas salidas de sonido (auriculares quitados: no sigue).
- Los textos se desplazan si no caben; arriba del todo, tirar hacia abajo mueve y cierra la ventana (`nestedScroll`).
- Pruebas: `SongWindowShots` (móvil, tablet, vertical, claro, pequeño con letra grande, fotogramas), `AppleAlbumSearchTest.aSongsFacts`.

## 3.13.0 — Biblioteca en una sola lista (24-dic)
Rubén, 23-dic, de tres diseños: «el 2 creo que queda mejor si le haces un diseño inteligente y que quede bien en todos los
aspectos»; y «quita los atajos de Buscar». Solo Material (en Galaxy, «Todo» y los atajos son decisión de Jorge).
- **«Todo»** (`LibraryAllViewModel`, `LibraryRepository.libraryEntries`, `libraryEverything`): álbumes, artistas de álbum y
  playlists, ligeros y guardados en el móvil. Fijados primero (en su orden), «Favoritas» y el resto. «Recientes» = lo último
  escuchado o añadido (Jellyfin solo guarda la fecha en las canciones: salen de las 400 últimas; playlists, de
  `PlaylistOrder.lastPlayed`). La fila de fijados desaparece: van dentro de «Todo».
- **Cabecera quieta**: título y secciones (`SectionChips`) fijos; solo se mueve la lista, que se funde al subir. Cada
  sección tiene su `LazyListState`. «Descargadas» es un chip que filtra la sección elegida.
- **Filas** (`LibraryRow`) por defecto y con «Lista»; las demás vistas de «Visualización» siguen igual (`coverConfig`).
- **Tablet** (`LibraryPane`): desde 1080 dp de ancho, lista de 420 y al lado la página real (álbum, playlist, artista) con su
  propio `Navigator`: lo que se abre desde ella se queda ahí y atrás vuelve. `CollectionPane`: cabecera tumbada. Con el
  reproductor abierto o en vertical no cabe: lista sola en dos columnas y todo se abre como siempre.
- **Con el reproductor abriéndose o cerrándose** todo se coloca de una vez para el ancho final (`LocalWidthToCome`); el
  contenido del panel se va antes que su fondo y vuelve después: nunca se lee sobre la lista. Al pasar de una a dos columnas
  lo de arriba sigue arriba. El sitio de cada página del panel se guarda (`SaveableStateHolder`) y sus ViewModels se sueltan
  al cerrarla (`LibraryPaneStores`).
- **Sin conexión**: `library-entries` no se borra al vaciar la caché tras una edición (`JsonDiskCache.clear(keep)`; al cerrar
  sesión, sí). Con «Descargadas», «Todo» sale de lo descargado. Un cambio en una playlist relee solo las playlists.
- «Recientes» se mueve al escuchar un álbum o artista aquí (`LibraryOrderStore.markHeard`, solo en este dispositivo). Lo
  fijado se ve aunque su sección esté apagada en Ajustes. Eliminar una playlist la quita de los fijados (también en Galaxy; `PlaylistRepository.deleted`).
- La lupa se ve siempre a propósito (antes, solo al bajar): con la cabecera quieta tiene su sitio fijo.
- `listAnim` salía de 1 a −1 pasando por la rama de entrada: la lista empezaba hacia el lado contrario (`leaving`).
- Pruebas: `LibraryEverythingTest`, `LibraryListShots` (móvil, tablet, vertical, claro, letra grande, fotogramas).

## 3.12.5 — Repaso de la 3.10.0 a la 3.12.1 y géneros en Jellyfin (23-dic)
Rubén, 23-dic: «haz un revisado de todo lo que hemos hecho estos días», «que al encontrar de Apple Music el género que
lo cambie en la canción en Jellyfin» y «el fundido de la tablet, busca una fórmula que quede mejor».
- **Géneros en Jellyfin** (`data/genres/GenreWriter`, ajuste `genresToJellyfin`, apagado de fábrica porque cambia el
  servidor; solo administradores): cada canción de un álbum que Apple tiene pasa a tener solo ese género. Se reenvía la
  canción entera (Jellyfin sustituye todos los campos) cambiando `Genres`/`GenreItems` y añadiendo `Genres` a
  `LockedFields` (no `LockData`: lo demás se sigue actualizando). `ArtistItems` y `AlbumArtists` van a null: Jellyfin
  entonces los deja como están (leído en su código 10.10.7, 10.11.5 y master); reenviados tal cual los da, la 10.11 los
  reordena y pierde el que no tiene ficha. Lo mismo se arregló en `SongEditor.setCover` y `withAlbum`. Nunca se escribe un
  género supuesto por el artista. Lo que tenía cada canción va a `GenreOriginals` (archivo al que solo se añade, con
  `fsync`, `filesDir/genre-originals`) ANTES de cambiarla; si no se puede guardar, no se cambia. «Restaurar géneros
  originales» respeta lo corregido a mano después, no olvida nada por un 404 pasajero y solo existe en el dispositivo que
  hizo el cambio. El archivo de audio no se toca. Pruebas: `GenreWriterTest` (servidor de mentira que se comporta como
  Jellyfin; incluye el recorrido entero de `AppleGenres` por `AppleGenres.Library`).
- **Ritmo con Apple, medido el 23-dic**: 4 preguntas en 3 s → 403; una cada 6 s, sin rechazos. La 3.12.0 preguntaba a
  ráfagas y álbum a álbum (2–6 preguntas): 500 álbumes, 1 h 40 min como mínimo. Ahora `artistsAlbumTracks`: por rondas
  de 8 artistas, una pregunta por artista (su número), una con los álbumes de todos y una por cada 20 álbumes con sus
  canciones (el límite de 200 es por artista y por álbum). Real: 15 álbumes de 8 artistas, 10 preguntas, 56 s, los 15
  encontrados. `attribute=artistTerm` NO sirve: se llena de versiones de otros (faltaba MOTOMAMI). Un rechazo repite
  solo esa pregunta (`getPatiently`). Empieza por los artistas más escuchados.
- **Mezclas de Inicio** (`ForYou`) con los géneros de Apple, y elecciones quietas: `HomeCache.keepingPicksOf` (semilla y lo
  que Jellyfin elige al azar), `ForYou.decade(seed)`, y `homeFeed(quiet)` cuando cambia la biblioteca.
- **Buscar**: lo que se ve no cambia; lo nuevo se lee al salir (`SearchExploreData.refresh`). «Ver todas»
  (`ExploreSongsRoute`, `ExploreSongsViewModel`): la lista de ids se fija al entrar y las canciones llegan de 150 en 150.
- **Fundido** (`RowEdgeFade.kt`, `FadingRow`): fuera el de la página (3.12.1: casi no se veía y rozaba los ⋮); solo las
  filas que se deslizan, 144 dp, con curva smootherstep (plana al empezar y al acabar). Al final de la fila no hay fundido.
- **Búsqueda de fallos** (Rubén, 23-dic: «busca si hay algunos fallos en Kalena o Material… lo solucionas y publicas»):
  - `PlaybackService.recoverAfterNetworkLoss` y la radio: tras la espera solo `prepare()`; `playWhenReady` ya guarda si
    debe sonar (pausada durante la espera, volvía a sonar sola). Si ya no está en IDLE, no se toca nada.
  - `playNextAvailableOffline` sigue `shuffleSequence()`. `onPlaybackResumption` restaura aleatorio y repetición.
  - `CrossfadeController`: la duración es lo que queda de verdad; si el principal ya pasó a la siguiente mientras se
    preparaba, se cancela; con una sola canción en «Repetir todo» no hay fundido.
  - `MaterialPlayer`: la vecina al deslizar es la del orden de reproducción (`queue.index`), como Galaxy. «Reproduciendo
    desde»: los `MIX` con id son de artista; la reproducción automática no se toca (los dos estilos).
  - `ArtistViewModel.ownSongs` y `ExploreViewModel`: lo leído vive con la página (se releía al volver y todo se movía).
  - `HomeViewModel`: una ráfaga de avisos de Jellyfin es una sola lectura (`collectLatest`).
  - «Descargadas» (Material): `rememberSaveable`, «Aleatorio» solo con ellas, sin «Favoritos»/«Año», «Nada descargado».
  - Radio: anterior/siguiente con la radio parada ponen la emisora vecina; `Radio.known` recuerda la última quitada.
  - `playRecentSong` (por id, no buscando el título), `maybeAutoplay` reintenta, y los errores salen siempre en español.
- **Reproducciones**: acabada la cola y vuelta a poner la misma canción, `PlaybackReporter` no la anunciaba ni contaba (solo si empieza en los primeros 15 s:
  retroceder un poco al acabar no es otra escucha).

## 3.12.1 — Borde fundido junto al reproductor (tablet, Material) (22-dic)
Rubén, 22-dic (captura de la tablet, el borde de Inicio junto al reproductor): «¿no se puede poner algo para que
no se vea un corte brusco, como algo difuminado?». Propuestas en la app real (rama `leo/borde-panel`): A, fundido
de 56 dp; B, de 120 dp. Eligió la A. En la disposición de Material en tablet, la tarjeta de la página dibuja en
una capa propia (solo con el reproductor al lado, `sideK() > 0`) y sus últimos `PANEL_EDGE_FADE` (56 dp) × `sideK()`
pasan a transparente (`BlendMode.DstIn`, degradado horizontal), así que el fundido crece a la vez que se abre el
panel. Medido: el fondo bajo el fundido queda igual (14,14,14 frente a 13–14). Galaxy no cambia. Captura
`borde_fundido_tab` (Inicio guardado de ejemplo en `ProposalTabletShots.edge`). Revisión independiente: con 56 dp
el ⋮ y los corazones de las filas (a 24–48 dp del borde, margen de 24 dp) quedaban a medio apagar; el degradado
(`Modifier.panelEdgeFade`) es opaco en su primera mitad y se apaga en los últimos 28 dp, así que lo que respeta el
margen se ve entero y lo que cruza el borde (tarjetas de las filas que se deslizan) sigue fundiéndose.

## 3.12.0 — Géneros de Apple Music (22-dic)
Rubén, 22-dic: los géneros «que lo rastree… y los separe de forma más inteligente en vez de los metadatos
de la canción, porque hay canciones que tienen mal el género»; y «el primer género que asigne Apple Music a
cada canción».
- `AppleLooks.albumTracks(title, artist)`: el álbum en Apple (`findAlbum`, el mismo que las portadas animadas) y
  `lookup?id=…&entity=song`: cada canción con su `primaryGenreName` (en `country=es` ya viene en español:
  «Urbano latino», «Pop en español», «Música latina», «Alternativa»…; `AppleGenres.spanish` traduce los que
  lleguen en inglés).
- `data/genres/AppleGenres`: recorre los álbumes (`allAlbums`) que no ha mirado (o no encontrados, a los 2 días),
  uno cada 4 s (la búsqueda pública de Apple corta a unas 20 preguntas por minuto: medido el 22-dic, respuestas
  vacías al pasar de ~1 por segundo); si Apple no contesta, 1 minuto de pausa y, tras 5 seguidos, lo deja para la
  próxima. Cada canción: la de Apple con el mismo nombre (también sin «(feat. …)»), si no la del mismo disco y
  número (solo si el álbum tiene las mismas canciones), si no el género del álbum. Álbum que no está en Apple:
  el género más habitual de su artista; si no, el del archivo. Se guarda por servidor (`apple-genres`); álbumes
  borrados se olvidan. No toca archivos ni Jellyfin. Arranca al abrir Buscar (`rememberExploreData`), que relee
  los géneros cada 25 álbumes y al acabar, y enseña «Ordenando con Apple Music · X de Y álbumes».
- `LibraryRepository`: `exploreGenres`, la página de género y `MixSource.Genre` agrupan una lista ligera de todas
  las canciones (`liteSongs`, 10 min) por el género de Apple (o el del archivo mientras no se ha mirado). El id
  de un género es ahora su nombre. Prueba `AppleGenresTest`; captura `buscar_generos_apple`.
- Comprobado contra Apple de verdad (22-dic): MOTOMAMI → «Pop Latino», Un Verano Sin Ti → «Latin», SOS → «R&B/Soul»,
  Alpha → «Dance», Hit Me Hard and Soft → «Alternative» (con país US; en España llegan en español: medidos
  «Alternativa», «Clásica», «Música latina», «Urbano latino», «Pop en español», «K-Pop», «Dance», «Metal»…).
- Revisión independiente, arreglado: todas las preguntas a Apple pasan por un contador del último minuto
  (`AppleLooks.pace`); las del recorrido (`AppleLooks.Background`) esperan si ya van 10 en ese minuto, para dejar
  sitio a lo que se está viendo; una respuesta vacía es un fallo («demasiadas preguntas»), nunca «no está», y un
  álbum encontrado sin canciones también; solo canciones (`kind=song`, no vídeos). El recorrido fija el servidor
  al empezar, para si cambia, se cancela al cerrar sesión, pide antes las canciones a Jellyfin, solo avanza con
  Kalena delante y no copia el índice entero en cada álbum. Lista ligera (`LiteSong`) con candado y «generación»
  (una lectura tardía tras cerrar sesión no se guarda), agrupado fuera del hilo principal. Los géneros se releen
  al entrar en Buscar si se sabe más (`version`), nunca delante del usuario. Nombres: los del archivo pasan por
  los de Apple España y se igualan mayúsculas; los recopilatorios («Varios artistas») no toman género de artista;
  emparejado por nombre en el mismo disco y sin «feat.».
## 3.11.2 — «Como Spotify» más suave (22-dic)
- Jorge (captura de tablet, Go Easy): «le veo mucha diferencia la línea que suena del resto». `SPOTIFY_ACTIVE_GROW`
  1,2 → 1,08 (Galaxy y Material). Las que no suenan, «en un gris apagado» (Jorge): blanco al 45 %
  (`SPOTIFY_REST_ALPHA`), sin el color de la canción (se quita `spotifyInk`).

## 3.11.1 — La música se para al cerrar Kalena (22-dic)
Rubén, 22-dic: «al cerrar Kalena que deje de sonar la música, me molesta que siga sonando si he cerrado la
aplicación». `PlaybackService.onTaskRemoved` guarda la cola y llama a `pauseAllPlayersAndStopSelf()`
(antes solo se paraba si no sonaba nada). Excepción: con Android Auto conectado a la sesión
(`CloseRules.CAR_PACKAGES`: Android Auto y `com.android.car.media`) y sonando, sigue. Revisión independiente,
arreglado: solo cuenta la tarea de `MainActivity` (la de las playlists del widget, `WidgetPlayActivity` con
`taskAffinity=""`, se cierra sola y paraba lo que acababa de poner: `CloseRules.isKalenaClosed`); se sueltan las
conexiones propias al servicio (`container.player.release()`, `KalenaConnect.releaseServiceController()`) para
que llegue `onDestroy` (notificación fuera, «parado» al reloj); y el Recap, cerrado con Kalena, ya no reanuda
la música (`CloseRules.closedByUser`). Prueba `CloseRulesTest`.
El reloj recibe el «parado» al momento (`onDestroy`, desde la 3.6.10).

## 3.11.0 — Buscar tipo app de streaming (22-dic)
Rubén, 22-dic: Buscar «tipo app de streaming» con su servidor; de las propuestas, «la que creas que queda
mejor con todo lo actual pero le añades animaciones correspondientes para que no sea muy tosco al entrar o
salir». Elegida la 2 (como Apple Music, a juego con el Inicio de la 3.10.0).
- Datos (`LibraryRepository`): `exploreGenres(max=12)` (`MusicGenres` con `ItemCounts`, portadas de lo más
  escuchado de cada género), `exploreDecades()` (décadas con 5 canciones o más, la más nueva primero,
  «2020s»/«90s») y `explorePage(kind, id)` (60 más escuchadas por `PlayCount`; 10 canciones, 12 álbumes y
  12 artistas de ellas). `MixSource.Genre` para Reproducir/Aleatorio. Se calculan una vez mientras la app
  está abierta (`SearchExploreData`).
- `SearchExplore` (los dos estilos): géneros en tarjetas 1,45:1 (2 columnas en móvil, 4 en tablet),
  décadas como mosaico de 4 portadas (fila que se desliza en móvil, cuadrícula en tablet: la fila se
  cortaba a media tarjeta en el borde de la columna), atajos (solo Material; Galaxy conserva su
  «Explorar»). Parámetros `gutter`/`head` para el margen y la cabecera de Galaxy. Entrada escalonada
  (`Entrance`: 40 ms por paso, aparece y sube 1/8; nada con «Reducir movimiento»).
- Sugerencias (`suggestionsOf` + `SearchSuggestions`, los dos estilos): con el teclado abierto y
  resultados, 2 artistas, 2 álbumes, 4 canciones y 1 playlist, primero los que empiezan por lo escrito,
  lo escrito en negrita; ↖ lo pone en la caja; «Ver todos los resultados» cierra el teclado y muestra todo.
- Página (`ExploreRoute`, `ExploreScreen`/`ExplorePageContent`): se abre desde la tarjeta con
  `CardTransform` (la tarjeta registra `spotId = "explore:kind:id"`; `itemOf`/`kindOf` la tratan como
  colección) y vuelve a ella. Medido en `ExploreCardShots` (móvil y tablet): la portada está en cada
  fotograma, sin saltos ni parpadeos (`FrameAudit`), al abrir y al cerrar. Toma los colores y la letra
  del estilo (Galaxy, los suyos).
- Capturas: `SearchExploreShots(Tablet)` (Material y Galaxy: inicio, sugerencias, página).
- Revisión independiente (22-dic), arreglado: `MusicGenres` con `includeItemTypes=Audio` (sin él Jellyfin no
  rellena `SongCount` y no salía ningún género; si aun así no hay cifras, se cuentan con la consulta de
  cada género); como mucho 3 lecturas a la vez (`exploreGate`) y 12 canciones por género/década para las
  portadas; orden «más escuchadas primero y, entre las no escuchadas, A→Z» (`sortEach`); décadas desde
  1920; la caché (`SearchExploreData`) se relee a la media hora, guarda también lo vacío y se vacía al
  cerrar sesión (y `SearchCategories.kept`); la entrada escalonada solo la primera vez (`rememberSaveable`:
  al volver de la página la tarjeta ya está quieta, comprobado en `ExploreCardShots` con la tarjeta real);
  hueco reservado mientras se leen los géneros; décadas sin géneros también en Galaxy; al cerrar el
  teclado con Atrás se quitan las sugerencias (`isImeVisible`); al completar con ↖ el cursor va al final
  (los dos campos); página: error con «Reintentar», barra y franja de fondo como la del álbum
  (`PageBar`/`TopScrim`, altura con `pageStatusTop`), filas de álbumes y artistas de borde a borde en
  tablet, sin fundido con «Reducir movimiento», «Reproducir» en orden de lo más escuchado (60) y
  «Aleatorio» la mezcla; mosaico con menos de 4 portadas alternadas; TalkBack sin nombres repetidos.

## 3.10.5 — Textos de Ajustes y ajustes obsoletos (22-dic)
Rubén, 22-dic: «la explicación… más profesional y breve… hay veces que leo una explicación y me siento
tonto» y «elimina los ajustes que se hayan quedado obsoletos porque ya no se usan o no se pueden usar».
- 77 explicaciones de Ajustes y del ecualizador repasadas (doc «Kalena — repaso de textos explicativos»):
  34 quitadas (repetían el título o lo que enseña el valor) y 43 acortadas; también en `SettingsIndex`.
- Y 31 textos más fuera de esas filas (Estilo, Paleta, Perfil de Material, Buscar de Material, letras,
  sincronizar letra, editar, ecualizador de Material, actualizaciones, Inicio vacío, Identificar). Los
  archivos solo de Galaxy (`ProfileScreen`, `PlaylistScreen`, `LibraryScreen`, `SearchScreen`,
  `OfflineScreen`) no se tocan: su texto es de Jorge.
- Quitados: «Controles con el color de la portada» (`coverColorControls`: solo actuaba con `reform`, que es
  `false` desde el 28-oct) y los datos muertos `tabletPlayerView` (+ `TabletPlayerView`) y `playsResetDone`
  (sin pantalla ni uso). Sus claves guardadas se ignoran.
- Material: `MaterialExtras(showShuffleRepeat = look.showShuffleRepeat)` (antes `true` fijo: el ajuste no hacía
  nada en Material; paridad con Galaxy).
- Perfil de Material: la etiqueta de cada cifra en una línea, con tamaño automático (Rubén: «canciones»
  partido en «cancione / s»).
- Cifras del Perfil (Rubén: «que no se distorsione el recuadro» y «mejor abreviado en los dos
  sitios»): `MaterialProfileStats`, cuatro cajas iguales (alto común, línea del número fija), con
  `shortCount` (≥10.000 → «12,3 mil», ≥1.000.000 → «1,2 M») en móvil y tablet; si no caben, se encogen
  (mín. 8 sp). Galaxy: cada cifra su parte de la fila y el número se encoge (sin abreviar). Capturas
  `ProfileStatsShots`.
## 3.10.2 — «Como Spotify» sin retraso ni empujones (22-dic)
- Vídeo de Jorge (48014, móvil Galaxy, Go Easy), medido: la línea nueva se encendía y la vista subía ~1,4 s
  después (esperaba al último sonido de la anterior, `heldFrom`/`heldLines`); al crecer por tamaño de letra
  empujaba a las de debajo; las no activas al 32 % del color salían casi blancas.
- Ahora, con `spotify`: una sola línea encendida y seguida (`firstLit` = `activeIndex` en Galaxy; sin
  `heldLines` ni `heldNow` en Material); la activa crece en `graphicsLayer` (×1,2) sobre un texto medido a
  1/1,2 del ancho, sin recolocar nada; `spotifyInk(tono)` = 62 % del color (`vibrant` en Galaxy, `primary`
  en Material), aclarado hasta luminancia 0,42 como mínimo. Material: relleno 7 dp.

## 3.10.1 — «Como Spotify», medida contra Spotify, y la revisión en vídeo de Jorge (22-dic)
- Vídeo de Jorge (22-dic, tablet partida: Kalena Material con «Como Spotify» y Spotify al lado, «Go Easy»):
  Spotify tiene la línea activa ~1,2× las demás, las líneas a ~1,85× el tamaño de letra, las no activas en un
  melocotón (tono de la portada), la línea entera de golpe y la activa a ~0,4 de la altura.
- Galaxy (`LyricsView`): `SPOTIFY_SCALE` 0,8, `SPOTIFY_ACTIVE_GROW` 1,2 (tamaño de letra animado, no zoom,
  para que parta líneas), interlineado 1,2, relleno 7 dp, no activas `spotifyTint` (blanco con un 32 % del
  `vibrant` de la portada) al 92 %, sin `wordSync`, sin el 1,02, la activa a `SPOTIFY_LINE_AT` 0,38.
- Material (`LyricsLines`): 26 sp (activa ×1,2), relleno 5 dp, no activas `lerp(blanco, primary, 0,32)`,
  sin karaoke por palabras, la activa al 38 % de la altura.
- Revisión visual de Jorge (22-dic, vídeos 24908 móvil Galaxy y 24911 tablet; fotograma a fotograma a 60 fps,
  sin fotogramas sueltos): `ArtistScreen` (Galaxy) no enseña las `topSongs` mientras llegan las suyas
  (`artistSongsNewestFirst`): antes la lista cambiaba a los ~100 ms; `PinnedRow` 72 dp, nombre en 2 líneas
  centradas (`minLines` 2). Apuntado sin cambiar: al cerrar el panel de la tablet la carátula vuela al
  minirreproductor y el panel se encoge aparte; «Starting From Zero» trae la carátula de «Flower In A
  Hurricane» (dato de Jellyfin).
## 3.10.0 — Inicio «tipo app de streaming, con la música de tu servidor» (22-dic)
Rubén, 22-dic: «secciones más tipo de app de música de streaming pero adaptado a una de música de
servidor… con contenido que tenga sentido, que se actualice cada vez que entras». Eligió el aspecto
«Tipo Apple Music» entre tres (rama de pruebas `leo/inicio-propuesta`, no se publica).
- **Contenido (`data/repository/ForYou.kt`, puro y probado en `ForYouTest`):** sale de las 400
  canciones más escuchadas (con géneros y última escucha) y de 300 sin escuchar al azar.
  - `artists`: artistas por reproducciones (sin «Various Artists»), con su género principal.
  - `styleGroups` → «Tus mezclas» (MixSource.Style): grupos de hasta 4 artistas del mismo género; las
    dos primeras fijas y el resto al azar. Al reproducir: mitad del grupo, mitad Instant Mix del primero.
  - `newForYou`: lo añadido último de esos artistas (rellena si hay menos de 3).
  - Esenciales (MixSource.Essentials): lo más escuchado del artista y luego el resto.
  - Radios (MixSource.Radio): Instant Mix de Jellyfin desde 3 artistas y 3 canciones.
  - `forgotten`: ≥3 escuchas y más de 45 días sin sonar.
  - `discover` (MixSource.Songs): sin escuchar, puntúa el género del usuario y más si el artista es nuevo; máx. 3 por artista.
  - Lo que cambia en cada carga usa `HomeCache.seed`, guardado con la caché (la copia del móvil enseña lo mismo).
- **Se renueva al volver:** `HomeViewModel` observa `ProcessLifecycleOwner`; tras ≥60 s fuera, carga en silencio.
- **Secciones (`HomeSection`):** nuevo orden; DISCOVER, NEW_FOR_YOU, ESSENTIALS, RADIOS, FORGOTTEN_FAVORITES.
  `HomeSection.OLD` apagadas por defecto; migración única: clave `home_hidden_2` (si no existe, se toman las
  ocultas de `home_hidden` + OLD). «Mezcla del día» deja de salir si hay mezclas por estilo.
- **Material (`ui/material/MaterialForYou.kt`):** `ForYouHead` (título en negrita y una línea breve),
  `MadeForYouCarousel` (Descubre + mezclas, tarjetas grandes), `TwoRowAlbums`, `EssentialsRow`, `RadiosRow`,
  `SongPages` (lista de 4 por página con menú al mantener).
- **Galaxy (`homeSection`):** las mismas secciones con sus piezas (SectionHeader, Carousel, AlbumCard,
  SmartMixCard, SongCard).
- Textos más breves (Rubén: «más profesional y breve»).
- **Canciones del artista por reproducciones** (Rubén, 22-dic: «ordenadas por reproducciones, exceptuando en
  álbumes»): `artistSongsMostPlayed` (PlayCount desc; empate, la más nueva) en «Canciones» de la página del
  artista (Material `MaterialPages`, Galaxy `ArtistScreen`) y en su «Reproducir» (`artistSongs(shuffle=false)`).
  El reloj sigue por álbumes (`artistSongsAlbumOrder`). Los álbumes, en su orden.
- **Reproducción al 90 %** (Rubén, 22-dic: «que al escuchar la canción al 90 %-100 % cuente»): al saltar,
  `PlaybackReporter.finish` leía `player.currentPosition`, que en `onMediaItemTransition` ya es la de la
  siguiente (≈0), así que una canción saltada al 95 % se daba por dejada al principio y no contaba (ni en
  Jellyfin ni en el historial de Recap). Ahora guarda dónde iba en `onPositionDiscontinuity` (llega antes) y
  usa esa posición. Prueba: `SkipNearEndTest`.

## 3.9.5 — Galaxy con lo de Material (3.6.95–3.8.5), el coche y el aspecto de la letra (21/22-dic)
- Jorge, 21-dic: lo de Rubén que no es aspecto, a Galaxy (norma del 18-nov), y de aspecto lo que eligió.
  `VisualPrefs.car` (de `SonoraRoot`, el modo Coche) y `galaxyNew = galaxy && !car`: nada de esto llega al coche.
- **Gesto de atrás** (`FullPlayer.GalaxyPredictiveBack`): `PredictiveBackHandler` como el de Material
  (`GALAXY_BACK_PEEK` 0,22), `enabled = morph.progress.targetValue == 1f` (un segundo atrás mientras se cierra lo
  dejaba a medias; Material tiene el mismo patrón y no se ha tocado). Fuera de Galaxy, `BackHandler` como antes.
  Móvil: `BackHandler` de letra/cola (`panel != NONE`) registrado después, cierra solo eso (Material: `!lyricsOpen`).
  Prueba: `AppAuditShots.galaxyPlayerPredictiveBack` (en tablet el reproductor abre en panel y no lo ejercita).
- **Menús** en el orden de `menuOrder`: `SongActionsSheet` («Editar canción» tras letra y sincronizar;
  `ExtraSongAction.listen` pone «Quitar de esta playlist» tras «Añadir a una playlist»), álbum (a continuación,
  cola, playlist, descarga, fijar, editar), playlist (descarga, fijar, editar…, eliminar), `WithCardMenu`
  (reproducir, descarga, fijar). Sin condición de estilo (en Coche estas opciones casi no salen).
- **Letra** (`LyricsView.SyncedLyrics`): `SCROLL_LEAD_MS` 500 para la vista (`aheadLine` en su propio
  `derivedStateOf`; en una pausa la vista se queda en sus «•••»); difuminado por distancia en `SyncedLine`
  (`blurDepth`: 3 / 4,75 / 6 / 7 dp, Android 12+, `BlurEffect` en `graphicsLayer`; la línea que viene en una pausa,
  nítida). Sin medir: los fps con el difuminado en un móvil de gama media (la lista ya va en capa aparte por su máscara).
- **Avisos** (`MessageState`, rama `galaxyNew`): icono 32 en círculo de cristal 72 con `popIn`; sobre el
  reproductor (`onGlass`) velo blanco 14 % (el cristal se vuelve blanco en tema claro). Cola vacía de Galaxy con
  `MessageState`.
- **Nombre** (`ArtistHero.ArtistName`, `DetailHero.HeroTexts`): `TextAutoSize.StepBased` (18 / 16 sp mínimo) con
  sus 2 / 3 líneas (Material usa una sola línea).
- **Tablet:** Buscar en columna de 760 dp (`GALAXY_SEARCH_W`; las listas no van de borde a borde como en
  Material); «Mezclas del día» con `GalaxyWideMixCard` (cristal, mosaico, botón ▶), tres si caben de 380 dp.
- **Aspecto de la letra** (Jorge, 21-dic, vídeos de Spotify y de Kalena): `AppSettings.lyricsLook`
  (`LyricsLook.APPLE` por defecto / `SPOTIFY`, clave `lyrics_look`), en Ajustes → Letras (`PlayerLookSettings`,
  los dos estilos) y en el buscador de Ajustes. Spotify = solo el texto (Jorge: «no cambiar el fondo ni la
  tarjeta»): Galaxy al 72 % del tamaño (`SPOTIFY_SCALE`), Material 24 sp en vez de 30; las líneas que no suenan
  todas al 62 %, sin difuminado ni adelanto de medio segundo. Capturas: `LyricsMotionShots.look*`.
- **Coche** (Jorge, con fotos de su coche): Connect fuera de `CarRail` y en `ProfileScreen` (`CarConnectAction`,
  interruptor, solo con `Sonora.visual.car`); Radio sin «Descubre más»; playlists `chunked(minOf(columns, n))`.
- Revisión independiente (21-dic): 3 graves (coche/Kalena tocados, segundo atrás, icono blanco en tema claro) y
  menores (adelanto en coche, coste por fotograma, pausas, línea que viene difuminada, letra/cola con atrás)
  arreglados; apuntados sin cambiar: autoajuste con 2-3 líneas, columna de Buscar.
## 3.9.0 — La marca de Kalena en Material (21-dic)
Rubén, 21-dic: «cambiar el diseño de las pantallas principales de Material y hacer rebranding más personalizado y
que pegue bien entre móvil, tablet y Windows». Primer paso, la identidad; luego, pantalla a pantalla. Se le
enseñaron, con capturas de la app de verdad (rama `leo/marca-propuesta`, portadas reales), cuatro caracteres
(«Las portadas mandan», «Vivo y con color», «Oscuro y premium», «Minimalista»); eligió el 1 «pero de otra forma… me
cansa tanto color por todos lados», y de dos versiones calmadas, la 6 («con un toque»); después, «letra nueva en todo».
- **Letra:** `KalenaFamily` (`MaterialTheme.kt`) = Bricolage Grotesque (OFL, `docs/licencias/BricolageGrotesque-OFL.txt`,
  `res/font/bricolage_grotesque_*.ttf`, latin, de @fontsource convertida a TTF) en todos los grosores; predeterminada
  de Material (`materialFont == null`; en Ajustes → Diseño se llama «Kalena»; Google Sans Flex ya no se elige). Los
  títulos (`displaySmall`, `headlineMedium/Small`, `titleLarge`, `MaterialTitles.screen`) un 30 % más grandes y
  −0,03 em (`kalenaTitle`, solo con la letra de Kalena). Las letras de las canciones de Material también (Rubén, «las
  letras de las canciones también con la nueva fuente»: `MaterialLyricsCard`, `LyricsLines`, `lyricsStyle` con
  `LocalMaterialFamily`); Galaxy sigue con las suyas.
- **Colores tranquilos:** `CoverScheme.calm()` sobre todo esquema de Material (`colorScheme`, también la paleta
  «Fondo de pantalla»): superficies, líneas y secundarios en grises neutros (claro y oscuro); `primary`/`tertiary` y
  sus contenedores siguen de la portada o la paleta. Lo elegido (pestaña de la barra, interruptores de la cola, modos
  de playlist, colaboraciones, fotos de Apple) se marca con `ColorScheme.chosen`/`onChosen` = `primaryContainer` en
  Material (revisión: gris sobre gris no se veía); `secondaryContainer` sigue gris (el botón «Aleatorio», como en la
  captura que eligió Rubén; ponerlo de color hacía cambiar su tono al abrir una página). `outline` (tercer color de texto) a 4,5 : 1. Sin luz:
  `MaterialAura` y `MaterialCoverStage` vacías (y quitadas del reproductor, la canción y la página de colección);
  `rememberCardTint` gris salvo `vivid` (Coche); mezclas y «Favoritas» en gris; el artista con la página en gris y los
  botones del color de su logo (`ArtistColours`). La caja del reproductor, lisa (`playerTop` = `surface`: con el
  degradado, al pasar del panel a pantalla completa en la tablet asomaba una ventana más clara; la auditoría lo vio
  ahora que el fondo es gris y se puede medir).
- Galaxy, Coche, el reloj (usa `primary`, que no cambia), el widget y Windows no cambian.
- Pruebas: `CoverSchemeTest` (superficies grises, el resto como antes); suite entera y auditorías de animación.

## 3.8.17 — Sin «Negro (AMOLED)» en Material (21-dic)
Rubén, 21-dic, al empezar el cambio de marca de Material: «el modo amoled quítalo». En Material, Ajustes → Tema ofrece
Según el sistema / Oscuro / Claro; un `ThemeMode.BLACK` guardado se lee y se muestra como «Oscuro»
(`AppSettings.shownTheme()`, en `SettingsScreen`; `SonoraRoot` ya lo trataba como oscuro). Se quita todo su código:
`LocalMaterialBlack`, `ColorScheme.amoled()`, las salidas de `MaterialAura`/`MaterialCoverStage` y las capturas
`*BlackShots`. `WithoutBlack`/`LocalSchemeBeforeBlack` siguen (dan al reproductor los colores de lo que suena).
Galaxy y Kalena (de Jorge) mantienen su «Negro (AMOLED)» (`BlackSonoraColors`), y también Coche (no es el aspecto
de Material: en Coche el selector sigue ofreciéndolo, revisión independiente del 21-dic). Prueba: `NoAmoledInMaterialTest`.

## 3.8.16 — Pestañas de la Biblioteca en píldora (21-dic)
Rubén, 21-dic (captura de la tablet): «optimizar la barra esta en móvil y tablet, queda fea». En la tablet la caja
oscura iba de borde a borde con las cuatro pestañas a la izquierda (180 cada una) y media caja vacía; en el móvil,
pegada arriba, «Canciones» rozaba el borde y la rayita iba pegada al borde de abajo. Se le enseñaron dos opciones con
capturas del código real y eligió la A. `LibraryPillTabs` (`MaterialLibrary.kt`): píldora de 52 de alto
(`surfaceContainerHigh`) con 6 arriba y abajo; la pestaña elegida rellena (`secondaryContainer`, texto
`onSecondaryContainer` en seminegrita) y el relleno se desliza con `spatialFast`; en el móvil entre los márgenes de
16, en la tablet como mucho 150 por pestaña y centrada. Igual arriba y pegada (ya no hay dos aspectos). El recorte de
la lista alrededor cuando está pegada (Jorge, 18-nov, «degradado») sigue la forma de la píldora (`pillRect`).
«Sin conexión» sigue con sus pestañas de raya (`MaterialLineTabs`), no se pidió. Galaxy no cambia.
Revisión independiente (21-dic), arreglada: el relleno se dibuja con el tamaño de la propia píldora (estaba 1-2
fotogramas tarde cada vez que se mostraba la página); `pillRect` en píxeles enteros como la maqueta; un solo tamaño de
letra para las cuatro, el mayor (hasta 15) en que caben todas (móvil estrecho o letra grande: nunca cortadas);
`selectable` con `Role.Tab` y `selectableGroup` para TalkBack.
Prueba: `LibraryTabsPillShots` (móvil, tablet horizontal y vertical, tema claro, móvil de 360 con letra a 1,3: una
fila, centrada, junta en la tablet, tocar elige, pegada arriba).
- **Arreglo: una página del mismo tipo sobre otra** (vídeo de Rubén del 21-dic, tablet: de «Más de…» de un álbum a
  otro, sin animación, la página en negro ~0,2 s y la nueva de golpe). `AppNavigator.go` navegaba con
  `launchSingleTop`: con la página de arriba del mismo tipo (álbum sobre álbum), la librería reutilizaba esa entrada
  con el id nuevo (mismo `id` de entrada): ni transición ni vuelo desde la tarjeta, la página vacía mientras cargaba, y
  «atrás» se saltaba el primer álbum. Ahora otro álbum, artista, playlist o canción se abre encima (como ya hacían las
  estadísticas); el mismo otra vez (doble toque), una vez. En los dos estilos (es función). Prueba: `PageOverPageTest`.

## 3.8.15 — Letras sincronizadas: precisión y lectura a mano (21-dic)
Rubén, 21-dic: «renueva… un sistema de letras sincronizadas de calidad profesional, tomando como referencia…
Apple Music, pero conservando la identidad visual de Kalena». Sin cambios de aspecto. Lo que se encontró y se hizo:
- **Un solo reloj.** La línea de la letra completa y de la vista previa de Material salía de `currentPositionNow()`
  (salta hasta ~0,2 s cada 3 s, lo que da el controlador) y las palabras de `voicePosition` (el `VoiceClock`
  suavizado): la línea podía encenderse antes que su primera palabra o apagarse y encenderse. Ahora las dos usan
  `voicePosition(frameMs)` con el tiempo del fotograma. Galaxy ya iba con un solo reloj.
- **Saltos al momento.** `VoiceClock` se queda quieto ante un retroceso de menos de 1,5 s (es el reproductor
  rezagado, Jorge 11-dic); eso hacía que tocar el verso anterior, o un salto corto atrás, no se viera hasta 1,5 s
  después. `VoiceClock.jump()` (el siguiente fotograma toma la posición tal cual) se llama en `PlayerConnection.seekTo`
  y en `onPositionDiscontinuity` (salvo `INTERNAL`): notificación, reloj, otro dispositivo, cambio de canción.
- **Leer a mano (Material).** `browsing` ya quitaba el desenfoque al arrastrar; ahora además el seguimiento no mueve la
  lista mientras se arrastra ni 3 s después; al acabar, un efecto la lleva a la línea que suena con el muelle lento
  (`spatialSlow`), una vez. Tocar un verso salta ahí y pone `browsing = false` (en Galaxy también). Al cambiar de
  canción se reinicia.
- **Letras desordenadas.** `Lyrics.inTimeOrder()` (dentro de `cleaned()`): orden estable por tiempo; una línea sin
  tiempo va con la de antes. `activeLineIndex` recorre hasta la primera que empieza después, así que un verso fuera
  de sitio paraba la letra. Las marcas por palabra no se inventan: con datos solo por línea se sigue rellenando por línea.
- **Revisión independiente (21-dic), arreglada:** `jump()` abre una ventana de 1 s (no un solo fotograma): la posición
  nueva puede llegar unos fotogramas tarde (otro dispositivo); dentro de ella se sigue un retroceso de 400 ms o más, y
  los reajustes del reproductor (menos) siguen sin verse hacia atrás; el oyente solo atiende `DISCONTINUITY_REASON_SEEK`.
  `inTimeOrder` pone la línea sin tiempo con la de antes tal como está escrita (no con la más tardía). La vuelta tras
  leer a mano la hace el mismo bucle que sigue la canción (un solo dueño del desplazamiento), respeta «Desplazamiento
  suave» y reducir movimiento, y antes de la primera línea vuelve arriba.
- Pruebas: `VoiceClockTest.aSeekALittleBackIsShownAtOnce`, `LyricsTest.linesOutOfOrderAreSungInOrder`,
  `LyricsMotionShots.readingByHandIsNotFought` (falla con el código anterior); `emptyLinesAndPauses` hace avanzar la
  canción fotograma a fotograma (con el reloj único, una posición quieta «sonando» no es real).

## 3.8.10 — Gestos (21-dic)
Rubén, 21-dic: «le faltan gestos a Kalena que tienen muchas apps de música conocidas»; eligió estos cuatro.
Las funciones van a Material y a Galaxy (norma de Jorge del 18-nov), cada una con su aspecto.
- **Mantener pulsado un álbum, playlist o artista → su menú.** `components/CollectionActions.kt`: `CollectionRef`,
  `CollectionActionsSheet` (en la hoja de cada estilo, como el menú de una canción; en Galaxy con su cabecera):
  Reproducir, Aleatorio, Reproducir a continuación, Añadir a la cola, Descargar (no en artistas) e Ir al artista
  (álbumes); las canciones se piden al elegir (`albumSongs`/`playlistSongs`/`artistSongs`, en `appScope`).
  `MainScaffold` da `LocalCollectionMenu` y dibuja `CollectionMenuSheet` dentro de sus locales. Lo usan
  `AlbumCard`, `ArtistCard` y `PlaylistCard` (Galaxy: Inicio, artista, álbum, Buscar) y `MaterialAlbumCard`
  (`collection`) y la fila de artistas de Material (Inicio, «Más de…», álbumes del artista, playlists de Inicio).
  La Biblioteca de Material sigue fijando arriba con el mantener pulsado (lo suyo).
- **Mantener ⏭/⏮ → avanzar/retroceder.** `components/HoldToScrub.kt`: `holdToRepeat` (pasado el tiempo de
  pulsación larga, una vibración y un aviso cada 250 ms hasta soltar; ese toque ya no cuenta como pulsación) y
  `holdToScrub` (1,5 s cada 250 ms, 3 s pasados 2 s; no pasa del final menos 1 s ni de 0). En `MaterialTransport`
  (no en la radio: `scrub = !radio`) y en `PlayerControls` (Galaxy y Kalena).
- **Bajar el reproductor desde la portada (Material).** `dragClose` usa `awaitFirstDown(requireUnconsumed =
  false)`: el toque de la portada (o de un botón) ya no lo impide; lo que decide es el movimiento (de lado o una
  lista que se desplaza siguen siendo suyos). En Galaxy ya funcionaba. Prueba: `AppAuditShots` y
  `AppAuditTabletShots.dragDownFromTheCoverCloses`.
- **Tocar la portada en la letra completa la cierra (Material).** La portada de 44 y el título de arriba de
  `MaterialLyricsFull` cierran la letra, como ya hacía Galaxy (`MiniHeader.onCover`).
- Pruebas: `GestureTest` (mantener: avisos y sin pulsación; un toque sigue siendo un toque; con el dedo temblando
  sigue avanzando; un arrastre no es mantener; el menú en Material y en Galaxy), `dragDownFromTheCoverCloses` y
  `AppAuditTabletShots.dragOnTheSidePaneKeepsThePlayer` (desplazar la cola a pantalla completa no cierra el reproductor).
- Revisión independiente, arreglado: las acciones del menú hablan con el reproductor en el hilo principal
  (`appScope` va en segundo plano: se cerraba la app); «Descargar» guarda el álbum o la playlist entera
  (`downloadCollection`, como sus páginas); «No tiene canciones» si está vacía; el arrastre para cerrar solo acepta
  un toque ya tomado si empieza en la portada (no en la letra, la cola, los botones ni la onda), con el «touch slop»
  y comparando lo bajado con lo desplazado de lado, y nada con la letra completa abierta; mantener cuenta el tiempo
  del propio toque (un dedo quieto manda movimientos cada 8-16 ms) y se cancela si el dedo se mueve antes;
  no avanza si la duración no se sabe, ni en la radio ni en el Coche (`scrub`); la Búsqueda de Material también tiene
  el menú al mantener pulsado (`Tile`).

## 3.8.6 — La vista previa de la letra, una frase cada vez (21-dic)
Rubén, 18-dic, vídeo de la tablet con «Treat People With Kindness»: «lo de que vayan las frases a la vez se ve feo y
raro de cojones». Eligió, viendo el vídeo de la prueba con el código real, la opción 1:
- `MaterialLyricsCard`: `first` es siempre `index` (ya no `Lyrics.heldLines`): la tarjeta muestra solo la frase que
  acaba de empezar, rellenándose, y la siguiente apagada debajo; la que sigue sonando de antes sube y se va como en
  cualquier cambio de frase. Nada cambia en la letra completa (`MaterialLyricsFull`), que sigue con las dos a la
  vez, ni en la barra de Galaxy.
- `LyricsMotionShots.heldPastAnEndedLineCard`: `KALENA_CARD_STEP` (ms) para grabarla como vídeo.
- El código de dos frases en la tarjeta (`twoLift`, papel 3) se queda pero ya no se usa. Revisión independiente:
  dos frases que empiezan a la vez (dúos) ya no hacen el fundido de un salto: la tarjeta sube a la nueva.

## 3.8.5 — Repaso de Material, parte 1: reproductor de tablet e Inicio (17-dic)
Repaso pedido por Rubén («yo no lo veo por terminado»); propuestas 1, 2 y 3 aprobadas con un «Si». Incluye la 3.8.1 (abajo).
- **«Letra / Cola» a pantalla completa (tablet):** `MaterialSidePane` cambia las dos píldoras de texto por dos
  `ToggleButton` de Material 3 Expressive unidos (`ButtonGroupDefaults.connectedLeading/TrailingButtonShapes`,
  separación `ConnectedSpaceBetween`), 280 dp en total, con los iconos `lyrics` y `queue_music`; siguen con
  `Role.Tab` para la accesibilidad.
- **Avisos vacíos:** `MaterialPaneEmpty(symbol, title, help)` (en `MaterialLyricsCard.kt`): icono en galleta
  `CookieShape` 72 dp con `popIn`, título `titleMedium` y ayuda `bodyMedium`. Lo usan el panel de letra sin letra
  («No hay letra ni en tu servidor ni en internet.»; mientras carga sigue sin nada) y la cola sin más canciones
  (móvil y tablet). Captura: `PaneEmptyShots`.
- **«Mezclas del día» en tablet:** `cardW` sale de `across` = 3 si cada tarjeta tiene al menos 380 dp (deja
  ~150 dp al nombre junto al mosaico de 180), si no 2: horizontal 1280 dp con el panel cerrado → 3 de 410 dp; con el
  panel abierto (896 dp) o en vertical (800 dp) → 2. Se decide con el ancho al que llegará la ventana
  (`LocalWidthToCome`, que da `MainScaffold`: el panel por lo que le queda a `morph.progress` hasta su
  `targetValue`), así la fila no salta de tres a dos a mitad de la animación del panel. `HomeShots` usa ahora las
  mezclas que hace la app (del día, favoritas, dos décadas).
- **Parte 2 (Biblioteca y Buscar), con el «lo que veas mejor» de Rubén:**
  - `MessageState` (`components/States.kt`, lo usan `ErrorState` y `EmptyState`): en Material, galleta de 72 dp
    con `popIn` y el icono, título, texto y «Reintentar» con `MaterialDialogButton` (relleno). Galaxy y Kalena igual
    que antes; las pantallas del Coche pasan `plain = true` y no cambian en ningún estilo.
  - `MaterialSearchScreen`: en tablet el contenido va en una columna centrada de 752 dp (la barra de 720 + 16 a
    cada lado), como Ajustes: `BoxWithConstraints` da `side`, que es margen del título y la barra y
    `contentPadding` de las listas (siguen desplazándose de borde a borde); «Explorar» con 16 dp como lo demás;
    «Sin resultados» pasa a `EmptyState` con `SearchOff`.
  - `MaterialLibraryScreen`: en el móvil «Visualización» (`grid_view`) va siempre en la cabecera (también con la
    búsqueda de Biblioteca abierta, así nunca cambia de fila); en la fila de filtros solo en tablet. El título
    «Biblioteca» con `maxLines = 1` y `TextAutoSize` (mínimo 20 sp): con cuatro botones en un móvil estrecho o letra
    grande se encoge, no se parte.
  - `MessageState`: `popIn(turn = false)` (sin giro al volver a salir) y `onGlass` (texto blanco) para los avisos
    de `LyricsView` sobre la carátula difuminada.
  - Revisión independiente (parte 2): esos cuatro puntos salen de ella.
  - `RecentChip` (Rubén: «las búsquedas con la imagen del artista, álbum o canción en una píldora de Material»):
    píldora tonal de 40 dp (`CircleShape`, `surfaceContainerHigh`, sin borde), imagen de 32 dp redonda para
    artistas y con esquinas de 10 dp para álbumes y canciones. `SearchShots` guarda los recientes con imagen.
- **Parte 3: piezas oficiales de Material 3 Expressive** (Rubén: «lo que pueda llevar Material le pones el
  Material nuevo con sus animaciones»). Solo con `Sonora.visual.material`:
  - `MaterialSwitch` = `Switch` oficial (`onCheckedChange = null`, el `interactionSource` de la fila, así el
    círculo crece al pulsar la fila); `MaterialSlider` = `Slider` oficial (barra gruesa, asa que se estrecha
    al sujetarla, puntos de cada paso; `steps` significa lo mismo que antes); `MaterialRadioDot` = `RadioButton`.
  - `PressableMaterial`: `Button`, `TextButton`, `OutlinedButton`, `FilledTonalButton` e `IconButton` usan en
    Material la variante con `shapes` (se vuelven más cuadrados al pulsar) cuando no llevan forma propia.
    `StyleTextButton` (M3E solo en Material, el de siempre en Galaxy y Kalena) en los diálogos de
    colaboraciones, Fotos de Apple y quitar imágenes de Apple. Galaxy no cambia.
  - Botones hechos a mano pasados a los oficiales con `shapes`: el de texto de `MaterialOverlays` (y su
    variante `compact` de 32 dp para «Borrar todo», «Ver todo», «Mostrar todos»), los iconos de la barra de
    las páginas (`BarIcon`), el ⋮ de las tarjetas de Biblioteca, cerrar la letra, borrar en las búsquedas,
    identificar en Buscar (`FilledTonalIconButton`), las acciones redondas de Canción (`FilledIconButton` 56),
    «Cerrar sesión» y «Listo».
  - Material quita el «ripple» de Material en toda la app: los botones oficiales llevan además la pulsación de
    Kalena (`KalenaPressScope.pressOf`), para que uno sin fondo también se note.
  - Revisión independiente (parte 3): la falta de reacción al pulsar y el cambio de aspecto en Galaxy por las
    importaciones salieron de ella y están arreglados. `MotionDemoShots`: fotogramas de las piezas moviéndose.
  - `MaterialLyricsPane`: el aviso sin letra se mantiene (`keptEmpty`) mientras se busca la letra de la siguiente
    canción; antes se iba y volvía en cada cambio (la auditoría `PlayerAuditTabletShots.swipedAllTheWayToTheNext` lo vio
    parpadear en la comprobación completa 50164931035).
- **Parte 4: repaso del resto** (Rubén: «repasa y luego la auditoría y al final publicas»). Páginas de álbum,
  artista y playlist, Radio, Estadísticas, Identificar y Ajustes ya estaban en Material 3 Expressive. Cambios:
  - `VerticalBand` (ecualizador) = `VerticalSlider` oficial con `SliderDefaults.CenteredTrack` (relleno desde el
    centro, asa que se estrecha al sujetarla), sin invertir. Captura: `EqualizerShots`.
  - `OfflineEmpty` con `CookieShape` y `popIn(turn = false)`, como los demás avisos.
  - `HeroRound` (Radio) en Material = `FilledIconButton` con `shapes`; Galaxy igual que antes. El botón de
    estadísticas de Perfil = `FilledTonalIconButton` con `shapes`.
  - `MaterialSettingsPage`: en tablet la barra (flecha y título) va dentro de la columna de 720 centrada, como
    Perfil (auditoría del 13-nov).
  - Revisión independiente (parte 4): etiquetas de la prueba del ecualizador en Hz; las bandas apagadas o con un
    preajuste conservan sus colores (`colors` con los de desactivado iguales a los normales); el aviso sin letra
    solo se mantiene 400 ms al cambiar de canción (si la búsqueda tarda, queda en blanco y no dice «no tiene
    letra» de una que quizá la tiene); `SettingsTopBar` también va sobre la columna de 720 en la tablet.
- Revisión independiente: el salto a mitad de animación y el umbral de 300 dp (nombre de ~74 dp) arreglados así;
  el aviso sin letra va en blanco como la letra (el cristal oscuro del panel), no en colores del tema; la ayuda de
  la cola ya no habla de deslizar (el gesto se puede cambiar en Ajustes).

## 3.8.1 — Otra vez la copia pequeña del artista con el gesto de atrás (17-dic)
Vídeo de Rubén del 17-dic, 20:26 (móvil, Ana Mena desde «Artista del día» de Inicio): con el gesto de atrás
sujeto, una copia pequeña de la foto de la tarjeta, a su tamaño, se quedaba arriba de la página (también al
soltarlo), como en la 3.6.96. Es lo que hace `CardTransform.hero()` cuando no encuentra la foto de la cabecera
(`heroSpot` por la página y el id de la tarjeta). Reproducido en prueba con el id de la cabecera escrito de otra
forma que el de la tarjeta. Arreglo: los ids se comparan con `sameItem` (sin guiones y sin distinguir
mayúsculas, como `Mappers.sameId`) en todas las comparaciones de `CardTransform`, y en una página de artista,
si aun así no se encuentra, se usa su foto más grande (`biggestSpot`, la cabecera) en vez de la copia arriba.
Prueba nueva: `CardCoverShots`/`CardCoverTabletShots.artistWithAnotherIdGestureHeld`. No se ha podido
confirmar con los datos de Rubén cuál de los dos casos le pasa a Ana Mena; los dos quedan cubiertos.

## 3.8.0 — Ventanas y hojas en Material 3 Expressive (17-dic)
Rubén, 17-dic: «feas y sosas… una renovación más bonita visualmente y más intuitivas»; «añadir a todas
esas ventanas las animaciones de botones… todas las que hemos cambiado»; «animaciones con sentido y
oficiales de Material 3». Lleva dentro la 3.7.5 (sin publicar). Solo aspecto de Material salvo lo marcado.
- **Piezas comunes** (`ui/material/MaterialDialogs.kt`): `MaterialDialogIcon` (símbolo en `CookieShape`,
  rojo con `danger`, entra con `popIn`), `MaterialDialogField` (TextField sin borde, 16 dp,
  surfaceContainerHighest), `MaterialDialogNote` (tarjeta con símbolo; `warning` en tertiaryContainer),
  `MaterialDialogButton` (Button con `ButtonDefaults.shapes()`, rojo con `danger`). Movimiento:
  `pressAmount` (0→1 con `Expressive.fastSpatial`, 0 con «Reducir movimiento»), `groupedShape` (esquinas
  20/6; pulsado, las de dentro suben a 20), `squeeze`, `PopSymbol`, `GrowIn`, `RollingText`, `riseIn(i)`
  (40 ms por bloque, tope 6) y `popIn(turn)`. `MaterialDialog` (`MaterialOverlays.kt`) usa el icono y el
  botón nuevos y da `LocalContentColor` al cuerpo; `MaterialSheet` también (el texto sin color salía negro).
- **Pantallas**: editores (`MaterialLyricsEditorBody`, `MaterialBlockField`, `MaterialSaveButton`,
  `CoverPicker`), temporizador (botones unidos que se ensanchan), «Ir a…», créditos, calidad de audio
  (`QualitySheet(shown=)` para pruebas), ecualizador sin datos, Fotos y logos de Apple
  (`MaterialApplePhotosBody`), Sincronizar letra (`MaterialSyncBody`, cifra que rueda), Sincronizar al toque
  (`TapSyncDialog(play=)`, barra y tarjeta que cambia de línea), Pegar/Escribir/Buscar letra
  (`MaterialLyricsTextBody`, `MaterialLyricsSearchBody`), colaboraciones, quitar imágenes de Apple
  (`RemoveApplePicturesDialog`), cambiar carátula (`ChangeCoverDialog`, enseña la imagen), emisoras
  (`MaterialEditStationBody`, `MaterialAddStationBody`), nombre visible, portadas animadas y reiniciar
  reproducciones (`MotionCoversDialog`, `PlaysResetDialog`), registros, direcciones (`MaterialEndpointsBody`),
  eliminar descargas, tipografía de las letras (`MaterialLyricsFontBody`), Visualización
  (`ToggleButton` oficiales y grupos conectados `ButtonGroupDefaults.connected*ButtonShapes`), «Dónde
  aparece», «Calidad de las canciones», «¿Salir sin guardar?» (`LeaveWithoutSaving`), «¿Guardar en
  Jellyfin?» (`MaterialChangesBody`), corregir línea, imagen muy grande, Tipografía
  (`MaterialFontChooser`), Elige un color (`SwatchDialog`) y Nueva playlist.
- **Botones de icono** (`IconButton48`): `IconButton(shapes = IconButtonDefaults.shapes())`; con
  `checked`, `IconToggleButton(shapes = toggleableShapes())`; el símbolo se funde al rellenarse y salta
  (0,7→1, muelle 0,35/600) al encender Me gusta.
- **Etiqueta de calidad** (`QualityBadge` del reproductor y `QualityTag`/`PillFrame` en Material):
  píldora secondaryContainer de 28 dp, sin borde, logos y texto en onSecondaryContainer, labelLarge 600
  (Google Sans Flex, sin «tnum»); pulsada se aprieta.
- **Color sin nada sonando** (`SonoraRoot`): `MATERIAL_IDLE_SEED` = 0xFF4A6B2A (verde musgo, elegido por
  Rubén entre tres) con «Según la portada»; la paleta de Material vuelve a ofrecer «Según la portada»,
  primera y marcada (antes salía «Kalena» marcada y no había vuelta atrás tras elegir otra).
- **Gemini fuera** (función, los dos estilos): `LyricsTranslator` solo usa Google Translate; quitados
  `GeminiKeyStore`, `GeminiKeyDialog`, la respuesta en streaming y sus pruebas; `AppContainer` borra al
  arrancar `datastore/gemini.preferences_pb` y la clave `kalena_gemini_key` del Keystore.
- **Arreglo (los dos estilos)**: con Material 1.5.0, `SwipeToDismissBoxState.confirmValueChange` se
  llama en cada fotograma mientras la fila vuelve: deslizar «A la cola» añadía la canción ~14 veces y
  quitar de la cola quitaba ~13. `SongSwipe`, `QueueRow` (Material) y `QueuePanel` (Galaxy) actúan una
  vez por gesto y se rearman al volver la fila a su sitio. `SongSwipeOnceTest`.
- **Pruebas nuevas de capturas**: `LyricsToolsShots`, `SmallWindowsShots`, `LastWindowsShots`,
  `LeftoverWindowsShots`, `BadgeCompareShots`, `WindowsMotionShots` (fotograma a fotograma),
  `ColourScreensShots` (verdes). Las ventanas `AlertDialog` con un campo de texto no dejan a Robolectric
  quedarse quieto (bucle de colocación del campo con foco en la ventana del diálogo): su interior se
  fotografía fuera de la ventana.

## 3.7.5 — Letra completa de Material como Apple Music (17-dic)
- Rubén, 17-dic: «que se vea lo que no se está cantando como blurred» y, con sus vídeos de Apple Music (Android y
  iPhone, «Así»), «algo así quiero para Material». Solo la letra completa de Material (`LyricsLines`):
  - **Sube 0,5 s antes** (`SCROLL_LEAD_MS`): la línea a seguir se calcula en `pos + 500` (con las que aún suenan);
    las líneas se encienden a su hora.
  - **Cascada** (`LyricsCascade`): la lista va en `Expressive.spatial()` (`animateScrollBy`) y cada línea por
    debajo de la nueva la sigue 40 ms más tarde por línea (hasta 6), dibujada por detrás lo que se retrasa
    (`translationY`, nunca por delante). Medido en el iPhone a 60 fps: las de abajo llegan ~0,2 s después.
  - **Difuminado** por distancia a la que se canta (`BlurEffect` en el `graphicsLayer`, Android 12+): 3 / 4,75 /
    6 / 7 dp para 1 / 2 / 3 / más líneas; medido en el vídeo del iPhone como parte de la altura de la letra
    (6,4 % la siguiente, 10,5 % dos más allá). Se quita al moverla con el dedo y vuelve 3 s después de soltar.
    (El 3-nov Rubén pidió sin difuminar; ahora lo pide él.)
- Revisión independiente (17-dic), arreglada: cascada solo bajando y con sitio (`canScrollForward`; arriba del
  todo o hacia atrás las líneas se cruzaban), distancias por `rank` (las líneas vacías no cuentan), `clear()` al
  saltar con `scrollToItem` y `remember(lyrics)`, y con el dedo lo que falta se va en 150 ms (`settle`).
- **Color de la canción** (Rubén, 17-dic: «¿por qué Material siempre está en color cian?» → «colores de la
  canción que suena»): con la paleta «Según la portada», el tema de la app (`SonoraRoot`, `appScheme`) es el
  `playingScheme` (sin nada sonando, el fijo de Kalena); con otra paleta elegida, la paleta. Antes las pantallas
  sin portada iban siempre con el fijo (3.6.90). `ColourScreensShots` (portadas reales fuera del repositorio).
- Sin comprobar: fluidez del difuminado en un móvil de verdad (muchas líneas con `RenderEffect`), y el coste de
  repintar toda la app en el cambio de color de cada canción (12 pasos).

## 3.7.1 — Frase que sigue sonando tras otra ya acabada (17-dic)
- Rubén (vídeo de «Treat People With Kindness» con la 3.7.0): «Maybe we can find a place to feel good» se quedaba a
  medio rellenar. El coro la canta debajo de «All together, now» y «One more time»; `Lyrics.heldFrom` dejaba de
  buscar en la primera línea ya acabada («All together, now») y la de «Maybe…» se daba por cantada. Nuevo
  `Lyrics.heldLines` (las anteriores que aún suenan, hasta 2 atrás, sin parar en una acabada): letra completa de
  Material (`heldNow`), tarjeta (la más cercana que aún suena) y letra de Galaxy (`isActive` no enciende la de
  en medio ya acabada). Pruebas: `LyricsTest.heldLinesSkipALineThatAlreadyEnded`,
  `LyricsMotionShots.heldPastAnEndedLine*`.
- Comparado con Apple Music (vídeos de Rubén alineados por el sonido): con esta canción Kalena empieza las frases
  a la vez que Apple (0–0,2 s); el retraso de «La Falda» era de su letra.

## 3.7.0 — Material 3 Expressive (16-dic)
Rubén, 16-dic: «quiero los elementos Material nuevos y que sustituyan a los antiguos» y «cambia todo menos eso
[la píldora de abajo] e impleméntalo bien». Solo estilo Material; Galaxy y Kalena no cambian.
- `material3` 1.5.0 fijada en `libs.versions.toml` (el BOM 2026.09 traía la 1.4.0, sin estas piezas); opt-in
  `ExperimentalMaterial3ExpressiveApi`. Cambio de la API: `FilterChip` en `PressableMaterial` con argumentos con nombre.
- `ui/components/ExpressiveProgress.kt`: `Spinner` (Material: `LoadingIndicator`; si no, `CircularProgressIndicator`),
  `LineProgress` (Material: `LinearWavyProgressIndicator`), `RingProgress` (`CircularWavyProgressIndicator`) y
  `RefreshIndicator` (`PullToRefreshDefaults.LoadingIndicator`) en `PullToRefresh`. Todas las ruedecitas de la app
  usan `Spinner` salvo el reproductor de Galaxy/Kalena (`PlayerControls`) y el Recap (diseño propio). Las barras
  onduladas no llevan `height`/`clip` en Material (la onda necesita su alto).
- `ActionGroup` + `GroupButton` (`MaterialKit.kt`): grupo de botones propio con el comportamiento de `ButtonGroup`
  (el pulsado crece un 15 % con `motionScheme.fastSpatialSpec`) pero crece hacia el hueco libre de la fila y nunca
  aprieta a los demás por debajo de su ancho intrínseco: el `ButtonGroup` de Google cortaba «Aleatorio» en «Alea»
  (capturas `expresivo_pulsar_*`). El muelle de vuelta no baja de 0 (si no, el texto encogía). En álbum, playlist
  (dos variantes) y artista; `MaterialButton`, `RoundButton` y `PlayBig` aceptan `interactionSource`.
- Fila de abajo del reproductor (aleatorio, Connect, cola, repetir; en la radio temporizador y Connect): `ConnectedRow`
  + `ExtraButton(segment = …)` → `ConnectedExtra` (Rubén eligió la opción A, «unidos», frente a la barra flotante, y
  los colores de Google, 16-dic): botones de 48 dp, 2 dp entre ellos, como mucho 360 de ancho y centrados; esquinas
  de fuera 24, de dentro 8 (4 al pulsar, 24 encendido, con `motionScheme.fastSpatialSpec`); apagado
  `surfaceContainer`/`onSurfaceVariant`, encendido `primary`/`onPrimary` (los de `ToggleButtonDefaults`). Los iconos
  conservan sus movimientos. `ExtraButton` sin `segment` (redondo, encendido en cuadrado redondeado de 14) queda para
  otros usos. Capturas: `PlayerExtrasShots` / `PlayerExtrasTabletShots`.
- `MaterialMenu`: las entradas en grupos (`menuGroups`: escuchar / guardar / ir a / editar, por icono; «Quitar
  descarga» con guardar; un menú con opción marcada, un solo grupo), cada grupo con `MenuDefaults.groupShape`,
  separados `MenuDefaults.GroupSpacing`, cada entrada `MenuDefaults.itemShape`; la marcada en
  `tertiaryContainer` con `selectedShape` e icono relleno. Mismo orden, misma animación de abrir y cerrar (sin
  parpadeos: `AppAuditShots.playerMenuOpensAndCloses` y `menuEntryCloses`), desplazable si no cabe.
  `KalenaMenu` en Material usa `MenuDefaults.standaloneGroupShape`.
- `MotionScheme.expressive()` en el tema de Material (estándar con «Reducir movimiento») para las piezas de Google.
- Todo el movimiento de Material con los muelles de Material 3 Expressive (Rubén, 16-dic: «quiero toda la experiencia
  Material nueva, hasta las animaciones de todo»). `ui/theme/Expressive.kt`: los seis muelles de
  `MotionScheme.expressive()` (leídos de material3 1.5.0): `fastSpatial` (0,6 / 800), `spatial` (0,8 / 380),
  `slowSpatial` (0,8 / 200) para lo que se mueve, crece o cambia de forma; `fastEffects` (1 / 3800), `effects`
  (1 / 1600), `slowEffects` (1 / 800) para color y opacidad. Sustituye a la prueba `MotionTrial` (borrada con
  `MotionTrialShots`). `MaterialSprings` y `MaterialMotion` (los muelles de Cider) ahora devuelven estos.
  - Reproductor que se abre y se cierra (`PlayerMorph.specFor`, solo `material`), menús ⋮ (`MaterialMenu`), hojas,
    diálogos, barra de abajo y su plegado (`CiderBar`), pestañas (`MaterialTabs`), mini de la tablet, chips,
    interruptores, radios, esquinas y escalas al pulsar (detalle, biblioteca, radio, Inicio), colores de página y de
    portada (`ArtworkColors` en Material, `MaterialVivid`, `ArtistColours`), cola (`placementSpec`), letra (escala de
    la línea, traducción), Buscar, Actualizaciones, Identificar y la lista de dispositivos (en Material).
  - Páginas (`MainScaffold`): al abrir una página la nueva entra deslizando con `spatial` y la de debajo se aparta con
    `spatial`; al cambiar de pestaña la nueva crece desde el 94 % con `spatial`. Los fundidos conservan sus tiempos
    (la vieja se va en 90 ms y la nueva entra después) para que dos páginas no se lean una encima de otra.
  - Sin cambiar a propósito: volver atrás y la tarjeta que se abre en álbum (siguen al dedo con el gesto de atrás: un
    muelle haría el 90 % del camino con el primer cuarto del gesto, medido en `CardBackShots`); el título del
    reproductor al cambiar de canción (eje compartido: nunca dos títulos a la vez); el progreso de la canción y de las
    descargas, el karaoke y lo que late o gira en bucle (son tiempo, no movimiento). Galaxy y Kalena, igual que antes.
  - Después (Rubén, 17-dic, «ponlo como el nuevo Material original lo que se pueda poner»): volver atrás con la
    flecha o el botón (`popEnterTransition`/`popExitTransition`, no el gesto, que usa `predictivePop*`) con
    `spatial` en lo que se mueve; el título del reproductor al cambiar de canción desliza con `spatial` (los
    fundidos siguen en `p`). El gesto de atrás lo termina la librería de navegación (2.10.2) a ritmo fijo al
    soltar, como Google; no se toca.
  - Letra de Material (Rubén, 17-dic): en las pausas instrumentales, los «•••» que se llenan (`MaterialPauseDots`,
    los `InterludeDots` de Galaxy con los colores de la letra) en la letra completa, encima de la línea que viene,
    y en la tarjeta del reproductor (solo Material, `look == null`), encima de la que viene en gris. Y dos frases
    cantadas a la vez (Apple Music, «Treat People With Kindness»): con `Lyrics.heldFrom` (como la letra de
    Galaxy) se encienden y rellenan todas las que se cantan; la letra completa sigue a la primera que aún suena;
    la tarjeta (solo Material: la barra de Galaxy no cambia) pone las dos más nuevas una encima de otra a su
    tamaño (rol 3 en los bloques, que no cuenta para el desplazamiento) y sube lo justo para ver la primera fila de
    la nueva (`twoLift`, muelle `spatial`; al acabar la primera, el paso resta lo ya subido, `liftNow`). Entrar en
    una pausa y salir de ella con los «•••» desliza por la fila de los puntos (`dotsRowPx`), sin la línea dos veces.
    Gesto de atrás de Android en el reproductor de Material (`PredictiveBackHandler`, `BACK_PEEK` 0,22; si el
    reproductor deja la pantalla a mitad de gesto no se vuelve a abrir). Revisión independiente del 17-dic: 3
    fallos de la tarjeta, los puntos casi invisibles con tema claro en la letra completa (ahora blancos), Galaxy y
    «Reducir movimiento», arreglados. Pruebas `LyricsMotionShots.pauseDots*` (con auditoría fotograma a fotograma
    al entrar y salir de la pausa), `twoLines*`, `realLyrics*` (letra real, fuera del repositorio) y
    `AppAuditShots.playerPredictiveBack` (móvil y tablet).
  - `AppAuditShots.menuEntryCloses` pulsa «Añadir a una playlist» (con «Añadir a la cola» Robolectric enlazaba el
    servicio de reproducción sin componente y fallaba, también antes de este cambio).
  - Comprobado: `AppAuditShots` (10), `AppAuditTabletShots` (11), `PlayerAuditShots` y `PlayerAuditTabletShots`
    (3 + 3), sin parpadeos ni saltos.
- Retoques (Rubén eligió verlos, 16-dic): fila de abajo del reproductor como mucho del ancho de la de
  anterior/reproducir/siguiente más 16 (264 dp) y 40 de alto, esquinas de fuera 20; la carga a pantalla completa
  (`LoadingState`) con `ScreenSpinner` (`ContainedLoadingIndicator`, 56 dp); menús con 6 dp entre bloques y sombra
  de 10 / 4 dp al 30 %.
- Títulos de Ajustes (todas sus páginas) y Actualizaciones: `MediumFlexibleTopAppBar` con
  `exitUntilCollapsedScrollBehavior` (`MaterialPageBar(behavior = …)`, `SettingsTopBar(behavior = …)`), el título grande
  bajo la flecha que encoge a la barra al subir la página. Capturas `FlexibleBarShots`.
- Buscar: la barra usa `SearchBarDefaults.InputFieldHeight`, `inputFieldShape` y `colors().containerColor` de Google.
- Ya eran del Material nuevo y no cambian: la barra de la canción (onda de Material 3 con el tirador de línea),
  el deslizador de Ajustes (`MaterialSlider`, pista de 16 y tirador de 4 × 40), interruptores, hojas y pestañas.
- Sin cambiar a propósito: la píldora de abajo (Rubén), los filtros (chips, como Google), el «+» de nueva playlist
  (una sola acción) y el corazón de favorito. Lo que queda con piezas antiguas es de Galaxy/Kalena (pestañas de su
  Biblioteca y Sin conexión, su reproductor) o el Recap (diseño propio).
- «Calidad de audio» fuera del ⋮ del reproductor (Rubén, 16-dic: «quita lo de Calidad de audio del menú ese»), en
  Material (`MaterialPlayer`) y en Galaxy/Kalena (`FullPlayer`, norma de Jorge del 18-nov). Se abre con la etiqueta
  de calidad (Material: bajo la barra, si «Información técnica» está encendida; Galaxy: cabecera e info de la canción).
- `MaterialMenu(look = …)` (revisión independiente del 16-dic: agrupar por icono troceaba los menús de orden y los de
  álbum/playlist en 5-6 bloques): `GROUPED` solo en los menús de canción (`MaterialSongMenu`, Inicio, reproductor),
  cuyas entradas ya vienen en ese orden; `CHOICE` en los de orden (un bloque, la elegida en píldora
  `tertiaryContainer`); `PLAIN` en el resto (un bloque). En menús de acciones, lo encendido (temporizador, «Quitar de
  Me gusta») sigue en `primary`, como antes. Sombra de 14 dp con un bloque, 6 dp con varios. `KalenaMenu` vuelve a
  16 dp de esquina. `ActionGroup`: anchos nunca negativos y `placeRelative`. Barras de Identificar y Mejorar letras
  sin el punto final en Galaxy/Kalena (`LineProgress(stopDot = false)`, como estaban). Inicio con el indicador nuevo
  al bajar para actualizar (`HomeScreen`, que Material también usa).
- Menús y Ajustes sin nada repetido y ordenados (Rubén, 16-dic: «que no haya opciones ni nada duplicado» y «ordena
  los menús y ajustes para que tengan sentido y las explicaciones… breve y clara»):
  - `menuOrder`: un mismo orden en todos los menús por bloques (escuchar → guardar → ir a → cambiar → temporizador);
    `GROUPED` también en los menús de álbum, playlist, artista, letra y pulsación larga de Biblioteca.
  - Fuera lo repetido: «Me gusta» del ⋮ del reproductor si el corazón está junto al título (`heartShown`);
    «Ir al artista» del ⋮ del álbum (lo abre el nombre bajo el título; Galaxy tampoco lo tenía); «Calidad de audio».
    «Dónde aparece» con icono `devices` (va con los de cambiar).
  - Ajustes: dos opciones se llamaban «Portadas animadas de Apple Music»; la de Biblioteca (la que las guarda) es
    ahora «Guardar portadas animadas en Jellyfin». «Servidor» dentro de «Servidor» → «Nombre del servidor».
    Explicaciones largas resumidas (lrc.red, Connect en el coche, barra compactada, registro del sonido, bit-perfect,
    portadas animadas, paleta, mejorar letras, revisar la biblioteca, la nota de la barra de abajo…). Mismo texto
    en `SettingsIndex` (el buscador).
- Prueba `ExpressivePiecesShots` (piezas, menú, orden, pulsar el grupo, grupos del menú).

## 3.6.96 — El gesto de atrás en artistas sin foto propia (16-dic)
Vídeos de Rubén del 16-dic, 01:21 (tablet, Ana Mena desde una tarjeta de Inicio) y 01:26 (móvil, Becky G desde
«Artistas recientes»): con el gesto de atrás sujeto, una copia pequeña de la foto de la tarjeta se quedaba arriba
de la página, encima de la grande. Causa: un artista sin foto propia en Jellyfin (la que se ve la busca Kalena
por el nombre) no tiene `ArtworkRef`, así que la cabecera de `MaterialArtistPage` no registraba ningún `artSpot`;
`CardTransform.hero()` no la encontraba con la página ya abierta y usaba el sitio de reserva (la tarjeta, a su
tamaño, arriba). Arreglo: las dos imágenes de la cabecera pasan `spotId = artistId`. Prueba nueva:
`CardCoverShots`/`CardCoverTabletShots.artistGestureHeld`, `artistGestureHeldAsInTheApp` y
`artistWithNoPhotoGestureHeld` (gesto sujeto y soltado; la cabecera se encuentra; una sola foto).

## 3.6.95 — Botones del color del logo y nombre del artista entero (15-dic)
- Rubén (15-dic): «los botones van del color del logo y ya»; «si el logo es demasiado oscuro busca un tono más
  claro». `ArtistTint.logoColour` (media de los píxeles dibujados del PNG del logo, alfa ≥ 153, caché de 64) en
  todos los artistas con logo; en tema oscuro, `lighterIfDark` (mismo matiz y croma, tono ≥ 62). Si el botón se
  funde con el fondo (contraste < 1,35), el color del nombre; sin logo, blancos (ver «Colores de abajo»). El `keyColor` de Apple ya no
  decide los botones (Adele: logo blanco, `keyColor` azul claro). Lo de Leo de 3.6.92 sigue (`waited`,
  `LocalArtistText`, regla 3:1 de `onSecondaryContainer`).
- Nombre del artista entero (Rubén, 15-dic, «Sabrina Carpe…», «King Gizzard …»): `BasicText` con
  `autoSize` (`TextAutoSize.StepBased`) hasta el 45 % del tamaño (mínimo 16 sp). Pruebas: `ColourShots.artist*`.

## 3.6.95 — Colores de abajo y de la página de artista (15-dic, noche)
- Rubén (vídeos de Lola Indigo en Kalena móvil y tablet y en Apple Music): «aquí cada uno va por libre en el tema de
  los colores» (fondo gris en el móvil y oliva en la tablet, mini y barra turquesa del color fijo, la canción que
  suena en malva). Eligió «todo del color de la página» y añadió: «el minireproductor va del color de la canción
  que suena» y «la barra de abajo también».
- `PlayingColours` (CoverScheme.kt): la barra y el mini (`CiderBottomArea`, `CiderRailMini`) con el esquema de la
  canción (`LocalSchemeBeforeBlack`); sin nada sonando, el fijo. El mini fantasma del reproductor y su caja
  (`miniColour`) también: ya no se usa `LocalScreensScheme`.
- `ArtistColours`: los demás colores de la página (bloques de canciones, menús) salen de su color
  (`CoverScheme.colorScheme(página)`, fundido con `lerpScheme`); la canción que suena, `primaryContainer` = el
  nombre al 36 % sobre la página. Sin logo, botones blancos en tema oscuro (Rubén: «del color del nombre si no
  hay logo, que es blanco»); en claro, el del nombre.
- `pageColourArt` (MaterialPages.kt): con una imagen de Apple arriba, el color sale del vídeo cuadrado de Apple
  (si no, de su foto de móvil) en móvil y tablet; con la foto de Jellyfin arriba (móvil sin vídeo, tablet sin
  imagen ancha), el de esa foto, como antes.
- Revisión independiente: la barra pasaba por gris al empezar a sonar algo (`rememberCoverColorScheme(idle =)`:
  sin nada sonando, el esquema de la canción es el de las pantallas y se funde); los bloques de la página
  saltaban al llegar el color de Apple (fundido de 350 ms); el texto resaltado comprueba también el contraste
  sobre la fila; esquema recordado. Prueba:
  `ColourShots.artistWithBottom`.

## 3.6.95 — Duetos: la segunda voz a la derecha (15-dic)
- Rubén (15-dic, vídeo de Apple Music de «Treat People With Kindness»; «¿cómo sabes cuáles son las voces?»):
  el TTML de lrc.red trae `ttm:agent` por línea (comprobado: «Señorita», USUG12406246, 36 líneas v1 y 9 v2;
  «Golden», solo v1). `LyricLine.voice` (1/2, `@Serializable` con valor por defecto); `parseTtml`: la 1.ª persona
  de `ttm:agent type="person"` es la principal (izquierda); las demás → 2 (derecha; Rubén: «el artista principal a la izquierda y los secundarios a la derecha»); el grupo (`v1000`) → 1.
- Se conserva en la copia de lrc.red del aparato (JSON). En Jellyfin no se escribe nada nuevo (revisión: una
  etiqueta propia en su LRC no estaba probada con Jellyfin y saldría en «Escribir la letra»); `Lyrics.withVoicesOf`
  copia las voces de esa copia a la de Jellyfin cuando las palabras son las mismas (`onDevice`, `lyricsFor`,
  `prefetch`; nunca en letras sin sincronizar). `ONLINE_FORMAT` 10: solo lo guardado de lrc.red se vuelve a pedir,
  una vez; `savedLevel` se conserva si solo cambian las voces (no se vuelve a guardar en Jellyfin).
- Los coros cuentan como líneas propias al copiar las voces (en Jellyfin van aparte, «(ooh…)» tras su línea; en
  lrc.red, dentro), con la voz de su línea. En Galaxy (y Kalena) solo cambian las líneas de las otras voces: cambio de aspecto que
  necesita el OK de Jorge.
- Dibujo: `LyricsLines` (Material) y `SyncedLine` (Galaxy) alinean a la derecha la línea, coros y traducción, y
  crecen desde su borde derecho. Pruebas: `DuetVoicesTest`, `LyricsMotionShots.duet*`.

## 3.6.92 — Revisión independiente de 3.6.86–3.6.91 (15-dic, Leo)
- `ArtistColours`: `primary` (relleno de botones) sigue siendo el color de Apple; el texto de la página
  (nombre en `MaterialDetail`, número y título de la que suena) usa `LocalArtistText`: el de Apple solo con
  contraste ≥ 4,5 con el fondo, si no `name`. `onSecondaryContainer`: el de Apple con ≥ 3 sobre la píldora,
  si no `name`. Primera visita sin nada de Apple en memoria: `waited` espera 700 ms antes del color de la
  foto (un solo fundido); con Apple o la foto ya leídos, desde el primer fotograma.
- `ArtistLook.forArtist`: con foto puesta a mano quita también `keyColor` (Omega).
- `MaterialPageTheme`: sin portada pasa por el mismo `MaterialTheme` que con ella (antes, al llegar la
  portada, `MaterialSongContent` se montaba de nuevo).
- `PaletteSetting`: tocar la paleta ya marcada no guarda nada (en Material, «Según la portada» guardada se
  enseña como Kalena; tocarla guardaba KALENA y el reloj, `WearStates.appAccent`, dejaba la portada).
- `PlayerStyle.IMMERSIVE`: descripción al día (ya no «la portada que suena en toda la app»).
- Sin hacer (menores, apuntados): las auditorías de animación siguen con la configuración de antes de 3.6.90
  (sin `playingSeed` ni `LocalCoverFollows`), así que las transiciones de color nuevas se miraron solo a
  mano; `heldWordFill` solo exige que el borde no retroceda; `SonoraRoot` se recompone en el fundido de
  color de cada canción (`playingScheme`).

## 3.6.91 — Letra completa de Material: líneas vacías y pausas (15-dic)
- Rubén (15-dic: «arreglar bugs de las lyrics»). `MaterialLyricsCard.LyricsLines`: la línea seguida es la de
  `previewLineIndex` (no una adelantada sobre la anterior), nunca una vacía (la última con palabras); en una
  pausa (`Lyrics.gapAt`) la siguiente en gris (`waiting`), sin karaoke ni coros. Las vacías no ocupan sitio.
  Como la tarjeta desde 3.6.71/3.6.73. Prueba `LyricsMotionShots.emptyLinesAndPauses` (antes: 0 píxeles
  encendidos en una línea vacía).
- Medido y descartado: el relleno del karaoke en palabras que crecen (Galaxy) no se desvía de la voz
  (`heldWordFillNeverJumpsBack`, Material y Galaxy, igual antes y después); se queda la prueba.

## 3.6.90 — Colores de Material con sentido (15-dic)
- Rubén (15-dic: «los colores me resultan muy aleatorios y sin sentido… que tuviese relación con imágenes o
  con los logos»; eligió «color fijo» para lo que no tiene imagen). Medido con 16 portadas reales
  (`ColourMeasure`, `ColourShots` antes/después): la misma imagen salía de tres formas (tarjeta: `vibrant` de
  Palette; página: `tone`; app: semilla de Material `Score` + `SchemeVibrant`, que gira el tono para
  secundario/terciario: Parachutes amarillo → app rosa; Ed Sheeran azul → app naranja).
- Un color por imagen: `toneOf` (ArtworkColors.kt, `pickTone`) es la semilla de `CoverScheme.seedOf(context, …)`;
  `rememberCardTint` usa `tone` (Coche sigue con `vibrant`: `vivid = true`). El widget y el reloj siguen con
  `seedOf(bitmap)` y `vivid = false`, sin cambios.
- Sin colores inventados: esquema de imagen con `SchemeContent` (`picture = true`) y terciario = secundario;
  las paletas fijas siguen con `SchemeVibrant` (`CoverSchemeTest.pictureKeepsItsHue`).
- Pantallas sin imagen: `SonoraRoot` usa la paleta (con «Según la portada» guardado, Kalena; no se ofrece en
  Material) con fundido al cambiarla; el reproductor lee la canción por `LocalSchemeBeforeBlack` (dinámico) y
  `WithoutBlack`; el mini y la caja que crece desde él empiezan en el color de las pantallas
  (`LocalScreensScheme`). `LocalCoverFollows` siempre en Material; la página de canción en su portada.
- Artista con vídeo/foto ancha de Apple: `ArtistTint.ofApple` (`bgColor` para el fondo, a los tonos de `of`); botones con
  `keyColor` tal cual (Rubén, 15-dic, «igual que Apple», con sus vídeos: Troye Sivan naranja, DJO azul), icono del play
  oscuro o blanco según se lea; si el botón se funde con el fondo (contraste < 1,35), el color del nombre.
- Auditorías de animación 27/27 con la configuración de siempre. Con pantallas en un color y reproductor en otro
  (prueba aparte) marcaban el botón de play cruzando una celda y el fondo azul como portada; vistos fotograma a
  fotograma, sin parpadeo.

## 3.6.86 — Revisión completa de Material (15-dic)
- Rubén (15-dic, «revisión completa»): capturas de todo Material en móvil y tablet (oscuro, claro y Negro)
  y auditorías de animación (`AppAudit*`, `PlayerAudit*`, 27/27). Tres fallos:
  - `MarqueeText` (no sincronizado): el borde izquierdo ya no se difumina mientras el texto espera quieto
    al principio (`leftFade`, entra en 400 ms al empezar a moverse; claves texto, estilo y ancho, porque
    `basicMarquee` vuelve a esperar si cambia el ancho). Afecta a todos los estilos (arreglo, sin cambio de diseño).
  - Ajustes → Diseño: fuera «Con Material el tema siempre es oscuro» y «oscuro,» de `PlayerStyle.IMMERSIVE`.
  - `MaterialProfile.Row1`: explicación en 2 líneas (se cortaba en el móvil).

## 3.6.85 — Página de artista con el color de su foto (14-dic)
- Jorge (14-dic, capturas de Apple Music y vídeo de Emilia en la tablet): `ArtistColours` / `ArtistTint`
  (`ui/material/ArtistColours.kt`). Fondo = media del 12 % inferior de la foto (la de la cabecera,
  `heroJellyfinPicture`), su tono acotado a 12–30 (oscuro) o 85–94 (claro); nombre y botones = el
  color de la foto (semilla, o el del pie si es gris) a tono 88 (30 en claro), croma ≤ 40. Se pone
  sobre el esquema de la página (surface/background/surfaceDim/surfaceContainerLowest = fondo,
  primary = nombre, secondaryContainer = nombre al 18 % sobre el fondo), así que vale también con
  «Negro (AMOLED)» (Rubén: «Con su color igual»). Se guarda en memoria (120) y entra fundido 350 ms
  la primera vez.
- Tablet, artista sin foto ancha (el círculo): la franja ya no pinta `MaterialCoverStage` (el fondo es
  el de la página) y sube a la misma velocidad que la lista (`bandFollows`), sin crecer: a 0,55 el
  nombre y los botones se montaban encima de la foto. La animación de abrir/cerrar ya no se ve como
  un recuadro negro: es el fondo de la página, ahora de su color.
- Prueba `ArtistTintTest`; capturas `PageShots.artist` (móvil y tablet) con los colores.

## 3.6.80 — Letra a mano, Negro (AMOLED) en Material, esquinas del reproductor (14-dic)
- **Editar letra** (Jorge: pegar del portapapeles, escribir, buscar, sincronizar tocando, añadir
  líneas; «fila de botones arriba»): `ui/edit/LyricsEditTools.kt` (`LyricsToolRow`,
  `LyricsTextDialog`, `LyricsSearchDialog`, `TapSyncDialog`, `EditLine.insertAfter`). Lo que traen va al
  editor (`replaced`) y se guarda con «Guardar» (`saveEdited`, marcada como editada). Buscar:
  `OnlineLyrics.search/fetch` (lrc.red `search.json` + TTML por ISRC; LRCLIB `/api/search`), solo con
  las palabras de la búsqueda. Sincronizar: pone la canción desde 0 y guarda tiempos por línea
  (`LyricsSync.LINE`, fuente «A mano»). Prueba: `LyricsEditToolsTest`.
- **Negro (AMOLED) en Material** (Rubén: «el fondo que sea negro AMOLED»; elegido: solo el fondo,
  activado con el tema «Negro (AMOLED)», luego «que no se aplique en el reproductor»):
  `ColorScheme.amoled` (background/surface/surfaceDim/surfaceContainerLowest negros) en SonoraRoot y
  `MaterialPageTheme`; `MaterialAura` y `MaterialCoverStage` no pintan con negro; el reproductor va en
  `WithoutBlack {}` con el esquema de antes (`LocalSchemeBeforeBlack`). Capturas `*BlackShots`.
- **Esquinas del reproductor** (Jorge, captura de Apple Music: 21 px en 1050 px, 2 %; luego «solo en
  el reproductor»): `KalenaShapes.playerArt` y `playerCoverCornerPx` en FullPlayer (Galaxy y la
  carátula de Material del reproductor), RadioPlayer y MaterialPlayer (`CoverBox`, `RadioStage` y la
  carátula que viaja al abrir). El resto de portadas, sin cambios.

## 3.6.74 — Widget colgado (Jorge, 13-dic, vídeo)
- El widget se quedó en «Not Giving Up On Us» con ▶ mientras sonaban otras, también tras abrir la app.
  `WidgetUpdater.refreshLocked` hacía todo bajo un solo `Mutex`: lista de playlists de Jellyfin, color
  de la portada, portadas y `updateAll`, sin límite de tiempo, y solo guardaba la canción al final. Una
  espera que no acaba (o un fallo antes de guardar) dejaba el widget parado hasta cerrar Kalena.
  Ahora: la canción, el play/pausa y «A continuación» se guardan y dibujan primero; cada paso lento va
  en `slow {}` (10 s como mucho, un fallo solo se salta) y `updateAll` también con límite; los fallos
  se anotan en el registro del sonido («🧩 widget: …»). Una portada que no se guarda a tiempo se borra
  en vez de quedar la de la canción anterior. Tras la revisión: el dibujo rápido va fuera del `Mutex`
  (`quickDraw`), el lento es una tarea que el cambio siguiente cancela, y el `collect` de la app ya no
  dibuja (una `CancellationException` que no era cancelación de verdad, p. ej. al cerrarse la sesión de
  Glance, lo terminaba para siempre: candidata más probable). No reproducido: la causa exacta no se ve.

## 3.6.73 — Líneas «vacías» con un carácter invisible (Jorge, 11-dic, vídeo de «Oh Na Na» en la tablet)
- Con la 3.6.72 la tarjeta seguía 4 s en blanco tras «Darte mucha labia…» y nunca enseñaba la línea
  siguiente: las líneas vacías de esa letra no son `isBlank()` (llevan un carácter invisible, como el
  espacio de ancho cero, que Kotlin no cuenta como espacio). `Lyrics.hasWords` (alguna letra o número)
  sustituye a `isBlank`/`isNotBlank` donde se elige la línea: `previewLineIndex`, `gaps`, la tarjeta de
  Material, la de Galaxy y la letra entera (esas líneas no salen). Prueba: `KaraokeTest.invisibleLinesAreEmptyLines`.
  No comprobado con la letra real (no se puede bajar desde la sesión): es la única causa que explica la
  tarjeta en blanco con el código de la 3.6.71.

## 3.6.72 — Cola de la tablet como la del móvil (Jorge, 11-dic, eligió la opción 1)
- `MaterialSidePane`: la cola en su sitio ya no va en una losa negra al 32 % (sobre la que las filas,
  pintadas de `surfaceContainerLow` para la hoja del móvil, se veían como cajas oscuras), sino en el
  color de la hoja del móvil (`surfaceContainerLow`), esquinas de 28 y 20 de margen, y con su título
  «Cola» (`MaterialQueueSheet(inlineTitle)`) cuando no hay pestañas «Letra»/«Cola» encima. Captura:
  `QueueTabletShots`.

## 3.6.71 — Tarjeta de letra y líneas vacías (Jorge, 10-dic, vídeo de la tablet, Material)
- Medido en el vídeo: «Oh-na-na-na» sin línea siguiente durante segundos, y ~3,5 s de tarjeta vacía.
  Las letras con líneas vacías (fin de línea o pausa) hacían que `previewLineIndex` devolviera una
  línea vacía (tarjeta en blanco) y que «la siguiente» (`i + 1`) fuese vacía (nada debajo).
- `MaterialLyricsCard` (también la barra de Galaxy, que es la misma tarjeta): la línea «que suena» es
  la última con texto hasta `previewLineIndex`; la siguiente, la próxima con texto; en una pausa de
  verdad (`Lyrics.gapAt`, la misma regla que los «•••» de la letra entera), solo la que viene,
  atenuada (`CardLines.waiting`, clave `-1 - i`). El paso a la siguiente sigue deslizando aunque haya
  líneas vacías entre medias. La vista previa de `LyricsView` ya lo hacía así.
- Revisión independiente (11-dic), arreglado: al acabar la pausa, la línea que esperaba se enciende
  en su sitio (la nueva entra en 220 ms sobre la vieja, que se queda entera: antes se apagaba y volvía,
  tarjeta casi vacía); al empezar la pausa, la que viene sube como un desplazamiento; y si no cabe en
  dos líneas, va a 14 sp y hasta cuatro (antes, tarjeta en blanco toda la pausa).

- Reproducciones (Jorge, 11-dic): Jellyfin suma `PlayCount` y `LastPlayedDate` en
  `SessionManager.OnPlaybackStart` (`/Sessions/Playing`), no al parar. `JellyfinPlaybackSink` ya no
  manda ese aviso al empezar: la canción aparece como «sonando» con avisos de avance (que no suman),
  y el de «empezada» (la reproducción) se manda una vez, cuando se ha oído lo que pide
  `ListeningLog.counts` (90 %, nunca más que el tiempo real desde que empezó) o al acabar entera.
  El de «parada» sigue igual (marca «escuchada»). Pruebas en `JellyfinPlayCountTest`.

- Tics del karaoke (Jorge, 11-dic, vídeo a 120 fps: la «e» de «house» llena, a medias, vacía y
  llena en ~150 ms): `VoiceClock` ya absorbía los saltos de 3 s del controlador, pero volvía a la
  posición del reproductor (aunque fuese un poco por detrás) en una pausa, tras un parón de más de
  500 ms entre fotogramas o con un error de más de 350 ms. Ahora, si está detrás menos de
  `BACK_SNAP_MS` (1,5 s), la posición se queda quieta hasta que la canción la alcanza; solo un salto
  atrás de verdad (buscar, canción nueva) se sigue al momento. Prueba en `VoiceClockTest`.

## 3.6.70 — Vídeo de la tablet de Jorge (10-dic)
- «Blur Dissolve» sin bajón: medido en su vídeo, el brillo caía a la mitad (56 → 26) a mitad del
  cambio, porque las dos páginas se fundían a la vez sobre negro. Ahora solo se funde la de encima
  (NavHost pone encima la nueva al avanzar y la vieja al volver: `isPop` decide transición y
  `zIndex`): avanzar, la nueva `fadeIn` 300 ms sobre la vieja entera (`dissolveHold`); volver, la vieja
  `fadeOut` 300 ms sobre la nueva entera (`dissolveUnder`). El difuminado, 300 ms los dos sentidos.
- `hideUnderKeyboard()` (MainScaffold): con `WindowInsets.isImeVisible`, la barra y el mini se funden
  (90 ms; vuelven en 200) y no reciben toques. En todos los diseños de la barra.
- Biblioteca (Galaxy `LibraryScreen` y Material `MaterialLibrary`): título ⇄ campo de búsqueda con
  `FocusSwap`.
- Canciones convertidas (HLS) con 401 (registro de Rubén, 10-dic: `audio/alac` → se pide convertido →
  `ERROR_CODE_IO_BAD_HTTP_STATUS` → «Jellyfin no ha dejado reproducir»): Media3 resuelve las listas y
  trozos de HLS contra `dataSource.getUri()`, que en `OkHttpDataSource` es la dirección real del
  servidor (ya reescrita por `EndpointInterceptor`), no el host virtual; `AuthInterceptor` solo ponía
  la cabecera al virtual y `DynamicHlsController` es `[Authorize]` (el archivo original,
  `AudioController`, no, por eso eso sí sonaba). Ahora también a la dirección real activa (mismo
  esquema, host, puerto y ruta base; `EndpointManager.currentEndpoint()`). Prueba en
  `InterceptorFailoverTest`.
- Revisión independiente (10-dic), arreglado: la barra que subía era la de la tablet sin Material
  (márgenes con `safeDrawing`, que incluye el teclado): ahora `safeDrawing.exclude(ime)` y también
  `hideUnderKeyboard`; este, ya fundido, no coloca la barra (ningún toque en su caja, sin
  `pointerInput`); la de debajo se queda entera con `fadeOut(targetAlpha = 1f)` durante los 300 ms (antes un fundido de 1 ms
  a los 300: con toques rápidos asomaba el fondo) y la que entra debajo, `EnterTransition.None`.

## 3.6.65 — ALAC con FFmpeg (Jorge, 10-dic, «no suena», aviso de Rubén)
- Android no trae descodificador de ALAC (depende del fabricante). Antes: sin descodificador, Kalena
  pedía la canción convertida a AAC (con pérdida), o no sonaba.
- Ahora: el módulo FFmpeg de Media3 1.11.1 (Apache 2.0), copiado tal cual en
  `app/src/main/java/androidx/media3/decoder/ffmpeg/` (sin el renderer de vídeo), con
  `libffmpegJNI.so` en `app/src/main/jniLibs/` para las cuatro ABI. Lo construye una vez
  `.github/workflows/ffmpeg-libs.yml` (FFmpeg release/6.0, NDK del runner, API 26, páginas de 16 KB,
  decodificadores alac, ac3, eac3, truehd, mlp, dca) y lo sube a la rama. Hay que repetirlo solo si
  cambia la versión de Media3.
- `PlayerFactory`: `EXTENSION_RENDERER_MODE_ON` (el aparato va primero; FFmpeg entra si ninguno
  puede, o si el del aparato dice que el archivo le supera: muchos kHz o canales). FLAC, AAC y MP3
  no cambian (FFmpeg no lleva sus descodificadores).
- Cambio propio en `FfmpegAudioRenderer.shouldOutputFloat`: un archivo de 16 bits sale en enteros de
  16 bits (si no, con bit-perfect, que activa la salida en float, no se encontraba el formato del DAC).
- FFmpeg fijado al commit 573f2b81 de release/6.0 (LGPL: el código exacto de lo que va dentro);
  `--exclude-libs,ALL` para no exportar sus funciones (se aplica al reconstruir).
- `ERROR_CODE_DECODING_FAILED` también pide la canción convertida si se tocaba el original. Reglas de R8 en `proguard-rules.pro`. FFmpeg (LGPL 2.1) añadido a
  «Licencias» a mano en `generateLicenses`.
- La red de seguridad de `onTracksChanged` (pedir convertido) sigue para lo que ni FFmpeg lea.

## 3.6.60 — «Blur Dissolve» y «Blur Focus» (Jorge, 9-dic)
- Medido en sus dos vídeos a 30 fps (nitidez de Laplace y cambio por fotograma).
- «Blur Dissolve»: ~500 ms; la vieja pierde nitidez en ~250 ms y la nueva la gana en ~220 ms, las
  dos borrosas a mitad. Galaxy, todos los cambios de pantalla (`gIn`/`gOut` en `MainScaffold`:
  `fadeIn` 300 ms con 150 de retraso, `fadeOut` 250 ms) y el desenfoque lo pinta cada página
  (`dissolveBlur`, hasta 18 dp, con la transición de su `AnimatedContentScope`). Galaxy no abre
  páginas desde portadas (`cardsOpen`), así que «todos menos las portadas» es todos.
- «Blur Focus»: lo que se va, ~130 ms; lo que llega, ~200 ms desde borroso. `FocusSwap` /
  `focusBlur` / `FocusMotion` (ui/components/FocusSwap.kt): desenfoque 10 dp solo en Galaxy, y
  escala 0,98 → 1. Buscar: título ⇄ barra (`AnimatedVisibility` con esos tiempos; en Galaxy el
  título se esconde ahora al buscar, como en Material) y el contenido por clave (inicio, aviso,
  cargando, error, resultados de cada búsqueda), con los resultados de su momento (`Shown`/`MShown`).
- Revisión independiente (9-dic): el difuminado no va en Coche (`dissolve` y `dissolveBlur` miran
  `ScreenMode.CAR`); se dibuja en la fase de dibujo (`graphicsLayer` + `BlurEffect`, sin recomponer la
  página en cada fotograma); en Galaxy, Atrás sale de la búsqueda y quita el foco (como Material) e
  Identificar pasa junto a la barra mientras el título no está; cada lista de resultados tiene su
  propio filtro (la que se va no salta a «Todo»); la espera antes de buscar es «cargando» (un solo
  cambio, como Material).
- Biblioteca de Galaxy (Jorge, 9-dic, «como está en la radio»): bajo los filtros, la lista se
  desvanece en 28 dp (`DstIn`, capa `Offscreen`, como `MaterialRadio`) en vez de cortarse. Solo con
  la lista movida (cada lista avisa con `ReportScrolled` → `LocalListScrolled`; entra en 200 ms),
  para no velar la primera fila en reposo. Material ya tenía el suyo; Kalena original, sin cambios.
- Aurora de Identificar (Jorge, 9-dic, «se mueve poco», «la veo pobre»): cinco luces (`Spec.tone`:
  los tres tonos y dos mezclas), en órbita alrededor del botón (coseno/seno, no vaivén), amplitud
  0,95–1,3 radios, periodos 4,6–8,2 s y dos en sentido contrario (periodo negativo); respiración 0,18.
- Búsqueda de Playlists (Jorge, 9-dic, vídeo): con texto se busca entre todas, no solo las de este
  modo (`rememberPlaylistsHere` solo sin búsqueda), en Galaxy (`LibraryScreen`) y Material
  (`MaterialLibrary`); antes, una escondida con «Dónde aparece» daba «Sin resultados».
- «Dónde aparece» compartido (Jorge, 9-dic, «?» con el móvil y la tablet): `PlaylistModesSync`
  (data/settings) lo guarda en DisplayPreferences `kalena-playlist-modes` (cliente `kalena`, clave
  `modes`, el mapa en JSON). Se trae al abrir una lista de playlists (como mucho una vez por minuto) y
  siempre al abrir el diálogo; se envía al guardar. Si Jellyfin no tiene nada, sube lo del aparato.
  Sin red, sigue la copia local de siempre (`AppSettings.playlistModes`).
- Barra de Galaxy (Jorge, 9-dic, vídeo de la notificación de One UI al lado, «que sea igual»):
  medido allí, línea #2E49FD (OKLCH L ,50, C ,25) y ondas #7674E6 / #BFD9FF / #E7F4FF. En
  `drawGalaxyWaves`, la línea y el punto pasan a tono hondo (L ≤ 0,56, croma ×1,35, entre 0,16 y
  0,26; portada gris, blanca como antes), las capas con luminosidad absoluta 0,63 / 0,87 / 0,95 y
  croma 0,7 / 0,28 / 0,12, y un filo oscuro bajo la línea. `barTone` no cambia (lo usan otros sitios).
- Carátula al ancho de la barra (Jorge, 9-dic, «carátula más grande»): Galaxy en móvil (sin
  panel, `smallestScreenWidthDp < 600`); si la carátula no llega al ancho del área (el de la barra), los
  huecos de `LocalPlayerGap` ceden la diferencia repartida en 3 (`GALAXY_GAP_SHARES`), como mucho
  hasta 12 dp (`GALAXY_MIN_GAP`); lo cedido se recuerda por tamaño de pantalla (`GapSqueezeMemo`).
  La tarjeta de la letra ya iba al ancho de la carátula. Tablet sin cambios.
  Material (móvil, `stageBox`): lado = ancho de la barra (área − 16 dp: la barra va a 24 dp de los
  bordes, el área a 16) y sin el margen de 8 dp arriba y abajo, para darle alto.
  Panel lateral de tablet (mismo día): Galaxy con el mismo recorte de huecos (`docked`, memoria
  aparte con «-panel»); Material sin el tope de 360 dp ni el margen vertical (`narrow`).
- Segunda revisión independiente (9-dic), arreglado: el recorte de huecos se calcula con lo medido
  cada vez (cede y devuelve, margen de 1 dp; antes solo crecía) y respeta «Tamaño de carátula»
  (pequeña o mediana ya no recortan aire sin necesidad); «Dónde aparece» guarda lo local primero, marca
  lo no enviado (`library/playlist-modes-pending`) para que una bajada vieja no lo deshaga, sube solo
  la playlist cambiada, comprueba la respuesta de Jellyfin, limpia lo que llega (nunca una playlist sin
  modo) y el diálogo no pisa lo marcado; los colores de la barra pierden croma en vez de tono fuera de
  gama (`fitOklch`) y la entrada del color desde gris es suave; la capa del fundido de la Biblioteca
  solo existe mientras funde y sin recorte propio; en Material, el móvil manda sobre el tope de 500 dp.
  Amarillos (Jorge, 9-dic, «arreglar el amarillo»: salía mostaza): la línea puede llegar a L ,78
  alrededor del tono 100 (`deepLightness`, ±40°), y las ondas siempre al menos 0,07 más claras.
  No cambiado: el hueco recortado también rige con Letra o Cola abiertas (igual en todos los paneles,
  sin salto al cambiar).
- Sin comprobar a ojo: no hay capturas fotograma a fotograma de estas dos (los cambios de pantalla
  y Buscar necesitan la navegación y el buscador enteros); se ven en el aparato.

## 3.6.55 — Barra que se desliza, auroras y el ✓ de Identificar (Jorge, 8-dic)
- Arreglo urgente (Jorge, 8-dic, 23:11: «al reproducir una canción me cierra sesión»): la 3.6.51
  pedía convertidas las canciones solo en MPEG-H; la conversión devolvió 401 y cualquier 401
  (`AuthInterceptor`, `PlaybackService.handleError`) cerraba la sesión. Ahora `onUnauthorized`
  pregunta a Jellyfin `Users/Me` (cliente sin interceptores, LAN y WAN, 8 s) y solo un 401 ahí la
  cierra; sin respuesta se mantiene. El 401 al reproducir salta la canción con aviso. Y las
  canciones solo en MPEG-H ya no se piden convertidas (jellyfin-ffmpeg no trae el descodificador
  de MPEG-H): se saltan con su motivo y línea en el registro del sonido.
- Barra (vídeos de Jorge: la de Galaxy y «6 Animated Navigation Tabs», eligió «Floating Pill» en
  los dos estilos). Galaxy: `TabBarItems` ya no pinta una burbuja por pestaña (fundido); una sola
  `SlidingBubble` (MainScaffold.kt) dibujada primero en la fila, con los rectángulos de cada
  pestaña (`TabBubble`, `boundsInRoot`, recortados por el paginador) y un muelle (0,82 / 420) en
  los cuatro lados; 300 ms sin pestaña elegida no la apagan. Material (`CiderTabs`): ya se
  deslizaba, pero al cambiar de pantalla había un instante sin pestaña y se apagaba; ahora espera
  300 ms (y la pestaña sigue teñida mientras). Revisión: la burbuja lee la posición de la pestaña
  al dibujar (relativa a sí misma) y solo se anima el cambio de pestaña (`way` 0→1 desde donde
  estaba), así no se despega cuando se mueve toda la barra. Capturas `NavBubbleShots` (20 ms).
- Auroras de Galaxy («a trompicones», «muy simple»): el reproductor se redibujaba a 30 por
  segundo (`PLAYER_FRAME_MS`) en la tablet de 120 Hz; ahora cada fotograma. Y la causa de fondo
  (revisión): el reloj era el de los fotogramas, que cuenta desde que se encendió el aparato, y
  como Float avanzaba a saltos de ~8 ms por día encendido; ahora reloj propio desde 0. La segunda
  vuelta y la respiración solo en el reproductor de Galaxy (`alive`; la apertura y Radio, igual), con
  su propio paso `GALAXY_PLAYER_AURORA_PACE`. `drawAurora`: segunda
  vuelta más lenta en cada recorrido, respiración del 9 % y paso 0,38 (antes 0,3). Identificar
  (`GalaxyIdentifyGlows`): cada fotograma, deriva también en reposo (0,45), segunda vuelta y
  respiración del 8 %. Capturas `AuroraShots` (6 s a 5 por segundo, para montar vídeo).
- Identificar: el ✓ a la izquierda de la portada, con hueco en todas las filas cuando alguna es
  tuya, sin contar la recién identificada (`HistoryRow(checkSlot)`).

## 3.6.51 — Canciones mudas en 360 y la etiqueta de lo que suena (Jorge, 8-dic)
- El «Registro del sonido» de Jorge (SM-X520): «It's ok I'm ok» sin líneas de formato ni de
  decodificador ni aviso de silencio. El archivo solo trae MPEG-H (360 Reality Audio) y la tablet
  no lo decodifica: ExoPlayer no elige pista de audio y reproduce mudo sin error (y `SoundWatcher`
  no avisaba porque el medidor nunca oyó la canción). `PlayerEvents.onTracksChanged`: con grupos de
  audio y ninguno elegido, y el original sonando, `retryTranscoded` (la convertida va marcada
  TRANSCODED, así que no hay bucle; si se ha saltado mientras, no se toca), aviso al usuario y línea «⚠ este aparato no sabe reproducir…» en el registro.
- Housewife trae MPEG-H y E-AC-3 JOC: suena el Atmos (`c2.dolby.eac3.decoder.eac3-joc`) pero la
  etiqueta miraba la primera pista. `FileAudioInfo.audioStreams` y `asPlayed(file, mime)` con
  `PlayerUiState.playingAudioMime` (la pista elegida, `currentTracks` del controlador): con dos
  pistas o más, la etiqueta, el menú de Galaxy y la hoja de calidad dicen la que suena; con una,
  lo de Jellyfin (y no se fía de un tipo que quede de la canción anterior). Fila «Pistas de audio».
- Vista previa de la letra (vídeo de Jorge, Housewife 0:42–0:49): «You you you» empieza a las 42 s
  pero sus palabras a las 48, mientras la línea anterior se canta hasta las 47; la vista previa
  mostraba la última empezada, apagada. `Lyrics.previewLineIndex`: con tiempos por palabra, si las
  palabras de la activa aún no han empezado y la anterior sigue (fin conocido), la anterior. En
  `LyricsPreview` (Galaxy) y `MaterialLyricsCard` (vista previa de Material).

## 3.6.50 — 360 Reality Audio, coche renovado y playlists por modo (Jorge, 8-dic)
Programado sin poder compilar (sin presupuesto de Actions); el detalle de cada pieza, en
`docs/RELEVO.md` §0 (lista 1–9). Resumen:
- Escucha = 90 % de la canción (`ListeningLog.counts`, `ListeningLogSink`); sin duración, 10 s.
- Widget estrecho: `SLACK` de 4 dp al calcular la portada (los botones salían apretados).
- 360 Reality Audio: `SpatialFormat.REALITY_360` por el códec MPEG-H (`FileAudioInfo.isMpegH`),
  `AudioQualityFormatter.REALITY_360`, `TagLead.Reality360`, `ic_360_reality_audio` (vector de un
  color medido sobre el logo de Jorge, `docs/recursos/`).
- `QualitySwap` (`QualityBadge.kt`): la etiqueta vieja se va en 130 ms (alfa, desenfoque 6 dp,
  escala 0,9) y la nueva llega en 170 ms (alfa y desenfoque), medido en el vídeo de Jorge.
- Coche: `playerLook()` sin letra; «Cola» con `PlayerOpening`; `CarLibraryRoute` / `CarLibrary.kt`;
  `CarPlaylistTile` en cuadrícula; `CarRadio.kt` con `inCarMode()` en `MainScaffold`.
- Playlists por modo: `AppSettings.playlistModes` (clave `playlist_modes`), `PlaylistModesDialog`,
  `rememberPlaylistsHere` en Inicio, Biblioteca (los dos estilos) y Coche.

## 3.6.45 — Retoques del widget pequeño y reiniciar reproducciones (Jorge, 7-dic)
- `WidgetLayout.Narrow`: título = canción y debajo el artista, con la portada de la canción (antes
  la playlist en grande, la canción debajo y sin artista); anterior y siguiente desde 100 dp de
  contenido (antes 150), también en la fila corta (reproducir se encoge para que quepan); tocar la
  canción abre el reproductor (ya no sale la playlist); la portada crece hasta lo que queda (alto libre y ancho junto al logo) cuando
  debajo no cabe nada más (≥ 56 dp), si cabe se queda como antes; logo de 30 a 22 dp. Captura nueva
  `widget_*_2x2_jorge` (140×165) en `WidgetShots`.
- Fondo de Galaxy (Jorge: «cambiar el fondo», «estilo Cristal» como los widgets de Samsung; un widget
  no puede difuminar lo de detrás, así que se le enseñaron tres propuestas con piezas de Galaxy —
  Galaxia, velo de cristal, portada difuminada— y eligió **Galaxia**): `drawBackdrop` con las luces
  más fuertes (0,85 / 0,7 / 0,6) y un borde de 1 dp blanco al 12 % (`WidgetLook.edge`: un anillo
  con el widget dentro, esquina −1). Anterior y siguiente desde 100 dp de contenido (botones de 22
  como mínimo con ellos; Material a 140 dp solo tenía reproducir).
- Reiniciar reproducciones (Jorge: «un botón para poner el contador… a 0», todo de golpe en Ajustes y
  borrando también el historial de Kalena): `PlaysReset` ya existía (Rubén, 15-oct) pero era de una
  vez (`playsResetDone`, el botón desaparecía). Ahora siempre está (Galaxy y Material comparten
  `SettingsScreen`), cada uso pone una marca nueva (`ListeningLogSync.resetEverywhere`)  Solo canciones en
  Jellyfin (cuenta por canción; los artistas de Kalena salen del historial, que se borra); al
  terminar también se olvida el historial en memoria (`ListeningHistory.forget`, las estadísticas
  ya no enseñan lo viejo hasta 5 min). «Reproducciones reiniciadas» se dice una vez (`announced`).
  `AppSettings.playsResetDone` queda sin uso.
- Botones del widget (Jorge, 7-dic, con una captura de cada estilo, después de fusionar el PR #389 y
  antes de publicar): `Controls` igual que el grupo del reproductor. Material: tres píldoras de la
  misma altura (la de reproducir, `button × 1,2`), 68 / 112 / 68 de ancho por 76 de alto con 8 entre
  ellas (`MaterialTransport`), esquinas redondas siempre (ya no es un cuadrado redondeado al
  reproducir). Galaxy: tres círculos de cristal (blanco al 14 %, reproducir al 20 % e icono
  blanco; antes reproducir era blanco macizo), reproducir 1,36 veces los otros. `controlsWidth`
  sale de esas medidas. Textos y K en blanco / gris también en Material (Jorge: «siempre en
  blanco/gris en ambos estilos»; antes con el tono de la portada). Revisión: sin portada, Material usa
  `surfaceContainerHigh` del esquema gris (oscuro) en vez de `primaryContainer` (gris claro, el
  blanco no se leía); y en el widget ancho el mínimo de 26 dp de los botones cede si no caben.
- Actions (7-dic, se acabó el presupuesto del mes: 52 runs en 7 días a ~75 min; la suite pasó de
  ~15 a ~55 min en la semana del 16-nov por las capturas y auditorías): `android.yml` con la entrada
  `completa` (por defecto no). Sin ella, `-Plight` (`app/build.gradle.kts`: la suite sin `*Shots` ni
  `*FrameAudit`) y sin versión firmable, comprobación de Wear ni reloj. Con ella, todo como antes;
  una vez por versión antes de publicar (CLAUDE.md §4). La 3.6.45 lleva dos PR (#389 y el de los botones).

## 3.6.40 — Widget como el de Spotify (Jorge, 6-dic, comparación lado a lado)
- `WidgetLayout.Wide` reparte el alto como Spotify: abajo las playlists, tantas por fila como haya
  (hasta 4–6 según el ancho), en cuadrados (como mucho el 42 % del alto, con nombre desde 56 dp);
  encima «A continuación» si hay cola y la canción tiene al menos 96 dp; el resto, para la canción
  (portada hasta 180 dp o el 36 % del ancho, centrada en su hueco). Sin franjas vacías.
- `OneRow` (alto útil < 100 dp, el 4×1): portada, canción, reproducir, siguiente (desde 300 dp de
  ancho) y logo en una línea.
- `Playlists`: imágenes cuadradas (`size(tile)`) centradas en su celda.

## 3.6.37 — Los toques del widget, por otro camino (Jorge, 6-dic)
- El registro de la 3.6.36 (Samsung SM-S948B, Android 17) no tenía ni un «Widget: tocado»: los
  `actionRunCallback` de Glance (un broadcast a su receptor) no llegaban nunca; abrir Kalena desde la
  portada (`actionStartActivity`) sí. `widget/WidgetTouches.kt`:
  - Botones: teclas multimedia al servicio (`actionStartService` con `ACTION_MEDIA_BUTTON` y su
    `KeyEvent`), como los de la notificación de Media3; reproducir estando parado, en primer plano
    (como Media3). Con la cola vacía, Media3 la recupera (`onPlaybackResumption`).
    `PlaybackService.onStartCommand` lo apunta en el registro.
  - Playlists: `WidgetPlayActivity`, transparente y sin animación: carga la playlist, la pone a
    sonar y se cierra (5 s como mucho), para que Android deje arrancar la música con Kalena «en uso».
  - `ControlAction` y `PlayPlaylistAction` se quedan sin usar.
  - Revisión independiente hecha y arreglada: reproducir en primer plano solo si algo sonó antes
    (en primer plano sin nada que reproducir, Android cierra la app); la pantalla invisible aguanta
    hasta 12 s y no repite al girar; el registro apunta también qué pasó 3 s después. Conocido:
    con el proceso muerto en pausa, «siguiente/anterior» pueden no llegar (Android no deja arrancar
    el servicio en segundo plano); dos toques muy seguidos en reproducir, Media3 los toma como
    «siguiente» (como un mando de auriculares).

## 3.6.36 — Canciones añadidas, al principio en «Orden personalizado» (Jorge, 6-dic)
- La 3.6.35 entendió mal a Jorge y las ponía al final siempre. Lo que pidió (21:00): «al principio,
  no al final, y solo con Orden personalizado». `PlaylistRepository.addSongs` lee el orden elegido
  para esa playlist (`PlaylistSortStore`): en `CUSTOM` mueve las nuevas delante de todas, en el
  orden en que se añadieron (`reorderNow`, como arrastrar); en los demás no mueve nada (Jellyfin las
  deja al final). Ojo: «Añadidas recientemente» es el orden de Jellyfin al revés, así que las que
  se pusieron arriba en «Orden personalizado» salen allí como las más antiguas. Se mueven de una
  en una (revisión independiente: `PlaylistMoves` solo resuelve cambios de uno o dos movimientos, y
  un álbum de 3 o más de golpe se quedaba al final sin avisar).
- Widget (Jorge, 6-dic, vídeo en su móvil: hueco abajo en los grandes; eligió «más A continuación»):
  hasta 6 canciones (`WidgetUpdater.UP_NEXT`, `WidgetLayout.MAX_NEXT`), las que quepan.
- Widget sin respuesta (Jorge, 6-dic: ningún botón ni playlist hace nada, con Kalena abierta,
  cerrada o en segundo plano, y ya antes de la 3.6.35). Sin causa a la vista en el código, se mide:
  `ControlAction` y `PlayPlaylistAction` apuntan cada paso en «Registro del sonido» (`widgetLog`):
  toque recibido, reproductor conectado o no, canción y si suena, lo pedido y cualquier fallo. Si
  tras tocar no aparece ni «Widget: tocado…», el toque no llega a Kalena (Android o el lanzador).

## 3.6.35 — Widget que llena su espacio y con el aspecto de cada estilo (Jorge, 6-dic)
- Arreglo (Jorge, 6-dic): las canciones añadidas a una playlist salían arriba en «Orden
  personalizado» (el orden de Jellyfin). `PlaylistRepository.addSongs` mira dónde las ha puesto
  Jellyfin y, si no es al final, las mueve detrás de las demás en el orden en que se añadieron
  (con `reorderNow`, el mismo mover de arrastrar). Sin comprobar con su servidor: no se sabe si su
  Jellyfin las mete arriba siempre o solo en algunas playlists.
- Jorge (vídeo del 6-dic): grande o alto, todo arriba y pequeño con mucho color liso vacío; en un
  tamaño intermedio la portada echaba fuera el botón de reproducir; letras y botones diminutos.
  Pidió: que llene el espacio, siempre con botones, letras y botones más grandes, «A continuación»
  en el grande y que tenga el aspecto del estilo (Material o Galaxy).
- `widget/WidgetLayout.kt`: un solo diseño para los dos estilos (`WidgetStyle`) y un `WidgetLook`
  por estilo (Galaxy: `WidgetStore.galaxyBackdrop`, el negro de Galaxia con tres resplandores de los
  colores de la portada dibujados en una imagen de 360 px, botones blancos al 14 %; Material:
  `MaterialWidget.colours`, reproducir con forma de píldora/cuadrado). Todo se mide con el tamaño real (`SizeMode.Exact`):
  - Ancho (≥ 250 dp): portada (bajo: todo el alto hasta 120; si no, un tercio del alto, 72–150),
    título 15–22 sp, anterior/reproducir/siguiente de 34–54 dp; debajo, lo que quepa.
  - Estrecho: la portada nunca echa fuera los botones (se mide con lo que queda); reproducir
    siempre y anterior/siguiente desde 150 dp de ancho; debajo, lo que quepa.
  - Debajo: «A continuación» (hasta 3 canciones, solo si queda alto para ello y una fila de
    playlists) y las playlists en cuadrados del ancho que toque (3–6 columnas; 2 en estrecho), con
    nombre desde 60 dp, tantas filas como quepan.
- La cola para el widget: `WidgetStore.Song.upNext` (3), desde la app (`player.state.upcoming`) y
  desde el servicio (`upNextItems()`, con el orden aleatorio; también al cambiar la cola o el
  aleatorio).
- Revisión independiente hecha y arreglada: medidas con el tamaño de letra del sistema
  (`fontScale`); los botones caben a lo ancho (Material ocupa 4,6 botones, Galaxy 4) y bajo las
  letras; el alto de la fila de arriba es el mayor entre portada y letras+botones; con una sola
  fila de alto el estrecho va sin portada (nombre, logo y reproducir); el nombre de la playlist en
  mayúsculas en Material, como tenía; el logo no tapa ningún texto; «A continuación» con «repetir
  todo» sigue por el principio y se actualiza al cambiarlo; el servicio no redibuja si nada cambió;
  fondo de Galaxy de 160 px. Límite de Glance: 10 piezas por fila o columna (se pierden las demás).
- Capturas: `widget/WidgetShots` (Galaxy y Material a 11 tamaños; esquinas redondeadas a mano
  porque sin GPU Android no recorta;; los RemoteViews dibujados
  como en el móvil, sobre un fondo de pantalla).

## 3.6.30 — Coche como Android Auto y Connect en el coche (Jorge, 4-dic)
- Acordado con Jorge el 4-dic: distribución de Android Auto con el aspecto Galaxy de Kalena.
- `ui/car/CarShell.kt` (sustituye la rama del coche en `MainScaffold`): barra izquierda de 112 dp
  (iconos de 40 dp con su nombre; el elegido en una píldora blanca al 12 % en Galaxy, del acento
  en Kalena): Sonando (`CarNowPlayingRoute`), Playlists (`CarHomeRoute`, inicio), Radio
  (`RadioRoute`, la de siempre) y Recientes (`CarRecentRoute`); abajo Connect (on/off) y Perfil.
  Una página abierta desde una pestaña (playlist, álbum) deja su pestaña encendida. El
  minirreproductor, abajo salvo en Sonando; tocarlo lleva a Sonando. Fuera `CarProfileButton`.
- `ui/car/CarScreens.kt`: `CarNowPlayingScreen` (portada todo lo alta que cabe, hasta el 42 % del
  ancho; título en la letra de los títulos en Galaxy; barra con tiempo pasado y restante; aleatorio
  68 dp, anterior/siguiente 96 dp, reproducir 120 dp blanco en Galaxy; píldoras «Favorito» y «Letra
  y cola», que abre el reproductor de siempre; detrás `GalaxyBackdrop` con los colores de la
  portada, quieto en pausa y con «Reducir movimiento»; emisoras sin barra, aleatorio ni repetir).
  `CarListPage` + `CarRow` (filas de 104 dp, portada de 80, píldora blanca al 5 % en Galaxy):
  Recientes (álbumes de `homeFeed().recentAlbums`) y Playlists (`CarHomeScreen`, antes tarjetas:
  ahora filas; orden con la píldora «Orden: …»; en «Personalizado», mantener y arrastrar).
- Connect en el coche: `AppSettings.carConnect` (Ajustes → Reproducción → Coche, solo visible en
  Coche, y en el buscador; y el botón de la barra). `KalenaConnect.off` = modo Coche y apagado:
  deja de seguir y vacía la lista; no lee aparatos (`watch`), no obedece órdenes ni avisos
  (`obey`, `onPush`), no trae lo último (`resumeLast`), no sigue a los auriculares (`handoff`),
  no apunta su música para los demás (`publishLast`, `writeQueue`, `announce`) y le dice a
  Jellyfin que no se le puede controlar (`reportCapabilities(controllable = false)`: sin
  `SupportsMediaControl`, los demás no lo listan). Al salir de Coche o encenderlo, todo vuelve.
- Revisión independiente hecha y arreglada: en el móvil en horizontal (≈ 360 dp de alto) la barra
  va solo con iconos (30 dp, 84 de ancho, se desplaza si aún no cabe) y los botones de Sonando se
  miden por el ancho que queda junto a la portada (×0,6–1) con menos aire y sin la línea del álbum;
  Sonando y Recientes son pestañas (`isTopLevelDestination`, `currentTabRoute`); sin cobertura,
  Sonando no salta a «Sin conexión» (como la Radio); Connect: `off` desde los ajustes guardados
  (`settings.stored`; hasta leerlos no se trae nada ni se avisa a Jellyfin: `offOnceKnown`),
  `writeLast` y `markHeadphonesLeft` callados, `resumedFrom` vaciado, sin el aviso de sesiones de
  administrador; el selector de aparatos dice por qué no hay ninguno; la barra de Sonando lee
  `player.position`; el fondo del coche, también bajo los lados de las barras del sistema.
  Sin comprobar: la portada que viaja al abrir «Letra y cola» desde Sonando (el minirreproductor
  está oculto ahí).
- Capturas: `CarShots` (móvil en horizontal) y `CarTabletShots` (las listas rellenadas a mano:
  aquí no hay servidor).

## 3.6.25 — Identificar en Galaxy con los resplandores de Galaxia (Jorge, 4-dic)
- Acordado con Jorge el 4-dic: en Galaxy, fuera las ondas verdes (`IdentifyOrb`, que se queda para el
  estilo Kalena); detrás del botón, los tres resplandores de Galaxia. Solo aspecto de Galaxy.
- `ui/identify/GalaxyIdentify.kt`: `GalaxyIdentifyGlows` (a pantalla completa en `IdentifyScreen`,
  también bajo la barra de estado, para que en tablet no se corten en el borde de la columna),
  centrados en el botón (`GlowAnchor.button`, `boundsInRoot`) y, con la canción encontrada, en el
  resultado (`GlowAnchor.result`), pasando de uno a otro en 900 ms (sin saltos; siguen al desplazar).
  Tamaño en radios del botón (2,6 / 2,3 / 2,0, con el borde suave de Galaxia ×1,15).
  - Reposo: quietos, colores neutros de Galaxia (`GalaxyNeutral`), fuerza 0,22.
  - Escuchando: tonos del acento (`playerTones`), fuerza 0,72 (se encienden en 700 ms), se mueven
    despacio (ciclos de 5,6 / 7,1 / 8,9 s, ±0,3–0,42 radios) y crecen hasta +32 % y brillan hasta
    +0,28 con el nivel del micrófono (suavizado 180 ms; cada resplandor responde distinto: 1 / 0,7 /
    0,45, para que no lata como uno solo).
  - Buscando la canción: fuerza 0,62, moviéndose, sin nivel.
  - Encontrada: los colores de la portada (`rememberKnownUrlColors`, nueva en `ArtworkColors.kt`,
    null hasta leerla: sin pasar por un color de más), en 900 ms.
  - «Reducir movimiento»: ni se mueven ni crecen; solo se encienden y cambian de color.
- `GalaxyIdentifyButton`: redondo y esmerilado (blanco 8 %, 12 % ocupado, borde 12–22 %), del tamaño
  que tenía en reposo (×1,18) y fijo, la nota blanca (acento mientras escucha); se hincha un 4 % como
  mucho con el micrófono.
- `GalaxyGlowLayer` (en `IdentifyScreen`): el centro y el tamaño se leen solo al dibujar (lambdas),
  así desplazar o el paso al resultado repintan sin recomponer la pantalla. Medidas sin recorte
  (`unclippedBounds`: con el botón fuera de la vista, `boundsInRoot` medía 0 y un degradado de radio
  0 cierra la app); sin botón dibujado (volver con la canción ya encontrada), su tamaño de esa
  pantalla; la medida del resultado se borra al irse. Con «Reducir movimiento», el centro salta.
  En Galaxy la tarjeta de la canción encontrada ya no lleva su propio tinte (lo hacen los
  resplandores). Revisión independiente hecha y arreglada.
- Capturas: `GalaxyIdentifyShots` (`frames`: fotograma a fotograma para el vídeo; `stills`) y
  `GalaxyIdentifyTabletShots`. `MaterialShots.setGalaxy` ya pone `galaxy = true` (antes salía el
  estilo Kalena con el nombre de Galaxy).

## 3.6.20 — Buscador en Ajustes (Jorge, 5-dic)
- Jorge, 5-dic: «hay que añadir un buscador en Ajustes»; eligió «Lleva a la opción». En los dos
  estilos (es función: Galaxy y Material a la vez).
- `ui/settings/SettingsIndex.kt`: todas las opciones de cada sección (sección, grupo, nombre y
  explicación, y `shown` con lo que decide si la sección la enseña ahora: estilo, administrador,
  coche, Android 14…). Los apartados de Inicio y las pestañas de la Biblioteca salen de sus enums.
  `search`: todas las palabras, sin mayúsculas ni tildes, en nombre, explicación, grupo o sección;
  primero las encontradas por el nombre. Radio (su propia página) y el ecualizador, fuera.
- `SettingsIndexTest.everyOptionOfTheSettingsIsInTheIndex` lee el código de `ui/settings` y falla
  si una opción escrita (`SettingSwitch/Click/Slider/FocusTarget("…")`) no está en el índice.
- Portada de Ajustes: Galaxy, el `SearchField` de cristal (el de Buscar y la Biblioteca) bajo el
  título; Material, `MaterialSettingsSearchBar` (la píldora de 56 dp de Buscar). Escribiendo, los
  resultados sustituyen a las secciones («N resultados», cada uno con el icono de su sección, el
  nombre y «Sección › Grupo»); sin resultados, «No hay ningún ajuste con «…»». «Atrás» vacía la
  búsqueda antes de salir; la búsqueda se guarda al ir a un resultado y volver.
- Ir a la opción: `Navigator.openSetting(categoría, título)` → `SettingsRoute(category, focus)` →
  `LocalSettingsFocus`. `SettingFocusTarget` (en `SettingSwitch/Click/Slider`, Estilo, Paleta y
  «Mejorar todas las letras»): a los 320 ms `bringIntoView` y el fondo de la fila se enciende con el
  acento (Galaxy) o `primary` (Material) al 24 % y se apaga en ~1,6 s; con «Reducir movimiento»,
  sin animar; con 96 dp de margen alrededor para no quedar pegada al borde. Una vez por apertura (no se repite al girar). Doble toque en un resultado: no apila la sección dos veces. Revisión independiente hecha y arreglada («Mejorar todas las letras» solo si la sección la enseña, «Fijados» como la sección, margen, doble toque, momento de las capturas).
- `android.yml`: entrada `shots` (clases de *Shots) para sacar capturas en la misma comprobación,
  tras la suite; van en `ci-logs/shots`. Capturas: `SettingsSearchShots` / `SettingsSearchTabletShots`.

## 3.6.15 — ✓ «En tu biblioteca» en la lista de identificadas (Jorge, 5-dic)
- Jorge, 5-dic: «estaría bien que el indicador también saliera en la lista de identificadas». Eligió
  «✓ a la derecha» (como Buscar; sin nada en las que no tiene).
- `IdentifyScreen.HistoryRow` (compartida por Galaxy y Material): busca la canción con
  `LibraryMatch` y la misma caché que Buscar (`material.libraryMatches`, título|artista), así las
  tres cosas nunca discrepan; si Jellyfin no responde no marca nada. ✓ con el aspecto de Buscar de
  cada estilo (Galaxy: `CheckCircle` de acento 22 dp; Material: círculo `primary` 24 dp con ✓),
  antes de ▶ y ⋮ (4 dp de margen, para dejar sitio al título en móvil). Las búsquedas van de tres en tres (`historyLookups`, semáforo: el historial tiene hasta 200 y se compone entero). La fila «Nueva» (la recién encontrada) no cambia: la tarjeta de arriba ya dice
  «Ya la tienes». Tocar una fila tuya la pone (`MineActions.play`, el mismo que la tarjeta); en ⋮,
  «Reproducir» y «Ver álbum» (si tiene álbum).

## 3.6.14 — «Ya la tienes» con coletillas «[From …]» (Jorge, 5-dic)
- Jorge, 5-dic (captura): «Flower In A Hurricane [From GTAVI: Original Score]» identificada sin
  «Ya la tienes» (ni en el historial: salía «Nueva») teniendo «Flower In A Hurricane» de Justice.
  Causa: `SpotifyLinks.normalizeTitle` solo quitaba coletillas entre paréntesis y de remaster/feat.
- Ahora también entre corchetes, y «From …» cuenta como etiqueta (en corchetes, paréntesis o cola
  « - From …»). «[Live]», «Remix» y demás siguen siendo otra versión. Vale también para el enlace
  de Spotify (misma regla). «(Live from Paris)» sigue siendo otra versión (revisión independiente). Prueba: `LibraryMatchTest.aFromTagInSquareBracketsIsNotAnotherVersion`.

## 3.6.13 — Registro del sonido; fuera el aviso «Sigue donde lo dejaste» (Jorge, 5-dic)
- Jorge, 5-dic: «en móvil y Tablet las canciones tienen como micro cortes en el sonido y en modo
  coche algunas directamente no tienen sonido» (no sabe desde cuándo ni el formato; pasa
  descargadas y por internet; en el coche la barra avanza sin sonido). Sin datos no se cambia nada
  del sonido: primero el registro.
- `SoundLog` (`container.soundLog`, archivo `files/sound/log.txt`, últimas 400 líneas, escrito
  en un hilo propio, se lee al abrir Kalena): sin direcciones ni nada de la cuenta.
- `SoundWatcher` (`AnalyticsListener` en `PlaybackService`, solo escucha): por canción, título,
  contenedor y motivo; formato (mime, Hz, bits, kbps), decodificador, lo que va a Android
  (`AudioTrackConfig`: codificación, Hz, offload, búfer); **CORTE** = `onAudioUnderrun` con
  posición, búfer y ms sin alimentar; esperas de datos ≥ 700 ms; errores de salida, decodificador
  y reproductor; foco de audio, «becoming noisy», supresión; la salida al cambiar. **SIN SONIDO**:
  `tick()` cada segundo; sonando con lo que sale del reproductor bajo −70 dBFS
  (`AudioLevelMeter.lastDb`, nuevo, sin suavizar) o sin salir nada (`fresh` falso) 4 s seguidos,
  con volumen de Kalena (`player.volume`: normalización × fundido × carrusel), del móvil y salida;
  y «vuelve a sonar». El medidor está antes del volumen: silencio ahí = archivo o decodificador;
  sonido ahí pero mudo = volumen o salida. «No sale sonido» solo si el medidor ya oyó esa canción
  (con bit-perfect, salida float, el medidor queda fuera del camino); nada durante un fundido
  (`fading`), ni el «salida» en pausa; el mismo elemento cambiado en su sitio (favorito, título de
  la radio) no cuenta como canción nueva. Una canción con un tramo largo de silencio de verdad
  (pista oculta) sale como «SIN SONIDO… lo que sale es silencio»: es lo esperado. Revisión
  independiente hecha y arreglada.
- Ajustes → Sonido → Para expertos → «Registro del sonido» (`SoundLogDialog`, mismo en Galaxy y
  Material: la página de categoría es común): lista con fecha y hora, «Enviar» (texto con versión,
  modelo y Android), «Borrar», «Cerrar».
- `KalenaConnect.resumeLast`: ya no emite «Sigue donde lo dejaste en «…»» (Jorge, captura del
  5-dic); traer la canción en pausa sigue igual. Los avisos de fallo de Connect se quedan.
- Pruebas: `SoundLogTest`. Sin capturas (la sesión no tiene red para Gradle).

## 3.6.12 — Identificar: «Ya la tienes en tu biblioteca» (Jorge, 4-dic)
- Jorge, 4-dic: «En el Identificador si identificas una canción y ya la tienes en la biblioteca te
  lo dice». En Galaxy y Material a la vez (`FoundCard` es la misma tarjeta en los dos estilos).
- `LibraryMatch` (data/recognition): `searchTerm` (el título sin paréntesis/corchetes ni la cola
  « - …», que la biblioteca puede no tener) y `best`: misma regla que el enlace de Spotify
  (`SpotifyLinks.sameTitleAndArtist`: título normalizado, «Live»/«Remix» siguen siendo otra
  versión, y un artista en común, de la línea de artistas o del artista del álbum); entre varias
  copias, la del mismo álbum y luego la de duración más cercana. Probado en `LibraryMatchTest`.
- `LibraryRepository.songsTitled` (hasta 50 canciones, más que las 12 de Buscar).
- `IdentifyViewModel.findInLibrary` + `IdentifyUiState.Found.inLibrary`: el resultado sale al
  momento y la búsqueda va detrás; solo se añade si el resultado sigue siendo el que se ve. Sin
  servidor, el resultado queda como antes.
- `InLibraryRow`: banda con el acento (14 %) bajo el nombre (máx. 420 dp), ✓ «Ya la tienes en tu
  biblioteca» y álbum · año enteros (sin «…»), y debajo, a la derecha, «Ver álbum» y «Reproducir»
  (para la vista previa y pone la copia del usuario, contexto `SONG`). Entra con fundido y
  despliegue vertical; `Main` le pasa a `AnimatedContent` el resultado sin la copia, para que su
  llegada no sea un cambio de estado animado (revisión independiente: hecha y arreglada).
- El historial de Buscar (filas de canciones identificadas, Galaxy y Material) usa la misma regla
  (antes: título exacto y el primer artista contenido), para que las dos pantallas no se contradigan.
- Sin capturas: la sesión no tenía red para Gradle.

## 3.6.11 — La letra editada, por sílabas en todos los aparatos (Jorge, 4-dic)
- Jorge, tras la 3.6.10: Morenito ya tiene la misma letra (la de QQ, editada) en móvil y tablet, pero
  el móvil la enseña por sílabas (su copia en `onlineStore`) y la tablet palabra a palabra (el LRC
  de Jellyfin: Jellyfin recorta cada trozo y las sílabas llegarían pegadas, `LrcWriter`).
- La marca de editada (`EditMark`, displayPreferences `kalena-ed-…` del usuario) guarda además
  `syl`: la copia escrita trozo a trozo (`LrcWriter.write(…, keepSyllables = true)`, `pieces`), que
  `LrcParser` lee como sílabas (`splitsWords`). Al leer de Jellyfin una letra editada palabra a
  palabra, `withEditedMark` usa esa copia si tiene las mismas palabras (`bySyllables`), también en
  la que trae `[by:]` (antes se devolvía sin leer la marca) y al restaurar.
- Marcas de antes sin `syl`: el aparato que las tiene por sílabas con las mismas palabras la escribe
  (`shareSyllables`, desde `betterOrNot`), solo si la marca leída de Jellyfin en ese momento es de
  esa misma letra (mismas palabras y mismo LRC por palabras) y aún no tiene `syl`: una versión
  elegida después en otro aparato no se pisa (revisión independiente, 4-dic). `bySyllables` también
  exige mismas palabras a los mismos tiempos. Morenito: al abrirla en el móvil se guarda; la tablet
  la ve por sílabas al leer la marca otra vez (hasta 5 min, o al cerrar y abrir Kalena). Las voces
  de fondo van palabra a palabra en la copia.
- Prueba: `LyricsFileTest.syllablesSurviveKalenasOwnCopy`. Sin comprobar en los aparatos.
- GitHub: `android.yml` en `ubuntu-24.04` en vez de `ubuntu-latest` (ubuntu-26.04): la máquina se
  apagó a mitad de la suite en 4 de 7 runs entre el 26-nov y el 4-dic (también con una sola tanda:
  run 47427016967), cada vez un run entero perdido. No es el presupuesto: un run nuevo arrancaba.

## 3.6.10 — La letra del espejo de Connect, un segundo adelantada (Jorge, 30-nov)
- Jorge: «donde se reproduce va bien y en el otro va adelantado». Medido en sus vídeos (24046/24049,
  móvil y tableta grabando a la vez y pasándose la música tres veces): OCR del tiempo de la barra a
  10 fps con las marcas de tiempo reales de cada fotograma (los vídeos son de fotogramas variables,
  la cuenta por número de fotograma engaña) y alineando los vídeos por los cambios de aparato: el
  espejo va ~1,2 s por delante, en los dos sentidos.
- Causa: Jellyfin avanza solo la posición de una sesión que suena, un segundo cada segundo desde su
  último informe (`SessionInfo.StartAutomaticProgress`, `ProgressIncrement`), sin cambiar
  `LastPlaybackCheckIn`, y avisa por el socket de esos pasos (sin forzar: con el intervalo de
  1000 ms que pide Kalena, que se apunta al acabar de enviar, llega ~1 de cada 2). `settle` sumaba
  además el tiempo desde el informe (como mucho el tiempo desde la lectura anterior, ~1-2 s; en la
  primera, hasta 12 s): la posición ya avanzada se avanzaba otra vez.
- Arreglo: la posición se ancla solo a los informes del propio aparato. `ConnectDevice.checkIn`
  guarda `LastPlaybackCheckIn`; `settle` (ahora función de nivel superior, `internal`, probada en
  `SettleTest`): con la misma canción, sin cambio de pausa y el mismo `checkIn` (solo pasos de
  Jellyfin), se queda la posición y el momento anteriores (el reloj sigue solo); un informe nuevo
  llegado por el socket (Jellyfin lo envía forzado al recibirlo) es de ahora, sin relojes; uno no
  visto llegar (primera lectura, o leído por consulta) va atrasado lo que va del segundo desde el
  último paso (`staleness`: edad % 1000, `StalenessTest`). Se quita `lastReadAt`.
- Revisión independiente (30-nov): la primera versión (todo lo empujado = de ahora) dejaba el espejo
  hasta 1 s atrasado cuando el paso llegaba en un envío por otra causa (actividad de otra sesión
  del servidor); de ahí el anclaje a los informes.
- Sin comprobar: no se ha podido compilar ni probar aquí (sin red para Gradle) ni en GitHub (sin
  presupuesto de Actions hasta el 1-dic); ni en los aparatos de Jorge. Lo que no se ve llegar usa dos
  relojes (NAS y aparato): un desfase entre ellos da hasta 1 s de error hasta el siguiente informe
  (≤ 10 s con Kalena; otras apps pueden informar menos a menudo). Si se pierde el envío de un
  informe (socket reconectando), el primer paso que llega con su `checkIn` se toma como de ahora y
  puede ir hasta 1 s atrasado hasta el siguiente informe (se deja: no fiarse de los relojes pesa más).
- El salto pedido desde el espejo (`seekTo`) se da por hecho cuando cambia el `checkIn` (un informe
  del aparato), no cuando cambia la posición: los pasos de Jellyfin la cambian cada segundo y la
  barra volvía atrás un momento (revisión independiente, 30-nov). Queda el retraso de red del envío
  (milisegundos). Las versiones distintas de la letra de Morenito en cada aparato: sección siguiente.

## En la misma 3.6.10 — La letra elegida a mano, la misma en todos los aparatos (Jorge, 30-nov)
- Jorge: «es la misma canción, tiene que tener la misma letra». Morenito: el móvil enseñaba la de
  QQ Music · LyricsPlus «(editada)», elegida a mano hace tiempo («Versión de la letra», que se quitó
  en la 3.1.10), y la tablet la de lrc.red por sílabas. Jorge quiere la de QQ.
- Causa: `redOverEdited` (3.1.4) ponía la de lrc.red sobre la editada en un aparato y le quitaba la
  marca en Jellyfin; el otro aparato conservaba su copia editada en `onlineStore` (`onlineFor` no
  vuelve a buscar las editadas) y la seguía enseñando. Cada uno, la suya.
- Cambio de regla (decisión de Leo, por Jorge): **la letra elegida o editada a mano manda; lrc.red
  ya no pasa por encima** (antes, Rubén 11-nov: «prioriza lrc.red… incluso las editadas por mí»).
  Se quitan `redOverEdited` y `redAsked`; «Mejorar todas las letras» tampoco las toca.
- `betterOrNot`: con la de Jellyfin editada, la copia del aparato solo si tiene las mismas palabras
  (guarda las sílabas); si no, la de Jellyfin. Si el aparato tiene una copia editada y Jellyfin no
  la tiene marcada (se la quitó lrc.red en otro aparato), `putBack` la sube otra vez a Jellyfin con
  su marca (una vez por sesión y canción; sin permiso o con «Guardar en Jellyfin» apagado, solo en
  ese aparato), y así vuelve a todos. La marca se escribe antes que el archivo (sin marca, los demás
  la tomarían por una de lrc.red a sustituir; con marca y sin archivo, los demás ponen su copia
  ellos mismos). Si la marca no se puede leer (`unknownMarks`), la de Jellyfin, como antes.
- Riesgo: un aparato que conserve una copia editada antigua que lrc.red sustituyó a propósito en
  otro (las de Rubén, por su regla de noviembre) la vuelve a poner. Se acepta: la regla nueva es que
  lo elegido a mano manda.
- Sin comprobar (sin compilar, como el resto de la 3.6.10). La tablet puede enseñar un momento la de
  lrc.red guardada en ella antes de leer la de Jellyfin la primera vez.

## En la misma 3.6.10 — El reloj, con una canción de dos antes (Jorge, 29-nov) · reloj 1.16.3
- Jorge: escuchando desde el móvil (Morenito), Kalena del reloj cerrada en segundo plano; al abrirla
  desde el icono para pausar, enseñaba Inner Light (dos canciones antes) como sonando. Al pulsar
  play/pausa se puso al día (la respuesta trae el estado); los botones mandaban bien al móvil.
- Lo que dice: el reloj no se había enterado de los dos cambios de canción (los avisos del móvil,
  `WearStatePusher`, no llegaron o no se reintentaron), y al abrir enseñó lo que tenía hasta que su
  primera pregunta (`refreshState`, que puede tardar unos segundos en despertar el enlace) o la
  pulsación lo corrigieron. Sin registros: no se puede saber cuál de estos falló.
- Fallos encontrados y arreglados (revisión independiente, 30-nov):
  - Móvil, `send`: sin reloj en la lista (reconectando el Bluetooth) contaba como enviado y se
    apuntaba en `sent`; ahora devuelve null (sin reloj) y no se da por enviado.
  - Móvil, `push`: un aviso que no llega se reintenta hasta `RETRIES` 5 veces cada `RETRY_MS` 3 s con
    lo que suene entonces (antes esperaba al siguiente cambio o al reenvío de 20 s, que solo va
    sonando y si `hasWatch`, que recuerda «no hay reloj» 30 s). Sin reloj (null), no se reintenta.
  - Móvil: esperas a Wear OS con límite `WEAR_CALL_MS` 5 s (`withTimeoutOrNull`; sin respuesta cuenta
    como fallo). Una colgada paraba el repaso de cada segundo (reenvío y saltos).
  - Reloj, `WatchActivity`: en reposo pregunta cada `AMBIENT_STATE_EVERY_MS` 60 s (antes solo con
    `onUpdateAmbient`, que el reloj puede no llamar); si una pregunta no tiene respuesta, la
    siguiente va a 1 s (`STATE_RETRY_MS`), no a 5 s (`refreshState` devuelve si contestó).
  - Reloj, `PhoneLink.phoneNode`: `getCapability` con límite (colgada, paraba las preguntas).
  - Reloj, `PhoneMirror` («Sesión de música»): la respuesta del play/pausa se publica (`LiveState`,
    icono, sesión), como hace la pantalla de Kalena.
- Sin comprobar. Queda: al abrir Kalena en el reloj se ve lo último que sabía durante el segundo o
  dos que tarda la primera pregunta (cambiarlo sería cambiar el aspecto del reloj; no se toca).
  Si vuelve a pasar: ¿se arregla solo a los pocos segundos de abrir, sin tocar nada?

## En la misma 3.6.10 — El reloj, «sonando» con todo parado (Jorge, 30-nov) · reloj 1.16.3
- Jorge: para la música en el móvil, cierra Kalena, y el reloj «va por libre y sale como que sigue
  reproduciendo aunque no se escuche nada en ningún dispositivo».
- El reloj solo deja de enseñarlo como sonando si le llega un estado parado. Fallos vistos:
  - Móvil, `PlaybackService.onDestroy`: el aviso «parado» (`WearNowPlayingNotifier`) esperaba
    `STOP_AFTER_MS` 4 s y `WearStatePusher.stop()` el respiro de 120 ms y solo si cambió; al cerrar
    Kalena el proceso puede irse antes. Ahora los dos al momento (`atOnce`, `push(0, force = true)`).
  - Móvil, `WearNowPlayingNotifier.send`: esperas a Wear OS sin límite; ahora `WEAR_CALL_MS` 5 s.
  - Si el aviso de la pausa se perdió (ver la sección anterior), nada lo corregía con el móvil cerrado.
- Reloj: `PhoneWatchdog` (WatchSync.kt). Con el móvil sonando llega su estado cada 20 s; si el reloj
  lo enseña sonando y no oye nada en `QUIET_MS` 90 s (un trabajo de WorkManager,
  `PhoneWatchdogWorker`, movido como mucho cada 30 s: un temporizador en memoria moría con el
  proceso del reloj, revisión independiente), pregunta al móvil (Kalena se abre allí para
  contestar: sin nada cargado, parado) y, sin respuesta, lo da por parado. Lo publica por el mismo
  camino que un aviso (`LiveState`, icono de la esfera, «Sesión de música»). Lo alimentan el receptor
  de avisos (`NowPlayingListener`) y `WatchViewModel.apply` (respuestas del móvil).
- Sin comprobar. Con el móvil fuera de alcance pero sonando, el reloj lo enseña parado a los 90-120 s.

## En la misma 3.6.10 — La lista de artistas salta atrás al bajar (Jorge, 30-nov)
- Vídeo de Jorge (tablet, Biblioteca › Artistas): parado en la fila de la J, la cuadrícula salta sola
  a la de la B (Bonnie Tyler…) con las fotos por cargar. Medido fotograma a fotograma: sin gesto, de
  un fotograma al siguiente; justo antes cambian fotos de la fila de la J.
- Causa: un cambio en la biblioteca de Jellyfin (fotos de artista, un escaneo: Jorge reescaneó el
  29-nov) llega por el socket, `LibraryReload.needed` dice recargar y `refreshTick` hacía listas
  paginadas nuevas desde arriba (`getRefreshKey` = null) con solo su primera página (60): la
  cuadrícula se quedaba al final de esa página, la B.
- Arreglo: `PagingReloader` (en ItemsPagingSource.kt) invalida las fuentes que dio
  (`LibraryRepository.songsPager/albumsPager/artistsPager(…, reloader)`, `LibraryViewModel`) en vez de
  hacer listas nuevas. Paging pregunta a la fuente **nueva** `getRefreshKey` con el estado de la
  vieja: sigue siendo null (desde arriba), pero apunta en `ListPlace` (uno por lista, compartido por
  sus fuentes) hasta dónde llegar: lo que se miraba (`anchorPosition`, que es la posición en la
  lista porque siempre empieza arriba) más una página; la recarga lo trae de una vez (como mucho
  `ListPlace.MAX` 3000; más abajo, desde arriba como antes). Así la lista nueva es igual a la vieja
  desde el principio: la cuadrícula de Galaxy (claves por artista) y las filas de Material (por número
  de fila, mismos grupos) se quedan en los mismos. «Aleatorio» (`keepPlace` false): como antes.
  «Recientes» (`recentFirst`): una carga que pasa de la cabecera sigue en la cola en la misma petición
  (`seen` quita los repetidos). Cambiar orden o filtro sigue empezando arriba con una página.
- Revisión independiente (30-nov): la primera versión cargaba desde el sitio con páginas hacia
  arriba; Paging llama a `getRefreshKey` en la fuente nueva (sin los datos de la vieja), y en Material
  las filas por número (7 columnas en tablet) cambiaban de artistas con cada página de arriba.
- Pruebas: `ItemsPagingSourceTest.aReloadReachesWhereTheListWas`. Sin comprobar en la tablet.

## En la misma 3.6.10 — La píldora de Material al deslizar (Jorge, 30-nov)
- Vídeo de Jorge (móvil, Material, píldora «cider»), medido fotograma a fotograma, tres fallos:
  1. La portada se salía del borde de la píldora al deslizar (su capa se movía ×0,8 sin más recorte
     que su forma) y los textos se cortaban en el lado de la portada (`clipToBounds` de su columna y
     de la fila): «enito», «ITO».
  2. Al soltar con cambio de canción, todo se quedaba donde lo dejó el dedo, medio transparente, con
     la píldora medio vacía, hasta que llegaba la canción nueva de golpe.
  3. Al cambiar de canción el botón pasaba a ▶ un momento (`isPlaying` es falso mientras carga).
- Arreglo (solo «cider»; la píldora clásica igual salvo el botón):
  1. Portada y textos se mueven juntos (×1) y se dibujan solo dentro de la píldora (su extremo
     redondeado) y a la izquierda de play: `Modifier.insideRoom` (recorte con `clipPath` en
     coordenadas de raíz: `pillBox` de la píldora, `controlsLeft` de los controles). Los recortes
     rectos de la fila y la columna quedan solo mientras se pliega (`folding`) y en la copia
     (`ghost`).
  2. Al soltar con cambio, sigue saliendo hacia ese lado (`leaving`, 200 ms, emphasized-accelerate,
     hasta el ancho de la píldora); la canción nueva la para y entra como antes.
  3. El botón enseña pausa también mientras carga la siguiente (`isPlaying || playWhenReady &&
     isBuffering`, como `MaterialTransport`), en Material y en el mini de Galaxy/Kalena (fallo sin
     cambio de aspecto: en todos los estilos).
- Sin comprobar: sin compilar ni capturas. Antes de publicar, auditoría del deslizamiento de la
  píldora en móvil y tablet si la CI lo permite; si no, decir a Jorge que no se ha podido ver.

## En la misma 3.6.10 — Menos minutos de GitHub Actions (Rubén, 30-nov)
- Rubén recortó el presupuesto de Actions («optimizar el uso lo máximo»). Medido en el run de la
  3.6.8 (45844263791): 81 min (build 70,7: pruebas 54,1, versión sin firmar 8,6, debug 4,9, reloj
  1,9; release 10,1).
- `android.yml`: solo `workflow_dispatch` (fuera `push` a main, etiquetas y `pull_request`, que
  lanzaban un run entero en cada subida y se cancelaban a mano); `concurrency` por rama con
  `cancel-in-progress`; publicando, el job build no hace el APK debug, la versión sin firmar, el AAB
  ni el reloj (los hace y comprueba el job release); `skip_tests` para publicar sin repetir la
  suite que ya pasó ese mismo código en su rama.
- Pruebas en dos a la vez en GitHub (`maxParallelForks = 2`): probado el 1-dic y **quitado**. Con
  3 GB y con 1,5 GB por tanda la máquina de GitHub se apagó a mitad de la suite (runs 46613627574 y
  46618417070, «The runner has received a shutdown signal», exit 143); la misma suite, en una sola
  tanda con la memoria por defecto, había pasado en esa misma imagen (ubuntu-26.04, run de la 3.6.8).
- Cálculo: comprobar en la rama ~70 min + publicar ~20 min (sin repetir pruebas), frente a ~81 por
  publicar más los runs automáticos de cada subida.
- Procedimiento nuevo en CLAUDE.md §4.

## 3.6.9 — «Quitar imágenes de Apple Music» (Jorge, 26-nov)
- Justice sigue vacío en Kalena (lista y página) tras borrar la caché y reabrir. Vídeo de Jorge: en la app
  de Jellyfin la lista enseña una ilustración (los dos de Justice, estilo GTA), pero **su página no carga
  nunca**, tampoco desde la canción, y el menú ⋮ de su tarjeta no se abre; otros artistas abren bien.
  Escaneo de la biblioteca sin efecto; el registro de Jellyfin no apunta ningún error. Lo que solo tiene
  Justice: ningún álbum propio (solo en una canción de GTA) y las imágenes de Apple que le subió Kalena
  (una de 22 «Justice» antes de la 3.6.6). Kalena no ve su foto porque lo que pide a Jellyfin de ese
  artista (por nombre, sus canciones) falla igual. Sin acceso a su Jellyfin desde aquí.
- Prueba acordada: `ArtistPhotos.removeApplePictures` borra en Jellyfin Primary (no si es foto a mano,
  `CustomArtistPhotos`), Backdrop 0 y Logo (`JellyfinApi.deleteItemImage`, 404 cuenta como quitada),
  olvida lo guardado y marca al artista en `NoApplePictures` (archivo «no_apple_pictures.txt» y
  preferencias del usuario en Jellyfin «kalena-noapple», unidas al arrancar: `NoApplePicturesStore`).
  Marcado: `AppleLooks.artist/knownArtist/peekArtist`, `appleArtistPhoto` y `ArtistPhotos.sync` no dan
  ni suben nada de Apple para él.
- Revisión independiente, arreglado: la lista de otros aparatos se une en cada inicio de sesión (al
  arrancar la sesión aún no está); se quitan todas las fotos anchas (de la última a la primera) y no la
  0 a ciegas; con foto a mano no se toca su foto ancha; lo guardado se olvida solo si Jellyfin borró; la
  página de Galaxy repite la pregunta a Apple al quitar (`appleGone`); la marca va con un candado. Se
  quita también lo que no puso Kalena (este aparato no sabe cuál lo envió): el diálogo lo dice.
- En el menú de la página de artista de los dos estilos, solo administradores (`rememberRemoveApplePictures`,
  con confirmación; icono `delete` / `Icons.Rounded.HideImage`).
- Siguiente: Jorge lo usa en Justice y mira si su página de Jellyfin vuelve a abrir. Si no, la causa es
  el artista sin álbum (solo se arregla en Jellyfin). Sin comprobar en su servidor.

## 3.6.8 — Kalena Connect: el play/pausa solo pausa (Jorge, 26-nov)
- Vídeos de Jorge (móvil y tablet a la vez): en el aparato que enseña lo del otro (`mirror`), cada
  toque al play/pausa traía la música (`bringHere(null)`, lo acordado en la 3.6.5). Jorge: «para elegir
  donde se reproduce solo desde aquí [la hoja de dispositivos] y el play/pause solo cumpla su función».
- `remoteControl.playPause` es siempre `remotePlayPause` (Pause/Unpause en el que suena). Se sigue al
  pausado (`autoFollow` solo cede si otro suena), así que el siguiente toque lo reanuda allí. El que se
  pausa por orden busca la nota del otro (`bringWhatGoesOnElsewhere`); como la última nota es la suya
  (la escribe mientras suena), tras sus intentos la apunta como pausa a mano: no se trae nada.
- Cambiar de aparato: solo la hoja de dispositivos («Esta tablet» / «Este teléfono» → `bringHere`) o
  elegir una canción aquí (`PlayerConnection.play` con `mirror`, sin cambios). El reloj, igual.
- Windows no se toca (no se ha pedido; su Connect va aparte).
- Jorge, 26-nov: «el mensaje blanco que sale quítalo»: fuera los avisos de éxito «Sonando en …» (pasar la
  música a otro, traerla aquí, elegir un Kalena en la hoja); el reproductor ya dice dónde suena. Los de
  fallo («… no respondió», «No se pudo …») y «Sigue donde lo dejaste» se quedan.
- Revisión independiente: sin fallos que lo impidan. Casos raros que siguen como antes: si un tercer
  aparato escribió la nota después de la última del que suena, al pausarlo por orden este se trae la
  de aquel (`bringWhatGoesOnElsewhere`); y si el espejo sale de pantalla con el otro en pausa, se trae
  lo último en pausa (`onStop` → `resumeLast`) y su play suena aquí. Comentarios puestos al día.
- Sin comprobar en aparatos reales: la pausa y reanudación entre el móvil y la tablet de Jorge.

### En la misma 3.6.8: el audio saturado del S26 Ultra
- Jorge: algunas canciones se oyen distorsionadas en un aparato y bien en otro; se repite con la misma
  canción, también con la caché vaciada y Kalena reabierta; sin ecualizador, sin Bluetooth, sin descarga.
- Medido en sus grabaciones con el sonido de dentro (Inner Light, FLAC 16 bits / 44,1 kHz, original sin
  convertir): en el móvil el 17 % de las muestras a fondo de escala (RMS 0,65, espectro casi de ruido con
  el ritmo debajo); en la tablet, la misma canción limpia (RMS 0,1–0,38, picos < 1). La normalización solo
  baja (`Normalization.linear` ≤ 1) y `player.volume` ≤ 1: Kalena no sube nada. Lo que queda distinto
  entre aparatos con el mismo archivo es el decodificador del fabricante.
- `PlayerFactory`: `AudioSoftwareFirst` (`MediaCodecSelector`) pone para FLAC los de Android
  (`c2.android.*`, `OMX.google.*`, `isGoogleDecoder`, `GoogleDecoderTest`) delante del fabricante; el
  resto igual (el AAC de Google aplica su propio ajuste de volumen: revisión). `setEnableDecoderFallback(true)`: si uno no arranca, el siguiente.
- Es la causa más probable, no comprobada: solo se verá en el S26 Ultra de Jorge con Inner Light.

### En la misma 3.6.8: la vista previa de la letra, igual en los dos aparatos
- Capturas de Jorge (Desert Rain, en pausa en 0:21 y en 0:48 en los dos): la letra completa es la misma
  y en la misma línea, pero la vista previa de la tablet no enseñaba la siguiente («This walk of pain»,
  corta). `MaterialLyricsCard` mide las líneas en sp (24 sp de alto) y la caja era de 48 dp: con la letra
  del sistema más grande (escala > 1) la segunda ya no cabía. Ahora la caja suma sus líneas convertidas (`cardRoom`:
  2 × 24 sp, + 20 sp con traducción; 28 sp sin `compact`): a escala 1 mide lo mismo que antes. Una siguiente que no cabe entera en una línea sigue
  sin salir (nunca «…», Rubén, 3-nov): en la tablet «I miss you so much, now I call again» no cabe.
- La desincronización que nota Jorge no se ha podido medir: la letra y la línea son las mismas en los dos;
  en su grabación con sonido la entrada de la voz no se puede separar de la música con fiabilidad.
- Sin comprobar: su escala de letra real en la tablet.

### En la misma 3.6.8: «Sincronizar letra»
- Jorge: la letra va de medio segundo a un segundo adelantada o atrasada según la canción, igual en los
  dos aparatos (la misma letra: sus tiempos no cuadran con su versión del archivo). Pidió que fuera
  automático; explicado que detectar la voz sin un modelo falla en ±0,5 s (medido en su grabación de
  Inner Light), aceptó el ajuste a mano ahora y mirar después elegir la letra que cuadre con el archivo.
- `LyricsOffsets` (en `AppContainer.lyricsOffsets`): ms por canción (negativo: antes, ±10 s), en el
  aparato (`SharedPreferences` «lyrics_offsets») y en Jellyfin, en las preferencias de pantalla del
  usuario «kalena-sync-<canción>» (`CustomPrefs.offsetMs`, como la marca de letra editada), escrito
  1,2 s tras el último toque y leído de nuevo cada 5 min. La letra no se toca: otra versión conserva el ajuste.
- `Lyrics.shifted(ms)`: líneas, palabras/sílabas y coros movidos, nunca antes de 0 (`LyricsSyncTest`).
  Se aplica al final de `rememberLyricsState` y `rememberPreviewLyrics`: todo lo que enseña letra
  (completa, vista previa de Galaxy y Material, Connect) la ve movida; la traducción y lo guardado, no.
- `LyricsSyncSheet`: en el menú de canción de los dos estilos («Sincronizar letra», icono `sync` /
  `Icons.Rounded.Sync`; no en Coche ni radio ni sin letra), con la hoja de cada estilo
  (`MaterialSheet` / `KalenaSheet`): cuánto va, la línea que se canta debajo si suena, «Que salga antes»
  0,5 / 0,1 s, «Que salga después» 0,1 / 0,5 s y «Dejarla como venía».
- Revisión independiente, arreglado: un cambio que no llegó a Jellyfin se perdía al leer de nuevo (ahora
  queda marcado «pendiente» en el aparato y se envía en vez de leer); una lectura empezada antes de un
  cambio ya no lo pisa (`version`); `writing.remove(id, job)`; dos toques rápidos son dos pasos
  (`move`); la línea de la hoja con los colores de la hoja (la vista previa de Galaxy es blanca y la hoja
  clara) y sin pedir traducción (`rememberPreviewLyrics`); las hojas se desplazan; la caja de la letra suma
  cada línea convertida (Android 14 escala la letra grande menos que la pequeña).
- Sin comprobar: cómo se ve la hoja en sus aparatos (sin capturas aún) y el guardado real en su Jellyfin.

## 3.6.7 — Las esquinas de la portada que vuelve a su tarjeta (Jorge, 25-nov)
- Jorge, «Las esquinas siguen mal», capturas y vídeo (Material, móvil, Playlists de una tarjeta por fila,
  RadioFest y ClassicFest, gesto de volver sujeto a mitad). Fotograma a fotograma: en la esquina de la
  portada que vuela, el marco dorado se cortaba y entre la imagen y su tarjeta se veía una media luna de
  la página (su fondo).
- Causa (`MaterialCardPage.cover`): la imagen que viaja (`stand`) se recortaba siempre con la esquina de
  la portada de la página (`heroRadius`, 28 dp en coordenadas de la página), y la ventana con la de la
  tarjeta pasando a la de la portada (`coverRadius`). Con la tarjeta más grande que la portada de la
  página (el móvil: 360 frente a 260), la página va ampliada y esos 28 dp se ven más redondos que la
  ventana y que el marco (dibujado del tamaño de la tarjeta y escalado): el marco perdía la esquina y la
  ventana dejaba ver la página. Con tarjetas pequeñas (las pruebas, 160) era al revés y no se notaba.
- Ahora `standCorner`: la imagen lleva la esquina de la ventana mientras esta está cerrada sobre ella y la
  de la cabecera al abrirse; y el marco de la playlist que viaja se dibuja con `LiveCornerShape`, una
  esquina que se lee al dibujar (la del recorte entre la escala del marco), así que sigue al recorte todo
  el camino. `TravelCornerTest`; `CardCoverShots.aBigPlaylistCardKeepsItsFramesCorners` (tarjeta de 360:
  entrando en diagonal desde la esquina del marco, lo primero es el marco, en cada paso del gesto; exige
  haber encontrado el marco en 8 pasos al menos).
- Primera pasada de pruebas (antes/después con la tarjeta de 360): antes, el marco sin esquinas en todos los
  pasos; después, con marco, pero aún una media luna oscura (el hueco de la tarjeta, su color de espera)
  cerca de la tarjeta: la esquina iba de la de la tarjeta a la de la cabecera según el viaje, y la tarjeta
  viaja alrededor de la imagen hasta que se abre la ventana. Ahora (`cornerShare`), con la tarjeta
  alrededor, la esquina es la de la tarjeta hasta que esta se ha ido (`SHELL_FADE_TO` de la ventana); sin
  ella, por el viaje como antes. La prueba mira también que no haya ese oscuro entre la tarjeta y el marco.
- Revisión independiente: la primera versión dejaba la esquina de la tarjeta a las playlists con marco
  todo el camino; con tarjetas pequeñas (píldoras de Inicio, filas) llegaban a la cabecera con 37–47 dp
  sobre sus 28 y se veía doble marco en las esquinas al cruzarse. Cambiado por el marco que sigue al
  recorte. También: la prueba podía pasar sin encontrar el marco (ahora lo exige) y buscaba en toda la
  pantalla (ahora junto a la imagen).
- Solo Material (`MaterialCardPage`); Galaxy no usa este camino.

## 3.6.6 — Justice: muchos del mismo nombre y una sola canción (25-nov)
- Captura de Jorge: Justice con el círculo vacío en Artistas y su página sin foto. En la biblioteca solo
  tiene «Flower In A Hurricane» (GTA VI, con SZA, Tame Impala…), ningún álbum propio. Apple Music tiene
  22 artistas llamados «Justice» (búsqueda en es y us, desde las pruebas de GitHub); su foto es normal
  (se descargó y se miró: primero se sospechó una imagen transparente y no lo era).
- Dos fallos: (1) la lista (`appleArtistPhoto`) preguntaba solo con los álbumes (ninguno): sin con qué
  distinguir a los 22, nada, y esa respuesta, guardada 2 días con la clave del artista, era la que leía
  su página; (2) la página sí mandaba las canciones, pero `bestOf` las busca entre las 200 que Apple
  lista de cada uno (`lookup`), y la de GTA no estaba entre las del Justice de verdad.
- `AppleLooks.bySongSearch`: si `bestOf` no da ninguno (o, con un solo candidato, no comparte nada),
  se busca cada canción (hasta 3) con el nombre («Flower In A Hurricane Justice», `entity=song`, 25) y
  se toma el candidato cuyo `artistId` sale con una canción de exactamente ese nombre (sin lo de entre
  paréntesis). `appleArtistPhoto` (las tarjetas): sin álbumes propios ya no pregunta con la clave del
  artista (solo por nombre, como antes), así su respuesta vacía no tapa la de su página, que pregunta con
  sus canciones; la tarjeta toma lo que encuentre la página (`knownArtist`).
- Revisión independiente: se descartó pedir las canciones desde cada tarjeta (hasta 500 a Jellyfin y 15
  preguntas a Apple por artista) y cambiar `MATCHING` (volvía a preguntar toda la biblioteca de golpe).
  Por eso lo guardado vacío de Justice caduca solo, en 2 días como mucho (`MISSING_KEEP_MS`).
- Prueba: `AppleAlbumSearchTest.aNamesakeIsToldBySearchingTheirSong` (tres Justice; la canción de un
  remix de otro artista no cuenta; sin canciones, ninguno).

## 3.6.5 — Esquinas del gesto de volver, chincheta y Kalena Connect (Jorge, 25-nov)
- Vídeo de Jorge (RadioFest, Material, «Las esquinas», aclarado: «las del gesto de volver»): la ventana de
  `MaterialCardPage` redondeaba `coverRadius × (1 − open)`, así que al empezar el gesto (open 0,9–1) la
  página encogida tenía 0–4 px de esquina: recta a la vista; solo cerca de la tarjeta se redondeaba.
- `windowRadius(from, screenCorner, open)`: de la esquina de la portada (open 0) a la de la pantalla
  (`screenCornerPx`: `WindowInsets.getRoundedCorner` en Android 12+, si no 28 dp), recta solo en el último
  3 % (`WINDOW_SQUARE_FROM`), donde ya es la página. También en `boxOf` (tarjeta fuera de la pantalla).
  Solo Material (`CardPage` de Kalena/Inmersivo no cambia). `WindowCornerTest`.
- Captura de Jorge (Playlists, ClassicFest fijada): «Pon la chincheta en la parte derecha a la altura del
  texto y que ese espacio se ajuste el tamaño dependiendo del contenido». `CoverCard` con `tint` (las
  tarjetas de color): el nombre solo si va debajo de la portada (antes una línea « » siempre, también con
  el nombre sobre la portada, para la chincheta), y una fila «N canciones» con la chincheta y «descargada»
  a la derecha (`primary`, 16). Las tarjetas de una fila siguen igual de altas: el nombre va sobre o bajo
  la portada en todas a la vez. Sin `tint` (el Material anterior) no cambia. `PinnedCardShots`.

### En la misma 3.6.5: Kalena Connect, el que se calla trae lo del otro
- Vídeos de Jorge (móvil y tablet a la vez, «Fast Emotion»; línea de tiempo leída fotograma a fotograma):
  la tablet le quita la música al móvil (bien, 0:26), Jorge pausa la tablet en 0:54 y le da al play en el
  móvil, que sigue en 0:27, su segundo antiguo. Causa: el `Pause` de la tablet llega al móvil después de su
  aviso (`kalena-ping`), y el aviso se ignora mientras el móvil aún suena (`resumeLast` exige que no suene
  nada); la tablet no vuelve a avisar hasta que pausa, así que el móvil se quedaba con su cola y sin
  `resumedFrom`. (Al pausar la tablet su aviso sí trae su nota, pero solo si llega y el móvil sigue en
  pantalla; el vídeo muestra que no bastó.)
- `pausedByOrderAt` (un `Pause`/`Stop`/`PlayPause` que pausa; se pone a 0 al sonar y al usarlo) y, en la
  rama «pausado» de `publishLast`, si la pausa es de una orden (`BY_ORDER_MS` 5 s): no se escribe la nota y
  se trae la del otro (`bringWhatGoesOnElsewhere`: hasta `BRING_TRIES` 4 lecturas cada 1,5 s hasta que la
  nota sea de otro, solo en pantalla y sin sonar ni manejar otro aparato; fuera del colector, porque traer
  la cola cambia la canción y lo cancelaría). Así `resumedFrom` queda puesto y el play de aquí salta al
  segundo de allí (o al de su última nota) y calla al otro. Si tras los intentos la nota sigue siendo de
  aquí (la pausa la dio quien maneja este aparato desde otro, o la web de Jellyfin), se apunta como una
  pausa a mano (`writeLast` + aviso). Una pausa a mano con la nota de otro aparato no trae nada (como antes:
  no se pisa la cola recién puesta).
- Revisión independiente: encontró que la primera versión traía la música del otro también al pausar a
  mano (pisaba la cola recién puesta) y que una pausa ordenada desde el mando no apuntaba el segundo;
  arreglados. Esquinas: el radio de la pantalla se divide por la escala de la página mientras viaja.
- Windows tiene la misma lógica y no se toca (CLAUDE.md §2); queda anotado por si Rubén lo pide.

### En la misma 3.6.5: fotos de otro artista al cambiar el orden
- Vídeo de Jorge (Material, Biblioteca › Artistas, orden «Recientes»): Justice salía con la foto de Aitana
  (la que estaba antes en ese hueco), luego «J» y luego un círculo vacío; Tame Impala, «TI» un momento.
- `gridRows` / `pagedGridRows` (MaterialLibrary) tienen claves por fila («ar0», «ar1»…): al cambiar el orden la
  fila se queda y la celda cambia de artista con el estado de `Artwork` del anterior. Ahora cada celda va en
  `key(item)`. En `Artwork`, `produceState` de la foto por nombre y de la de Apple Music conservaba su último
  valor mientras volvía a preguntar (las claves solo reinician el productor): ahora van dentro de
  `key(monogram, …)`, así que empiezan en null para cada artista (vale para todos los estilos).
- Sin comprobar: el círculo vacío final de Justice. Su foto de Apple Music es un PNG (`…_cropped.png`) que
  no se ha podido ver desde aquí; si es transparente u oscura lisa, tapa la «J». Preguntado a Jorge.

### En la misma 3.6.5: el que no suena enseña lo que suena en el otro
- Jorge, 16:00: «cuando está Kalena abierta en dos dispositivos a la vez me gustaría que en el que no está
  sonando se viera que se está Reproduciendo, que la letra siga avanzando y lo mismo con la barra de
  progreso». Avisado de que es lo que quitó la 3.5.0 («no que … se "reproduzca" en todos lados»), confirmó
  «Sí, así», y el botón: «Pasa a sonar aquí».
- `forWatchOnly()` (nombre antiguo) es ahora `watchActive || foreground`: en pantalla y sin sonar nada aquí
  se sigue solo (`autoFollow` → `control`, `autoFollowed`) al Kalena que suena: el reproductor muestra el
  suyo (pausa, reloj de posición, letra, «Sonando en …»). Un seguido solo que se pausa cede ante otro que
  suene (`autoFollow` también con `_controlling` en pausa y `autoFollowed`; se llama tras cada lectura).
- `remoteControl.playPause`: siguiendo solo y en pantalla, `bringHere(null)` (la música pasa aquí en su
  segundo y el otro se pausa: `transferHere`); con Kalena cerrada (reloj), manda en el otro como antes.
  Siguiente/anterior, mover la barra y el volumen siguen mandando en el que suena.
- Al salir de la pantalla (`onStop`) sin reloj: se deja de seguir y se trae lo último en pausa
  (`resumeLast`); al abrir ya no se deja de seguir. Si el seguido desaparece (4 lecturas), igual.
- `RemoteControl.mirror` (seguido solo y en pantalla): una canción elegida aquí suena aquí
  (`PlayerConnection.play` no la manda allí; `onLocalStarted` deja de seguir y pausa el otro). Añadir a la
  cola y tocar una de la cola siguen yendo al que suena (es la cola que se ve). El reloj usa
  `togglePlayPauseThere` (`playPauseThere`): su botón pausa donde suena, no trae la música.
- Revisión independiente (8 puntos), arreglados: elegir canción en el espejo sonaba en el otro; el botón del
  reloj traía la música; «Desconectar» duraba solo hasta la siguiente canción (ahora mientras ese aparato
  siga sonando); doble toque con aviso falso (`moveLock`); el espejo volvía un instante tras traer la música
  (`followAgainAt`, `FOLLOW_AGAIN_MS` 6 s); `resumedFrom` se borra en `transferHere`; `control` borra
  `pending`; sin «Sigue donde lo dejaste» si allí aún suena. Queda como decisión: con un mismo usuario en dos
  sitios (dos personas), el play del espejo le quita la música a la otra.

## 3.6.1 — Portadas animadas sin salto y más nítidas (Jorge, 25-nov)
- Jorge mandó «Kalena vs Original» (El Mal Querer): medido fotograma a fotograma, la de Kalena saltaba
  cada 8 s (el corte a ciegas en 8 s no casa con el principio) y se veía más blanda (800 px, calidad baja
  para caber en 4,8 MB). Eligió «Nítida» aunque pese el doble.
- `MotionCovers.encodeCover` (en el companion, probado con un vídeo de prueba): lee hasta
  `MAX_LOOP_SECONDS` 10 s + `BLEND` 12 fotogramas (`MotionFrames.extract` ahora recibe cuántos
  fotogramas, no segundos). Guarda cada fotograma ya comprimido (`Way.stills`) y su firma
  (`signature`, 24×24). `loopCut`: si el vídeo acaba antes, entero y sin fundido (los de Apple ya hacen
  bucle sin costura); si no, el corte `n` entre 6 y 10 s cuyos 12 fotogramas siguientes más se parecen a
  los 12 primeros, y los 12 primeros de la portada son `f[n+j]` con `f[j]` encima al (j+1)/13 (`faded`):
  el último fotograma (`f[n-1]`) pasa a `f[n]` sin salto. La «Miniatura» sigue siendo `f[0]` exacto.
- `SIDE` 1000 (variante 1080 de Apple), `WAYS` 1000/85, 1000/78, 1000/70, 800/80, 800/70, `MAX_BYTES`
  10 MB (base64 ~13,3 MB al subir).
- `Done.v` (`VERSION` 2): lo hecho por la 3.6.0 (`v` nulo, `madeBefore`) se rehace una vez, solo si la
  portada sigue siendo el archivo que escribe Kalena (`madeByKalena`: los primeros 68 bytes, leídos con
  `AnimatedCovers.head`, con VP8X solo «animado», fondo negro en bucle y primer fotograma entero, cuadrado,
  41–42 ms y sin mezclar; otras herramientas escriben otro fondo u otros indicadores), así una puesta a
  mano después no se toca; sin poder leerlo, FAILED (se reintenta). Los `TOO_BIG` de la 3.6.0 se reintentan.
- Un 413 al subir (un proxy delante de Jellyfin con límite menor) se guarda como `TOO_BIG`, no se repite
  cada día.
- `MotionFrames.extract`: pasado el final `FrameExtractor` devuelve otra vez el último fotograma (sus
  pruebas: 200 s pedidos, 17,029 s dados); si el dado queda más de `END_GAP_MS` 70 ms antes del pedido, el
  vídeo terminó. Firmas (`signature`) reducidas a pasos de la mitad para que sean la media y no píxeles sueltos.
- Revisión independiente: encontró lo de la portada a mano de 800 px (se reconocía solo por el tamaño), las de
  600 px de la 3.6.0, el 413 y el final del vídeo; arreglados.

## 3.6.0 — Portadas animadas de Apple Music en Jellyfin (Jorge, 24-nov)
- Jorge: «me refiero a lo de que se busque y se ponga automáticamente», «la puse a mano, y es el mejor
  método»; eligió la opción 1 (como a mano) y «Recortadas a ~8 s» (se acepta el salto al volver a empezar).
- `MotionCovers` (Ajustes › Apple Music y colaboraciones, solo administradores; los dos estilos, es la
  misma pantalla). Por álbum, solo si:
  - se sabe seguro que su portada es quieta (`AnimatedCovers.checkAnimated`: `null` si Jellyfin no
    contesta, y entonces no se toca: nunca se pisa una animada puesta a mano);
  - Apple tiene vídeo (`AppleLooks.albumVideo` con `failed`: sin respuesta de Apple no es «sin vídeo»);
  - el vídeo es cuadrado (`isSquare`, 2 %);
  - su primer fotograma es la misma imagen que la portada (`sameCover`/`CoverMatch`, como el reproductor).
- Una sola lectura del vídeo (`encode`): 8 s a 24 fps (`MotionFrames`); los 24 primeros fotogramas se
  escriben de las cinco maneras de `WAYS` (800 px a calidad 80/70/60, 600 px a 70/60) y sigue solo la
  mejor que cabría entera en el 90 % de 4,8 MB. Menos de 3 s de vídeo: `TOO_SHORT`; nada cabe: `TOO_BIG`.
- Se sube primero el fotograma 0 en JPEG como «Thumb» (Miniatura) y luego el WebP como «Primary»
  (`uploadItemImage`; el base64 se escribe directo en la petición, `Base64Body`); si falla cualquiera, el
  álbum queda para otra vez. Sin bloquear el álbum (como a mano).
- Lo hecho se guarda por servidor en `filesDir/apple-motion-uploads` (`Done`, con la etiqueta de la
  portada): hecho no se repite; ya animada, otra imagen, sin portada, corto o grande, solo si cambia la
  portada; «sin vídeo», al mes o si cambia la portada; los fallos, la próxima vez. La pausa con Apple
  solo cuando se le preguntó; el recuento y «Probar con uno» solo cuentan lo puesto en esa pasada.
- «Probar con uno» (`start(trial = true)`): de los más nuevos a los más viejos hasta poner una, y para.
  «Todos»: la biblioteca entera; al terminar guarda `all-done` y desde entonces `MotionCoversWorker`
  (diario, Wi-Fi y cargando, si «Mantener al día» está encendido) hace los nuevos y los que fallaron
  (`runNew`); si el sistema lo corta, sigue al día siguiente. Una pasada cada vez (`Mutex`).
- `MotionFrames`: lee la lista maestra HLS de Apple y elige la versión H.264 SDR más pequeña de al menos
  800 px (`variants`/`pick`; nada de HEVC ni HDR); `FrameExtractor` de `media3-inspector-frame` 1.11.1
  (nueva dependencia) con descodificador del móvil (`MediaCodecSelector.DEFAULT`: colores bien con
  BT.709), `Presentation` cuadrada recortada, búsqueda exacta, los trozos por la caché de vídeos de
  portada (`motionCache`) y todo en un hilo propio; si un fotograma tarda más de 30 s se cancela; un
  vídeo más corto acaba donde acaba.
- `AnimatedWebp`: cada fotograma se comprime como WebP quieto (`Bitmap.compress`, opaco) y su «VP8 »
  va dentro de un «ANMF» (sin mezclar con el anterior); VP8X con la marca de animación, ANIM con bucle
  infinito; duraciones en ms enteros que suman 8000 (41/42).
- Revisión independiente hecha y arreglada (portada animada a mano pisada si Jellyfin no contestaba,
  fallos de Apple tomados como «sin vídeo», vídeos cortos, seis lecturas del vídeo por álbum, Miniatura
  sin comprobar, recuentos, pasadas a la vez, memoria, servidores).
- Pruebas: `MotionCoversTest` (archivo animado que `AnimatedCovers` reconoce, trozos, duraciones,
  versión elegida, qué se repite). No probado en un móvil: la extracción real de fotogramas del vídeo de
  Apple (Robolectric no descodifica vídeo), el tiempo por álbum y el peso final.

## 3.5.1 — Pulido de la 3.5.0 (vídeos de Jorge del 24-nov, tablet Material)
- `MaterialDetail` (artista): el nombre se va en la primera mitad y el logo entra en la segunda
  (`nameOut` / `logoUp`, `LOGO_SWAP_MS` 360); antes se cruzaban y se leían los dos.
- `ArtistPhotos.freshPhotos`: id → etiqueta de la foto principal recién subida; `Artwork` (con
  iniciales y leída sin foto) la usa (C.C. Catch en «CC» hasta reabrir); si la lista ya trae foto, manda la suya.
- `AppleLooks.artist`: con varios homónimos, el que más álbumes y canciones comparte (`sharedCount`),
  no el primero con alguno (`bestOf`: primero por álbumes, una consulta por candidato; canciones solo si
  empatan); sin álbumes ni canciones y con varios homónimos, ninguno. `MATCHING` 3 (se vuelven a
  emparejar todos poco a poco). Pendiente: si el homónimo equivocado dejó logo o foto ancha en Jellyfin
  y el bueno no tiene, eso se queda (no se borra).
  `ArtistLook.namesakes` (ids distintos); «Revisar la biblioteca» los lista (salvo foto a mano) y sale en Galaxy y Material.
- Mini → reproductor (Material): el mini de verdad se aparta mientras `morph.progress > 0` (asomaba
  junto a la barra en la tablet); la copia del mini dentro de la caja se va al 12 % (`GHOST_GONE`,
  antes 25 %, la carátula que vuela la cruzaba) y el reproductor entra del 8 % al 45 % (antes 20–60 %).

## Windows 1.13.1 — el widget de WindLion es el minirreproductor (Jorge, 1-ene)
- `Main.kt`: con `WidgetLink.connected`, `app.miniShown = true` se deshace: la ventana se minimiza y, 350 ms después, `WidgetLink.raise()` (`{"raise":true}`); WindLion 0.13.1 sube el widget hasta que se cambia de ventana.

## Windows 1.13.0 — Kalena y WindLion como uno solo (Jorge, 1-ene)
- `WindowsMedia.kt`: Kalena publica el panel multimedia de Windows (SMTC) para su propia ventana por el interop de WinRT
  (`ISystemMediaTransportControlsInterop.GetForWindow`, JNA, hilo MTA propio): título, artistas de Kalena (comas), álbum,
  portada 800 px en JPG, estado, línea de tiempo (barra arrastrable), aleatorio y repetir, y sus órdenes (botones,
  posición, aleatorio, repetir) a `Player` (que ya va al dispositivo controlado con Kalena Connect). Si Windows lo
  permite, mpv arranca con `--media-controls=no`; si falla al cogerlo, se le devuelve a mpv. Prueba en Windows:
  `WindowsMediaTest` (ids de las piezas de Windows).
- `WidgetLink.kt`: canal con el widget de WindLion (127.0.0.1, puerto del momento y llave en
  `%LOCALAPPDATA%\Kalena\widget.json`): estilo, color de la portada, favorito, línea de la letra, radio; órdenes
  favorito, letra (abre el reproductor entero) y abrir.
- `IslandApps.kt` + `islandYield` (Ajustes › PC): con WindLion abierto no sale la portada flotante.
- WindLion 0.13.0 (repo de Jorge): el widget usa todo esto (boceto aprobado `docs/bocetos/widget-windlion.html`).

## Windows 1.12.0 — Inicio completo y páginas nuevas de álbum y artista (Rubén, 31-dic; publicada el 31-dic)
Rubén, 31-dic: «Faltan secciones en Inicio de PC…», «Al abrir la letra, la pantalla como que tiembla», «Falta remodelar la pantalla de artistas y álbumes», «La radio no me deja ordenarlas en ajustes»; de los ejemplos, «me gusta más la última imagen con sus animaciones al abrir y cerrar álbumes y artistas» y «en artistas usar el video de Apple Music y el logo… para los artistas que lo tengan».
- **Inicio** (`data/HomeFeed.kt`, `PcState.readHome`, `PcHome`): las secciones del teléfono con sus reglas. Las escuchas de los otros aparatos se leen de Jellyfin (`kalena-listen-*`); si tardan más de 0,9 s, Inicio sale sin «Tu semana» ni «Un día como hoy» y se añaden al llegar. El sorteo usa la misma semilla mientras Kalena esté abierta. Lo apagado, en la preferencia `homeHidden`.
- **Vuelo de la portada** (`ui/pc/PcFlight.kt`): `Modifier.flies` marca las tarjetas y el sitio de la página (`stage`); `AppState.open/back/forward` avisan a `Flights.leave`. Vuela solo desde la tarjeta pulsada (o su texto) y vuelve a la misma: el origen se guarda por posición en el historial. Con menos movimiento no hay vuelo. Una sola imagen se dibuja encima; la página no se recompone en cada fotograma.
- **Álbum** en dos paneles desde 780 dp de página; con menos, la cabecera de antes. **Artista:** `ArtistHero` de alto fijo; si Apple tarda, logo y vídeo entran después con fundido, sin mover nada. Sin foto en Jellyfin, la de Apple Music.
- **El temblor:** la página toma su ancho nuevo de una vez y el panel entra encima (antes las portadas cambiaban de tamaño fotograma a fotograma). **Emisoras:** cada fila con `key`, si no el arrastre se perdía al recolocarse.

## Windows 1.11.5 — Los clics del ratón y los artistas con Apple Music (Rubén, 30-dic; publicada el 30-dic)
**«Al pulsar con el ratón tiene como retraso de respuesta o a veces no hace caso»** (con Kalena de verdad, mpv y un ratón de verdad en
una pantalla virtual; con 1 px de movimiento entre pulsar y soltar, 0 aciertos de cada 6):
- `swallow` (menús, buscador, ventanitas, reproductor entero) consumía también los movimientos y el botón de dentro soltaba el clic.
  Ahora solo pulsaciones y rueda. **Un padre no debe consumir los movimientos si dentro hay botones.**
- `dragToOrder` (cola, playlists; los dos estilos): el arrastre de Compose con ratón empieza a 0,125 dp. `detectMouseDrag`, a 5 dp.
- Los avisos de los botones (`TooltipArea`) eran una ventana que se quedaba el clic: `Tip`/`TipsShown`, solo dibujados.
- `rememberUpdatedState(::play)` no cambia nunca (Compose ve la misma función): «Reproducir» del menú e Intro no hacían nada en las
  listas largas. **No guardar así funciones locales.**
- `Orders`: las órdenes a mpv en su hilo; antes cada una paraba la ventana hasta la respuesta. Descarta lo que ya no sirve (cinco
  «siguiente» abren solo la última) y no oye lo que mpv dice de antes de una orden en camino. `Engine.follow`, `path`, `idle`.
- Al acabarse la cola, reproducir vuelve a abrir la canción (`cold`); lo que sale en pantalla lo dice mpv (`path`).
- Mientras suena: `Main` se rehacía entero con cada segundo (`app.sounding`), la posición llega 4 veces por segundo, y la letra por
  líneas y la barra quieta solo dibujan cuando cambian (`rememberClock(every, matters)`). Sin tarjeta gráfica (`slowScreen`), sin onda.
- Ajustes (`Store`) en memoria y al disco aparte, con reintentos: leer mal el archivo ya no lo deja como recién instalado.
- `PcWindowTest.click` mueve siempre 2 px entre pulsar y soltar: ningún botón puede volver a esto sin que falle una prueba.

**Los artistas con Apple Music:**
- «En PC los artistas no me salen con el vídeo animado ese de Apple Music + la foto»: faltaba. Página de artista en Material
  como la de la tablet: foto ancha, logo y vídeo en bucle (`ArtistHero`). Sin foto ancha, la foto grande con el logo al lado.
- Quién es cada artista lo decide el mismo código del móvil (`AppleLooks`, compartido), con lo marcado en «Quitar imágenes de
  Apple Music» (`kalena-noapple` en Jellyfin). Solo se envían nombres.
- El vídeo se guarda una vez como un solo archivo (`Clips`, hasta 500 MB) y lo lee otro mpv que da las imágenes una a una
  (`Reader`, por una conexión dentro del propio equipo: la salida estándar de Windows era lenta), dibujadas por Kalena.
  Se para minimizada, junto al reloj o bajo el reproductor grande. Se apaga al salir de la página, con «Reducir movimiento» no sale, y se
  quita todo en Ajustes › Ventana, «Artistas con Apple Music».
- Galaxy en Windows sigue igual: que lo decida Jorge.

## Windows 1.11.0 — Material con ventana propia, de PC (Rubén, 29-dic; publicada el 30-dic)
«Actualizar todo Kalena de Windows al Material de ahora», «que sea una interfaz muy de PC, no quiero
otra similar a tablet». Hasta ahora los dos estilos compartían `GalaxyWindow` (23-nov); desde aquí
`KalenaWindow` abre `ui/pc/PcWindow` si el estilo es Material y Galaxy sigue con la suya, sin cambios.
- `ui/pc`: `PcWindow` (barra de título, menú, panel, reproductor), `PcTable` (columnas, selección,
  arrastrar), `PcPages`, `PcSettings`, `PcOver` (cola, letra, reproductor entero, mini, Ctrl K,
  botón derecho, información, nueva playlist), `PcKit` (piezas) y `PcState` (biblioteca leída por
  partes de 500, páginas guardadas, órdenes y teclas; `AppState.pc`).
- `LocalStill`: lo que suena sin el segundo, para que las listas no se redibujen con el tiempo; solo
  la barra de tiempo y la letra leen `LocalPlayerState`.
- Colores del móvil desde la 3.9.0 (`CoverScheme.calm`: grises, y de la portada solo los acentos) y
  Bricolage Grotesque en vez de Google Sans Flex.
- Las teclas pasan por `PcState.key` desde `Main` (después de los campos de texto). Los botones no
  toman el foco: el espacio sigue siendo pausa tras pulsar cualquiera.
- `AppState.open/forward/replace`: historial como un navegador, solo en esta ventana.
- Jellyfin: `DateCreated`, veces, última vez e ids de artistas en `Song`; `songsPart`, `songsBy`,
  `newAlbums`, `artistNamed`, `addToPlaylist`, `removeFromPlaylist`, `createPlaylist`. `Player.remove`.
- Animaciones propias de PC (`PcMotion`, 90-340 ms; ninguna con «Reducir movimiento»): la portada va del
  reproductor a la pantalla completa y vuelve, menús y ventanitas crecen desde su sitio, la marca del menú
  se desliza, las filas van a su sitio al mover o quitar (al ordenar, un fundido corto: moverlas todas se
  leía mal), portada con fundido al cambiar de canción (`SoftCover`).
- Arrastrar: canciones a una playlist del menú (`Carry`), bordes del menú y del panel (`Edge`), la lista
  sigue al llegar al borde (`DragScroll`; lo que hay bajo el ratón lo dice la lista, `DragOrder.under`).
- Ajustes → Ventana (`PcSettings`): tamaño, filas, columnas, abrir con Windows (`StartWithWindows`,
  HKCU…Run con `--en-la-bandeja`), seguir junto al reloj, aviso de canción y atajos (F1). Sonido → Salida:
  `AppState.followOutput` manda a mpv la elegida solo mientras está conectada (mpv no busca otra). En Galaxy no actúan.
- Letra: solo la de Jellyfin (Rubén, 29-dic), por sílabas o palabras si las trae (`Jellyfin.timedLyrics`,
  `PcLyrics`: el relleno solo se redibuja, con un reloj propio entre avisos de mpv). Portadas animadas
  (`Moving`, `MovingCover`): en la página del álbum y en la pantalla completa. Buscar que perdona errores
  (`Names`) y reproducción automática como la del móvil (`Going`, `Skips`; en los dos estilos).
- Compartido con el móvil, un solo archivo para los dos (tarea `phonesOwn`): `Lyrics`, `LrcParser`,
  `SearchIndex`, `KeepGoing`. Cambiarlos en `app` cambia también Windows.
- Letra: lo que guarda Jellyfin no dice quién canta, así que la segunda voz de un dueto no sale a la derecha en Windows.
- Si se desconecta la salida elegida a mitad de canción, `Report.mended` pasa a la de Windows y la canción sigue en su
  segundo. Un salto solo cuenta si lo da el usuario (`Report.skipped`), no al cerrar.
- Versión nueva (Rubén, 29-dic: «que al abrir Kalena te salga una nueva versión y actualizarla sin tener que estar
  buscando el .exe»): `PcUpdate` en vez de la barra. Al abrir (1,5 s) sale la tarjeta con las novedades; «Actualizar»
  descarga, instala y vuelve a abrir (`AppState.updateNow`). Apartada, queda un botón junto al buscador y al terminar
  espera a la persona. Las novedades salen de `desktop/novedades.txt` (primera línea, la versión: hay que ponerlo al
  día en cada una; lo comprueba `PcWindowTest`) y viajan en `kalena-windows.json`. Galaxy sigue con su barra.
- Información como en el móvil (Rubén, 29-dic: «falta lo de Dolby Atmos», «cosas de información que sí tengo en móvil
  y tablet»): `PcQuality` (etiqueta con los logos en la barra, a pantalla completa y en el álbum; «Calidad mixta»;
  «Información» con detalles y archivo), con las mismas reglas del móvil (`AudioQuality.kt`, compartido). Los datos se
  piden solo de lo que se ve (`PcState.askFiles`). En un ordenador Atmos se mezcla en estéreo (`Mpv`) y se dice. En el
  álbum: tipo (Single, EP, Álbum), «Información» y «Más de…».
- Reproductor flotante (Rubén, 29-dic; de cuatro diseños eligió el 3, solo la portada): `PcFloat`, en una ventana sin
  botón en la barra de Windows (`DialogWindow`). Sale con Kalena minimizada o junto al reloj cuando suena música, se
  esconde a pantalla completa (`FullScreen`), recuerda su sitio y se apaga en Ajustes › Ventana. Al cambiar de canción
  enseña el nombre 3,5 s.
- Barra de la canción (Rubén, 30-dic: «no es la de Material»): `PcWave`, la onda del móvil con sus medidas. A pantalla
  completa, los tiempos debajo y la calidad entre los dos, como en el móvil. Quieta en pausa o con otro programa delante.
- Fluidez medida (`KALENA_FPS=1`, `PcWindowTest.howLongEachPictureTakes`): lo de Kalena, 0,2-4 ms por imagen (60 Hz = 16,7);
  al cambiar de página, 15-26 ms solo en la primera. El fondo del reproductor se desenfoca una vez (`Soft`), no en cada
  imagen, y la ventana tapada no se dibuja: pintarlo cuesta un 60 % menos. Aquí pinta el procesador; en un PC, la gráfica.
- «Identificar canción» no está en Windows (haría falta el micrófono): no se enseña.
- Pruebas: `PcWindowTest` (ratón y teclas contra un Jellyfin simulado; capturas `pcr_*`).

## Windows 1.10.3 — carátulas animadas en el panel de Windows (Jorge, 6-dic)
Con la 1.10.2 la carátula salía en el panel de medios de Windows y en la isla de WindLion salvo
en las canciones con carátula animada (el álbum de GTA VI): Jellyfin la sirve en su formato
(animado) y el panel de Windows no la pinta. La dirección que se le pasa al panel pide ahora
`format=Jpg`: Jellyfin la convierte en una imagen fija. Solo esa dirección; Kalena por dentro no
cambia.

## Windows 1.10.2 — publicación de la 1.10.1
La publicación de la 1.10.1 (run 47542532283) recibió un HTTP 500 de GitHub al subir el MSI: el
instalador quedó subido pero `kalena-windows.json` no, y un instalador publicado no se sustituye
nunca. La 1.10.2 es la misma 1.10.1 con otro número, para publicarla limpia.

## Windows 1.10.1 — la carátula en el panel de medios de Windows (Jorge, 5-dic)
Jorge, con su barra WindLion (isla de Kalena) en el Aorus: la isla y el panel de medios de Windows
(el de volumen y Wi-Fi) salían sin carátula. El panel lo rellena mpv (`--media-controls=yes`,
`osdep/win32/smtc.cpp`): título y artista de los metadatos y, como imagen, la primera pista de
imagen con `external-filename` (si es una dirección, `RandomAccessStreamReference.CreateFromUri`).
Kalena no le daba ninguna. Ahora, al empezar cada canción (evento `file-loaded`), se le añade su
portada como pista de imagen (`video-add <url> auto`, asíncrono, por una tercera conexión solo para
eso: una imagen lenta nunca retrasa la canción ni bloquea las órdenes, y las canciones siguen sin
corte). La dirección es la imagen de Jellyfin (300 px, sin token: las imágenes no lo necesitan).
Con `--no-video` nunca se dibuja; solo la usa el panel. Solo en Windows; las emisoras, sin carátula.
`Engine.load/loadAt(…, cover)` con valor por defecto que llama a los de siempre (los motores de
prueba no cambian). Revisión independiente: descartado ponerla como `cover-art-files` al cargar,
porque mpv espera a esa imagen antes de empezar la canción (podía meter cortes entre canciones).
Sin comprobar: el nombre «Aplicación desconocida» del panel (es mpv.exe sin
identidad de app); se verá en el PC de Jorge.

## 3.5.0 y Windows 1.10.0 — Kalena Connect retoma en vez de seguir solo (Jorge, 24-nov)
Jorge, con vídeos de la 3.4.0: «no que ponga una canción y se reproduzca en todos lados»; lo que quiere es
que «cuando abra Kalena salga en el reproductor la canción que estaba escuchando en otro dispositivo y en el
mismo progreso» y «que en todos los dispositivos salga siempre la última canción». Eligió: el otro se calla
al darle al play, quitar todo lo de la app cerrada, y el mando (botón del altavoz) solo a mano.
- **Nota común** `DisplayPreferences/kalena-last` (cliente `kalena`, `CustomPrefs`): `device`, `name`,
  `current`, `ids` (hasta 100 alrededor de la actual), `pos` (ms), `at` (epoch ms del que escribe) y `from`
  (título del contexto, para «Reproduciendo desde»). La escribe el Kalena que suena: 0,7 s tras una canción
  nueva o play, cada 10 s mientras suena y al pausar (no al recuperar la cola al arrancar ni con radio).
  Después avisa a los demás (`kalena-ping`), así que el aviso llega con la nota ya escrita.
- **Retomar** (`KalenaConnect.resumeLast`, Windows `Connect.resumeLast`): al abrir Kalena (Android: proceso
  en primer plano con sesión; Windows: al arrancar y al sacarla de la bandeja) y con un aviso si Kalena está
  abierta, y al «Desconectar», siempre que aquí no suene nada ni se maneje otro aparato (la cola acabada o
  con error cuenta como libre). Se trae si es de otro aparato y no traída ya (`taken_at`); como la nota es
  una sola, la de otro siempre es más nueva que la propia (no se comparan relojes). Windows, que no guarda
  su cola al cerrar, trae también la suya si el reproductor está vacío. Segundo: el del otro aparato si sigue
  sonando (su sesión); si no, el apuntado, sin adivinar más (un PC apagado paró en los últimos 10 s). Al
  final de la cola se apunta 0. Una parada para cargar no cuenta como pausa.
  Android carga la cola en pausa (`setMediaItems` + `prepare`, `playWhenReady = false`); Windows
  `Player.load` (estado «en frío»: el play arranca mpv en ese segundo, `seek` solo mueve la barra).
  `restoreQueue` del servicio no pisa una cola traída mientras resolvía la guardada.
- **El otro se calla:** al empezar a sonar aquí la canción traída (`resumedFrom`: aparato y canción), si allí
  sigue sonando esa misma, aquí salta a su segundo de allí y allí recibe `Pause`. Una pausa que llega así
  no reescribe la nota (al pausar solo se apunta si la nota sigue siendo de este aparato), para que no pise
  la del que suena ahora. `validateRestoredQueue` no toca una cola que cambió mientras consultaba Jellyfin.
- **Fuera:** `ConnectPresenceService`, `ConnectBootReceiver`, el ajuste `connectInBackground`, sus permisos
  (servicio de dispositivo conectado, arranque, batería, red) y la tarjeta remota de `PlaybackService`
  (vuelve a ser el de antes de la 3.4.0). Los canales `kalena_connect` y `kalena_connect_idle` se borran al
  arrancar. `autoFollow` solo queda para el reloj con Kalena cerrada (`forWatchOnly`); al abrir Kalena se
  suelta (`autoFollowed`). Windows: `followOthers` ya no sigue a nadie, solo retoma; la bandeja se queda
  (la música sigue y los demás pueden mandarle música), con su texto de Ajustes al día.

### En la misma 3.5.0: fotos de artistas (vídeos de Jorge del 24-nov, tablet, Material)
- `CardTransform.MaterialCardPage.cover`: con página de artista y tarjeta redonda (`roundArtist`), la
  foto viaja redonda hasta el final aunque la cabecera sea la foto ancha (antes iba a la esquina de la
  cabecera, 0, y se volvía cuadrada); la ventana se abre desde el círculo y la foto de reserva
  (`standRadius`) se redondea igual.
- `MaterialPages` (página de artista): `look` con `forArtist(id)`, como la de Galaxy: una foto cambiada a
  mano no la tapan las de Apple (Omega salía con la foto ancha de otro Omega). `ArtistPhotos.sync`: la
  foto a mano tampoco se reemplaza en Material (antes «en Material prevalece Apple», 11-nov; la norma del
  18-nov la deja igual en los dos estilos).
- Tarjeta alrededor de la portada (`cardShell`, 3.3.3): se desvanece con lo abierta que está la página
  (`open / SHELL_FADE_TO`, 0,25: no asoma bajo la página que se cierra), no con el viaje: con el gesto atrás sostenido a medio camino iba medio
  borrada (fantasma del marco y de «74 canciones») o no estaba.
- Letras (capturas de Jorge, 24-nov: el móvil con la de lrc.red palabra a palabra y la tablet con otra por
  frases cortas): `ONLINE_FORMAT` 9 (todas se vuelven a buscar una vez) y lo que no es por sílabas se
  vuelve a buscar a las 12 h, no a los 3 días (`NOT_FOUND_KEEP_MS`). Cada aparato guarda su propia
  respuesta de internet; si la de Jellyfin no se puede guardar (permiso de letras) o la suya era vieja,
  se quedaban distintas.
- Connect: lo que llega con una orden «Play» va con el contexto «Cola de reproducción» (título nulo),
  como lo enseña el que lo manda, no «Kalena Connect».
- Pendiente de saber: C.C. Catch sale con iniciales en la lista y con foto en su página.

## 3.4.0 — Kalena Connect con Kalena cerrada (Jorge, 23-nov)
- `ConnectPresenceService` (servicio en primer plano `connectedDevice`, permisos `FOREGROUND_SERVICE_CONNECTED_DEVICE`
  + `CHANGE_NETWORK_STATE`): mantiene `KalenaConnect` despierto (`setBackgroundAwake`). Canal
  `kalena_connect_idle` (IMPORTANCE_MIN, desactivable) en espera; al seguir a otro dispositivo, notificación
  `MediaStyle` con `MediaSession` de plataforma (carátula por `ArtworkProvider`, posición cada 3 s), botones
  solo si `controlling != null`; también `wearNowPlaying`. `START_NOT_STICKY`; si Android rechaza
  `startForeground`, se para. Lo arranca `KalenaConnect` con Kalena en pantalla (`connectInBackground` y
  sesión activa) y `ConnectBootReceiver` (BOOT_COMPLETED, MY_PACKAGE_REPLACED; lee el ajuste guardado con
  `SettingsRepository.load()`).
- Aviso entre Kalena: al cambiar la música local (canción o play/pausa, 600 ms después) se manda a las demás
  sesiones Kalena un `DisplayMessage` con `Header = kalena-ping`; al recibirlo, `wake` (canal conflado) corta
  la espera de `watch` y se lee al momento. En segundo plano las lecturas de respaldo son cada 10 s (siguiendo)
  y 30 s (en espera).
- Ajustes: «Seguir con Kalena cerrada», «Permitir las notificaciones» (si faltan), «Que Android no la cierre»
  (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) y «Ocultar la notificación» (ajustes del canal).
- No comprobado en aparatos reales: la pantalla apagada más de 10 min (reposo profundo), Samsung y su ahorro
  de batería, y si Android sube el canal mínimo a bajo por ser de un servicio en primer plano.

## Windows 1.9.0 — Kalena Connect con la ventana cerrada (Jorge, 23-nov)
- `Main.kt`: `Tray` (si `keepInTray`, por defecto activo); cerrar la ventana (también desde la barra propia)
  la oculta; `bringBack` la trae al frente. `SingleInstance`: bloqueo de `kalena.lock` en la carpeta de Kalena;
  una segunda Kalena deja `kalena.show` y se cierra, la primera la mira cada 0,5 s.
- `Connect.kt`: `followOthers` (con nada sonando aquí, sigue al Kalena que suena; 4 s o al momento con un
  aviso; no a los «fantasma», `stale` con `LastPlaybackCheckIn` > 90 s; espera 6 s tras traer la música),
  `disconnect` («Desconectar» en `ConnectItems`), avisos `kalena-ping` al cambiar la música local, y la música
  local que empieza deja de seguir. Los avisos y `kalena-handoff` ya no hacen dejar de seguir.

## Windows 1.8.0 — una distribución para los dos estilos (Jorge, 23-nov)
- `KalenaWindow` dibuja siempre `GalaxyWindow` (con `key(look.galaxy)`: al cambiar de estilo se rehace
  entera); Material solo cambia el aspecto. `AppState`: Inicio es la primera página y las secciones
  arrancan historial igual en los dos; `Main`: barra de título fundida y `GalaxyMini` en los dos.
- Las opciones de Galaxy en los dos (`Screens.kt`, `RadioPages.kt`, `Win11Pages.kt`: sin ramas por estilo).
- Aspecto: `GalaxyAccent`, `GalaxyText`, `GalaxyTextSecondary`, `GalaxyBlack`, `OnAccent` y
  `galaxyGlass` leen `LocalLook` (Material: `primary`, `onSurface`, `onSurfaceVariant`, `surface`,
  `onPrimary`, `surfaceContainerHigh`); `coverCorner(galaxy, material)` para las esquinas; `MaterialAura`
  en lugar de `PageGlowLayer`/`FullPlayerAurora`; pestaña de la barra en píldora `secondaryContainer`;
  play relleno; botones en píldora; `Fluent.override` = Google Sans Flex en Material; `Fluent.accent` →
  `LocalLook.current.highlight` en Ajustes, mini y radio (Galaxy sigue con el color de Windows).
- Las piezas viejas de Material (menú lateral, panel, su reproductor y su mini) quedan sin usar.
- `ScreensRenderTest` dibuja Inicio, Álbumes, Playlists, Artista, Radio, Ajustes, álbum, reproductor y
  mini en los dos estilos.

## 3.3.5 — Lista de Jorge del 23-nov (Leo)
- `LibraryViewModel.playSongsFrom(index, loaded)`: la cola empieza por lo que se ve (`shownFrom`, la lista
  con sus huecos `itemSnapshotList`) y sigue con lo del servidor sin repetir (`joinQueue`); antes se pedía
  la lista otra vez desde `index` y con `RECENT`/`PLAYS`/títulos iguales ese puesto era otra canción
  (`PlayFromTappedTest`).
- `PlayerConnection.play`: con el aleatorio ya puesto se mantiene (`keepShuffle`), la pulsada primero.
- `CardTransform`: `ArtSpot.mark`/`CardOrigin.mark` (la marca de la playlist dibujada en la foto que vuela,
  al tamaño de la tarjeta y escalada); `cardShell()` graba la tarjeta de alrededor (`CoverCard`,
  `MaterialAlbumCard`, cuadrículas con tinte) y `MaterialCardPage` la lleva pegada a la foto, fundiéndose
  hasta el 35 % del viaje; sin sombra sobre la tarjeta (`CardCoverShots.gestureHeldOnAPlaylistCard`).
- `CiderBottomArea` (móvil): el plegado de Galaxy (`CollapsingTabBar`): barra que sube tras el mini, mini
  que baja y se estrecha (`MaterialMiniPlayer(narrow)`), `SectionPill` y `MaterialPlayPill` a los lados;
  560 ms, CubicBezier(0.45, 0, 0.2, 1); también sin mini.
- Reproductor: `MaterialLyricsCard` de Material 72 de alto (18/24, 12 arriba y abajo); la tarjeta (Material)
  y la barra de letra (Galaxy) con el ancho de la carátula sonando (`coverSide`); en el móvil Material la
  carátula sin tope de 360 y a 16 de los lados.

## 3.3.2 — Artistas redondos en las píldoras de Inicio (Rubén, 19-nov)
- `MaterialQuickTile` (Material, `HomeComponents.kt`): la carátula de un artista (`ContextType.ARTIST`) con `CircleShape`,
  el resto sigue con 8 dp, como `QuickTile` de Galaxy. «Artista del día» (`MaterialArtistOfDay`) vuelve a
  `CookieShape` (Rubén: «déjala como estaba, me refería a las que salen arriba al principio»).

## 3.3.1 — Foto ancha del artista sin saltos (Rubén, 19-nov)
- `MaterialArtistPage`: `widePreview` (copia de 640 px) y la grande encima; fundido de 450 ms (`wideFade`), la foto
  de debajo no cambia de sitio hasta acabar el fundido. `AppleLooks.peekArtist` para saber desde el primer
  fotograma lo que ya está en memoria. Prueba `ArtistWideFadeShots` (fotograma a fotograma, sin saltos).
- «Artista del día» de Material en círculo (antes `CookieShape`).
- Mover playlists a mano en Material (MaterialRowDrag.kt): `materialDraggable` guarda el sitio de cada celda y la
  dibuja levantada; `materialDragArea` (en la LazyColumn) lee la pulsación larga y el arrastre en el pase Initial,
  porque las celdas van por posición en filas y se recrean al cambiar de fila. Prueba `MaterialRowDragShots`.
- Sin el cuadro «Nueva playlist» en la lista (Galaxy y Material).

## 3.3.0 — Galaxy y Material con las mismas funciones; tema claro (Leo)
Norma de Jorge (18-nov): solo cambia el aspecto. Lista y estado: `docs/PARIDAD-3.3.0.md`.
- Biblioteca (MaterialLibrary.kt): orden por pestaña (`songSort`/`albumSort`/`artistSort`, `playlistOrder`;
  «A mano» → `MaterialArrangePlaylists`), chips desplazables, `pagedState` (esqueleto/error/vacío), parámetros
  `favorites` y `search`. Ruta `FavoriteSongsRoute`.
- Páginas (MaterialDetail.kt, MaterialPages.kt): `discs`, `badges`, `notice`, `below`, `onRefresh` (RefreshBox),
  `MaterialSortButton`; marcas de favorita/descargada en `CollectionTrackRow`.
- Cola (MaterialQueue.kt): `ModeToggle`, `QueueHeading`, historial, «Vaciar» con `MaterialDialog`, sección
  automática (`context.isAutoplay`), `SwipeToDismissBox`, `customActions` Subir/Bajar/Quitar.
- Letra abierta (MaterialLyricsCard.kt): `state`/`menu`/`showBar`; los controles van en un esquema oscuro.
- Inicio (HomeScreen.kt): `materialHome(sections, favorites…)` sigue `homeSections`; nuevas `HomeSection`
  WEEK, ON_THIS_DAY, ARTIST_OF_DAY, STATIONS (se guardan como ocultas, así que salen encendidas);
  Galaxy las pinta con `galaxyExtraSection`. `MaterialRecapEntry` + `rememberRecapYear` (RecapHomeIcon.kt).
- Tema claro: `LocalMaterialDark`; `CoverScheme.colorScheme(seed, dark)` (SchemeVibrant con `isDark`);
  `rememberCoverColorScheme(…, dark)`; `SonoraTheme` elige `LightSonoraColors` por la luminancia de la
  superficie; `rememberCardTint` lava claro en claro y `onCard(tint)` decide el texto. Pruebas `…_claro`
  (`MaterialShots.lightTheme`, LightThemeShots.kt).
- Galaxy: SearchScreen.kt (recientes, identificadas, `SearchCategoryGrid`, filtros, `GalaxyTopHit`);
  LibraryScreen.kt (`DownloadedTab`, deslizar, `WithCardMenu`/`rememberLibraryActions`, «Favoritas» y
  «Nueva playlist»); `PinMenuItem`; mezcla del artista; `RadioActionsSheet` y «Calidad de audio» (FullPlayer.kt).
  Capturas para Jorge: `GalaxySearchShots`, `GalaxyLibraryShots`, `GalaxyHomeShots` (`MaterialShots.setGalaxy`).

## 3.2.6 — Vídeo de Jorge del 18-nov (Leo)
- `CardTransform.hero()`: la esquina del destino sale de la forma del propio sitio (`cornerOf`) si la página no
  la redondea: el círculo del artista en tablet. `topHero` del artista en tablet: el círculo (62 % de 420, a 42).
- `ArtSpot.itemId` (= `spotId` o el de la foto): la píldora de un álbum con la foto de una canción casa con su álbum.
- Colores: `MaterialPageTheme(cover)` (CoverScheme.kt) envuelve las páginas de MaterialPages.kt con el esquema de su portada (solo con «Según la portada», `LocalCoverFollows`). Tablet con panel: la página es una tarjeta (padding arriba = barra de estado × sideK, esquinas 28 × sideK) sobre fondo oscuro, como Galaxy; se quitó el aura a todo el ancho de la 3.2.5 (`LocalAuraBehind` ya no se da).

## 3.2.5 — Lista de Jorge del 17-nov (Leo)
Lista completa en `docs/FALLOS-3.2.1.md` (con sus capturas en `docs/fallos-321/`).
- «Recientes» de álbumes y artistas: Jellyfin no guarda fecha de escucha en álbumes ni artistas, así que
  `DatePlayed` caía al nombre al revés. `LibraryRepository.recentFirst`: cabeza con los álbumes/artistas de
  las 400 últimas canciones escuchadas (hasta 200), después el resto A→Z (`ItemsPagingSource` quita repetidos).
- Píldoras de Inicio: `HomeCache.recentAlbumItems` pide los álbumes reales; nombre/portada si la canción no los trae.
- Deslizar: `SongSwipe` (SongRow.kt) reutilizable; Material lo usa con `reveal` (`MaterialSongSwipe`).
  No en las canciones del artista (van en un pager horizontal).
- Tarjeta al abrir: `Artwork(spotId=)` / `artSpot` registra tarjetas sin portada; fundido de reserva corto.
- Reproductor: `MaterialTransportSize` (B: 76 alto, 68/112/68); `MaterialPlayerLayout.galaxyLike` (tablet
  completa: columna + `MaterialLyricsPane`), y `unfold`/`panelCentreX` para minimizar como Galaxy.
- Tablet: `CiderBottomArea(sideBySide)` + `TabletBars`; aura a todo el ancho (`LocalAuraBehind`).
- Identificar: `MaterialIdentifyOrb` (MaterialIdentify.kt). Artista: `ArtistHeaderTrial.circle`.
- Vistas sin cristal (`LibItemView`, solo Material); K = la de Galaxy (8,5 %); aura con `animateColorAsState`.
- Pestañas fijas: tarjeta redondeada dibujada detrás (`LibraryTabs`), sin mover las pestañas.

## 3.1.26 — Arreglos de la revisión independiente (15-nov)

- Primera versión con la revisión independiente de `CLAUDE.md` (un agente que no hizo el trabajo lee el diff de 3.1.16–3.1.25 buscando fallos). Arreglado lo que encontró:
  1. `AppleLooks.findAlbum`: guardada en memoria por artista y título (`findalbum:`), solo lo respondido; `albumVideo`, `albumMatch`, `album` y `albumFooter` hacían cada uno su búsqueda (hasta 5 preguntas) y la búsqueda pública de iTunes responde 403/429 hacia las 20 por minuto. Sin artista no se busca. `cached(failed=)` avisa cuando Apple no respondió y no había nada guardado.
  2. `LibraryReport`: con `failed`, un segundo intento tras 5 s (`RETRY_PAUSE_MS`) y, si sigue sin responder, «Álbumes que no se pudieron comprobar» aparte; `sameCover` devuelve `null` si una de las dos imágenes no se pudo leer («no se pudo comparar la portada»), y `AppleMotionCover` no guarda ese caso como «otra imagen»; parar y volver a lanzar ya no borra el estado del nuevo; «……» → «…».
  3. `IdentifyScreen`: la columna centrada de tablet no depende de si está escuchando (el bloque de la fase de prueba se aparta al escuchar y el botón saltaba al centro).
  4. `MaterialMenu`: una sola elección por apertura (`chosen`); `enter` empieza en 0 aunque el menú nazca abierto.
  5. `ArtistPhotos.runAll(WithoutPhoto)`: los logos de Jellyfin que no son de Apple solo en Material (Galaxy como antes, y su texto «Solo los artistas sin foto»); se saltan los artistas que Apple Music ya se sabe que no tienen logo (`knownWithoutLogo`).
- Pruebas: `AppleAlbumSearchTest` (una búsqueda por álbum, Apple sin responder no es «no encontrado», sin artista no se pregunta).
- Visto y sin cambiar (decisión de diseño, se pregunta a Rubén): al volver atrás, la página de debajo entra desde el 50 % mientras la de arriba tarda 200 ms en irse.

## 3.1.25 — Revisión completa de Material (13-nov)

- Rubén, 20:49: «¿hay algo que se pueda hacer para mejorar la aplicación en todos los aspectos sin necesidad de dar tantas órdenes?»; 22:20: «si ayer no viste algo dudo que lo veas hoy»; 22:21–22:22: «yo quiero que lo mires todo todito todo», «me refiero a Material», «todo lo mío».
- **Revisar la biblioteca** (`data/library/LibraryReport`, Ajustes › Biblioteca › Revisar, solo Material): recorre en el móvil todos los álbumes (`AppleLooks.albumMatch`, nuevo, y `albumVideo` + `CoverMatch` como el reproductor), todos los artistas (`AppleLooks.artist`, foto en Jellyfin, `ArtistPhotos.isApplesLogo`) y todas las canciones (`HasLyrics`), y escribe `cache/report/informe-kalena.txt` con lo que no sale: álbumes sin encontrar, encontrados con otro nombre, portadas animadas que no se muestran (sin portada o portada distinta), artistas sin encontrar, sin foto, sin el logo de Apple, sin logo en Apple, canciones sin letra. Se comparte con `FileProvider` (`recap_share_paths.xml`, `report/`). Solo nombres. Lo de Apple queda guardado, así que la segunda pasada es rápida. `AppleLooks` guarda hasta 15000 entradas (`APPLE_CACHE_MAX`; 3000 se quedaban cortas con 4 por álbum).
- **Pruebas de tablet nuevas:** `MaterialShots.tablet` (EXPANDED y capturas «…_tab») con `PageShotsTablet`, `HomeShotsTablet`, `LibraryShotsTablet`, `SearchShotsTablet`, `SettingsShotsTablet`, `RadioShotsTablet`, `DetailShotsTablet`, `ProfileShotsTablet`, `OfflineShotsTablet`, `StatsShotsTablet`. `AppAuditShots.pagesOpenAndClose` (Perfil › Ajustes › Letras y atrás, fotograma a fotograma: parpadeos y que la barra no dé rodeos; el rebote final de un muelle se tolera, 5 %) y `playerMenuOpensAndCloses`, en móvil y tablet. `BarShots.foldingWithMini` fallaba también en main (Compose nunca en reposo con las barras del mini): reloj manual.
- **Arreglos (cada uno visto en las capturas antes y después):**
  1. Ajustes: `MaterialSettingRow` cortaba la explicación a 2 líneas («Tipografía de las letras», «Posición de las letras», «Igualar volumen», «Buscar letras en lrc.red»… acababan en «....»). Entera.
  2. Ajustes en tablet: `MaterialSettingsPage` ponía `widthIn(max = 720)` después de `fillMaxSize`, sin efecto (filas de 1250 dp). Columna de 720 centrada; las páginas de cada apartado (`SettingsCategoryScreen`), 752 centradas solo en Material.
  3. Identificar en tablet sin historial: el botón en la mitad izquierda junto a una columna vacía. Centrado (solo Material).
  4. Perfil en tablet: el título a la izquierda de la pantalla y el contenido en una columna centrada de 640. El título va sobre la columna.
  5. Abrir una página (Material): entraba desde el 30 % del ancho (384 dp en tablet) y la vieja se desvanecía en 300 ms con curva acelerada, así que se leían las dos a la vez del 3.er al 6.º fotograma. Como máximo 120 dp (la de debajo, 48) y «shared axis»: la vieja se va en 90 ms y la nueva entra después (330 ms, 90 de retraso). Volver: la que se va se desvanece en 200 ms (antes 320; se leían las dos del 6.º al 12.º); el encogerse y el desplazamiento siguen igual (y el gesto de atrás).
  6. Menús (⋮, `MaterialMenu`, todos los de Material): abrir animaba un valor 0 → 1 y cerrar 1 → −1, pero la fórmula leía «abriéndose» mientras era positivo, así que al cerrar se desvanecía como una apertura deshecha y al pasar por 0 volvía casi entero (medido: 1 → 0,44 → 0,77 → 0,37 → 0). Ahora abrir (`enter`) y cerrar (`exit`) son dos valores aparte, leídos al dibujar. Rubén, 13-nov, 23:58: «haz el punto 1» (hojas, menús y buscador).
- Pruebas nuevas también: `sheetOpensAndCloses` («Añadir a una playlist» desde el menú del reproductor), `menuEntryCloses`, `searchTyping` (tocar el buscador y escribir letra a letra), en móvil y tablet.
- Visto y bien (sin cambios): el resto de pantallas de móvil y tablet en las capturas. Pendiente de comprobar con datos reales lo que en las pruebas sale vacío (carga de las estadísticas, secciones de Inicio sin contenido).

## 3.1.20 — Logos de Apple Music, barra de la tablet y portadas animadas (13-nov)

- Rubén, 13:13: «actualizarme siempre a los logos de los artistas de Apple Music, no quiero los que use Jellyfin, que algunos no se cambian por los de Apple Music». Dos causas:
  - **Qué se enseña:** `artistLogoUrl` (el de Galaxy, que Material usaba) pone el de Apple si lo hay y si no el de Jellyfin. Así salía el de Jellyfin mientras llegaba el de Apple y, con artistas de los que Apple no tiene logo (o no encuentra), para siempre. Material usa ahora `materialArtistLogo(look, artist, jellyfinIsApples)`: el de Apple; el de Jellyfin solo si es la copia que Kalena subió de Apple (`ArtistPhotos.isApplesLogo`: guardado y con la misma etiqueta, `isOurs`), que es la misma imagen y sale al momento; si no, el nombre. Galaxy no cambia.
  - **Qué se sube:** «Cambiar» en Ajustes, por defecto «Solo los artistas sin foto», no pasaba por los artistas con foto, así que su logo de Jellyfin no se cambiaba hasta la pasada semanal o al abrir su página. Ahora `Who.WithoutPhoto` también incluye a los que tienen un logo que no es de Apple (texto: «Solo los que les falta (foto o logo de Apple)»).
- Pruebas: `MaterialArtistLogoTest`, `ArtistPhotosTest.jellyfinsLogoIsApplesOnlyWhenKalenaSavedIt`.
- **Barra de abajo en tablet (vídeo de Rubén, 20:21: «porque coño se mueven tanto las barras de abajo cuando abres o cierras el reproductor?»):** `MaterialTabletBottom` se centraba en el ancho de la columna, que encogía cada fotograma (`fullWidth - room * sideK()`), mientras la parte del mini (`mix`) iba con su propio muelle; la barra se iba a un lado y volvía. Medido en 1280 dp: «Inicio» 304 → 374 → 304 px (140 px de recorrido para acabar a 0). Ahora la columna tiene el ancho entero, la barra calcula su sitio con el panel cerrado (con el mini) y abierto (centrada en lo que queda) y va en línea recta de uno a otro con `sideK`; `mix` ya no depende del panel y el mini se desvanece donde está (sin colocarse mientras no se ve, para no quitarle toques al panel). Medido: 304 px en los 50 fotogramas de abrir, cerrar y panel ⇄ pantalla completa. Prueba: `AppAuditShots` sigue «Inicio» y falla si el recorrido pasa de lo neto + 8 px.
- **Portadas animadas de Apple Music (Rubén, 20:53: «hay portadas animadas que no salen automáticamente, yo creo que eso no busca del todo bien»):** `albumVideo` buscaba «artista título» en la búsqueda pública de Apple, que da sus 10 mejores apuestas; con artistas de muchas canciones el álbum no estaba entre ellas. Medido con 40 álbumes (tienda de España, 13-nov): 15 no se encontraban (MOTOMAMI, LUX, Un verano sin ti, DeBÍ TiRAR MáS FOToS, MAYHEM, BRAT, ESTRELLA, FERXXOCALIPSIS, Cuarto Azul, Short n' Sweet (Deluxe)…) y uno se tomaba por su single (MAÑANA SERÁ BONITO); salía la portada animada en 12. Ahora `findAlbum`: si la búsqueda no lo da con su nombre exacto, se busca entre todos los álbumes del artista (`lookup?id=<artista>&entity=album&limit=200`, el artista por su nombre exacto en la búsqueda o entre los artistas de Apple); luego lo más parecido de la búsqueda (sin lo que va entre paréntesis); luego por el título solo. Resultado: los 40 encontrados, portada animada en 25 (los otros 15 no la tienen en Apple Music: su página trae `videoArtwork: null`). Lo usan también la portada y el pie del álbum. La clave pasa a `albumvideo3`: lo que no se encontró antes se busca otra vez ya. Prueba: `AppleAlbumSearchTest`.
- **En la página del álbum (Rubén, 20:54: «y quiero que se muevan también en la página del álbum en cuestión»):** `AppleAlbumMotion(key, title, artist, cover)` (lo que usaba el reproductor, `AppleMotionCover`, ahora lo llama) sobre la portada de la cabecera: Material (`MaterialCollectionPage.overCover`) y Kalena (`DetailHero.overCover`, también la cabecera a lo ancho). La misma clave que el reproductor (el id del álbum): se pregunta a Apple una vez. Con las mismas condiciones: «Portadas animadas de Apple Music» (wifi por defecto), sin «Reducir movimiento», no encima de una portada animada propia y solo si es la misma imagen (`CoverMatch`). Galaxy no cambia.
- **Guardadas en el móvil (Rubén, 21:30: «¿y las portadas y miniaturas se guardan en Jellyfin?»; 21:34: «la que tarde menos en cargar y me ahorre los pantallazos de carga al entrar»):** como portada de Jellyfin tendrían que ser WebP animado; medido con Short n' Sweet (vídeo de Apple de 34 s, 768 px, 6,6 MB): 15 MB a 600 px, 9,3 MB a 480 px, 4,9 MB a 480 px y 15 fps (a saltos), y un WebP así cuesta más al móvil que un vídeo (sin descodificador). Así que se guardan en el móvil: `MediaCaches.motionCache` (`cacheDir/apple-motion`, LRU de 600 MB, aparte de las canciones) y `HeroVideo` lee por un `CacheDataSource` (también los vídeos de artista). Las portadas piden siempre la misma versión (`setMaxVideoSize` + `setForceHighestSupportedBitrate`: 768 px en el móvil, 960 en la tablet), para que la guardada sea la que se pide la próxima vez y no una más pequeña elegida mientras arranca la conexión.

## 3.1.15 — Auditoría de animaciones de Material, tablet primero (12/13-nov)

- Rubén, 12-nov, 22:03: «hay que optimizar bien lo de las imágenes y las animaciones en tablet […] como si fueses un cirujano diseñador de animaciones para apps»; 23:04 (vídeo del parpadeo del carrusel): «debes hacer una auditoría de Material y Kalena y solucionar de una vez por todas todos los errores de animaciones, bugs visuales y de funcionalidades»; 13-nov, 01:10: «tablet hay que tomárselo aún más en serio que el móvil».
- **Herramienta:** `ui/FrameAudit` (pruebas). Graba una animación fotograma a fotograma (celdas de 24 px) y marca un parpadeo: una zona de al menos 10 celdas juntas que cambia de golpe, se queda quieta y vuelve de golpe a lo que era, sin que ese color estuviera al lado en el fotograma anterior (eso sería algo moviéndose; se tolera lo que entra por los bordes de la pantalla o de `edgesX`). Validada con cada fallo de abajo: todas las pruebas fallan con el código viejo (980d7abc) y pasan con el arreglo.
- **Pruebas nuevas:** `PlayerSwipeShots`, `PlayerAuditShots` / `PlayerAuditTabletShots` (cambio de canción con botón, anterior y deslizando), `AppAuditShots` / `AppAuditTabletShots` (la app entera con `MainScaffold`; la de tablet en modo «Tablet»: abrir y cerrar el reproductor desde el mini, panel ⇄ pantalla completa, la cola, la letra entera y las pestañas), `CardCoverShots.artistPageScrolls` y `FrameAudit` en todos los vuelos de `CardCoverShots`. Con `-Pshots -Pphoto=<png>` graban con una portada real para los vídeos (sin medir).
- **Arreglos (cada uno medido antes y después):**
  1. Vuelo del artista en tablet: no volaba la foto de la tarjeta (su capa se calculaba antes de colocarse la página y no volvía a leerse: `cover()` lee `progress()` lo primero); volaba la cabecera con el nombre y su sombra. El tamaño crece por el mismo factor cada fotograma (de 22 % el primero a 7–14 %) y la esquina en proporción al tamaño. El fondo difuminado de la cabecera ya no es un `ArtSpot`.
  2. Carrusel del reproductor: el borde de la portada siguiente se veía o no según el signo del arrastre y parpadeaba al volver (vídeo de Rubén, 22:23; apagado 130 ms, encendido 450 ms); ahora su opacidad va con lo que se ha movido.
  3. Cambio de canción: un fotograma sin portada en el centro (y sin título). Los papeles se cambian en el mismo fotograma que la canción, no en un efecto un fotograma después; y las claves de las portadas son únicas (las de un mismo álbum compartían clave y Compose daba la imagen cargada a otra).
  4. Título: el viejo y el nuevo se leían a la vez 150 ms; ahora «shared axis» de Material 3 (300 ms, el viejo se va en el primer 30 %). La tarjeta de la letra hace un fundido al cambiar de canción (se vaciaba de golpe).
  5. Tablet: la portada siguiente se dibujaba encima del título, la barra y los botones al deslizar; el carrusel se recorta a su columna con 24 dp que se desvanecen (capa `Offscreen` con máscara `DstIn`).
  6. Abrir el reproductor desde el mini: un primer fotograma vacío (la ventana no sabía su tamaño ni dónde iba la portada) y, en tablet, la portada aparecía de golpe a tres veces su tamaño. La ventana toma el tamaño de `LocalWindowInfo`; la portada que viaja es un cuadrado escalado que lee su destino al dibujar, y lleva la imagen que ya mostraba el mini (`PlayerMorph.miniPicture`) mientras carga la suya.
  7. Tablet, panel ⇄ pantalla completa: se maquetaba a cada tamaño intermedio y, en cada umbral, todo saltaba (la portada 460 px de golpe, luego 716 → 1020 px). Ahora cada disposición se dibuja a su tamaño (la del panel donde estaba, la de pantalla completa donde acaba), con «fade through» y la portada volando entre sus dos sitios. Y la ventana pasa del color del mini al fondo del reproductor (salía una ventana más clara: vídeo de Rubén de las 01:43).
  8. Tablet: las hojas del reproductor (la cola) suben dentro del panel, de su ancho y con sus esquinas (`LocalSheetAnchor`); antes salían en mitad de la pantalla.
  9. Letra entera: la tarjeta se va en el primer 15 % mientras la ventana crece de ella (se leían sus líneas y las de la letra a la vez).
- **Sin fallos medidos:** cambio de pestañas, bajar y subir la página de artista, subir y bajar la cola, abrir y cerrar la letra, en móvil y tablet.
- **Márgenes en tablet** (Rubén, 13-nov, 10:07: «pon los márgenes si crees que va a estar mejor que antes»): Inicio, Buscar, Biblioteca (y sus secciones) y Radio usaban los 16 dp del móvil; `MainScaffold.MaterialGutter` les añade 8 dp por lado en tablet (24 dp, lo que pide Material 3 para pantallas grandes), así todas sus partes quedan iguales. El buscador, 720 dp como máximo. Las páginas de álbum, artista y lista no (su cabecera llega a los bordes), ni las de columna centrada (Perfil, Canción, Ajustes). En el móvil, las capturas son idénticas píxel a píxel; Galaxy no cambia.
- **Logos y foto de Apple en Jellyfin desde Material** (Rubén, 12-nov, 21:40: «no se cambian los logos de Jellyfin por los de Apple Music»): `MaterialArtistScreen` hace como Galaxy, `artistPhotos.syncOne(artist, look)` con «Sincronizar con Apple Music» y siendo administrador.
- **Portada animada de Apple de otra edición** (Rubén, 13-nov, 10:41: «en la portada de Short 'n Sweet (Deluxe) me pone la portada animada de Short 'n Sweet la normal […] algún filtro para no tener 2 portadas en 1 misma canción»). `AppleLooks.albumVideo` quitaba lo de entre paréntesis a los dos lados y se quedaba con el primer «Short n' Sweet»; la búsqueda de Apple ni siquiera tiene la Deluxe aparte (comprobado, es y us). Ahora `pickAlbum` busca primero la misma edición y, antes de ponerla, `AppleMotionCover` compara el primer fotograma del vídeo (`preview`) con la portada de Jellyfin: `CoverMatch`, colores en 16 × 16 (media de cada celda), diferencia media por canal. Medido con portadas reales (Apple a 128 px contra Deezer a 160): la misma portada 0,4–1,1; ediciones que la conservan (Midnights 3am, Dawn FM Alternate World) 2,0–2,3; otra portada 40,6–73,5 (Short n' Sweet / Deluxe 58,7). Umbral 15. Sin la portada para comparar, no se pone. Clave de caché `albumvideo2` (se vuelve a buscar). Prueba: `CoverMatchTest`.
- **Con 3.1.13 (#328 de Leo):** la clave por carátula del reproductor ya estaba en main; se queda la de esta versión (contada por carátula: la que se ve, la que se va y las vecinas). El fondo difuminado de la cabecera del artista, que #328 dejaba para después, va aquí con su prueba (`LocalArtSpots` a null en ese fondo).

## 3.1.12 — Las colaboraciones en la página del artista (12-nov)

- Rubén, 16:46 (capturas de Swae Lee y rusowsky, tablet): «los artistas que colaboran en canciones de otros artistas no les aparecen las canciones en su página». Causa en Kalena, no en Jellyfin: desde el 11-nov (Jorge), `MaterialArtistScreen` quita de «Canciones» las canciones cuyo primer artista no es el de la página. Un artista que solo colabora se quedaba sin nada.
- Comprobado con un Jellyfin 12.2.0 de prueba (en esta máquina, no el de Rubén), con los separadores de «Separar colaboraciones» (`/ | ; \ ,`): «Post Malone, Swae Lee», «French Montana; Swae Lee» y «KAROL G, Judeline, rusowsky» dan fichas propias de Swae Lee y rusowsky. `ArtistIds` y `Artists` (por nombre) devuelven sus canciones. En cambio, `ContributingArtistIds` no devuelve ningún álbum para un artista que solo colabora, así que el «Aparece en» de Galaxy tampoco los tendría.
- Primero hice una sección aparte, «Colaboraciones», debajo de «Canciones». Rubén, 17:19: «yo no lo quiero como Jorge, así que en Material también ponen el nombre de los colaboradores en la canción». Queda así: `MaterialArtistScreen` pasa a «Canciones» todo `artistSongsNewestFirst`, sin el filtro de primer artista. `SongColumns` (el bloque de columnas de cuatro, sacado a su función) pone debajo de cada título `Song.artistLine`, todos sus artistas con el principal primero, como en Spotify y como el resto de Material (álbum, Buscar, Biblioteca, cola), no el álbum. «Álbumes» deja de filtrar a los que tienen al artista el primero. Galaxy no cambia.
- Prueba: `ArtistFeaturesShots.anArtistWithOnlyFeaturesShowsThem` (un artista que solo colabora: «Canciones» con «Post Malone, Swae Lee», «French Montana, Swae Lee» y «KAROL G, Judeline, Swae Lee»; sin «Colaboraciones» aparte).
- **lrc.red no encontraba las canciones con algo entre paréntesis** (Rubén, 17:55: «¿por qué lo de lrc.red no funciona? Hasta Los Dientes sigue poniéndome la letra que tenía de otro proveedor»). Medido contra el buscador real de lrc.red: «Camila Cabello Hasta los Dientes (feat. María Becerra)» da 0 resultados, con o sin tilde, y «Camila Cabello Hasta los Dientes» da la canción (`USSM12108555`). `OnlineLyrics.lrcRed` buscaba con el título entero, así que fallaba en cualquier canción con «(feat. …)», «(Remastered)» o « - …». Ahora busca con `searchTitles(title)`: primero el título sin eso (`withoutExtras`) y, si no hay coincidencia, el entero; `pickLrcRed` sigue comparando título, artista y duración igual que antes. Con el lrc.red real, las 4 formas probadas del título de Hasta Los Dientes la encuentran (por líneas, 50). `ONLINE_FORMAT` 8 (lo que no había encontrado se vuelve a buscar) y `LyricsUpgrade.RULES` 6 (el repaso arranca otra vez al actualizar). Prueba: `OnlineLyricsTest.lrcRedIsSearchedWithoutWhatIsInBrackets` (un buscador de mentira que, como el real, no da nada con paréntesis o «feat.»).
- **Y en cualquier canción** (Rubén, 18:18: «¿entonces en cualquier contexto ya busca bien las letras en lrc.red?»). Medido con el lrc.red real y 17 canciones de títulos y artistas variados: con el arreglo anterior, 12 encontradas. Otras tres causas, no de lrc.red:
  - **Apóstrofos:** «Dua Lipa Don't Start Now» y «Ariana Grande we can't be friends» no dan nada; sin el apóstrofo, sí.
  - **Artistas en otro alfabeto:** lrc.red tiene «TQG» de «カロルG, شاكيرا» y «Me Porto Bonito» de «バッド・バニー, Chencho Corleone». Con el nombre del artista no sale nada, y aunque saliera, `sameArtist` lo rechazaba.
  - **Otra versión:** «Bohemian Rhapsody - Remastered 2011» (354 s) cogía «Bohemian Rhapsody (Live)» (352 s) en vez de «(Remastered 2011)» (356 s), por ser la de duración más cercana.
- Ahora `searchQueries(artist, title)` busca, por este orden: artista y título sin paréntesis ni apóstrofos, el título solo, y artista con el título entero. `pickLrcRed(hits, title, artists, durationMs, album)` da por buena una canción con el mismo título y duración (±3 s o 3 %) si coincide cualquiera de sus artistas, no solo el principal. Si el artista viene en otro alfabeto (`otherScript`), vale con el mismo álbum entero (`sameAlbum`: «A» no vale por estar dentro de otro nombre) y una duración conocida. Si hay varias, gana el título entero igual, luego la que no es otra versión (`versionWords`: live, remix, acoustic, instrumental…) y luego la duración. Resultado: 16 de 16 de las que lrc.red tiene, y la versión correcta (Bohemian Rhapsody de estudio, por sílabas). «Memories» (The Chainsmokers) no está en lrc.red: se queda la de Jellyfin. Prueba: `OnlineLyricsTest.apostrophesAndArtistsInOtherScripts` (con resultados reales de lrc.red). Más tarde, 7 de 7 canciones del álbum Memories…Do Not Open (The Chainsmokers). En la primera prueba usé «Memories» como canción, y es el nombre del álbum: Rubén lo corrigió.
- **Saber que es la de lrc.red** (Rubén, 18:36: «¿y cómo sé que está usando la de lrc.red?»; 18:38: en la pantalla de la letra, nada). En la canción › «Información» › «Letra» salía `lyrics.source`, y la de lrc.red, una vez guardada en Jellyfin, se lee de allí como «Jellyfin». Marcar el archivo no sirve: con el Jellyfin 12.2.0 de prueba, un LRC subido con `[re:]`, `[by:]`, `[ve:]` y `[au:]` vuelve con `Metadata` vacío. Por eso, `LyricsRepository.sourceOf(song, lyrics)` compara la de Jellyfin con la de lrc.red para esa canción (`onlineFor`, la guardada en el móvil o la de lrc.red) mediante `savedFrom`: las mismas palabras línea a línea, tal cual o como Kalena guarda el archivo, con los coros en una línea aparte. Si coinciden, «fuente: lrc.red (guardada en Jellyfin)». Vale también para las guardadas antes y en cualquier móvil. Pruebas: `UpgradeSongTest.informationSaysLrcRedForTheOnesSavedFromIt` y `OnlineLyricsTest.lrcRedsSavedInJellyfinHaveTheSameWords` (también con coros).

## 3.1.11 — La letra de lrc.red, siempre (12-nov)

- Rubén, 12-nov, 12:24: «las letras ya editadas de antes no se cambian a lrc.red, por ejemplo la de Hasta Los Dientes sigue con otro proveedor». lrc.red la tiene solo por líneas (`USSM12108555`, `lrc:timing="Line"`, comprobado). En 3.1.10 la frenaban dos reglas:
  - Editadas o elegidas (con «Versión de la letra», ya quitada): `redOverEdited` usaba `findRed`, solo por sílabas.
  - Sin editar: `choose` dejaba la de Jellyfin si estaba mejor sincronizada (`found.level >= base`).
- `LyricsRepository.choose`: la de lrc.red (al menos por líneas) sustituye a cualquier otra de la misma canción (`Lyrics.sameSong`), sea cual sea su sincronización, y se guarda en Jellyfin una vez (`savedLevel`). Fuera `found.level >= base` en `red`.
- Editadas: `EditMark.since`. `saveEdited` («Editar letra», «Subir archivo de letra») escribe `"since":"3.1.11"` en la marca de Jellyfin (`kalena-ed-…`, `CustomPrefs`). `redOverEdited` lee la marca: sin `since` (editadas o elegidas antes), `OnlineLyrics.find` (cualquier sincronización); con `since` o si no se puede leer, `findRed` (solo sílabas, como el 11-nov). Si Jellyfin no acepta la de lrc.red, la marca vuelve con su `since`.
- `LyricsUpgrade.RULES` 5: el repaso arranca otra vez solo al abrir tras actualizar.
- Textos: ajustes («… y la pone en lugar de la de Jellyfin. Si lrc.red no la tiene, se queda la de Jellyfin») y «Mejorar todas las letras» («las que edites a mano desde la 3.1.11 solo las cambia la de lrc.red por sílabas»).
- **Biblioteca (Material), pestañas bajo la barra de estado** (vídeo de Rubén, 12-nov, 13:00): la fila de pestañas es un `stickyHeader` de la lista, y la lista empezaba en el borde de la pantalla (solo el título llevaba `statusBarsPadding`), así que al bajar se quedaba en y = 0, bajo la hora, la batería y el wifi. Ahora el `statusBarsPadding` lo lleva la `LazyColumn`: lo que sube desaparece en el borde de la barra y las pestañas se quedan justo debajo. Sin bajar, todo queda igual. Prueba: `LibraryTabsUnderStatusBarShots` (con una barra de estado de 40 dp vía `WindowInsetsCompat`: antes, pestañas a 0 dp; ahora, a 40).
- **La foto no volaba al tocar el nombre** (vídeo de Rubén, 12-nov, 13:30, Buscar «imagine»: Imagine Dragons como resultado principal y otra vez en «Artistas»). `CardTransform.opensFromCard` toma la foto del mismo artista o álbum más cercana al dedo a 96 dp (`TAP_REACH_DP`) o menos; si no hay ninguna, solo valía la única foto de ese elemento en la página (a 288 dp o menos). Con dos fotos y el toque en el nombre del resultado principal (más de 96 dp de su foto pequeña), no elegía ninguna y la página se abría con el fundido. Ahora, entre las dos reglas, vale la foto de la fila del dedo: la más cercana cuya altura abarca el toque, a 384 dp o menos. Medido en el vídeo: abrir desde el círculo volaba (5,43 s); desde el nombre (1,00 s y 7,33 s), salto a negro en 1 fotograma. Prueba: `CardCoverShots.theSameAlbumTwiceTouchedOnItsName` (falla sin el arreglo; también en tablet).
- **Atrás, siempre con vuelo** (Rubén, 14:07: «quiero que siempre que use el gesto ir hacia atrás haga el vuelo si hay una imagen»; en su vídeo, a partir de 7 s, la página abierta sin tarjeta volvía con un fundido). `CardTransform.backIntoCard(leaving, back)`, que ahora usa `MainScaffold.intoCard`: si la página no se abrió desde una tarjeta, adopta como origen la portada más grande de ese álbum, artista o playlist en la página de atrás que esté en pantalla (al menos el 60 %). Esa página ya no está compuesta cuando empieza la vuelta, así que `ArtSpot.lastRect` guarda dónde estaba cada portada y `remove()` las guarda por página (`left`) hasta que la página vuelve (`put`) o se olvida (`forget`). `CardTransform.area` es el área de las páginas (desde `cardTaps`). En `MaterialCardPage`, `standReady` se recalcula con el origen (`remember(origin)`): con el origen adoptado al volver, la foto esperaba 120 ms (medido: 8 fotogramas sin portada). Prueba: `CardCoverShots.backWithTheGestureFliesEvenIfItDidNotOpenFromTheCard` (abre sin toque y vuelve con el gesto: la portada en cada fotograma, sin saltos, aterriza en 232, 420, 56 dp; también en tablet). `theSameAlbumTwiceTouchedOnItsName` vuelve también con el gesto hasta la portada de la fila tocada.
- **Portadas animadas, solo en el álbum y el reproductor** (Rubén, 14:47: «quiero que se mueva solo al entrar en el álbum, o cuando se reproduce una canción de ese álbum»). En Material se movían en tres sitios: la cuadrícula de álbumes de Biblioteca (`coversMove`, desde el 4-nov a petición de Jorge), la cabecera del álbum (`MaterialCollectionPage`) y el reproductor (`MaterialPlayer.CoverBox`). Fuera `coversMove` y `coversPaused` de `MaterialLibrary`: sus celdas ya no piden la animada, y se quedan con lo de siempre en las listas (la «Miniatura» primero, `ArtworkPrefetch.url` → `ArtworkRef.still()`). Así, la imagen que vuela (`ShownPicture`) es la quieta, y la cabecera arranca su animación desde el primer fotograma. Antes, la que volaba podía estar a mitad de su animación y la cabecera empezaba desde el principio: un salto al final del vuelo. La foto animada del artista (su «vídeo») sigue moviéndose en su cabecera. Para Rubén al ponerlas a mano: la «Miniatura» tiene que ser el primer fotograma exacto, con el mismo encuadre.
- **Sin pantallazos al entrar en un álbum con portada animada** (Rubén, 14:49). Medido con `AnimatedHeaderShots`: `MaterialCollectionPage` con una portada que Kalena aún no sabe que es animada (Jellyfin contesta 300 ms después a la pregunta de los primeros bytes, `AnimatedCovers`). La copia pequeña de debajo se pinta oscura y la grande clara, para ver si la grande desaparece alguna vez. Se miden 120 fotogramas (unos 2 s) mientras la cabecera pasa de la grande quieta al archivo animado (pedido sin tamaño). Con todas las pruebas a la vez falló: en el fotograma 1 la grande desaparecía y se veía la copia pequeña (borrosa), el «pantallazo». Arreglo en `Artwork`: `lastStill` guarda la clave en memoria de la última imagen quieta que enseñó, y la petición de la animada la usa de `placeholderMemoryCacheKey`, así que la quieta sigue hasta que llega la animada. Con el arreglo, 2 baterías completas y 3 sueltas sin ese fotograma. Robolectric no avanza la animación: lo que se mide es el cambio de quieta a animada.
- Pruebas (`UpgradeSongTest`, contra un Jellyfin y un lrc.red de mentira): `editedBeforeGetLrcRedsByLine` (el caso de Hasta Los Dientes), `editedSinceOnlyGiveWayToSyllables` y `wordsInJellyfinGetLrcRedsByLine` (Jellyfin palabra a palabra con sus `Cues`, lrc.red por líneas). `OnlineLyricsTest.byLineRatherThanNoLyrics`: la de líneas de lrc.red ahora sí sustituye a la de palabras de Jellyfin. 501 pruebas, 0 fallos.

## 3.1.10 — Letras solo de lrc.red y la portada desde un solo sitio (12-nov)

- **Letras** (Rubén, 12-nov, 02:06: «la que no tenga por sílabas o palabras, pónmelas línea por línea, pero sin letra no se puede quedar una canción»; y 02:20: «solo quiero lrc.red y si no está por sílabas, vas por palabra y si no está tampoco vas línea por línea y ya»; 02:21: «la versión de la letra ya sobra porque solo usaré un proveedor»). Caso: River Lea (Adele). lrc.red la tiene solo por líneas (`lrc:timing="Line"`, isrc GBBKS1500220) y, con la regla del 9-nov (solo sílabas), se quedaba sin letra.
  - `OnlineLyrics.find`: solo `lrcRed` (búsqueda por título y artista, letra TTML por ISRC), con cualquier sincronización: `wanted(l)` es cualquier letra con palabras. lrc.red tiene una versión por canción, así que el orden sílabas > palabras > líneas es el de lo que tenga.
  - Fuera LyricsPlus, Apple Music por PaxSenix (y la búsqueda en iTunes), AMLL TTML DB y sus analizadores y pruebas (`parseLyricsPlus`, `parsePaxSenixApple`, `pickAppleTrack`, `lyricsPlusVariants`, `otherApostrophe`). LRCLIB sigue fuera.
  - `findRed` (lo único que pasa por encima de lo editado a mano) = `find` con `bySyllables(l)` (nivel ≥ `SYLLABLE_LEVEL`).
  - Fuera «Versión de la letra»: `LyricsVersionsSheet`, `LyricsRepository.versions`, `choose(song, lyrics)`, `chooseAutomatic`, `OnlineLyrics.all`, `LyricsVersions` y la entrada de los menús de Galaxy (`SongActions`) y Material (`MaterialSongMenu`). Las letras elegidas antes con ella siguen marcadas como editadas; lrc.red por sílabas pasa por encima, como con las editadas.
  - `LyricsRepository.choose` (Rubén, 02:24: «incluso las que están guardadas ya en Jellyfin y guarde la nueva y lo haga en el orden que te he dicho»): la de lrc.red (al menos por líneas) sustituye a la de Jellyfin y se guarda allí cuando su nivel es igual o mayor; si la de Jellyfin está mejor sincronizada (p. ej. palabra a palabra frente a líneas de lrc.red), se queda la de Jellyfin. Siempre que sea la misma canción (`Lyrics.sameSong`) y una sola vez (`savedLevel`). Sin letra en Jellyfin, se usa y se guarda. Si lrc.red no la tiene, se queda la de Jellyfin.
  - `onlineFor`: lo que no es por sílabas se guarda 3 días (`NOT_FOUND_KEEP_MS`), no 30. Así, cuando lrc.red la tenga por sílabas, se cambia sola. `ONLINE_FORMAT` 7: se vuelve a buscar todo lo guardado antes, salvo lo de lrc.red por sílabas (lo que vino de Apple o LyricsPlus deja paso a lo de lrc.red, o a lo de Jellyfin).
  - `LyricsUpgrade.RULES` 4: «Mejorar todas las letras» repasa la biblioteca otra vez y, desde estas reglas, arranca solo (`load()`: con reglas anteriores, `started = true`, `paused = false` y todo desde cero, también si nunca se pulsó el botón). `KalenaApp` → `LyricsUpgradeWorker.resume` al abrir Kalena lo lanza en primer plano, con Wi-Fi y notificación de progreso; solo hace algo con «Buscar letras», «Guardar en Jellyfin» y permiso para guardar letras. Prueba: `LyricsUpgradeTest.startsByItselfAfterTheUpdate` (y una pausa posterior se respeta).
  - Ajuste: «Buscar letras en lrc.red» (antes «Buscar letras por sílabas en internet»).
  - Pruebas: `OnlineLyricsTest.onlyLrcRed` (no se pregunta a nadie más; sin lrc.red, nada; lrc.red caído, `Failed`), `byLineRatherThanNoLyrics` (River Lea por líneas) y `anyLyricsWithWordsFromTheInternet`. `syllablesAreSavedAsWholeWords` usa ahora un TTML de lrc.red.
- **Portada desde un solo sitio** (vídeo de Rubén, tablet, 11-nov, 18:54). Con el mismo álbum en dos filas de Inicio, al pulsar uno se ocultaban las dos portadas. `CardTransform.hides(spot)` ahora solo oculta el `ArtSpot` más cercano a la tarjeta tocada (`liveSpot`, que también usa `liveOrigin`). Prueba: `CardCoverShots.theSameAlbumTwiceOnlyTheOneTappedHides` (falla con el código anterior).
- **Tablet** (Rubén, 02:37: «¿en tablet está todo bien adaptado?»): `CardCoverTabletShots` pasa todas las pruebas de `CardCoverShots` a 1280 × 800 apaisado con `LayoutClass.EXPANDED`, como la app (`layoutClass`, abierto). Pasan la portada desde un solo sitio, abrir y cerrar álbum y artista y el gesto de atrás. Dos ajustes de la prueba, no de la app: «el artista bajado» comprueba antes que la página de verdad ha bajado, y la foto del artista al final se mide como la de la tablet (entera en su banda, 420 de ancho) y no a lo ancho como en el móvil. 498 pruebas.
- `MaterialScreensShots.updates` espera cualquiera de «Novedades», «Cambios» o «Arreglos»: una versión que solo trae arreglos no tiene «Novedades».

## 3.0.0 — Material tal cual el prototipo (3-nov, segunda pasada)

Rubén (3-nov): «yo lo quería tal cual el artefacto, nunca te he pedido cosas recicladas». Se
compararon las 65 capturas del prototipo (`kalena-material.html`) con capturas de la app y se
rehizo cada pieza que venía de Galaxy:

- Inicio (`MaterialHome.kt`): secciones del prototipo. `HomeDay.week` (5 canciones más oídas en 7
  días, del `ListeningLog`), `HomeDay.onThisDay` (álbum más oído ese día y mes en un año anterior),
  `HomeDay.ofTheDay` (artista del día, fijo durante el día). Pruebas: `HomeDayTest`.
- Minirreproductor (`MaterialMini.kt`), barra (`MaterialBottomBar.kt`), iconos Material Symbols.
- Biblioteca (`MaterialLibrary.kt`), páginas de álbum/playlist/artista (`MaterialDetail.kt`,
  `MaterialPages.kt`, `CardTransform`), hojas, diálogos, menús y avisos (`MaterialOverlays.kt`).
- Reproductor propio (`MaterialPlayer.kt`): `MaterialPlayerOverlay` sustituye a `PlayerOverlay`
  en Material (no en tablet con panel); caja que crece del mini (esquinas 20 → 0, aparece entre
  15 y 55 %), portada que vuela (12 → 36), carrusel de portadas, onda, duración total (no el
  tiempo restante), cola `MaterialQueueSheet` (`MaterialQueue.kt`).
- Letra: tarjeta y pantalla completa (`MaterialLyricsCard.kt`, `MaterialLyricsFull`).
- Radio (`MaterialRadio.kt`): `.rhero` 236 (32 de radio, logo 44, «EN DIRECTO», imagen 132),
  logos 3 por fila con aro y ecualizador, «Descubre más» 84/76, lupa → Buscar. No hay portada de
  lo que suena en la radio: se muestra el logo (lo que el prototipo enseña mientras no la sabe).
- Ajustes (`MaterialSettings.kt`): `MaterialSettingsHome` (grupos del prototipo + «Más» con
  Auriculares y gestos, Descargas y Radio para no perder nada), `MaterialQualityPage`
  (`QUALITY_PAGE`), `MaterialStyleSheet`; `SettingsComponents` dibuja con las piezas del prototipo
  en Material (grupo 24, fila 12 × 16, interruptor 52 × 32, punto de radio, deslizador 16/4 × 40,
  diálogo de opciones).
- Arranque (`MaterialIntro.kt`): galleta de 9 lóbulos (muelle 260/0,55, gira 0,05°/ms), la K a
  los 160 ms, a los 1050 ms (o cuando Inicio está listo) vuela a la cabecera de Inicio
  (muelle 380/0,8), fondo fuera en 380 ms; `ProtoSpring` reproduce el `spring()` del prototipo.
- Transiciones (`AppNavHost`): pestañas 90 ms fuera / 260 ms dentro desde 94 %; páginas desde 30 %
  (420 ms) con la de debajo a −12 % (300 ms), y al volver 380 / 220 ms.
- Capturas: `IntroShots`, `LyricsShots`, `PlayerShots` (+cola), `SettingsShots` (+sonido, calidad,
  letras, estilo), `RadioShots`.

### Arreglos tras el vídeo de Rubén (3-nov, 15:52)

- Volver a Inicio: «Tu semana» y «Un día como hoy» se guardaban en un `remember` de `HomeScreen` y se
  cargaban de nuevo (con una llamada a Jellyfin) al volver; las tarjetas de debajo cambiaban de sitio
  y la página volvía a donde estaba la tarjeta antes. Ahora viven en `HomeViewModel.materialExtras`.
- `CardOrigin`/`ArtSpot` llevan el `monogram` (la imagen que viaja muestra las iniciales, no la K) y
  las formas sin esquinas (galleta de «Artista del día») usan 16 como el prototipo. «Artista del día»
  sin foto registra igualmente su sitio (`ArtworkRef(id, null)`).
- Página de detalle que no sale de una tarjeta: entra con fundido desde 94 % sobre la de debajo, que
  ya no se funde a negro (se veía la página nueva vacía mientras cargaba).
- Gesto de atrás = flecha: `MaterialBackAsArrow` en cada destino (antes de su contenido) registra un
  `BackHandler` que hace `popBackStack()`; gana al `PredictiveBackHandler` del `NavHost` y pierde ante
  los manejadores propios de cada pantalla. Solo en Material.
- `Artwork(iconBehind = false)` para logos de radio: el icono o la K de relleno se quitan cuando la
  imagen ha cargado. `ArtistPhotoByName.photo(name, backdrop = true)` en Material: sin foto principal,
  el fondo del artista (lo que muestra su página).
- `QualityBadge` de Material con `ic_dolby_atmos` y `ic_hires_audio` + resolución (`BadgeShots`).
- `BarIcon` sin el círculo oscuro detrás.


## 3.0.2 — Lista de Rubén del 3-nov (21 puntos)

- Tablet Material: `MaterialPlayerOverlay(panel, full, onToggleFull)` sustituye a `PlayerSidePanel` y al `PlayerOverlay` antiguo. `morph.progress` va de mini (0) a panel (1); `materialFull` (muelle 380/0,8) del panel a pantalla completa. El hueco del panel se mide en un `Box` con `systemBars ∪ displayCutout` (sin el teclado). El reproductor se maqueta al tamaño en que queda abierto y se escala dentro de la caja. `MaterialPlayerScreen` tiene diseño ancho (portada a la izquierda) cuando `maxWidth > maxHeight && ≥ 640 dp`.
- Cabecera de colección: el hueco del título y quién lo ocupan sus textos invisibles con el mismo estilo; antes era fijo y se montaba con letra grande o en tablet. `collectionMeta()` da «N canciones · duración».
- Portada de radio: se usa `LiveCover` de la 3.0.1 de Leo (`container.liveCovers.find(artist, title)`: biblioteca y después iTunes). `rememberRadioCover(live)` la da al reproductor (`RadioStage`: la portada aparece sobre el logo en 700 ms con el logo en un chip de 56), a la tarjeta y al mini. Mi `RadioCovers` con Deezer se quitó al juntar las dos ramas.
- `LyricsTranslator.google()`: un POST a `translate.googleapis.com/translate_a/single` (`client=gtx`, `sl=auto`, `tl=es`) con todas las líneas cantadas; si cambia el número de líneas, va línea a línea (6 a la vez). Gemini queda solo si falla. Pruebas: `GoogleTranslationTest`.
- `Artwork(iconBehind = false)` + fondo liso (`0xFF1C1B1F`) detrás de los logos de radio.
- Tarjeta de letra: los bloques se miden con `TextMeasurer` y entran enteros (la actual hasta 2 líneas, achicando hasta 14 sp), sin `…`. Letra completa: sin `blur` en las líneas siguientes; `KaraokeText(glow = false)` cuando la sincronización es por palabra.
- Página de artista: `heroJellyfinPicture` (cuadrada en móvil, ancha en tablet). En móvil la cabecera mide `ancho / aspecto`, entre 340 y el ancho. En tablet es una franja de 420 con la foto entera sobre ella misma desenfocada. `animate = true` y recorte con `BiasAlignment(0, −0,6)`.
- Gesto de atrás: vuelve el atrás predictivo del `NavHost` (se quita `MaterialBackAsArrow`). Al volver: `fadeOut` + `scaleOut(0,9)` + deslizamiento de 1/12 en 320 ms `FastOutSlowIn`; la de debajo entra desde 96 % y alfa 0,5. Las páginas de tarjeta usan su propio cambio de forma. `BackShots` lo prueba fotograma a fotograma con `dispatchOnBackProgressed`.
- `headerSnapFling`: el `FlingBehavior` de las páginas con cabecera plegable termina en abierto o plegado según dónde caería (`calculateTargetValue`), con muelle 300/1 y la velocidad del dedo. Sustituye a `CollapseSnap` (esperaba 180 ms y volvía a mover la lista). Medido en `PageShots.albumSettles`.
- `ExtraButton(motion)`: círculo «on» con muelle 0,55. Aleatorio: tres vaivenes que se apagan. Repetir: una vuelta de 360° en 520 ms. El icono cambia con escala.
- `MaterialQueueSheet`: `rememberListReorder` y asa `drag_handle` inmediata; `player.move` al soltar.
- `rememberSongMenu` / `SongMenuButton` / `MaterialSongRow` / `songRowClicks` (MaterialSongMenu.kt): menú emergente del prototipo en álbum, playlist (con «Quitar de esta playlist»), artista, Biblioteca, Buscar, «Tu semana» (pulsación larga) y el ⋮ del reproductor (más Temporizador y Calidad).
- Hojas Material: `MaterialAddToPlaylist`, `MaterialSleepTimer` (MaterialSheets.kt), la calidad en `QualitySheet` y `MaterialEqualizer` con chips y bandas verticales.
- DevicePicker sin cabecera en Material; sin aviso al poner la mezcla de un artista.

## 3.0.6 — Letra, logos de artistas, editar letras y gesto de atrás hacia la tarjeta (Rubén, 4/5-nov)

- Letra (medido en `LyricsMotionShots`: letra por palabras y el reloj del reproductor avanzando 16 ms por fotograma; píxeles iluminados y grises en cada fotograma):
  - Tarjeta: era texto plano (iluminado constante, 2598, toda la línea) y en cada cambio `a1/a2.snapTo(0)` la dejaba en blanco 3 fotogramas, legible 260 ms después. Ahora `KaraokeText` con la voz leída en cada fotograma, y `AnimatedContent`: a la línea siguiente todo sube lo que medían la línea cantada y su traducción (`slideIn/Out` 420 ms emphasized-decelerate, solo lo viejo se funde, `clipToBounds`); a un salto, fundido. El texto nunca baja del 89 % (antes 5 %).
  - Letra completa: la línea nueva hacía `tween(400)` de 0,35 a 1 bajo el gris del karaoke (más oscura que las demás 150 ms, −25 % de gris); ahora la actual por palabras está entera al instante (`snap` y `wordNow` leído al dibujar: si no, salía un fotograma tarde) y su gris es el de las líneas por venir (0,35). La cantada se apaga en 300 ms.
  - Las dos comprobaban la línea cada 100/120 ms; ahora en cada fotograma.
  - Ojo al medir: dos `captureToImage` en el mismo fotograma pintan la línea de karaoke entera iluminada en la segunda (solo en la prueba).

- `rememberSongMenu` (MaterialSongMenu.kt) recupera lo que tenía `SongActions`: «Versión de la letra» (`onlineLyrics && showLyrics`), «Editar letra» (`canManageLyrics`) y «Editar canción» (`isAdministrator`), ninguna en Coche; abren `LyricsVersionsSheet`, `LyricsEditDialog` y `SongEditDialog`. Iconos `swap_horiz`, `lyrics` y `edit`, comprobados en el GSUB de la fuente.

- Logos: `MaterialArtistPage(logo)` nunca se llamaba con logo (solo `ArtistHero` de Inmersivo lo usaba), y `ArtistLook` solo se pedía con vídeo (tablet o «Vídeo del artista en el móvil»). Ahora `MaterialArtistScreen` pide siempre `appleLooks.artist` y pasa `artistLogoUrl(ar, look)` (Apple Music, si no Jellyfin). El logo (hasta 72 % del ancho, 72 dp; 96 en tablet; `ContentScale.Fit` abajo) se apoya donde empieza el nombre y se funde en el primer 35 % del plegado; el nombre entra entre el 25 y el 60 %. Sin logo o si falla, el nombre como siempre. `PageShots.artist` con un logo PNG transparente.

- Síntoma (grabación a 120 fps): al empezar el gesto de atrás en un álbum abierto desde una tarjeta de Inicio, la página desaparecía en un solo fotograma; al cancelar, volvía de golpe.
- Causa: `CardPage` (Material) cerraba con el muelle del prototipo (0,8 / 380). El gesto predictivo reproduce la transición según su avance, repartido sobre la duración total del muelle, y el muelle hace casi todo su recorrido en el primer cuarto: con un 30 % del gesto, la página ya estaba en la tarjeta (ancho 0,09 de la pantalla).
- Arreglo: al volver, `tween(CARD_CLOSE_MS, FollowEasing)`, con `FollowEasing = CubicBezier(0,3; 0,3; 0,5; 1)` (casi uno a uno con el dedo y final suave). El muelle se queda para abrir y para crecer al cancelar.
- `CardBackShots` (navigation): el NavHost con las mismas transiciones que la app, `CardPage` real y el dedo avanzando un 2 % cada 16 ms. Mide el ancho de la página en cada fotograma: ninguno pierde más de un 6 %, al 20 % del gesto sigue por encima del 70 % y 100 ms después de cancelar ya ha crecido. Con el muelle falla (ancho 0,32 → 0,09 en un paso; 150 ms parada en la tarjeta al cancelar).

## 3.0.7 — Lista de Jorge del 8-nov y vídeos (Leo, 8/9-nov; Windows 1.6.2)

PR #199–#220 de Leo, fusionados en `leo/publicar-3.0.7` (#204 antes de #214, que se apoya en él).

- Entradas (#211): `SplashTint` llama a `setSplashScreenTheme` (Android 13+) con un tema por paleta (`kalena_splash_*`, `<bitmap>` teñido sobre `kalena_splash_mask`); el icono de la pantalla de inicio no cambia. Galaxy: la aurora recorre la pantalla, sin sombra bajo la K. Material: el final abre la galleta y se funde, sin buscar la posición de la K de Inicio.
- Shazam (#209): `ShazamSignature` (16 kHz, Hanning 2048, FFT cada 128 muestras, picos por bandas, formato binario con CRC32, probado en `ShazamSignatureTest`) y `ShazamRecognitionProvider` contra `amp.shazam.com/discovery/v5`.
- Material: barra (#202) sin etiquetas, iconos del tamaño de Galaxy, sin cristal, 64 de alto, margen de 8 en el móvil (también Galaxy); reproductor que crece desde el mini sólido (#213); letra bajo la carátula (#205); menú de playlist y marcas ✓/✓✓/número con `PlaylistMembership` (#203); `MaterialPlaylistMark` (#220): marco claro y K en `CookieShape` desde 80 dp, con el color vivo de la portada en OKLCH, dibujado por `Artwork` cuando hay `mark` y el estilo es Material; carátulas vecinas precargadas (#217).
- Portadas (#204): capa de debajo solo de caché (`networkCachePolicy(DISABLED)`); la página de artista (#214) se apoya en ella para no enseñar recuadro negro ni inicial con foto.
- Galaxy: carrusel con fundido, tween de 240 ms y plan B a los 3 s (#218); ondas que crecen con lo reproducido, velocidad 0,21 (#219); radio con carátulas (#199).
- Barra compactada (#208): `compactLeft` (null = página actual; si no, sección fija). Ajustes → Biblioteca (#210). Biblioteca conserva la pestaña (#216) y línea de pestañas a todo lo ancho en tablet (#215). Accesos rápidos (#212). Sin traducción de letras (#200; queda el diálogo de la clave sin uso).
- Windows 1.6.2 (#207): radio como en la tablet, `GalaxyBar` flotante, logo K, `galaxyTabs` y `libraryHidden` en `Store`.

## 3.0.10 — La portada viaja; lrc.red, solo sílabas y la raya del artista (Rubén, 9-nov)

- (Iba a ser la 3.0.9; Leo publicó la suya antes, sin esto: se juntó encima.) Con su arreglo del vídeo de Jorge (página desplazada: la foto volaba hasta la tarjeta) llevado también a la portada que viaja: sin portada a la vista (menos del 30 % de ella en pantalla, o ninguna colocada en una página ya abierta) se usa el respaldo, decidido al empezar (`coverWay`). El respaldo ya no pone la imagen de la tarjeta en la caja: la página entera (fondo incluido) se desvanece mientras encoge y la tarjeta, sin ocultar, se ve aparecer. `CardCoverShots.artistScrolledDownDoesNotFly`.

- Apertura desde una tarjeta en Material (vídeo de Rubén y dos maquetas suyas aprobadas: «la ventana se va haciendo más pequeña o más grande desde la portada», «sin cambiar la animación en mitad por la imagen de la portada»). `MaterialCardPage` (CardTransform.kt) ya no escala la página dentro de una caja con la imagen de la tarjeta encima: la página no se mueve; se recorta (`graphicsLayer` con `BoxShape`) desde toda la pantalla hasta su portada (`heroSpot`, la mayor de ese elemento en la página, con su esquina por `LocalHeroCorner`) y todo se lleva para que esa portada caiga en la tarjeta (`returnRectIn`). Dos partes solapadas sobre `p` lineal en el tiempo (`MATERIAL_OPEN_MS` = `MATERIAL_CLOSE_MS` = 500): viaje 0–0,6, ventana 0,35–1, cada una con `ease01` (cúbica con pendiente 0,6 en los extremos y 1,2 en medio).
- Artista: la foto ancha se recorta a la forma de la tarjeta (cuadrado, 20 % desde arriba) y la esquina va al círculo. Página que aún carga: la portada donde siempre está (`COLLECTION_COVER_DP` 260 a `COLLECTION_COVER_TOP_DP` 60 bajo la barra; artista: foto a lo ancho), las mismas constantes que usa `MaterialCollectionPage`.
- La imagen que viaja es la de la tarjeta (ya cargada, `stand`) y cede a la de la página según se abre la ventana. La tarjeta no se dibuja mientras (`CardTransform.travelling`, `drawWithContent` en `artSpot`), solo cuando la imagen que viaja ya se ha pintado (`onPicture`, o 120 ms) y la página sabe dónde está (`placed`): sin eso, un fotograma sin portada (la capa se calcula al colocarla, antes de `onGloballyPositioned`). Sombra de 12 dp mientras va sola y fondo oscurecido un 32 % mientras la ventana es grande.
- Gesto soltado a mitad: la vuelta de la librería de navegación (tween sobre la fracción) se quedaba quieta 100 ms y luego movía la portada un cuarto de pantalla en un fotograma; lo mostrado sigue a la transición a lo sumo 3,5 % por fotograma (`MAX_STEP_PER_16MS`), y la página no se da por abierta hasta alcanzarla.
- Respaldo (tarjeta fuera de pantalla o página desconocida): la caja de antes (`boxMorph`).
- `CardCoverShots` (navegación real, página de álbum y de artista reales, portada verde): en cada fotograma, la portada está, nunca hay dos, se mueve < 11 % de la pantalla y cambia < 12 % de su mayor tamaño. Medido: abrir y cerrar 4,4 % como mucho, gesto 2,7 %, cancelar 4,8 %. `CardBackShots`: al cancelar crece desde el primer fotograma y sin pararse.

- Medido el 9-nov: LyricsPlus caído (HTTP 530, Cloudflare 1033) y PaxSenix saturado (503); con SUPERESTRELLA (Aitana), DESPECHÁ (ROSALÍA) y Blinding Lights, Kalena bajaba a KuGou o LRCLIB. lrc.red las tiene las tres en TTML por sílabas (`parseTtml`: nivel 3; 39, 56 y 35 líneas; voces de fondo en dos).
- `OnlineLyrics.lrcRed`: `GET https://lrc.red/search.json?q={artista} {título}` → `pickLrcRed` (mismo título, artista y duración ± 3 s; título exacto antes que «contiene», p. ej. un remix; después la duración más cercana) → `GET https://lrc.red/s/{isrc}.ttml` → `parseTtml(…, "lrc.red")`. Las traducciones de la cabecera no entran como líneas.
- En `find` se lanza en paralelo con LyricsPlus (`async`) y se compara con `Lyrics.preference` (nivel primero; Apple solo gana a igual nivel). En `all` («Versión de la letra») sale como «lrc.red».
- Condiciones de lrc.red (https://lrc.red/api): User-Agent con la app, un enlace y un email (`LRC_RED_AGENT`, con el Gmail de Rubén por su OK del 9-nov), y citar la fuente donde se muestra (la fuente de la letra sale en Información y en «Versión de la letra»).
- `ONLINE_FORMAT` 5: lo guardado en formato 4 se vuelve a buscar salvo que ya fuera por sílabas; lo editado o elegido a mano (`edited`) nunca.
- Solo por sílabas (Rubén, 9-nov: «las fuentes que sean palabra por palabra y línea por línea fuera»; elegido «Solo sílabas, Jellyfin de respaldo»): fuera `kugou`, `lrcLib`, `decodeKrc`, `parseKrc` y sus pruebas; `OnlineLyrics.wanted(l)` = nivel ≥ `SYLLABLE_LEVEL`, aplicado en `find` y en `all`. La letra de Jellyfin sigue siendo la base de `LyricsRepository`. Ajuste: «Buscar letras por sílabas en internet».
- Página de artista (vídeo de Rubén, 9-nov): línea clara entre la foto o vídeo y el fondo. Medida en el vídeo: va con la cabecera (a 0,45 de la lista), no con la lista. En `PageShots.artistEdge` (pliegue de 10 en 10 dp) salía en los pliegues impares (fila 44 sobre 20): el `translationY` fraccionario dejaba el borde entre dos píxeles. Ahora el borde inferior ya escalado cae en un píxel entero (`round(bottom) − (h/2 + s·h/2)`); sin línea en los 31 pliegues. El degradado no cambia.
- No se añadieron: NetEase (de las tres, solo Blinding Lights palabra a palabra), BetterLyrics/Unison (clave exclusiva de su extensión), Spotify y Musixmatch (token de cuenta), YouTube (sin vídeo), Genius/Megalobiz (sin mejor sincronización).
- Pruebas: `OnlineLyricsTest.lrcRedPicksTheSameSong`, `lrcRedTtmlBySyllables`, `lrcRedIsToldWhoAsks` (datos inventados).

## 3.0.8 — Revisión de fallos de Jorge (Leo, 9-nov)

PR #222–#224 y #226–#230 de Leo, fusionados en `leo/publicar-3.0.8`. El #225 de Rubén (lrc.red) queda fuera, esperando su OK; saldrá como 3.0.9.

- `ListReorder` (#222): tras un intercambio espera a que la fila salga en su sitio nuevo (o 200 ms) antes de otro; un segundo evento del dedo con el diseño viejo deshacía el intercambio.
- Material: copia fantasma del mini en la caja que crece (#223); tarjeta de la letra sin etiqueta, 90 de alto (#224); la letra completa se funde con la tarjeta en su último tercio y las `CoverBox` del carrusel van con `key` de su carátula (#228).
- Entradas (#226): `systemIconSize` × 1,51 (Android dibuja el logo 1,5 veces su vista; medido 314 / 208 px en Samsung); 8 tonos claros `Theme.Kalena.Splash.*Soft`, elegidos en OKLab; Material sigue `onPrimaryContainer`; su fondo va del de Android a surface en 320 ms.
- Artista en Material (#227): `ArtistLook.wide` en tablet; la forma de la foto se lee de la copia pequeña y se recuerda (`KNOWN_PHOTO_SHAPES`).
- Letras (#229): `LyricsMemory` (24) y `PrefetchLyrics` de la siguiente y la anterior.
- Radio (#230): `LiveCover` solo recuerda respuestas (un fallo se reintenta a los 3 s), `closeTitle` y el orden «Canción - Artista».

## 3.0.9 — Más fallos de Jorge (Leo, 9-nov noche)

PR #232, #234–#239 y #241 de Leo, fusionados en `leo/publicar-3.0.9`. El #225 de Rubén (lrc.red) sigue fuera, esperando su OK; saldrá como 3.0.10.

- Artista en Material (#232): `AppleVideo.preview` primero (el vídeo se funde sobre él), si no `look.wide`/`look.header` cuando es ≥ 1,5 : 1; recorte -0,2 (`HeroVideo(keepTop)`).
- `MaterialPlaylistMark` (#234): K al 11 % arriba a la derecha; el marco es un trazo sobre el contorno de la forma recortado a ella; la cabecera pasa sus esquinas reales; sin ⋮ en las tarjetas de playlist (menú con pulsación larga). Galaxy `CoverMark`: K al 11 % (mín. 22 dp) desde 80 dp.
- `Artwork` (#235): la capa de debajo de #204 nunca salía (`still()` nunca es null); ahora usa la «Miniatura» o la portada, también artistas sin `tag` y portadas animadas.
- Ondas de Galaxy (#236): crestas 2,0/1,6/2,5, envolvente `0,3 + 0,7·colina` (máx. 57 %), subida ≥ 1/6, `WAVE_MOUND` 0,25, velocidad 0,19.
- `ArtistPhotoWarmer` (#237): fotos de artistas a la caché de disco (400 px), una vez por ejecución, sin datos móviles.
- Cola de Material (#238): la fila sujeta sin animación de colocación (se sumaba al desplazamiento del dedo), las demás sin fundidos; fondo `surfaceContainerHighest`.
- Inicio (#239): fuera `HomeSection.MOODS`, `HomeFeed.moods`, su sección del reloj y su crédito; no se piden géneros para el Inicio.
- Volver (#241): `CardTransform` no hace volar la foto de la cabecera si está casi fuera de pantalla o ya no compuesta en una página abierta del todo.

## 3.1.0 — Estadísticas de escucha (Rubén, 10-nov)

- Petición: «Lo de tu noviembre en Kalena no me convence, me gustaría algo así como las estadísticas de escucha de Spotify pero con diseños de Material y Galaxy… y traduce bien lo que está en inglés». Respuestas: periodo «Semana, mes y año»; tarjetas de amigos «Quitarlas»; acceso «En el perfil»; Galaxy «Sí, hazla tú también»; después (12:29): «mejor quita el de Galaxy y que lo haga Leo»: la de Galaxy no entra en la 3.1.0. Referencia: su vídeo de Spotify (Estadísticas: minutos, artista y canción top con ▲ puestos, «Últimas semanas»; cada tarjeta abre su lista).
- Datos (`data/recap/ListeningStats.kt`): `StatsPeriod` (semana de lunes a domingo, mes, año; `range` «9–15 nov», «26 oct – 1 nov», «28 dic – 3 ene 2027», «noviembre de 2026»; `title` «Esta semana», «La semana pasada»…; `inSentence`). `ListeningStats.compute`: minutos (todas las escuchas), reproducciones, partes (días o meses), top 10 de canciones, artistas y álbumes con la regla de Recap (30 s o media canción), orden por reproducciones, minutos y nombre, y `Move` contra el periodo anterior (nulo si el anterior no tuvo escuchas: nada de «Nuevo» en todo). `earlier`: un solo agrupado por periodo (no una pasada por periodo). Cuentas `songCount`, `artistCount`, `albumCount`; `busiest`.
- `ListeningHistory` (AppContainer `listeningHistory`): primero las escuchas de este dispositivo (al momento), luego las de todos (`ListeningLogSync.year` por año desde 2025), en memoria 5 min y por usuario. «Sumando lo escuchado en tus otros dispositivos…» mientras tanto.
- Navegación: `StatsRoute(kind, start)` (start nulo: el periodo actual con Semana · Mes · Año) y `StatsListRoute(section, kind, start)`; ni una ni otra de un solo ejemplar (un periodo anterior o una lista se apila sobre la página de la que sale). Son páginas (`isPage`), con barra y mini.
- Pantallas una sola vez (`ui/stats/StatsScreens.kt`) y cada estilo las viste con su `StatsLook` (`statsLook()` en MainScaffold; hoy solo Material): `MaterialStatsLook` (superficie contenedor con 24 de esquina, Google Sans Flex, colores de lo que suena, grupo de botones conectados de Expressive). **Para Leo (Galaxy):** un `GalaxyStatsLook` (colores, letras, `Page`, `Card`, `Choice`, `Icon`), devolverlo en `statsLook()` cuando no es Material, y en `ProfileScreen` quitar «Tu mes en Kalena» y poner, como en Material, un icono de estadísticas arriba a la derecha que llame a `navigator.openStats()`. Resumen: Minutos (cifra y barras), Artista top, Canción top, Álbum top, «En cifras» y «Semanas / Meses / Años anteriores». Listas: frase («Esta semana has escuchado 11 canciones», el número en el acento; pasado: «escuchaste»), filas con puesto, imagen, reproducciones y ▲/▼/«Nuevo»; minutos: barras con etiquetas centradas bajo cada una (`BarLabels`), media y día que más. Tocar: canción → suena la lista desde ella; artista → su página (por nombre si no hay id); álbum → su página.
- Todo el texto en `StatsText`, en castellano (plurales, miles con punto).
- Perfil de Material: primero una tarjeta «Estadísticas de escucha» en lugar de «Tu <mes> en Kalena»; después (Rubén, 13:21: «mejor que sea un icono en el perfil arriba a la derecha»), un icono `bar_chart` de 48 dp en círculo `secondaryContainer`, a la altura del título «Perfil», con el margen de 16 dp de las tarjetas. `rememberThisWeek()` y `profileLine()` quedan para la tarjeta de Galaxy si Leo la quiere. Galaxy no cambia: su Perfil sigue con «Tu mes en Kalena» (`MaterialMonthStory`, `monthLine`).
- Pruebas: `ListeningStatsTest` (4; semanas en castellano, tops y movimientos, periodos anteriores, cuentas y frases). Capturas `StatsShots` (-Pshots): semana, mes, año, vacío, periodo anterior, listas, minutos y perfil. 407 pruebas en verde (con las de imágenes).
- Imágenes (Rubén, 12:41: «que aparezca y cargue las imágenes bien por todos lados, que a veces me sale la típica imagen con las iniciales de los artistas»). Tres causas en `Artwork` y `ArtistPhotoByName`:
  1. Las iniciales se pintaban siempre debajo de la foto, así que se veían mientras llegaba (sobre todo en fotos sin huella, que no se guardan en disco). Ahora `Monogram(letters = …)`: solo el color mientras se pide; las letras, solo cuando ya se sabe que no hay foto (falló todo, o es la figura gris de «sin foto», y la pregunta por nombre ya tiene respuesta). `ArtistInitialsShots`: con el código anterior, iniciales en el primer fotograma (1); ahora 0, y salen al fallar.
  2. `ArtistPhotoByName` guardaba como «sin foto» una pregunta que fallaba (sin conexión al abrir, tiempo de espera): ese artista se quedaba con iniciales hasta cerrar Kalena. Ahora solo se guardan las respuestas de Jellyfin (foto, sin foto o 404); la pregunta fallida se repite. Recibe la consulta como función (pruebas `ArtistPhotoByNameTest`). Cuatro preguntas a la vez (antes tres).
  3. Una imagen que fallaba entera se reintentaba una sola vez a los 4 s. Ahora se reintenta cuando hay conexión (`ConnectionState.Connected`), cada vez más espaciado (`artworkRetryDelay`: 4, 8, 16, 32 s y luego cada minuto), mientras esté en pantalla; un 404 (Jellyfin dice que no existe) solo una vez. La pregunta por nombre fallida, igual.
- Estadísticas: la portada de una canción o álbum sin portada guardada es la del álbum (`coverOf`); antes se pedía la de la canción, que en Jellyfin casi nunca tiene.
- Carga de imágenes (Rubén, 12:53: «que salga la foto rápido y no tener que esperar tanto… al abrir Kalena, en Inicio, en las píldoras… siempre, aunque ya lo haya visto»). Medido con `HomePillsLoadShots` (-Pshots): las píldoras con el cargador real (`kalenaImageLoader`, sacado de AppContainer para poder construirlo igual en las pruebas) contra un Jellyfin falso que tarda 400 ms por imagen. Primera vez: 9 peticiones. Al reabrir (cargador nuevo, mismo disco): **0 peticiones**, así que la caché de disco ya funcionaba para las píldoras. Lo que se veía era otra cosa:
  1. **Fundido de 200 ms** también en lo que viene del disco (Coil solo se lo salta para la memoria): al reabrir, todas a la vez en 464 ms con fundido, 259 ms sin él. `NetworkOnlyCrossfade`: el fundido solo para lo que llega del servidor. Artwork deja de pedir su propio `crossfade(true)`.
  2. **Lectura adelantada:** `ArtworkPrefetch.warm`, lanzado en `KalenaApp.onCreate` con el Inicio guardado (`cachedHomeFeed`), lee del disco a memoria las portadas de las píldoras mientras se monta la pantalla; nunca pregunta al servidor. Misma dirección que pide Artwork (`ArtworkPrefetch.url`; Artwork la usa) y, para los artistas, copia sin hardware (Artwork lee sus píxeles). Comprobado vaciando el disco tras leer: se ven las 8 sin ninguna petición, desde memoria. También abre la caché de disco de Coil antes de que Inicio la necesite.
  - Robolectric no da los tiempos del móvil (cada captura tarda ~100 ms). Lo que sí mide: peticiones y si sale de memoria. Si en el móvil sigue tardando, hace falta un vídeo para medirlo fotograma a fotograma.
- Letra completa de Material (captura de Rubén, 13:38, «I Drove All Night»: «arriba cuando llega la letra se ve cortada… que se viese difuminado»). `LyricsLines` se dibuja fuera de pantalla (`CompositingStrategy.Offscreen`) y su borde de arriba se funde con un degradado `DstIn` de 56 dp (`LYRICS_TOP_FADE`). Solo cuando la lista ya se ha movido (`canScrollBackward`, 250 ms): en reposo, la primera línea se ve entera. `LyricsMotionShots.topEdgeFades`: líneas ya cantadas (todas igual de tenues), cuánto destacan del fondo a 12–20 dp del borde frente a 28–52 dp. Sin difuminar: 55 frente a 56; con él, 19 frente a 51. Etiqueta `lyricsList` para localizar la lista en la prueba.

## 3.1.1 — Galaxy al día (Leo, 10-nov)

PR #243, #245–#250 de Leo, fusionados en `leo/publicar-3.1.1`.

- Estadísticas en Galaxy (#245, encargo de Rubén en #69): `GalaxyStatsLook`; `statsLook()` por estilo; icono `BarChart` de cristal arriba a la derecha del Perfil de Galaxy en lugar de `MonthCard`. Borrados `MaterialMonth.kt`, `monthLine`, `MonthSummaryTest` y la prueba `story`; vuelven las capturas de Galaxy de `StatsShots`.
- Playlists (#243): K al 7,5 % en los dos estilos; en Material la sombra del nombre va dentro del marco; `MaterialPlaylistMark(title)` y `mark` en las vistas de Biblioteca de Material, que siguen `playlistNames`; con Favoritos desactivado, Material oculta «Favoritas», corazones y «Me gusta».
- Barra compactada de Galaxy (#246): `RoundPill(onClick = null)` con «La página en la que estás».
- Ajustes (#247): Biblioteca en Aspecto.
- Artista (#248): `SongRow(marksWhenBare, marquee)`; Material con `MarqueeText`.
- Reproductor (#249): `PlayerArtistLine` (una página o `ArtistPickerSheet`); el título sin acción.
- Galaxy (#250): `MaterialLyricsCard(look = GalaxyLyricsCardLook)` entre la carátula y el título.

## 3.1.2 — La foto del artista que nunca cargaba, coros, lrc.red primero y gráfica que se toca (Rubén, 10-nov, 14:41)

- Captura de Rubén: en Inicio, la píldora de Céline Dion era un cuadrado azul y morado vacío («nunca carga esa imagen, yo no entiendo nada»). Medido en la captura: son los colores del `Monogram` de «céline dion» (tono 226: (68, 91, 166) → (53, 37, 105); en la captura (65, 87, 163) → (54, 40, 117)), sin letras.
- Causa (fallo de la 3.1.0): las letras salen solo cuando ya se sabe que no hay foto. Pero si la última imagen de la tarjeta fallaba, `onFailed` solo pasaba a preguntar por nombre (`byName`) y no daba todo por fallido. Si la pregunta no traía otra imagen, no quedaba nada nuevo que intentar y nada decía que había fallado: el cuadrado se quedaba vacío para siempre. Antes de la 3.1.0 salían las iniciales, igual de «sin foto». Ahora esa rama también pone `failedAll` (y con ello el reintento).
- Por qué no carga la foto de ese artista en Jellyfin: no se puede ver desde aquí (el servidor da 502 desde fuera, `diag-imagenes` del 8-nov). Primero se añadió Apple Music al final de la cadena de Artwork para artistas: la tarjeta, luego otra tarjeta del mismo nombre (`ArtistPhotoByName`), luego su foto de Apple Music (`AppleLooks.artist("name:…", nombre)` → `photo.url(px)`, la misma fuente que su página; solo si en Ajustes sigue marcada «Foto del artista» de Apple), y solo entonces las iniciales. Después (15:01, «prioriza las imágenes de Apple Music sobre las de Jellyfin»), la de Apple va **primero**: se pide siempre para los artistas y se dibuja encima de la de Jellyfin. La de Jellyfin queda debajo: se ve mientras se busca la de Apple la primera vez (luego queda guardada 30 días) y cuando Apple no la tiene. Las iniciales, solo si no hay ninguna. La viajera del gesto (`CardTransform`, `monogram = origin.monogram`) pasa por el mismo Artwork, así que no cambia de foto a mitad.
- `AppleLooks.cached`: un candado por clave en vez de uno para todo, y cuatro preguntas a Apple a la vez (`Semaphore`). Con un candado único, una cuadrícula de artistas preguntaba de uno en uno, hasta 15 s cada uno.
- Pruebas `ArtistInitialsShots`:
  - `artistWhosePictureFails`: con el código de la 3.1.0, 100 fotogramas sin letras; ahora, letras.
  - `applesPhotoWhenJellyfinHasNone` y `applesPhotoBeforeJellyfins` (con la de Jellyfin cargando, verde): sale la de Apple (roja) a los 50 ms de reloj.
  - `artistWithNoPictureAtAll`.
- Coros (Rubén, 15:30: «¿por qué no salen los coros?… como en Apple Music, que aparece cuando le toca y al acabar desaparece»). Las letras ya los traían (`LyricLine.background`, de Apple Music por LyricsPlus y de lrc.red con `x-bg`). La letra de Galaxy (`LyricsView`) los pintaba, pero la letra completa de Material (`LyricsLines`) solo pintaba la línea. Ahora van bajo su línea mientras se canta, como en Galaxy y Apple Music:
  - Entran abriendo hueco (350 ms) y el texto aparece 150 ms después; al pasar de línea se recogen (300 ms).
  - Sin paréntesis (`unwrapBackground`), al 65 % del tamaño, apagados al 28 % y encendidos al 47 % de blanco (las medidas de Apple del 13-oct).
  - Karaoke con sus propios tiempos (`backgroundWords`).
  - `LyricsMotionShots.backgroundVocalsOnlyWhileTheirLineIsSung`: antes de su línea 0, mientras se canta 1, después 0.
- lrc.red primero (Rubén, 15:38: «prioriza en las lyrics que el proveedor sea lrc.red», con una captura de «Versión de la letra»: «elimina eso»):
  - `OnlineLyrics.find`: lrc.red y LyricsPlus se piden a la vez. Si lrc.red la tiene por sílabas (`wanted`), es esa y LyricsPlus se cancela. Si no, como antes (la mejor por nivel, Apple antes a igual nivel, y PaxSenix/AMLL si faltan).
  - `all`: la de lrc.red, la primera de la lista.
  - `LyricsRepository.better`: la de Apple por sílabas ya no es definitiva. Rubén, 15:42: «incluso en las que ya están guardadas en Jellyfin, todas, y que se guarde la nueva de lrc.red en Jellyfin». La de lrc.red por sílabas sustituye a cualquier otra versión de la misma canción, la de Jellyfin incluida, y se guarda en Jellyfin una vez (como la de Apple). La decisión está en `LyricsRepository.choose`, una función pura probada en `OnlineLyricsTest.lrcRedReplacesJellyfinsAndIsSavedThere`. Lo editado o elegido a mano no se toca.
  - `ONLINE_FORMAT` 6: lo guardado antes se vuelve a buscar, salvo que ya sea de lrc.red; lo editado o elegido a mano, nunca.
  - Pruebas `OnlineLyricsTest`: `lrcRedFirst` (con Apple por sílabas también disponible, sale lrc.red; antes ganaba Apple por `preference`), `withoutLrcRedTheOthers` y `lrcRedFirstAmongTheVersions`.
- «Versión de la letra» (`LyricsVersionsSheet`): fuera el título repetido y la explicación («siempre la de Apple Music si existe», que además ya no es así). La cabecera ya dice «Versión de la letra» y la canción.
- Captura de Rubén, 15:51 («Artistas top» en la 3.1.0: Aitana, Quevedo, Julie Bergan y Becky G como círculos de color vacíos; «no lo soporto»). Es el mismo fallo de la 3.1.0 (arreglado arriba). Además, la foto de Apple de un artista se busca como la busca su página: `appleArtistPhoto`.
  - Primero lo ya guardado: lo de su id (lo que encontró su página o una tarjeta antes) y luego lo de su nombre. Sin preguntar a nadie.
  - Si no hay nada, con su id en Jellyfin y sus álbumes de allí (`artistAlbumsForBrowse`): la misma clave que su página. Así no se coge a otro artista con el mismo nombre; con solo el nombre, Apple tiene que tener un único artista que se llame así, y con «Aitana» o «Quevedo» puede no ser así.
  - Si tampoco, por nombre.
  - `AppleLooks.knownArtist(clave)`: lo guardado y aún válido, sin preguntar a Apple.
  - Prueba `ArtistInitialsShots.theirPagesApplePhoto`.
- Gráfica de minutos que se puede tocar (Rubén, 16:06, tres capturas de año, mes y semana: «con los gráficos no puedo interactuar y ver las cifras que he hecho en otros días y meses»). `MinutesChart`:
  - Un toque (en la barra o en su letra o número de debajo) o el dedo deslizando por ellas eligen una (con vibración suave al cambiar). Arriba sale su cifra («El martes 10: 7 min», «Octubre: 11 h 45 min», `StatsText.part`) en lugar del máximo. Al principio está elegida la de más minutos.
  - La barra elegida va en el color fuerte y su etiqueta se ve aunque sea un día que no lleva número.
  - Un mes del año abre ese mes, y un día del mes abre su semana (`partPeriod`, «Ver octubre», «Ver la semana del 2–8 nov»).
  - `StatsShots.barsCanBePicked`: un toque en el mes pasado muestra su cifra y «Ver …»; al deslizar hasta el anterior, la cifra lo sigue.

## 3.1.3 — «Sin conexión» en Material (Rubén, 10-nov, 17:40)

- Captura de Rubén de «Sin conexión» en Material, que seguía siendo la de Galaxy: «edita la pantalla esta también a Material, que todavía quedan pantallas por adaptar», y «quita la explicación… lo de No se puede conectar con Jellyfin».
- `MaterialOfflineScreen` (ui/material/MaterialOffline.kt). En Material va en lugar de `OfflineScreen`, que se queda para Galaxy sin cambios:
  - Título `MaterialTitles.screen` («Sin conexión», o «Descargas» con conexión) y, sin conexión, `MaterialButton` tonal «Reintentar». Sin texto de explicación.
  - Debajo, canciones y tamaño; la barra de progreso de lo que se descarga y los fallos.
  - Las pestañas de Biblioteca: `LibraryTabs` pasa a ser `MaterialLineTabs`, para cualquier lista de títulos.
  - Canciones: «Reproducir» relleno y «Aleatorio» tonal, y `MaterialSongRow`.
  - Álbumes y playlists: portada de 56 con esquina 12 y botón de reproducir redondo en `primary`.
  - Vacío: icono en círculo tonal de 96, título y qué hacer.
- `OfflineShots.offlineScreen`: título, «Reintentar», vacío y ninguna explicación.
- Las demás pantallas que Material aún mostraba como Galaxy (Rubén, 17:49: «sí, también, y hazlo con lógica»). Criterio: la misma lógica y los mismos datos que en Galaxy, solo cambia cómo se dibujan, y con las piezas que Material ya tiene (barra de página, grupos de Ajustes, `MaterialButton`, `MaterialSongRow`, `MaterialLineTabs`).
  - **Actualizaciones**: `MaterialUpdatesScreen`. Arriba, tarjeta con la versión instalada, su estado, «Buscar» y, si hay una nueva, «Ver la versión X». Debajo, cada versión en su grupo: insignias «Última» e «Instalada», fecha y recuento; abierta, sus bloques con icono en círculo tonal y «Mostrar todos». `dateLabel` deja de ser privado.
    - Fallo encontrado con la prueba: la versión más nueva no salía abierta. `newest` se leía fuera de la lista: el contenido de la `LazyColumn` lo usaba de la composición en la que aún no había historial (`null`). Ahora se calcula de la propia lista.
  - **Canción**: `MaterialSongScreen`, con el mismo `SongViewModel`.
    - Portada de 240 con esquina 28, título, artistas en `primary` (a su página, o a elegir si hay varios) y álbum, año y duración.
    - «Reproducir» y botones redondos tonales: favorito (relleno si lo es), cola y playlist.
    - Grupos «Detalles», «Archivo» (`FileInfoRows` acepta otra fila) y «Letra» (`songLyricsPreview`, compartido con Galaxy).
  - **Identificar**: el mismo `IdentifyScreen`; en Material, el título de pantalla `MaterialTitles.screen` en vez de ZunekiKalena y lo que va sobre el acento en `onPrimary` (`onAccent()`). Sus colores ya venían del esquema de Material (`SonoraTheme` con `materialScheme`).
  - **Secciones fijadas en la barra** (Canciones, Álbumes, Artistas, Playlists): `MaterialLibraryScreen(only = …)` con su título, sin pestañas ni fijados y su propio ViewModel. «Nueva playlist» solo en Playlists.
  - `MaterialScreensShots`: Actualizaciones (la nueva abierta), una sección, Identificar y una canción de ejemplo.
- **Tablet** (Rubén, 18:11: «¿en la tablet todos los cambios de hoy están bien adaptados?»). `TabletShots` (`@Config(qualifiers = "w1280dp-h800dp-land-xhdpi")`, `LayoutClass.EXPANDED`) dibuja las pantallas de hoy a 1280 dp. Lo que salió mal:
  - Estadísticas (resumen, listas, gráfica): a todo lo ancho, con el círculo del artista top enorme. `Modifier.page()` era `fillMaxWidth().widthIn(max = PAGE_MAX)`: el `fillMaxWidth` fija el ancho antes y el `widthIn` ya no lo recorta. Ahora `widthIn(max = PAGE_MAX).fillMaxWidth()`.
  - Actualizaciones, Canción y Sin conexión: listas a todo lo ancho (un «Reproducir» de 700 dp). `centredSide(width, max)` (MaterialKit) da el margen lateral que deja la columna en 720 (640 en Canción) centrada, y 16 en el móvil; va como padding de la lista, que sigue a todo lo ancho para poder desplazarla desde cualquier parte. En Sin conexión, `MaterialLineTabs(start = …)` alinea las pestañas con la columna; la línea sigue de lado a lado.
  - Bien ya: Identificar (su propio diseño ancho), las secciones fijadas, el perfil (columna de 640) y la gráfica una vez limitada.
- **Subidas y bajadas en verde y rojo** (Rubén, 18:27). `MaterialStatsLook.colors()`: `up` y `down` dejan de ser `primary` y `error` (cambiaban con lo que suena) y pasan a verde y rojo fijos según el fondo: oscuro `#5BD27A` / `#FF6B6B`, claro `#188038` / `#C5221F`. Contraste medido sobre surface, surface-container y -high: oscuro ≥ 7,2 y ≥ 5,0; claro ≥ 4,3 y ≥ 5,0. `StatsShots`: píxeles de esos colores en canciones, artistas y álbumes. Galaxy (`GalaxyStatsLook`), para Leo.
- **Tirones del relleno de la letra** (Rubén, 18:29 y vídeo de 18:33, «la e y la a de heart»). Medido en el vídeo (151 fotogramas, 87 fps, borde de lo iluminado en cada uno): avanza ~0,18 px/ms y en un fotograma vuelve de x=370 a x=340, unos 165 ms de canción, y repite «ea». Causa: la app lee la posición de un `MediaController`, que no pregunta al reproductor sino que la estima con la última que le mandó la sesión más el tiempo pasado (`MediaUtils.getUpdatedCurrentPositionMs`); cada 3 s (`DEFAULT_SESSION_POSITION_UPDATE_DELAY_MS`) o con otro cambio de la sesión llega una nueva y la estimación salta. Arreglo: `VoiceClock` (player/), que `PlayerConnection.voicePosition(frameMs)` da a la letra (tarjeta de Material, línea a línea, letra completa y vista previa): avanza con el reloj de los fotogramas y solo se inclina hacia lo que dice el reproductor (error absorbido en ~300 ms, nunca más de ±25 % del tiempo real, nunca hacia atrás); un salto de más de 350 ms (buscar, otra canción) o la pausa se siguen al momento. Por fracciones de ms: redondear fotogramas de 16,67 la retrasaría un 4 %. `VoiceClockTest`: con errores de ±40 ms y uno de −165 cada 3 s y fotogramas tardíos, sin él vuelve atrás 142 ms y un paso se desvía 195 ms; con él, 0 ms atrás y como mucho 8 ms de desvío por fotograma.
- **«Mejorar todas las letras»** (Rubén, 18:51: «un botón para aplicar las letras de lrc.red o la más exacta a todas las canciones de la biblioteca, y que una vez hecho desaparezca»; 18:53: es administrador). Antes solo se mejoraba la letra de lo que sonaba (`improve`).
  - `LyricsRepository.upgrade(song)`: lo mismo que al sonar (`better`, ahora `betterOrNot(wait)`), pero pide la letra a Jellyfin directamente (no toca la caché de lectura ni la de descargas) y espera a guardarla; `saveInJellyfin` devuelve si se guardó. `SAVED` / `KEPT` / `FAILED`. Mismas reglas: solo si es mejor, nunca sobre las elegidas o editadas a mano. En Jellyfin se guarda por palabras (lo que guarda un LRC); las sílabas, en el móvil. `maySaveInJellyfin()` para Ajustes.
  - `LyricsUpgrade` (data/lyrics): recorre la biblioteca, las más escuchadas primero (`songsByPlays`, de 500 en 500), una canción cada ~3 s (`PAUSE_MS`: lrc.red es pequeño y gratis, y la búsqueda de Apple, si lrc.red no la tiene por sílabas, admite ~20 por minuto): unas 1.000 por hora. Guarda lo hecho en `files/lyrics-upgrade` (estado y lista de ids), así sigue donde lo dejó; 5 fallos seguidos cortan el turno. Al terminar, `finishedAt` y el botón desaparece para siempre; las canciones nuevas se hacen solas.
  - `LyricsUpgradeWorker`: con Wi-Fi y batería no baja, turnos de 8 min (Android para un trabajo a los 10) que encadenan el siguiente (`APPEND_OR_REPLACE`), y uno diario para lo nuevo. Solo si «Buscar letras en internet» y «Guardar en Jellyfin» están activos y el usuario puede guardar letras.
  - Ajustes › Letras › «Toda la biblioteca» (`LyricsUpgradeSetting`, compartido; en Material con `MaterialButton`): explicación y «Empezar»; luego «1.234 de 3.412 canciones · 812 mejoradas», barra y «Pausar»/«Continuar»; nada al terminar.
  - Pruebas: `LyricsUpgradeTest` (cada canción una vez, sigue tras cerrar la app, fallos, pausa, nuevas tras terminar), `UpgradeSongTest` (Jellyfin e internet de mentira: por líneas → se sube el LRC de lrc.red por palabras; editada → nada; Jellyfin caído → reintento), `LyricsUpgradeShots`.
- Buscar (Material): la clave de las identificadas era solo su hora y dos iguales (el historial unido de dos dispositivos) cerraban la lista; ahora lleva también su posición. Salió con `SearchShots` en la batería completa.

## 3.1.5 — Reloj, Galaxy y fotos de artistas (Leo, 11-nov)

PR #261–#265, #267–#275 de Leo, fusionados en `leo/publicar-3.1.5`. Reloj 1.16.0.

- Reloj: «Sesión de música» con `MediaStyle` + `OngoingActivity` (touchIntent a Kalena) (#261); anillo 10, sin punto, `WearState.accentColor` = `signature` del móvil (#262); volumen: nota 42, hueco 12, anillo 16 al tocar (#263); `PlaylistMark` en `ItemTile` (#264); `WearState.appAccent` → `WatchColors.setAccent` (#265).
- Galaxy: letra 10 dp más abajo y `liquidGlass` sobre `LocalPlayerHaze` (el fondo del reproductor es `hazeSource`) en la barra de letra y los botones (#267); `ui/theme/Aurora.kt` compartido por `StartIntro` y `GalaxyBackdrop` (sin `Plus`, reproductor × `PLAYER_AURORA_PACE` 0,3) (#268); `UpdatesScreen` con tarjetas y `OfflineScreen` sin explicación (#269); letra sin karaoke en Galaxy y sin «Modo karaoke» (#272).
- Tablet: Estadísticas hasta 1120 dp con las tarjetas en una fila (#270); `playerBlocked` en Estadísticas (#271).
- Artistas (#273): «Cambiar foto» (administradores), `CustomArtistPhotos` (`custom_artist_photos.txt`); Galaxy: `ArtistLook.forArtist` y `ArtistPhotos.sync` sin foto ni ancha de Apple; Material: Apple manda.
- Material: `collapseRoom` al final de las páginas de artista y álbum (#274); galleta 14,5 % (mín. 33) (#275).

## 3.1.4 — Retoques de Galaxy (Leo, 10-nov tarde)

PR #253, #255, #257, #258 y #259 de Leo, fusionados en `leo/publicar-3.1.4`. El #254 de Rubén (que se llamaba 3.1.4) no entra: pasaría a 3.1.4.

- Reproductor de Galaxy (#253): `LyricsCardLook.vertical` 8 (72 de alto), sin margen lateral; `PlaybackBlock(tight)` deja 6 + 0,4·gap bajo la barra.
- Estadísticas de Galaxy (#255): `up`/`down` con los tonos de Material.
- Tablet (#257): `TABLET_BAR_HEIGHT` 64. (#258): en el panel acoplado de Galaxy `panelLyrics` y la cola.
- Playlists (#259): K al 8,5 % (mín. 20 dp) en los dos estilos; galleta de Material 12,5 % (mín. 29).

## 3.1.6 — «Mejorar todas las letras» sin pararse y lo demás de la noche (Rubén, 10/11-nov; se llamaba 3.1.4: Leo publicó 3.1.4 y 3.1.5 antes)

- Captura de Rubén: «138 de 153 canciones · 51 mejoradas», «lleva más de 5 minutos ahí parado». Dos causas en 3.1.3, las dos posibles a la vez:
  - **El tiempo que Android da al trabajo en segundo plano.** Iba en turnos de 8 min encadenados (`APPEND_OR_REPLACE`). Android da a una app unos 10 min de trabajo en segundo plano por ventana, y la ventana va de 10 min a un día según lo que se use la app (JobScheduler, «standby buckets»). 138 canciones a ~3,5 s son justo un turno de 8 min: el siguiente quedó esperando su ventana.
  - **Una canción que siempre falla.** Volvía a pedirse primero en cada turno y 5 fallos seguidos cortaban el turno: si quedaban varias así al principio, no avanzaba nada y se encadenaban turnos sin fin.
- Arreglos:
  - `LyricsUpgradeWorker` corre como trabajo largo iniciado por el usuario, en primer plano (`setForeground`, `dataSync`, `SystemForegroundService` en el manifiesto) con una notificación silenciosa del progreso («138 de 153 canciones · 51 mejoradas», barra), hasta el final (hasta 5 h; Android 15 permite 6 h al día). Se pide acelerado (`setExpedited`), así Android lo empieza al momento. Si Android no deja el primer plano (empezado desde segundo plano), cae a turnos de 8 min como antes.
  - Al abrir Kalena (`ProcessLifecycleOwner.onStart` en `KalenaApp`), si la mejora sigue en marcha y no hay trabajo corriendo, se lanza al momento (`REPLACE`), en lugar de esperar la ventana.
  - El diario (canciones nuevas) empieza dentro de un día y no a la vez que el trabajo; `run` usa `tryLock` (`BUSY`) para que dos turnos no se pisen.
  - `LyricsUpgrade.run` devuelve `Outcome` (`FINISHED`, `MORE`, `STALLED`, `OFF`, `BUSY`). Primero las canciones nunca intentadas; las que fallaron, al final. Una que falla suma un intento (`Status.tries`) y se pasa a la siguiente; a los 3 se deja como estaba (`gaveUp`, «· N sin poder revisar» en Ajustes). 5 fallos seguidos de canciones nuevas son la conexión: el turno para, no cuenta contra ninguna y se reintenta en 15 min. Cada canción, como mucho 90 s (`withTimeoutOrNull`).
- Pruebas: `LyricsUpgradeTest` (sin conexión no cuenta; canciones que siempre fallan no frenan el resto y se dejan tras 3 intentos; dos turnos a la vez → `BUSY`). Lo de Android (ventanas y primer plano) no se puede reproducir en Robolectric: se comprueba en el móvil.
- **Aviso sin conexión en Material** (Rubén, 21:31: «arreglar mayúsculas en Usando y que tenga aspecto Material, y si hay alguna etiqueta más del estilo sin cambiar a Material, hacerlo también»). `OfflineChip` (MainScaffold): texto `OFFLINE_CHIP` = «Sin conexión · Usando lo guardado» en los dos estilos; en Material, chip sobre surface-container-high, sombra de 3 dp, `cloud_off` de 18 y label-l en on-surface (antes el cristal de Galaxy). `OfflineChipShots`. Repasadas las demás etiquetas compartidas (`QualityPill`, `QualityTag`, `AtmosTag`, `OfflineBadge`, avisos con `MaterialToastHost`): las primeras solo salen en pantallas de Galaxy y los avisos ya eran de Material.
- **lrc.red también sobre las letras editadas** (Rubén, 11-nov, 23:59: «prioriza lrc.red para todas las canciones, incluso las editadas por mí, y luego van el resto de proveedores de letra»). Antes una letra editada o elegida a mano no la tocaba nada.
  - `betterOrNot`: con `current.edited`, primero `redOverEdited`. Pregunta solo a lrc.red (`OnlineLyrics.findRed`, solo por sílabas). Si la tiene: se queda en el móvil (`remember` + `replace`, `revision`++) y, con permiso y «Guardar en Jellyfin», se vacía la marca de edición en Jellyfin (si no, su copia volvería) y se sube la de lrc.red; si Jellyfin no la acepta, la marca vuelve. Si lrc.red no la tiene, se apunta (3 días por sesión) y la editada se queda: las demás fuentes nunca la sustituyen. Ya tomada en el móvil (sin permiso): no se pregunta otra vez.
  - `LyricsUpgrade.Status.rules` (2): lo hecho con la regla anterior se vuelve a mirar una vez, toda la biblioteca, y su progreso vuelve a verse en Ajustes. `LyricsRepository.internetAsked` cuenta las preguntas a internet: la pausa de 3 s es solo tras una canción que preguntó (lo guardado de los últimos 30 días no pregunta). 153 canciones de lo guardado: 32 ms en la prueba.
  - Pruebas: `UpgradeSongTest` (editada + lrc.red → se sube la de lrc.red y la marca queda vacía; editada sin lrc.red → nada), `LyricsUpgradeTest` (reglas nuevas: todo otra vez y una sola vez; pausa solo tras preguntar).
- **«Reproduci»** (Rubén, 00:17, su móvil: 383 dp de ancho y letra grande). La página de una canción daba a «Reproducir» lo que dejaban los tres botones redondos (159 dp) y necesitaba ~163 a tamaño normal. Primero lo probé en dos filas y no le gustó (00:21: «esa barra tan grande no me gusta, ponle la letra más pequeña si no te cabe»): una fila siempre; si no cabe entero (`materialButtonWidth`, medido con `rememberTextMeasurer` a su tamaño de letra), los lados del botón pasan de 24 a 16 (`MaterialButton(sides)`), y si aun así no cabe, la letra baja hasta 12 sp (`TextAutoSize.StepBased`, en todos los `MaterialButton`: nunca se cortan). Sin `weight` en el texto: en una fila sin límite (dentro de algo que se desplaza de lado) lo dejaría a 0. `NarrowPhoneShots` a 383 dp con letra al 100, 115 y 130 %: una fila, sin cortar.
- **Elegir artista** (Rubén, 00:18, «aquí eliminar esto»): en Material la hoja llevaba la cabecera «Artistas · Elige a cuál ir» encima de su propio «Artistas»; ahora sin cabecera (`ArtistPickerSheet`).
- Revisión: la notificación de «Mejorar todas las letras» se actualizaba con cada canción; al repasar lo guardado (150 en centésimas) Android descarta las que van tan rápido: ahora como mucho una por segundo.
- **⋮ de las tarjetas** (Rubén, 00:25: «la sombra de ese botón no me gusta… sin que ensucie la portada, dame opciones»). Le enseñé recorte en la esquina y junto al nombre (00:33: «feísimos, parece que esté bugueado»), y luego solo el símbolo, un degradado desde la esquina y sin símbolo. Eligió el degradado (00:35); luego «un poco menos oscurecido» y «se nota demasiado lo oscuro» (00:42). `CoverCard`: sin el círculo de surface al 55 %; un degradado radial negro desde la esquina (80 dp; 36 % → 25 % a 0,55 → 8 % a 0,8 → 0, tras «un poquititito más» a las 00:50; el primero era 60 %/48 % y 96 dp), dentro del recorte de la portada (sigue su esquina, también al pulsar), y `more_vert` en blanco con su propia sombra suave (negro 85 %, 7 px), en un botón de 40; el texto del símbolo sin semántica (TalkBack dice «Más opciones»). `CardMoreShots` mide el contraste de cada punto con lo que tiene a su lado (a 11 px de su centro): con sus portadas de 2,7:1 (KATSEYE, rosa claro) a 13,3:1 (Adele) solo con el degradado; la sombra del símbolo, que Robolectric no dibuja, pone el resto en el móvil en las claras. La prueba exige 3:1 en las oscuras y medias y 2,5:1 en KATSEYE. Rubén, 00:52: «en todos los sitios que haya 3 puntos encima de una portada, que sea así». Buscados todos los ⋮ de Material: solo las tarjetas de Biblioteca (playlists y álbumes, `CoverCard`) lo ponían sobre una portada. La sombra del símbolo pasa a `MSym(shadow)` con `OverPictureShadow`, para quien la necesite. La barra de la página de un artista (atrás, corazón, ⋮ sobre su foto) ya era el símbolo blanco sin círculo sobre la foto oscurecida arriba, que es la misma idea; sin sombra en el símbolo, porque el 3-nov pidió «quitar la sombra de los botones». El ⋮ del álbum va sobre la página, no sobre la portada.
- **Una sola animación al volver** (Rubén, 01:07, vídeo: «no soporto que haya 2 animaciones al usar gestos, solo quiero 1 y ya sabes cuál es… al salir de biblioteca o radio, todas esas pantallas deben tener solo 1 animación»). En el vídeo (120 fps), cuatro veces atrás desde FavsRadio abierta desde su píldora de Inicio: la 1.ª y la 3.ª, la página vuelve a la píldora con su portada; la 2.ª y la 4.ª, se desvanece a pantalla casi completa sobre Inicio.
  - Causa: `MaterialCardPage` tenía tres maneras de volver: la portada viajando a la tarjeta, la página encogiendo en la tarjeta (`boxMorph`) y un fundido hacia el centro cuando no encontraba la tarjeta. `returnRectIn` daba null si la página de detrás ya tenía alguna portada colocada pero no esa (Inicio se compone poco a poco al empezar el gesto), y la manera se decide al empezar: fundido toda la vuelta. Reproducido en `CardCoverShots.gestureIntoTheCardLaidOutLate` (la otra portada de Inicio colocada, la de la tarjeta 3 fotogramas después): con el código anterior, 4 fotogramas sin portada (el fundido).
  - Arreglo: sin tarjeta encontrada, a donde estaba al abrirse (`origin.rect`), también si se fue de la pantalla; con la portada de la página fuera de la vista (página desplazada) o no colocada, una del tamaño de la tarjeta arriba de la página, no una grande volando (vídeo de Jorge del 9-nov). Siempre la misma: la portada vuelve a su tarjeta. `gestureIntoTheCardEveryTime`: cuatro veces seguidas, siempre a la tarjeta. `CardBackShots`: la página sin portada propia también va así (al soltar a mitad crece desde la tarjeta).
  - Pestañas (Biblioteca, Radio…): al volver tenían su propio fundido de pestaña (90 ms y la de debajo creciendo desde 94 %); en Material ahora la de cualquier página (`mPopOut`/`mPopIn`: encoge a 90 %, se desplaza un poco y se desvanece, siguiendo el dedo). Galaxy sin cambios.
- Publicación: la primera compilación de la 3.1.6 falló en GitHub en `CardMoreShots`: aquí medía sobre copias de las portadas de Rubén que solo están en esta máquina; allí, portadas lisas (la beige daba 2,7:1 y pedía 3). Ahora la prueba crea siempre sus portadas lisas (las mismas en los dos sitios): oscuras y medias ≥ 3:1, claras (rosa, beige) ≥ 2:1 solo con el degradado; probado también sin `-Pshots`, como en GitHub.

## 3.1.7 — «Sin poder revisar» (Rubén, 11-nov, 10:50)

- Rubén: «creo que sería buena idea que las letras que no se han podido revisar, mostrarlas para poder revisarlas yo a mano… me refiero a las canciones, mostrar qué canciones son».
- `LyricsUpgrade.Status.gaveUpIds`: las canciones dejadas tras 3 intentos (antes solo cuántas). `reviewed(id)` la quita; `retry()` las devuelve a pendientes (fuera de `done.txt`) y el trabajo las vuelve a pedir. `RULES` 3: la 3.1.6 solo guardaba cuántas, así que se repasa una vez toda la biblioteca (de lo guardado, sin preguntar a internet salvo las que fallan).
- Ajustes › Letras: grupo «Sin poder revisar» («N canciones», también con todo terminado) → página `LYRICS_REVIEW_PAGE` (`LyricsReviewPage`, los dos estilos): explicación, cada canción (tocarla la reproduce; su menú, con «Versión de la letra» y «Editar letra»; ✓ la quita) e «Intentar otra vez». La línea de progreso cuenta las de la lista.
- Texto del botón: «las que editaste a mano solo las cambia la de lrc.red» (desde 3.1.6 lrc.red sí cambia las editadas).
- Pruebas: `LyricsUpgradeTest` (cuáles son, ✓, «Intentar otra vez», se conservan al cerrar; de reglas 2 se rehace la lista), `LyricsUpgradeShots` (el grupo y la página).
- **Todo a Material** (Rubén, 11:10-11:16: «¿ese menú también está adaptado a Material?» y «todo lo que no esté en Material pasarlo a Material»). Repaso con capturas en Material (`MaterialAuditShots`: editores, hojas, diálogos, cada página de Ajustes, Radio, ecualizador, la ventana de versión nueva) y lo que no lo era:
  - Editores (`LyricsEditDialog`, `SongEditDialog`, `AlbumEditDialog`): cabecera común `EditorHeader` (Material: la flecha sola, título 750 24/32 y debajo qué se edita, `MaterialButton` «Guardar», que admite `enabled`: superficie al 12 % y letras al 38 %); fondo surface (`editorBackground`); `fieldColors()` en Material, los campos de Material. Galaxy igual que antes. `shown` para dibujarlos con datos en `EditDialogsShots`.
  - Hojas (`KalenaSheet`): en Material, con cabecera, `LocalSheetTinted` (el título propio de cada hoja se aparta, como en la hoja tintada): «Créditos», «Licencias» y «Visualización» lo repetían.
  - Ventana de versión nueva al abrir (`UpdateScreen` → `MaterialUpdatePrompt`): título de pantalla «Nueva versión» y cerrar, tarjeta con la versión y cuántas nuevas, «Novedades» con las `VersionCard` de Actualizaciones (la nueva abierta), «No recordar» tonal y «Descargar» relleno; descargando, el anillo de Material con el porcentaje y los MB y «Cancelar».
  - Ajustes › Radio (`RadioSettings`): títulos en primary, iconos `MSym` (asa, editar, quitar, añadir, ✓) y «Añadir con dirección» tonal.
  - Ya lo eran: el menú de la canción, «Versión de la letra», «Calidad de audio», temporizador, «Ir a», diálogos de Material (AlertDialog con el esquema), las páginas de Ajustes, Identificar (botones de Material 3 con los colores del esquema). La pantalla de entrar (antes de iniciar sesión) no se ha tocado.

### Abrir un artista sin recuadro oscuro (Rubén, 11-nov, 15:47, con vídeo)

- Rubén: «se puede abrir los artistas como los álbumes y que no se vea una pantalla en negro al abrir como si estuviese cargando? Ver la imagen viajando sin pantallazos de ningún tipo».
- Medido en su vídeo (120 fps): la miniatura de la píldora de Tate McRae se oculta y crece de ella un recuadro oscuro vacío unos 200 ms; la foto sale de golpe al final. La copia que viaja (`MaterialCardPage`, el `Artwork` del «stand») volvía a pedir la imagen; un artista la tiene de Apple Music (pedida aparte) o de Jellyfin sin etiqueta (sin caché en disco), y no llegaba a tiempo: a los 120 ms `standReady` se daba por bueno sin imagen.
- `ShownPicture` (CardTransform.kt): cada `Artwork` apunta en su `ArtSpot` la imagen (coil `Image`) que está mostrando: la de Jellyfin y, en artistas, la de Apple encima. `CardOrigin.picture` se queda con ella al tocar; el «stand» la dibuja (`asPainter`) desde el primer fotograma (`standReady` ya cierto). Sin imagen apuntada, como antes.
- `CardTransform.cardPicture(entryId)`: la cabecera de `MaterialArtistPage` pinta esa imagen debajo de su foto grande hasta que llega (y toma su forma la primera vez si `KNOWN_PHOTO_SHAPES` no la sabe), así al traspasar del «stand» a la cabecera tampoco hay hueco.
- El logo del artista entra con fundido de 220 ms (`logoFade`) en vez de cambiar de golpe desde el nombre; si ya está en memoria (< 80 ms), desde el principio como antes.
- `CardCoverShots.artistOpensWithTheCardsPictureWhileItsOwnIsComing`: el «servidor» deja de dar la foto en cuanto la tarjeta la ha dibujado; la portada verde tiene que estar en todos los fotogramas y acabar ocupando la cabecera.

### La barra de progreso de Material (Rubén, 11-nov, 16:41 y 16:44, con vídeo de la tablet)

- Rubén: «mejora la calidad de la barra de progreso en móvil y sobretodo en tablet, van a 2 FPS y se ve fea, no se ve nítida»; «con dientes de sierra, no se ve como la oficial de Material 3».
- Medido en su vídeo (876 × 90, un fotograma cada 10 ms): la barra cambió 88 veces en 10,9 s, una cada 123 ms (8 por segundo) con la pantalla a 100; los bordes de la onda, a escalones.
- `Wave` / `drawSeekWave` (MaterialPlayer.kt): todo estaba en unidades del prototipo escaladas al ancho (en la tablet una línea de 5,7 dp y centrada al 89 % de su caja, medido en `SeekWaveShots`), la onda eran tramos rectos de 2 unidades unidos en pico y cortada en seco por un `clipRect` antes del pulgar. Ahora en dp con las medidas de `LinearWavyProgressIndicator` de Material 3 (grosor 4, alto 3, largo de onda 40, una onda por segundo, sin onda cerca del principio y del final, el punto de parada al final de la pista), en curvas (`cubicTo`, ocho por onda con la pendiente del seno en cada extremo) con uniones y final redondos; el pulgar 4 × 24 y los huecos de 6 se quedan. Material 3 1.4.0 (la que usa Kalena) no trae aún el indicador ondulado (es de las API Expressive), por eso se dibuja aquí.
- Fotogramas: `Modifier.preferredFrameRate(FrameRateCategory.High)` mientras suena (Android 15+ baja la frecuencia cuando lo que cambia es una parte pequeña de la pantalla); la posición es `voicePosition` (el reloj suave de las letras, sin los saltos del reproductor); la descripción de accesibilidad solo cambia cada segundo (antes se leía la posición en cada fotograma y rehacía el árbol de accesibilidad en cada uno). En pausa y plana, sin fotogramas: la posición se lee cada 150 ms.
- Mini-reproductor (MaterialMini.kt): la línea se deslizaba entre las 4 posiciones por segundo con un `tween` de 260 ms; ahora la posición de cada fotograma mientras suena (`voicePosition`) y `FrameRateCategory.Normal`.
- `SeekWaveShots`: a 352 dp (móvil) y 760 dp (tablet), antes y ahora: grosor 4,2 dp (antes 3,9 y 5,7), centrada (antes 46 % y 89 %), y la última columna de la línea al 26 % / 14 % de su grosor (redonda; antes 103 %, cortada).

## 3.1.8 — Reloj, Radio y retoques de Galaxy (Leo, 11-nov tarde)

PR #278, #279, #281–#294 de Leo y el último commit de #271, fusionados en `leo/publicar-3.1.8`. Reloj 1.16.1.

- Reloj: sin la `OngoingActivity` de #261 (#282); `drawGalaxyProgress` sin punto, del color a un tono claro, `RING_STROKE` 6,5, `accentColor` (#283); volumen como Samsung (#284); «Reproducir en» de Galaxy en una tarjeta con `RowPlace` (#285).
- Galaxy: `liquidGlass` como One UI (#281); `MarqueeSync` / `LocalMarqueeSync` para título y artistas (#279); `ArtistMoreButton` con fijar y cambiar foto (#287); botones de `RadioPlayer` de cristal (#291).
- `Monogram`: cristal + `HeaderFamily` en Galaxy, contenedores del esquema en Material (#286). `LibraryOrderStore` (#288). Marca pequeña (< 120 dp) y chincheta a la izquierda (#278).
- Material: `hasNext` / `hasPrev` y `settling` en la carátula del reproductor (#289); sin «Nueva playlist» en tablet (#292).
- Radio (#290): título y «Ahora suena» fijos; `HeroControls(full = false)` en móvil; sin mini en Radio; carátula 150 / 220; `MarqueeText`; `drawAurora` en Galaxy con su propio `haze` y cristal en botones y «EN DIRECTO»; `AURORA_CALM` 0,8 en todas. Tablet: `playerBlocked` también en Radio (#271).
- Ajustes: «Tus favoritos» de Inicio solo con «Favoritos» encendido (#293); `PlayerStyleMiniature` nueva (#294).

## 3.1.9 — Portadas animadas de Apple Music y Kalena Connect (Leo, 12-nov)

PR #297–#313 de Leo, fusionados en `leo/publicar-3.1.9`. Reloj 1.16.2.

- `AppleLooks.albumVideo` + `AppleMotionCover` sobre la carátula del reproductor (Galaxy y Material); ajuste `appleMotion` (Siempre / Solo con wifi / Nunca) (#313). Paso 2 pendiente: convertir a WebP animado y subir a Jellyfin.
- Kalena Connect: aleatorio barajado en el móvil y enviado con `PlayNow`; al empezar vale cualquier canción nueva (#312). `watchAsked()` mantiene `awake` 3 min por petición del reloj (#311).
- Artista: `artistSongsNewestFirst` filtrado al primer artista, en páginas de cuatro, y álbumes propios; Galaxy sin lo último, singles aparte, «Aparece en», biografía ni similares (#309, #310).
- Galaxy: sin karaoke en la letra completa y la vista previa (#308); `PinnedRow` y `rememberPinToggle` (#302); `Monogram` con tono sólido bajo el velo (#303).
- Radio: `playingRadio` en `miniVisible` / `playerBlocked` (#305); sin compactar la barra (#300); fundido `DstIn` y carátula 140 (#298, #301).
- `drawAurora` estirada en sitios anchos (#304); `MarqueeSync` vuelve deslizando (#307); `lists(wide)` en Identificar (#306); miniaturas de tablet (#299); `NowPlayingIcon.variant` = «Sesión de música» (#297).

## 3.1.13 — Windows 1.7.0 y arreglos de la tablet (Leo, 13-nov)

PR #318–#327 y #329 de Leo y la parte del reproductor de #328 (la de `Artwork(travels = false)` queda en #328: falla `CardCoverTabletShots.artistIntoTheCircle`), fusionados en `leo/publicar-3.1.13`. Reloj sin cambios (1.16.2). Windows 1.7.0.

- Galaxy, artista: todas las de `artistSongsNewestFirst` y `albums + singlesAndEps` (#318). Fijados: `CoverMark` y chincheta (#319).
- Material tablet: claves únicas por carátula en el carrusel del reproductor (`uniqueKey`, una gemela lleva `|next` / `|prev` / `|leaving`) (de #328); `clipToBounds` en la caja de la página (#329).
- Windows: `Connect.kt` (capacidades, `/socket` con KeepAlive, obedece Play / Playstate / GeneralCommand, informes con `NowPlayingQueue`, «Reproducir en», `Player.Remote` para controlar otro dispositivo leyendo `Sessions` cada 1,5 s) (#321); `MaterialLook.kt` (materialkolor, `rememberCoverScheme`, Google Sans Flex, `MaterialButtonGroup`, `drawSeekWave`) (#322); `SettingsPages.kt` + `AppState.settingsSection`, `applyPlayback` (calidad AAC en HLS, `replaygain`, `audio-exclusive`, `instantMix`) (#323); `GalaxyHome` con pestañas (`LibraryRow.CANCIONES`, `libraryTab`) (#324); Radio con tarjeta fija y `lastRadio` (#320); sin barra en Radio con emisora (#325); `alignBy` en el logo (#326); reproductor completo centrado en alto (#327).

## 3.1.27 — Kalena Connect: la cola de cada dispositivo (Leo, 16-nov; Windows 1.7.1)

Sobre la 3.1.26 de Rubén (sin publicar) más #335. Jellyfin guarda `NowPlayingQueue` solo en
`OnPlaybackStopped` (ni en el inicio ni en el progreso): mientras un dispositivo suena, la cola de
`/Sessions` es vieja o está vacía, y los traspasos se quedaban con una canción. Cada dispositivo
anota su cola (hasta 100 alrededor de la que suena) en las preferencias de pantalla del usuario,
`kalena-queue-<deviceId>`, cliente `kalena`, 1,5 s después de cada cambio (Android
`KalenaConnect.publishQueue`, Windows `Connect.watchPlayer`); al traer, pasar o mostrar la música de
otro se lee con `queueOf` (la nota si contiene la canción que suena; si no, la de Jellyfin; si no, la
canción sola). «PlayNow» busca la canción pedida por su id.

## 3.1.28 — Sin el correo de Rubén (Leo, 16-nov)

`OnlineLyrics.LRC_RED_AGENT` se presenta solo con la app y el enlace al proyecto; el correo iba en cada copia de la app y en cada petición a lrc.red (CLAUDE.md §0 y §5: el correo de Rubén es privado).


## 3.2.0 — Material nuevo (Leo, 16–17-nov)

Rubén, 16-nov: «lo de Material quiero uno moderno más diferente al actual… con animaciones fluidas,
sin pantallazos de carga de imágenes, con más color y que sea bonito». Lleva dentro la prueba
inspirada en Cider (rama `claude/material-cider`, puesta al día en `leo/cider-al-dia`) con lo que
Rubén eligió: en tablet la píldora abajo (B) y el álbum en dos paneles (A); categorías de Buscar.
`CiderTrial` queda fijo en esas dos (no es un ajuste).

- **Esquema:** `CoverScheme.dynamicScheme(seed, vivid = true)` usa `SchemeVibrant` (antes
  `SchemeTonalSpot`). El reloj (`WearStates`) y el widget (`MaterialWidget`) siguen con TonalSpot
  (`vivid = false`). `CoverSchemeTest.moreColourThanThePrototype`: más croma que el prototipo y
  contraste ≥ 4,5 en los pares de texto.
- **`ui/material/MaterialVivid.kt`:** `MaterialAura` (tres luces radiales del color de lo que suena,
  sin desenfoque), `rememberCardTint` (el color más vivo de la portada, `stageTone` a 0,42, sobre
  `surfaceContainerHigh`), `rememberCoverLights` y `MaterialCoverStage` (fondo del reproductor, del
  álbum/playlist y de la canción). Nada de color por defecto mientras se lee el de una portada
  (`ArtworkColors.rememberKnownArtworkColors`, nulo hasta saberlo).
- **Una sola luz para las pestañas:** `MainScaffold.AppNavHost` dibuja `MaterialAura` detrás del
  `NavHost`; las rutas `screen(lit = true)` (Inicio, Buscar, Biblioteca y sus secciones, Perfil,
  Radio) no pintan fondo propio en Material, así la luz no se apaga y enciende al cambiar de pestaña.
  Galaxy (que usa la Radio de Material) sigue con su fondo opaco.
- **Tarjetas teñidas:** Inicio (`MaterialQuickTile`, `MaterialMixCard`, `MaterialAlbumCard`) y
  Biblioteca (`CoverCard(tint = …)`, también «Nueva playlist» y Favoritas con el mismo marco y
  altura). Caché de colores de 3000 (`paletteCache`). `ArtworkPrefetch.warm` lee también los colores
  de las píldoras del disco al abrir (`warmArtworkColors`): salen ya teñidas y no se pide nada.
- **Canciones en bloque:** `CollectionTrackRow` (álbum y playlist) y `SongColumns` (artista) con
  esquinas de 28 en los extremos y 6 entre filas; la que suena en `primaryContainer`.
- **Biblioteca:** pestañas transparentes hasta quedarse pegadas (por índice), entonces
  `surfaceContainer` de golpe.
- **Inicio:** «Tu semana» en columnas (`MaterialWeekList`, 340 dp por columna, nunca más columnas
  que canciones).
- **Artwork:** en Material, mientras llega una portada solo su color (`deepTone` del vibrante si se
  conoce), sin la K ni el icono.
- **Pruebas:** `PropuestaShots` (Inicio, reproductor, álbum, cuadrícula de Biblioteca con portadas
  reales; móvil, tablet horizontal y vertical); las auditorías siguen solo la parte clara de las
  portadas (el fondo nuevo toma su color; `PlayerAuditShots.hue`), y la apertura del reproductor
  distingue salto de pico suave (`AppAuditShots`); `CardCoverShots` con un «Inicio» de prueba azul
  grisáceo; `HomePillsLoadShots` espera a los colores; `MaterialShots.warmGraphics` para todas.
- **Revisión final (17-nov):** volver atrás entre dos páginas con luz (`lit` en las dos: Perfil ›
  Inicio, etc.) con `mLitPopOut` (fundido en 90 ms) y `mLitPopIn` (después): sin fondo propio no se
  tapaban y se leían las dos; la lista de búsqueda de Biblioteca en Material, opaca. Buscar: solo
  las categorías elegidas («Añadido recientemente» → Biblioteca › Álbumes por «Añadidos» con
  `MaterialLibraryLaunch`; «Tus favoritos» → Favoritas; playlists), con su color solo cuando se
  conoce (`rememberKnownArtworkColors`), y no se guardan vacías. `MaterialCoverStage` funde los
  colores de la portada (450 ms) si llegan con la página ya abierta. El álbum en dos paneles se
  decide solo por la pantalla (`collectionSplit`, `CardTransform.topHero`): con el panel del
  reproductor abriéndose en tablets de 900–1031 dp cambiaba a mitad.
