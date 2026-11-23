# Relevo — dónde se quedó el trabajo (20-nov)

> Para la sesión de Claude Code que siga, que continúa **Leo** (decide sobre todo Kalena, ver
> `CLAUDE.md` §0). Lee primero `CLAUDE.md` (manda) y luego esto. Siempre en español, sin jerga.

## 0. Ahora: 3.3.2 lista, SIN publicar — falta el OK de Leo (PR #359, rama `leo/v332`)
- Qué trae (pedido por Rubén el 19-nov):
  - Material, Inicio: en las píldoras de acceso rápido de arriba, las fotos de **artista** salen
    **redondas**, como en Galaxy (`MaterialQuickTile`, `ui/home/HomeComponents.kt`; álbumes,
    playlists y emisoras siguen con esquinas de 8 dp).
  - «Artista del día» vuelve a `CookieShape` (la 3.3.1 la había hecho redonda por error; Rubén:
    «déjala como estaba, me refería a las que salen arriba al principio»).
- Comprobado: batería entera 738 pruebas / 0 fallos (con `-Xmx2g`; con `-Xmx3g` el contenedor la
  mató por memoria a la 669), capturas antes/después en móvil, tablet y tema claro
  (`HomeShots`/`HomeShotsTablet`/`HomeLightShots.recents`), revisión independiente (solo un
  comentario desfasado, ya corregido). Versión 3.3.2 y los cuatro documentos ya hechos en la rama.
- Rubén, a «¿la publico?», respondió **«Todavía no»** (20-nov) y pidió dejarlo para Leo.
  **No publicar sin el OK expreso de Leo.** Con el OK: pasos de `CLAUDE.md` §4 (fusionar #359,
  cancelar el run del push, lanzar la publicación, vigilar, anotar en `docs/CONTEXTO.md` con
  `[skip ci]`).
- No comprobado: verlo en el móvil o la tablet de verdad (solo capturas).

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
