# SaveDex

**Español** · [English](README.en.md)

Gestor de partidas guardadas de Pokémon para Android. Encuentra las partidas de tus emuladores, hace copias de
seguridad, enseña cajas y equipo, y mueve o copia criaturas entre juegos. Está pensado para la **AYN Thor** (dos
pantallas y mando), y funciona también en cualquier dispositivo con Android 8 o posterior y una sola pantalla.

Funciona sin conexión, no pide cuenta y no sube nada a ningún sitio.

![Biblioteca en dos pantallas: escaparate de la partida arriba y lista de juegos abajo](docs/capturas/biblioteca.jpg)

## Índice

- [Funciones](#funciones): [biblioteca](#biblioteca) · [cajas y equipo](#cajas-y-equipo) ·
  [transferir y copiar](#transferir-y-copiar) · [copias de seguridad](#slots-y-copias-de-seguridad) ·
  [modo avanzado](#modo-avanzado-legalidad-y-edición) · [pantallas y mando](#pantallas-y-mando)
- [Juegos y emuladores](#juegos-y-emuladores)
- [Instalación](#instalación) · [Primeros pasos](#primeros-pasos)
- [Límites conocidos](#límites-conocidos) · [Privacidad](#privacidad)
- [Para desarrolladores](#para-desarrolladores) · [Licencia y créditos](#licencia-y-créditos)

## Funciones

### Biblioteca

Cada partida se reconoce de un vistazo:

- **Dónde guardaste**, con un fondo que representa ese sitio: ruta, ciudad, cueva, Centro Pokémon, gimnasio, ruinas...
- **Tu personaje**, chico o chica, con el aspecto de ese juego y andando en el sitio.
- **Medallas** en una pestaña que se despliega al tocarla o con Select.
- **Estrellas del carnet de entrenador**, en los juegos de 3.ª y 4.ª generación.
- Equipo, tiempo de juego, dinero y Pokémon vistos y capturados.

![La partida de HeartGold guardada en un laboratorio de Pueblo Primavera](docs/capturas/escena-laboratorio.jpg)

### Cajas y equipo

Recorre las cajas, mira el detalle de cada criatura (naturaleza, habilidad, movimientos, estadísticas, IV, EV, origen)
y muévela de sitio. Puedes cambiar el nombre de una caja tocando su título.

![Caja abierta con la ficha de un Infernape en la pantalla superior](docs/capturas/caja-legal.jpg)

Al elegir una criatura tienes todas sus opciones en un menú:

| | |
|---|---|
| <img src="docs/capturas/menu.jpg" alt="Menú de la criatura" width="440"> | **Ver detalles** y **Mover** dentro de la partida.<br><br>**Transferir a otra partida** y **Enviar al banco**: la criatura cambia de sitio.<br><br>**Copiar a otra partida** y **Copiar al banco**: el original se queda donde estaba.<br><br>**Editar Pokémon**, con el modo avanzado activado. |

### Transferir y copiar

Elige el juego de destino y SaveDex convierte la criatura a su formato. Antes de escribir te dice qué va a pasar, y si
no hay un camino posible te explica por qué.

![Transferir un Gastrodon de Platino a Blanca](docs/capturas/transferir.jpg)

- Antes de cada cambio se guarda una copia de las partidas que se van a modificar.
- El orden de escritura está pensado para que un corte a medias pueda dejar un duplicado, nunca una pérdida.
- El **banco** guarda criaturas fuera de cualquier partida: 50 cajas de 30.

### Slots y copias de seguridad

- **Slots:** varias partidas del mismo juego, con una activa, que es la que usa el emulador.
- **Historial:** cada copia se comprueba al guardarla y se puede restaurar.
- **Copias automáticas** en segundo plano, solo si la batería no está baja. Se conservan las 30 automáticas más
  recientes de cada slot; las que haces tú no se borran solas.

### Modo avanzado: legalidad y edición

Viene desactivado; se enciende en **Ajustes → Avanzado**.

**Legalidad automática.** Cada criatura de la caja lleva su veredicto en la esquina superior izquierda: verde si es
legal, rojo si es ilegal y un aviso si es dudosa. La ficha explica los motivos. La estrella de variocolor va a la derecha.

![Infernape marcado como ilegal, con cinco motivos](docs/capturas/caja-ilegal.jpg)

**Editar o crear.** Especie, apodo, nivel, naturaleza, habilidad, movimientos y más, con la legalidad actualizada
mientras cambias cosas. **Legalizar** busca una versión válida de lo que has puesto.

| Editor | Copia terminada |
|---|---|
| ![Editor de Pokémon](docs/capturas/editar.jpg) | ![Aviso de criatura copiada](docs/capturas/copiado.jpg) |

### Pantallas y mando

En la AYN Thor, la pantalla superior es el escaparate y la inferior los controles. SaveDex detecta cuántas pantallas
hay; en Ajustes puedes forzar una o dos, o intercambiarlas.

![Biblioteca en una sola pantalla](docs/capturas/una-pantalla.jpg)

| Botón | Acción |
|---|---|
| Cruceta | Moverse |
| A | Elegir |
| B | Atrás |
| X | Coger y soltar una criatura |
| Y | Abrir las opciones |
| L / R | Caja anterior / siguiente |
| Select | Ver las medallas |

Todo se puede hacer también con el dedo. Además, hay música y efectos propios con volumen ajustable, y una opción para
reducir el movimiento.

## Juegos y emuladores

La lectura y la edición las hace [PKHeX.Core](https://github.com/kwsch/PKHeX), que cubre los juegos principales de todas
las generaciones. No todos se han probado aquí con una partida real:

| Estado | Juegos |
|---|---|
| Probados con partidas reales | Esmeralda, Platino, SoulSilver, Blanca, Negro 2, Ultrasol, Espada |
| Deberían funcionar, sin probar | 1.ª, 2.ª y 6.ª generación, Let's Go, Diamante Brillante/Perla Reluciente, Leyendas, Escarlata/Púrpura |

**Emuladores con carpetas reconocidas:** Azahar, Lime3DS, melonDS, mGBA, My Boy!, RetroArch, Eden, Sudachi y Ryujinx.
Si el tuyo no está, añade el archivo de la partida a mano.

## Instalación

Todavía no hay un APK publicado: hay que [compilar la app](#compilar) e instalarla.

```bash
./gradlew :app:assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

## Primeros pasos

1. Pulsa **Añadir** y da acceso a los archivos, o elige solo la carpeta de tu emulador o un archivo suelto.
2. Escoge las partidas encontradas. Ya aparecen en la biblioteca.
3. **Cierra el emulador antes de modificar una partida.** Si el juego sigue abierto, puede sobrescribir los cambios.

Android no deja que una app lea la carpeta `Android/data` de otra, ni siquiera con acceso a todos los archivos. Si tu
emulador guarda ahí, configúralo para usar una carpeta normal.

## Límites conocidos

- **Lugar de guardado:** en X/Y, Rubí Omega/Zafiro Alfa, Sol/Luna y Let's Go solo sale la región, con un fondo neutro.
  En Oro y Plata originales, y en algunos mapas sueltos, no sale ningún lugar.
- **Personaje:** de la 1.ª a la 4.ª generación anda de verdad; desde la 5.ª es una imagen de frente con un leve
  balanceo. Leyendas: Z-A usa un dibujo propio.
- **Transferencias:** solo existen los caminos que admiten los juegos. No se puede, por ejemplo, llevar una criatura de
  4.ª generación a la 3.ª.
- **Pokémon HOME:** las criaturas de 3.ª a 7.ª generación llevadas a Espada/Escudo o posteriores salen como ilegales,
  porque solo HOME puede darles el número de seguimiento que esos juegos esperan. SaveDex avisa antes.
- Las criaturas creadas o modificadas pueden no ser admitidas en línea ni en intercambios.

## Privacidad

No hay cuentas, anuncios ni estadísticas de uso. La única conexión es para descargar imágenes la primera vez que se
muestran: iconos de criaturas desde PokeAPI, y personajes desde los proyectos pret y Pokémon Showdown. Sin conexión se
usan dibujos propios y lo demás funciona igual.

## Para desarrolladores

| Módulo | Contenido |
|---|---|
| `:app` | Interfaz en Compose, dos pantallas, mando, sonido e imágenes |
| `:core-domain` | Modelos y casos de uso en Kotlin puro, sin dependencias de Android |
| `:core-data` | Room, acceso a archivos, búsqueda de partidas y copias automáticas |
| `:core-pkhex-bridge` | Lado Kotlin del puente con PKHeX.Core y las librerías nativas ya compiladas |
| [`dotnet-bridge/`](dotnet-bridge/README.md) | Código C# de esas librerías, con sus pruebas |
| [`tools/audio/`](tools/audio/README.md) | Sintetizador que genera la música y los sonidos |

### Compilar

Hace falta JDK 17 o posterior y el SDK de Android (`compileSdk` 37). .NET solo se necesita para rehacer las librerías
nativas.

```bash
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest :core-domain:test
```

`-Psavedex.idSuffix=.prueba` genera una copia que se instala junto a la app normal, con sus propios datos: útil para
probar sin tocar tu biblioteca. `release` se firma, por ahora, con la clave de depuración.

Más documentación: [rendimiento](PERFORMANCE.md) (en inglés), [qué se puede leer de una partida](docs/DATOS_DE_PARTIDA.md)
y [el puente con PKHeX](dotnet-bridge/README.md) (en inglés).

## Licencia y créditos

Copyright (C) 2026 Protinger. Licencia **GNU GPL v3.0 o posterior**; consulta [`LICENSE`](LICENSE). Las obras derivadas
deben ser también GPLv3, con el código disponible.

- [PKHeX.Core](https://github.com/kwsch/PKHeX), de kwsch (GPLv3).
- Tipografía SaveDex Pixel, derivada de Press Start 2P ([SIL OFL 1.1](docs/licenses/OFL-SaveDexPixel.txt)).
- Paleta, iconos, fondos, medallas, música y sonidos son originales.

La app y el código no incluyen gráficos, música ni tipografías de los juegos. Las capturas de esta página sí muestran
las imágenes que la app descarga al usarse; pertenecen a sus dueños.

SaveDex no es una herramienta oficial. No está afiliada, respaldada ni patrocinada por Nintendo, The Pokémon Company,
Game Freak ni Creatures.
