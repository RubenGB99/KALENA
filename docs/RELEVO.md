# Relevo (Leo, 30-dic, tarde)

Forma de trabajar con Jorge (30-dic): 1) lista de cambios/añadidos/fallos sin tocar nada; 2) bocetos al momento (HTML renderizado con sus portadas, o en movimiento) para lo de diseño; 3) con todo aprobado, montarlo de una vez; 4) una completa y publicar. Lo ya visto en boceto va directo a la completa.

Rama `leo/galaxy-siguiente` (sale de main tras la 3.20.5). Hechos ya en la rama: nº 1 y 2.

## Lista (Galaxy salvo nº 10)
1. Inicio: «Tus emisoras» sola → fila ancha con nombres y «+N» (HECHO, sin probar).
2. «Ver todo» en One UI con el color del texto, no el acento (HECHO, sin probar).
3. Tablet: Tu semana sin hueco; el bloque se ajusta a las canciones (nº 1 grande a la izquierda, el resto en columna).
4. Tablet: Tus emisoras en fila con nombres cuando el bloque es ancho.
5. Tablet: Esenciales repartidos a lo ancho cuando caben.
6. Favoritos olvidados, Radios para ti y Novedades pasan de página solos (~6 s), se paran un rato al tocarlos; quietos con Reducir movimiento/TalkBack.
7. Inicio: fuera el difuminado de arriba al desplazar (`oneUiTopMask`).
8. Aurora C: que use toda la portada (cuatro trozos en zonas de la pantalla, girando/moviéndose, como Apple Music), menos desenfoque, más saturación, velo más ligero. Boceto en movimiento antes (portadas de Sia «This Is Acting», Los del Espacio, Meghan Trainor «Takin' It Back»).
9. Tablet: una sola aurora detrás de la página y del panel del reproductor (continua en la junta). Boceto antes.
10. Los dos estilos: textos que no caben se mueven en bucle; parejas (título/artista) sincronizadas, solo se mueve el que no cabe. Siempre en tarjetas, bloques, mini reproductor, reproductor y cabeceras; en listas largas solo la fila que suena.
11. Hecho para ti: las tarjetas que no se ven cambian de portada sin animación; las visibles cada ~15 s, de una en una, fundido más largo.
12. Biblioteca nueva (boceto aprobado, `bocetos/bib3.html`, `bib6.html`, `bib7.html`, `bib8.html` en la sesión): widgets Álbumes (mosaico), Artistas (caras), Playlists, Canciones, Descargadas y Todo; fijados; en móvil, «Todo» al bajar. Cada apartado su página con píldoras. Tablet: al entrar widgets izquierda + Álbumes derecha; Álbumes/Artistas/Playlists se abren a la derecha; Canciones/Descargadas/Todo a pantalla completa con ‹. Al abrir álbum/artista/playlist en tablet: portada y botones a la izquierda (en el sitio de los widgets), contenido en toda la derecha; ‹ vuelve. Móvil: portada arriba, contenido debajo.
13. En páginas de álbum, artista y playlist la aurora usa su portada.
14. Buscar nuevo, opción A (boceto `bocetos/bus.html`): buscador arriba con micro, Identificar en el botón ≋; bloques: Recientes (píldoras con portada, «Borrar todo»), Géneros (cuadrados de color con portada asomando), Décadas (píldoras), Añadido recientemente, Tus favoritos, Identificadas. Resultados: filtros, mejor resultado grande con «Reproducir» y «Abrir», canciones en tarjeta, álbumes/artistas/playlists en fila. Tablet: géneros de cuatro en cuatro, Recientes e Identificadas en columna al lado.

15. Barras, opción C (boceto `bocetos/bar.html`): barra y mini reproductor en una sola tarjeta de cristal; arriba lo que suena (portada, título, artista, anterior/pausa/siguiente), abajo las pestañas con nombre (Inicio, Biblioteca, Radio, Identificar) y el perfil. Sin nada sonando, solo las pestañas. Compactada (ajuste de Jorge, hoy apagado): se esconden las pestañas, queda la fila de lo que suena con el icono de la página a la izquierda; tocarlo las muestra. Tablet: la misma tarjeta en una fila (lo que suena a la izquierda, pestañas a la derecha), centrada; con el panel del reproductor abierto, en la parte de la página.

16. Reproductor, opción A (boceto `bocetos/rep2.html`): portada grande; debajo la vista previa de la letra SIN tarjeta (frase actual y la siguiente más tenue, tocar abre la letra); tarjeta de cristal con título, favorito, progreso, aleatorio/anterior/pausa (blanco grande)/siguiente/repetir; abajo una píldora con Letra, Salida y Cola. Tablet panel: igual en el panel, aurora continua (nº 9). Tablet pantalla completa: izquierda portada+tarjeta+píldora, derecha la letra grande (o la cola).

17. Biblioteca: fuera también el difuminado de arriba al desplazar (Jorge: sí).
18. Tablet: «Favoritos olvidados» con la portada más grande, ocupando el hueco (Jorge: sí).

Aurora nº 8/9 APROBADA (Jorge 👍, 30-dic 19:59), boceto `docs/bocetos/aurora-nueva.html`: capa base = portada entera muy difuminada (sin zonas negras); encima cuatro trozos (cada cuarto de la portada, ~95%×62% de la pantalla, desenfoque ~34 dp, saturación 1.9) en las cuatro esquinas, moviéndose y girando (23/29/26/31 s ida y vuelta); más dos manchas con los dos colores más vivos de la portada (Palette: tonos con saturación ≥0,45 y brillo ≥0,35, los dos grupos de tono más fuertes); velo negro 0,18→0,38. Tablet: una sola aurora a todo el ancho.

LISTA CERRADA (30-dic 19:59). Siguiente: construir todo en esta rama, revisión independiente, completa y publicar 3.21.0.
Lista de diseño completa (Inicio, Biblioteca, Buscar, barras, reproductor). Falta el boceto en movimiento de la aurora (nº 8 y 9).


**3.21.0 PUBLICADA (30-dic, PR #492, publicación 52845337259).** Lista cerrada entera. Siguiente: lo que diga Jorge al probarla.
