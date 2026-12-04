# BlakeView

Galería de fotos y vídeos para Android, **100 % local y privada**, optimizada para el Motorola Moto G53 5G
(Android 13/14). Kotlin + Jetpack Compose + Material 3.

**Descarga:** la APK está en [Releases](https://github.com/fabricioqm/BlakeView/releases/latest). Se instala directamente
(«Instalar apps desconocidas»). Está firmada con una clave de depuración local, así que las actualizaciones solo se
instalan encima si se compilan con esa misma clave.

> Antes se llamaba **Fototeca** (`dev.fototeca`). BlakeView usa otro identificador (`dev.blakeview`), así que Android la
> instala como una app nueva: se pueden desinstalar la antigua y volver a elegir BlakeView como visor predeterminado.
> Las fotos y vídeos no se tocan; solo se pierden los álbumes virtuales y los ajustes de la app antigua.

## Visor predeterminado (sustituye a Google Photos)

BlakeView aparece en «Abrir con» de Android para cualquier foto o vídeo, así que puede ser la app predeterminada aunque
Google Photos esté desactivada. Funciona desde exploradores de archivos, WhatsApp, Descargas, la vista previa de la cámara
(`REVIEW`) y las peticiones de «abrir la galería» (`APP_GALLERY`).

- Si el archivo está en la biblioteca, se abre en el visor completo, dentro de su carpeta (deslizar, borrar, favorito…).
- Si no lo está (archivo de otra app, sin permiso, acceso parcial…), se muestra por sí solo con zoom o reproductor, y con
  las opciones Compartir y «Abrir con».
- En «Abrir con» desde BlakeView, BlakeView no aparece como opción, para no volver a abrir el mismo archivo.

## Diseño «Cuarto oscuro»

Oscuro por defecto: grafito con acento ámbar y tipografía Manrope empaquetada en el APK (licencia en
[`licenses/Manrope-OFL.txt`](licenses/Manrope-OFL.txt)). Las cabeceras de fecha tienen un estilo editorial y las
miniaturas esquinas redondeadas. La navegación es una cápsula flotante y el visor lleva una tira de miniaturas.
Secciones: **Galería · Carpetas · Álbumes · Herramientas**. La búsqueda se abre desde la lupa de la cabecera.

## Privacidad (garantizada por la arquitectura)

- **Sin permiso de Internet ni de red**. Se eliminan explícitamente del manifiesto (`tools:node="remove"`), así que Android
  bloquea cualquier conexión.
- La tarea `verify<Variant>Offline` **hace fallar la compilación** si el manifiesto final pide permisos de red o publicidad,
  si entra alguna librería de red, analíticas, informes de errores o anuncios, o si reaparece un componente que hable
  con otra app por su cuenta.
- Se elimina `EmojiCompatInitializer`, que al arrancar pediría una fuente de emojis a Google Play Services. Los emojis se
  dibujan con la fuente del propio teléfono.
- Sin cuentas, anuncios ni telemetría. Las copias de seguridad en la nube de los datos de la app están desactivadas
  (`allowBackup=false` + `data_extraction_rules.xml`).
- Ajustes → Privacidad comprueba **en tiempo de ejecución** que el paquete instalado no solicita `INTERNET`.
- FFmpeg (libavformat) incluye código de red genérico, pero no puede usarse: la app no tiene permiso `INTERNET`, por lo
  que Android rechaza crear sockets. Además, FFmpeg solo recibe los bytes que le pasa el lector local de la app.

## Arquitectura

```
app ── navegación adaptable (barra inferior / raíl), tema, limpieza de papelera
feature/  onboarding · timeline · albums · viewer · search · trash · tools · settings
core/ui            cuadrícula (selección por arrastre, pellizco, barra rápida), miniaturas, acciones y diálogos compartidos
core/designsystem  tema Material 3 (claro/oscuro, colores dinámicos, negro puro), componentes
core/data          MediaStore → Room (indexador incremental), repositorios, operaciones de archivos, duplicados, EXIF
core/database      Room: índice de medios, álbumes virtuales, papelera, huellas de duplicados
core/model         modelo de dominio y reglas puras (agrupación por fechas, papelera, nombres…), sin Android
build-logic        plugins de convención de Gradle
```

- **Índice local**: `MediaIndexer` compara pares `(id, GENERATION_MODIFIED)` de MediaStore con Room y solo descarga lo
  nuevo o modificado. Se sincroniza al abrir la app y con cada cambio de MediaStore mientras está visible; nunca en
  segundo plano.
- **Miniaturas**: `ContentResolver.loadThumbnail` reutiliza la caché del sistema. La app no guarda miniaturas propias
  (sin caché de disco) y la caché en memoria está limitada al 20 %.
- **Visor**: Telephoto (zoom con decodificación por fragmentos) y Media3 ExoPlayer (un único reproductor, que solo lee
  archivos locales `content://` / `file://`, sin el código HTTP de ExoPlayer en el binario). La barra de progreso se
  actualiza en cada fotograma, y la velocidad va de 0,25× a 2,5×.
- **Vídeos «corruptos» que VLC sí reproduce**: el reproductor incluye los decodificadores FFmpeg de
  [NextLib](https://github.com/anilbeesetti/nextlib) y prueba, por orden: (1) los decodificadores del teléfono;
  (2) FFmpeg para los códecs que el teléfono no tiene (AC-3, E-AC-3, DTS, TrueHD, MPEG-2, VC-1…), o cuando un decodificador
  del teléfono acepta el vídeo y luego falla; (3) el demultiplexor de FFmpeg si ExoPlayer no reconoce el contenedor
  (WMV/ASF, algunos AVI, M2TS…); y (4) si el sonido sigue sin poder decodificarse, el vídeo se reproduce sin sonido
  y se muestra un aviso. Si nada de esto funciona, aparece el motivo y un botón «Abrir con otra app». Las fotos que no
  se pueden decodificar también muestran ese botón.
- **Papelera**: la papelera nativa de Android (`MediaStore.createTrashRequest`). Los archivos no se copian: se ocultan
  en su sitio. Android los purga a los **30 días como máximo**. La app puede purgarlos antes (1–30 días o desactivado).
- **Mover / renombrar**: se actualiza `RELATIVE_PATH` / `DISPLAY_NAME`, sin copiar. **Copiar** escribe una sola copia
  "pendiente" y la borra si falla.
- **Álbumes**: virtuales (en Room). No mueven ni duplican archivos. **Carpetas**: reales.
- **Duplicados**: tamaño → huella rápida (primeros y últimos 64 KiB) → SHA‑256 completo. Las huellas se guardan.

## Compilar y probar

Requiere el JDK de Android Studio (`JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"`).

```bash
./gradlew :app:assembleRelease          # APK optimizada (R8) en app/build/outputs/apk/release
./gradlew :core:model:test :core:database:testDebugUnitTest :core:data:testDebugUnitTest
./gradlew :app:lintRelease
```

Pruebas: 40 automáticas. Cubren toques y pulsaciones largas reales sobre la cuadrícula, reglas de dominio, todas las
consultas SQL sobre Room, sincronización incremental con MediaStore simulado, papelera y peticiones al sistema. Incluyen
una prueba de regresión que comprueba que las acciones sobre la selección (borrar, compartir, seleccionar todo…) reciben
los elementos aunque ninguna pantalla observe la lista.

```bash
./gradlew :feature:timeline:testDebugUnitTest
```

## Limitaciones conocidas

- Android purga su papelera a los 30 días como máximo. Ninguna app puede ampliar ese plazo.
- Sin «Gestión de multimedia», Android pide confirmación en cada borrado, movimiento, renombrado o favorito. Además,
  la limpieza anticipada de la papelera se ofrece en la propia papelera en lugar de hacerse sola.
- Android solo permite fotos en `DCIM/` y `Pictures/`, y vídeos en `DCIM/`, `Pictures/` y `Movies/`.
- Mover entre memoria interna y tarjeta SD equivale a copiar y después borrar el original (con confirmación).
- La búsqueda es por nombre, carpeta y ruta. No hay búsqueda por ciudad: requeriría una base de lugares integrada.
- Los Baseline Profiles no están generados porque requieren un dispositivo. Compose ya incluye los suyos.
- Los decodificadores FFmpeg son código nativo solo para ARM (`arm64-v8a`, `armeabi-v7a`). Hacen que la APK pase de unos
  5 MB a unos 30 MB.

## Licencia

BlakeView es software libre bajo la licencia **GPL-3.0** (ver [`LICENSE`](LICENSE)), la misma que NextLib (FFmpeg), que
va incluida en la APK. Quien redistribuya la app o una versión modificada debe publicar también su código fuente.
La fuente Manrope tiene licencia SIL OFL 1.1 ([`licenses/Manrope-OFL.txt`](licenses/Manrope-OFL.txt)).
