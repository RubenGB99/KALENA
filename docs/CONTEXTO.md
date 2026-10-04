# Kalena — contexto para retomar el trabajo

Lee también `docs/TECNICO.md` (arquitectura, historial y decisiones) y `README.md`.

> Este archivo se actualiza en el mismo commit que cada cambio (estado, pendientes, reglas nuevas),
> igual que el historial de `docs/TECNICO.md`. La versión exacta está siempre en
> `app/build.gradle.kts` (`versionName`).

## Estado actual
- Última versión al escribir esto: 1.0.6. La numeración se reinició en 1.0.0 tras la 2.2.3.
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
- Cada push a `main` compila, pasa los tests, firma la APK y la publica en `kalena-releases` como
  «Kalena X.Y.Z» (etiqueta `vX.Y.Z`), borrando la versión anterior. `[skip ci]` en el commit evita
  compilar.
- La prueba en emulador con Jellyfin real (workflow «End-to-end») se lanza solo cuando hace falta;
  capturas en la rama `e2e-logs`, registros de compilación en `ci-logs`.
- Firma: clave privada solo en los secretos de GitHub (`SONORA_KEYSTORE_BASE64`,
  `SONORA_KEYSTORE_PASSWORD`, `SONORA_KEY_ALIAS` = `kalena`, `SONORA_KEY_PASSWORD`,
  `SONORA_OLD_KEYSTORE_BASE64`) con rotación de firma (`keystore/kalena-signing.lineage`). Nunca
  debe haber claves en el repositorio.
- `RELEASES_TOKEN` (permiso solo sobre `kalena-releases`) caduca el 29/09/2027: renovarlo entonces.
- El actualizador compara el número interno de compilación (`<!-- kalena-build: N -->` en la
  publicación); las novedades salen de la entrada del historial de `docs/TECNICO.md`.

## Reglas de Rubén
- Subir la versión con cada cambio: pequeño +0.0.1; moderado, la última cifra al siguiente 5 o 0
  (1.0.1 → 1.0.5, 1.0.5 → 1.1.0); grande, siguiente «.0» de la cifra del medio (1.0.x → 1.1.0).
  Cada cifra va de 0 a 9.
- APK con nombre `Kalena-<versión>.apk`, entregada al terminar cada cambio.
- No tocar nada que no se pida; mantener la estética One UI.
- Seguridad: nada de contraseñas en texto plano ni credenciales o tokens en código o registros;
  HTTPS y almacenamiento seguro.
- Comunicación en español.

## Pendiente o conocido
- Confirmar en el móvil la 1.0.5: barra que se contrae (Móvil), estilos de la barra de progreso y
  píldoras intercambiadas (Tablet).
- Confirmar la 1.0.6: llega la notificación de versión nueva (se verá con la siguiente versión
  que se publique, en las 6 h siguientes como mucho y con la app cerrada).
- Resuelto: la actualización 1.0.0 → 1.0.1 desde la propia app funcionó bien.
- Decisión de Rubén: el modo Tablet solo tiene que funcionar en tablets (cada modo es para su
  dispositivo); no hay que adaptarlo a móviles.
- Los commits antiguos (p. ej. `7db5f36`, que añadió la clave de depuración antigua) siguen
  accesibles en GitHub por su SHA, pero solo para quien tenga acceso al repositorio privado.
  Decisión de Rubén: no pedir a GitHub Support que los borre (el repositorio nunca fue visto por
  nadie y la clave antigua ya no sirve para actualizar Kalena).
