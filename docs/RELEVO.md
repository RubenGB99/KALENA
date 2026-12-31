# Relevo — Galaxy 3.23.0 publicada (31-dic)

3.23.0 publicada (PR #495): la segunda lista de Jorge del 31-dic (8 puntos). Pendiente de ver con Jorge en su móvil/tablet: el bucle de cinta, la cabecera de Biblioteca que sube con la lista, y las tarjetas de tablet con sus datos (la tira de Radios solo sale si la radio trae varias portadas). Sigue pendiente de 3.22.0: «¿Buscas algo más?»/⌕ en los dos estilos, «Vuelve a escuchar»/«Nuevo en tu biblioteca» seguidas oscuras, portada negra de «GODFATHER 2.0», el ‹ que a veces falta.


3.22.0 publicada el 31-dic (PR #494). Hecha la lista de 25 de Jorge (abajo, como referencia). Pendiente de Jorge:
- Ver en su móvil: aurora y batería, Ajustes, Identificar y el equilibrio de tarjetas; retocar Ajustes según lo vea.
- Decidir si «¿Buscas algo más?» y la ⌕ de cada apartado de Ajustes (estaban en el boceto) van a los DOS estilos; se dejaron fuera por la norma de paridad.
- «Vuelve a escuchar» y «Nuevo en tu biblioteca» de Inicio salen seguidas como tarjetas oscuras (secciones de debajo de los widgets): revisar con él.
- Portada negra de «GODFATHER 2.0» en Identificar: sin reproducir aquí (sin sus datos).
- El ‹ que a veces falta al abrir una página: sin reproducir.


3.21.0 publicada el 30-dic (PR #492). Jorge la probó y cerró esta lista el 31-dic a las 11:26. Rama: `leo/galaxy-arreglos`.
Forma de trabajar: lista → bocetos rápidos de lo que sea diseño → hacerlo todo → revisión independiente → completa → publicar una versión.

1. Aurora: se nota la foto y «parece LSD» (demasiado color). APROBADO el «punto medio» (31-dic 13:55, `bocetos/Aurora punto medio.html`): base blur ~76 dp sat 1.4 brillo 0.92; tres trozos (sin el inferior izquierdo) blur ~64 dp sat 1.5 opacidad 0.75, lentos (46/52/58 s); sin manchas de colores vivos; velo según luminancia de la portada (arriba 0.24→0.52, abajo 0.44→0.66).
2. Listas sobre negro sólido (Canciones, columna derecha de álbum/artista/playlist en tablet) con corte brusco → sobre cristal, sin negro.
3. Playlist en tablet: debajo de la portada pone «Playlist» en vez del nombre.
4. Al abrir álbum/playlist: un momento toda negra (aurora tarda) y sin el ‹.
5. Cuadrículas de Biblioteca: nombres cortados con «…» → en bucle.
6. Vista previa de la letra: primera letra cortada (margen).
7. Píldora del reproductor: «Cola» cortada por un nombre de dispositivo largo.
8. Reproductor: falta el corazón junto al título (¿por Kalena Connect?). Mirar antes de tocar.
9. Tablet: no se nota la ventana. Jorge (31-dic 13:55, dibujo): la página y el panel del reproductor como dos ventanas redondeadas separadas por un marco NEGRO (arriba, entre las dos y alrededor); la aurora solo dentro de las ventanas (la misma aurora continua en las dos, cortada por el marco).
10. Pestaña «Identificar canción» con letras cortadas (móvil y tablet).
11. Hueco vacío bajo los widgets de Biblioteca (tablet y móvil): no salen los fijados. Jorge eligió A (31-dic 13:26): sin fijados ni «Todo», los widgets crecen hasta llenar la pantalla (Álbumes 3×4 portadas, Artistas y Playlists con más caras/portadas, Canciones y Descargadas al final); con fijados o «Todo», tamaño normal.
12. Píldora del reproductor igual de ancha que la tarjeta de controles.
13. Tablet: con los widgets a la vista, la tarjeta de al lado sin píldoras de apartados (solo en páginas a pantalla completa y móvil).
14. Inicio: intercambiar «Radios para ti» (izquierda) y «Descubre» (derecha), móvil y tablet.
15. Aviso «Sin conexión · Usando lo guardado» encima de los bloques: que no tape.
16. Barra de progreso de la tarjeta de abajo: dos líneas que no casan → una sola línea limpia.
17. Textos en bucle que recortan la primera/última letra aunque estén quietos («LOS40 Classic», «Grand Theft Auto VI»); bordes sin desvanecido al moverse; título de lo que suena cortado sin moverse.
18. Reproductor con la cola: aleatorio/repetir duplicados, hueco en la tarjeta, la cola suelta con textos apagados y cortes bruscos → bloque de cristal.
19. Textos blancos ilegibles con auroras claras → velo según lo clara que sea la portada + sombra suave en títulos sueltos.
20. Novedades (móvil): hueco a la derecha en la última página.
21. Tu semana (móvil): hueco a la derecha del Nº 1.
22. Equilibrio entre tarjetas oscuras, de color, de cristal y aurora libre en TODA la app. APROBADO (31-dic 13:55) el boceto `bocetos/Equilibrio de tarjetas.html`: nunca dos iguales seguidas; color = tono de su contenido; aurora = sin tarjeta.
23. Pestaña seleccionada ilegible (acento sobre cristal) → contraste asegurado; igual para acentos sobre la aurora.
24. Identificar nuevo para Galaxy. APROBADO opción A (31-dic 14:09, `docs/bocetos/identificar.html`): botón grande de cristal sobre la aurora, ondas al escuchar, resultado con portada grande + Reproducir/Ver álbum/⋯ + «Está en tu biblioteca» oscuro; identificadas por días en bloques (cristal / color). Portada negra en «GODFATHER 2.0»: mirar.
25. Ajustes nuevo para Galaxy. APROBADO (31-dic 14:07, `docs/bocetos/ajustes.html`, se retoca al verlo en la app): estilo de los ajustes del reloj Samsung; fondo casi negro con la aurora (misma que el resto) entrando por la IZQUIERDA y apagándose a la derecha (blur ~70, sat 1.3, brillo 0.75; velo horizontal 0.35→0.78→0.93); grupos de 2-3 opciones en tarjetas oscuras con separador fino; icono en círculo gris; barra-píldora «Buscar un ajuste» + ⋮; dentro: ‹ título ⌕; valor debajo del nombre en el acento de la aurora (aclarado, legible), NADA de azul; interruptores con el acento; cabeceras pequeñas grises; «¿Buscas algo más?» con enlaces; tablet: categorías izquierda, contenido derecha.

LISTA CERRADA Y APROBADA (31-dic 14:09): «Ya está todo, puedes ponerte a trabajar y publicar».
