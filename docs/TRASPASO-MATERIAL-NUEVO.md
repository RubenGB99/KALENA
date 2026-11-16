# Traspaso: el Material nuevo (16-nov, Leo)

Para seguir este trabajo desde otra sesión (por ejemplo, el Claude de Rubén si Jorge se queda sin
uso). Este archivo vive en la rama `leo/material-nuevo` y se borra antes de fusionarla. Léelo
después de `CLAUDE.md` y `docs/CONTEXTO.md`.

## El encargo
Rubén, 16-nov, por WhatsApp a Jorge: «lo de Material quiero uno moderno más diferente al actual…
con animaciones fluidas, sin pantallazos de carga de imágenes, con más color y que sea bonito,
confío en tí, no me decepciones. Voy a estar hasta que me digas que ya está terminado en tablet y
movil sin actualizar para que el cambio lo vea más grande». Y: «que no parezca un Material como el
de ahora tan básico… con características de aplicaciones de hoy en día».

- **No se publica nada hasta que el rediseño esté terminado en móvil y tablet.** Saldrá en una sola
  versión grande: **3.2.0**. Rubén espera a que se le diga «ya está».
- Leo decide (CLAUDE.md §0). Jorge aprobó la dirección («Está bien, el cambio se nota») con una
  queja, el hueco vacío de «Tu semana» en tablet, ya arreglado («Ahora está mejor»).
- A Jorge, siempre en español y sin jerga.

## Ramas
- `leo/cider-al-dia`: la prueba Cider de Rubén (`claude/material-cider`) puesta al día con main
  3.1.28, más el color del título de su prueba de categorías. Por defecto ya es lo que Rubén eligió
  (`CiderTrial(nav = PILL, album = SPLIT)`).
- **`leo/material-nuevo`**: encima de la anterior; aquí está el rediseño. Es la rama de trabajo.
- `leo/propuesta-antes`: main + las capturas de la propuesta (las «antes»).
- `leo/material-nuevo-out`: la sube el CI con las capturas y los resultados (ver abajo).
- Sobran (no se pudieron borrar desde la sesión, 403): `leo/frames-nuevo`, `leo/frames-cider`,
  `leo/frames-main` y sus `-out`. Se pueden borrar desde GitHub.

## Qué hay hecho (todo en `leo/material-nuevo`)
- `ui/material/MaterialVivid.kt` (nuevo): `MaterialAura` (tres luces del color de la portada arriba
  de la pantalla, sin desenfoque), `rememberCardTint` (cada tarjeta del color más vivo de su
  portada), `stageTone`, `rememberCoverLights` y `MaterialCoverStage` (el fondo de color detrás del
  reproductor y del álbum).
- `ui/material/CoverScheme.kt`: esquema `SchemeVibrant` (más color). El reloj y el widget siguen
  con `SchemeTonalSpot` (`vivid = false`): no se tocan.
- `ui/theme/ArtworkColors.kt`: caché de paletas de 300, claves `file:`, y
  `rememberKnownArtworkColors` (nulo hasta saber el color: nunca un destello del rosa por defecto).
- Inicio (`HomeComponents.kt`, `MaterialHome.kt`, `HomeScreen.kt`): luz de fondo fija, píldoras y
  mezclas del color de su portada con esquinas que cambian al pulsar, tarjetas de álbum teñidas,
  «Tu semana» en columnas en pantallas anchas (sin columnas vacías), «Un día como hoy» y «Artista
  del día» con degradado del color.
- Reproductor (`MaterialPlayer.kt`): fondo del color de la carátula; título más grande (27 sp, 750).
- Álbum (`MaterialDetail.kt`): fondo del color de la portada que se va con la cabecera; canciones
  en un bloque agrupado, la que suena resaltada.
- Tarjeta de la letra de Material: velo blanco sobre el color (Galaxy no cambia).
- `ui/components/Artwork.kt`: mientras llega una portada en Material, solo su color (sin K ni
  icono que parpadee).
- Revisión independiente hecha y arreglada (commit 2881c09).

## Pruebas y CI (no hay Gradle en la sesión: todo en GitHub Actions)
- `.github/workflows/propuesta-shots.yml` (solo en esta rama; **no debe llegar a main**): en cada
  push a `leo/material-nuevo` con cambios en `app/**` baja portadas reales de Apple (iTunes), saca
  las capturas `PropuestaShots` (móvil, tablet horizontal y vertical), pasa la batería entera y las
  auditorías de animación (AppAudit y PlayerAudit, móvil y tablet) y sube todo a
  `leo/material-nuevo-out` (`tests.log`, PNG y los XML de las pruebas que fallan). Las descargas
  de artefactos están bloqueadas desde la sesión (403): por eso va a una rama.
- Un commit con `[skip ci]` no lanza el flujo (y no cancela el que corre).
- Ajustes de pruebas hechos el 16-nov, todos explicados en su código: las auditorías siguen solo la
  parte clara de las portadas (el fondo nuevo toma su color); el «Inicio» falso de
  `CardCoverShots` es azul grisáceo (el granate coincidía con las filas nuevas); la apertura del
  reproductor distingue salto de movimiento rápido y suave (202 px entre 172 y 195; Cider, 199;
  fotogramas comparados con Cider: el mismo movimiento).
- **Último estado:** run 43923681490 (commit 2740c98) en marcha a las 19:10 del 16-nov. El
  anterior dio 646 pruebas con 1 fallo (el de la apertura, ya ajustado). Si este falla, mirar
  `tests.log` y `tests/*.xml` de `leo/material-nuevo-out`.

## Lo que falta
1. Confirmar que la batería queda en verde.
2. Seguir el rediseño en el resto de Material, coherente con lo hecho: Biblioteca, Buscar, artista,
   Radio, Perfil, Ajustes, mini reproductor y la barra de Cider. Formas que cambian al tocar y más
   movimiento; animaciones de entrada sin parpadeos; imágenes sin destellos (quizá leer de
   antemano).
3. Repasar la lista de «fallos que no deben volver» de `CLAUDE.md`, con la tablet primero
   (horizontal y vertical, panel abierto y cerrado, pantalla completa).
4. Al terminar: versión **3.2.0** con todos los documentos (changelog.json, TECNICO, CONTEXTO,
   NOVEDADES-JORGE), quitar `propuesta-shots.yml`, `cider-shots.yml` y este archivo, un solo PR,
   revisión independiente, capturas antes/después en móvil y tablet para Rubén, y publicar.
   Después, decirle a Rubén que ya está.
