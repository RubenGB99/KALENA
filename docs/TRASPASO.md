# Kalena — contexto para conversar sobre la app

> Documento para pegar al empezar una conversación con Claude (u otra IA) y hablar de Kalena con
> todo el contexto. **Es solo para hablar, opinar e idear.** El código, las versiones y las
> publicaciones los sigue haciendo Rubén con su propia sesión de Claude Code. Desde esa otra
> conversación no se cambia nada del repositorio ni se publica nada.
>
> Actualizado: 6 de octubre de 2026, versión 2.2.0.

## Qué es Kalena

Kalena es una app Android de música para escuchar la biblioteca propia de **Jellyfin**, el servidor
multimedia casero de Rubén. La hace Rubén con ayuda de Claude. Está pensada para él, no para la
tienda de Google Play.

- **Estética:** estilo One UI de Samsung, con cristal esmerilado, esquinas redondeadas y
  animaciones suaves.
- **Modos de pantalla:** tres, independientes entre sí.
  - **Móvil:** en vertical.
  - **Tablet:** en horizontal, con el reproductor integrado como panel lateral. Las ventanas van
    enmarcadas arriba y abajo, y el panel se cierra deslizándolo hacia abajo.
  - **Coche:** pantallas grandes y simples.
- **Tecnología:** Kotlin, Jetpack Compose y Media3 (ExoPlayer). Se compila y publica sola en
  GitHub cuando se sube un cambio.
- **Actualizaciones:** la app avisa de cada versión nueva y muestra sus novedades.

## Qué hace hoy

- **Inicio:**
  - Accesos rápidos a lo último que has escuchado.
  - «Tus mezclas», generadas con tu propia música.
  - «Según tu estado de ánimo»: ocho tarjetas con ilustraciones de Rubén (Con energía, Fiesta,
    Relax, Concentración, Nostalgia, Melancolía, Romántico y De noche).
  - Álbumes recientes, olvidados o por descubrir, favoritos, playlists y más.
  - Las secciones se pueden ocultar.
- **Portadas de playlists:**
  - Kalena dibuja encima el logo (la K) y, según el ajuste, el nombre.
  - El logo toma el color más vivo de cada portada, y la portada lleva un contorno fino de ese
    color (en las vistas de cuadrícula, no en las listas).
  - El nombre es blanco, sobre una sombra oscura.
  - Ajuste «Nombre de las playlists» con cuatro opciones: en la portada y debajo; en la portada con
    las canciones debajo; solo en la portada; solo debajo.
  - Los álbumes no llevan ninguna marca.
- **Artistas sin foto:** muestran sus iniciales sobre un degradado de color propio.
- **Biblioteca:** varios modos de vista (listas, cuadrículas, tarjetas…) y orden de las playlists
  por título, artista, álbum o añadidas recientemente.
- **Reproductor:**
  - Letras sincronizadas, con modo karaoke en las sincronizadas palabra a palabra.
  - Vista previa de la letra, cola, ecualizador, fundido entre canciones y calidad de streaming.
  - Varios estilos de barra de progreso.
- **Reproducción automática** (1.8.0): al acabarse la cola, sigue con canciones parecidas de la
  biblioteca, elegidas por Jellyfin, como el Autoplay de Spotify.
- **Identificar canción** (en fase de prueba; solo Móvil y Tablet):
  - Escucha 10 segundos con el micrófono y reconoce la canción con el servicio AudD.
  - Rediseñada en 2.1.0: el círculo es el botón, con tres ondas a cada lado que se encienden
    mientras escucha; en reposo, todo quieto.
  - Muestra el resultado con portada grande, «Escuchar 30 s», «Abrir en Spotify» e «Identificar
    otra canción».
  - Guarda un historial agrupado por fechas, compartido entre el móvil y la tablet a través de la
    cuenta de Jellyfin.
  - Nunca empieza a escuchar sola.
- **Perfil → Actualizaciones:** versión instalada, estado, «Buscar actualizaciones» y el historial
  de versiones (se ve sin conexión).
- **Ajustes → Acerca de:** descripción, versión, créditos (RubenGB y JorgeLion) y licencias de las
  bibliotecas de código abierto. El servidor está en Ajustes → Conexión.
- **Historial de escucha propio** (desde 1.8.5): base del Kalena Recap. Se guarda en cada
  dispositivo, también sin conexión, y se comparte por la cuenta de Jellyfin.
- **Sin conexión:** descargas, caché automática y letras guardadas.

## Cómo trabaja Rubén

Estas reglas importan si se proponen ideas:

- **No tocar nada que no se haya pedido.** Cada cambio es concreto, y lo demás se queda igual.
- **Los modos Móvil, Tablet y Coche son independientes:** un cambio en uno no afecta a los otros.
- **Animaciones** suaves, sin temblores ni parpadeos, y respetando «Reducir movimiento».
- **El logo y el nombre «Kalena»** usan siempre las imágenes oficiales; nunca se redibujan.
- **Versiones:**
  - Cada cambio sube la versión: pequeño +0.0.1, moderado al siguiente 5 o 0, grande al siguiente
    «.0».
  - Cada versión se publica con sus «Novedades» y, si los hay, sus «Arreglos».
- **Seguridad:**
  - Nada de contraseñas, tokens ni claves en el código, los registros o GitHub.
  - Conexiones por HTTPS y almacenamiento cifrado.
  - Las claves de firma están solo en los secretos de GitHub.
  - El token de AudD se guarda cifrado en el móvil.
- **Antes de publicar,** cada versión se prueba en un emulador con un Jellyfin real.

## Ideas y temas pendientes

- **Kalena Recap** (el resumen anual, como el Wrapped), decidido por Rubén:
  - Nombre: «Kalena Recap».
  - Datos: el historial de escucha propio de Kalena (desde 1.8.5), no el plugin Playback
    Reporting. Solo cuenta lo escuchado ese año.
  - El de 2026 se presentará como «tus últimos meses» (hay datos desde el 6 de octubre); el año
    completo, desde 2027.
  - Historias a pantalla completa, coloridas y distintas cada año; el diseño de 2026 lo aprobó
    Rubén y está hecho (2.3.0).
  - Desde 2.4.0: música en cada historia, «Compartir esta historia», «Crear playlist» del año e
    icono en Inicio del 1 de diciembre al 15 de enero. Hasta entonces se prueba desde Ajustes →
    Acerca de → «Kalena Recap (pruebas)»; esa opción se quita cuando el Recap funcione.
- **Kalena Connect entre dispositivos** (desde 2.5.0, en prueba): pasar la música entre el móvil
  y la tablet y controlar uno desde el otro, como Spotify, a través del propio Jellyfin. Cada
  dispositivo se llama «modelo de Nombre» («Tab S10 FE de Rubén»). Rubén la probará y se irá
  ajustando.
- **Identificar canción, prueba de AudD:**
  - Rubén va a probar 30–40 canciones y revisar los aciertos.
  - Hay pendiente un correo a AudD sobre licencia, privacidad y facturación.
  - Más adelante, el token podría pasar a un pequeño servidor intermedio (Cloudflare Worker) para
    no tenerlo en el móvil.
- **Límite de identificaciones:** se ofreció un límite mensual dentro de la app para no gastar de
  más en AudD; aún no está decidido.

## Para quien converse con esto

- Las ideas y opiniones son bienvenidas: diseño, funciones, nombres, prioridades…
- Si algo requiere cambiar la app, Rubén se lo llevará a su sesión de Claude Code, que es donde se
  programa y se publica.
- No hace falta el código ni acceso al repositorio para hablar de Kalena.
