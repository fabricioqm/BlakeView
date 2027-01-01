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

## Editor de vídeo

Botón **Editar** en el visor de cualquier vídeo. Cuatro herramientas independientes, combinables antes de guardar:

- **Cortar**: tira de fotogramas con dos asas para elegir el tramo que se guarda, con cabezal de reproducción. Se puede
  elegir **reproduciendo**: al soltar un asa el vídeo sigue (desde el nuevo inicio, o un momento antes del nuevo fin), y
  **Inicio aquí / Fin aquí** marcan el instante que se está viendo. Precisión **al milisegundo y al fotograma**: los
  tiempos se muestran como `m:ss,mmm`, **− / +** mueven el inicio o el fin un fotograma (33 ms a 30 fps; mantener pulsado
  repite) y tocar un tiempo permite escribirlo exacto (minutos, segundos, milisegundos). La vista previa muestra el primer
  y el último fotograma que se conservan y se repite dentro del tramo.
  **Ampliar para afinar**: al arrastrar un asa aparece encima una regla con la hora exacta, y si se deja el dedo quieto un
  instante la tira se amplía a unos 2 segundos alrededor del asa. Cada fotograma ocupa entonces cerca de 1 mm (a 30 fps).
  Empujar contra un extremo desplaza la tira por el vídeo, y al soltar vuelve a verse entero.
- **Recortar**: quedarse con una parte de la imagen. Esquinas y bordes para redimensionar, el centro para mover y
  cuadrícula de tercios. Proporciones libre, original, 1:1, 4:3, 3:4, 16:9 y 9:16, más **Rotar** (90°) y **Espejo**. El
  vídeo se puede reproducir mientras se elige la zona (tocándolo o con el botón de reproducir) para ver cómo quedará.
- **Tamaño**: **reducir la resolución** para que el vídeo pese menos, por **porcentaje** (barra, botones 75 %, 50 % y 25 %,
  o escrito) o por **píxeles** (se escribe el ancho o el alto). Solo se puede reducir, y la proporción no cambia: al
  escribir un lado, el otro se calcula solo (512 × 512 puede quedar en 500 × 500 o 300 × 300, nunca en 512 × 256). Se
  muestra el peso aproximado antes de guardar, y el tamaño y el peso reales al terminar. Los códecs piden medidas pares,
  así que un número impar baja al par anterior. Con recorte o giro, la
  reducción se aplica a la parte que se conserva. Se puede bajar hasta 16 píxeles en el lado corto, pero con menos de 144
  aparece un **aviso en rojo**: se verá muy borroso y, según el teléfono, puede dar error al guardar o salir más grande.
- **Audio**: **exportar el sonido** del tramo elegido como `.m4a` en `Music/BlakeView`, y **quitar el sonido** del vídeo.

**Ampliar para ver de cerca**: con dos dedos se amplía el vídeo hasta 8 veces en cualquier herramienta. Solo cambia la
vista: el recorte se queda donde está. Ampliado, un dedo mueve la imagen, y el recorte solo cambia desde sus bordes y
esquinas, con más precisión. El botón con el aumento (`3,4×`) vuelve a mostrarlo entero.

**Guardar copia** crea un vídeo nuevo y **Ver copia** lo abre. El original nunca se modifica. Si hay corte, la imagen
se vuelve a codificar para que empiece y acabe en el fotograma exacto (copiar el flujo solo puede empezar en un
fotograma clave, a menudo a un segundo o más). Todo se procesa en el teléfono con Media3 Transformer, usando los
codificadores del propio móvil.

Todo lo que guarda el editor va a una carpeta **BlakeView** de la memoria interna. Android solo admite vídeos en
`DCIM/`, `Movies/` o `Pictures/` y sonido en `Music/` (y similares), así que hay una por tipo:

| Qué | Carpeta | Nombre |
| --- | --- | --- |
| Vídeo editado | `Movies/BlakeView/` (álbum «BlakeView» en la galería) | `VID_20241005_123456_editado.mp4`, `…_editado_2.mp4`… |
| Foto editada | `Pictures/BlakeView/` (otro álbum «BlakeView», solo de fotos) | `IMG_20241005_123456_editado.jpg`, `…_editado_2.jpg`… |
| Audio exportado | `Music/BlakeView/` (apps de música) | `VID_20241005_123456_audio.m4a`, `…_audio_2.m4a`… |

El nombre sale del original y se numera a partir de la segunda copia. Editar otra vez una copia sigue la misma
numeración (no `…_editado_editado`). Los vídeos conservan la fecha del original, así que en la cronología aparecen a su lado.

## Editor de fotos

Botón **Editar** en el visor de cualquier foto (menos los GIF, que perderían la animación). Tres herramientas que se
combinan antes de guardar:

- **Recortar**: igual que en los vídeos, con las mismas proporciones, **Rotar** y **Espejo**.
- **Ajustar**: **brillo**, **contraste**, **saturación** y **calidez**.
- **Dibujar**: **lápiz**, **línea recta** y **resaltador** semitransparente, con siete colores, grosor, **Deshacer** y
  **Borrar todo**. Lo dibujado queda unido a la foto: si después se gira o se recorta, sigue sobre lo que marcaba.

Con dos dedos se amplía la foto en las tres, sin mover el recorte ni dibujar. **Guardar copia** crea una foto nueva a
tamaño completo, y el original no se modifica. Las capturas PNG siguen siendo PNG, y el resto se guarda en JPEG con
calidad 95. La copia conserva la fecha y los datos de la cámara, pero **no el lugar** donde se hizo la foto, porque suele
hacerse para enviarla.

## Diseño

Oscuro por defecto: fondo índigo casi negro, violeta intenso para lo activo y lo que se pulsa, lila para textos e iconos
destacados y ámbar como segundo color de los iconos. Tarjetas, botones y miniaturas son rectángulos redondeados. Hay tema
claro, negro puro para pantallas OLED y, si se quiere, los colores del fondo de pantalla. La tipografía es Manrope,
empaquetada en el APK (licencia en [`licenses/Manrope-OFL.txt`](licenses/Manrope-OFL.txt)).

La **Galería** (y solo ella) puede llevar de fondo una ilustración de estilo anime. Se ve viva al principio de la lista y
se atenúa al bajar, para que destaquen las fotos. Hay seis, todas dentro del APK, y se eligen en
**Herramientas › Ajustes › Fondo de la Galería**:

- **Sin fondo** (de fábrica): solo las fotos.
- **Fijo**: siempre la misma imagen.
- **Aleatorio**: una al azar entre las que se marquen, nunca la misma dos veces seguidas. Cambia al abrir la app o cada
  cierto tiempo: de 1 a 999 segundos, minutos, horas o días (los días cuentan desde medianoche). El reloj solo se mira
  mientras la Galería está a la vista: no se programa nada en segundo plano.

Las ilustraciones están hechas con IA y retocadas para quitarles lo que parecía un logotipo, el icono de otra aplicación,
un emoji o un texto, y para alejarlas de personajes conocidos. En [`art/`](art) están los programas que las preparan:
[`Clean.java`](art/Clean.java) borra esos elementos, [`GalleryArt.java`](art/GalleryArt.java) recolorea a la fotógrafa y
[`Cutout.java`](art/Cutout.java) recorta a los otros cinco personajes. Las imágenes tal como salieron del generador no se
incluyen.

La navegación es una barra flotante con icono y nombre, y el visor lleva una tira de miniaturas. Secciones:
**Galería · Carpetas · Álbumes · Herramientas**. La búsqueda se abre desde la lupa de la cabecera.

## Borrar es definitivo

BlakeView **no tiene papelera**: lo que se elimina se borra del teléfono al momento y no se puede recuperar. Por eso
siempre pregunta antes, y si son varios archivos (o una carpeta entera) hay que marcar además una casilla. Los archivos que
otra app haya enviado a la papelera de Android no aparecen en BlakeView.

Mientras borra varios archivos muestra una barra, cuántos lleva y el tiempo que falta. Si algo lo detiene, dice cuántos se
borraron y cuántos siguen en el teléfono, y permite borrar los que faltan. Los números salen de comprobar los archivos, no de
la respuesta de Android, que a veces dice «cancelado» cuando ya los ha borrado.

## Información del archivo

El panel «Información» muestra el peso exacto, el origen (cámara, WhatsApp, descargas…), el tipo, la carpeta, las fechas, la
resolución, el color, los datos de la cámara y la ubicación; en los vídeos, también el códec, los cuadros por segundo, la
tasa de bits y el sonido. Se abre desde el visor, desde «Más» con un archivo seleccionado y con los archivos que envían otras
apps. Si el archivo no guarda un dato, el panel lo dice.

## Privacidad (garantizada por la arquitectura)

- **Sin permiso de Internet ni de red**. Se eliminan explícitamente del manifiesto (`tools:node="remove"`), así que Android
  bloquea cualquier conexión.
- La tarea `verify<Variant>Offline` **hace fallar la compilación** si el manifiesto final pide cualquier permiso que no esté
  en su lista, si abre a otras apps algún componente no previsto, si entra alguna librería de red, analíticas, informes de
  errores o anuncios, o si reaparece un componente que hable con otra app por su cuenta.
- Se elimina `EmojiCompatInitializer`, que al arrancar pediría una fuente de emojis a Google Play Services. Los emojis se
  dibujan con la fuente del propio teléfono.
- Sin cuentas, anuncios ni telemetría. Las copias de seguridad en la nube de los datos de la app están desactivadas
  (`allowBackup=false` + `data_extraction_rules.xml`).
- Ajustes → Privacidad comprueba **en tiempo de ejecución** que el paquete instalado no solicita `INTERNET`.
- FFmpeg (libavformat) incluye código de red genérico, pero no puede usarse: la app no tiene permiso `INTERNET`, por lo
  que Android rechaza crear sockets. Además, FFmpeg solo recibe los bytes que le pasa el lector local de la app.
- El reproductor y el editor leen los archivos solo con un lector local (`ContentDataSource`). Media3 Transformer usa
  internamente un constructor de ExoPlayer que trae las clases HTTP de Media3, así que esas clases están en la APK.
  Nunca se usan, porque la app siempre pasa el lector local, y aunque se usaran Android las bloquearía por la falta
  del permiso `INTERNET`.
- La app publicada no escribe nada en el registro de Android (`logcat`): los errores de las librerías incluirían la ruta y el
  nombre de los archivos.
- Las coordenadas copiadas al portapapeles se marcan como contenido sensible, y Android 13 o superior las oculta en su vista
  previa.

## Seguridad

- **Vídeos manipulados**: un vídeo puede venir de cualquiera y FFmpeg es código nativo, así que `SafeRenderersFactory` reduce
  lo que un vídeo puede alcanzar. MPEG-1/2 se decodifica con un solo hilo, porque el fallo CVE-2026-145314 del FFmpeg incluido
  (9.0.1) necesita varios. Los subtítulos y las fuentes incrustados no se procesan (la app no los muestra).
  Cuando NextLib publique una versión estable con FFmpeg 9.0.3 o posterior habrá que actualizarlo: esto evita ese fallo, no lo
  corrige.
- **Mover a la tarjeta SD**: Android obliga a copiar y borrar el original. Este solo se borra después de volver a leer la copia
  y comprobar que es idéntica (tamaño y SHA-256). Si falta el permiso de ubicación de las fotos, la copia perdería el GPS:
  el archivo no se mueve y se avisa.
- **«Abrir con»**: solo se aceptan `content://` de otras apps y `file://` del almacenamiento compartido, nunca archivos
  privados de la app.
- **Restos del editor**: la carpeta temporal de exportación se vacía al abrir la app.
- **Compilación**: Gradle se descarga con su SHA-256 fijado y cada librería (`.jar` / `.aar`) debe coincidir con
  `gradle/verification-metadata.xml`. Una librería distinta detiene la compilación.

## Arquitectura

```
app ── navegación adaptable (barra inferior / raíl), tema
feature/  onboarding · timeline · albums · viewer · search · tools · settings
core/ui            cuadrícula (selección por arrastre, pellizco, barra rápida), miniaturas, acciones y diálogos compartidos
core/designsystem  tema Material 3 (claro/oscuro, colores dinámicos, negro puro), componentes
core/data          MediaStore → Room (indexador incremental), repositorios, operaciones de archivos, duplicados, EXIF
core/database      Room: índice de medios, álbumes virtuales, huellas de duplicados
core/model         modelo de dominio y reglas puras (agrupación por fechas, nombres…), sin Android
build-logic        plugins de convención de Gradle
```

- **Índice local**: `MediaIndexer` compara pares `(id, GENERATION_MODIFIED)` de MediaStore con Room y solo descarga lo
  nuevo o modificado. Se sincroniza al abrir la app y con cada cambio de MediaStore mientras está visible; nunca en
  segundo plano.
- **Miniaturas**: `ContentResolver.loadThumbnail` reutiliza la caché del sistema. La app no guarda miniaturas propias
  (sin caché de disco) y la caché en memoria está limitada al 20 %.
- **Visor**: Telephoto (zoom con decodificación por fragmentos) y Media3 ExoPlayer (un único reproductor, que solo lee
  archivos locales `content://` / `file://`). La barra de progreso se actualiza en cada fotograma, y la velocidad va
  de 0,25× a 2,5×.
- **Editor**: `feature/viewer/editor`. La vista previa aplica al reproductor las mismas transformaciones que
  Transformer aplica al exportar (girar, voltear, recortar). Una prueba comprueba que coinciden en todas las
  combinaciones. Se exporta primero a la caché privada de la app y después se copia a MediaStore como entrada
  «pendiente», que se borra si algo falla. La tasa de bits se ajusta a la del original, proporcional al área que se
  conserva. Al reducir el tamaño baja con el área elevada a 0,75 (a la mitad de ancho y alto, en torno a un tercio), para
  que se vea igual de nítido. La reducción se guarda como un solo número, así que los dos lados no pueden cambiar por
  separado, y se calcula sobre el fotograma que llega de verdad. El corte llega a Transformer a través de `DefaultMediaSourceFactory` (solo lectura local), que es lo que
  aplica `ClippingConfiguration`; con una fábrica progresiva sin más, el corte se ignoraba y se guardaba el vídeo
  entero (lo cubre `ExportSourceTest`).
- **Editor de fotos**: `feature/viewer/editor/photo`. La vista previa y la copia guardada se dibujan con la misma función
  (`PhotoRenderer.draw`), así que lo que se ve es lo que se guarda. Lee y escribe con los códecs de Android, en el
  teléfono. Si no hay memoria libre para una foto muy grande, la guarda más pequeña y lo avisa.
- **Vídeos «corruptos» que VLC sí reproduce**: el reproductor incluye los decodificadores FFmpeg de
  [NextLib](https://github.com/anilbeesetti/nextlib) y prueba, por orden: (1) los decodificadores del teléfono;
  (2) FFmpeg para los códecs que el teléfono no tiene (AC-3, E-AC-3, DTS, TrueHD, MPEG-2…), o cuando un decodificador
  del teléfono acepta el vídeo y luego falla; (3) el demultiplexor de FFmpeg si ExoPlayer no reconoce el contenedor
  (WMV/ASF, algunos AVI, M2TS…); y (4) si el sonido sigue sin poder decodificarse, el vídeo se reproduce sin sonido
  y se muestra un aviso. Si nada de esto funciona, aparece el motivo y un botón «Abrir con otra app». Las fotos que no
  se pueden decodificar también muestran ese botón.
- **Borrar**: `MediaStore.createDeleteRequest`, sin pasar por la papelera de Android. Va por partes y después de cada una se
  consulta qué archivos quedan. Con «Gestión de multimedia» las partes son pequeñas (de 10 a 100, según la velocidad del
  teléfono) para que el contador avance; sin ella son de 400, porque cada parte es una pregunta de Android. La tabla
  `trash_entries` y la columna `isTrashed` de Room ya no se usan; siguen ahí para que la base de datos no cambie de versión y
  se conserven los álbumes.
- **Mover / renombrar**: se actualiza `RELATIVE_PATH` / `DISPLAY_NAME`, sin copiar. **Copiar** escribe una sola copia
  "pendiente", la compara con el original y la borra si falla o no coincide.
- **Álbumes**: virtuales (en Room). No mueven ni duplican archivos. **Carpetas**: reales.
- **Duplicados**: tamaño → huella rápida (primeros y últimos 64 KiB) → SHA‑256 completo. Las huellas se guardan.

## Compilar y probar

Requiere el JDK de Android Studio (`JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"`).

```bash
./gradlew :app:assembleRelease          # APK optimizada (R8), lista para instalar en dist/BlakeView-<versión>.apk
./gradlew :core:model:test :core:database:testDebugUnitTest :core:data:testDebugUnitTest \
  :core:ui:testDebugUnitTest :feature:viewer:testDebugUnitTest :feature:timeline:testDebugUnitTest
./gradlew :app:lintRelease
```

Al cambiar la versión de una librería hay que registrar sus huellas nuevas, y revisar el cambio antes de guardarlo:

```bash
./gradlew --write-verification-metadata sha256 :app:assembleRelease :app:lintRelease :app:assembleDebug \
  :core:model:test :core:database:testDebugUnitTest :core:data:testDebugUnitTest \
  :core:ui:testDebugUnitTest :feature:viewer:testDebugUnitTest :feature:timeline:testDebugUnitTest
```

Pruebas: 188 automáticas. Cubren toques y pulsaciones largas reales sobre la cuadrícula, reglas de dominio, todas las
consultas SQL sobre Room, sincronización incremental con MediaStore simulado, borrado definitivo (con su confirmación, su progreso y su resultado si se interrumpe) y peticiones
al sistema, y cuándo cambia el fondo de la Galería. Incluyen una prueba de regresión que comprueba que las acciones sobre la selección (borrar, compartir, seleccionar todo…) reciben
los elementos aunque ninguna pantalla observe la lista. En el editor comprueban que la vista previa coincide con el
vídeo guardado, el giro y el espejo, el recorte con proporción fija, los límites del corte, los pasos por fotograma, los
tiempos escritos al milisegundo, la ampliación de la tira con toques reales, la reducción de tamaño (nunca agranda, no
deforma, y el vídeo exportado mide lo que se muestra), que el corte llega de verdad al
exportar y los nombres de lo que se guarda. También que ampliar no mueve el recorte y, en las fotos, que la copia sale como
la vista previa, a tamaño completo y sin ubicación. Las de seguridad comprueban el decodificador MPEG con un hilo, la ausencia
de subtítulos, las copias incompletas o alteradas y las direcciones que se rechazan en «Abrir con».

```bash
./gradlew :feature:timeline:testDebugUnitTest :feature:viewer:testDebugUnitTest
```

## Limitaciones conocidas

- Lo borrado no se puede recuperar: no hay papelera.
- Sin «Gestión de multimedia», Android pide además su propia confirmación en cada borrado, movimiento, renombrado o
  favorito. Al borrar más de 400 archivos la pide una vez por cada 400, y el contador avanza de 400 en 400.
- Android solo permite fotos en `DCIM/` y `Pictures/`, y vídeos en `DCIM/`, `Pictures/` y `Movies/`.
- Mover entre memoria interna y tarjeta SD equivale a copiar y después borrar el original (con confirmación).
- La búsqueda es por nombre, carpeta y ruta. No hay búsqueda por ciudad: requeriría una base de lugares integrada.
- Los Baseline Profiles no están generados porque requieren un dispositivo. Compose ya incluye los suyos.
- Los decodificadores FFmpeg son código nativo solo para ARM (`arm64-v8a`, `armeabi-v7a`). Hacen que la APK pase de unos
  5 MB a unos 30 MB.
- El editor usa los decodificadores y codificadores del teléfono, no FFmpeg. Los vídeos que solo se reproducen gracias a
  FFmpeg (WMV, DTS…) se pueden ver, pero no editar; la app lo explica si pasa.
- El peso que se muestra al reducir un vídeo es aproximado: lo decide el codificador del teléfono. Algunos solo admiten
  medidas múltiplo de 16, y entonces el resultado puede variar unos píxeles; al terminar se muestra el tamaño real.
- Guardar con recorte, giro, corte o tamaño reducido vuelve a codificar la imagen, así que hay una pequeña pérdida de calidad, como en
  cualquier editor. El audio exportado es AAC (`.m4a`).
- El giro va en pasos de 90°. No hay enderezado fino por grados.
- Una foto editada pierde el brillo extra de las fotos «Ultra HDR», y se guarda en JPEG aunque fuera HEIC, WebP o RAW.

## Licencia

BlakeView es software libre bajo la licencia **GPL-3.0** (ver [`LICENSE`](LICENSE)), la misma que NextLib (FFmpeg), que
va incluida en la APK. Quien redistribuya la app o una versión modificada debe publicar también su código fuente.
La fuente Manrope tiene licencia SIL OFL 1.1 ([`licenses/Manrope-OFL.txt`](licenses/Manrope-OFL.txt)).

BlakeView es gratis: se descarga sin pagar desde [Releases](https://github.com/fabricioqm/BlakeView/releases/latest).

BlakeView es gratis: se descarga sin pagar desde [Releases](https://github.com/fabricioqm/BlakeView/releases/latest).
