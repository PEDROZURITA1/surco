# Surco

Reproductor de música local para Android pensado para FLAC de alta calidad (16 y 24 bits, hasta 192 kHz). Lee la música guardada en el teléfono o en una tarjeta SD. No hay cuentas, anuncios ni rastreo. La red se usa solo en dos casos que tú activas: descargar archivos de audio o listas M3U por URL, y enviar scrobbles a Last.fm o ListenBrainz si configuras alguno de esos servicios.

La versión 1.2.0 es una revisión de la 1.1.0 centrada en corregir fallos detectados durante una prueba a fondo. Mantiene las funciones de la 1.1.0 (ecualizador paramétrico con AutoEQ, ReplayGain, efectos, velocidad y tono, editor LRC, calificaciones, listas inteligentes, mezclas, colas guardadas, hojas CUE, descargas, copia de seguridad, scrobbling, Android Auto y tres tamaños de widget) y refuerza el comportamiento en los casos límite: descargas de listas M3U, reanudación tras cerrar la app, letras en pistas CUE, archivos o ajustes con valores inválidos, copias de seguridad ajenas o corruptas y carpetas de música que dejan de estar disponibles.

## APK instalable

Descarga directa: [surco-1.2.0.apk](https://github.com/PEDROZURITA1/surco/releases/latest/download/surco-1.2.0.apk) · [Release v1.2.0](https://github.com/PEDROZURITA1/surco/releases/tag/v1.2.0) · [Código fuente](https://github.com/PEDROZURITA1/surco)

| Dato | Valor |
| --- | --- |
| Archivo | [`dist/surco-1.2.0.apk`](dist/surco-1.2.0.apk) (adjunto también en la release v1.2.0) |
| Paquete | `com.pedro.surco` |
| Versión | 1.2.0 (versionCode 3) |
| Tamaño | 49 743 905 bytes (47,4 MB) |
| Android | 10 o superior (API 29+); compilado con SDK 36 |
| Firma | APK Signature Scheme v2, un firmante |
| Certificado | `CN=Surco, OU=Personal, O=Pedro, C=MX` |
| SHA-256 del certificado | `12c634b91bd9805f2a5f5be3d22d82cb7a49506045cdda996d78723464c128e6` |
| SHA-256 del APK | `D2C04C0FF157D664A3044548020E999BEEC9BDD1E9063A19E0BE91D3E0EE2E19` |
| MD5 del APK | `51BD00372A84178E7740C99CEBAF5E54` |

La compilación de depuración usa el paquete `com.pedro.surco.debug` y puede convivir con la release en el mismo dispositivo. La 1.2.0 está firmada con la misma clave que la 1.0.0 y la 1.1.0: se instala encima con `adb install -r` o abriendo el APK, y conserva biblioteca, ajustes y colecciones.

## Instalación y primer arranque

1. Descarga `surco-1.2.0.apk` con el enlace de arriba o desde la carpeta `dist/` del repositorio, cópialo al teléfono y ábrelo, o instálalo por cable con `adb install dist\surco-1.2.0.apk`. Si el sistema lo pide, permite instalar aplicaciones desconocidas para el explorador de archivos o el navegador que uses.
2. Al abrir Surco por primera vez aparece una presentación breve. En la pantalla de permisos pulsa «Conceder acceso a archivos»: se abre un ajuste del sistema con la opción «Permitir acceso a todos los archivos» (en algunos teléfonos aparece en inglés como *Allow access to manage all files*). Actívala y vuelve atrás.
3. Pulsa «Empezar a escuchar». Surco recorre el almacenamiento, lee las etiquetas y muestra las pistas encontradas. Si hay tarjeta SD, también la revisa.
4. Las notificaciones son opcionales. Si las permites, los controles de reproducción aparecen en la barra de estado y en la pantalla de bloqueo.

En Android 10 el permiso se pide como lectura y escritura de almacenamiento; el editor de etiquetas y las descargas lo necesitan para escribir en `Music/Surco`.

## Qué incluye

### Reproducción

Motor Media3/ExoPlayer 1.8.1 con `MediaSessionService`: cola de reproducción, aleatorio, repetir, controles en la notificación, en la pantalla de bloqueo y en los botones multimedia. Decodifica FLAC, MP3, M4A/AAC, OGG, Opus, WAV y AIFF. En FLAC se probaron archivos de 16/44.1, 24/96 y 24/192.

El paso de una pista a la siguiente es continuo (gapless): ExoPlayer encadena la decodificación dentro de la misma sesión de audio sin pausas ni rebuffering. En la prueba de transición de la 1.0.0, el estado se mantuvo en `PLAYING` al pasar de «Cobre y sal» a «Luces de neón».

La pantalla «Reproduciendo ahora» muestra la portada, el título, el artista, la calidad del archivo (por ejemplo `FLAC 24/96` y la insignia `HI-RES`), la barra de progreso con tiempos, los botones de aleatorio, anterior, reproducir/pausar, siguiente y repetir, el favorito y los accesos a la cola, las letras, el bucle A–B, la velocidad y el tono y el ecualizador. En la cabecera están el temporizador y el menú «Más opciones», con la calificación de 1 a 5 estrellas, el acceso al editor LRC, al editor de etiquetas y a la información técnica. Si ReplayGain está aplicando ganancia, aparece una línea con la ganancia y su origen.

El bucle A–B marca un inicio y un fin dentro de la pista y repite ese tramo mientras está activo. La hoja muestra una barra con los dos tiempos y un botón «Quitar»; si la pista cambia, el tramo se desactiva.

La velocidad admite de 0,5× a 2,0× y el tono de −12 a +12 semitonos, con un botón para restablecer ambos. ExoPlayer aplica los dos cambios en tiempo real mediante su procesador de audio: la velocidad altera el ritmo sin cambiar la altura y el tono cambia la altura sin tocar la duración. La hoja está probada en el emulador; el efecto audible no se ha medido con equipo de análisis.

«Ajustes › Reproducción» reúne estas opciones:

- Saltar silencios: ExoPlayer salta los tramos en silencio del archivo.
- Fundido entre pistas: Sin fundido, 2, 4, 8 o 12 segundos. El volumen baja durante el final de cada pista y sube al principio de la siguiente (la entrada dura como mucho 1,5 segundos).
- Botón de auriculares: con auriculares de un solo botón, un clic pausa o reanuda, dos clics saltan a la pista siguiente y tres vuelven a la anterior.
- Letra en la notificación: muestra la línea actual de la letra sincronizada en la notificación y en la pantalla de bloqueo.
- Visualizador de espectro: barras de frecuencias en la parte inferior de la portada del reproductor.
- Velocidad y tono, y desfase de letras (±0,25 s por pulsación, hasta ±10 s).

En «Ajustes › Audio» están el ecualizador y efectos, la salida de audio, el temporizador de apagado, el scrobbling y el interruptor «Avisar por broadcast local», que envía los avisos clásicos de Android para apps externas de scrobbling (descrito más abajo).

El temporizador de apagado (icono de reloj en el reproductor o «Ajustes › Temporizador de apagado») ofrece 15, 30, 45, 60, 90 y 120 minutos, «Al final de la pista actual», «Al final del álbum actual» y «En unas cuantas pistas» con 2, 5 o 10 pistas. Mientras está activo se ve el tiempo o las pistas restantes, y «Desactivar temporizador» lo cancela.

La hoja «Cola» lista las pistas en orden, permite quitar cualquiera y vaciarla, y guarda la cola actual con un nombre: se almacenan las pistas, la posición, el orden aleatorio y el modo de repetición. Desde el menú de cualquier pista se puede reproducir ahora, reproducir a continuación o añadir a la cola. Las colas guardadas se recuperan desde la pestaña Listas y se conservan hasta un máximo de 40.

Una reproducción se cuenta, y se envía al scrobbling si está activo, cuando la pista alcanza la mitad de su duración, con un mínimo de 5 segundos y un máximo de 4 minutos. Si la duración es desconocida, el umbral son 30 segundos. El historial guarda las últimas 3000 reproducciones y la pantalla de Estadísticas resume los totales.

### Motor de audio y DSP

Todo el procesado ocurre en `EqualizerAudioSink`: el PCM entero o flotante que entrega ExoPlayer se convierte a `float32`, se procesa en doble precisión (float64) y el resultado se entrega a un `DefaultAudioSink` configurado con salida float. La cadena aplica ReplayGain suavizado, preamp y filtros del ecualizador, después mono, balance y crossfeed, y por último el limitador suave y el colector del espectro. Con el ecualizador apagado no se aplica ningún filtro ni preamp.

El ecualizador tiene dos modos en pestañas separadas:

- Gráfico: 10 bandas entre 31 Hz y 16 kHz (31, 62, 125, 250, 500, 1000, 2000, 4000, 8000 y 16000 Hz), filtros peaking RBJ de doble precisión por canal, Q de 1,41, ajuste de ±12 dB por banda y preamp de −12 a +6 dB. Trae 10 presets (Plano, Rock, Pop, Jazz, Clásica, Electrónica, Vocal, Graves+, Agudos+ y Cálido) y una curva de respuesta estimada; si mueves las bandas a mano, el preset pasa a «Personalizado».
- Paramétrico: hasta 16 filtros independientes de tipo campana, shelf de graves o shelf de agudos, con frecuencia de 20 Hz a 20 kHz, factor Q de 0,1 a 12 y ganancia de ±12 dB. Se pueden añadir, editar, eliminar o vaciar. El botón «Importar AutoEQ» lee un archivo `ParametricEQ.txt`: acepta la línea `Preamp` y los filtros `Filter N: ON` con tipos PK/PEAK/PEAKING/PEQ, LS/LSC/LOWSHELF/LOW_SHELF/LSQ y HS/HSC/HIGHSHELF/HIGH_SHELF/HSQ, con sus valores Fc, Gain y Q. Los filtros desactivados (OFF), los de tipo desconocido y las líneas `Filter` con `Fc` o `Gain` ilegibles se ignoran y se avisa de cuántos quedaron fuera. El límite de 16 filtros se respeta también al importar.

ReplayGain tiene su propia pestaña. Lee las etiquetas `REPLAYGAIN_*` de los FLAC y ofrece tres modos: Desactivado, Por pista y Por álbum. En modo álbum usa la ganancia de álbum y, si una pista no la trae, recurre a la de pista. El preamp y la ganancia de respaldo (para pistas sin etiqueta) se ajustan de −12 a +12 dB. «Evitar saturación» recorta la ganancia al techo que marca el pico de la pista o del álbum (`−20·log10(pico)`) y activa un limitador suave a partir de 0,9 en la cadena de audio. El limitador se aplica siempre que ReplayGain esté activo con «Evitar saturación», incluso cuando la ganancia resultante es 1,0; al final de la cadena la salida se recorta a ±1,0.

La pestaña «Efectos» controla el crossfeed (con nivel de 0 a 100 %), el modo mono y el balance entre canales (−100 % izquierda a +100 % derecha, con botón «Centrar»). El crossfeed mezcla cada canal en el contrario con un filtro de graves de 700 Hz y un retardo corto; se calcula después del ReplayGain y del ecualizador.

La pestaña «Salida» activa «Perfil independiente por salida»: cada dispositivo de audio guarda su propio ajuste del ecualizador (modo gráfico o paramétrico, preset, preamp y filtros). ReplayGain, crossfeed, mono y balance son globales y no cambian con la salida. El perfil de la salida activa se puede dejar plano sin tocar los demás. Al cargar ajustes, importar perfiles o restaurar una copia, los valores no finitos (NaN o infinitos) y los campos ausentes se sustituyen por valores válidos dentro de los límites de cada control; los valores extremos se recortan a su rango.

«Ajustes › Salida de audio» (también en la pestaña Salida del ecualizador) lista los dispositivos conectados y las capacidades que declara el sistema (frecuencias de muestreo y bits). Puedes fijar una salida preferida y volver a «Automática» cuando quieras. La selección real del dispositivo y el remuestreo final dependen de Android y del DAC; que un archivo llegue sin conversión al DAC (bit-perfect) no se puede garantizar desde una app en todos los teléfonos.

### Biblioteca

Surco lee las etiquetas de cada archivo y arma las vistas de pistas, álbumes (incluidos multidisco), artistas y carpetas. La búsqueda es instantánea y no distingue tildes. En Biblioteca se cambia entre las pestañas Pistas, Álbumes, Artistas y Carpetas; las pistas ya calificadas muestran su estrella y su nota en la lista, y la calificación (1 a 5 estrellas) se pone o se quita desde el menú «Más opciones» de la pista o desde «Opciones» en el reproductor.

En Inicio aparecen «Continúa escuchando» (o la pista en curso), los contadores de pistas, álbumes y archivos hi-res, «Mezclas para ti», accesos rápidos a Ecualizador, Descargar, Escanear, Salida, Estadísticas, Scrobbling, Copia y Etiquetas, y las secciones de recientes y álbumes.

El menú de cada pista («Más opciones») ofrece calificación, Reproducir ahora, Reproducir a continuación, Añadir a la cola, Añadir a una lista, Añadir o quitar de favoritos, Editar letra (LRC), Editar etiquetas e Información técnica. Esta última reúne formato, profundidad, frecuencia, canales, tasa de bits, hoja CUE si la pista es virtual, etiquetas ReplayGain con su pico, compositor, artista de álbum, letra incrustada o en archivo, comentario, calificación, reproducciones, última escucha y una línea de estado con estrellas y reproducciones.

En la ficha de un álbum, «Elegir carátula» abre el selector de fotos de Android y guarda una copia redimensionada (hasta 960 px) en el almacenamiento privado de la app. La ficha muestra entonces «Cambiar carátula», «Quitar carátula» y un aviso de que el FLAC no se modifica. La carátula personalizada se usa en toda la app y persiste entre sesiones; su archivo vive en el almacenamiento privado de la app.

Si una pista se escaneó sin carátula y más tarde aparece un `cover.jpg` en su carpeta, el siguiente análisis lo detecta y vuelve a extraer la portada aunque el archivo de audio no haya cambiado.

Las mezclas automáticas se recalculan solas a partir de lo que escuchas y añades: Favoritas, Más escuchadas, Recién añadidas y Para redescubrir (pistas sin reproducir o que llevan más de un mes paradas). Cada una admite hasta 30 pistas y solo aparece si tiene contenido.

### Carpeta de música

En «Ajustes › Carpeta de música» puedes limitar la biblioteca a una carpeta concreta y sus subcarpetas. El selector es un explorador propio que navega por rutas reales del almacenamiento interno y de la tarjeta SD: muestra la biblioteca actual, accesos directos (Música, Almacenamiento interno, Tarjeta SD), la ruta en la que estás, las subcarpetas con un recuento aproximado de pistas y el total de la carpeta seleccionada. El botón «Usar esta carpeta» guarda la elección y vuelve a escanear; «Usar todo el almacenamiento» elimina la restricción.

Detalles de su funcionamiento:

- La elección se guarda en los ajustes de la app y sobrevive a reinicios.
- Los escaneos posteriores, el botón «Escanear» de Inicio, el análisis automático al volver a la app (opción «Analizar al volver a la app», activada por defecto) y el análisis al terminar una descarga respetan la carpeta elegida.
- Las listas, los favoritos y los recientes conservan los identificadores de pistas que queden fuera de la carpeta. Cuando vuelves a ampliar la biblioteca, esas pistas reaparecen en sus colecciones.
- Si la carpeta desaparece o deja de poder leerse (por ejemplo, al expulsar la tarjeta SD), el análisis no vacía la biblioteca: conserva las pistas que ya tenías y muestra el aviso «Tu carpeta de música no está disponible ahora mismo» (o «No se pudo acceder al almacenamiento» si falla la raíz general). Ajustes muestra «Carpeta no disponible» con la ruta. Basta elegir otra carpeta o volver a todo el almacenamiento para recuperar el análisis normal.
- El selector usa rutas absolutas y no el marco SAF de Android porque el editor de etiquetas, los archivos `.lrc` sueltos y ExoPlayer trabajan con rutas de archivo. Por eso necesita el permiso de acceso a todos los archivos.

### Letras

La hoja «Letras» del reproductor lee la letra de dos fuentes: un archivo `.lrc` con el mismo nombre que el audio en la misma carpeta (tiene prioridad) o la letra incrustada en las etiquetas del FLAC (`LYRICS`, `UNSYNCEDLYRICS`, `SYNCEDLYRICS` y sus variantes con espacio). La letra incrustada puede traer marcas de tiempo o ser texto plano.

Con letra sincronizada, la línea actual se resalta en cobre y la lista se desplaza sola; el resaltado se adelanta 250 ms para que la línea cambie justo antes de que empiece a cantarse. Tocar cualquier línea salta a ese instante de la pista. Si el LRC trae marcas por palabra (`<mm:ss.xx>`), la línea activa se ilumina palabra a palabra. Desde la propia hoja se ajusta el desfase de la letra en pasos de ±0,25 s («Letra adelantada» o «Letra atrasada»), que se aplica también a la notificación.

El botón de editar de la hoja abre el «Editor LRC». Allí se escribe o pega la letra; con la pista sonando, «Estampar línea» coloca delante de la línea donde está el cursor la marca `[mm:ss.cc]` con la posición actual, «Quitar marcas» deja el texto plano y la vista previa indica si la letra quedará sincronizada. Al guardar se escribe `nombre-de-la-pista.lrc` junto al audio, con aviso si hay cambios sin guardar; «Borrar letra» elimina ese archivo y vuelve a mostrarse la letra incrustada si existe. En las pistas virtuales de una hoja CUE el editor no está disponible, porque todas comparten el `.lrc` de la imagen; la hoja muestra un texto explicativo y el menú de la pista oculta «Editar letra (LRC)».

En la 1.0.0 se probaron el LRC incrustado, el `.lrc` suelto y la letra plana; en la 1.1.0, el sidecar `.lrc`, el desfase, el editor con estampado de marcas y el aviso de cambios sin guardar. En la 1.2.0 se probaron las marcas por palabra en el reproductor, «Quitar marcas» y el guardado real de un `.lrc` desde el editor.

### Listas, mezclas y colas guardadas

En la pestaña Listas conviven la tarjeta de Favoritos, «Mezclas automáticas», «Mis listas», «Listas inteligentes» y «Colas guardadas», con un contador de cuántas listas propias, inteligentes y colas hay.

- Favoritos: el corazón del reproductor o del menú de una pista añade o quita la canción. La pantalla de Favoritos permite reproducir todo, aleatorio y exportar la lista en M3U.
- Listas propias: se crean con «Nueva lista», se renombran y se eliminan. Las pistas se añaden desde el menú de cada canción o desde «Añadir a una lista»; dentro de una lista, el menú de la pista ofrece «Quitar de esta lista» (en Favoritos, en su lugar, «Quitar de favoritos»).
- Listas inteligentes: reglas sobre Título, Artista, Álbum, Género, Formato, Carpeta, Año, Calificación, Reproducciones, Duración (min), Favorito, Alta resolución y Sin reproducir. Los operadores disponibles son contiene, no contiene, es, no es, es al menos y es como mucho, según el tipo de campo. Se elige si la pista debe cumplir todas las reglas o alguna, se pueden añadir hasta 10 reglas y un límite de pistas. La lista se recalcula sola cada vez que cambia la biblioteca, los favoritos o las reproducciones, y muestra una descripción legible de sus reglas, por ejemplo «Género contiene Jazz».
- Colas guardadas: cada una muestra cuántas pistas tiene, el índice, el aleatorio y la repetición; se cargan con el botón de reproducir y se eliminan con el icono de papelera.
- M3U: «Importar archivo M3U» abre el selector de documentos de Android; Surco lee el archivo (rutas relativas, absolutas, `file://` o de Windows), empareja cada entrada con la biblioteca (primero por ruta exacta y, si no coincide, por nombre de archivo, prefiriendo la carpeta que coincida) y crea una lista con el nombre del archivo. Desde la ficha de cualquier lista propia o de Favoritos, el botón de exportar de arriba guarda un `.m3u` con `#EXTM3U`, líneas `#EXTINF:duración,Artista - Título` y la ruta de cada archivo.

### Hojas CUE

Si en una carpeta hay una hoja `.cue`, Surco la lee (UTF-8 o Windows-1252) y convierte la imagen de audio referenciada en pistas virtuales con su título, artista, número, género, año, comentario, inicio y fin. Reconoce `REM GENRE`, `REM DATE`, `REM COMMENT`, `FILE`, `TITLE`, `PERFORMER`, `TRACK` e `INDEX 01`, con tiempos `mm:ss:ff` a 75 fotogramas por segundo. Una hoja puede apuntar a varios archivos y cada `TRACK` hereda el `FILE` vigente.

Las pistas virtuales se comportan como cualquier otra al reproducir, pero no se editan: el editor de etiquetas y el etiquetado por lotes las excluyen, porque comparten archivo. En «Información técnica» aparece la fila «Hoja CUE» con el tramo de la pista.

El final de cada pista se limita a la duración real del archivo aunque la siguiente marca de la hoja caiga más allá, y las pistas cuyo inicio queda fuera del audio se omiten. Las hojas sin ninguna pista con `INDEX 01` no generan pistas virtuales.

Las pistas CUE comparten el `.lrc` de la imagen. Surco recorta la letra con marcas de tiempo al tramo de cada pista y desplaza sus tiempos para que empiecen en 0 al reproducirla; la letra sin marcas solo se asigna a la pista que empieza en 0. La ventana se aplica también a la notificación. Si se intenta guardar la letra desde una pista CUE, la app avisa de que comparte el archivo con la imagen y no la modifica.

### Editor de etiquetas y etiquetado por lotes

Desde «Más opciones › Editar etiquetas» se cambian título, artista, álbum, artista del álbum, año, número de pista, disco, género, compositor, letra y portada incrustada. Surco reescribe la cabecera del FLAC (bloques de metadatos y cuadro de portada) sin recodificar el audio, con archivo temporal y copia de respaldo.

En la prueba con «Madrugada en la ría» se cambió el título a «Madrugada en la ría (remaster)»; el FLAC resultante mantuvo 24 bits, 96 kHz, 11,2 s y la portada incrustada, y la biblioteca se actualizó al volver.

«Ajustes › Etiquetado por lotes» aplica un mismo valor a todos los FLAC sueltos de una carpeta. Se elige la carpeta entre las que contienen pistas editables (solo FLAC que no sean pistas virtuales de CUE) y se rellenan los campos que quieras cambiar: género, artista de álbum, año y comentario. Los campos vacíos conservan el valor de cada pista; título, artista, número de pista y letra no se tocan. Antes de aplicar se muestra el resumen («Se aplicará a 3 archivos FLAC: Comentario → …») y una confirmación que avisa de que la operación no se puede deshacer.

### Descargas por URL

«Ajustes › Descargar por URL» (o el acceso «Descargar» de Inicio) acepta tres formas de entrada en un campo multilínea, que crece hasta seis líneas visibles:

- Un enlace directo `http://` o `https://` a un archivo con extensión de audio (`.flac`, `.mp3`, `.m4a`, `.aac`, `.ogg`, `.oga`, `.opus`, `.wav`, `.wave`, `.aif`, `.aiff`, `.mka` o `.webm`).
- Un enlace a una lista `.m3u` o `.m3u8`; Surco la descarga, resuelve las rutas relativas respecto a la URL final de la lista (después de redirecciones) y añade cada pista a la cola. Los espacios y caracteres no ASCII de las rutas relativas se codifican sin tocar los `%XX` ya presentes ni el signo `+`. La lista se lee hasta un máximo de 512 000 caracteres.
- El texto de una lista M3U pegado directamente en el campo, con `#EXTM3U`, `#EXTINF` o varias líneas que solo contengan enlaces `http(s)`. Si el texto llega aplanado (por ejemplo, porque el portapapeles cambió los saltos por espacios), Surco recompone las líneas una por una: separa `#EXTM3U`/`#EXTINF` precedidos de espacio, la cabecera `#EXTM3U` pegada a `#EXTINF`, los enlaces separados por espacios y un enlace pegado justo detrás de la coma de `#EXTINF:duración,https://…`. Un `#EXTINF` normal cuyo título contenga un enlace se deja intacto, y si el texto no necesita cambios se conserva tal cual.

Cada archivo se guarda en `Music/Surco` del almacenamiento interno y, al terminar, Surco analiza la biblioteca para añadirlo. La descarga la hace la propia app con un servicio en primer plano (`dataSync`), sin gestor del sistema, con un máximo de dos descargas simultáneas; el resto espera «En cola». El servicio se inicia siempre en primer plano y se cierra solo cuando no quedan entradas pendientes o en curso, también cuando una lista M3U falla al instante. Mientras baja, el archivo se escribe como `.nombre.surco-part`, que el escáner ignora. Si el archivo ya existe o hay otra descarga activa con ese nombre, se guarda como `nombre (1).flac`.

El nombre del archivo se toma de la ruta codificada de la URL y se decodifican solo los `%XX` válidos: el signo `+` y un `%` suelto se conservan, y `cien%nombre.flac` no se convierte en un carácter de reemplazo. Los nombres sin parte base (`.flac`, `...flac`) pasan a `audio.flac`, los nombres reservados de Windows reciben un guion bajo delante (`_CON.flac`) y los nombres demasiado largos se recortan a 110 caracteres conservando la extensión. Las peticiones usan el agente `Surco/1.2.0 (Android)`.

Cada tarjeta de la lista muestra el progreso en porcentaje y bytes y ofrece los botones que correspondan:

- «Pausar descarga» detiene la transferencia y conserva el archivo parcial. «Reanudar descarga» pide al servidor solo lo que falta con una cabecera `Range: bytes=N-`. Si el servidor responde 206 con un `Content-Range` válido, la descarga continúa donde iba; si responde 200, empieza de nuevo desde cero.
- «Reintentar descarga» aparece en una descarga fallida y la vuelve a poner en cola desde la parte que ya tuviera; «Reanudar descarga» hace lo mismo con una descarga en pausa. En una entrada de lista M3U que falló, el aviso dice «No se pudo leer la lista (motivo)» y el botón «Reintentar descarga» vuelve a leer la lista y encola sus pistas.
- El botón de cerrar dice «Cancelar descarga» mientras la descarga está activa o en cola: la detiene y borra el archivo parcial. En una entrada en pausa, fallida o completada dice «Quitar de la lista» y borra la entrada del historial (en pausa, también su archivo parcial). Las entradas que representan una lista M3U no muestran barra de progreso ni botón de pausa; si la lectura falla, se quedan con «No se pudo leer la lista (motivo)», «Reintentar descarga» y «Quitar de la lista».
- «Reproducir» aparece en una descarga completada. Si la pista ya está en la biblioteca, la reproduce; si cae fuera de la carpeta de música elegida, avisa de que hay que cambiarla en Ajustes › Carpeta de música; si todavía no se ha analizado, lanza un escaneo y pide probar en un momento.

Los avisos de inicio sin error (por ejemplo «Leyendo la lista M3U…») se borran solos a los 5 segundos; los mensajes de error permanecen hasta que se edita el campo o se envía otra descarga.

El historial se conserva entre sesiones. Si la app se cierra a mitad de una descarga, al volver las entradas que estaban en curso o en cola pasan a la cola y se reanudan con `Range` si el servidor lo permite. Las descargas siempre van a `Music/Surco`: si tu biblioteca está limitada a otra carpeta, la pantalla lo advierte antes de empezar y el archivo no aparecerá en la biblioteca; «Reproducir» en una entrada así muestra un aviso que indica cómo cambiar la carpeta en Ajustes.

### Scrobbling y broadcast local

«Ajustes › Scrobbling» permite enviar las reproducciones a Last.fm o ListenBrainz. Surco no envía nada a ningún servidor mientras el servicio esté en «Desactivado».

- Last.fm: se piden usuario, contraseña, clave de API y secreto compartido. «Iniciar sesión en Last.fm» llama a `auth.getMobileSession` con la firma MD5 oficial y guarda la clave de sesión; las reproducciones se envían con `track.scrobble` en lotes de hasta 25. La contraseña y la clave de sesión se guardan en el almacenamiento privado del teléfono.
- ListenBrainz: se pide un token personal, se puede comprobar con «Comprobar token» contra `validate-token` y las reproducciones se envían a `submit-listens`.
- Cola de envío: las reproducciones pendientes se guardan en una cola local persistente de hasta 500 entradas. Si un envío falla, se reintenta en la siguiente reproducción o cuando pulsas «Enviar pendientes ahora» en la pantalla de Scrobbling, que muestra el estado del último envío y las pendientes.

La regla para contar una reproducción es la misma que la del historial: la pista debe llegar a la mitad de su duración, con un mínimo de 5 segundos y un máximo de 4 minutos (30 segundos si la duración es desconocida).

De forma independiente, «Ajustes › Avisar por broadcast local» (activado por defecto) emite los avisos clásicos de Android `com.android.music.metachanged`, `com.android.music.playstatechanged`, `com.android.music.playbackcomplete` y `com.android.music.queuechanged`, con los extras `artist`, `album`, `track`, `duration`, `playing`, `position` e `id`. `queuechanged` se envía solo cuando cambia la lista de pistas de la cola, no cuando el reproductor avisa de cambios internos de la fuente. No sale a internet por sí solo; está pensado para apps externas de scrobbling como Scrobbledroid o Scrobbler. Las peticiones a Last.fm y ListenBrainz usan el agente `Surco/1.2.0 (Android)`.

### Copia de seguridad

«Ajustes › Copia de seguridad» exporta un ZIP llamado `surco-backup-AAAAMMDD-HHmm.zip` con un único `surco-backup.json` legible (versión 1, versión de la app, ajustes, ecualizador y perfiles por salida, ReplayGain y efectos, colecciones, scrobbling y referencias de pistas). Incluye listas propias, favoritos, listas inteligentes, colas guardadas, calificaciones, reproducciones, historial y fechas de alta. No se copian los FLAC ni las imágenes: de las carátulas personalizadas solo queda una referencia en el JSON, que no sirve en otro teléfono ni tras borrar los datos de la app, así que la restauración las quita y vuelven a verse las portadas incrustadas o las de la carpeta.

Al restaurar, Surco pide confirmación, sustituye las colecciones, ajustes, ecualizador, efectos y scrobbling actuales por los del archivo y vuelve a enlazar las pistas de la copia con la biblioteca actual: primero por carpeta y nombre de archivo, después por nombre de archivo único y, como última opción, por título y artista con una diferencia de duración de hasta 2 segundos. Al terminar muestra el aviso «Copia restaurada · N de M pistas enlazadas». La restauración no borra ningún archivo de audio y no toca nada si el archivo no es una copia válida.

Antes de aplicar nada, Surco comprueba el contenido: rechaza un ZIP ajeno o corrupto («El archivo no es una copia de seguridad de Surco»), una versión sin formato reconocido, una copia de una versión más reciente de la app, una copia sin colecciones o un JSON corrupto («No se pudieron leer las colecciones»). El `surco-backup.json` descomprimido no puede superar 8 MB. La carpeta de música de la copia solo se aplica si existe y se puede leer en este dispositivo; si no, se conserva la carpeta actual. Los ajustes y perfiles con valores fuera de rango o no finitos se normalizan al restaurar. Las credenciales de Last.fm y ListenBrainz viajan dentro del ZIP, así que conviene no compartirlo.

### Android Auto y otros exploradores

El servicio de reproducción implementa `MediaLibraryService` y `MediaBrowserService`, y el manifiesto declara `automotive_app_desc` con `<uses name="media" />` y el filtro `android.media.action.MEDIA_PLAY_FROM_SEARCH` para búsquedas del Asistente. El árbol que se publica a Android Auto, al Asistente y a otros exploradores de Media3 tiene estas secciones: Canciones, Álbumes, Artistas, Listas (propias y inteligentes), Mezclas y Favoritos. Los nodos usan identificadores estables derivados de MD5 para álbumes y artistas y admiten búsqueda por título, artista o álbum sin distinguir tildes. La sesión implementa además la reanudación de la última cola guardada cuando el sistema la solicita. Esta parte no se ha probado en un coche ni en un emulador de Android Auto; la lógica del árbol está cubierta por pruebas unitarias.

### Widgets y atajos

Hay tres widgets de inicio, todos redimensionables:

- Surco (4×2 celdas, mínimo 250×110 dp): portada redondeada, sello SURCO, título, artista, barra de progreso con tiempo transcurrido y total, y controles de pista anterior, reproducir/pausar y pista siguiente. El botón central va en un círculo cobre. Sin reproducción muestra «Sin reproducción» y «Abre Surco para elegir música». Mientras suena, refresca el progreso cada 2 segundos.
- Surco compacto (3×2 celdas, mínimo 180×110 dp): portada, título, artista y los tres controles.
- Surco botón (1×1 celda, mínimo 40×40 dp): la portada como fondo y un botón central de reproducir/pausar; tocar el widget alterna la reproducción si hay una cola cargada y, si no la hay, abre Surco.

Los botones actúan directamente sobre el servicio de reproducción, también sin Surco en primer plano. El botón central de los widgets normal y compacto reanuda o pausa, y abre Surco si no hay ninguna cola cargada; anterior y siguiente saltan de pista. Tocar el cuerpo del widget normal o del compacto abre la app. El widget de 4×2 se probó con el lanzador de Pixel del emulador; en la 1.2.0 los tres proveedores aparecen declarados y registrados en el sistema, aunque los widgets compacto y botón no se colocaron en el escritorio durante las pruebas.

El icono de la app ofrece tres atajos estáticos: Favoritos (`surco://favorites`), Aleatorio (`surco://shuffle`, reproduce toda la biblioteca en aleatorio) y Estadísticas (`surco://stats`). Además, Surco acepta los enlaces `surco://playlist/<id>`, `surco://smart/<id>` y `surco://mix/<id>`. En la 1.2.0 se abrieron con `adb` los enlaces `surco://favorites`, `surco://stats`, `surco://shuffle`, `surco://playlist/favorites` y `surco://mix/top`; `surco://smart/inexistente` mostró «Esta lista inteligente ya no existe», que es el mismo camino que usa cualquier identificador de lista inteligente. El sistema lista los tres atajos estáticos como registrados; el menú de pulsación larga del lanzador no se abrió a mano.

### Apariencia y ajustes

La interfaz usa un tema oscuro grafito (`#08090B`) con acento cobre (`#E8A15D`) y tipografías Manrope y Space Grotesk. En «Ajustes › Apariencia» están «Negro puro (AMOLED)», que cambia el fondo a `#000000` y oscurece las superficies para pantallas OLED, y «Escala de la interfaz» con cuatro tamaños: Compacta (0,85×), Normal (1×), Grande (1,15×) y Muy grande (1,3×). Los dos cambios se aplican al instante en toda la app y persisten.

Ajustes reúne además el estado de la última exploración con «Volver a escanear», la carpeta de música, «Analizar al volver a la app», las descargas, el etiquetado por lotes, Estadísticas, Copia de seguridad, Privacidad, el estado de permisos con accesos directos para concederlos o revocarlos, y la ficha «Acerca de Surco» con la versión instalada, los formatos compatibles, la explicación de los widgets y los atajos.

La pantalla «Estadísticas» muestra pistas, álbumes, artistas, tiempo total y archivos en alta resolución; reproducciones registradas, pistas escuchadas al menos una vez, pistas sin estrenar, favoritas, tiempo de escucha estimado, calificadas con su media y la fecha del último escaneo; el reparto de calificaciones; y las listas de artistas más escuchados, pistas más escuchadas, últimas reproducciones y favoritas.

## Compilar desde el código

Requisitos: JDK 17, Android SDK con Build Tools compatibles con AGP 8.13.2 (se usó Build Tools 36.1.0), Kotlin 2.2.10 y `local.properties` con `sdk.dir=...`. Las dependencias principales son Compose BOM 2025.06.01, Media3 1.8.1, Gson 2.13.1, coroutines 1.10.2 y, solo para pruebas, JUnit 4.13.2.

```powershell
# APK de depuración (paquete com.pedro.surco.debug)
.\gradlew.bat assembleDebug

# APK release firmado (paquete com.pedro.surco)
.\gradlew.bat assembleRelease

# Pruebas unitarias JVM y release en una sola pasada (84 pruebas)
.\gradlew.bat testDebugUnitTest assembleRelease --console=plain

# Revisión estática de lint (0 errores; 54 avisos y 1 sugerencia)
.\gradlew.bat lintDebug --console=plain
```

Salidas:

- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`
- `dist/surco-1.2.0.apk` (copia firmada del release)

La firma release se configura en `app/build.gradle.kts` a partir de `keystore.properties` y `keystore/surco-release.jks`. Los dos archivos están en `.gitignore`; para publicar el proyecto sin credenciales, sustitúyelos por los tuyos. La compilación muestra algunos avisos de `Locale(String, String)` deprecado en diálogos y pantallas; no afectan al APK. La revisión de lint no encuentra errores; sus 54 avisos se reparten entre 30 sugerencias de KTX, 10 atributos que solo aplican a versiones más recientes de Android, avisos de versiones nuevas de dependencias y Gradle, y cuatro avisos sueltos de espacio libre, parámetro `Modifier`, servicio exportado y SDK obsoleto en los mipmaps. Queda además una sugerencia para usar `mutableIntStateOf`.

## Pruebas realizadas

Las pruebas manuales de la 1.2.0 se hicieron en un emulador con Android 16 (API 36), pantalla 1080×2400 y lanzador de Pixel, con una biblioteca local de 21 pistas y 8 álbumes. Incluye FLAC de 16/44.1, 24/96 y 24/192, pistas virtuales de hojas CUE sobre WAV, un FLAC corrupto y otro vacío, letras `.lrc` por línea y con marcas por palabra, y descargas de prueba. El emulador no tiene internet externo: las descargas y los servicios en red se probaron contra servidores locales accesibles como `10.0.2.2`, uno de ellos con soporte de `Range` y velocidad limitada.

El recorrido principal se hizo sobre el APK de 1.2.0 con las correcciones de la auditoría. Después se corrigió el arranque del servicio en primer plano cuando una lista M3U falla al instante y se limitó `queuechanged` a los cambios reales de la cola; con el APK final instalado se repitieron la lista M3U inválida, el reinicio con una descarga en curso, los enlaces con identificador y los cuatro avisos de broadcast. Las comprobaciones heredadas de 1.0.0 y 1.1.0 se indican como tales.

Comprobado en emulador:

- Instalación de la 1.2.0 encima de la 1.1.0 con `adb install -r`: conserva biblioteca, ajustes, colecciones e historial de descargas. El escaneo final muestra 21 pistas y 8 álbumes, con 9 archivos en alta resolución.
- Reproducción heredada de 1.0.0 y 1.1.0: FLAC en 24/96 y 24/192, pausa, reanudación, salto, cola y transición gapless; temporizador de apagado, bucle A–B, cola guardada, velocidad y tono en la hoja, AMOLED, visualizador de espectro y escala de interfaz. La transición gapless se midió en la 1.0.0 y el efecto audible de velocidad, tono, fundido y saltar silencios no se analizó.
- Letras en la 1.2.0: «Prueba Karaoke» muestra la letra con marcas por palabra e ilumina la palabra activa; desde el editor LRC se cargó el sidecar, «Quitar marcas» dejó el texto plano, la vista previa lo indicó y «Guardar» escribió el `.lrc` sin marcas (se restauró el archivo original después). En la 1.1.0 se probaron además el desfase de ±0,25 s, «Estampar línea» y el aviso de cambios sin guardar.
- Hojas CUE en la 1.2.0: «Concierto en tres partes» sobre `Concierto.wav` con `Concierto.cue` y un `.lrc` compartido. La pista «Final» dura 0:10; la hoja de letras muestra solo sus dos líneas, sin botón «Editar letra», y tocar una línea mueve la reproducción a ese instante. `Cancion.wav` con `latin.cue` en Windows-1252 conserva los acentos en la búsqueda («Canción española», «José Muñoz», «Mañana» y «Niño»).
- AutoEQ en la 1.2.0: un archivo sin filtros válidos muestra «No se encontraron filtros de AutoEQ en ese archivo»; un archivo con cuatro filtros y una línea mal formada muestra «AutoEQ: 4 filtros aplicados · 1 ignorados» y la cabecera «Paramétrico · 4 filtros». «Vaciar» deja 0 filtros y devuelve el ecualizador a Gráfico con el preset Plano.
- ReplayGain en la 1.2.0: lectura de etiquetas de pista y álbum, modos Desactivado, Por pista y Por álbum, preamp, respaldo y limitación por pico. La ganancia aplicada aparece en el reproductor.
- Carátulas: en la 1.1.0 se probó «Elegir carátula» en «Cartografía». En la 1.2.0 se añadió `cover.jpg` a «Pruebas CUE», que no tenía portada; tras «Escanear», la ficha del álbum mostró la imagen nueva (se comprobó el color del píxel antes y después).
- Carpeta de música en la 1.2.0: se eligió la carpeta «Pruebas» (2 pistas) y se renombró fuera de sitio con `adb`; «Escanear» mostró «Tu carpeta de música no está disponible ahora mismo» y la biblioteca conservó las 2 pistas. Al restaurar la carpeta y pulsar «Usar todo el almacenamiento», el escaneo volvió a 18 pistas y 8 álbumes.
- Copias de seguridad en la 1.2.0: una copia de versión futura muestra «La copia es de una versión más reciente de Surco»; una ajena o rota, «El archivo no es una copia de seguridad de Surco»; una corrupta, «No se pudieron leer las colecciones». La restauración válida y el resumen del diálogo se probaron en la 1.1.0.
- Descargas de listas M3U en la 1.2.0: una lista remota con rutas relativas (`uno.flac` y `dos.flac`) descargó ambas pistas con MD5 idéntico a la fuente, también al reintentar con el servidor ya encendido. Una lista vacía y otra con un único archivo inexistente quedan como «No se pudo leer la lista (no se encontraron pistas de audio en la lista)», con «Reintentar descarga» y «Quitar de la lista»; el fallo inmediato ya no cierra la app.
- Aviso de lectura de lista: «Leyendo la lista M3U…» se vio a los 3,9 s de encolar una lista y ya no estaba a los 7,3 s; las pistas de esa lista se añadieron igualmente.
- Nombres y reanudación en la 1.2.0: `cien%nombre.flac` se guardó con ese nombre y MD5 idéntico a la fuente; los enlaces con espacios, `+` y `.flac` sin base dieron «mi archivo.flac», «mas+nombre.flac» y «audio.flac». Con una descarga en curso al 4 % se ejecutó `am force-stop`; al relanzar, la entrada pasó a la cola, se reanudó con `Range: bytes=196608-` respondida con 206 y avanzó hasta el 23 % antes de cancelar la prueba (la descarga completa tras pausa y reanudación con MD5 idéntico se verificó en la 1.1.0).
- Enlaces y atajos en la 1.2.0: `surco://stats`, `surco://favorites` y `surco://shuffle` se abrieron en la compilación previa de 1.2.0, sin cambios posteriores en esa parte; con el APK final se abrieron `surco://playlist/favorites` y `surco://mix/top`, que llevan a Favoritos y a la mezcla «Más escuchadas», y `surco://smart/inexistente`, que muestra «Esta lista inteligente ya no existe». El sistema lista los tres atajos estáticos (Favoritos, Aleatorio y Estadísticas) como registrados.
- Broadcast local en la 1.2.0: un receptor de prueba instalado en el emulador recibió `queuechanged` una sola vez al cargar una cola, `metachanged` y `playstatechanged` al cambiar de pista y `playbackcomplete` con `playing=false` al terminar «Prueba Karaoke»; los extras `track`, `artist`, `album`, `duration`, `position` e `id` llegaron correctos.
- Widgets en la 1.2.0: `dumpsys appwidget` muestra declarados y registrados los tres proveedores (Surco 4×2, Surco compacto y Surco botón). El widget de 4×2 se había colocado y comprobado con pista y controles en versiones anteriores; los otros dos no se colocaron en el escritorio durante estas pruebas.
- Biblioteca y listas heredadas de 1.1.0: pestañas, búsqueda sin tildes, calificaciones, editor de etiquetas, etiquetado por lotes verificado con `mutagen` (comentario, título, género y portada intactos), lista inteligente «Jazz en FLAC», importación y exportación M3U, estadísticas y pantalla de Scrobbling. El envío real a Last.fm o ListenBrainz no se pudo probar sin internet externo.
- Registro de logcat del proceso final sin excepciones no controladas tras la corrección del servicio de descargas. La revisión `lintDebug` termina sin errores, con 54 avisos y 1 sugerencia.

Pruebas unitarias JVM: 84 de 84 en verde con `.\gradlew.bat testDebugUnitTest`, repartidas en 12 clases:

| Clase | Pruebas | Qué cubre |
| --- | --- | --- |
| `FlacFileTest` | 8 | Lectura/escritura de bloques FLAC, etiquetas Vorbis, portada y rechazo de archivos truncados |
| `LyricsParserTest` | 3 | LRC sincronizado con desfase, letra plana y entradas vacías |
| `ModelsAndScannerTest` | 5 | Alta resolución, formatos en español, búsqueda sin tildes, números de pista, saneado de nombres de descarga y codificación de rutas relativas |
| `EqualizerBiquadTest` | 4 | Respuesta de los biquads, ganancia cero, Nyquist y continuidad al reconfigurar |
| `ReplayGainCalculatorTest` | 8 | Etiquetas, modos pista/álbum, respaldo, techo por pico y formato de ganancia |
| `EqualizerCurveTest` | 9 | Shelves, respuesta gráfica con preamp, modo paramétrico, lector AutoEQ con filtros mal formados y saneado de valores no finitos |
| `SpectrumAnalyzerTest` | 6 | FFT con tonos de 1 kHz y agudos, silencio, decaimiento y colector |
| `SmartPlaylistsTest` | 8 | Operadores y reglas por tipo de campo, combinadores, descripciones y mezclas |
| `M3uAndBackupTest` | 11 | Parseo y escritura M3U, rutas, emparejamiento, reflow de líneas parciales, entradas antiguas de descarga, ZIP, tope de 8 MB y reasignación de pistas |
| `CueAndLrcEditorTest` | 11 | Parser CUE, tiempos a 75 fps, pistas virtuales, letras por palabra, desfase, editor LRC, prioridad del sidecar y recorte de letras por pista CUE |
| `ScrobbleSignTest` | 4 | Firma MD5 de Last.fm, parámetros de autenticación y scrobble, y credenciales listas |
| `MediaTreeTest` | 7 | Árbol de exploración, recuentos, expansión de nodos, búsqueda, claves estables y biblioteca vacía |

## Pendiente de hardware o de comprobación

- DAC USB, salidas Bluetooth, Android Auto y pantallas de coche: no hay hardware ni emulador de Android Auto en el entorno de pruebas. El código compila, el árbol de exploración tiene pruebas unitarias y la pantalla de salida lista los dispositivos del sistema, pero la reproducción por esas salidas no se ha medido.
- Edición manual de filtros paramétricos, perfiles independientes por salida, crossfeed, mono y balance, y audición medida de ReplayGain: la lógica de cálculo está cubierta por pruebas unitarias y la interfaz compila; en el emulador se recorrieron la importación AutoEQ y ReplayGain, pero no la edición manual de filtros ni los efectos, y no se midió el audio resultante.
- Widgets «Surco compacto» (3×2) y «Surco botón» (1×1) y menú de pulsación larga del lanzador: los proveedores y atajos están registrados en el sistema y los enlaces `surco://` se probaron con `adb`, pero esos dos widgets no se colocaron en el escritorio ni se abrió el menú de atajos a mano.
- Scrobbling online real con Last.fm y ListenBrainz: no comprobado; el emulador no tiene internet externo. La cola local, la firma y la pantalla sí están probadas. El broadcast local se verificó con un receptor de prueba propio, no con una app externa de scrobbling publicada.
- Redirecciones HTTP reales en listas M3U remotas y servidores TLS públicos: la resolución de rutas relativas contra la URL final está implementada, pero las pruebas del emulador usaron un servidor local sin redirecciones externas ni certificados públicos.
- Android 10 (API 29): la app declara `minSdk 29`, pero solo se ejecutó en Android 16 (API 36).
- Sonido de velocidad, tono, fundido y saltar silencios: los interruptores y valores se probaron en la interfaz; la salida audible no se grabó ni se analizó.

## Limitaciones conocidas

- El bit-perfect depende del dispositivo: Android puede remuestrear o mezclar la salida antes de que llegue al DAC, sobre todo en salidas Bluetooth y en el altavoz. Surco entrega PCM `float32` y permite fijar la salida preferida, pero no controla el mezclador del sistema.
- El selector de carpeta trabaja con rutas del sistema de archivos y requiere el permiso de acceso a todos los archivos. No usa el selector SAF, así que no puede leer carpetas que el sistema oculte por completo a ese permiso (por ejemplo, datos privados de otras apps).
- El editor de etiquetas solo modifica FLAC. En MP3, M4A, OGG, Opus, WAV y AIFF la reproducción y las letras funcionan, pero la edición de etiquetas no está disponible. El etiquetado por lotes solo actúa sobre FLAC sueltos y deja fuera las pistas virtuales de CUE.
- Las descargas siempre se guardan en `Music/Surco`; no se puede elegir otro destino. La reanudación depende de que el servidor acepte `Range` y responda 206; si responde 200, la descarga empieza de nuevo. Las listas M3U se leen hasta 512 000 caracteres y las que apuntan a streaming (HLS, radios) no se descargan. Los archivos ya descargados no se verifican con suma de comprobación.
- El scrobbling guarda las credenciales de Last.fm (incluida la contraseña) y el token de ListenBrainz sin cifrar adicional en el almacenamiento privado de la app, y las incluye en el ZIP de copia de seguridad. La contraseña de Last.fm se conserva en el dispositivo, tal como indica la propia pantalla. Las pistas sin artista o sin título se envían igualmente con esos campos vacíos.
- El limitador suave se activa con ReplayGain en modo pista o álbum y «Evitar saturación» marcado, aunque la ganancia calculada sea 1,0; sin ReplayGain, la salida se recorta a ±1,0 al final de la cadena.
- Las pistas virtuales de una hoja CUE comparten el archivo de audio, la hoja y el `.lrc` de la imagen. Su letra se recorta por tramo y no se edita desde la pista; para cambiarla hay que editar el `.lrc` de la imagen con un editor externo. El editor de etiquetas tampoco actúa sobre estas pistas.
- Las copias de seguridad se leen con un tope de 8 MB de JSON descomprimido y la carpeta de música solo se restaura si existe en el dispositivo; las pistas y las carátulas personalizadas no viajan dentro del ZIP.
- El visualizador analiza la señal ya procesada (post-DSP) con FFT de 1024 muestras y 32 bandas entre 30 Hz y 18 kHz; no pretende ser un analizador de precisión.
- El historial se limita a 3000 reproducciones, las colas guardadas a 40 y cada mezcla a 30 pistas.
- Los widgets refrescan el progreso cada 2 segundos mientras suena; no es un contador continuo.
- La interfaz está solo en español. La búsqueda y las letras trabajan con los archivos locales; no hay búsqueda de carátulas ni de letras en internet, ni descarga desde servicios de streaming.

## Permisos y privacidad

| Permiso | Uso |
| --- | --- |
| Acceso a todos los archivos (`MANAGE_EXTERNAL_STORAGE` en Android 11+; lectura y escritura en Android 10) | Encontrar música en almacenamiento interno y SD, leer `.lrc` y `.cue`, editar etiquetas FLAC y escribir en `Music/Surco` |
| `INTERNET` | Descargas por URL que inicia el usuario y envío de scrobbles solo si se activa Last.fm o ListenBrainz |
| `POST_NOTIFICATIONS` | Controles de reproducción en la barra de estado (opcional) y aviso de descargas en curso |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK` | Reproducción en segundo plano con controles |
| `FOREGROUND_SERVICE_DATA_SYNC` | Descargas en curso con la app en segundo plano |
| `MODIFY_AUDIO_SETTINGS` | Detección y selección de salidas de audio |

Surco no tiene cuentas, analítica, publicidad ni telemetría. Las etiquetas, portadas extraídas, listas, favoritos, calificaciones, historial, ajustes y credenciales de scrobbling se guardan en el almacenamiento privado de la app en el teléfono. El manifiesto declara `allowBackup="true"`, de modo que las copias de seguridad del sistema Android pueden incluir esos datos según la configuración del teléfono. El tráfico HTTP en claro está permitido a propósito para que funcionen enlaces directos `http://` en redes locales; para servidores públicos conviene usar `https://`.

## Arquitectura

Todo el código está en Kotlin, con Jetpack Compose para la interfaz y sin bibliotecas de navegación, base de datos ni carga de imágenes externas: el estado de navegación vive en `SurcoViewModel`, la biblioteca y las colecciones se guardan como JSON con Gson, las portadas se cachean como JPEG en `filesDir/art/` y los widgets usan `AppWidgetProvider` con `RemoteViews`. El audio se procesa con una cadena propia enlazada al `AudioSink` de Media3.

```text
app/src/main/java/com/pedro/surco/
├── SurcoApp.kt               Contenedor de dependencias y peticiones de apertura externas
├── MainActivity.kt           Activity Compose con edge-to-edge y lectura de enlaces surco://
├── SystemUtils.kt            Comprobación de permisos
├── data/
│   ├── Models.kt             Track, álbum, listas, reglas inteligentes, mezclas, colas guardadas, formateo
│   ├── LibraryScanner.kt     Escaneo, metadatos, portadas, hojas CUE y recuentos
│   ├── LibraryRepository.kt  Biblioteca, favoritos, listas, calificaciones, reproducciones, historial y carátulas personalizadas (JSON)
│   ├── SettingsStore.kt      Ajustes de reproducción, apariencia y biblioteca; carpeta de música y salida preferida
│   ├── FlacFile.kt           Lectura y escritura binaria de metadatos FLAC
│   ├── Lyrics.kt             LRC con tiempos por línea y por palabra, letra plana, carga y edición
│   ├── SmartPlaylists.kt     Evaluación de listas inteligentes y constructor de mezclas
│   ├── M3u.kt                Lectura, escritura, emparejamiento y reflow de listas M3U/M3U8
│   ├── Cue.kt                Lector de hojas CUE
│   ├── Backup.kt             ZIP de copia de seguridad, lectura y reasignación de pistas
│   ├── Scrobble.kt           Last.fm, ListenBrainz, cola persistente y credenciales
│   ├── ArtStore.kt           Caché de portadas
│   ├── DownloadRepository.kt Descargas HTTP/HTTPS, M3U, pausa/reanudación con Range e historial
│   ├── AudioOutputManager.kt Detección de salidas de audio del sistema
│   └── PlaybackPrefs.kt      Última cola y posición para el widget y el servicio
├── download/
│   └── DownloadService.kt    Servicio en primer plano de las descargas (dataSync)
├── playback/
│   ├── PlaybackService.kt    MediaLibraryService, notificación, mandos del widget y broadcast local
│   ├── PlaybackConnection.kt MediaController, estado de la UI, temporizador y A–B
│   ├── Equalizer.kt          Bandas, presets, biquads, AutoEQ, perfiles por salida y EqResponse
│   ├── AudioFx.kt            ReplayGain (cálculo y estado), crossfeed, mono y balance
│   ├── EqualizerAudioSink.kt Cadena DSP en float64 y salida PCM float32
│   ├── Spectrum.kt           FFT, 32 bandas y SpectrumBus
│   ├── MediaTree.kt          Árbol de exploración para Android Auto y Media3
│   ├── SurcoRenderersFactory.kt Decodificación Media3 con salida float
│   ├── SurcoWidgetProvider.kt Proveedores y dibujo de los tres widgets
│   ├── LyricsNotificationBus.kt Línea de letra actual para la notificación
│   └── MediaItems.kt         Conversión de pistas a MediaItem
└── ui/
    ├── SurcoRoot.kt          Estructura principal, barras, permisos y hojas globales
    ├── SurcoViewModel.kt     Navegación, biblioteca, escaneo, importación y exportación M3U
    ├── theme/                Paleta grafito y cobre, modo AMOLED, tipografías Manrope y Space Grotesk
    ├── components/           MiniPlayer, barras, carátulas y diálogos
    └── screens/              Inicio, Biblioteca, Detalles (álbum, artista, carpeta, lista, lista inteligente y mezcla), Listas, Búsqueda, Carpeta de música, Ecualizador, Salida de audio, Descargas, Editor de etiquetas, Editor LRC, Lista inteligente, Estadísticas, Scrobbling, Copia de seguridad, Etiquetado por lotes, Ajustes y presentación
```

Los recursos de widgets y atajos, introducidos en la 1.1.0 y mantenidos en la 1.2.0, están en `res/xml/`: `shortcuts.xml` (atajos del lanzador), `automotive_app_desc.xml` (Android Auto) y los tres `surco_widget*_info.xml`, con sus layouts `widget_surco.xml`, `widget_surco_small.xml` y `widget_surco_tiny.xml`.

Las pruebas unitarias están en `app/src/test/java/com/pedro/surco/` y se ejecutan en la JVM sin Robolectric ni dependencias de Android. Las 12 clases suman 84 pruebas: las cuatro de la 1.0.0 (`FlacFileTest`, `LyricsParserTest`, `ModelsAndScannerTest`, `EqualizerBiquadTest`) y las ocho restantes cubren el resto de la lógica descrita en la tabla anterior. La 1.2.0 añade pruebas de ventana de letras CUE, reflow de líneas M3U parciales, compatibilidad de entradas antiguas de descarga, tope de tamaño de copia, saneado de nombres y rutas de descarga, filtros AutoEQ mal formados y valores no finitos.
