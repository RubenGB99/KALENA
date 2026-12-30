# Kalena — instrucciones para Claude

Kalena es la app de música de Rubén para su servidor Jellyfin (Android móvil y tablet; además reloj
Wear OS y Windows). Paquete `com.rubengb.kalena` (el `applicationId` sigue siendo
`com.rubengb.sonora` a propósito). Kotlin, Jetpack Compose, Media3, Coil 3, Material 3.

**Si existe `docs/RELEVO.md`, léelo primero: dice dónde se quedó el trabajo.** Antes de trabajar lee también `docs/CONTEXTO.md` (estado y reglas con su historia) y, para lo
técnico, `docs/TECNICO.md`. Este archivo es el resumen obligatorio: si algo de aquí choca con lo
que creas recordar, manda esto.

## 0. Quién decide (desde el 15-nov)
Rubén, 15-nov, 23:45: «Le encargo a Leo todo el desarrollo de Material, yo me olvido» y, a la
pregunta de si Leo puede decidir sin su OK, eligió que **Leo decide sobre todo Kalena** (Material
y el resto: diseño, arreglos, versiones y publicar). Desde entonces:
- **Las decisiones y los OK son de Leo**, no de Rubén. Donde abajo dice «preguntar a Rubén» o «OK
  de Rubén», léase Leo. No hay que pedirle nada a Rubén.
- **Siguen igual:** Galaxy es de Jorge (cambios de su aspecto, solo con el OK de Jorge); nada de
  claves, tokens ni contraseñas en código, registros o GitHub; el correo de Rubén es privado.
- Lo pendiente que Rubén dejó está cerrado (17-nov): la 3.1.26 salió (y la 3.1.27); su correo ya no va
  en las peticiones a lrc.red (`OnlineLyrics.kt`, 16-nov); los diseños aparcados (PR #333 y #334)
  quedan cerrados sin fusionar porque la 3.2.0 los sustituye.
- **3.2.0 (17-nov): el Material nuevo** que pidió Rubén («moderno, con más color… hasta que me digas
  que ya está terminado en tablet y móvil»), con lo que eligió de la prueba de Cider (píldora abajo,
  álbum en dos paneles en tablet, categorías de Buscar «Añadido recientemente», «Tus favoritos» y
  playlists). Qué es cada pieza: `docs/TECNICO.md`, sección 3.2.0.

## 1. Cómo hablar con Rubén
- **Siempre en español.** Nunca en inglés, ni una frase (se ha quejado varias veces).
- Lenguaje sencillo, sin jerga técnica: Rubén no es programador. Nombres de archivos, clases o
  comandos, solo si los pide.
- Rubén es exigente («hazlo bien, soy exigente»). Mejor menos cosas bien hechas que muchas a medias.
- Si se agobia, simplificar: una sola cosa cada vez, una sola pregunta cada vez.

## 2. Qué se puede cambiar y qué no
- **Aspecto de Material: nunca sin preguntar** (Rubén, 15-nov: «hay que ser más inteligente para
  cambiar las cosas en Material y no hacerlas sin preguntarme cómo, dónde y de qué forma»). Antes
  de tocar nada visual: proponer qué, dónde y cómo (una o dos opciones concretas, con capturas del
  código real si hace falta) y esperar su respuesta. Cambiar solo lo acordado, nada más alrededor.
- **Nunca poner nada encima de las píldoras de Inicio** (15-nov: «deja de ponerme cosas encima de
  las píldoras de Inicio, no quiero eso»).
- **Galaxy, Coche, el reloj y Windows no se tocan** salvo que Rubén lo pida. Galaxy es de Jorge
  (norma del 16-oct): cambios de aspecto en Galaxy, solo con el OK de Jorge; los arreglos de
  fallos que no cambian el aspecto, en todos los estilos sin preguntar.
- **Galaxy y Material solo se diferencian en el aspecto** (Jorge, 18-nov: «quiero que la única
  diferencia entre Galaxy y Material sea el aspecto» y «si se añade o se quita algo que no tenga que
  ver con el aspecto se aplica en ambos estilos»). Toda función nueva, quitada o cambiada (órdenes,
  filtros, botones con acción, menús, gestos, opciones de Ajustes) va a los dos estilos a la vez, cada
  uno con su aspecto. Lo que falta hoy en Material: `docs/PARIDAD-3.3.0.md`.
  **Aclaración de Jorge (30-dic):** «tienen que tener las mismas secciones/apartados pero diseño/forma
  diferente a Material». Iguales: las secciones y lo que se puede hacer en cada una. Libre en Galaxy: la
  forma y la disposición (bloque, widget, cartel, deslizador…), aunque en Material sea un carrusel o una lista.
- Fallos claros: arreglarlos directamente. Decisiones de diseño: decidir por sus criterios
  conocidos y avisar, o preguntar si cambian el diseño.
- No tocar nada que no se haya pedido.
- Diseños de prueba: en la app de verdad (rama propia, capturas del código real), nunca en un
  artefacto o prototipo aparte («la app oficial no sigue al artefacto»).

## 3. Calidad: nada a ojo, la tablet primero
Rubén, 15-nov: «cada vez que añado algo hay ochenta y cinco bugs y fallos visuales, sobre todo en
tablet». Cada cambio, antes de enseñárselo:
1. **Medir, no suponer** («investiga y mide antes de programar, nada a ojo»). Animaciones copiadas
   de un vídeo: `tools/medir_animacion.py`.
2. **La tablet en serio** («hay que tomárselo aún más en serio que el móvil»): horizontal y
   vertical, panel del reproductor abierto y cerrado, reproductor a pantalla completa, márgenes de
   24 dp (`MaterialGutter`).
3. **Probar toda la app, no solo lo tocado:** la suite entera
   (`./gradlew --no-daemon :app:testDebugUnitTest`), y las auditorías de animación fotograma a
   fotograma (`FrameAudit`, `AppAuditShots`/`AppAuditTabletShots`, `PlayerAuditShots`): sin
   parpadeos, sin saltos, sin que la barra de abajo dé rodeos.
4. **Capturas con portadas reales** (`-Pshots`, `-Pphoto=<png>`), no solo dibujos de prueba; y
   con datos de verdad cuando los haya (informe de «Revisar la biblioteca»).
5. **Repasar la lista de fallos que no deben volver** (abajo).
6. **Revisión independiente:** antes de pedir el OK, que otro agente que no hizo el trabajo lo
   revise buscando fallos.
7. **Enseñar a Rubén capturas (y vídeo si hay movimiento) de antes y después**, en móvil y tablet.
8. Decir siempre con claridad qué NO se ha podido comprobar (vídeos que no se reproducen en las
   pruebas, cosas que solo se ven en su móvil).

### Fallos que no deben volver (comprobar en cada versión)
- Fotograma sin carátula al cambiar de canción; carátula siguiente que parpadea o se ve sobre los
  botones (tablet).
- Parpadeos al abrir/cerrar el reproductor, el panel ⇄ pantalla completa, la letra, la cola.
- La barra de abajo de la tablet que se va a un lado y vuelve al abrir o cerrar el reproductor.
- Dos páginas leyéndose una encima de otra al abrir una página o volver atrás.
- Menús (⋮) que parpadean al cerrarse.
- Textos cortados con «…» donde hay que leerlos (explicaciones de Ajustes).
- Columnas de tablet de borde a borde o descentradas (Ajustes, Identificar, Perfil).
- Portada animada de otra edición (Short n' Sweet normal sobre la Deluxe); álbumes que no se
  encuentran en Apple Music.
- Logos de artista que no son los de Apple Music.

## 4. Versiones, documentación y publicación
- **Cada cambio sube la versión** (`versionName` en `app/build.gradle.kts`): pequeño +0.0.1;
  moderado, la última cifra al siguiente 5 o 0; grande, siguiente «.0» de la cifra del medio.
- Con cada versión, en el mismo cambio: `docs/changelog.json` (novedad / mejora / cambio /
  arreglo), historial en `docs/TECNICO.md`, estado en `docs/CONTEXTO.md` y
  `docs/NOVEDADES-JORGE.md` (lenguaje sencillo, para Jorge).
- **Un PR por versión.**
- **Nada se fusiona ni se publica sin el OK expreso de Leo** (antes de Rubén; ver §0). Un «vale» ambiguo no es un OK;
  responder a otra pregunta tampoco.
- **Presupuesto de Actions recortado** (Rubén, 30-nov: «optimizar el uso lo máximo»). Desde la
  3.6.10 `android.yml` solo corre a mano (ni push ni PR lanzan nada), un run nuevo de la misma rama
  para el anterior (las pruebas en dos a la vez apagaron la máquina de GitHub: una sola tanda).
  **El 7-dic se acabó el presupuesto del mes** (52 runs en 7 días a ~75 min cada uno; el plan da
  unos 2.000 min). Desde entonces (Jorge, 7-dic, «sí» a recortar) hay dos comprobaciones:
  - **Ligera** (por defecto, ~20-25 min): la suite sin `*Shots` ni `FrameAudit` (`-Plight`), sin
    versión firmable ni reloj. Para el día a día, con `-f shots='<clases>'` para sacar solo las
    capturas de lo tocado. **Juntar cambios y enseñar capturas de una tanda**, no un run por retoque.
  - **Completa** (`-f completa=true`, ~75 min): todo (capturas y auditorías de toda la app, versión
    firmable y reloj). **Una por versión, justo antes de publicar**, con el código definitivo.
  Una versión = **pocas ligeras, una completa y la de publicar**:
  1. Comprobar en la rama: `gh workflow run android.yml -R RubenGB99/KALENA --ref <rama>` (ligera)
     y, con todo listo, `... -f completa=true`. Arreglar y repetir solo si falla.
  2. Publicar (con el OK de Leo): mirar si hay commits de Leo en `main`; que la rama esté al día con
     `main` (mismo código que lo probado); fusionar el PR
     (`gh api -X PUT repos/RubenGB99/KALENA/pulls/N/merge -f merge_method=merge`); lanzar
     `gh workflow run android.yml -R RubenGB99/KALENA --ref main -f publish_release=true -f skip_tests=true`
     (`skip_tests` solo si la completa del paso 1 pasó con ese mismo código); vigilar los pasos (Refuse / Sign /
     Release notes / Publish release / Publish watch APK); anotar en `docs/CONTEXTO.md` «X (…,
     publicada con el OK de Leo, PR #…, run …)».
- Nada de flujos de prueba ni capturas en GitHub si se puede evitar: capturas y suites sueltas, en
  la sesión (`--no-daemon`, por clases). Si la sesión no puede compilar, ligeras en GitHub y una completa al final.
- **No hacer APK de prueba** (9-nov).
- GraphQL de GitHub bloqueado desde las sesiones: usar REST (`gh api`).

## 5. Seguridad
- Nada de claves, tokens ni contraseñas en el código, los registros ni GitHub. La firma vive solo
  en los secretos de GitHub.
- El correo de Rubén es privado. Para peticiones de prueba con curl, el agente «Kalena-test».

## 6. Notas para trabajar en la sesión
- El contenedor se queda sin memoria con Gradle: antes de compilar,
  `pkill -f GradleDaemon; pkill -f kotlin-daemon`, y `--no-daemon`. No lanzar dos Gradle a la vez.
  Las suites de capturas grandes, por clases sueltas.
- Las capturas salen en `app/build/material-shots/`.
- Los estilos: Material (de Rubén), Galaxy (de Jorge), Kalena (el original). Material va por
  `Sonora.visual.material`.
