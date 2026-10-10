# Kalena — contexto para retomar el trabajo

Lee también `docs/TECNICO.md` (arquitectura, historial y decisiones) y `README.md`.

> Este archivo se actualiza en el mismo commit que cada cambio (estado, pendientes, reglas nuevas),
> igual que el historial de `docs/TECNICO.md`. La versión exacta está siempre en
> `app/build.gradle.kts` (`versionName`).

## Estado actual
- Última versión al escribir esto: 2.14.0. La numeración se reinició en 1.0.0 tras la 2.2.3.
- «Buscar letra y tiempos» en Editar → Letra (decidido por Rubén, por fases con aprobación entre ellas): fase A (2.12.4) la capa de datos, fase B (2.13.0, hecha) la interfaz con el estilo actual de Kalena, fase C la medición (pendiente). LiriQo solo bajo petición en el editor y con un ajuste desactivado de serie; LRCLIB de respaldo y sin cambios. La letra elegida es el texto canónico (no cambia ni un carácter); de las versiones estimadas solo se usan los tiempos de línea, siempre mostrando su procedencia y que son estimadas; nada se guarda en Jellyfin sin «Guardar». Apple Music está comprobada con una canción; KuGou y QQ Music, sin comprobar. Fuera de este trabajo: reproductor, «Preparar todas las canciones», la IA y el formato de guardado.
- Editar → Letra guiado (2.14.0; Rubén: «todo lo que es manual ahí es un lío», «prefiero que lo haga la IA o una API», con su plantilla de 5 pantallas del 10-oct): Buscar letra (título y artista, versiones con portada, fuentes y % de encaje; la misma letra de varias fuentes en una tarjeta) → Vista previa → Buscar sincronización (fila por fuente, «Mejor resultado encontrado» y comparación palabra a palabra con otra fuente) → IA solo si faltan las palabras → Karaoke final (Palabras/Líneas, «Mostrar tiempos», «Guardar en Jellyfin», «Exportar LRC», «Información y confianza»). Lo manual queda en el menú («Edición manual»). LiriQo se pregunta una vez al buscar (sigue desactivado hasta que diga que sí). Sin Genius (no deja coger la letra) ni sílabas (Kalena guarda por palabra). IA rápida (Rubén: «20 minutos para una canción por líneas y 4 o 5 como mucho para unas que vaya por palabras»), medida el 10-oct con el código Kotlin del móvil en GitHub (e2e/ia-kotlin; 2 núcleos, 1 hilo): por líneas solo los trozos cantados (alignLines) tardó 17 min (Never Be the Same, 5 de 56 líneas con el umbral 0,30, 92 % a ≤ 150 ms) y 24 min (Ain't In LA, 0 de 53 líneas); repasar las 38 palabras en que Apple Music y QQ Music no coincidían tardó 21 min y no decidió ninguna, y Apple ya acertaba 37 de 38 (99 % de 284 palabras a ≤ 150 ms de Jellyfin). Por eso la 2.14.0 no usa alignLines (sigue la IA de antes) ni repasa palabras con IA: solo las marca como dudosas. Pendiente: la curva por umbral y por qué en Never Be the Same eligió KuGou y no Apple Music (el medidor ya lo da; la ejecución no arrancó en GitHub).
- Letras entre dispositivos (2.14.0; Rubén: «que se sincronicen los cambios de letra entre dispositivos»): las letras se guardan en Jellyfin; el fallo era que la copia del móvil se mostraba sin volver a preguntar. Ahora se muestra al momento y se comprueba con Jellyfin (como mucho cada 2 minutos por canción; al reproducir, una vez por sesión); sin conexión, la del móvil. Fuente KalenaZuneki (2.14.0, Rubén): solo en los títulos «Buscar», «Biblioteca» e «Identificar canción».
- «Sincronizar palabras con IA» (2.9.0, decidido por Rubén: «que vaya en Kalena», «lo mejor que tengas», «prefiero que tarde y lo haga bien»): en «Editar letra», la IA escucha la canción **en el propio móvil** y pone tiempo a cada palabra de la letra escrita; sin servidor ni límites. Modelos de máxima calidad (MelBand RoFormer karaoke y voces + MMS de Meta) en ONNX, descargados la primera vez desde las versiones del repositorio público `RubenGB99/kalena-addons` (`movil/`), comprobados con SHA-256 (versión int8, ~860 MB, misma precisión que la completa; trozos de 2,5 s para que quepa en la memoria de un móvil: ~2,6 GB); se pueden borrar en Ajustes → Letras. Corre en segundo plano con notificación; el resultado se aplica en el editor y se guarda con «Guardar» (como cualquier edición). Las líneas dudosas se quedan como estaban. Coros entre paréntesis = se sincronizan aparte. 2.9.1 (Rubén: «se me calienta el móvil», sin perder precisión): mitad de núcleos sin espera activa y descansos cuando el móvil se calienta; mismo resultado, más lento. 2.9.5 (Rubén: «algunas líneas las ha clavado, en otras se ha adelantado»): las palabras puestas en silencio pasan al arranque real de la voz, cifras leídas como se cantan y «Consejos» en la tarjeta. 2.10.0 (Rubén: sincronizar a mano «es un lío»; aprobó las capturas simuladas): «Letra» en tres pasos, Escribir / Sincronizar (IA o tocando) / Revisar (karaoke, «Dudosa», ajustar una línea en bucle). Batería (Rubén: «que la IA no chupe tanta batería»): reutiliza la separación al repetir una canción, pausa con batería baja y opción «Solo mientras se carga». 2.12.0 (Rubén: «no quiero estar semanas para configurar todas las canciones una a una», quiere el karaoke «como en Apple Music» y «lo más preciso posible»): «Karaoke para toda la biblioteca» en Ajustes → Letras: LRCLIB sincronizada solo para las canciones **sin ninguna letra** (validada; nunca sobrescribe) guardada en Jellyfin y, opcional, la IA palabra a palabra solo sobre esas, cargando y con Wi-Fi, más escuchadas primero, con el resultado **pendiente de revisar** en el editor (nunca se guarda sola; 2.12.2); karaoke estimado por sílabas en el reproductor (problema abierto: el reparto estimado se ve igual que unos tiempos reales; corrección propuesta aparte, sin aplicar, porque el reproductor queda fuera del encargo); umbral de confianza 0,30 provisional hasta medir con varias canciones (kalena-addons quedó en 0,10/0,20 sin tocar). Desde el 10-oct, encargo de rediseño de letras por fases (Rubén): cada fase con informe y su aprobación antes de la siguiente; sin commits salvo push a la rama de trabajo para pruebas; sin tocar reproductor, navegación, biblioteca, tema, kalena-addons ni el formato de Jellyfin; canciones de referencia candidatas (no validadas hasta que Rubén las confirme): SWIM — BTS, Ain't In LA — ADÉLA, My Heart Will Go On — Céline Dion, Rolling in the Deep — Adele, Don't Go Yet — Camila Cabello, Hotel Yorba — The White Stripes; tolerancia provisional de −2 puntos en precisión y cobertura para optimizaciones. Medición (2.12.3): «Detalles» de la IA en el móvil da los tiempos por fase en el teléfono de Rubén; en GitHub, `ia-canciones` (una máquina por canción, umbral fijo 0,30 por defecto) da tiempos por fase y cobertura/precisión por umbral, siempre preliminares hasta validar las referencias. Webs con karaoke palabra a palabra (Apple, Musixmatch, NetEase/QQ) descartadas: de pago, sin permiso o no oficiales. Pegar una letra con tiempos (LRC) en «Escribir» tiene que verse siempre (Rubén la usa; 2.12.1).
- Kalena Letras (complemento de Home Assistant, en `RubenGB99/kalena-addons`): fue la primera prueba de la IA en el mini PC de casa (lento: 38 min por canción); Rubén prefirió llevarla a Kalena y que su hermano lo desinstale. El repositorio sigue sirviendo para las pruebas automáticas de la IA y para preparar y publicar los modelos del móvil.
- Nota de Jorge del 9-oct (2.11.0; Rubén eligió): portadas animadas solo en cuadrícula de Álbumes (también en Coche), cabecera del álbum y reproductor; KalenaZuneki solo en títulos (Regular); el título de la canción del reproductor la llevó en 2.11.0 y Rubén la quitó en 2.13.2; orden de playlists guardado en Jellyfin; interruptor de Favoritos; Identificar con nota más grande.
- Sin géneros (2.9.0, pedido por Rubén: «no quiero ni rastro»): no aparecen en ningún sitio de la app; «Según tu estado de ánimo» se mantiene y los usa solo por dentro.
- Código: `RubenGB99/KALENA` (privado). Versiones: `RubenGB99/kalena-releases` (público, solo la
  APK y sus novedades). El usuario de GitHub antes era `RubenGB-Koala`.
- Paquete del código `com.rubengb.kalena`; el `applicationId` sigue siendo `com.rubengb.sonora` a
  propósito (cambiarlo rompería la instalación existente).
- Kotlin, Jetpack Compose, Media3, Navigation, Coil, Haze, DataStore. Sin compilación local: todo se
  compila en GitHub Actions.

## Cómo se trabaja
- Rubén autoriza subir los cambios **directamente a `main`** (sin pull request), también desde la
  rama asignada a cada sesión de Claude Code: trabajar en esa rama y llevarla a `main` con un
  push «fast-forward». Los cambios solo de documentación llevan `[skip ci]` para no publicar una
  versión vacía.
- Cada push a `main` compila, pasa los tests, firma la APK y la publica en `kalena-releases` como
  «Kalena X.Y.Z» (etiqueta `vX.Y.Z`), borrando la versión anterior. `[skip ci]` en el commit evita
  compilar.
- La prueba en emulador con Jellyfin real (workflow «End-to-end») se lanza solo cuando hace falta;
  capturas en la rama `e2e-logs`, registros de compilación en `ci-logs`.
- Firma: clave privada solo en los secretos de GitHub (`SONORA_KEYSTORE_BASE64`,
  `SONORA_KEYSTORE_PASSWORD`, `SONORA_KEY_ALIAS` = `kalena`, `SONORA_KEY_PASSWORD`,
  `SONORA_OLD_KEYSTORE_BASE64`) con rotación de firma (`keystore/kalena-signing.lineage`). Nunca
  debe haber claves en el repositorio.
- `RELEASES_TOKEN` (permiso solo sobre `kalena-releases`) caduca el 29/09/2027: renovarlo entonces.
- El actualizador compara el número interno de compilación (`<!-- kalena-build: N -->` en la
  publicación); las novedades salen de la entrada del historial de `docs/TECNICO.md`.

## Reglas de Rubén
- Portadas de estados de ánimo: ilustraciones de Rubén en `res/drawable-nodpi/mood_*.webp`; el nombre, icono y logo los dibuja Kalena encima (no van en la imagen).
- Logo: siempre la forma oficial (`kalena_logo*.png`), nunca redibujarlo. Color: el de la paleta
  (la predeterminada «Kalena» = #3D7F7E); el icono, #3D7F7E sobre negro. El nombre «Kalena» es
  siempre la imagen oficial (`kalena_wordmark.png`), nunca una tipografía.
- Con cada versión, añadir también su entrada en `docs/changelog.json` (tipo novedad / mejora /
  arreglo, fecha ISO): es el historial que se ve en la pantalla de actualización y en Perfil →
  Actualizaciones (va dentro del APK). Desde 2.0.0 se muestra en dos bloques, «Novedades» (novedad y
  mejora) y «Arreglos»: **cada versión se publica con sus Novedades y, si los hay, sus Arreglos**.
- Con cada versión, añadir también su entrada en `docs/NOVEDADES-JORGE.md` (arriba, en «Versiones
  nuevas»): número de versión y qué cambia o se añade, en lenguaje sencillo y sin detalles técnicos,
  para compartirlo con Jorge (JorgeLion, que colabora en el diseño).
- Subir la versión con cada cambio: pequeño +0.0.1; moderado, la última cifra al siguiente 5 o 0
  (1.0.1 → 1.0.5, 1.0.5 → 1.1.0); grande, siguiente «.0» de la cifra del medio (1.0.x → 1.1.0).
  Cada cifra va de 0 a 9.
- APK con nombre `Kalena-<versión>.apk`, entregada al terminar cada cambio.
- No tocar nada que no se pida; mantener la estética One UI.
- Seguridad: nada de contraseñas en texto plano ni credenciales o tokens en código o registros;
  HTTPS y almacenamiento seguro.
- Comunicación en español.

## Plan en curso (tanda de octubre, 20 puntos de Rubén)
Se hace por bloques; cada bloque se publica como versión propia. Marcar [x] al publicarlo.
- [x] Bloque A (1.1.0; 11, 13 y 14 ya estaban hechos) — Ajustes rápidos: quitar «Transparencia del cristal» (Apariencia) (9); quitar
  «Selector de salida de Android» y «Detalles de audio» (Conectar a un dispositivo) (13); botón
  atrás visible en las categorías de Ajustes (17); barra de progreso usable en pausa (14);
  portada circular del minirreproductor (11).
- [x] Bloque B (1.1.0) — Primera pantalla (conectar servidor): logo y «Kalena» más grandes y algo más
  arriba, tipografía con personalidad para «Kalena», animación de entrada breve (6, 7). El logo
  es siempre el archivo oficial (`kalena_logo*.png`), nunca redibujado (19).
- [x] Bloque C (1.2.0) — Cristal esmerilado («frosted glass») en barras, minirreproductor, paneles y
  diálogos; Oscuro y Negro con el mismo tratamiento; resto de temas con su acento (8). Referencia:
  vídeos de la barra de Samsung Health (claro y oscuro).
- [x] Bloque D (1.2.0) — Reproductor en Tablet: jerarquía MINI → INTEGRADA (panel lateral) → COMPLETA;
  la completa solo desde la integrada y al cerrar vuelve a la integrada; transiciones con
  continuidad de portada/textos/controles; panel de anchura equilibrada; barra inferior centrada
  y proporcionada en el espacio libre junto al panel; completa con portada, info, controles,
  progreso, vista previa de letra y cola (1–5, 12). En Móvil y Coche no hay vista integrada.
- [x] Bloque E (1.2.0; el 16 ya funcionaba: pedir a Rubén un caso concreto si falla) — Conexión y navegación: no entrar en «sin conexión» si hay red y Jellyfin solo
  va lento o falla un momento (15); atrás vuelve a la pantalla exacta de origen conservando el
  scroll (16).

## Kalena Recap (en construcción, decidido con Rubén el 6/10/2026)
Resumen anual tipo «Wrapped», con diseño propio de Claude (no copiar el de Spotify) y distinto cada año.
- Datos: **solo lo escuchado en ese año** (nada de contadores «desde siempre»). Fuente: historial propio de
  Kalena (`ListeningLog`, desde 1.8.5) compartido entre dispositivos por la cuenta de Jellyfin
  (`ListeningLogSync`). El plugin Playback Reporting está activo desde el 6/10/2026, pero el administrador
  es el hermano de Rubén: su API probablemente exige ser administrador, así que no se depende de él.
  Confirmado por Rubén al revisar la nota de Jorge (6/10/2026): se sigue con el historial propio y el
  nombre «Kalena Recap». Lo escuchado sin conexión se guarda y se sube al volver la conexión (1.9.0).
- El Recap 2026 se presenta como **«tus últimos meses»** (hay datos desde el 6/10/2026); el año completo,
  desde 2027.
- Jorge (hermano de Rubén) propone cambios con notas en PDF hechas desde otra conversación; Rubén las
  pasa aquí y decide. Su boceto de «Identificar canción» se aplicó en 2.1.0.
- Acceso: icono en la cabecera de Inicio (arriba a la derecha), opción D: anillo de colores con la portada de
  la canción del año dentro y etiqueta del año, 64 dp; la portada sale **borrosa hasta ver el Recap entero**
  (se recuerda por año). Visible del 1 de diciembre al 15 de enero. Solo en vertical: Móvil, y en Tablet la
  pantalla del Recap se pone en vertical; nunca en Coche.
- Historias a pantalla completa (barritas arriba, tocar para avanzar/volver, mantener para pausar), fondos
  coloridos con formas geométricas animadas, «Compartir esta historia», sonido con botón de silencio.
  Música de cada historia: fragmento de la canción relacionada (pausa lo que sonaba y lo reanuda al salir).
- Historias previstas: intro, minutos, edad sonora (una **edad de 1 a 100** según lo
  antigua que es la música escuchada, no una década: actual ≈ 20–40, años 70–80 ≈ 60–80), canciones distintas + juego de
  adivinar el n.º 1, canción principal, **Top 5 apareciendo del 5 al 1, 5 s cada una** (con su música),
  álbumes y álbum principal, artistas (5 apareciendo en círculos) y artista principal, carrera por meses,
  racha de días, cierre con el año y el logo; playlist del año. Posible «club» si Rubén aporta ilustraciones.
- Resumen final (2.5.5, pedido por Rubén con una muestra del Wrapped): tras la última historia, una tarjeta
  (no es una historia) con el artista n.º 1, top 5 de artistas y de canciones, minutos y canciones distintas; diseño propio del
  Recap (año de pie en una banda, formas de la paleta), para compartir o volver a verlo.
- Inicio del Recap (2.6.5, pedido por Rubén): pantalla propia antes de las historias con música ambiental
  (bucle compuesto por Claude) y un botón «Rebobinar» grande en el centro, obligatorio; no es una historia.
- Voz propia (2.4.2, en prueba con Rubén): el Recap habla como un disco que se rebobina (rebobinar, en bucle,
  volumen, cara A / cara B), cercano y con algo de humor; evitar las frases típicas del Wrapped.
- Descartado: vídeo de un artista, podcasts, comparaciones con el resto del mundo.
- Fases: 1) historial + vista de pruebas (Ajustes → Acerca de → «Kalena Recap (pruebas)», **quitarla cuando
  el Recap funcione**) — hecho en 1.8.5; 2) historias — hecho en 2.3.0 (`RecapActivity` + `Recap2026`, diseño aprobado
  por Rubén el 6/10/2026 con el vídeo de muestra v2); 3) música, compartir, playlist e icono — hecho en 2.4.0. La
  vista de pruebas sigue hasta que el icono de Inicio aparezca (1 de diciembre) y Rubén confirme que todo va bien.
  Antes de programar las historias, mandar a Rubén un vídeo de muestra del diseño para aprobarlo.

## Kalena Connect entre dispositivos (desde 2.5.0, en prueba con Rubén)
Como Spotify Connect, pero a través del propio Jellyfin del usuario (sin servidores nuevos). Cada Kalena se anuncia
como controlable y obedece las órdenes que le llegan por el WebSocket; desde «Conectar a un dispositivo» se ven los
otros dispositivos del mismo usuario y se puede pasar la música (misma cola desde la canción actual, mismo segundo;
el de origen se pausa) o controlarlos (play/pausa, siguiente/anterior, barra, saltar en la cola, volumen).
Nombres decididos por Rubén: «modelo de Nombre» («Tab S10 FE de Rubén», «S26 Ultra de Rubén», «Buds4 de Rubén»),
sin «Galaxy». Límites conocidos: el otro dispositivo tiene que tener Kalena abierta o sonando (Android corta la
conexión de las apps paradas); hay ~1 s de retardo; la ecualización y la calidad son de cada dispositivo.
Desde 2.6.0 funciona como Spotify Connect (Rubén lo enseñó con dos vídeos de Spotify grabados a la vez en móvil
y tablet): con Kalena abierta y nada sonando en ese dispositivo, el reproductor **sigue solo** al otro Kalena que
suena (misma canción, segundo, letra y pausa) y el chip de abajo a la izquierda dice en color dónde suena; todos
los botones y las canciones que se elijan van allí; en la ventana «Kalena Connect» (tarjeta arriba con el
dispositivo donde suena, debajo «Este teléfono»/«Esta tablet» y los demás, abajo «Buscar dispositivos
Bluetooth») se mueve la música en ambos sentidos en el mismo segundo. Solo suena uno: empezar aquí pausa el que
se seguía. «Desconectar» (tras la flecha de la tarjeta) deja de seguirlo hasta que cambie de canción. Ojo: si
otra persona usa la misma cuenta de Jellyfin, su Kalena también se seguiría; si molesta, valorar un ajuste.
2.6.1 (Rubén: «a veces no funciona el cambio y no sincroniza bien y fluido»): los cambios ya no dependen de la
ventana (se cancelaban al cerrarla) y se confirman; Jellyfin empuja los cambios de sesión por el socket (solo si
la cuenta es administradora; si no, se consulta cada segundo); la posición va con reloj propio corregido suave.
Límite que queda: un dispositivo con Kalena cerrada o dormida en segundo plano puede no recibir órdenes.
Desde 2.6.5 la música sigue a los auriculares (de la tablet al móvil o al revés, en 20 s, con Kalena abierta en el
destino; nota `kalena-handoff` en Jellyfin); el de origen se queda siguiendo al otro. Ajuste «Seguir la música
con los auriculares» (activado). Pendiente de moldear con Rubén tras probarla.
2.9.0 (Rubén, con vídeo: los dispositivos «aparecen y desaparecen constantemente»): la lista mezclaba dos fuentes
que no coincidían (lo que empuja Jellyfin y la consulta de la ventana cada 3 s, que dejaba fuera los inactivos más
de 16 min); ahora ambas listan también los inactivos (Rubén lo prefiere así) y un dispositivo solo se quita si deja
de verse 12 s. Además (pedido por Rubén) al desconectar los auriculares la música
se pausa y al volver a conectarlos sigue sola si es antes de 30 min; el ajuste «Reanudar al reconectar
auriculares» pasa a venir activado.

## Logo de Dolby Atmos (2.9.0)
Rubén mandó el logo oficial y lo pidió primero en la etiqueta de calidad del reproductor y luego en los álbumes
«como Tidal y Apple Music», solo en la página del álbum (no en las listas: se probó y lo descartó): junto a la
etiqueta de calidad si alguna canción del álbum es Atmos.

## Portadas animadas (desde 2.3.5)
Desde 2.9.0 (Rubén lo eligió sitio a sitio) solo se mueven en el reproductor (móvil y panel de la tablet, también
en pausa) y en las cabeceras del álbum y de la ficha de canción (Android 9+); en playlists, artistas,
minirreproductor, listas, sin conexión y con «Reducir movimiento», fijas. Características recomendadas a Rubén para subirlas a Jellyfin:
WebP animado en bucle, cuadrado de 800×800 px (600–1000), menos de 3 MB (máximo 5), 3–10 s con bucle sin
cortes, 24 fps (15–30), sRGB sin transparencia, y un primer fotograma que funcione como portada fija.

## Pendiente o conocido
- Identificar canción: FASE DE PRUEBA con AudD (1.5.0). ShazamKit descartado (Apple Developer de
  pago). AudD por REST directo desde la app (`api.audd.io`, multipart, `return=apple_music,spotify`,
  `market=es`), sin SDK. El token NO está en el repo ni en el APK: se escribe en la propia pantalla y
  se guarda cifrado con el Keystore (`AuddTokenStore`). Clip de 10 s en RAM (WAV en memoria), una
  petición por intento (sin reintentos), la grabación se borra al terminar. Spotify: solo la URL
  que devuelve AudD, ofrecida si es una URL de pista válida y es la misma canción (ISRC igual; sin
  ISRC, título y artista). Sin puntuación de confianza (AudD no la da en este endpoint). Registro
  de prueba (solo metadatos) copiable desde la pantalla. Cuota agotada → no se envía nada más.
  Empieza SOLO por acción del usuario (también al restaurar la app: estado inicial «Idle»).
  PENDIENTE: probar 30–40 canciones con los 300 créditos del trial, decidir plan Indie; después,
  mover el token a un Cloudflare Worker (solo cambia `AuddEndpoint`). Condiciones de uso de AudD
  para uso continuado: preguntadas por correo (ver conversación).
- Confirmar en el móvil la 1.0.5: barra que se contrae (Móvil), estilos de la barra de progreso y
  píldoras intercambiadas (Tablet).
- Confirmar la 1.0.6: llega la notificación de versión nueva (se verá con la siguiente versión
  que se publique, en unos 30 min como mucho y con la app cerrada).
- Resuelto: la actualización 1.0.0 → 1.0.1 desde la propia app funcionó bien.
- Decisión de Rubén: el modo Tablet solo tiene que funcionar en tablets (cada modo es para su
  dispositivo); no hay que adaptarlo a móviles.
- Los commits antiguos (p. ej. `7db5f36`, que añadió la clave de depuración antigua) siguen
  accesibles en GitHub por su SHA, pero solo para quien tenga acceso al repositorio privado.
  Decisión de Rubén: no pedir a GitHub Support que los borre (el repositorio nunca fue visto por
  nadie y la clave antigua ya no sirve para actualizar Kalena).
