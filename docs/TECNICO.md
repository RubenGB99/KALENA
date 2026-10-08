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
- Historial: 1.0.0 primera versión · 1.1.0 rediseño de Inicio, cristal líquido, paletas, tipografías y corrección de letras · 1.2.0 barra configurable, modos de visualización, caché y descargas, personalización · 1.2.1 los APK llevan nombre y versión · 1.2.2 vuelve antes a la dirección de casa al recuperar el Wi-Fi · 1.3.0 selector de dispositivos, textos de tarjetas sin cortar, calidad junto a los tiempos · 1.4.0 «Sin conexión» contextual, vinilo, búsqueda con lupa, «+» de nueva playlist · 1.5.0 nueva identidad: Kalena (nombre, logotipo e icono) · 1.6.0 «Kalena», logo con el color del tema, barra solo con iconos y tu foto, Ajustes por categorías, letras sin conexión, portada del vinilo más grande · 1.7.0 lenguaje visual redondeado (formas centrales `KalenaShapes`, movimiento `KalenaMotion`), encabezado de Inicio configurable, transiciones del reproductor y de pantallas, skeletons de carga, indicador sin conexión, foto de perfil al iniciar · 1.8.0 transformación mini-reproductor ⇄ reproductor que sigue al dedo, vista previa de letra, transiciones tipo One UI, detección de conexión tolerante, foto de perfil inmediata, Inicio conserva su posición. · 1.8.1 la portada en tránsito coincide exactamente con la real (escala al pausar, giro del vinilo, sombra): sin parpadeo al arrastrar. · 1.9.0 modo karaoke (opcional, Ajustes → Letras) en la letra completa y en la vista previa de una línea. · 2.0.0 modos de pantalla Móvil (vertical), Tablet y Coche (horizontal). · 2.0.5 vista previa de letra en dos líneas y centrada entre portada y título, Kalena Connect muestra siempre el dispositivo real, animaciones de los controles (anterior/siguiente, play/pausa, favorito, aleatorio, repetir). · 2.0.6 avanzar/retroceder con la canción en pausa (también tras reabrir la app), la portada recupera su tamaño con la vista previa de letra, animación propia del botón aleatorio y flecha de «Atrás» animada. · 2.1.1 karaoke con movimiento: las letras suben al cantarse y las notas sostenidas crecen y brillan (letra completa y vista previa); en la pantalla de letra los controles se apartan al deslizar hacia arriba o tras 1,5 s sin tocar y vuelven al deslizar hacia abajo. · 2.1.2 «•••» en las pausas instrumentales (letra completa y vista previa). · 2.2.0 actualizaciones desde la propia app (Ajustes → Acerca de → Buscar actualizaciones); en modo Tablet, el reproductor se puede ver a pantalla completa o como panel lateral; en modo Coche, playlists mucho más grandes que aprovechan toda la pantalla; Biblioteca, Artistas, Álbumes, Playlists y demás categorías siempre a pantalla completa; icono nuevo con fondo negro; karaoke más suave y sin letras oscurecidas de más; identidad técnica Kalena (paquete com.rubengb.kalena). · 2.2.1 nueva clave de firma privada con rotación (sin claves en el repositorio); las actualizaciones desde la app aceptan la clave nueva. · 2.2.2 Acerca de muestra solo el número de versión. · 2.2.3 las actualizaciones se publican en un repositorio público aparte (solo la APK); el código queda privado. · 1.0.0 nueva numeración: primera versión con firma propia, código privado y actualizaciones desde la app; solo se mantiene publicada la última versión. · 1.0.1 las actualizaciones se buscan en la cuenta de GitHub renombrada (RubenGB99). · 1.0.5 en modo Móvil, la barra de navegación se contrae al desplazarte por el contenido (quedan Inicio y Buscar a los lados, con el minirreproductor entre ellos) y vuelve al desplazarte hacia atrás; estilos para la barra de progreso del reproductor (Ajustes → Reproductor → Estilo de la barra de progreso: Clásica, Cápsula, Con punto y Onda); en modo Tablet, la navegación pasa a la izquierda y el minirreproductor a la derecha. · 1.0.6 notificación «Hay una nueva versión de Kalena disponible para instalar» cuando sale una versión nueva, aunque la app esté cerrada; al tocarla se abre la ventana de actualización. · 1.1.0 primera pantalla con más presencia de marca: logo y nombre más grandes, nueva tipografía para «Kalena» y animación de entrada; se quita «Transparencia del cristal» de Ajustes (el cristal lo decide el diseño); el botón atrás de cada categoría de Ajustes queda fijo arriba. · 1.2.0 cristal esmerilado en barras, minirreproductor y paneles (igual en Oscuro y Negro) y diálogos sobre la pantalla desenfocada; en Tablet, el minirreproductor abre siempre el reproductor integrado y la pantalla completa solo se abre desde él y vuelve a él, con la portada creciendo desde el panel; barra inferior centrada junto al panel; Kalena ya no pasa a «sin conexión» si hay red y Jellyfin solo va lento; el logo, dentro de la app y en el icono, pasa a su color oficial verde azulado. · 1.3.0 nueva pantalla de actualización con todas las versiones y sus cambios (novedades, mejoras y correcciones); descarga e instalación a pantalla completa con un anillo de progreso; la notificación de versión nueva incluye el botón «Novedades». · 1.3.5 nueva paleta «Kalena» (#3D7F7E) predeterminada y logo con el color de la paleta; animación de entrada al abrir Kalena y tipografía Manrope para el nombre; en Tablet, el reproductor integrado crece desde el minirreproductor como en Móvil y queda separado del contenido; Perfil sin barra inferior y con flecha atrás. · 1.3.6 los botones de la pantalla de actualización ya no quedan cortados por la barra de navegación. · 1.3.7 el nombre «Kalena» usa el diseño oficial; en Tablet, al minimizar el reproductor integrado ya no tiembla la pantalla ni parpadea el minirreproductor. · 1.3.8 en Tablet, el reproductor integrado entra y sale deslizándose desde el borde derecho y el contenido ya no rellena ese lado de golpe al minimizar. · 1.3.9 en Tablet, al minimizar, el reproductor integrado se encoge hacia abajo hasta el minirreproductor (como Spotify) y al abrirse aparece con un fundido. · 1.4.0 en Tablet, el reproductor integrado crece desde la píldora del minirreproductor y vuelve a ella como en Móvil (portada que viaja, textos que se funden), sin temblores ni parpadeos. · 1.4.1 reproductor de Móvil más compacto: la frase de la letra queda pegada a la portada y el bloque portada + letra se centra en el espacio libre. · 1.4.2 la frase de la letra tiene un hueco fijo de dos líneas. · 1.4.3 la letra completa llega hasta el borde inferior de la pantalla y ya no muestra la línea «Letra: … · sincronizada…». · 1.4.4 el gesto de minimizar el reproductor solo arranca si el dedo se mueve claramente en vertical (los movimientos laterales ya no lo encogen). · 1.5.0 «Identificar canción» (fase de prueba con AudD). · 1.5.1 la pantalla de identificar ya no cierra la app (el círculo usaba `hazeChild` dentro del contenido, que es la fuente de Haze; ahora `liquidGlass(state = null)`). Regla: dentro del contenido de las pantallas, `liquidGlass` siempre con `state = null`. · 1.5.5 historial de canciones identificadas (`IdentifyHistory`, `files/recognition/history.json`, máx. 200, sin duplicados por ISRC o título+artista; solo guarda el enlace de Spotify si se ofreció). · 1.6.0 vista previa (~30 s) del resultado y del historial: URL de `apple_music.previews[0].url` (o `spotify.preview_url`), reproducida en streaming por `PreviewPlayer` (ExoPlayer aparte, con foco de audio; se para al salir, en segundo plano y al empezar a escuchar); el contenido de la pantalla se desplaza bajo la barra (el margen inferior va dentro del scroll). · 1.6.1 karaoke solo con `LyricsSync.WORD` (las letras por líneas no se rellenan por estimación; `karaokeWords` sigue existiendo para las pausas); en `KaraokeText` las letras cantadas van enteras iluminadas, las no alcanzadas apagadas y solo la que se canta lleva el borde suave (4 dp, detrás de la voz); `SkipIcon` y `ShuffleIcon` se dibujan opacos en una capa offscreen que aplica la transparencia entera (sin puntos donde se solapan los trazos). · 1.6.5 orden de playlists (`PlaylistSort` + `PlaylistSortStore`, DataStore «playlist_sort», una clave por playlist; «Añadidas recientemente» = orden de la playlist invertido; editar siempre muestra el orden propio); en Tablet el contenido y el reproductor integrado son dos ventanas como en Spotify: ambas empiezan bajo la barra de estado (`TABLET_TOP_GAP` 4 dp, esquinas superiores redondeadas `TabletWindowShape`) y llegan al borde inferior de la pantalla; de borde a borde en los lados (solo los insets laterales del sistema) y `PANEL_GAP` entre ellas; la ventana de contenido consume solo el inset superior y la barra flota dentro; el panel añade `navigationBarsPadding` a su contenido; tarjetas de estado de ánimo 132×138 dp con ilustración (`res/drawable-nodpi/mood_*.webp`, 720 px, de las originales 1200×1255 de Rubén), degradado inferior, icono + nombre + flecha dibujados por Kalena y el logo oficial blanco arriba a la derecha. · 1.6.6 en Tablet se quita el margen lateral de 12 dp: el contenido y el reproductor integrado llegan a los bordes izquierdo y derecho (la barra y el minirreproductor siguen a `TABLET_BAR_INSET` 20 dp del borde). · 1.7.0 portadas de álbumes y playlists con la marca de Kalena (`CoverMark` + `CoverMarkOverlay`, parámetro `mark` de `Artwork`): logo oficial blanco arriba a la derecha sin círculo (sombra suave desde la esquina y sombra del propio logo en Android 12+) y el nombre abajo cuando la portada mide ≥ 96 dp (si no, solo el logo; < 36 dp nada); se dibuja encima (nunca se graba en la imagen), sin semántica propia; en portadas redondas el logo va arriba al centro; en «Superposición apaisada» solo el logo; en la cabecera de álbum y playlist (`DetailHero(titleOnCover = true)`) el título va solo en la portada y debajo queda un nodo de encabezado para TalkBack; las tarjetas de estado de ánimo usan el mismo logo integrado. · 1.7.1 artistas sin foto: iniciales (`monogramOf`, hasta dos palabras) sobre un degradado cuyo tono sale del nombre (`Artwork(monogram = …)`, en tarjetas, Biblioteca, accesos de Inicio y cabecera del artista); las imágenes «sin foto» que sirve el servidor (figura sobre fondo transparente: las cuatro esquinas transparentes, `isNoPhotoPicture`) se tratan como falta de foto (esas peticiones usan bitmap no hardware para poder leer los píxeles); `CoverMark` (nombre + logo) queda solo para playlists: los álbumes vuelven a su portada sin marca y con el título debajo en su cabecera; ajuste «Nombre en las portadas de las playlists» (`AppSettings.playlistCoverName`, clave `playlist_cover_name`, por defecto activado, llega a la UI como `VisualPrefs.playlistCoverName`): apagado, la portada lleva solo el logo y la cabecera de la playlist vuelve a mostrar el título debajo. · 1.7.5 historial de identificación compartido entre dispositivos a través de la cuenta de Jellyfin (`IdentifyHistorySync`): se guarda en las «display preferences» del usuario (`GET/POST DisplayPreferences/kalena-identify-history?client=kalena`), en `CustomPrefs` troceado en partes de 4000 caracteres (`identifyHistory.parts` + `identifyHistory.part.N`), conservando el resto de preferencias del cliente; `IdentifyHistory` guarda ahora un `Snapshot` (canciones + `removed` + `clearedAt`; lee el formato antiguo de lista) y `IdentifyHistory.merge` une dos copias (cada canción una vez con su identificación más reciente, sin lo quitado o vaciado después); se sincroniza al abrir Identificar, al volver a la pantalla, cada 30 s mientras se ve y tras identificar, quitar o vaciar; los fallos (sin conexión) son silenciosos. Solo se guarda lo que muestra el historial; nunca audio ni el token de AudD. · 1.7.6 la zona tras el logo y el nombre de `CoverMarkOverlay` (sombra de la esquina y banda inferior, antes negras) toma el color predominante de cada portada (`rememberArtworkColors(ref, localPath).dominant`, ya oscurecido para que el texto blanco se lea; acepta la portada local o descargada; `rememberImageColors` para las ilustraciones de estado de ánimo); el nombre va sobre una banda de ese color con borde superior suave, como las etiquetas de Spotify; la imagen, el logo y el texto no cambian. · 1.7.7 se vuelve a la sombra oscura de 1.7.5 tras el logo y el nombre; ahora es el logo el que toma el color más vivo de cada portada (`logoTintOf(vibrant)`: saturación ≥ 70 %, luminosidad 68 %, para leerse sobre la sombra; `CoverMarkOverlay(logoTint = …)`, `CoverLogo(tint = …)`), empezando en blanco hasta conocer el color (`LogoFallbackColors`) y blanco si no hay portada; el nombre sigue blanco. Igual en las tarjetas de estado de ánimo (color de su ilustración). · 1.7.8 se quita de Inicio la sección «Mezclas de Jellyfin» (`HomeSection.MIXES`, `MixSeed`, `MixCard`; también desaparece de la lista de secciones de Ajustes); esa sección no se publicó por separado: va en 1.8.0. · 1.8.0 «Reproducción automática» (como el Autoplay de Spotify; ajuste `continueWithInstantMix`, ahora «Reproducción automática», activado por defecto): cuando suena la última canción de la cola y la repetición está apagada, `PlayerConnection.maybeAutoplay` pide la Mezcla instantánea de Jellyfin con esa canción como semilla y añade hasta 25 canciones que no estén en la cola ni hayan salido hace poco (memoria de 300), con el contexto `PlaybackContext.Autoplay` (MIX, id «autoplay»); una petición por canción que llega al final; la cola las agrupa bajo «Reproducción automática». Sustituye a la mezcla que solo se añadía al poner una canción suelta. Solo usa la biblioteca del usuario. · 1.8.5 historial de escucha propio para Kalena Recap: `ListeningLogSink` (un `ScrobbleSink` más en `PlaybackService`) guarda cada escucha de ≥ 10 s en `ListeningLog` (`files/listening/yyyy-MM.json`: canción, artistas, álbum, géneros, año, portada, inicio y milisegundos oídos = mínimo entre posición final, duración y tiempo real) y `ListeningLogSync` sube el mes de este dispositivo a la cuenta de Jellyfin (display preferences `kalena-listen-<dispositivo>-<yyyy-MM>`, en partes de 4000 caracteres; índice de dispositivos en `kalena-listen-index`; como mucho cada 5 min) y lee los meses de los demás dispositivos; `RecapStats.compute` calcula el año (solo escuchas de ese año; para rankings cuentan las de ≥ 30 s o media canción): minutos, tops de canciones, artistas, álbumes y géneros, minutos y artista por mes, día con más música, día de la semana favorito, racha más larga y década predominante. Vista temporal en Ajustes → Acerca de → «Kalena Recap (pruebas)». · 1.8.6 la edad sonora deja de ser la década predominante (`soundDecade`) y pasa a `RecapStats.soundAge`, de 1 a 100: año de lanzamiento medio de lo escuchado (ponderado por tiempo oído, solo escuchas que cuentan y años entre 1900 y el del Recap) → `año del Recap − año medio + FORMATIVE_AGE` (22), redondeado; música actual ≈ 22, de 2018 ≈ 30, de los 70 ≈ 70; null si nada tiene año. · 1.9.0 contorno de las playlists: `CoverMark(outline = true)` dibuja en `CoverMarkOverlay` un borde interior del color de la K (`logoTint`, animado al conocerse; alfa 0,9; grosor 1,1 % del ancho entre 1 y 3 dp; con la forma de la portada, parámetro `shape`), dentro del borde de la imagen para no tocar la tarjeta vecina; activo en tarjetas de playlist (Inicio), Biblioteca en cuadrículas y superposición, Coche y cabecera de la playlist; no en Lista/Lista compacta, accesos rápidos de Inicio, Sin conexión ni el selector «Añadir a playlist»; los álbumes y mezclas no llevan marca. `ListeningLogSync` recuerda los meses pendientes de subir (sin conexión o esperando el intervalo de 5 min) y `flush()` los sube al volver a conectar con el servidor (y, la primera vez tras arrancar, el mes actual y el anterior); los meses vacíos no se suben. · 1.9.5 ajuste «Nombre de las playlists» (`AppSettings.playlistNames: PlaylistNameStyle`, clave `playlist_names`; llega a la UI como `VisualPrefs.playlistNames`): `COVER_AND_BELOW`, `COVER_COUNT_BELOW`, `COVER_ONLY`, `BELOW_ONLY`, cada una con `onCover` / `nameBelow` / `countBelow`; sustituye al booleano `playlist_cover_name` (si no hay valor nuevo, activado → `COVER_AND_BELOW`, desactivado → `BELOW_ONLY`). Por vista (playlists = elementos con `mark`): cuadrícula y cuadrícula de tarjetas siguen las cuatro opciones (nombre y número debajo según la opción; en la redonda, el número solo si no va el nombre); «Cuadrícula de imágenes» escribe siempre el nombre en la portada (`CoverMark.alwaysName`); «Superposición apaisada» mantiene su texto como nombre y el ajuste solo decide el número de canciones; Lista, Lista compacta, Solo texto y Cuadrícula apaisada no cambian (título al lado). Igual en las tarjetas de playlist de Inicio y de Coche. Si el nombre no va escrito debajo, el elemento lleva `contentDescription` con él para TalkBack. La cabecera de la playlist sigue mostrando el nombre solo en la portada salvo con «Solo debajo». Prueba `PlaylistNamesTest` (cada vista con cada opción, capturas `sonora_playlist_names_*`). · 2.0.0 Perfil → «Actualizaciones» (Móvil, Tablet y Coche): fila `UpdatesAction` entre «Cambiar nombre visible» y «Ajustes» con «Versión X · estado» y un punto si `UpdateManager.latest` (la versión más nueva encontrada en la última comprobación, también si se eligió «No recordar») es más nueva que la instalada; abre `UpdatesRoute` → `UpdatesScreen`: tarjeta con la versión instalada, el estado (`updateStatusText`) y «Buscar actualizaciones» (`checkNow`, que abre la pantalla de actualización si hay versión nueva; «Ver la versión X» la vuelve a abrir) y debajo el historial con el mismo `Timeline` de la pantalla de actualización (más nueva desplegada, el resto plegadas). El historial va dentro del APK: la tarea Gradle `bundleChangelog` copia docs/changelog.json a los assets como `kalena-changelog.json` (`UpdateManager.bundledChangelog()`); GitHub solo se consulta para buscar versión nueva. `ChangelogVersion.blocks()`: desde `UpdateRules.TWO_BLOCKS_FROM` (2.0.0) los cambios se muestran en «Novedades» (novedad + mejora) y «Arreglos» (corrección o arreglo, nuevo tipo `"arreglo"`); las versiones anteriores, en un solo bloque «Cambios» con sus notas tal cual (también en el resumen de la pantalla de actualización). «Buscar actualizaciones» sale de Ajustes → Acerca de. · 2.0.5 Ajustes → Acerca de: descripción (`ABOUT_DESCRIPTION`), Versión, «Créditos» (`CreditsSheet`: RubenGB y JorgeLion, ilustraciones de los estados de ánimo, Jellyfin y AudD) y «Licencias» (`LicensesSheet`); la fila temporal del Recap sigue al final. Las licencias se generan al compilar con la tarea Gradle propia `generateLicenses` (sin bibliotecas nuevas): recorre `releaseRuntimeClasspath`, descarga el POM de cada módulo (`ArtifactResolutionQuery` + `MavenPomArtifact`), toma nombre y `<licenses>` (subiendo hasta 4 POM padre si hace falta) y escribe `kalena-licenses.json` en los assets generados. «Servidor» pasa al final del grupo de Ajustes → Conexión (el perfil sigue mostrándolo en su tarjeta). · 2.1.0 rediseño de «Identificar canción» (Móvil y Tablet, según el boceto de Jorge; Coche no tiene acceso a esta pantalla): título una sola vez (`TopRow`, con el chip «Fase de prueba · AudD» arriba a la derecha en Tablet y bajo la descripción en Móvil); `IdentifyOrb` = el círculo es el botón (230 dp Tablet, 150 dp Móvil; descripción «Empezar a identificar») con tres arcos de 70° a cada lado (nunca círculos completos), quietos en reposo; al escuchar se encienden de dentro afuera (ciclo de 1,2 s) con brillo y grosor según `level`; con «Reducir movimiento», encendidos fijos. `RecognitionState.Listening` lleva ahora `totalMs` y `level` (0–1, RMS del bloque de 100 ms ×4, `loudness()`; el audio sigue sin guardarse) y se emite en cada bloque; `StateText` muestra un mensaje propio por estado, barra recta de progreso de los 10 s y «Cancelar». `FoundCard`: portada grande sobre un degradado del color vivo de la portada (`rememberUrlColors`), título, artista · álbum, «Escuchar 30 s», «Abrir en Spotify» (solo con enlace válido) e «Identificar otra canción»; copiar el enlace queda en el menú del historial. Historial agrupado por fecha (Hoy, Ayer, Esta semana, Este mes, Antes), portadas de 56 dp y la canción recién encontrada resaltada con «Nueva». En Tablet la lista tiene el margen inferior del minirreproductor. Icono nuevo `IdentifyIcon` (nota con una onda a cada lado) en la barra de navegación. · 2.1.5 Tablet, marco inferior: la ventana de contenido y el panel toman también el inset inferior (`WindowInsetsSides.Vertical`) más `TABLET_TOP_GAP` abajo, así que acaban justo encima de la barra de gestos (que cae en la franja oscura `gutter`); `TabletWindowShape` redondea las cuatro esquinas y el contenido se recorta con ella; la barra y el minirreproductor flotan dentro con la misma separación (`BAR_MARGIN + TABLET_TOP_GAP` desde el borde de la pantalla) y el `contentPadding` inferior de las pantallas ya no suma la barra de gestos. Móvil y Coche no cambian. · 2.2.0 Tablet, deslizar para cerrar: `PullDownToClose` (`NestedScrollConnection` en el `PlayerSidePanel`) acumula lo que sobra tras desplazar el contenido hacia abajo (solo entrada del usuario) y cierra el panel (`playerExpanded = false`, la misma animación que el botón; con «Reducir movimiento», la de 160 ms) al pasar de 96 dp (`PULL_TO_CLOSE`) o con un gesto rápido hacia abajo (> 1800 px/s) desde arriba; la letra o la cola solo lo cierran si están arriba del todo. Primera versión simple: la portada no sigue al dedo. · 2.3.0 Kalena Recap, fase 2 (historias): `RecapActivity` (actividad propia con `screenOrientation="portrait"`, así la tablet gira solo para el Recap y la principal no se toca; el modo Coche no tiene acceso) calcula `RecapStats` del año con `ListeningLogSync.year` y muestra `Recap2026` (diseño aprobado del vídeo de muestra; cada año tendrá el suyo, con su paleta `Recap2026Palette` y la tipografía Plus Jakarta). Historias (las que no tienen datos se saltan): intro («tus últimos meses» si el primer día con música no es de enero), minutos (contador), géneros (top 5), edad sonora, juego «¿Adivinas cuál fue tu n.º 1?» (se responde solo a los 4,8 s), top 5 de canciones del 5 al 1 cada 5 s (aparecen desde un desenfoque en Android 12+), canción del año, 5 artistas en burbujas (foto o iniciales), mes a mes (barras con el artista que mandaba, desde el primer mes con música), racha (calendario) y despedida. Tocar a la derecha avanza, a la izquierda vuelve, mantener pulsado pausa; barras de progreso arriba, logo y cerrar. Fondos geométricos dibujados (`EqualizerBars`, `VinylGrooves`, `Waves`, `RotatingArcs`); con «Reducir movimiento», quietos y los textos sin entrada. Entrada provisional: Ajustes → Acerca de → «Kalena Recap (pruebas)» → «Ver las historias». Prueba `RecapStoriesTest` (capturas `sonora_recap_NN_*`). Pendiente fase 3: música por historia, compartir, playlist del año e icono de Inicio. · 2.3.5 portadas animadas: `coil-gif` con `ImageDecoderDecoder` (Android 9+; en 8/8.1, `GifDecoder`, sin WebP animado); `Artwork(animate = true)` solo en la portada del reproductor (`FullPlayer` y `PlayerSidePanel`) y en `DetailHero`; `AnimatedCovers.animatedUrl` lee los primeros 32 bytes del original (`JellyfinUrls.originalImage`, sin redimensionar, cabecera `Range`) y, si es WebP con chunk `VP8X` y bit de animación o un GIF, carga el original (lo redimensionado de Jellyfin sale fijo); la respuesta se recuerda por imagen (id + tag). Mientras, se ve la copia redimensionada; el color (Palette) sale de esa copia. Nunca con «Reducir movimiento», con el ajuste «Portadas animadas» apagado (`AppSettings.animatedCovers`, clave `animated_covers`, `VisualPrefs.animatedCovers`) ni con portadas guardadas en el dispositivo. · 2.4.0 Kalena Recap, fase 3: `RecapMusic` (ExoPlayer propio de `PlayerFactory.createRecap`, con foco de audio; no toca la cola, el historial de escucha ni lo que cuenta Jellyfin) pausa la reproducción de Kalena con un `MediaController` propio al abrir el Recap y la reanuda al cerrarlo si sonaba; cada `Story` lleva `song(t)`: intro, minutos, géneros, edad, juego y mes a mes usan canciones del top distintas de la n.º 1 (el juego nunca la pone), el top 5 la del puesto que se acaba de mostrar, canción del año y despedida la n.º 1, artistas y racha la más escuchada del artista (`RecapStats.songOfArtist`); el fragmento empieza al 30 % de la canción (dejando 35 s), entra y sale con fundido, en bucle, y se pausa al mantener pulsado o con el Recap en segundo plano; botón de silencio arriba. «Compartir esta historia»: la historia (fondo, contenido y marca, sin botones) se graba en una `GraphicsLayer` y se comparte como PNG por `FileProvider` (`${applicationId}.recapshare`, solo `cache/recap-share/`). «Crear playlist» en la despedida: `PlaylistRepository.create("Kalena Recap <año>", RecapStats.yearSongs)` (hasta 50 canciones, la n.º 1 primero); se recuerda por año (`AppSettings.recapPlaylists`, clave `recap_playlists`). Icono de Inicio (opción D, `RecapHomeIcon`): anillo de 64 dp con degradado de la paleta, portada de la canción del año y etiqueta del año, del 1 de diciembre al 15 de enero (`RecapSeason.yearShown`), solo en Inicio de Móvil y Tablet (Coche tiene su propio Inicio); la portada va borrosa (velo en Android < 12) hasta ver la última historia (`AppSettings.recapSeen`, clave `recap_seen`). · 2.4.1 historias del Recap más largas (Rubén las veía demasiado rápidas): intro 8 s, minutos 9, géneros 10, edad 9, juego 12 (se responde solo a los 8 s), top 5 cada 5 s + 4 s al final, canción del año 10, artistas 11, mes a mes 10, racha 9 y despedida 8. · 2.4.2 textos del Recap con voz propia (rebobinar, en bucle, cara A / cara B), en prueba con Rubén. · 2.5.0 Kalena Connect entre dispositivos (`connect/KalenaConnect.kt`): capacidades `SupportsMediaControl = true` + comandos de volumen (`ClientCapabilitiesDto`); `SyncManager.remoteCommands` reenvía «Play», «Playstate» y «GeneralCommand» del socket y `KalenaConnect` los ejecuta con un `MediaController` propio en el hilo principal (Play: PlayNow/PlayShuffle con índice y posición, PlayNext/PlayLast; Playstate: Stop y Pause pausan, Unpause, PlayPause, Next/PreviousTrack, Seek, Rewind −10 s, FastForward +30 s; volumen de STREAM_MUSIC). Lista `GET /Sessions?controllableByUserId` (sin la propia, con `SupportsRemoteControl` y audio); controlar = `PlayerConnection.showRemote` (el `state`/`position` de la UI pasan a ser los del otro dispositivo, consultado cada 1,5 s e interpolado cada 250 ms; play/pausa, siguiente/anterior, barra y saltar en la cola van a `POST /Sessions/{id}/Playing[/{orden}]`); `localState`/`localPositionNow` siguen siendo los de este. Pasar la música: `transferTo` envía hasta 100 ids desde 10 antes de la actual con `startIndex` y `startPositionTicks` y pausa aquí; `transferHere` lee la cola del otro (`NowPlayingQueue`, que Kalena ahora informa en cada progreso con hasta 100 ids en orden de reproducción) y la pone aquí en el mismo segundo, y pausa allí. `PlaybackReporter` informa también al saltar (`DISCONTINUITY_REASON_SEEK`). Nombre del dispositivo: `DeviceIdentity.deviceName` = `DeviceNames.withOwner(Settings.Global.DEVICE_NAME, nombre)` (sin «Galaxy», sin repetir el nombre), también en la cabecera de Jellyfin; los Bluetooth del selector igual. Selector: tarjeta «Controlando…» con volumen y «Dejar de controlarlo», sección «Otros dispositivos»; el chip del reproductor dice «En …». Recap: botón «Rebobinar» en la intro (`LocalRewind`, sonido `res/raw/recap_rewind.ogg` sintetizado por Claude, 1,25 s; la historia corre hacia atrás con líneas de cinta y ◀◀ y pasa a la siguiente; con «Reducir movimiento» solo 0,4 s; sin sonido si está silenciado). · 2.5.5 resumen del Recap (`RecapSummaryScreen` + `SummaryCard` en `Recap2026.kt`): al acabar la despedida (o tocar a la derecha en ella) `summary = true` y sale una tarjeta en proporción 0,58 (crema, banda coral con el año de pie, foto del artista n.º 1 sobre formas de la paleta, «Tus artistas» y «Tus canciones» 1–5, «Minutos en bucle», «Tu género», franja con la marca), grabada en su propia `GraphicsLayer` para «Compartir»; «Ver otra vez» vuelve a la primera historia y la flecha a la despedida; suena la canción n.º 1. Captura `sonora_recap_12_summary`. · 2.6.0 Kalena Connect como Spotify Connect (vídeos de Rubén con Spotify en móvil y tablet a la vez): `KalenaConnect.watch()` funciona solo con Kalena en primer plano (`ProcessLifecycleOwner`); sin nada sonando aquí (`localBusy`: reproduciendo o cargando con `playWhenReady`) mira `GET /Sessions` cada 3 s y, si otro Kalena del usuario suena (no «caducado»: `LastPlaybackCheckIn` de hace más de 90 s), lo sigue solo (`control`); siguiéndolo, lo lee cada 1,5 s e interpola cada 250 ms, y vuelve a este dispositivo tras 4 lecturas sin él, caducado o sin canción. El segundo se ancla sin depender de los relojes (`settle`: el mismo informe conserva su instante; uno nuevo tiene como mucho la antigüedad desde la lectura anterior; el primero, la del check-in hasta 12 s); tras cada orden, `HOLD_MS` 3,5 s sin que las lecturas la deshagan. `RemoteControl` añade `play` (PlayNow/PlayShuffle, hasta 100 ids alrededor de la elegida), `enqueue` (PlayNext/PlayLast), `setShuffle` (`SetShuffleQueue`) y `cycleRepeat` (`SetRepeatMode`): `PlayerConnection.play/playNext/addToQueue/setShuffle/cycleRepeat` van al otro dispositivo mientras se sigue; quitar/mover/vaciar la cola no actúan sobre él (`isRemote`). Kalena obedece `SetShuffleQueue` y `SetRepeatMode` (nuevos en `SupportedCommands`), PlayShuffle activa el aleatorio después de la cola (como al reproducir aquí) y `PlaybackReporter` informa al cambiar aleatorio o repetición; el estado remoto lee `PlayState.RepeatMode`/`PlaybackOrder`. Empezar a sonar aquí siguiendo otro (`localState.isPlaying` pasa a true) deja de seguirlo y lo pausa. «Desconectar» (`disconnect`) no vuelve a seguir ese dispositivo hasta que cambie de canción. Elegir otro dispositivo mientras se sigue uno pasa la música del seguido al nuevo (`moveBetween`). Selector (`DevicePickerSheet`): título «Kalena Connect», `CurrentDeviceCard` (dispositivo donde suena, etiqueta, canción con `EqualizerBars`, icono en el color de acento; la flecha despliega el volumen —del otro con `SetVolume`, de este con STREAM_MUSIC— y «Desconectar»), filas simples `ConnectRow` («Este teléfono»/«Esta tablet» según `smallestScreenWidthDp` ≥ 600, salidas conectadas, «Automático» solo si se forzó una salida, otros dispositivos, Bluetooth vinculados) y botón fijo «Buscar dispositivos Bluetooth» (pide el permiso o abre el selector de salida de Android). El chip del reproductor muestra el dispositivo seguido con su icono y nombre en el color de acento (también con el chip de salida desactivado). · 2.6.1 Kalena Connect fiable y fluido: los cambios de dispositivo se lanzaban con el `rememberCoroutineScope` del selector y se cancelaban al cerrarlo (a veces no pasaba nada o se quedaba a medias); ahora `KalenaConnect.moveTo`/`bringHere` corren en su propio ámbito (`moveLock`), avisan por `notices` (los muestra `SonoraRoot`) y se confirman con `expect` (`Pending`: las lecturas que aún no reflejan una orden se ignoran hasta que la reflejan o vence el plazo, 4 s; empezar canción, 10 s); si el destino no empieza en 10 s, la música sigue aquí («… no respondió»). `transferHere` pausa primero el otro y toma el segundo tras la pausa, sin dejar de mostrarlo hasta que suena aquí. Sincronía: con administrador, `SyncManager.watchSessions` envía `SessionsStart` («0,1000») y Jellyfin empuja «Sessions» en cada cambio (`sessionsPush`, filtrado por usuario, procesado como mucho cada 200 ms); sin empujes recientes (4 s) se lee `GET /Sessions` cada 1 s siguiendo y cada 3 s sin seguir. Reloj propio de la posición (`retime`/`clockPosition`): canción nueva, pausa u orden saltan; diferencias de 120 ms a 3 s se absorben acelerando o frenando el reloj durante max(1 s, 2,5×error) (nunca retrocede); `RemoteControl.positionNow` hace que `currentPositionNow` (letra y karaoke, cada fotograma) lo lea en vivo en vez de a saltos de 250 ms. En el dispositivo que obedece, un único `MediaController` se reutiliza 60 s (`withService`; antes uno nuevo por orden y 1,5 s de espera con el candado cogido, así que las órdenes seguidas se retrasaban). `SyncManager.reconnectNow` reconecta el socket al volver Kalena a pantalla sin esperar el reintento (hasta 60 s). · 2.6.5 inicio del Recap (`RecapStartScreen`): antes de las historias (`started = false`, sin barras ni temporizador) una pantalla tinta con carretes de arcos de la paleta que giran, «<Nombre>, tus últimos meses ya están grabados.» y un botón lima de 132 dp con ◀◀ en el centro, obligatorio; suena en bucle `res/raw/recap_ambient.ogg` (16 s, acordes suaves con siseo de cinta, sintetizado por Claude; `RecapMusic.playAmbient/stopAmbient` con `MediaPlayer`, volumen 0,7, respeta silencio, pausa y segundo plano). Al pulsar: se apaga el ambiente, suena `recap_rewind.ogg`, los carretes giran hacia atrás y el botón da una vuelta (1,25 s; 0,4 s con «Reducir movimiento») y empieza la intro («<Nombre>, ya está rebobinado.»). El botón deja de estar dentro de la intro. Capturas `sonora_recap_00_start` y `00b_rewinding`. · 2.6.5 la música sigue a los auriculares (`KalenaConnect.handoff`): al pausarse por «becoming noisy» (`PlaybackService.onPlayWhenReadyChanged`) el dispositivo escribe en las display preferences del usuario `kalena-handoff` (`CustomPrefs` device + at); un `AudioDeviceCallback` (en el hilo principal, sin contar los ya conectados al arrancar) detecta auriculares nuevos (A2DP, BLE, cable, USB) y, con `AppSettings.followHeadphones` (clave `follow_headphones`, activado), lee la nota (hasta 4 intentos cada 1,5 s; válida 20 s y de otro dispositivo), pone aquí su cola desde `NowPlayingQueue` en su posición con un `MediaController` propio (solo si aquí no suena nada), borra la nota y manda al otro `GeneralCommand` «DisplayMessage» con cabecera `kalena-handoff` y el id de este dispositivo; al recibirlo, el otro pasa a controlar este (`control`). «DisplayMessage» añadido a los comandos admitidos. · 2.7.0 nota de Jorge: iconos propios de la barra (`ui/navigation/NavIcons.kt`, rejilla 24 × 24, trazo redondeado; `TopLevel.selectedIcon` con la versión rellena en la pantalla activa, también en el botón Inicio de la barra plegada); Identificar con la nota de Jorge sin redibujar (`IdentifyIcon` / `IdentifyIconFilled`, trazado propio 0–520 × 0–1023 en un viewport de 1409 para que mida lo mismo que los demás, dos ondas a la izquierda del palo), también en el botón central; animación de `IdentifyOrb`: por lado 4 arcos verdes a la vez que nacen junto al botón cada recorrido/4 (2,2 s izquierda, 2,5 s derecha), se desplazan en línea recta 1,05 radios sin crecer ni cambiar de grosor, aparecen rápido y se desvanecen hasta el final; largo al azar entre 25 % y 100 % de 116° (dos seguidos nunca a menos del 25 %) multiplicado por el nivel del micrófono (`Listening.level`); el botón respira (+6 %, 0,9 s) con resplandor que late; con «Reducir movimiento» arcos fijos y botón quieto, en reposo arcos fijos tenues. Barra de navegación (Ajustes): sin la fila «Posición 4» y con la nota de que Identificar y el perfil van fijos al final. `DeviceNames.withOwner` deja el nombre de Android tal cual si ya lleva dueño («… de X», «X's …»). La 2.6.6 (música del Recap más animada) se revirtió: el Recap está aparcado y esa música espera en el commit f261299. · 2.8.0 «Editar» (`data/edit/SongEditor.kt`, `LrcWriter.kt`, `ui/edit/SongEditDialog.kt`): desde `SongActionsSheet` (no en Coche; visible si `UserProfile.isAdministrator` o `canManageLyrics` = `Policy.EnableLyricManagement`). Datos: `GET /Items/{id}` como JSON entero, se cambian Name, Artists/ArtistItems, AlbumArtist/AlbumArtists, Album, Genres/GenreItems, ProductionYear, IndexNumber, ParentIndexNumber y `LockData = true`, y `POST /Items/{id}` (Jellyfin reemplaza todos los campos que recibe). Letra: `LrcWriter` la escribe en LRC (con `<mm:ss.xx>` por palabra si los tiene) y `POST /Audio/{id}/Lyrics?fileName=<archivo>.lrc` (texto plano); después se bloquea la canción y se lee de vuelta: si Jellyfin sigue mostrando otra (un .lrc junto a la canción gana si «Guardar letras en carpetas de medios» está desactivado o la carpeta es de solo lectura) → `LyricsSaveResult.Shadowed` y se explica qué activar. Copia en DisplayPreferences `kalena-edits` (cliente `kalena`): `info:`/`lyrics:` lo editado e `info-original:`/`lyrics-original:` lo de antes (se guarda una vez; `\u0000` = no tenía letra) para «Recuperar…»; `LyricsRepository.reconcile` vuelve a subir la letra editada solo si Jellyfin devuelve otra vez la original (respeta cambios posteriores hechos en otro sitio). Prueba previa con Jellyfin 12.2 (`.github/workflows/edit-probe.yml`, `e2e/probe-edit-persistence.py`, `e2e/probe-embedded-lyrics.py`): bloqueada, la edición aguanta escaneo, archivo cambiado y «reemplazar todos»; sin bloquear se pierde con los dos últimos; letras incrustadas (FLAC, M4A, MP4 E-AC-3) se sustituyen y, bloqueadas, aguantan «reemplazar todos»; no administrador → 403, con «Gestionar letras» puede subir letras. · 2.8.1 artistas al estilo Spotify (`ui/components/ArtistLinks.kt`): `ArtistLinksText` pinta los artistas de la canción con un `LinkAnnotation.Clickable` por cada uno que tiene id (subrayado al pulsar) en el reproductor completo; `ArtistPickerSheet` (hoja esmerilada con foto redonda) para «Ir a los artistas» en `SongActionsSheet` y para el subtítulo de `SongScreen` y `AlbumScreen` cuando hay más de un artista con página (`withPages()`); con uno solo se abre directamente como antes.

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
  tipografía. Apertura: `StartIntro` (1,7 s, una vez por arranque: logo con zoom y giro suave, el
  nombre sale de detrás, ambos se desvanecen creciendo un poco; con «Reducir movimiento», solo
  fundido). La comprobación de actualizaciones y la entrada de la primera pantalla esperan a que
  termine (`StartIntroState.done`).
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
  y `LyricsView`. Tema «Negro» (AMOLED) y color dinámico (Material You, Android 12+).
