# Kalena en el reloj (Galaxy Watch) — instalar y probar

Fase 1: desde el reloj se elige la música y se controla; **suena en el móvil**. El reloj habla con
la Kalena del móvil por Bluetooth (el canal propio de Wear OS), sin necesitar internet.

## Antes de empezar

- **Móvil:** Kalena **2.19.0 o posterior** para la 1.1.0 del reloj (2.18.0 para la 1.0.0), con la sesión iniciada. La del reloj y la del móvil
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
adb install -r Kalena-Reloj-1.1.0.apk
```

Debe responder `Success`. Kalena aparece en la lista de apps del reloj con su logo.

Al terminar, apaga **«Depuración inalámbrica»** en el reloj (gasta batería).

## 4. Qué probar

- **Inicio:** salen tus playlists, con su portada, en el mismo orden que en el móvil (mientras
  cargan, siluetas grises). Toca una: se abre su **ficha**.
- **Ficha de playlist:** portada, nombre, canciones y duración, **Reproducir**, **Aleatorio** y
  todas sus canciones (se cargan poco a poco al bajar; el bisel desplaza la lista). Toca una
  canción: la playlist suena desde ella.
- **La que suena** sale en verde con unas barras al lado.
- **Sonando:** anterior, pausa y siguiente, con el **anillo de progreso** alrededor de pausa; el
  corazón (favorito); el botón de las rayas abre **Cola y opciones**. Los títulos largos se
  desplazan solos. **Gira el bisel**: sube o baja el volumen del móvil (sale una barrita que se
  esconde sola). Sin nada sonando sale el aviso «Nada sonando».
- **Pantalla limpia:** desde Sonando, **desliza hacia abajo**: carátula grande, play, título y
  artista; **doble toque** para saltar de canción. Desliza hacia arriba para volver.
- **Cola y opciones:** aleatorio, repetir (al activarlos se ponen en verde con un punto debajo) y
  el **temporizador de apagado** (15–90 minutos o al acabar la canción). Es el mismo temporizador
  que el del móvil (menú «…» del reproductor).
- **Buscar:** se abre el micrófono; di una canción, un artista, un álbum o una playlist. Con
  **«Teclado»** se puede escribir. Una playlist de los resultados abre su ficha; lo demás suena.
- **En reposo:** con Kalena abierta en el reloj, baja la muñeca: sale la hora, lo que suena y el
  logo, sobre negro.
- **Sin el móvil cerca:** aleja el móvil (o apaga su Bluetooth): el reloj dice que no lo encuentra,
  en vez de quedarse cargando.

## Pendiente de comprobar en el reloj de verdad

- **Doble toque para saltar en reposo:** en la pantalla limpia ya funciona. Con el reloj en
  reposo (pantalla atenuada) un toque la despierta; hay que ver si el sistema deja usar el doble
  toque ahí. Todavía no está.
- **Actualizaciones sin el ordenador:** en esta versión el reloj aún no se actualiza solo. Cada
  versión nueva se instala igual que arriba (`adb install -r Kalena-Reloj-X.Y.Z.apk`). Es lo
  siguiente que se probará, porque Wear OS puede no permitirlo fuera de Play Store.
