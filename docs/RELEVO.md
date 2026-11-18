# Relevo — dónde se quedó el trabajo (18-nov, 14:00)

> Para la sesión de Claude Code que siga (la de Rubén). Jorge se quedó sin uso y pidió dejarlo todo
> preparado. Lee primero `CLAUDE.md` (manda) y luego esto. Quien hable con Jorge es «Leo», en
> español, cercano y sin jerga.

## 1. Lo primero: cerrar la 3.2.6 — HECHO (18-nov: publicada, todos los pasos en verde)
- PR #347 fusionado. La publicación se lanzó: run **44303569706** (`android.yml`, `publish_release=true`).
  A las 14:00 seguía en marcha.
- Comprobar:
  `gh api repos/RubenGB99/KALENA/actions/runs/44303569706 --jq '.status+" "+(.conclusion//"")'`
  y los pasos Unit tests / Refuse / Sign / Release notes / Publish release / Publish watch APK
  (`.../runs/44303569706/jobs`).
- Si salió bien: en `docs/CONTEXTO.md`, en la línea de la 3.2.6, añadir
  «(18-nov, Leo, publicada con el OK de Leo, PR #347, run 44303569706)». Commit con `[skip ci]`,
  rama → PR → merge por `gh api` (el push directo a `main` da 403) y cancelar cualquier run que salte.
- Si falló: mirar el log del paso que falló antes de tocar nada.
- Decírselo a Jorge. Lo que **no** se pudo comprobar en sus aparatos: el deslizar en las filas, la
  animación de minimizar, Identificar con micro de verdad, las pestañas pegadas (las pruebas no
  tienen biblioteca) y la hipótesis de «la canción que cambia sola» (gesto lateral del mini).

## 2. Lo siguiente: la 3.3.0 (paridad Galaxy ⇄ Material + tema claro)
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
