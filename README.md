# Alfil 1.0 para Android

Aplicación independiente para estudiar ajedrez clásico en español. Incluye Stockfish 19 con su red NNUE local, análisis de variantes y partidas completas, lector óptico de tableros 2D, entrenador, biblioteca, juego contra el motor, 4.000 retos y 3.865 posiciones de apertura. No hay cuenta obligatoria, anuncios, pagos ni cupos de análisis.

## Empezar

El APK firmado se ofrece junto a este código. Ábrelo desde Archivos en un dispositivo Android 8.0 o posterior. Las arquitecturas disponibles son arm64-v8a, armeabi-v7a con NEON y x86_64 con SSE4.1 y POPCNT. Identificador del paquete `dev.alfil.ajedrez`. Conviene tener 300 MB de espacio libre para los archivos y la inicialización de la red.

* Mueve las piezas tocando origen y destino o arrastrándolas. Toca una propuesta para ver el plan y la continuación. Una pulsación larga sobre la propuesta juega esa jugada en el tablero local.
* En **Prof. 12** puedes elegir profundidad de 1 a 30, de una a cinco propuestas y las flechas. **Rendimiento** ajusta los hilos y la memoria. La profundidad es el objetivo del análisis, no una estimación de segundos. Un análisis profundo puede tardar mucho.
* **Importar** abre archivos, imágenes, texto PGN internacional, FEN o partidas clásicas públicas terminadas. En Chess.com indica usuario y, si lo sabes, mes en formato AAAA-MM. Un enlace de Chess.com puede requerir esos datos. En Lichess usa nombre o enlace. Para otros servicios exporta un PGN o una captura.
* El gráfico de **Informe** muestra la evaluación desde la perspectiva de las blancas. Toca un momento para comparar tu elección con el motor. La primera pasada usa hasta profundidad 10. Puedes recalcularla de 1 a 30.
* En **Entrenar** hay retos, práctica de aperturas, partidas locales para dos personas y partidas contra Stockfish con fuerza de 0 a 20. La respuesta del rival tiene un límite de tiempo para no detener la partida.

## Lente y privacidad

Usa la lente para estudiar, repasar partidas terminadas o practicar contra la máquina cuando esté permitido. Respeta las [normas de Chess.com](https://www.chess.com/legal/fair-play) y [las de Lichess](https://lichess.org/page/fair-play). Las sugerencias no ejecutan jugadas en otras aplicaciones.

**Lente → Activar lente flotante** pide permiso de superposición y de captura de pantalla. En Android 13 o superior se solicita también permiso para la notificación. Se trata de una proyección de pantalla visible y temporal. Android puede mostrar los permisos de forma diferente según la versión. Usa pantalla completa vertical. Toca el escáner con el tablero 2D completo a la vista. Empezar en la posición inicial permite tomar referencias visuales del tema para esa sesión. B o N cambia el turno y el botón de giro reinterpreta la orientación. El botón de reproducción inicia o pausa el seguimiento. Toca la propuesta para desplegar alternativas o mantenla pulsada para revisar las piezas en Alfil. La X, la notificación o el bloqueo de la pantalla detienen la sesión. Cierra la lente antes de abrir información sensible.

El algoritmo no puede deducir de una imagen todo el historial de jugadas. Revisa el turno, los enroques, la orientación, la captura al paso y las casillas marcadas. Usa FEN o PGN para preservar datos exactos. Temas 3D, flechas ajenas, animaciones, elementos sobre el tablero o restricciones de captura pueden afectar el resultado. **Abrir una captura** funciona sin permiso de superposición. Puedes ajustar el recorte y editar las piezas.

La imagen se procesa en memoria en el dispositivo. La app no envía imágenes, no controla otras apps, no incluye analítica, no guarda contraseñas y no utiliza servicios de accesibilidad. Solo las importaciones públicas usan internet. La sesión, los ajustes, el progreso y los tableros guardados se conservan en el almacenamiento privado. Exporta lo que quieras conservar antes de desinstalar.

## Compilar

Se han incluido los binarios nativos y los datos de ejecución. Para compilar la aplicación basta con JDK 17, Android SDK Platform 36 y Build Tools 35.0.0. Usa Android Studio o configura ANDROID_HOME y JAVA_HOME. La primera ejecución de Gradle requiere internet para descargar las herramientas de compilación. El wrapper está fijado en Gradle 8.13 y el complemento de Android en 8.11.2.

```sh
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease :app:lintRelease
```

En Windows usa gradlew.bat. El APK de desarrollo queda en `app/build/outputs/apk/debug/app-debug.apk`. La variante de distribución de Gradle genera `app/build/outputs/apk/release/app-release-unsigned.apk`. Fírmala con tu propia clave mediante Android Studio o apksigner. Las claves de firma no se distribuyen. Una copia firmada con una clave distinta usa otra identidad para Android. Exporta tus partidas si necesitas desinstalar una copia previa.

Para reconstruir el motor y el lector desde los fuentes usa Linux x86-64, GNU Make, Bash y Android NDK r29 (29.0.14206865). El script copia Stockfish a la carpeta de compilación. Elimina `build/native` antes de reconstruir si has cambiado los indicadores de compilación.

```sh
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/29.0.14206865"
./tools/build-native.sh
./gradlew :app:assembleDebug
```

El script admite los argumentos opcionales `engine` o `vision` para compilar un solo componente. El motor se distribuye como ejecutable PIE en el directorio nativo, con el nombre `libstockfish.so`. Se comunica por entrada y salida estándar mediante UCI. Es necesario mantener la extracción de bibliotecas nativas al instalar. La biblioteca JNI `libvision.so` lee la red del clasificador desde assets. Los objetos ELF usan alineación compatible con páginas de 16 KiB.

## Pruebas

Desde el directorio del proyecto, Linux con JDK 17, Bash y sha256sum.

```sh
./tools/verify.sh
```

Para la comparación con python-chess y la prueba sintética de reconocimiento usa Python 3 con chess, numpy, opencv-python-headless y un compilador g++ con C++17.

```sh
./tools/verify.sh --reference
./tools/verify-vision.sh 1000
```

La primera prueba compara las jugadas legales y la notación SAN con una referencia. También comprueba cinco recorridos perft, PGN con variantes, FEN, la base completa de aperturas y ejercicios y el SHA-256 de la red. Se pueden añadir rutas a otros archivos PGN después de --reference. La segunda prueba compila el detector C++ en Linux y usa diagramas generados con los cinco estilos de Alfil, distintos tamaños, colores, orientaciones y compresión JPEG. No estima el porcentaje de aciertos en aplicaciones externas.

## Código y datos

* `app/src/main/java/dev/alfil` contiene la interfaz Android, las reglas, la gestión de partidas, el cliente UCI y la lógica de la lente. `app/src/main/cpp/vision.cpp` contiene la detección de cuadrícula y el clasificador.
* `third_party/stockfish` contiene los fuentes de [Stockfish 19, etiqueta sf_19](https://github.com/official-stockfish/Stockfish/tree/sf_19). El archivo `app/src/main/assets/nn-1a298aa575a0.nnue` es la [red oficial](https://github.com/official-stockfish/networks/blob/master/nn-1a298aa575a0.nnue). El motor la lee localmente. SHA-256 `1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2`.
* `third_party/data` contiene los [listados ECO](https://github.com/lichess-org/chess-openings) y una muestra filtrada de los [problemas de Lichess](https://database.lichess.org/#puzzles), ambos CC0. Para regenerar los dos TSV ejecuta `python3 tools/data.py third_party/data` con python-chess. El script aplica una selección reproducible y traduce parte de los nombres. Algunos nombres de variantes conservan su idioma original.
* `third_party/pieces` contiene los trazados SVG utilizados en el tablero y para entrenar el lector. Para regenerar las piezas originales usa `python3 tools/figurines.py`. El entrenamiento opcional se ejecuta con `python3 tools/train_vision.py` en un entorno con NumPy, OpenCV, CairoSVG y PyTorch. Se generan imágenes sintéticas y se vuelven a escribir los PNG y `vision.bin`. Los pesos numéricos pueden variar según el equipo o la versión de PyTorch. No hace falta entrenar para compilar el APK.
* El informe usa una estimación propia. Convierte la evaluación blanca en centipeones mediante la función logística con escala 255. Para cada jugada toma la pérdida de probabilidad en puntos porcentuales desde el lado que jugó, o cero si coincide con la preferida. La precisión es la media de 100 × exp(−0,047 × pérdida). Las etiquetas se calculan con umbrales de 5, 10 y 20 puntos para imprecisión, error y error grave. Las explicaciones se obtienen con reglas de ajedrez y las líneas del motor.

## Licencias

Alfil se distribuye bajo GNU GPL v3 o posterior, sin garantía. Lee [LICENSE](LICENSE) y [Créditos y fuentes](app/src/main/assets/Creditos.txt). Las licencias y atribuciones de terceros se incluyen en assets y en los directorios de origen. El programa incluye Stockfish, cuyos autores se enumeran [aquí](third_party/stockfish/AUTHORS). El wrapper de Gradle se distribuye bajo Apache 2.0. La aplicación es independiente de Chess.com y Lichess.
