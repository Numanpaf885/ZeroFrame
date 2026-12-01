# ZeroFrame

**English:** [README.md](README.md)

ZeroFrame es una galería de fotos privada y de código abierto para Android. Te ayuda a encontrar y
borrar fotos y vídeos, incluidas las copias que otras aplicaciones y Android guardan sin que te des
cuenta. Tiene un borrado profundo que intenta sobrescribir los archivos antes de eliminarlos, un
buscador de copias sobrantes, una bóveda cifrada y un borrado del espacio libre. La aplicación no
tiene acceso a la red: no puede enviar tus archivos ni tus datos a ningún sitio.

## Características

- **Galería.** Consulta tus fotos y vídeos en el propio dispositivo.
- **Borrado profundo.** Sobrescribe una vez cada archivo seleccionado con datos aleatorios, lo
  fuerza a escribirse en disco, lo trunca y le cambia el nombre, lo borra y elimina las copias en
  miniatura que Android guarda de él. El informe muestra qué pasos han funcionado. No se borra nada
  si no lo seleccionas y lo confirmas.
- **Copias similares.** Busca fotos parecidas para que puedas elegir qué copias similares quieres
  borrar también en profundidad.
- **Buscador.** Busca fotos y vídeos sobrantes en los lugares que una aplicación de recuperación sin
  root puede leer. Clasifica lo que encuentra en estas categorías:
  - **Papelera:** elementos de la papelera del sistema, archivos enviados a la papelera y carpetas
    de papelera de reciclaje.
  - **Miniaturas y cachés:** copias pequeñas que guardan Android o las aplicaciones.
  - **Ocultos:** multimedia en carpetas ocultas o en carpetas marcadas con `.nomedia`.
  - **Multimedia de apps:** multimedia guardado por otras aplicaciones.
  - **Disfrazados:** fotos y vídeos con una extensión incorrecta o sin extensión.
  - **Incrustados:** imágenes JPEG que están dentro de otros archivos.
  - **Huérfanos:** miniaturas e imágenes en caché que no coinciden con ninguna foto de tu galería.
- **Bóveda.** Guarda fotos y vídeos cifrados en el dispositivo, bloqueados con biometría o con el
  bloqueo de pantalla. También puedes hacer fotos con la cámara de la aplicación, directamente a la
  bóveda. Cada archivo tiene su propia clave, protegida con una clave maestra del Android Keystore.
  Al borrar un elemento de la bóveda, se destruye su clave. Esto no elimina las copias que existían
  antes de que el archivo entrara en la bóveda.
- **Borrado del espacio libre.** Sobrescribe el espacio libre del dispositivo con datos aleatorios.
  Se ejecuta como servicio en primer plano con una notificación de progreso. Consulta la sección
  [Límites](#límites).
- **Ajustes.** Estado del acceso al almacenamiento, incluido si se permite «Acceso a todos los
  archivos», tema, idioma, licencias de código abierto y versión de la aplicación.

## Capturas de pantalla

<!-- screenshot: gallery -->
<!-- screenshot: deep-delete -->
<!-- screenshot: scanner -->
<!-- screenshot: vault -->
<!-- screenshot: wipe -->

Las capturas de pantalla se añadirán en una actualización futura.

## Instalación

1. Descarga el APK desde la [página de versiones](https://github.com/Numanpaf885/ZeroFrame/releases).
2. Descarga el archivo `.sha256` adjunto a la misma versión, en la misma carpeta que el APK.
3. Comprueba la suma SHA-256 del APK. En Linux o macOS, ejecuta:

   ```sh
   sha256sum -c ZeroFrame-v0.1.0.apk.sha256
   ```

   Cada versión incluye `ZeroFrame-<versión>.apk` y `ZeroFrame-<versión>.apk.sha256`; usa la versión
   que descargaste (`v0.1.0` es un ejemplo). En macOS usa `shasum -a 256 -c` en lugar de
   `sha256sum -c`. El comando debe
   mostrar `OK`. Si no lo muestra, no instales el APK.
4. Abre el APK en el teléfono. Android te pedirá permiso para instalar aplicaciones de orígenes
   desconocidos, para la aplicación con la que abriste el archivo (por ejemplo, el navegador o el
   gestor de archivos). Concédelo solo si confías en el origen.

ZeroFrame es compatible con Android 7.0 (API 24) hasta Android 17. No necesita Google Play Services.

## Permisos

ZeroFrame solo pide los permisos que necesita. La mayoría dependen de la versión de Android. La
aplicación funciona con menos permisos, pero algunas funciones quedan limitadas.

| Permiso | Versiones de Android | Para qué se usa |
| --- | --- | --- |
| `READ_EXTERNAL_STORAGE` | Android 7–12 (API 24–32) | Mostrar fotos y vídeos, y ejecutar el buscador. |
| `WRITE_EXTERNAL_STORAGE` | Android 7–10 (API 24–29) | El borrado profundo y la recuperación escriben archivos directamente. |
| `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO` | Android 13 y posteriores | Mostrar fotos y vídeos, y ejecutar el buscador. |
| `READ_MEDIA_VISUAL_USER_SELECTED` | Android 14 y posteriores | Funciona con el acceso «solo fotos seleccionadas». Un aviso ofrece seleccionar más o permitir todo. |
| `MANAGE_EXTERNAL_STORAGE` («Acceso a todos los archivos») | Android 11 y posteriores, opcional | Borrado profundo completo (sobrescribir y renombrar por ruta, eliminar copias de `.thumbnails`) y buscador completo. Sin él, Android pide permiso por lotes y solo se ejecuta el escaneo rápido. |
| `POST_NOTIFICATIONS` | Android 13 y posteriores | Muestra la notificación de progreso del borrado del espacio libre. |
| `CAMERA` | Todas las versiones compatibles | La cámara de la bóveda. Las fotos se guardan directamente en la bóveda, cifradas en memoria. |
| `USE_BIOMETRIC` (y `USE_FINGERPRINT`, que añade la biblioteca `androidx.biometric` para dispositivos antiguos) | Todas las versiones compatibles | Bloquear y desbloquear la bóveda. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | Todas las versiones compatibles | El borrado del espacio libre se ejecuta como servicio en primer plano. |
| `WAKE_LOCK` | Todas las versiones compatibles | Mantiene la CPU activa durante el borrado. |

ZeroFrame elimina el permiso `INTERNET` de su compilación, así que la aplicación no tiene acceso a la
red en absoluto. No incluye analíticas, anuncios, informes de fallos, ni Firebase ni Google Play
Services. La compilación también elimina los permisos de red relacionados (`ACCESS_NETWORK_STATE`,
`ACCESS_WIFI_STATE`, `CHANGE_NETWORK_STATE`).

## Límites

ZeroFrame no garantiza que los datos hayan desaparecido. Lee estos límites antes de confiar en él.

- **Memoria flash.** Los teléfonos guardan los datos en memoria flash. Sobrescribir un archivo no
  garantiza que se sobrescriban las celdas físicas antiguas, porque el controlador del
  almacenamiento puede mover los datos (nivelación de desgaste) y reserva zonas de repuesto
  (sobreaprovisionamiento).
- **Cifrado y TRIM.** Android cifra el almacenamiento del usuario, y TRIM borra los bloques liberados
  con el tiempo. Estos mecanismos protegen los datos borrados a nivel de almacenamiento, pero
  funcionan según su propio calendario, no en el momento en que borras un archivo.
- **Copias.** Las fotos borradas sobreviven sobre todo como copias: en carpetas de papelera, cachés
  de miniaturas, carpetas ocultas o de aplicaciones, aplicaciones de mensajería y copias de
  seguridad en la nube. ZeroFrame solo puede actuar sobre las copias de tu teléfono a las que
  llega.
- **Carpetas de otras aplicaciones.** En Android 11 y posteriores la aplicación no puede leer las
  carpetas privadas de otras aplicaciones (`Android/data` y `Android/obb`).
- **Nube y otros dispositivos.** ZeroFrame no puede acceder a copias en servidores, en copias de
  seguridad en la nube ni en teléfonos de otras personas.
- **Sin root.** ZeroFrame no tiene funciones de root.
- **Resultados del buscador.** El buscador mira donde pueden mirar las aplicaciones de recuperación
  sin root. «El buscador no encuentra nada» significa, aproximadamente, que una aplicación de
  recuperación sin root tampoco encontraría nada. No demuestra que no exista ninguna copia.
- **Borrado del espacio libre.** Sobrescribe el espacio libre con datos aleatorios. Se aplican los
  mismos límites de la memoria flash.
- **Bóveda.** La bóveda está protegida por el bloqueo de pantalla. Cualquiera que pueda desbloquear
  tu teléfono puede abrir la bóveda.

## Compilación

Necesitas JDK 17 o posterior y el SDK de Android.

```sh
./gradlew assembleDebug
```

El APK de depuración se genera en `app/build/outputs/apk/debug/`.

Para ejecutar las pruebas unitarias y el análisis de lint:

```sh
./gradlew testDebugUnitTest lintDebug
```

Las pruebas instrumentadas se ejecutan en emuladores de Android en GitHub Actions. El flujo de
trabajo está en [`.github/workflows/ci.yml`](.github/workflows/ci.yml) y las ejecuta en las API 24,
26, 29, 30, 33, 34 y 37.

Durante el desarrollo, nunca ejecutes el borrado profundo, las acciones del buscador ni el borrado
del espacio libre contra los archivos de un teléfono real. Prueba estas funciones solo en emuladores,
con archivos que creen las propias pruebas.

### Versiones de publicación (mantenedores)

Las versiones se publican solas: cuando la CI pasa en `main` y el `versionName` de
`app/build.gradle.kts` aún no tiene versión publicada, el flujo de publicación compila un APK con R8
(minificado), lo firma con un almacén de claves guardado en los secretos del repositorio, crea la
etiqueta `v<versionName>` y adjunta el APK y su suma SHA-256 a una versión de GitHub. Para publicar
una versión nueva, sube `versionCode` y `versionName`. Subir una etiqueta que empieza por `v` también
publica.

También se puede iniciar desde la pestaña Actions (Release → Run workflow): escribe una etiqueta
como `v0.1.0` para crearla en el commit elegido y publicar, o déjala vacía para una prueba que solo
comprueba que los secretos de firma funcionan.

El flujo necesita estos secretos del repositorio: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`
y `KEY_PASSWORD`. Para crear el almacén de claves y los secretos:

```sh
mkdir -p ~/zeroframe-keys && cd ~/zeroframe-keys   # fuera del repositorio
keytool -genkeypair -v -keystore zeroframe-release.jks -alias zeroframe \
  -keyalg RSA -keysize 4096 -validity 10000

openssl base64 -A -in zeroframe-release.jks > keystore.b64   # funciona en Linux y macOS
gh secret set KEYSTORE_BASE64 --repo Numanpaf885/ZeroFrame < keystore.b64
gh secret set KEYSTORE_PASSWORD --repo Numanpaf885/ZeroFrame
gh secret set KEY_ALIAS --repo Numanpaf885/ZeroFrame --body zeroframe
gh secret set KEY_PASSWORD --repo Numanpaf885/ZeroFrame
rm keystore.b64
```

Guarda `zeroframe-release.jks` fuera del repositorio y haz al menos una copia de seguridad sin
conexión, junto con sus contraseñas. Si se pierde el almacén de claves, no se podrán instalar
actualizaciones sobre las instalaciones existentes, y los usuarios tendrían que desinstalar la
aplicación antes.

## Privacidad

ZeroFrame no recopila datos. No tiene cuentas, analíticas, anuncios ni acceso a la red. Tus fotos,
vídeos y el contenido de la bóveda se quedan en tu dispositivo.

## Licencia

ZeroFrame es software libre, con licencia
[GNU General Public License v3.0 o posterior](LICENSE) (GPL-3.0-or-later).
