# Kalena en el reloj (Galaxy Watch) — instalar y probar

Fase 1: desde el reloj se elige la música y se controla; **suena en el móvil**. El reloj habla con
la Kalena del móvil por Bluetooth (el canal propio de Wear OS), sin necesitar internet.

## Antes de empezar

- **Móvil:** Kalena **2.28.0 o posterior** para la 1.5.0 del reloj (2.26.0 para la 1.4.0, 2.25.0 para la 1.3.0, 2.21.0 para la 1.2.0 y la 1.2.1 2.19.0 para la 1.1.0, 2.18.0 para la 1.0.0), con la sesión iniciada. La del reloj y la del móvil
  tienen que venir de la misma publicación de Kalena (misma firma): si no, no se hablan.
- **Reloj:** Galaxy Watch 4 o posterior (Wear OS 3 o más), vinculado al móvil.
- **Ordenador** (Windows, Mac o Linux) con las herramientas de Android, solo para la instalación:
  descarga **«SDK Platform-Tools»** de Google (`developer.android.com/tools/releases/platform-tools`),
  descomprímelo y abre una terminal en esa carpeta. Ahí está `adb`.
- **El archivo:** en la página de la última versión de Kalena (repositorio *kalena-releases*),
  descarga **`Kalena-Reloj-X.Y.Z.apk`** (el del reloj; el del móvil es `Kalena-X.Y.Z.apk`).

El reloj y el ordenador tienen que estar **en la misma wifi**.

## Sin ordenador: con GeminiMan desde el móvil

Es como lo instaló Jorge la primera vez. Hace falta el modo desarrollador y la depuración
inalámbrica del reloj (punto 1 de abajo).

1. En el móvil, instala **GeminiMan WearOS Manager** (Play Store).
2. Descarga en el móvil `Kalena-Reloj-X.Y.Z.apk`.
3. En GeminiMan, conecta el reloj (te pedirá la dirección y, con «Depuración inalámbrica», el
   código de vinculación que sale en el reloj) y usa **instalar APK** con ese archivo.

Si algo falla, el camino con ordenador de abajo funciona siempre.

## 1. Activar el modo desarrollador en el reloj (una sola vez)

1. Reloj → **Ajustes → Información del reloj → Información de software**.
2. Toca **«Versión de software»** 5 veces seguidas, hasta que diga que el modo desarrollador está activado.
3. Vuelve a **Ajustes**: aparece **«Opciones de desarrollador»** al final.
4. Entra y activa **«Depuración ADB»**.
5. Activa **«Depuración inalámbrica»** (en el Watch 4 con Wear OS 3 se llama **«Depurar por wifi»**).

## 2. Vincular el ordenador con el reloj (una sola vez)

1. Reloj → Opciones de desarrollador → **Depuración inalámbrica → «Vincular nuevo dispositivo»**.
   Sale un **código de 6 cifras** y una dirección como `192.168.1.50:41235`.
2. En el ordenador:
   ```
   adb pair 192.168.1.50:41235
   ```
   (la dirección que salga en el reloj) y escribe el código cuando lo pida.
3. Vuelve a la pantalla **Depuración inalámbrica** del reloj: arriba sale **otra** dirección con
   otro puerto, por ejemplo `192.168.1.50:37099`. En el ordenador:
   ```
   adb connect 192.168.1.50:37099
   ```

En el Watch 4 con Wear OS 3 («Depurar por wifi») no hay código: basta con
`adb connect <dirección>:5555` y aceptar en el reloj.

## 3. Instalar Kalena

```
adb install -r Kalena-Reloj-1.5.0.apk
```

Debe responder `Success`. Kalena aparece en la lista de apps del reloj con su logo.

Al terminar, apaga **«Depuración inalámbrica»** en el reloj (gasta batería).

## 4. Qué probar

La primera vez que se abre, Kalena pide permiso para **notificaciones**: es para poner su icono
en la esfera mientras suena música. Si se dice que no, todo lo demás funciona igual.

- **Una sola pantalla (1.2.0):** al abrir Kalena sale arriba la **carátula** ocupando todo el
  reloj, con la **hora** arriba (en un tono claro del color de la portada, que nunca se camufla) y
  el título (dos líneas como mucho) y el artista abajo. Desde la 1.3.0 ya no asoma el botón de play.
  Desliza hacia arriba, o gira el bisel (o el bisel táctil): **controles** (anterior, play con el
  anillo de progreso, siguiente; debajo volumen, cola y favorito) y después **Buscar** y las
  **playlists**, con su portada, la que suena en verde con barras (en la segunda línea). Al soltar,
  se coloca sola en la carátula o en los controles centrados (1.3.0); de las playlists hacia abajo,
  libre, con la barrita de posición a la derecha.
- **Al momento (1.3.0):** cambia de canción, pausa o reanuda en el móvil con el reloj delante: el
  reloj lo enseña en menos de un segundo.
- **Adelantar y atrasar (1.3.0):** arrastra el dedo en círculo sobre el anillo verde del botón de
  pausa; al soltar salta ahí. Prueba también a desplazar la pantalla a la vez: no se mezclan.
- **Volver arriba:** al abrir Kalena (su icono o el de la esfera) o al poner música desde una
  ficha o un resultado, se cierra lo abierto y vuelve a la carátula.
- **Sin nada sonando (1.3.0):** la última canción en pausa; play la retoma con su cola. Pruébalo
  con Kalena cerrada del todo en el móvil y con el servidor apagado (tiene que avisar). «Nada
  sonando» solo sale si no hay nada guardado.
- **Volumen:** botón del altavoz en los controles. Se abre un control con **−** y **+** grandes y
  un arco en el borde con el nivel, sin número (1.3.0); el icono cambia con el nivel, al 0 % y al
  máximo se apagan − y +, y con un altavoz Bluetooth pone su nombre. Se cierra solo a los pocos segundos o
  con el gesto de atrás. El bisel ya no cambia el volumen: desplaza la pantalla.
- **Icono en la esfera:** pon música (desde el reloj o desde el móvil): abajo en la esfera sale el
  icono de Kalena. Al tocarlo se abre Kalena en la carátula. Al parar la música, desaparece. Si
  además se abre el mando de música del reloj, en el Galaxy Watch se puede quitar en **Ajustes →
  Aplicaciones → Controles multimedia** (desactivar que se abran solos; el nombre exacto cambia
  un poco según la versión).
- **Icono de la app:** círculo verde de Kalena con el logo en blanco (en la lista de apps, en
  recientes y en ajustes).
- **Ficha de playlist:** portada, nombre, canciones y duración, **Reproducir**, **Aleatorio** y
  todas sus canciones (se cargan poco a poco al bajar). Toca una canción: la playlist suena desde
  ella y Kalena vuelve a la carátula.
- **Cola y opciones:** aleatorio, repetir (al activarlos se ponen en verde con un punto debajo) y
  el **temporizador de apagado** (15–90 minutos o al acabar la canción). Es el mismo temporizador
  que el del móvil (menú «…» del reproductor).
- **Buscar (1.3.0):** se abre el teclado del reloj (con escritura a mano y la tecla de dictado).
  Antes de escribir salen las últimas búsquedas; «Borrar recientes» las quita. Una playlist de los
  resultados abre su ficha; un artista, su pantalla (1.4.0: foto, Reproducir, Aleatorio y todas
  sus canciones por álbum, del más nuevo); lo demás suena.
- **En reposo:** con Kalena abierta en el reloj, baja la muñeca: sale la hora, lo que suena y el
  logo, sobre negro.
- **Sin el móvil cerca:** aleja el móvil (o apaga su Bluetooth): el reloj dice que no lo encuentra,
  en vez de quedarse cargando.

## Pendiente de comprobar en el reloj de verdad

- **Rendimiento:** que la pantalla continua (carátula grande, controles y la lista) se desplace
  sin tirones y que la batería no se resienta.
- **Icono de la esfera:** si sale un solo acceso o dos (el de Kalena y el mando del reloj).
- **Color de la hora:** con portadas muy claras (más oscura desde la 1.3.0), muy oscuras y muy recargadas.
- **Carátulas animadas (1.3.0, 1.4.0):** que salgan quietas y con un fotograma que no sea negro,
  también *Superestrella* (Aitana) en la última canción, playlists, Buscar y la cola.
  Desde la 2.31.1 del móvil, si el álbum tiene «Miniatura» en Jellyfin, el reloj muestra esa.
- **Títulos largos (1.4.0):** que ninguno se parta a mitad de palabra (*Superestrella*).
- **Listas (1.4.0):** que nada se corte por el borde redondo al subir y bajar.
- **Pantalla de artista (1.4.0):** con un artista con muchas canciones.
- **«Reducir movimiento» y lector de pantalla** activados (1.3.0).
- **Lo que quedó de la 1.1.0:** favorito, aleatorio, repetir y temporizador sincronizados con el móvil.
- **Actualizaciones sin el ordenador:** el reloj aún no se actualiza solo. Cada versión nueva se
  instala igual que arriba (`adb install -r Kalena-Reloj-X.Y.Z.apk`).
