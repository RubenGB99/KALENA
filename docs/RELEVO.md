# Relevo — dónde se quedó el trabajo (17-dic)

## ★ AHORA (17-dic, noche) — 3.8.0 publicada con el OK de Rubén (PR #415, run 50132839945; lleva la 3.7.5)
- Todas las ventanas y hojas de Material en Material 3 Expressive con su movimiento, botones de icono
  oficiales, etiqueta de calidad nueva, verde musgo, Gemini fuera y el arreglo de deslizar a la cola.
- Comprobado en la sesión: pruebas de funcionamiento, auditorías de móvil y tablet y todas las capturas;
  revisión independiente hecha y arreglada. Comprobación completa lanzada: run 50121132509.
- `CardCoverSplitShots` falla solo con `-Pphoto` (también en 3.7.0); sin foto pasa.
- Publicada: completa run 50121132509, publicación run 50132839945; PR #414 cerrado sin fusionar.

## ★ AHORA (17-dic, madrugada) — 3.7.0 sin publicar, rama `leo/v370` (lleva la 3.6.96)
- Hecho con Rubén: Material 3 Expressive entero (piezas, menús por bloques, botones unidos, retoques),
  todo el movimiento de Material con los muelles de Google (también atrás con flecha y título del
  reproductor), los «•••» de las pausas en la letra de Material y dos frases cantadas a la vez encendidas
  juntas (Material y barra de Galaxy). Detalle: TECNICO.md, sección 3.7.0.
- **Pendiente de Rubén:** grabará mañana «Golden» (Harry Styles, está en lrc.red) en Kalena y en Apple Music.
  Con «La Falda» (Judeline, no está en lrc.red) Kalena iba igual de fluida pero 0,15–0,3 s tarde al empezar
  cada frase y hasta 0,5 s a mitad (medido alineando los vídeos por el sonido). Si con «Golden» sigue tarde, es
  el reloj de Kalena y hay que arreglarlo; si no, era la letra. Idea apuntada: Apple sube la letra ~0,5 s antes
  de cada frase; Kalena al empezarla.
- Después (17-dic): gesto de atrás de Android en el reproductor de Material y tarjeta de letra con dos frases sin
  encoger. Revisión independiente hecha y arreglada; Galaxy antes/después igual (294 capturas, solo la hora);
  comprobación **completa pasada** (run 49954619108, commit eb63b228). **PR #412** (lleva la 3.6.96, PR #411).
- **Publicada el 17-dic** con el OK de Rubén (PR #412, run 50016722025). Lo de la letra tarde era la letra de «La Falda» (con «Treat People With Kindness» va a tiempo). Siguiente: 3.7.5 (rama `leo/v371`, PR #414).

## ★ LEER PRIMERO — para Leo y para el hermano de Rubén (15-dic, tarde)

Rubén trabajó Material el 15-dic («yo ayudo a mi hermano con Material»).
- **Ya publicado:** la **3.6.92** de Leo (PR #408) lleva todo lo de la mañana: revisión completa (3.6.86),
  colores de Material con la regla «el color es el de la imagen que tienes delante» y pantallas sin imagen
  con **color fijo**, que eligió Rubén (3.6.90), y arreglos de la letra (3.6.91). Detalle en TECNICO.md.
- **Publicada también: 3.6.95** (PR #409, 16-dic, con el OK de Rubén: «Publica, como tenga que esperar a mi
  hermano me dan las uvas»; completa run 49666519317, publicación run 49675351687). Lleva:
  1. **Botones de la página de artista del color del logo** (Rubén: «los botones van del color del logo y
     ya»; «si el logo es demasiado oscuro busca un tono más claro»). Todos los artistas con logo; sin logo,
     blancos, como el nombre. El `keyColor` de Apple ya no decide (Adele: logo blanco).
  2. **Nombre del artista entero** («Sabrina Carpe…», «King Gizzard …»): se encoge hasta caber.
  3. **Duetos en la letra** (Rubén, con un vídeo de Apple Music): el cantante principal a la izquierda y
     los demás a la derecha, como Apple, según lo que traen las letras de Apple (lrc.red). En Material y
     en Galaxy (función, no solo aspecto: norma de Jorge del 18-nov); avisado en NOVEDADES-JORGE.
  4. **Colores de abajo** (Rubén, noche, con vídeos de Lola Indigo: «cada uno va por libre»): mini y barra de
     abajo del color de la canción que suena; la página de artista toda de su color (la canción que suena en un
     tono de ese color), sin logo botones blancos, el mismo color en móvil y tablet.
  - Comprobado: pruebas de lo tocado, capturas móvil y tablet, revisión independiente (dos fallos
    encontrados y arreglados: voces perdidas con coros desde Jellyfin; doble fundido de los botones),
    segunda revisión de los colores (seis fallos arreglados: barra que pasaba por gris, saltos de color
    de la página, contraste, imagen de Apple arriba). Con el código final (15-dic): la suite entera en
    sesión, 223 clases / 881 pruebas, 0 fallos (en grupos de 30 por memoria) y las auditorías de
    animación (AppAuditShots 10, AppAuditTabletShots 11, PlayerAuditShots 3) sin fallos.
    Completa de GitHub pasada antes de publicar. Sin comprobar: en aparatos de verdad.
- **Prueba sin publicar para que Leo decida** (rama `leo/atras-material`): el gesto de atrás de Android 14
  en el reproductor de Material (se encoge siguiendo el dedo antes de soltar). Rubén preguntó si Material es
  «lo suficientemente Material» como una app de Google; esto es lo que más falta. Otras ideas para el
  repaso: pantallas sin imagen coherentes, tamaño de los botones, restos del cristal.

> Para la sesión de Claude Code que siga, que continúa **Leo** (decide sobre todo Kalena, ver
> `CLAUDE.md` §0). Lee primero `CLAUDE.md` (manda) y luego esto. Siempre en español, sin jerga.

## 0. Ahora (7-dic)
- **3.6.50 publicada** (8-dic, PR #391, comprobación completa run 48124725998, publicación run
  48142548856; detalle en TECNICO.md). Actions: de los 10 $ de Rubén (8-dic) van ~215 min; quedan
  ~1.030. **Sin comprobar en los aparatos de Jorge:** si su móvil reproduce el 360 tal cual o
  Jellyfin lo convierte (la etiqueta diría AAC), el widget sin botones cortados, la Biblioteca del
  coche con sus álbumes. **Idea pendiente** (no pedida): logos de la Radio del coche más pequeños
  en móvil horizontal (solo cabe fila y media); Android Auto con «Dónde aparece» de Coche.
- **3.6.51 publicada** (8-dic, PR #392, run 48165980969): canciones solo en 360 convertidas
  (sonaban mudas), etiqueta de la pista que suena, vista previa de la letra. Que Jorge pruebe
  «It's ok I'm ok» (aviso «Se reproduce transcodificado» y que se oiga).
- **3.6.55 publicada** (9-dic, PR #393, run 48202977644): barra que se desliza, auroras, ✓ de
  Identificar y el arreglo de la sesión (ya no se cierra por un 401 sin comprobarlo; las canciones
  solo en 360 se saltan con aviso). Las pruebas descargan de la copia de Google de Maven Central
  (Maven Central daba 429 a GitHub). Jorge: probar la aurora de Identificar en la tablet.
- **iPhone, aparcado** (Jorge, 8-dic): hablado lo que costaría (Mac, cuenta de Apple de 99 €/año,
  máquinas Mac de GitHub a 10× minutos). Para Atmos en iPhone: web de Jellyfin en Safari o Infuse
  (E-AC-3 Atmos con audio espacial desde la 7.7.3); 360RA propio en iPhone, sin app conocida.
- **3.6.45 publicada** (8-dic, PR #389 y #390, comprobación completa run 48060409832, publicación
  run 48074176961). Rubén metió 10 $ en Actions el 8-dic: «no los malgastes» (CLAUDE.md §4).
  **Sin comprobar en el móvil de Jorge:** el widget real y el reinicio de reproducciones.
- **3.6.40 publicada** (7-dic, PR #388, publicación run 47723342935; incluye la 3.6.37): widget como
  el de Spotify (playlists a lo ancho abajo) y los botones arreglados (en el Samsung de Jorge,
  Android 17, los toques por `actionRunCallback` no llegaban: ahora botones de medios al servicio y
  las playlists por `WidgetPlayActivity`). **Sin comprobar en su móvil**: que suenen los botones y
  las playlists; si fallan, pedirle el «Registro del sonido».
- **Próxima actualización (Jorge, 6-dic, «todavía no hagas nada»; preguntarle los detalles antes):**
  elegir en qué modos salen las playlists; en el coche, otra vista de Playlists y Biblioteca (solo
  álbumes y artistas), quitar «Letra» y cambios en Radio.
- **3.6.36 publicada** (PR #387, publicación run 47702147874): canciones añadidas al principio solo
  en «Orden personalizado» (de una en una); hasta 6 en «A continuación» del widget; los toques del
  widget se apuntan en «Registro del sonido» (`widgetLog`). **Esperando el registro de Jorge**: los
  botones y playlists del widget no hacen nada (abierta, cerrada o en segundo plano, y ya antes de
  la 3.6.35). Si no aparece «Widget: tocado…», el toque no llega a Kalena.
- **3.6.35 publicada** (6-dic, PR #386, publicación run 47685874232): widget que llena su espacio
  con el aspecto de Galaxy o Material (`widget/WidgetLayout.kt`, capturas `widget/WidgetShots`
  redondeadas a mano) y las canciones añadidas a una playlist al final. Sin comprobar en los
  aparatos de Jorge: el widget real en su móvil y si su Jellyfin ponía las canciones arriba.
- **3.6.30 publicada** (6-dic, PR #384, comprobación run 47626590086, publicación run 47637919316),
  con el OK de Jorge al aspecto de Galaxy de las tres cosas (vio capturas y vídeo). Lleva dentro:
  - 3.6.20: buscador en Ajustes (PR #382).
  - 3.6.25: Identificar en Galaxy con los resplandores de Galaxia (PR #383).
  - 3.6.30: Coche como Android Auto (barra izquierda, Sonando, filas grandes) y el interruptor de
    Kalena Connect solo para el coche.
  - Sin comprobar en los aparatos de Jorge: el brillo y el desplazamiento al abrir un resultado
    del buscador; la animación real de Identificar con su historial y la tarjeta; Connect apagado
    en el coche (que no salga en la lista de los demás); la portada al abrir «Letra y cola» desde
    Sonando.
  - La foto fija «escuchando fuerte» de `GalaxyIdentifyShots.stills` sale igual que la de reposo
    (la prueba va un paso por detrás); el vídeo (`frames`) sí está bien. Arreglar la prueba.
- **Espacio de artefactos de GitHub:** lleno el 5-dic. El 6-dic, con el OK de Jorge, se borraron
  143 compilaciones de prueba de sep–nov (5,4 GB, guardadas 90 días con el flujo antiguo; hoy son 3
  días). Por si vuelve a llenarse, la entrada `shots` de android.yml también saca las capturas por
  el registro del run (líneas `SHOTS64`, un .tgz en base64; el movimiento `gid_*` como vídeo):
  `grep "SHOTS64 " log | grep -v "sed 's" | sed 's/^.*SHOTS64 //' | tr -d '\r\n' | base64 -d`.
  Varias clases separadas por comas. `MaterialShots.setGalaxy` ya es Galaxy de verdad.
- **Para la próxima actualización (Jorge, 6-dic, 19:21; «todavía no hagas nada»; antes de empezar,
  preguntarle el detalle de cada una):**
  - Que se pueda elegir dónde aparecen las playlists (en qué modos).
  - Modo coche: cambiar la vista de Playlists y añadir la Biblioteca (solo álbumes y artistas).
  - Modo coche: quitar la opción «Letra» (en Sonando, «Letra y cola»).
  - Modo coche: algunas modificaciones en Radio (preguntar cuáles).
  - Puede que añada más.
- **Pendiente:** micro cortes del coche de Jorge (esperar su «Registro del sonido» de la 3.6.13 antes
  de tocar nada); versión de la letra automática (esperar sus canciones).
- **3.6.14 publicada** (5-dic, PR #378, run 47541070518): «Ya la tienes» también con coletillas
  «[From …]» (Flower In A Hurricane de Jorge). Pendiente que Jorge lo compruebe.
- **3.6.12 publicada** (5-dic, PR #376, comprobación run 47510629628, publicación run 47516146797):
  Identificar dice «Ya la tienes». La máquina de GitHub ya aguanta: antes de las pruebas
  `./gradlew --stop` y 6 GB de swap (llegó a usar ~2,2 GB de swap; pruebas 44 min).
- **3.6.13 publicada** (5-dic, PR #377, run 47522167752): «Registro del sonido» en Ajustes → Sonido →
  Para expertos y fuera el aviso «Sigue donde lo dejaste». Sirve para diagnosticar los micro cortes
  y las canciones mudas del coche de Jorge: cuando le pase, que lo envíe desde ahí. No cambiar nada
  del sonido hasta ver ese registro.
- **Buscador en Ajustes (Jorge, 5-dic), va después de la 3.6.12:** en Galaxy y Material. Jorge eligió
  «Lleva a la opción»: al escribir, los resultados (nombre de la opción y «Sección › Grupo» debajo)
  sustituyen a las categorías; al tocar uno se abre su sección, se baja hasta la opción y se ilumina
  un momento. Buscar también en la explicación de cada opción. Enseñar capturas a Jorge (es aspecto
  de Galaxy) antes de publicar.
- **Quitar el aviso «Sigue donde lo dejaste en «…»» (Jorge, 5-dic, captura):** solo el aviso
  (`KalenaConnect.resumeLast`, `notice`); la canción se sigue trayendo en pausa en su segundo. Los
  avisos de fallo de Connect se quedan. Va en la misma versión que el buscador de Ajustes.
- **Modo coche: interruptor de Kalena Connect (Jorge, 5-dic):** apagado = desconectado del todo
  (no trae lo de otro aparato, no sigue a los auriculares, no sale en la lista de los demás ni se le
  controla desde ellos) y **solo en el coche**: al salir del modo coche Connect vuelve a funcionar.
  Va con el modo coche nuevo.
- **Orden acordado (hecho):** 3.6.12 ✓ → 3.6.13 ✓ → 3.6.14 ✓ → 3.6.15 ✓ → buscador de Ajustes ✓ →
  animación de Identificar en Galaxy ✓ → modo coche ✓ (todo en la 3.6.30).
- **3.6.11 publicada** (5-dic, PR #375, run 47456103356): la letra editada, por sílabas en todos
  los aparatos. Sin comprobar aún en los aparatos de Jorge (Morenito: abrirla primero en el móvil y
  luego en la tablet).
- **Por qué se caía la máquina de GitHub (4-dic):** memoria. Tiene ~8 GB y llegaba a quedarle
  menos de 500 MB; no era Ubuntu 26.04 (en 24.04 también). Arreglado con el compilador de Kotlin
  dentro de Gradle (`gradle.properties`), 2 GB fijos para las pruebas y un registro «[máquina]» de
  memoria y disco cada 2 min en el paso de pruebas. La suite en una tanda tarda ~53 min: límite
  del trabajo subido a 95. Gastado el 4/5-dic: ~41 + ~80 + ~76 (comprobaciones) + ~13 (publicar) min.
- **Pedido por Jorge (4-dic), sin empezar (antes, «la revisión»):**
  1. Galaxy, Identificar (acordado con Jorge el 4-dic, «vale»): en el estilo Galaxy de Kalena
     (Galaxia: fondo casi negro y tres resplandores grandes muy suaves, `GalaxyBackdrop`). En reposo,
     resplandores quietos y apagados; escuchando, se encienden, se mueven despacio detrás del botón
     y crecen y brillan con el nivel del micrófono (`Listening.level`); al encontrarla, toman los
     colores de su portada y sale el resultado. Fuera las ondas verdes laterales (`IdentifyOrb`).
  2. Modo coche (acordado el 4-dic): distribución tipo Android Auto (barra izquierda de iconos
     grandes: Sonando, Playlists, Radio, Recientes; «Sonando» con portada grande y botones enormes;
     listas en filas grandes) con el aspecto Galaxy de Kalena (fondo negro con los resplandores de
     la portada, píldoras translúcidas).
  3. Identificar: si la canción identificada ya está en la biblioteca, decirlo y dejar ponerla (hoy
     no la busca en Jellyfin). En Galaxy y Material a la vez. Va primero (3.6.12).
  Enseñar capturas a Jorge antes de publicar 1 y 2.
- **3.6.10 publicada** (1-dic, PR #374, run 46634469511, con la 3.6.9 dentro y el reloj 1.16.3):
  píldora de Material al deslizar, biblioteca que se recarga donde estaba, Connect sin adelanto,
  letra elegida a mano en todos los aparatos, avisos del reloj reintentados y vigilante, «Quitar
  imágenes de Apple Music». Sin comprobar en los aparatos de Jorge, y sin capturas ni vídeo de la
  píldora (la sesión no tenía red para Gradle).
- **Actions con presupuesto recortado:** procedimiento en CLAUDE.md §4 (solo a mano, comprobar en
  la rama y publicar con `skip_tests`). Las pruebas en dos tandas apagaron la máquina de GitHub dos
  veces (runs 46613627574 y 46618417070): una sola tanda. Gastado el 1-dic: ~27 + ~22 + ~72
  (comprobación) + ~12 (publicar) min.
- **3.6.8** publicada (PR #372, run 45844263791; el primer intento lo cortó GitHub): Connect con
  play/pausa que solo pausa y sin el aviso «Sonando en…», FLAC con el decodificador de Google
  (audio saturado en el móvil), vista previa de la letra con letra grande y «Sincronizar letra»
  por canción. Jorge, 30-nov: Inner Light ya suena bien en el móvil (arreglo del FLAC comprobado). Lo
  demás, sin comprobar en sus dispositivos. Justice: su foto ya sale en Kalena tras borrar la caché;
  que la app de Jellyfin no abra artistas sin álbum propio es fallo de esa app, no de Kalena.
- **3.6.7** publicada (PR #371, run 45720952763): las esquinas de la portada de una playlist al
  volver con el gesto a su tarjeta (sin esquinas cortadas ni el oscuro del hueco). Prueba
  `aBigPlaylistCardKeepsItsFramesCorners` en móvil y tablets. Sin comprobar en el móvil de Jorge.
- **3.6.6** publicada (PR #370, run 45675780902): la foto de Justice (22 artistas con ese nombre;
  ahora se reconoce buscando su canción en su página). Responde a la pregunta abierta de abajo. Lo
  guardado vacío caduca en 2 días como mucho; sin comprobar en el móvil de Jorge.
- **3.6.5** publicada (PR #368 + #369, run 45650767696; incluye la 3.6.1): portadas animadas más
  nítidas y sin salto al repetirse, esquinas redondeadas en el gesto de volver, chincheta a la
  derecha en Playlists, fotos de artistas que no se cruzan al reordenar y Kalena Connect en modo
  espejo (el que no suena enseña lo del otro y su botón trae la música). **Siguiente:** que Jorge lo
  pruebe en dos aparatos y rehaga El Mal Querer con «Probar con uno». Pregunta abierta: el círculo
  vacío de Justice (¿también vacío en su página?). Sin comprobar en aparatos reales: Connect/espejo,
  la extracción real del vídeo de Apple y el tamaño. Windows tiene la misma carrera de Connect, sin tocar.
- **3.5.0 + Windows 1.10.0** publicadas (PR #364 y #365): Kalena Connect retoma la última canción en vez
  de seguir solo; fotos de artistas, gesto atrás, letras. Ver `docs/CONTEXTO.md` y `docs/TECNICO.md`.
- **3.5.1** publicada (PR #366, run 45489021036): nombre/logo sin pisarse, foto recién subida al
  momento (C.C. Catch), homónimos de Apple Music (lista en «Revisar la biblioteca»), mini → panel de
  la tablet sin el mini viejo. Pendiente: el logo o la foto ancha de un homónimo equivocado subidos
  antes se quedan en Jellyfin (Kalena no los borra).
- **3.6.0** publicada (PR #367, run 45516772991; los dos primeros intentos los cortó GitHub
  apagando la máquina a mitad de las pruebas, sin fallos): portadas animadas de Apple Music subidas
  a Jellyfin solas (WebP animado de 8 s como Primaria, primer fotograma como Miniatura), «Probar con
  uno» / «Todos» en Ajustes › Apple Music y colaboraciones, y los álbumes nuevos cada día con wifi y
  cargando. **Siguiente:** que Jorge pruebe «Probar con uno» y diga si se mueve, los colores y la
  Miniatura. Sin comprobar: la lectura real del vídeo de Apple, el tiempo por álbum y el tamaño.
- No comprobado en aparatos: retomar entre aparatos reales, vuelo redondo con foto ancha, Omega con
  foto a mano, letra buena en la tablet.

## 1. La 3.2.6: publicada
- Publicada bien (run 44303569706, todos los pasos en verde) y anotada en `docs/CONTEXTO.md`.
- Lo que **no** se pudo comprobar en los aparatos de Jorge: el deslizar en las filas, la animación
  de minimizar, Identificar con micro de verdad, las pestañas pegadas (las pruebas no tienen
  biblioteca) y la hipótesis de «la canción que cambia sola» (gesto lateral del mini).

## 2. Lo último: 3.3.1 publicada (19-nov, PR #356 + #357, run 44600496126)

Cambios de la 3.3.1 en `docs/CONTEXTO.md`. No queda nada pendiente.

## 2b. La 3.3.0: publicada (19-nov, PR #353, run 44504668019)

> **Hecho todo** en la rama `leo/v330` (PR #353): las 39 líneas de `docs/PARIDAD-3.3.0.md` marcadas,
> tema claro en Material, versión 3.3.0 y docs. Batería entera 736/0 (dos veces), auditorías de
> animación de tablet y reproductor sin parpadeos, revisión independiente (17 puntos) arreglada.
> Jorge dio el OK a lo de Galaxy y **no quiere «Me gusta» en el menú de canción de Galaxy**.

### Historia (cómo se planteó)
Jorge dio el OK a las tres partes. La lista completa, pantalla por pantalla, está en
`docs/PARIDAD-3.3.0.md`.
1. **Material recibe todas las funciones de Galaxy.** Se empieza por **Biblioteca** (dicho a Jorge
   y respondió «Ok»). Nada hecho todavía: la rama `leo/v330` solo existía en local, se crea de nuevo
   desde `main`.
2. **Galaxy recibe lo que solo tiene Material.** Galaxy es de Jorge: **enseñarle capturas de Galaxy
   antes** de cambiar su aspecto.
3. **Tema claro también en Material.**
- Todo lo visual nuevo: capturas antes de darlo por bueno. Al final: suite entera, auditorías de
  tablet, revisión independiente por otro agente, docs y versión 3.3.0, un solo PR.

### Biblioteca, por dónde empezar (ya mirado en el código)
- Material (`ui/material/MaterialLibrary.kt`) tiene un único `enum class Order` (Recientes,
  Alfabético, Añadidos) y un `LaunchedEffect(order)` que lo aplica a la vez a
  `vm.setAlbumSort` / `setArtistSort` / `setSongSort` y lo guarda con
  `LibraryOrderStore.put("material", …)`. La hoja de vista (`ViewOptionsSheet`) muestra chips de
  Orden que en Material no hacen nada.
- Galaxy (`ui/library/LibraryScreen.kt`): chips de orden por pestaña (≈410-436), chip de Favoritos
  (≈437-443), filtro por año (≈444-477), orden de playlists con `container.playlistOrder`
  (≈665-688 y 724-726; «Personalizado» con arrastrar, `rememberGridReorder` + `store.setCustom`).
- Por hacer en Material: orden por pestaña con todas las opciones de Galaxy (y conservar
  «Recientes»), filtros Favoritos y año, orden de playlists incluido Personalizado, botón de
  Descargas (`navigator.openOffline()`), «Reproducir» en Canciones, estados de carga / error /
  vacío, arreglo del filtro «Descargadas» en artistas y la página de Favoritos.

## 3. Cómo se trabaja aquí (aprendido a base de golpes)
- **No hay Gradle local que aguante:** todo se compila y se prueba en GitHub Actions.
- **Flujo de capturas de rama:** `.github/workflows/v321-shots.yml` + `.github/v321-classes.txt`.
  No está en `main`; se recupera del historial (`git show b1893b5~1:.github/workflows/v321-shots.yml`
  y lo mismo con el `.txt`) y se cambia `branches:` por la rama nueva. Compila, baja portadas
  reales de Apple Music y lanza las clases del `.txt` con `-Pshots` (una línea `SUITE` = batería
  entera). Los fotogramas de las clases `*Audit*` se borran; el resto se sube a `<rama>-out`
  (`git clone --depth 1 -b <rama>-out`). Cada push cancela el run anterior.
  **Quitarlo (`git rm` de los dos archivos) antes de fusionar.**
- Fusionar: `gh api -X PUT repos/RubenGB99/KALENA/pulls/N/merge -f merge_method=merge`, cancelar el
  run del push a `main`, y publicar con
  `gh workflow run android.yml -R RubenGB99/KALENA --ref main -f publish_release=true`.
- GraphQL bloqueado: siempre `gh api` REST. Envolver los push en `timeout 100`.
- Pruebas de capturas Material en `app/src/test/.../ui/material/` (p. ej. `LibraryViewsShots`,
  `PlayerLayoutShots`, `ProposalTabletShots`, `IdentifyOrbShots`, más sus versiones Tablet).
- Ramas sobrantes que no se pudieron borrar desde la sesión: `leo/v321*`, `leo/v326-out`,
  `leo/v321-wip`, `leo/frames-*`. Se pueden borrar cuando se quiera.

## Pendiente para la próxima (Jorge, 10-dic, 21:30)
- «Añade más maneras de editar la letra, por ejemplo añadirla desde el portapapeles». Hoy el editor
  (`ui/edit/LyricsEditDialog.kt`) solo sube un .lrc y corrige o borra líneas. Propuesto a Jorge (falta
  que elija): pegar del portapapeles (con o sin tiempos), escribir/pegar la letra entera, buscar otra
  en internet y elegir, añadir líneas, y sincronizar una letra sin tiempos tocando al ritmo.
- Rubén debe probar el ALAC con la 3.6.65+ (en el registro del sonido, «decodificador: ffmpeg…»).
