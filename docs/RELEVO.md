# Relevo — dónde se quedó el trabajo (15-dic)

## ★ LEER PRIMERO — para Leo y para el hermano de Rubén (15-dic)

Rubén trabajó Material el 15-dic, desde la madrugada hasta las 10:30 (dice: «yo ayudo a mi hermano con
Material»). Hay **tres versiones hechas y probadas, sin publicar**. Para publicarlas falta **el OK de Leo**.

**Qué pidió Rubén y qué decidió él**
1. «Revisión completa» de Material → **3.6.86** (PR #403, rama `leo/revision-material`):
   - Títulos largos: la primera letra ya no sale medio borrada mientras están quietos (en todos los estilos).
   - Ajustes → Diseño: ya no dice «Con Material el tema siempre es oscuro» (Material tiene tema claro).
   - Perfil: la explicación de «Cambiar nombre visible» ya no se corta en el móvil.
2. «Los colores en Material me resultan muy aleatorios y sin sentido» → **3.6.90** (PR #404, rama
   `leo/colores-material`). Regla: **«el color es el de la imagen que tienes delante»**.
   - Cada portada da **un solo color**: el mismo en su tarjeta, su página y el reproductor, y nunca uno que no esté
     en ella (antes «Parachutes» de Coldplay ponía la app rosa y el álbum azul de Ed Sheeran tenía botones naranjas).
   - **Decisión de Rubén:** las pantallas sin imagen propia (Inicio, Buscar, Biblioteca, Ajustes, Perfil) van con
     **color fijo** (la paleta elegida; Kalena si no hay otra) y ya no cambian con cada canción. El reproductor y las
     páginas de álbum, artista, playlist y canción siguen a su imagen. «Según la portada» ya no sale en Material.
   - **Página de artista como en Apple Music** (Rubén mandó vídeos de Apple Music de Troye Sivan, DJO, Dua Lipa,
     Camila, Taylor Swift, Tate McRae y Adele). **Decisión de Rubén: «igual que Apple»**:
     - **botones** del color que Apple da a cada artista (el de su logo: Troye Sivan naranja, DJO azul), **tal cual**,
       en **todos los artistas que Apple conoce** (Rubén: «los cambios son para todos los artistas»);
     - **fondo** del color de la imagen de arriba: con vídeo o foto ancha de Apple, el que Apple da a esa imagen;
       con foto de Jellyfin, el del pie de la foto;
     - si Apple no conoce al artista, todo de su foto, como antes.
   - Galaxy, Coche, el reloj y el widget no cambian.
3. «Arreglar bugs de las lyrics» → **3.6.91** (PR #405, rama `leo/letras`):
   - Letra completa de Material: en una línea vacía sigue encendida la última cantada (antes se apagaba todo y la
     letra se iba a un hueco en blanco); las vacías no ocupan sitio; en una pausa, la línea que viene en gris.
   - Medido y descartado: el relleno del karaoke en palabras largas no tenía fallo.

**Comprobado en la sesión:** batería entera (794 + 86, 0 fallos), auditorías de animación 27/27 en móvil y tablet,
capturas de antes y después con portadas reales, una revisión independiente por versión (todo lo encontrado,
arreglado). **Sin comprobar:** en el móvil y la tablet de verdad (colores con la biblioteca real, el reproductor
abriendo), y que el color que da Apple case con el borde de cada vídeo.

**Para publicar (con el OK de Leo):** fusionar #403, #404 y #405 **en ese orden** (cada una va encima de la
anterior; o solo #405 sobre `main`, que lleva las tres), comprobación **completa** en GitHub sobre esa rama con ese
mismo código, y publicar con `skip_tests` (CLAUDE.md §4). Anotar después en `docs/CONTEXTO.md`.

**Ideas que quedaron sin pedir:** los puntitos de pausa de la letra de Galaxy no están en la letra completa de
Material (allí la línea que viene espera en gris).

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
