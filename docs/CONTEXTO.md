# Kalena — contexto para retomar el trabajo

Lee también `docs/TECNICO.md` (arquitectura, historial y decisiones) y `README.md`.

> **`CLAUDE.md`** (en la raíz, 15-nov, pedido por Rubén: «si lo hacemos, lo hacemos bien») resume
> las reglas obligatorias y la lista de comprobaciones de calidad de cada cambio; se lee solo al
> empezar cada sesión. Si cambia una regla, se cambia allí también.

> Este archivo se actualiza en el mismo commit que cada cambio (estado, pendientes, reglas nuevas),
> igual que el historial de `docs/TECNICO.md`. La versión exacta está siempre en
> `app/build.gradle.kts` (`versionName`).


> **15-nov, 23:45 — Leo decide sobre todo Kalena.** Rubén deja el desarrollo de Kalena (Material y
> el resto) en manos de Leo, que decide y publica sin su OK. Galaxy sigue siendo de Jorge. Ver
> `CLAUDE.md` §0 (qué queda pendiente y dónde).

## Regla: animaciones medidas, nunca a ojo
- Rubén, 24-oct: «usa siempre ese programa y no hagas nada más a ojo». Para copiar o comprobar una
  animación de un vídeo (BitChord, Apple Music, Spotify…) se mide con `tools/medir_animacion.py`
  (OpenCV: portada a varias escalas y asa de la tarjeta, por fotograma) y se compara Kalena con
  números. Primero se mide, luego se cambia; y si llega un vídeo de Kalena, se mide igual contra
  la referencia antes de tocar nada.

## Regla: sin APK de prueba
- Rubén, 9-nov: «Deja de hacer APK de pruebas». No se compilan ni se envían APK de prueba; los
  cambios van al PR con sus pruebas y capturas, y Rubén los recibe al publicar con su OK.

## Estado actual
- **3.2.0 (17-nov, Leo, publicada con el OK de Leo, PR #341, run 44031485219): Material nuevo** (Rubén, 16-nov: «uno moderno más diferente al actual… con más color y que sea bonito»; espera a que esté terminado en móvil y tablet). Más color en todas las pantallas de Material, tarjetas del color de su portada, y la prueba inspirada en Cider con lo que Rubén eligió (píldora abajo, álbum en dos paneles en tablet, categorías de Buscar). Revisión independiente final hecha y arreglada; batería entera y auditorías de animación en verde (móvil y tablet). Ver TECNICO.md.
- **3.2.5 (17-nov, Leo, publicada con el OK de Leo, PR #345, run 44201051953): la lista de Jorge del 17-nov** (13 puntos, todo Material; `docs/FALLOS-3.2.1.md`). Arreglos (orden Recientes, píldora sin nombre, deslizar, páginas montadas) y cambios con capturas enseñadas a Jorge (botones: eligió B; tablet como Galaxy; Identificar nuevo; sin cristal). Revisión independiente hecha y arreglada; batería entera (674) y auditorías de animación en verde, móvil y tablet.
- **3.2.6 (18-nov, Leo): vídeo de Jorge de la tablet** — la foto del artista vuela redonda al círculo; las píldoras con foto de canción («Borondo») abren con la tarjeta; colores: cada página en los de su portada y el reproductor y su alrededor en los de lo que suena (Jorge eligió «cada cosa, su portada»). Revisión independiente hecha y arreglada; batería entera y auditorías de tablet en verde. (18-nov, Leo, publicada con el OK de Leo, PR #347, run 44303569706)
- **Norma (Jorge, 18-nov):** Galaxy y Material solo se diferencian en el aspecto; cualquier función que se añada, quite o cambie va a los dos estilos. Hecho en la 3.3.0 (`docs/PARIDAD-3.3.0.md`).
- **Aclaración de la norma (Jorge, 30-dic):** «tienen que tener las mismas secciones/apartados pero diseño/forma diferente a Material». Galaxy no copia la forma de Material: mismas secciones y mismas acciones (elegir canción, emisora, etc.), pero cada una con su forma propia (bloques tipo widget de One UI). Plan: Inicio de Galaxy en widgets (boceto primero, luego la app junto al boceto antes de publicar).
- Pendiente (23-dic): rediseño de la barra de abajo de Material aparcado por Rubén («déjalo»); propuestas de pestañas y texturas en la rama `leo/barra-propuesta` (sin fusionar). Borde junto al reproductor: dudó del fundido largo; ideas sin elegir: fundido solo en filas de portadas o página como tarjeta.
- **3.20.5 (30-dic, Leo, publicada con el OK de Jorge «Ok», PR #490, completa 52752804676, publicación 52764602177):** aurora de portada desenfocada en Inicio, Biblioteca, reproductor y Radio de Galaxy. Rama `leo/aurora-portada`.
- **3.24.0 (2-ene, Leo, rama `leo/galaxy-negro`):** Galaxy en negro (idea de Jorge; bocetos `galaxy-oneui-panel.html` y `galaxy-tablet.html`). Las tres opciones de «Colores de Galaxy» se descartaron sin publicar. No se tocan: reproductor, Radio, Ajustes, barras.
- **Windows 1.13.2 (1-ene, Leo, publicada con el OK de Jorge «publica Kalena para Windows 1.13.2 y WindLion 0.13.6», PR #499, run 53207962465):** los botones del widget de WindLion van directos a Kalena por `WidgetLink` (toggle/next/previous/seek/shuffle/repeat). Va con WindLion 0.13.7 (= la 0.13.6, cuya publicación quedó en borrador `v0.13.6-prueba.133`; la 0.13.7 es `v0.13.7-prueba.135`): widget con el diseño y los botones del minirreproductor de Material de Windows, clic derecho para vertical/horizontal y siempre encima.
- **3.23.5 (1-ene, Leo, publicada con el OK de Leo y de Jorge «publica», PR #498, completa 53167736841, publicación 53179287437):** el vídeo de la tablet de Jorge del 1-ene: textos en paralelo, Nº 1 de Tu semana entera, artista cargando sobre la aurora, relleno de artistas (opción A) y álbumes cortos (A, «Álbumes parecidos»), portadas de reserva, widgets de Biblioteca al momento, búsqueda con «Recientes» rápida.  Biblioteca de Galaxy en mosaico (opción B, `docs/bocetos/biblioteca-disposicion.html`) con Canciones y el icono de Descargadas en el tono de Playlists (opción 4, `biblioteca-canciones.html`).
- **3.23.0 (31-dic, Leo, publicada con el OK de Leo, PR #495, completa 53025594895, publicación 53038089164):** la segunda lista de Jorge del 31-dic (8 puntos): bucle de cinta, Inicio en tablet sin huecos (boceto aprobado `docs/bocetos/huecos.html`), barra de tablet intercambiada, cabecera de Biblioteca que sube con la lista (opción A), Artistas/Playlists 2×2 (A), listas legibles, accesos en bucle, píldora centrada.
- **3.22.0 (31-dic, Leo, publicada con el OK de Leo, PR #494, completa 52977831507, publicación 52991610303):** la lista de 25 puntos de Jorge del 31-dic (`docs/RELEVO.md`): aurora punto medio y velo según la portada, marco negro en tablet, equilibrio de tarjetas, Ajustes como el reloj, Identificar opción A, Biblioteca que llena la pantalla, Inicio sin huecos y arreglos. Bocetos aprobados; va directa a completa y a publicar.
- **3.21.0 (30-dic, Leo, publicada con el OK de Leo, PR #492, completa 52831048794, publicación 52845337259):** la lista cerrada con Jorge (18 puntos, `docs/RELEVO.md`): aurora con toda la portada y una sola en tablet, Biblioteca en widgets, álbum/artista/playlist en dos paneles en tablet, Buscar en bloques con micrófono (también Material), barras en una tarjeta, reproductor A, textos en bucle sincronizados (Galaxy y Material) y retoques de Inicio. Bocetos aprobados; según la forma de trabajar de Jorge (30-dic), va directa a completa y a publicar.
- **Forma de trabajar (Jorge, 30-dic, «me parece bien»):** decidir con bocetos al momento (también en movimiento); a la app solo lo decidido, todo junto; una prueba de capturas y una completa al final; Jorge no espera a las pruebas; publicar menos veces y con más cosas. Lo ya visto en boceto va directo a la completa y a publicar, sin ronda de capturas (Jorge, 30-dic, «Ok»).
- **3.20.0 (30-dic, Leo, publicada con el OK de Jorge «Ok», PR #489, completa 52735561321, publicación 52749593037):** Inicio de Galaxy en widgets (boceto aprobado), sin «Ahora suena». Siguiente: darle una vuelta a todas las auroras (Jorge: «de todas las que hay»). Rama `leo/galaxy-inicio-widgets`.
- **3.19.50 (30-dic, Leo, publicada con el OK de Jorge «Cuando termine, publica», PR #488, completa 52650867034, publicación 52663124927):** Inicio de Galaxy como Samsung Health (fondo en degradado del color de lo que suena, «Ahora suena» en cristal, secciones en tarjetas); Biblioteca con el mismo fondo. Pendiente: el reproductor a juego. Rama `leo/galaxy-widgets`.
- **3.19.45 (30-dic, publicada con el OK de Rubén «Publica lo de móvil y lo de PC», PR #487, completa 52635917556, publicación 52649397975):** Material sin lrc.red (letras solo de Jellyfin) y limpieza. Ver TECNICO.md.
- **3.19.40 (29-dic, Leo, publicada con el OK de Jorge «Vamos a probar así», PR #485, completa 52589991834, publicación 52604016369):** Galaxy con aurora en toda la pantalla (Inicio, Biblioteca, reproductor), varios tonos del mismo color, sin zonas negras. La Radio se queda como estaba (Jorge). Rama `leo/galaxy-aurora-completa`.
- **3.19.35 (29-dic, Leo, publicada con el OK de Jorge «Publica lo que ya tenías», PR #484, completa 52559185667, publicación 52571791099):** Radio de Galaxy con el dial de Material, aurora y botones del reproductor; sin «Tus emisoras» en los dos estilos; cristal de las tarjetas como la barra; portadas que cambian en «Hecho para ti». Radio de Galaxy en negro también con tema claro. Material pierde con «Tus emisoras» la pulsación larga para quitar una y el toque directo a cada una (Leo decide: Jorge lo pidió para los dos estilos; se quitan en Ajustes › Radio y se cambian en el dial). Rama `leo/galaxy-mezclas-fotos`. En marcha (sin publicar): rediseño de Galaxy según las capturas de Jorge, rama `leo/galaxy-oneui2`.
- **3.19.30 (29-dic, publicada con el OK de Rubén, PR #482, completa 52517547096, publicación 52531367688):** seleccionar varias canciones a la vez en Material (Rubén eligió «3»). Pendiente de Jorge: su aspecto en Galaxy. Rama `leo/varias-canciones`.
- **3.19.25 (29-dic, Leo, publicada con el OK de Jorge «Cuando esté todo publicado…», PR #481, completa 52502815620, publicación 52513965494):** Galaxy sin aurora, cristal en playlists y «Todo», Tu semana a todo el ancho en tablet, Favoritos olvidados por la del centro, interruptor de «Todo», «Visualización» sin «Modo», artistas cuadrados. Rama `leo/galaxy-sin-aurora`. Excepción de paridad (Leo decide): «Visualización» sin «Modo» solo en Galaxy (lo pidió Jorge para su estilo; Material tiene su propia hoja). El interruptor de «Todo» vale para las dos; apagarlo quita también el panel de la tablet.
- **3.19.20 (29-dic, publicada con el OK de Rubén, PR #478, completa 52436990087, publicación 52448388333):** búsqueda que perdona errores y reproducción automática a medida (Rubén, 29-dic: «¿añadirías o cambiarías algo para que la experiencia diaria sea similar a Spotify o Apple Music?» y «Si» a empezar por esas dos). Quedan propuestas: seleccionar varias canciones, volumen parejo de serie y aviso de música nueva. Rama `leo/buscar-y-seguir`.
- **3.19.15 (28-dic, publicada dentro de la 3.19.20 con el OK de Rubén):** «Kalena fuera de casa» (Rubén, 28-dic: «¿hay alguna función que necesitemos perfeccionar para que funcione mejor en cualquier contexto?» y «Si» a los cinco puntos): escuchas sin conexión en Jellyfin, playlists descargadas al día, espera larga tras un corte, 3 canciones preparadas y descargas que siguen con Kalena cerrada. Rama `leo/fuera-de-casa`.
- **3.19.13 (29-dic, Leo, publicada con el OK de Jorge «Cuando tengas todo listo publica», PR #479, completa 52425291864, publicación 52435156470):** Favoritos olvidados con la foto de fondo más alta y tarjetas cuadradas otra vez; Biblioteca de Galaxy partida en tablet como Material; «Hecho para ti» con degradado negro, borde fino y foto en todas. Rama `leo/galaxy-banda-alta`.
- **3.19.12 (28-dic, Leo, publicada con el OK de Jorge «Por ahora saca solo eso», PR #477, completa 52374184911, publicación 52386214679):** Inicio de Galaxy: carruseles en bucle, aurora arriba, tarjetas de «Hecho para ti» con su forma y «Favoritos olvidados» ancho. Rama `leo/galaxy-bucle`.
- **3.19.11 (28-dic, Leo, publicada con el OK de Jorge «Si, publica», PR #474, completa 52346783834, publicación 52362623306):** la banda tipo «El mundo del fútbol» solo en Favoritos olvidados, canciones en tarjetas sueltas y la foto que cambia al deslizar. Rama `leo/galaxy-olvidados`.
- **3.19.10 con el reloj 1.17.1 (28-dic, publicada con el OK de Rubén, PR #472, completa 52331930895, publicación 52346353205):** fluidez (animaciones que no se saltan el arranque, hercios al máximo al tocar, compilación al instalar). Rama `leo/fluidez`.
- **3.19.5 (28-dic, Leo, publicada con el OK de Jorge «Sí» a la propuesta con capturas, PR #473, completa 52312586768, publicación 52326452197):** Inicio de Galaxy al estilo de Samsung TV Plus (tarjetas altas, bandas como «El mundo del fútbol», cristal en vez de gris). Rama `leo/galaxy-inicio-cristal`.
- **3.19.0 (28-dic, Leo, publicada con el OK de Jorge «sácalo para verlo mejor», PR #471, completa 52283232594, publicación 52296785180):** Galaxy: Biblioteca en One UI a la par de Material («Todo», pestañas en píldora, «Descargadas» como pestaña) e Inicio más sólido (referencia Samsung TV Plus; Esenciales sin degradado). Rama `leo/galaxy-biblioteca`. Pendiente de Jorge: igualar a 24 el título y las píldoras en tablet (ofrecido).
- **3.18.10 con el reloj 1.17.0 (28-dic, OK de Rubén: «Publica así a ver cómo funciona»; publicada, PR #469, completa 52195193356, publicación 52205114852):** el reloj con el aspecto de Material de ahora (opción 2). Rama `leo/reloj-material`.
- **3.18.5 (27-dic, publicada con el OK de Rubén, PR #467, completa 52173357616, publicación 52183907246):** barra de abajo y minirreproductor nuevos en Material («la A» con el color de la portada y «la 8», elegidos sobre imágenes y vistos en vídeo) y la lista de la Biblioteca más ancha en tablet. Rama `leo/barra-tarjeta`.
- **3.18.0 (27-dic, Leo, publicada con el OK de Jorge, PR #466, completa run 52144128596, publicación run 52154145713):** Inicio de Galaxy en One UI 9 (Jorge: «Galaxy tiene que representar One UI»), con las mismas secciones que Material. Biblioteca en One UI con «Todo», en la siguiente. Rama `leo/galaxy-inicio-biblioteca`.
- **3.17.0 (27-dic, publicada con el OK de Rubén, PR #464, run completa 52123841185, run de publicar 52135033390):** Ajustes por dentro en Material (mix de lista limpia y cuadros, elegido por Rubén sobre imágenes) y pestañas de Biblioteca en su orden, con «Descargadas» como una más. Rama `leo/ajustes-dentro`.
- **3.16.16 (27-dic, publicada con el OK de Rubén, PR #462, comprobación completa run 52098838375, publicación run 52105262354):** arreglos de sus dos vídeos de la 3.16.15 (volumen, parpadeo al soltar en la Cola, canción soltada detrás de los botones, «Reproduciendo desde» este mismo aparato, tamaño del que suena, ayuda cortada). Rama `leo/arreglos-3.16.16`.
- **3.16.15 (27-dic, publicada con el OK de Rubén, PR #460, comprobación completa run 52040055152, publicación run 52049099042; lleva dentro la 3.16.10):** la tarjeta para elegir dónde suena, en Material (Rubén: «la 2», y al ver la animación, «me gusta mientras no tenga fallos de ningún tipo»). Rama `leo/salida-tarjeta`. Galaxy conserva su hoja: preguntado a Jorge en NOVEDADES.
- **3.16.10 (26-dic, no salió sola: publicada dentro de la 3.16.15):** arreglo: la Cola se atascaba al llevar una canción al borde. Rama `leo/cola-atasco`.
- **3.16.5 (26-dic, publicada con el OK de Rubén, PR #458, runs 51990022555 y 52000149849):** Ajustes: lista nueva en Material (la 3) con la sección al lado en tablet, y opciones ordenadas por categorías en los dos estilos. Rama `leo/ajustes-lista`. Y la Cola: mover canciones como en Apple Music (`QueueOrder`, `ListReorder`), los dos estilos; y en Material, dentro del reproductor (`MaterialQueuePane`; Rubén, 26-dic: «lo veo bien mientras no se buguee»). Falta el estilo de las páginas de dentro.
- **3.16.0 (26-dic, publicada con el OK de Rubén, PR #456, comprobación completa run 51935109147, publicación run 51941502594):** Radio nueva en Material (el dial; mezcla de la 1 y la 2), logos enteros en el tema claro y Perfil nuevo («la 3 sin portadas»). Rama `leo/radio-dial`. Galaxy, como estaba: preguntado a Jorge en NOVEDADES si quiere el dial.
- **3.15.5 (25-dic, publicada el 26-dic con el OK de Rubén, PR #454, comprobación completa run 51859748034, publicación run 51866289422):** portada del reproductor como antes de la 3.15.0 (entera, sin desenfoque) y el fondo con su color («con su color»); sin desenfoque en las cabeceras. Rama `leo/portada-como-antes`.
- **3.15.0 (25-dic, publicada con el OK de Rubén, PR #452, comprobación completa run 51830974004, publicación run 51839314898):** portadas animadas que no salían; reproductor de Material con la portada de borde a borde (opción 1), difuminado que crece en las cabeceras y herramientas al día. Ver TECNICO.md.
- **3.14.5 (25-dic, publicada con el OK de Rubén, PR #450, comprobación completa run 51792166226, publicación run 51802138687):** «Favoritas» de Material como las playlists, con la imagen A («Ecos»), su tarjeta y su vuelo; Explorar y el panel de Biblioteca en tablet con el mismo diseño. Ver TECNICO.md.
- **3.14.0 (publicada el 25-dic con el OK de Rubén, PR #448, comprobación completa run 51761259551, publicación run 51767909558):** playlists y artistas de Material con el estilo del álbum (opción 2; artista en tablet, ancha si es nítida, si no foto a la izquierda). Ver TECNICO.md.
- **3.13.15 (24-dic, publicada el 24-dic con el OK de Rubén, PR #446, comprobación completa run 51647465976, publicación run 51654909910):** página de álbum nueva en Material, «Portada viva» (opción 1 de tres). Después, si le gusta, playlist y artista igual. Ver TECNICO.md.
- **3.13.10 (24-dic, Leo, publicada el 24-dic con el OK de Jorge, PR #445, comprobación completa run 51572508986, publicación run 51583743534):** Identificar en Galaxy: ventana de la canción «Cristal» (Jorge la eligió de dos propuestas propias de Galaxy), igual que la de Material salvo el aspecto; sin Spotify. Fuera «Estadísticas de escucha» (los dos estilos) y Kalena Recap (se rehará; los datos de escucha se siguen guardando). Ver TECNICO.md.
- **3.13.5 (24-dic, publicada el 24-dic con el OK de Rubén, PR #443, comprobación completa run 51495415239, publicación run 51503219809):** Identificar en Material: ventana de la canción (Rubén eligió la «A» de tres) con vista previa en onda, sin Spotify. Galaxy, igual, por orden de Rubén: lo decide Jorge (documento con imágenes; propuestas en `leo/identificar-propuesta`). Ver TECNICO.md.
- **3.13.0 (24-dic, publicada el 24-dic dentro de la 3.13.5 con el OK de Rubén, PR #442):** Biblioteca de Material en una sola lista, con panel al lado en tablet; Buscar sin atajos. Pendiente de Jorge: si quiere «Todo» en Galaxy. Ver TECNICO.md.
- **3.12.5 (23-dic, publicada con el OK de Rubén, PR #440, run 51445980302):** búsqueda de fallos (reconexión, aleatorio, Descargadas, Radio, crossfade) y repaso de la 3.10.0 a la 3.12.1 (géneros de Apple rápidos y sin rechazos, en Jellyfin con un ajuste, mezclas de Inicio con ellos, «Ver todas», fundido solo en las filas, reproducción repetida, Inicio y Buscar quietos). Ver TECNICO.md.
- **3.12.1 (23-dic, publicada con el OK de Rubén, «Sí», junto con la 3.12.0; PR #438, run 51205209271, completa 51169135845):** tablet en Material: la página se funde junto al reproductor abierto (Rubén eligió la A; opaco la primera mitad de 56 dp para no apagar iconos). Ver TECNICO.md.
- **3.12.0 (23-dic, publicada con el OK de Rubén dentro de la 3.12.1; PR #437):** géneros de Buscar por el primer género que Apple Music da a cada canción (Rubén), no por las etiquetas; recorrido en segundo plano con ritmo medido. Ver TECNICO.md.
- **3.11.2 (22-dic, Leo; lleva la 3.11.1 de Rubén; publicada con el OK de Leo y de Jorge, PR #436, run 51129968448, completa 51118164626):** «Como Spotify» con menos diferencia entre la línea que suena y el resto (tamaño ×1,08, el resto en gris apagado). Ver TECNICO.md.
- **3.11.1 (22-dic, publicada con el OK de Rubén, «Publica todo», junto con la 3.10.5 y la 3.11.0; PR #433, run 51115560190, completa 51095971262):** al cerrar Kalena desde las apps recientes la música se para (Rubén: «me molesta que siga sonando»), salvo con Android Auto conectado. Ver TECNICO.md.
- **3.11.0 (22-dic, publicada con el OK de Rubén dentro de la 3.11.1; PR #432):** Buscar «tipo app de streaming» (diseño 2, elegido por Leo): géneros y décadas de la biblioteca con su página (se abre desde la tarjeta), sugerencias al escribir; en Material y en Galaxy (Galaxy con su aspecto: falta el visto bueno de Jorge a cómo queda). Ver TECNICO.md.
- **3.10.5 (22-dic, publicada con el OK de Rubén dentro de la 3.11.1; PR #430):** explicaciones de Ajustes breves y profesionales (34 quitadas, 43 acortadas); fuera «Controles con el color de la portada» (no hacía nada) y dos datos muertos; Material respeta «Botones aleatorio y repetir»; Perfil sin «cancione / s» y cifras grandes abreviadas (móvil y tablet). Ver TECNICO.md.
- **3.10.2 (22-dic, Leo; publicada con el OK de Leo y de Jorge, PR #434, run 51079789500, completa 51068589060):** «Como Spotify» sin retraso (sube en cuanto empieza la línea), sin empujones (crece como imagen) y con el resto en el color de la canción (vídeo de Jorge, Go Easy). Ver TECNICO.md.
- **3.10.1 (22-dic, Leo; lleva la 3.10.0 de Rubén; publicada con el OK de Leo y de Jorge, PR #431, run 51051125232, completa 51038103080):** «Como Spotify» medida contra Spotify (vídeo de Jorge): activa más grande, líneas juntas en el tono de la portada, línea entera, hacia el centro. Ver TECNICO.md.
- **3.10.0 (22-dic, publicada con el OK de Rubén, PR #428, run 51035388746):** Inicio nuevo «tipo app de streaming con la música del servidor» (Hecho para ti, Novedades para ti, Esenciales, Radios, Tu semana, Favoritos olvidados; mezclas por estilo y Descubre); se renueva al volver a la app; aspecto «Tipo Apple Music» elegido por Rubén; Galaxy con las mismas secciones en su aspecto; secciones antiguas apagadas (Ajustes las enciende). Además: canciones del artista por reproducciones (los dos estilos; el reloj, por álbumes) y arreglo de que una canción saltada al 90 % o más no contaba. Pendiente después: repasar los textos explicativos de toda la app (Rubén, 22-dic: «más profesional y breve»). Ver TECNICO.md.
- **3.9.5 (21/22-dic, Leo; lleva la 3.9.0 de Rubén; publicada con el OK de Leo, PR #427, run 50949075816, completa 50938788177):** Galaxy con lo de Material que no es aspecto (gesto de atrás, orden de menús) y lo que Jorge eligió de aspecto (letra como Apple Music, avisos con dibujo, nombre que se encoge, Buscar centrado y tres mezclas en tablet); Coche: Connect en Perfil, Radio sin «Descubre más», playlists a todo el ancho; «Aspecto de la letra» (Apple Music o Spotify, solo el texto). Repositorio público desde el 18-dic (Actions gratis). Ver TECNICO.md.
- **3.8.17 (21-dic, publicada dentro de la 3.9.0; Rubén: «el modo amoled quítalo»):** Material sin «Negro (AMOLED)» (el guardado pasa a «Oscuro»); Galaxy lo mantiene. Ver TECNICO.md.
- **3.9.0 (22-dic, publicada con el OK de Rubén, PR #425, run 50932883869, completa 50926389088; incluye 3.8.10, 3.8.15, 3.8.16 y 3.8.17, PR #421–#424): la marca de Kalena en Material** — letra Bricolage Grotesque en todo, títulos grandes, colores tranquilos (grises; el color en las portadas y en lo importante). Ver TECNICO.md. Siguiente: rediseñar las pantallas una a una (Rubén decide por cuál), y Windows al final.
- **Cambio de marca de Material (21-dic; la propuesta en la rama `leo/marca-propuesta`, solo pruebas):** Rubén vio cuatro caracteres (capturas reales) y eligió «de momento» el 6: la letra de revista del estilo 1 (Bricolage Grotesque en lo grueso), todo en grises y solo los botones/acentos del color de la portada («me cansa tanto color por todos lados»). Siguiente: convertirlo en la marca de verdad (tema claro, letra de Ajustes → Diseño) y luego pantalla a pantalla, con Windows al final.
- **3.8.16 (21-dic, publicada dentro de la 3.9.0; Rubén eligió la opción A):** pestañas de la Biblioteca de Material en una píldora con la elegida rellena; en la tablet centrada y del tamaño de sus pestañas. Arreglo (vídeo de Rubén): un álbum abierto desde otro álbum (artista desde artista, playlist desde playlist) se abre encima con su animación en vez de reutilizar la página (pantalla negra). Ver TECNICO.md.
- **3.8.15 (21-dic, publicada dentro de la 3.9.0; Rubén pidió renovar las letras sincronizadas):** un solo reloj para frase y palabras; tocar un verso o saltar se ve al momento; en Material leer la letra a mano ya no lucha con el seguimiento (vuelve 3 s después de soltar); letras desordenadas ya no se paran. Sin cambios de aspecto. Ver TECNICO.md.
- **3.8.10 (21-dic, publicada dentro de la 3.9.0; Rubén eligió los gestos):** mantener pulsado álbum/playlist/artista abre su menú; mantener ⏭/⏮ avanza/retrocede; bajar el reproductor desde la portada (Material); tocar la portada en la letra completa la cierra (Material). Ver TECNICO.md.
- **3.8.6 (21-dic, publicada con el OK de Rubén, PR #419, run 50829674946, completa 50816039842; vídeo de Rubén del 18-dic, su «Si» a la opción 1):** la vista previa de la letra de Material muestra una frase cada vez (la que acaba de empezar y la siguiente apagada). Ver TECNICO.md.
- **3.8.5 (17-18-dic, publicada con el OK de Rubén, PR #417, run 50189984045, completa 50180884530; repaso de Rubén, parte 1, con su «Si»):** «Letra / Cola» de la tablet con los botones unidos de Material 3 Expressive, avisos vacíos (sin letra, cola vacía) con dibujo y explicación, y tres «Mezclas del día» a lo ancho en tablet. Parte 2 (Biblioteca y Buscar): avisos de error y vacío con galleta, Buscar centrado en tablet y el botón de visualización en la cabecera en el móvil; Recientes como píldoras con imagen. Parte 3: interruptores, deslizadores, opciones y botones oficiales de Material 3 Expressive con sus animaciones. Parte 4: ecualizador con deslizadores verticales oficiales, Descargas vacía con galleta, botones de Radio y Perfil oficiales, Ajustes alineado en tablet. Lleva dentro la 3.8.1. Ver TECNICO.md.
- **3.8.1 (17-dic, publicada dentro de la 3.8.5; vídeo de Rubén):** con el gesto de atrás sujeto en la página de un artista ya no se queda una copia pequeña de su foto arriba (Ana Mena desde «Artista del día»). Ver TECNICO.md.
- **3.8.0 (17-dic; lleva dentro la 3.7.5; publicada con el OK de Rubén, PR #415, completa run 50121132509, publicación run 50132839945; PR #414 cerrado sin fusionar):** todas las ventanas y hojas que quedaban del Material anterior en Material 3 Expressive, con su movimiento (Rubén: «feas y sosas»; «animaciones con sentido y oficiales de Material 3»); botones de icono oficiales; etiqueta de calidad en píldora con sus logos; verde musgo sin nada sonando y «Según la portada» de vuelta en la paleta; Gemini quitado del todo (Rubén: «ni lo uso ya»); arreglo de deslizar a la cola (añadía muchas veces; Material y Galaxy). Ver TECNICO.md.
- **3.7.5 (17-dic, publicada dentro de la 3.8.0):** la letra completa de Material como Apple Music (sube medio segundo antes, líneas en cascada, difuminado de lo que no se canta, medido en los vídeos de Rubén) ; las pantallas sin portada van del color de la canción que suena (Rubén); y la frase que el coro sigue cantando bajo otras ya no se queda a medio rellenar (Material y Galaxy).
- **3.7.0 (16-17 dic, Rubén: «quiero los elementos Material nuevos»; publicada el 17-dic con el OK de Rubén, PR #412, run 50016722025; lleva dentro la 3.6.96, PR #411 cerrado sin fusionar):** Material 3 Expressive en Material: indicador de carga nuevo, barras onduladas, grupo de botones, aleatorio/repetir con forma, menús ⋮ por bloques y todo el movimiento de Material con los muelles de Google (Rubén: «hasta las animaciones de todo»). La píldora de abajo no cambia (Rubén). Ver TECNICO.md.
- **3.6.96 (16-dic, vídeos de Rubén, sin publicar):** el gesto de atrás en la página de un artista sin foto propia en Jellyfin ya no deja una copia pequeña de la foto arriba (móvil y tablet). Ver TECNICO.md.
- **3.6.95 (15-dic, duetos pedidos por Rubén con un vídeo de Apple Music, publicada el 16-dic con el OK de Rubén («Publica, como tenga que esperar a mi hermano me dan las uvas»), PR #409, completa run 49666519317, publicación run 49675351687):** la segunda voz de un dueto a la derecha (Material y Galaxy), sacada de `ttm:agent` de las letras de lrc.red. Va también en Galaxy por la norma de Jorge del 18-nov (función, no solo aspecto); avisado en NOVEDADES-JORGE. Además (Material): botones de la página de artista del color del logo (más claro si es muy oscuro) y nombre del artista entero (se encoge hasta caber). Y (noche): mini y barra de abajo del color de la canción que suena; página de artista toda de su color, sin logo botones blancos, mismo color en móvil y tablet. Ver TECNICO.md.
- **3.6.92 (15-dic, Leo): revisión independiente de lo de Rubén** (3.6.86, 3.6.90 y 3.6.91 van dentro): nombre de artista legible con colores oscuros de Apple, un solo fundido de color en la primera visita, sin `keyColor` de otro artista en fotos puestas a mano, páginas sin volver a montarse al llegar la portada, el reloj no pierde «Según la portada» al tocar la paleta marcada. Auditorías de animación: con la configuración anterior a 3.6.90 (las transiciones de color nuevas, miradas a mano). Publicada con el OK de Leo, PR #408 (#403, #404 y #405 incluidos; #405 se fusionó por error en leo/colores-material y la primera publicación, run 49530628763, se canceló antes de compilar), run 49530821322 (completa 49516794017). Ver TECNICO.md.
- **3.6.91 (15-dic — dentro de la 3.6.92 publicada; arreglos de la letra pedidos por Rubén):** letra completa de Material sin líneas vacías ni todo apagado en ellas, pausa con la línea que viene en gris, sin apagar a mitad de palabra la línea anterior. Ver TECNICO.md.
- **3.6.90 (15-dic — dentro de la 3.6.92 publicada; colores de Material pedidos por Rubén):** un color por imagen (tarjeta, página y reproductor), sin colores inventados, pantallas sin imagen con el color fijo de la paleta (Rubén eligió «color fijo»), artista con los colores de Apple. Medido con portadas reales; capturas antes/después; auditorías 27/27. Ver TECNICO.md.
- **3.6.86 (15-dic — dentro de la 3.6.92 publicada; revisión completa de Material pedida por Rubén):** primera letra de los títulos largos sin difuminar mientras están quietos (todos los estilos), textos de Diseño al día (Material también tiene tema claro), explicación del Perfil en dos líneas. Capturas de todo Material y auditorías de animación 27/27 sin fallos. Ver TECNICO.md.
- **3.6.85 (14-dic, Leo):** página de artista de Material con el color del pie de su foto y nombre y botones de un tono claro de ella (también con Negro); en tablet el círculo sube con la página (vídeo de Emilia). Publicada con el OK de Leo, PR #402, run 49415488737 (completa 49400185427). Ver TECNICO.md.
- **3.6.80 (14-dic, Leo):** letra a mano (pegar, escribir, buscar, sincronizar, añadir líneas), Negro (AMOLED) en Material salvo el reproductor, esquinas al 2 % en el reproductor (publicada con el OK de Leo, PR #401, run 49379187463). Siguiente: página de artista en Material (fondo del color de la foto, botones del color del nombre, también con Negro). Ver TECNICO.md.
- **3.6.74 (13-dic, Leo):** widget colgado (vídeo de Jorge; publicada con el OK de Leo, PR #400, comprobación completa run 49094490860, publicación run 49101812051). Ver TECNICO.md.
- **3.6.73 (11-dic, Leo):** líneas de letra «vacías» con un carácter invisible (vídeo de Jorge, «Oh Na Na»; publicada con el OK de Leo, PR #399, comprobación completa run 48768228466, publicación run 48778042541). Ver TECNICO.md.
- **3.6.72 (11-dic, Leo):** la cola de la tablet (Material) como la del móvil, opción 1 elegida por Jorge (publicada con el OK de Leo, PR #398, run 48754005268). Ver TECNICO.md.
- **3.6.71 (11-dic, Leo; publicada el 11-dic, PR #397, comprobación completa run 48678555404, publicación run 48686105363; también reproducciones al 90 % y karaoke sin tics):** la vista previa de la letra salta las líneas vacías (vídeo de Jorge: tarjeta en blanco o sin la siguiente). Ver TECNICO.md.
- **3.6.70 (10-dic, Leo; publicada el 10-dic con el OK de Jorge, PR #396, comprobación completa run 48628419911, publicación run 48640309553):** vídeo de la tablet de Jorge: Blur Dissolve sin oscurecer, barra y mini se apartan con el teclado, animación de la búsqueda en la Biblioteca. Ver TECNICO.md.
- **3.6.65 (10-dic, Leo; publicada el 10-dic, PR #395, comprobación completa run 48605905366, publicación run 48624943667):** ALAC (Rubén vía Jorge: «no suena»): descodificador FFmpeg de Media3 dentro de la app para los aparatos sin ALAC (también Dolby y DTS). Ver TECNICO.md.
- **3.6.60 (9-dic, Leo; publicada el 9-dic con el OK de Jorge, PR #394, comprobación completa run 48389162410, publicación run 48401915042):** las animaciones de los vídeos de Jorge: «Blur Dissolve» en todos los cambios de pantalla de Galaxy y «Blur Focus» en Buscar (en Material sin difuminado); además, fundido bajo los filtros de la Biblioteca de Galaxy, aurora de Identificar con cinco luces en órbita, la lupa de Playlists encuentra las escondidas, «Dónde aparece» compartido entre aparatos (Jellyfin), barra de progreso de Galaxy como la notificación de One UI (amarillos más claros) y carátula y vista previa de la letra al ancho de la barra (móvil y panel lateral de tablet, Galaxy y Material). Ver TECNICO.md.
- **3.6.55 (8-dic, Leo; publicada el 9-dic con el OK de Jorge, PR #393, comprobación completa run 48192907841, publicación run 48202977644):** lo que Jorge pidió con vídeos y una captura: la píldora de la barra que se desliza («Floating Pill», Galaxy y Material), auroras de Galaxy fluidas y con algo más de vida (reproductor e Identificar), y el ✓ de Identificar a la izquierda de la portada. Aspecto de Galaxy: capturas y vídeos a Jorge y su OK. Ver TECNICO.md.
- **3.6.51 (8-dic, Leo; publicada el 8-dic, PR #392, comprobación completa run 48155320861, publicación run 48165980969):** arreglos con el «Registro del sonido» de Jorge (tablet SM-X520): las canciones solo en 360 Reality Audio (MPEG-H) sonaban mudas sin error (el reproductor no elige ninguna pista); ahora se piden convertidas a Jellyfin (`onTracksChanged` en `PlaybackService`), con línea en el registro. Y la etiqueta según la pista que suena (`PlayerUiState.playingAudioMime`, `FileAudioInfo.asPlayed`, `audioStreams`): Housewife trae 360 y Atmos y suena Atmos. Ver TECNICO.md.
- **3.6.50 (8-dic, Leo; publicada el 8-dic con el OK de Leo y el de Jorge a las capturas, PR #391, comprobación completa run 48124725998, publicación run 48142548856):** lo que Jorge fue pidiendo mientras no había presupuesto de Actions: escucha al 90 %, botones del widget estrecho sin cortar, 360 Reality Audio con su logo, la etiqueta de calidad que cambia como en Apple Music, «Dónde aparece» por playlist (Móvil/Tablet/Coche) y el coche renovado (sin letra, Biblioteca, Playlists en cuadrícula, Radio en dos columnas). Aspecto de Galaxy y del coche: capturas a Jorge y su OK. Ver TECNICO.md.
- **3.6.45 (7-dic, Leo; publicada el 8-dic):** «Reiniciar todas las reproducciones» siempre disponible (antes solo una vez), canciones y artistas (Jorge). Y retoques del widget pequeño que pidió Jorge con su captura (canción y artista, anterior y siguiente, sin hueco, K más pequeña) y en Galaxy el fondo «Galaxia» más vivo con borde fino (Jorge lo eligió de tres propuestas). Botones del widget como las capturas de Jorge (Material: píldoras de una altura; Galaxy: círculos de cristal) y K y textos en blanco/gris en los dos. Aspecto: capturas a Jorge, OK de Jorge para publicar (7-dic). Publicada el 8-dic con el OK de Leo (PR #389 y #390, comprobación completa run 48060409832, publicación run 48074176961). Ver TECNICO.md.
- **3.6.40 (6-dic, Leo; PR #388; comprobación run 47711435576, capturas run 47717758674; publicada con el OK de Leo y el de Jorge al aspecto, publicación run 47723342935):** widget como el de Spotify (comparación de Jorge): playlists a lo ancho abajo, la canción con el resto, una fila en una línea. Aspecto: capturas a Jorge. Ver TECNICO.md.
- **3.6.37 (6-dic, Leo; publicada dentro de la 3.6.40):** los botones y las playlists del widget por otro camino (teclas multimedia al servicio y una pantalla invisible): en el Android 17 de Jorge los toques de Glance no llegaban. Ver TECNICO.md.
- **3.6.36 (6-dic, Leo; PR #387; comprobación run 47695614336; publicada con el OK de Leo, publicación run 47702147874):** canciones añadidas al principio solo con «Orden personalizado» (la 3.6.35 las ponía al final: Jorge lo aclaró). Ver TECNICO.md.
- **3.6.35 (6-dic, Leo; PR #386; publicada con el OK de Leo y el de Jorge al aspecto, comprobación run 47675487207, capturas run 47683236236, publicación run 47685874232):** widget que llena su espacio, siempre con botones, letras y botones más grandes, «A continuación» en el grande y el aspecto de cada estilo (Jorge, 6-dic, vídeo). Aspecto de Galaxy: capturas a Jorge y su OK antes de publicar. Ver TECNICO.md.
- **3.6.30 (5-dic, Leo; PR #384; publicada el 6-dic con el OK de Leo y el de Jorge al aspecto de Galaxy, comprobación run 47626590086, publicación run 47637919316; incluye la 3.6.20 y la 3.6.25):** Coche como Android Auto (barra izquierda Sonando/Playlists/Radio/Recientes, Sonando con botones enormes, listas en filas grandes, aspecto Galaxy) y el interruptor de Kalena Connect solo para el coche (acordado con Jorge el 4-dic). Aspecto de Galaxy: capturas a Jorge y su OK antes de publicar. Ver TECNICO.md.
- **3.6.25 (5-dic, Leo; PR #383; publicada dentro de la 3.6.30):** Identificar en Galaxy con los resplandores de Galaxia en vez de las ondas verdes (acordado con Jorge el 4-dic). Aspecto de Galaxy: capturas y vídeo a Jorge y su OK antes de publicar. Ver TECNICO.md.
- **3.6.20 (5-dic, Leo; PR #382; publicada dentro de la 3.6.30):** buscador en Ajustes (Galaxy y Material): resultados con «Sección › Grupo»; tocar uno abre la sección en la opción y la ilumina. Ver TECNICO.md.
- **3.6.15 (5-dic, Leo; publicada con el OK de Leo, PR #380, comprobación run 47543375058, publicación run 47549556493):** ✓ «En tu biblioteca» en la lista de identificadas de Identificar (Jorge eligió «a la derecha»); tocarla la pone; ⋮ «Reproducir» y «Ver álbum». Galaxy y Material. Ver TECNICO.md.
- **Windows 1.13.1 (1-ene, Leo, publicada con el OK de Jorge, PR #497, run 53146848265; WindLion 0.13.2 = v0.13.2-prueba.122, PR #2):** con el widget de WindLion conectado, «Minirreproductor» minimiza Kalena y pide a WindLion 0.13.2 el widget encima; en Material el widget copia el minirreproductor de Material (colores de la portada por el canal) (`WidgetLink.raise`).
- **Windows 1.13.0 (1-ene, Leo, publicada con el OK de Jorge («dale»), PR #496, run 53140179879; WindLion 0.13.0 = v0.13.0-prueba.117):** Kalena y WindLion como uno solo (Jorge): panel multimedia de Windows publicado por Kalena, canal con el widget de WindLion 0.13.0 y sin portada flotante con WindLion abierto.
- **Windows 1.12.0 (31-dic, publicada con el OK de Rubén, PR #493, publicación run 52986599776; sin probar aún en su ordenador):** secciones de Inicio como en el móvil, páginas nuevas de álbum y artista con la portada que vuela, el temblor al abrir la letra y el orden de las emisoras. Detalles en TECNICO.md.
- **Windows 1.11.5 (30-dic, publicada con el OK de Rubén, PR #491, publicación run 52808804500; sin probar aún en su ordenador):** los clics del ratón que se perdían o tardaban (causas y reglas en TECNICO.md) y artistas con foto ancha, logo y vídeo de Apple Music.
- **Windows 1.11.0 (30-dic, publicada con el OK de Rubén «Publica lo de móvil y lo de PC», PR #486, publicación 52638750953; sin probar aún en su ordenador: sonido, reproductor flotante y actualización):** Material con ventana propia pensada para PC; Galaxy igual que antes. Ver TECNICO.md.
- **Windows 1.10.3 (6-dic, Leo; pedido por Jorge; publicada con el OK de Leo, PR #385, run 47632271367):** carátulas animadas también en el panel de Windows (`format=Jpg`). Ver TECNICO.md.
- **Windows 1.10.2 (5-dic, Leo; publicada con el OK de Leo, PR #381, run 47544581027; la 1.10.1 de GitHub se quedó a medias por un error 500 al publicar, PR #379; misma versión con otro número; pedido por Jorge, «si metelo»):** la carátula de lo que suena en el panel de medios de Windows (y en la isla de WindLion), añadiéndosela a mpv como pista de imagen cuando la canción ya suena (PR #379). Ver TECNICO.md.
- **3.6.14 (5-dic, Leo; publicada con el OK de Leo, PR #378, comprobación run 47533384605, publicación run 47541070518):** arreglo: Identificar reconoce como tuyas las canciones con coletilla «[From …]» (Flower In A Hurricane de Jorge). Ver TECNICO.md.
- **3.6.13 (5-dic, Leo; publicada con el OK de Leo, PR #377, comprobación run 47517398562, publicación run 47522167752):** «Registro del sonido» en Ajustes → Sonido (cortes, silencios, formato, salida y volúmenes, para encontrar los micro cortes y las canciones mudas del coche de Jorge) y fuera el aviso «Sigue donde lo dejaste». Ver TECNICO.md.
- **3.6.12 (5-dic, Leo; publicada con el OK de Leo, PR #376, run 47516146797):** Identificar dice «Ya la tienes en tu biblioteca» y deja ponerla o abrir su álbum (Galaxy y Material); el historial de Buscar usa la misma comprobación. Ver TECNICO.md.
- **3.6.11 (5-dic, publicada con el OK de Leo, PR #375, run 47456103356):** la letra editada a mano, por sílabas en todos los aparatos (copia por sílabas con la marca de editada). Ver TECNICO.md.
- **3.6.10 (30-nov, Leo; publicada el 1-dic con el OK de Leo, PR #374, run 46634469511; comprobada en la rama en el run 46622350535):** Material: la píldora al deslizar (portada dentro, salida entera, botón sin parpadeo). Biblioteca: las listas se recargan donde estaban (saltaban a la B al cambiar algo en Jellyfin). Kalena Connect: el espejo ya no va ~1,2 s adelantado (Jellyfin ya avanza la posición cada segundo y Kalena la avanzaba otra vez; ahora se ancla a los informes del aparato). Y la letra elegida o editada a mano manda en todos los aparatos: lrc.red ya no la pisa (cambia la regla de Rubén del 11-nov, por Jorge). Y reloj 1.16.3: avisos del móvil reintentados y preguntas en reposo (el reloj se quedó con una canción de dos antes; causa sin confirmar), aviso «parado» al momento al cerrar Kalena y vigilante en el reloj (90 s sin noticias del móvil sonando: pregunta o lo da por parado). Ver TECNICO.md.
- **3.6.9 (26-nov, Leo; PR #373; el run 45857722181 no pudo publicar por el presupuesto de Actions; salió dentro de la 3.6.10, run 46634469511):** «Quitar imágenes de Apple Music» en la página de artista (administradores, los dos estilos) para probar si las imágenes que subió Kalena rompen la página de Justice en Jellyfin. Ver TECNICO.md.
- **3.6.8 (26-nov, Leo; PR #372, run 45844263791; el primer intento, 45837085012, lo cortó GitHub apagando la máquina):** Kalena Connect: en el aparato que enseña lo del otro, el play/pausa pausa y reanuda donde suena (antes traía la música); cambiar de aparato, solo desde la lista de dispositivos; sin el aviso blanco «Sonando en …»; audio decodificado primero con los decodificadores de Android (Inner Light saturada en el S26 Ultra, sin comprobar en su móvil); vista previa de la letra con la siguiente línea también con letra del sistema grande; «Sincronizar letra» por canción en los dos estilos (Jorge). Ver TECNICO.md.
- **3.6.7 (25-nov, Leo; PR #371, run 45720952763):** las esquinas de la portada que vuelve volando a su tarjeta (Material, móvil): el marco perdía la esquina y se veía la página en ella; la imagen se recortaba más redonda que su ventana con tarjetas más grandes que la portada de la página. Ver TECNICO.md.
- **3.6.6 (25-nov, Leo; PR #370, run 45675780902):** Justice sin foto (círculo vacío y página sin foto): 22 artistas con ese nombre en Apple Music y en la biblioteca solo una canción con otros; ahora se reconoce buscando su canción (en su página; la lista toma lo que encuentre la página). Lo guardado vacío caduca en 2 días como mucho. Ver TECNICO.md.
- **3.6.5 (25-nov, Leo; publicada con el OK de Leo y de Jorge, «Cuando esté todo listo publica», PR #369, run 45650767696):** Material, gesto de volver desde una página abierta de una tarjeta: la página encogida con las esquinas redondeadas de la pantalla, no rectas (vídeo de Jorge, «Las esquinas»); Kalena Connect: con Kalena abierta, el que no suena enseña lo del otro avanzando y su botón trae la música (Jorge, 16:00, confirmado aunque la 3.5.0 lo había quitado); el que se calla trae la canción y el segundo del que suena (vídeos de Jorge, móvil y tablet); en Playlists, la chincheta a la derecha de «N canciones» y sin línea vacía cuando el nombre va sobre la portada. Ver TECNICO.md.
- **3.6.1 (25-nov, Leo; fusionada con el PR #368 y publicada dentro de la 3.6.5):** portadas animadas sin salto al volver a empezar (corte donde mejor encaja entre 6 y 10 s, con fundido de medio segundo; el vídeo entero si es corto) y más nítidas (1000 px, hasta 10 MB; Jorge eligió «Nítida»). Las de la 3.6.0 se rehacen una vez. Ver TECNICO.md.
- **3.6.0 (25-nov, Leo; publicada con el OK de Leo, PR #367, run 45516772991):** portadas animadas de Apple Music puestas en Jellyfin solas, como Jorge a mano (eligió la opción 1 y «Recortadas a ~8 s»): WebP animado de 8 s como Primaria y el primer fotograma como Miniatura, «Probar con uno» o «Todos» en Ajustes, y los álbumes nuevos cada día (con wifi y cargando). Ver TECNICO.md.
- **3.5.1 (24-nov, Leo; publicada con el OK de Leo, PR #366, run 45489021036):** pulido de la 3.5.0 con los vídeos de Jorge: nombre y logo del artista sin pisarse, foto recién subida al momento en las listas, homónimos de Apple Music (el que más comparte; lista en «Revisar la biblioteca», también en Galaxy), y el mini → panel de la tablet sin el mini viejo asomando. Ver TECNICO.md.
- **3.5.0 + Windows 1.10.0 (24-nov, Leo; publicadas con el OK de Leo, PR #364 y #365, runs 45422087498 y 45422094598):** Kalena Connect retoma en vez de seguir solo (Jorge, 24-nov, con vídeos: «no que ponga una canción y se reproduzca en todos lados»). Al abrir Kalena sale la última canción de cualquier aparato, en pausa y en su segundo; al darle al play, el otro se calla. Fuera todo lo de Kalena cerrada de la 3.4.0; el mando del altavoz, solo a mano. Ver TECNICO.md.
- **Windows 1.9.0 (23-nov, Leo; publicada con el OK de Leo junto con la 3.4.0, PR #363, run 45274230395):** bandeja del sistema al cerrar, seguir sola la música de otro Kalena, avisos inmediatos, «Desconectar» y una sola Kalena a la vez.
- **Windows 1.8.0 (23-nov, Leo; salió dentro de la 1.9.0):** la misma norma en Windows (Jorge, 23-nov). Material usa la ventana de Galaxy (barra arriba, Inicio, reproductor abajo) con sus mismas opciones, y solo cambia el aspecto (aura, píldoras, play relleno, esquinas, letra de Google, color de la carátula). Jorge eligió la distribución de Galaxy y «Material de verdad»; vio las capturas y dijo «Está bien».
- **3.4.0 (23-nov, Leo; publicada con el OK de Leo junto con Windows 1.9.0, PR #362, run 45274001386):** Kalena Connect con Kalena cerrada (Jorge eligió notificación con interruptor, que se puede ocultar como en LeoHome) y aviso inmediato entre dispositivos. Ver TECNICO.md.
- **3.3.5 (23-nov, Leo; publicada con el OK de Leo, PR #361, run 45247704028; incluye la 3.3.2):** lista de Jorge del 23-nov — la canción pulsada es la que suena, el aleatorio no se apaga, la tarjeta entera viaja con la portada (Material), la barra del móvil se contrae como Galaxy (Material), letra del reproductor más baja y tan ancha como la carátula (los dos). Ver TECNICO.md.
- **3.3.2 (19-nov, Rubén; salió dentro de la 3.3.5):** en las píldoras de arriba de Inicio (Material) los artistas salen redondos, como en Galaxy; «Artista del día» vuelve a la forma de galleta (Rubén: «déjala como estaba, me refería a las que salen arriba al principio»).
- **3.3.1 (19-nov, Rubén; publicada con el OK de Rubén, PR #356 (+#357, prueba del fundido solo con -Pshots), run 44600496126):** «Artista del día» redondo en Inicio (Material); la foto ancha o el vídeo del artista entran con fundido y antes, sin 2 s de foto normal y salto; fuera la tarjeta «Nueva playlist» en Playlists (los dos estilos); en Material se pueden mover las playlists manteniendo pulsado con el orden personalizado.
- **3.3.0 (19-nov, las mismas funciones en Galaxy y Material + tema claro en Material, publicada con el OK de Rubén y de Jorge para lo de Galaxy, PR #353, run 44504668019).** Jorge (19-nov): **no quiere «Me gusta» en el menú de canción de Galaxy** — no ponerlo.
- **3.1.28 (16-nov, Leo):** las peticiones a lrc.red ya no llevan el correo de Rubén (solo la app y el enlace al proyecto). Publicada con el OK de Leo, PR #338, run 43785878417.
- **3.1.27 (16-nov, publicada por Leo, que decide desde el 15-nov; PR #336, run 43775265770; Windows 1.7.1, run 43775268111):** la 3.1.26 de Rubén más #335 (Kalena Connect: cada dispositivo anota su cola, porque Jellyfin solo la guarda al parar). Ver TECNICO.md.
- **3.1.26 (15-nov, preparada sobre la 3.1.25, sin los diseños de prueba, a falta del OK de Rubén):** la versión que Rubén pidió sin los diseños de prueba (3.1.30 aparcada en `claude/material-vivo` y `claude/material-expresivo`), más los arreglos de la primera revisión independiente: cada álbum se busca en Apple una sola vez, el informe distingue «Apple no respondió» de «no está», Identificar sin salto en tablet, menús sin doble elección, «Cambiar» en Galaxy como antes. Ver TECNICO.md.
- **3.1.25 (13-nov, preparada sobre la 3.1.20, a falta del OK de Rubén):** revisión completa de Material (Rubén, 22:21: «quiero que lo mires todo»): «Revisar la biblioteca» (informe con sus datos reales), Ajustes enteros y centrados en tablet, transiciones de página sin dos páginas a la vez, menús sin parpadeo al cerrarse, Identificar y Perfil en tablet; pruebas de tablet de todas las pantallas. Ver TECNICO.md.
- **3.1.20 (13-nov, preparada, a falta del OK de Rubén; era la 3.1.16):** siempre el logo de Apple Music en la página de artista de Material, nunca el que trae Jellyfin (13:13); «Cambiar» en Ajustes también cambia los logos de Jellyfin que no son de Apple; en tablet, la barra de abajo ya no se mueve al abrir o cerrar el reproductor (vídeo de las 20:21); portadas animadas de Apple Music: búsqueda nueva (de 40 álbumes se encontraban 25, ahora 40) y también en la página del álbum (Material y Kalena); guardadas en el móvil la primera vez (600 MB), no en Jellyfin. Ver TECNICO.md.
- **3.1.15 (13-nov, publicada con el OK de Rubén, PR #331, run 43406894489):** auditoría de animaciones de Material, tablet primero (Rubén, 12-nov, 22:03 y 23:04; 13-nov, 01:10: «tablet hay que tomárselo aún más en serio que el móvil»). Herramienta de pruebas `FrameAudit` (caza parpadeos fotograma a fotograma) y pruebas de la app entera en móvil y en tablet modo «Tablet». Arreglados: fotograma sin carátula al cambiar de canción, parpadeo del borde de la siguiente, apertura desde el mini, panel ⇄ pantalla completa en tablet (saltos y ventana más clara), carátula siguiente sobre los botones en tablet, cola dentro del panel, vuelo del artista en tablet, letra entera sin líneas mezcladas. Márgenes de 24 dp en tablet (10:07). Logos de Apple en Jellyfin desde Material. Portada animada de Apple solo si es la misma imagen que la del álbum (10:41, Short n' Sweet (Deluxe)). Ver TECNICO.md.
- **3.1.13 (13-nov, OK de Jorge: «Publica cuando esté todo listo»; Windows 1.7.0):** PR #318–#329 de Leo (Galaxy artista y fijados, dos fallos de animación y el borde de la página en Material tablet; Windows: Kalena Connect, Material, Ajustes como Windows, Biblioteca con pestañas, Radio). Ver TECNICO.md.
- **3.1.12 (12-nov, publicada con el OK de Rubén, PR #317, run 43278463358):** página de artista de Material con las colaboraciones (Rubén, 16:46: «los artistas que colaboran en canciones de otros artistas no les aparecen las canciones en su página»; 17:19: «yo no lo quiero como Jorge»): «Canciones» con todas, cada una con todos sus artistas debajo como en Spotify; «Álbumes» con los compartidos. Y letras: lrc.red se busca sin paréntesis ni apóstrofos y, si no, por el título solo; acepta cualquier artista de la canción o, con el artista en otro alfabeto, el mismo álbum; no coge otra versión (Live, Remix…). 16 de 16 canciones que lrc.red tiene, medido con el real (y 7 de 7 del álbum Memories…Do Not Open). `ONLINE_FORMAT` 8 y `LyricsUpgrade.RULES` 6. En «Información», «fuente: lrc.red (guardada en Jellyfin)» (18:38). Ver TECNICO.md.
- **3.1.11 (12-nov, publicada con el OK de Rubén, PR #316, run 43248018240):** la de lrc.red siempre que la tenga (Rubén, 12:24: «las letras ya editadas de antes no se cambian a lrc.red, por ejemplo la de Hasta Los Dientes»): también sobre la de Jellyfin mejor sincronizada y sobre las editadas o elegidas antes de 3.1.11; las editadas desde 3.1.11 (marca `since`), solo con la de lrc.red por sílabas. `LyricsUpgrade.RULES` 5: repaso otra vez. Y en Biblioteca (Material) las pestañas fijas ya no se meten bajo la barra de estado (vídeo de 13:00); y en Buscar, tocar el nombre de un resultado repetido ya hace volar la foto (vídeo de 13:30); y al ir atrás vuela siempre si hay una portada de ese álbum o artista en la pantalla de atrás (14:07: «quiero que siempre que use el gesto ir hacia atrás haga el vuelo si hay una imagen»). Portadas animadas: solo se mueven en la página del álbum y en el reproductor (14:47); en Biblioteca, quietas. Ver TECNICO.md.
- **3.1.10 (12-nov, publicada con el OK de Rubén, PR #296 y #315, run 43138419414):** letras solo de lrc.red (Rubén, 12-nov, 02:20: «solo quiero lrc.red y si no está por sílabas, vas por palabra y si no está tampoco vas línea por línea y ya»): fuera LyricsPlus, PaxSenix, AMLL y «Versión de la letra»; River Lea de Adele, que lrc.red tiene solo por líneas, ya tiene letra. Al abrir tras actualizar, «Mejorar todas las letras» arranca solo (02:24) y la de lrc.red sustituye a la de Jellyfin salvo que esa esté mejor sincronizada. La portada vuela solo desde la tarjeta pulsada (mismo álbum en dos filas). Ver TECNICO.md.
- **3.1.9 (12-nov, OK de Jorge):** PR #297–#313 de Leo (portadas animadas de Apple Music, Kalena Connect, artista, Radio; reloj 1.16.2). Ver TECNICO.md.
- **3.1.8 (11-nov, OK de Jorge):** PR #278, #279, #281–#294 y el resto de #271 de Leo (reloj 1.16.1, Radio, Galaxy, tablet). Ver TECNICO.md.
- **3.1.7 (11-nov, publicada con el OK de Rubén, PR #280, run 43054878604):** Ajustes › Letras › «Sin poder revisar»: las canciones que «Mejorar todas las letras» no pudo revisar, para revisarlas a mano (✓ las quita, «Intentar otra vez»). Además a Material: editores de letra, canción y álbum, la ventana de versión nueva, Ajustes › Radio y las hojas sin título repetido. Y el artista se abre como los álbumes: viaja la foto que mostraba su tarjeta desde el primer fotograma, sin el recuadro oscuro (vídeo de Rubén de las 15:47); el logo entra con fundido. La barra de progreso de Material (reproductor y mini) va en cada fotograma y con la onda de Material 3 (vídeo de la tablet de las 16:44: 8 cambios por segundo y bordes a escalones).
- **3.1.6 (11-nov, publicada con el OK de Rubén, PR #266 y #277, run 42935374962):** «Mejorar todas las letras» se quedaba parado (138 de 153): ahora trabajo en primer plano con notificación de progreso, se relanza al abrir Kalena y una canción que falla no frena las demás (3 intentos). Aviso «Sin conexión · Usando lo guardado» como chip de Material. lrc.red por sílabas también sobre las letras editadas a mano (las demás fuentes no); la mejora de la biblioteca se repite una vez con esa regla. «Reproducir» de la canción nunca cortado; hoja de artistas sin cabecera repetida; ⋮ de las tarjetas en blanco sobre un degradado desde la esquina. Gesto de atrás: las páginas abiertas desde una portada vuelven siempre a ella (antes a veces se desvanecían) y las pestañas se van como cualquier página.
- **3.1.5 (11-nov, OK de Jorge):** PR #261–#265, #267–#275 de Leo (reloj 1.16.0, Galaxy, fotos de artistas a mano, tablet). Ver TECNICO.md.
- **3.1.4 (10-nov, OK de Jorge):** PR #253, #255, #257–#259 de Leo. Después de la 3.1.3 de Rubén (#254).
- **3.1.3 (10-nov, publicada, #254):** pantallas que quedaban en Galaxy, a Material: «Sin conexión» (sin la explicación bajo el título), Actualizaciones, la página de una canción, Identificar y las secciones de Biblioteca fijadas en la barra. En la tablet, Estadísticas, Actualizaciones, Canción y Sin conexión en columna centrada (`TabletShots`). Estadísticas (Material): subidas en verde, bajadas en rojo. Letra por sílabas sin tirones (`VoiceClock`). «Mejorar todas las letras» en Ajustes › Letras (`LyricsUpgrade`, `LyricsUpgradeWorker`).
- **3.1.2 (10-nov, publicada con el OK de Rubén, PR #252, run 42843924267):** la foto de artista que no carga ya no deja un cuadrado vacío (fallo de la 3.1.0; captura de Céline Dion en Inicio), y la foto de Apple Music va por delante de la de Jellyfin (Rubén, 15:01). Coros en la letra completa de Material. Letras: lrc.red primero (antes que Apple Music); «Versión de la letra» sin título repetido. Gráfica de minutos que se toca. Ver TECNICO.md.
- **3.1.1 (10-nov, OK de Jorge):** PR #243, #245–#250 de Leo (estadísticas en Galaxy y repaso de Jorge).
- **3.1.0 (10-nov, publicada con el OK de Rubén, PR #242 y #244, run 42818896891):** «Estadísticas de escucha» como las de Spotify en Material (semana, mes y año; minutos, artista, canción y álbum top con ▲/▼, sus listas, gráfica de minutos y periodos anteriores), desde un icono arriba a la derecha del Perfil (sin «Tu mes en Kalena»); sin tarjetas de amigos; todo en castellano. Además, fotos de artistas sin iniciales mientras llegan y reintento de imágenes que fallan (en toda la app); portadas de las píldoras de Inicio leídas por adelantado y sin fundido para lo que ya está en el móvil. **Pendiente para Leo:** la versión de Galaxy (Rubén, 10-nov: «quita el de Galaxy y que lo haga Leo»); cómo enchufarla, en TECNICO.md (3.1.0).
- **3.0.10 (10-nov, publicada con el OK de Rubén, PR #233, run 42717717163):** en Material las páginas de álbum, artista y playlist se abren desde su portada y se cierran hacia ella (la ventana se recoge hasta la portada y la portada viaja a la tarjeta; ver TECNICO.md). Además, de internet solo letras por sílabas (lrc.red nueva; fuera KuGou y LRCLIB; sin sílabas, Jellyfin) y página de artista sin la línea bajo la foto. Ver TECNICO.md.
- **3.0.9 (9-nov noche, OK de Jorge):** PR #232, #234–#239 y #241 de Leo. El #225 de Rubén (lrc.red) no entra: espera su OK y saldrá como 3.0.10.
- **3.0.8 (9-nov, Jorge: «Compila y publica»):** revisión de fallos de Jorge, PR #222–#224 y #226–#230 de Leo. El #225 de Rubén (lrc.red) no entra: espera su OK y saldrá como 3.0.9.
- **3.0.7 (9-nov, con el OK de Jorge; Windows 1.6.2):** lista de Jorge del 8-nov y sus vídeos, PR #199–#220 de Leo fusionados en `leo/publicar-3.0.7`. Ver TECNICO.md y NOVEDADES-JORGE.md. Pendiente: fotos de artistas que no salen (Camila Cabello, Enrique Iglesias); el diagnóstico del CI da 502 contra JELLYFIN_URL, se mirará desde el PC de Jorge.
- **3.0.6 (5-nov, publicada con el OK de Rubén, PR #198, run 41935063686):** karaoke en la vista previa de la letra y cambios de línea sin parpadeo, editar letra/versión/canción de vuelta en el menú de Material, logo del artista en Material (nunca se pasaba; Apple Music solo se pedía para el vídeo) y el gesto de atrás hacia la tarjeta sigue al dedo (vídeo de Rubén; `CardPage` cerraba con muelle). Ver TECNICO.md.
- **3.0.5 (4-nov, con el OK de Rubén pasado por Jorge; reloj 1.15.3 y Windows 1.6.1 sin cambios):** PR #195–#196 de Leo — el gesto de atrás en la tablet usa las transiciones de verdad (`predictivePop*Transition`), la foto del artista de Material sin la «J» mientras carga, y la entrada de Material vuela a Inicio contando tiempo real (no el reloj frenado).
- **3.0.4 (4-nov, con el OK de Rubén pasado por Jorge; reloj 1.15.3; Windows sigue en 1.6.1):** más del repaso de Jorge, PR #184–#193 de Leo — barra de Galaxy (color más vivo, aro blanco), barras de la tablet de Galaxy centradas y del tamaño de las de Material, contraste de la K de la entrada de Galaxy, entrada de Material desde el logo de Android hasta la K de Inicio, «Logo de Kalena» en Material (ajuste propio), karaoke de Material, vuelta a la tarjeta, sin franja bajo el artista en tablet, Perfil sin Estilo/Calidad, Radio sin botones arriba, reloj con una sola entrada en «Sesión de música» (BridgingManager).
- **3.0.3 (4-nov, con el OK de Rubén pasado por Jorge; reloj 1.15.2, Windows 1.6.1):** el repaso de Jorge de la 3.0.2, PR #165–#182 de Leo — entrada «Aurora» de Galaxy (tonos de la paleta, K blanca), Material con paleta y tipografía propias, vídeo del artista y carátulas animadas, apartados de Biblioteca desactivables, Perfil unificado sin Servidor, ondas de Galaxy como One UI, tablet (barra corta y centrada, Material con su barra, radio sin pantalla completa), cola de radio que no se borra al abrir, reloj «Sesión de música» y controles con cristal esmerilado, atrás del perfil en Windows Galaxy.
- **3.0.1 (3-nov, con el OK de Rubén pasado por Jorge; reloj 1.15.1):** el repaso de Jorge de la 3.0.0 — Galaxy y Material comparten Ajustes y barra (8 posiciones por páginas fijas, Identificar en Buscar o en la barra), fluidez de Material (esquema de colores estable), símbolos centrados, Visualización y buscador en la Biblioteca de Material, ✓ de playlist, Perfil del mes y Radio de Material en Galaxy, logos de radio dentro de la app y carátula de lo que suena, mini arreglado; PR #149 y #151–#162. Pendiente de Jorge: medir otro vídeo de Material (fluidez) y decir qué icono de la esfera del reloj sale sin aro.
- **3.0.0 publicada (3-nov, PR #150, run 41665394709; OK de Rubén: «sácame ya la actualización y vamos arreglando cosillas en la oficial»), con la 2.58.0 de Leo dentro:** estilo Material, que sustituye a Inmersivo y deja atrás Apple Music; decidido con el prototipo del 2-nov (documento «Decisiones del prototipo»). Galaxy, Coche, el reloj y Windows no cambian, salvo el arreglo del fotograma sin portada al abrir el reproductor (OK de Rubén). Segunda pasada (3-nov): todo lo de Material rehecho tal cual el prototipo, sin piezas recicladas de Galaxy (pantallas y animaciones).
- **3.0.2 (4-nov, publicada con el OK de Rubén, PR #164):** la lista de 21 puntos de Rubén del 3-nov (ver TECNICO.md), sobre la 3.0.1 de Jorge/Leo (#163). Pendiente de diseño Material: Información de canción, Actualizar, Identificar, Sin conexión y el interior del selector de dispositivos.
- Pendiente para la 3.0.2 (Rubén, 3-nov): comprobar en su móvil que salen los logos de las emisoras de Kalena (llegaron con la 2.58.0) y las fotos de artistas; el gesto de atrás y la vuelta exacta a la tarjeta, vistos solo en capturas; la tablet con el reproductor en panel sigue con el reproductor anterior.
- Antes: 2.58.0 (3-nov, con el OK de Rubén pasado por Jorge: el repaso de Jorge de la 2.57.0, PR #130–#147 de Leo; reloj 1.15.0 y Windows 1.6.0). Radio Browser se ha quitado: las emisoras salen solo de «Emisoras de Kalena» (publicada con `radio.yml`). Pendiente de Jorge: decir qué variante del icono de la esfera del reloj no lleva aro gris (#135) y probar los controles nuevos en el reloj. Antes: 2.57.0 (29-oct). Antes: 2.56.0 (publicada el 28-oct). **28-oct, Rubén: «tenemos que rehacer todo el trabajo hecho y dejar atrás lo de Apple Music, no me convence».** Decidido con él: quitar todo lo hecho desde la 2.41.0 (nada se conserva: ni Fijados, ni géneros, ni los arreglos de esos días), dejando lo de Leo y Jorge (2.46.0: radio, G1, G4, puntos 2 y 3, reloj 1.13.1, Windows 1.4.0, arreglos de Biblioteca). Hecho en la 2.56.0 revirtiendo los PR #83–#109 de Rubén; la 2.41.0 solo se apaga (FullPlayer: reform = false) porque el carrusel de Galaxy (G1) se construyó encima de su código. Siguiente: diseño nuevo de Inmersivo, que pasará a llamarse **Material Galaxy**, con elementos Material (Google), en toda la app; opciones con imágenes antes de programar. Galaxy (el de Jorge, One UI) se queda igual. Lo escrito más abajo sobre la reforma «como Apple Music» queda solo como historia.
- Kalena para Windows (módulo `desktop`, Compose Desktop + mpv): 1.9.0 (1.9.0: Kalena Connect con la ventana cerrada y bandeja; 1.8.0: la misma distribución en Galaxy y Material; 1.6.0: barra esmerilada, carátula ampliada y Emisoras de Kalena; 1.5.0: nueva distribución de Galaxy, repaso de Jorge de la 1.4.0; antes 1.2.0: 1.2.0: solo la actualización de herramientas y librerías; lista 1 de fallos de Jorge arreglada en 1.0.1; 1.1.0 trae su propio actualizador con aspecto de Windows 11, no del móvil: ui/Fluent.kt + data/Updater.kt, lee kalena-windows.json de la release «windows»; la estética, lista 2, va después), versión propia en `desktop/build.gradle.kts` (kalenaWindowsVersion). Se publica como MSI en la release fija «windows» de kalena-releases (workflow windows.yml lanzado a mano con publish_release; compila solo cuando cambia desktop/). La numeración se reinició en 1.0.0 tras la 2.2.3.
- Letras (2.14.0, decidido por Rubén el 10-oct, agobiado con el lío: «elimina todo lo que hemos hecho sobre la letra estos días y empezamos de nuevo y nos administramos mejor»): vuelta a como estaban antes de la 2.8.0. Kalena solo muestra la letra de Jellyfin (y la de LRCLIB si se activa) con su karaoke; se quitaron el editor de letras, la IA en el móvil, «Karaoke para toda la biblioteca», LiriQo y la búsqueda de versiones (el código sigue en el historial de git: 2.8.0–2.13.6 y la rama de la 2.14.0 sin publicar). Se mantienen «Editar información» (solo administradores), los arreglos del karaoke del reproductor (2.13.x) y la fuente en tres títulos. Si se retoma: por fases pequeñas, una cosa cada vez, y gastando pocos minutos de GitHub Actions (el 10-oct se agotaron los 3000 del mes, sobre todo con las pruebas de la IA de 25–45 min por canción). Lo aprendido: los tiempos de Apple Music vía LiriQo coincidían al 99 % con la letra buena; la IA del móvil tardaba 17–35 min y con el umbral 0,30 colocaba muy pocas líneas.
- Proveedores de letras (11-oct, Rubén; hecho en 2.16.0): al poner una canción Kalena busca la mejor letra (sílabas > palabras > líneas > texto) y, si es mejor que la de Jellyfin, la GUARDA en Jellyfin sola (decisión de Rubén), una vez, solo si es de un nivel mejor, mismo título y duración, y la misma letra. Medido el 11-oct desde la sesión (con la red del entorno abierta por Rubén en «Full»; recordarle que puede volver a «Trusted»): LyricsPlus encontró 13 de 13 (las 7 internacionales y 2 de 6 españolas poco conocidas palabra a palabra o por sílabas, el resto por líneas; < 1,5 s); KuGou tenía palabra a palabra 2 de esas 4 por líneas; LRCLIB por líneas y corta si se le pregunta seguido (503); Unison (letras de usuarios) 0 de 13: no se usa. Descartados: BetterLyrics/BiniLyrics/Musixmatch-Portato (protección Cloudflare Turnstile), PaxSenix (su autor lo cerró todo salvo Apple Music), lrc.red (lo mismo que Apple), NetEase (nada palabra a palabra en español), Spotify/Musixmatch directos (piden cuenta). Rubén: el brillo de notas largas solo con letras por sílabas (karaoke); desde 2.16.1 todo lo de Apple Music cuenta como karaoke y el brillo va por palabra entera (las sílabas juntas), de 0,25 s a 0,85 s; desde 2.20.0 se calca de las grabaciones de Apple Music de Rubén.
- Editor de letra (2.16.2, Rubén 11-oct: «me meten los nombres de los compositores en la letra»; ejemplo «Bass Persuades» de Miley Cyrus con «Produced by：…»): los créditos se quitan solos y el editor solo borra líneas y corrige texto, SIN tocar tiempos (Rubén no quiere sincronizar a mano). Lo editado se marca en Jellyfin y nunca lo pisa internet.
- Siguiente (2.17.0): karaoke con relleno de izquierda a derecha con borde suave por sílabas, brillo en notas largas (solo sílabas), la palabra cantada sube un poco, línea actual blanca y negrita, resto gris, desplazamiento suave; sin desenfoque (Jorge). Mostrar los coros (`LyricLine.background`). Después: IA en el PC de Rubén (RTX 5060) solo para las canciones que se queden sin palabra a palabra.
- Letras 2.20.0 (12-oct, Rubén: «Lo quiero como Apple Music», «que lo hace todo tal cual Apple Music»): todo medido solo en sus tres grabaciones de Apple Music para Android (relleno, palabras sostenidas, cascada, colocación, profundidad, notas largas entre líneas). Apple desenfoca un poco las líneas lejanas; Rubén: «el desenfoque no hace falta» (como Jorge en la 2.17.0), así que no hay desenfoque. Rubén pidió también la fuente de Apple «para las letras pequeñas y las grandes»: San Francisco no se puede distribuir en Android, así que va Inter (OFL), la más parecida, con sus dos versiones (Display para la letra grande, Text para la vista previa y los coros); solo en las letras (antes las letras usaban la fuente de la app). Rubén quiere poner San Francisco en su móvil: se hizo «Tipografía de las letras» (Ajustes → Letras; Rubén: «que no interfiera» con la tipografía de la app: va aparte, con su propia carpeta), con un archivo del móvil para la grande y otro para la pequeña que nunca salen del dispositivo; Kalena no lleva ni sube San Francisco (su licencia no lo permite) y se le avisó de que la licencia de Apple tampoco permite usarla en Android. Rubén 13-oct: «Prefiero siempre la de Apple» (2.22.0: Apple con tiempos gana a todo y sustituye en Jellyfin a otra versión). Tamaño: 33 sp en «Normal» y Bold (2.22.0: medido lado a lado con Apple en el mismo móvil; la 2.20.0 puso 35 con una densidad supuesta).
- Plan para cuando Rubén retome la letra (10-oct, solo hablado, nada empezado): 1) letras de internet primero (Apple Music y similares); 2) la IA en el PC Gaming de Rubén (RTX 5060, 8 GB; necesita PyTorch con CUDA 12.8 o más), en lote y solo para las canciones sin fuente; 3) las letras se guardan en Jellyfin y Kalena solo las lee. Medir primero con 3 o 4 canciones con letra buena. Rubén piensa pasar Jellyfin de la Raspberry (le quedan 400 GB) a un NAS UGREEN DXP2800 con 2 discos de 4 TB.
- Letras entre dispositivos (2.14.0; Rubén: «que se sincronicen los cambios de letra entre dispositivos»): las letras se guardan en Jellyfin; el fallo era que la copia del móvil se mostraba sin volver a preguntar. Ahora se muestra al momento y se comprueba con Jellyfin (como mucho cada 2 minutos por canción; al reproducir, una vez por sesión); sin conexión, la del móvil.
- Nota de Jorge del 10-oct (decidido por Rubén ese día; una versión cada vez y que la pruebe antes de seguir): 1) 2.14.1 portadas animadas solo en Álbumes, cabecera del álbum y carátula del reproductor (Móvil y Tablet); en Coche y en el resto, fijas (también la página de canción). 2) Hecho en 2.15.0: fuera KalenaZuneki; ZunekiKalena Regular en el título de arriba de todas las pantallas, en los tres modos (Inicio y Coche llevan el logo oficial, sin título de texto). 3) Karaoke con relleno letra a letra en el reproductor (pantalla de letras y línea bajo la carátula), igual para letras por palabra y por línea (la estimada no se distingue), con tope por sílaba, el arreglo de la última palabra (2.13.3) y el brillo de notas largas (2.13.6). 4) La búsqueda de sincronización por lotes, más adelante (cuando Rubén retome las letras).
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
- Publicación (desde el 26-oct, PR #64): nada se publica solo. Cada versión va en
  un PR; fusionarlo y publicarlo necesita el OK expreso de Rubén. Para publicar:
  Actions → «Android build» → Run workflow en `main` con `publish_release` marcado. El job
  `release` firma la APK (rotación) y la publica en `kalena-releases` como «Kalena X.Y.Z»
  (etiqueta `vX.Y.Z`) con el APK del reloj; si `vX.Y.Z` ya existe, falla sin tocar nada (sube la
  versión). Ya no se borran versiones antiguas. Windows igual: «Windows build» con
  `publish_release`, solo si su versión es más nueva y con mpv fijado (`MPV_RELEASE`/`MPV_SHA256`).
- Push y PR solo compilan y prueban, sin secretos (APK de release sin firmar, para las
  comprobaciones). Registros y resultados de pruebas: artifacts de cada ejecución (`ci-logs-N`,
  14 días; `release-logs-N` con el mapa de R8 de lo publicado, 90 días). La rama `ci-logs` ya no
  se actualiza.
- La prueba en emulador con Jellyfin real (workflow «End-to-end») se lanza solo cuando hace falta;
  capturas en la rama `e2e-logs`.
- Pendiente de Rubén (ajustes de GitHub): Environment «release» con su aprobación y limitado a
  `main` para `RELEASES_TOKEN` y los secretos de firma, y proteger `main`.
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
- No tocar nada que no se pida; mantener la estética One UI en Galaxy y en las partes que no son
  Inmersivo. En Inmersivo manda su lenguaje propio (sección «Lenguaje de Inmersivo», más abajo).
- Seguridad: nada de contraseñas en texto plano ni credenciales o tokens en código o registros;
  HTTPS y almacenamiento seguro.
- Comunicación en español.

## Norma de Jorge (16-oct): Galaxy no se toca sin consultarle
- Los cambios estéticos y de interfaz por iniciativa propia van al estilo **Inmersivo**. Si también
  quedarían bien en **Galaxy**, se consulta antes a Jorge y solo se añaden si dice que sí. Incluye las
  partes comunes (Inicio, Biblioteca, Ajustes, reloj…) si el cambio altera cómo se ve Galaxy.
- Los arreglos de fallos que no cambian el aspecto se hacen en los dos sin preguntar.
- Nota del 16-oct (lista de cambios G1-G7 y 1-15) en curso; «Kalena para Windows» va aparte, después.

## Reforma de Inmersivo (2.40.0, encargo de Rubén del 26-oct)
- Solo con el estilo Inmersivo en Móvil y Tablet: Galaxy, Coche y el reloj quedan como estaban
  (en código: LocalReform y PlayerMorph.reform; los menús, KalenaSheet, con tintedMenus(); el mini,
  LocalMiniStyle). Desde la 2.42.5 lo de detrás sí se oscurece al abrir (fase 4 del 27-oct).
- 2.40.5 (Rubén): anterior, play/pausa y siguiente siempre blancos; menús de cristal esmerilado
  (difuminando lo de detrás), no teñidos de color. Con letra o cola, abrir/cerrar con la forma
  medida de BitChord (cabecera en la tarjeta, portada ≈ p^0.45, tarjeta ≈ √p) pero a la velocidad
  de la tarjeta: Rubén grabó despacio a propósito, la velocidad del vídeo no cuenta.
- Punto B del 26-oct (tarjeta → página de álbum/artista/playlist): hecho con un mecanismo propio
  (ui/navigation/CardTransform.kt), no con SharedTransitionLayout/sharedBounds, que en la 2.38.2
  tiraba la app («Placement happened before lookahead»). Cada portada de las páginas dice dónde
  está (Artwork → artSpot); la página que se abre busca la del elemento tocado cerca del dedo.
  Solo Inmersivo, ni Galaxy ni Coche, nunca con «Reducir movimiento».
- Rubén, 27-oct: «se ve todo mal hecho». En la 2.41.5 se rehízo como el zoom de iOS (la página
  entera crece desde la tarjeta) y se probó fotograma a fotograma con CardTransformRenderTest
  (KALENA_RENDER=1; imágenes en app/build/card-frames). Esa prueba encontró por qué no se abría
  animada y por qué el gesto de atrás no usaba las transiciones de Kalena (detalle en TECNICO).
  Cualquier cambio en esas transiciones se comprueba con esa prueba antes de publicar.
- Los tiempos y curvas son los que dio Rubén en su encargo (≈ 300/350 ms al abrir/cerrar, tarjeta
  ≈ p², portada 1-(1-p)³, cinta 350-400 ms, gelatina, latidos…), no medidos de vídeo. Si pide
  copiar otra app, se mide con `tools/medir_animacion.py` como siempre.
- Comprobado solo compilando y con las pruebas: falta verlo en un móvil y una tablet de verdad.

## Lenguaje de Inmersivo (reforma de Rubén del 27-oct)
- Rubén, 27-oct: la estética One UI y la portada circular del mini «son un poco del pasado». En
  Inmersivo, la reforma del 27-oct es el lenguaje de Kalena y sustituye a la regla «mantener la
  estética One UI». No revertirlo. En Galaxy sigue la norma de Jorge, igual que antes.
- Tokens en un solo sitio: `ui/theme/ImmersiveDesign.kt`, con `ImmersiveMotion` (muelles, curvas
  y tiempos), `ImmersiveShapes` (radios) e `ImmersiveLayout` (huecos y viñeta). Nada de valores
  sueltos por los ficheros: lo nuevo de Inmersivo sale de ahí. Galaxy no los usa.
- Muelles como en iOS (WWDC23 «Animate with springs»): rigidez = (2π / respuesta)² y
  amortiguación = 1 − rebote. `smooth()` es el `.smooth` de Apple (0,5 s, sin rebote, 158) y
  `quick()` es 0,35 s (322).
- Encargo por fases, decidido por Rubén el 27-oct. Cada fase lleva su versión y su PR, y Rubén
  la prueba antes de seguir:
  1. 2.41.0, estructura, fondo, portada y textos (hecho). El fondo es la portada viva con viñeta;
     frena en pausa y pasa a la siguiente canción con un fundido largo. La portada cambia con un
     fundido (sale a 1,08 y entra desde 0,94) en lugar del cover flow 3D, y al pausar se hunde
     (0,97, casi sin sombra). Título y artista cambian con un fundido. En el móvil, la línea de
     letra tiene siempre su hueco y los huecos son proporcionales a la altura.
  2. 2.41.5, barra, controles y fila de abajo (hecho). Todo medido en las capturas oficiales de Apple
     del reproductor (detalle en TECNICO.md) y dibujado en el ordenador para comprobarlo con números
     (ImmersiveRenderTest). Rubén eligió el 27-oct, a la vista de las medidas, hacerlo como Apple y no
     como decía su documento:
     - el nombre del dispositivo va debajo del icono, no en una píldora al lado;
     - lo activado lleva un círculo claro con el icono oscuro, no un recuadro de cristal;
     - los iconos son los de Apple (dos triángulos y su pausa);
     - aleatorio y repetir están solo arriba de la cola, no en la fila de reproducir.
     Se quitaron la píldora de play, los colores de la portada (el ajuste se oculta, no se borra), la
     gelatina y el giro del play. No medido (no hay grabación): cuánto se estira la barra y cuánto
     tardan las animaciones; si Rubén graba un iPhone, se miden con tools/medir_animacion.py.
  3. 2.42.0, letra y cola (hecho). La cola está medida en la captura oficial de Apple («Queue up your
     music»): píldoras de 38 dp, 13 dp entre ellas, a 32 dp de los bordes; filas de 58 dp con carátula
     de 48; asa de tres rayas; lo de la reproducción continua, atenuado al 43 % en su sección
     «∞ Reproducción automática». Una fila se mueve con el asa o manteniéndola pulsada; mantener y
     soltar sin mover abre sus opciones (como iOS). Apagar la reproducción continua quita lo que había
     añadido; encenderla en la última canción busca más al momento. Con la letra, los controles se
     funden y bajan 16 dp en 350 ms sin cambiar el sitio de la letra (LyricsChrome), y la letra se
     desvanece por encima de ellos. Comprobado fotograma a fotograma (LyricsChromeRenderTest) y la cola
     medida (QueueRenderTest). Apple tiene una cuarta píldora (Automix); Kalena, las tres pedidas.
  4. 2.42.5, abrir/cerrar y mini-reproductor (hecho y publicado). El mini está medido en las capturas
     oficiales de Apple: el del iPhone para Móvil y el del iPad para Tablet. Rubén eligió el 27-oct, a
     la vista de las medidas, hacerlo como Apple y no como decía su documento:
     - cápsula del todo redonda, no esquinas de 14 dp;
     - sin línea de progreso;
     - 48 dp de alto en Móvil (64 en Tablet, el iPad mide 65,8 pt);
     - al abrir el reproductor en el móvil, lo de detrás solo se oscurece (negro al 24 %, medido en la
       WWDC25), sin encogerse.
     Lleva portada cuadrada redondeada, título y artista, pausa y siguiente sin círculo, y el mismo
     fundido que el reproductor al cambiar de canción. Tablet: la biblioteca, la barra y el mini van
     con el progreso del panel. El mini se queda en su sitio mientras el panel crece de él, y la barra
     ya no se mete por debajo. Comprobado fotograma a fotograma (MiniRenderTest, TabletUnfoldRenderTest).
     Sin medir: la curva del oscurecimiento (lineal con el dedo).
     2.46.1 (vídeo de Rubén): con la barra plegada, como Apple, el play va dentro del mini y a la
     derecha va Buscar, en lugar del botón blanco de play. En Buscar, la de la izquierda es Inicio.
     Al plegar, «siguiente» se desvanece sin recortarse. Arreglo: la copia del mini que se ve al
     cerrar el reproductor enseñaba play y siguiente con la barra plegada.
  5. Páginas de álbum, artista y playlist.
  6. Menús contextuales (hecho en la 2.54.0, 28-oct): mantener pulsado un álbum, playlist o artista
     abre el panel (CollectionMenu.kt, rememberCardMenu) que crece de su portada; las canciones ya
     lo tenían desde la 2.52.0. Galaxy y Coche, como estaban.
- Fase 2 del lenguaje: llevarlo al resto de Inmersivo. Rubén lo elige pestaña por pestaña, con
  opciones con imágenes en el lienzo de diseño («Kalena · Inicio en Inmersivo»). En lo compartido
  con Galaxy, consultar a Jorge.
  - Inicio: hecho en la 2.47.0. Rubén eligió el diseño A, como Apple Music: «Tus mezclas» en
    tarjetas grandes y estanterías, medido en la captura oficial de Apple. Pidió además que las
    secciones cambien al entrar. Decidido con él:
    - el orden cambia al abrir Kalena o al volver tras 30 min fuera, no al pasar de una pestaña a
      otra;
    - cuatro secciones nuevas, solo en Inmersivo: «Un día como hoy», «Para esta hora», «Artista a
      fondo» y «Porque escuchaste…».
    Galaxy deja su Inicio como estaba.
  - Biblioteca: hecho en la 2.48.0 (lienzo «Kalena · Biblioteca en Inmersivo»). Rubén eligió la
    A (como Apple Music) con las píldoras de la B dentro de cada sección. Decidido con él:
    - Fijados ya en esta versión: lo que uno quiera (álbum, playlist, artista), mezclado y sin
      límite; se guardan en el móvil (PinStore), no en Jellyfin;
    - se fija desde el «⋯» de la página (el artista estrenó «⋯» para ello); los menús
      contextuales completos siguen en la fase 6.
    Galaxy deja su Biblioteca como estaba.
  - Menús «⋯»: hecho en la 2.49.0 (lienzo «Kalena · Menús «⋯» en Inmersivo»). Rubén eligió la
    A: el botón crece hasta un panel de cristal en su esquina, como Apple Music de iOS 26, con
    acciones rápidas arriba y grupos. Adelanta parte de la fase 6; los menús de mantener pulsado
    (canciones, portadas) siguen en ella. El panel es siempre de cristal oscuro, como la hoja de
    antes (decisión de Rubén del 26-oct); dentro de otra ventana (una hoja) sigue la hoja.
  - Buscar: hecho en la 2.50.0 (lienzo «Kalena · Buscar en Inmersivo»). Rubén eligió la A
    (como Apple Music, campo abajo en la barra). Sus géneros tenían errores en Jellyfin y no puede
    editarlos todos: decidido usar el género de Apple Music de cada álbum (AppleGenres: por
    artista, solo nombres, guardado en el móvil, Jellyfin no se toca; si Apple no tiene el álbum,
    el del artista; si tampoco al artista, el de Jellyfin). También lo usan los ánimos de Inicio
    (solo Inmersivo).
  - Fase 5 (páginas de álbum, artista y playlist): hecha en la 2.51.0 (lienzo «Kalena · Páginas
    en Inmersivo»). Rubén eligió la A (como Apple Music de iOS 26.4/27). Solo el móvil de
    Inmersivo: álbum y playlist con la portada centrada (ImmersiveDetail; el álbum con portada
    animada sigue a todo lo ancho), artista con nombre 32, botones 44/68/44 y tarjeta 116
    (ImmersiveArtist). Tablet y Galaxy como estaban.
  - Menús de canción: hechos en la 2.52.0 (vídeo de Rubén del 27-oct: «esos menús por toda la
    aplicación, a los nuevos»). SongActionsSheet usa el panel (AnchoredMenu) en Inmersivo: crece
    de un círculo bajo el dedo (el «⋯» tocado) o de la portada pulsada; Galaxy, Coche y dentro de
    hojas, la hoja de siempre. Arriba Siguiente · Al final · Playlist.
  - Hojas de Inmersivo como iOS 26: hecho en la 2.53.0 (Rubén, 28-oct: «las que suben adaptarlas
    al diseño como salen en Apple Music»): flotantes, redondeadas, barrita, título centrado y X.
  - Orden de Inicio (Rubén, 28-oct, 2.53.1): primero las 8 píldoras (Accesos rápidos) y debajo «Tus mezclas»; el resto, barajado por sesión.
  - Géneros a mano (2.55.0, Rubén 28-oct: «permite editar los géneros, tengo muy pocos en Buscar»): por álbum (Buscar agrupa álbumes), AlbumGenre.Source.USER, en el móvil y por encima de Apple; Jellyfin no se toca. Inicio de Inmersivo sin «Según tu estado de ánimo» («apenas lo uso»).
  - Siguientes: Identificar canción y Perfil, con opciones.

    (páginas de álbum, artista y playlist) va después de Buscar.
- Sin vídeos de Apple Music de Rubén: su Apple Music para Android está desactualizado. Las
  referencias son del Apple Music actual de iOS (iPhone para Móvil, iPad para Tablet) y se buscan
  en la red; cada número medido se anota en TECNICO.md con su enlace y su segundo.
- Rubén, 27-oct: «No me hagas nada raro ni a ojo, investiga bien antes». Antes de programar cada
  parte, buscar referencias de Apple y medirlas. Las mejores son las capturas oficiales de las
  guías de soporte de Apple (support.apple.com/guide/iphone): se sacan con un navegador, porque las
  imágenes cargan por JavaScript, y se miden con OpenCV. Después hay que dibujar lo hecho con
  ImmersiveRenderTest (KALENA_RENDER=1) y comparar con números. Si lo medido contradice el
  documento de Rubén, preguntarle antes.
- Referencias en vídeo (27-oct): YouTube no deja descargar desde el entorno («Sign in to confirm
  you're not a bot»). Sí se pueden descargar los vídeos de la WWDC (enlaces `devstreaming-cdn.apple.com`
  en la página de cada sesión) y las imágenes de las Human Interface Guidelines. El encargo original
  de Rubén es «Prompt-Reforma-Inmersivo-Kalena-1.md» (no está en el repositorio): §8 abrir y cerrar,
  §9 mini-reproductor.
- Compilar y dibujar los renders en la propia sesión (27-oct): hace falta la red del entorno en «Full»
  (recordar a Rubén que vuelva a «Trusted» al acabar). El SDK se instala con las cmdline-tools de
  dl.google.com («platforms;android-37.0»). Si Maven Central da 429, se usa el init script de la
  réplica de Google (ver «Plan siguiente», punto 1). Las pruebas de dibujo usan la fuente de la app,
  Figtree, para que las letras midan como en el móvil.

## Plan siguiente (24-oct, acordado con Rubén; retomar cuando haya uso)
1. Hecho en 2.39.0 / reloj 1.12.0 / Windows 1.2.0 («Actualiza todo», 26-oct): todo a lo último
   (detalle en TECNICO.md). Sin hacer a propósito: targetSdk (cambia el comportamiento de Android) y los avisos de funciones antiguas (TabRow,
   SwipeToDismiss, Locale…), que no cambian nada visible. Si Maven Central da 429 al descargar, usar
   solo en la máquina (no en el repo) un init script de Gradle que ponga primero
   https://maven-central.storage-download.googleapis.com/maven2/ en pluginManagement y en
   dependencyResolutionManagement. Haze 2 sí está (Rubén: «ya nos adaptaremos a los cambios»): si el
   cristal se ve distinto, ajustarlo en ui/theme/LiquidGlass.kt (en Galaxy, consultando a Jorge).
2. Rehacer las animaciones por zonas, midiendo cada una con `tools/medir_animacion.py`:
   reproductor de Inmersivo → navegación general → pequeñas → reloj. Galaxy solo con el sí de Jorge.
3. Vídeos que Rubén va a grabar (referencia + Kalena, dos portadas distintas, sin «Reducir movimiento»):
   - Inmersivo: abrir/cerrar el reproductor (tocando y arrastrando), letras, cola, siguiente/anterior
     (botón y deslizando la portada), play/pausa.
   - Navegación: cambiar de pestaña, entrar en álbum/artista y volver con el gesto atrás despacio,
     bajar en un álbum (cabecera y barra de pestañas).
   - Pequeñas: selector de dónde suena, aparición de portadas al cargar.
   - Reloj (Spotify): inicio/biblioteca, dónde suena, cola, «Añadir a lista», portada → reproductor.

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
Desde 2.31.1 un álbum puede tener su propia portada fija: la animada como «Primaria» y la fija como «Miniatura»
(Thumb) en Jellyfin; Kalena usa la «Miniatura» donde la portada sale quieta (cuadrículas, listas, minirreproductor,
notificación, coche, reloj, tablet a pantalla completa). Sin ella, el primer fotograma.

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
