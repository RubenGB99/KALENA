# 3.3.0 — Material con todas las funciones de Galaxy (Jorge, 18-nov)

> En marcha en la rama `leo/v330` (sesión de Rubén, 18-nov). [x] = hecho y probado con capturas.
> Pendiente aparte: «Marcas de favorito/descargada en las filas» del álbum (aspecto de las filas).

Jorge, 18-nov 09:08: «quiero que la única diferencia entre Galaxy y Material sea el Aspecto».
Auditoría (18-nov) de lo que Galaxy hace y Material no. Rutas relativas a app/src/main/java/com/rubengb/kalena/.

## Biblioteca (ui/material/MaterialLibrary.kt vs ui/library/LibraryScreen.kt)
- [x] Orden por pestaña con todas las opciones (canciones: título, artista, álbum, año, añadido, duración, más escuchadas, aleatorio; álbumes: título, artista, año, añadido, más escuchados, aleatorio; artistas: nombre, añadido, aleatorio) — LibraryScreen 410-436.
- [x] Filtro Favoritos (vm.toggleFavoritesOnly) y filtro por año (vm.setYear) — LibraryScreen 437-477.
- [x] Playlists con el orden sincronizado `container.playlistOrder` (A-Z, Z-A, última escuchada, creación, nº canciones, personalizado) — LibraryScreen 665-673; hoy la hoja Visualización→Orden no hace nada en Material.
- [x] Orden personalizado: mantener pulsado y arrastrar (store.setCustom) — LibraryScreen 677-726 (Material usa filas en LazyColumn).
- [x] Botón Descargas (navigator.openOffline()).
- [x] Pestaña Canciones: botón Reproducir además de Aleatorio.
- [x] Estados de carga / error con Reintentar / vacío en listas paginadas.
- [x] Filtro «Descargadas» de artistas mira solo lo cargado.
- [x] Página Favoritos (si es pestaña): canciones, álbumes y artistas como Galaxy (MainScaffold 1508).

## Álbum (ui/album/AlbumScreen.kt vs MaterialPages 93-132 / MaterialDetail 216-429)
- [x] ⋮ Añadir a la cola / Reproducir a continuación / Editar álbum (admin).
- [x] Calidad (+ «Calidad mixta» → MixedQualitySheet), Atmos, marca de descargado.
- [x] «Disco N» y números de pista reales.
- [x] Información (descripción) y «Más de [artista]».
- [x] Deslizar abajo para actualizar; aviso «Mostrando datos guardados».
- [x] Varios artistas → selector (ArtistPickerSheet).
- [x] Aleatorio con modo aleatorio de verdad (shuffle = true).
- [x] Marcas de favorito/descargada en las filas.

## Playlist (ui/playlist/PlaylistScreen.kt vs MaterialPages 134-213, 366-442)
- [x] Ordenar canciones dentro de la playlist (container.playlistSort; reproducir en ese orden).
- [x] Deslizar abajo para actualizar; marca de descargada; mensaje de playlist vacía.
- [x] Editor: acciones Subir/Bajar para lector de pantalla.
- [x] Aleatorio con shuffle = true.

## Artista
- [x] Deslizar abajo para actualizar; línea «N álbumes · N singles y EPs».

## Reproductor / mini
- [x] Tocar la portada abre el álbum (o la canción); «Reproduciendo desde» también para canción/mezcla.
- [x] Chip de salida con nombre del dispositivo («Este dispositivo», Bluetooth…) y «Sonando en X».
- [x] Letra abierta con barra de progreso y controles visibles, y ⋮.
- [x] (Rubén, 18-nov: las de aspecto —portada, controles, tamaño/tipo/posición de la letra— ocultas en Material; las demás, respetadas) Ajustes → Reproductor (favorito, información técnica, barra de progreso, aleatorio/repetir, tamaño de controles…) y Ajustes → Letras (tamaño, tipografía, resaltado, desplazamiento, posición) respetados en Material.
- [x] Temporizador con el tiempo que queda en el ⋮.
- [x] Mini: deslizar a la derecha reinicia si van >3 s (previous()); botón Anterior en la píldora.

## Cola (ui/player/QueuePanel.kt vs MaterialQueue.kt)
- [x] Aleatorio / Repetir / Reproducción automática arriba; Historial (volver a poner, Borrar); Vaciar con confirmación; «De [contexto]» y sección automática; opciones de canción (pulsación larga / ⋮); deslizar para quitar; accesibilidad.

## Inicio / Buscar / otros
- [x] Inicio: interruptores de secciones de Ajustes; secciones de Galaxy (Vuelve a escuchar, Hace tiempo que no suenan, Viaje en el tiempo, Artistas recientes, Lo que más escuchas, Tus favoritos, Tus playlists con Ver todo, Canciones recientes); ocultar «favoritas al azar» sin favoritos; entrada del Kalena Recap (1-dic a 15-ene).
- [x] Buscar: «Ver todo» en canciones.
- [x] Radio en tablet: fila de emisoras; temporizador con tiempo.
- [x] Perfil: insignia de admin, «Usuario de Jellyfin», punto de actualización nueva.
- Tema claro/oscuro: ver abajo (Jorge quiere los dos en Material).

## Lo de Material que pasa a Galaxy (Jorge, 18-nov 09:22: «Sí, ambas»; aspecto de Galaxy: enseñar capturas antes)
- [x] Buscar: búsquedas recientes (Borrar todo), canciones identificadas, categorías para explorar, filtros Todo/Canciones/…, resultado principal.
- [x] Biblioteca: deslizar de lado para cambiar de pestaña, filtro «Descargadas», orden «Recientes» (lo último escuchado), menú (⋮ / pulsación larga) en tarjetas de álbum y playlist (Fijar, Reproducir, Descargar), «Favoritas» como playlist, tarjeta «Nueva playlist».
- [x] Inicio: Tu semana, Un día como hoy, Artista del día, Tus emisoras.
- [x] Álbum/playlist ⋮: Fijar arriba. Artista: botón de mezcla del artista.
- [x] Reproductor: «Calidad de audio» en ⋮; fijar emisora en «Tus emisoras»; «Me gusta» en el menú de canción. Página de canción: favorito.

## Tema claro en Material (Jorge, 18-nov 09:22: sí)
- [x] Material con tema claro y oscuro como Galaxy (hoy siempre oscuro): esquema claro desde la portada, el ajuste «Tema» visible en Material.

Estado (18-nov, noche): todo hecho en `leo/v330`. Lo que va a Galaxy espera el OK de Jorge con capturas. «Me gusta» en el menú de canción de Galaxy: preguntado a Jorge (Rubén lo quitó de los menús el 20-oct). La página de canción de Galaxy ya tenía favorito.
