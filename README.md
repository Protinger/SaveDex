# SaveDex

**Español** · [English](README.en.md)

Gestor de partidas guardadas de Pokémon para Android. Encuentra las partidas de tus emuladores, hace copias de
seguridad, enseña tus cajas y tu equipo, mueve o copia Pokémon entre juegos y abre el emulador con la partida que elijas.

Está pensado para la **AYN Thor**, con sus dos pantallas y su mando, y funciona también en cualquier móvil o consola con
Android 8 o posterior. Está en nueve [idiomas](#idiomas), no pide cuenta y funciona sin conexión.

**[Descargar SaveDex](https://github.com/Protinger/SaveDex/releases)** (beta) · [Cómo instalarlo](#instalación)

![Biblioteca en dos pantallas: escaparate de la partida arriba y lista de juegos abajo](docs/capturas/biblioteca.jpg)

## Índice

- [Instalación](#instalación) · [Primeros pasos](#primeros-pasos)
- [Funciones](#funciones): [tutorial](#tutorial) · [biblioteca](#biblioteca) · [jugar](#jugar) · [cajas y equipo](#cajas-y-equipo) ·
  [transferir y copiar](#transferir-y-copiar) · [Pokédex](#pokédex) · [copias de seguridad](#partidas-y-copias-de-seguridad) ·
  [modo avanzado](#modo-avanzado-legalidad-y-edición) · [pantallas y mando](#pantallas-y-mando) · [idiomas](#idiomas)
- [Juegos y emuladores](#juegos-y-emuladores) · [Límites conocidos](#límites-conocidos)
- [Privacidad](#privacidad) · [Licencia y créditos](#licencia-y-créditos)

## Instalación

1. Descarga el APK desde [Releases](https://github.com/Protinger/SaveDex/releases):
   - **`arm64-v8a`** para móviles y consolas, como la AYN Thor.
   - **`universal`** si usas un Chromebook o un emulador de Android en el PC.
2. Ábrelo en el dispositivo. Si Android lo pide, permite instalar apps de ese origen.

Hace falta Android 8 o posterior con un sistema de 64 bits. SaveDex es una **beta**: si algo falla, cuéntalo en
[Issues](https://github.com/Protinger/SaveDex/issues).

## Primeros pasos

1. Pulsa **Añadir** y da acceso a los archivos, o elige solo la carpeta de tu emulador o un archivo suelto.
2. Escoge las partidas encontradas. Ya aparecen en la biblioteca.
3. **Cierra el emulador antes de modificar una partida.** Si el juego sigue abierto, puede sobrescribir los cambios.

Android no deja que una app lea la carpeta `Android/data` de otra, ni siquiera con acceso a todos los archivos. Si tu
emulador guarda ahí, configúralo para usar una carpeta normal.

## Funciones

### Tutorial

La primera vez que se abre, SaveDex propone un recorrido de unos minutos con dos partidas de ejemplo: mover un Pokémon,
crear uno, mandarlo al banco, sacarlo en otra partida y ver las copias. Al terminar, los ejemplos se borran y te lleva a
añadir tus partidas. Se puede saltar, y repetir desde **Ajustes → Tutorial**; las tuyas no se tocan.

![Primer paso del tutorial, con las dos partidas de ejemplo](docs/capturas/tutorial.jpg)

### Biblioteca

Cada partida se reconoce de un vistazo:

- **Dónde guardaste**, con el mapa de ese sitio de fondo cuando se conoce.
- **Tu personaje**, chico o chica, con el aspecto de ese juego.
- **Medallas** en una pestaña que se despliega al tocarla o con Select.
- **Estrellas del carnet de entrenador**, en los juegos de 3.ª y 4.ª generación.
- Equipo, tiempo de juego, dinero y Pokémon vistos y capturados.

### Jugar

El botón ▶ de cada tarjeta, o X, abre el juego en su emulador. Si tienes varias partidas de ese juego, antes eliges
quién juega, y SaveDex pone esa partida en su sitio. **Nueva partida** empieza de cero y guarda las que ya tenías.

SaveDex busca las ROM en todo el dispositivo a la vez que las partidas, así que no hace falta indicarle dónde están.
Si prefiere una que no es la tuya, elígela con **Elegir la ROM** en las opciones del juego.

### Cajas y equipo

Recorre las cajas, mira el detalle de cada Pokémon (naturaleza, habilidad, movimientos, estadísticas, IV, EV, origen)
y muévelo de sitio. Puedes cambiar el nombre de una caja tocando su título.

![Caja abierta con la ficha de un Riolu en la pantalla superior](docs/capturas/caja-legal.jpg)

Al elegir un Pokémon tienes todas sus opciones en un menú:

| | |
|---|---|
| <img src="docs/capturas/menu.jpg" alt="Menú del Pokémon" width="440"> | **Ver detalles** y **Mover** dentro de la partida.<br><br>**Transferir a otra partida** y **Enviar al banco**: el Pokémon cambia de sitio.<br><br>**Copiar a otra partida** y **Copiar al banco**: el original se queda donde estaba.<br><br>**Editar Pokémon**, con el modo avanzado activado. |

### Transferir y copiar

Elige el juego de destino y SaveDex convierte el Pokémon a su formato. Antes de escribir te dice qué va a pasar, y si
no hay un camino posible te explica por qué.

![Transferir un Riolu de Platino a HeartGold](docs/capturas/transferir.jpg)

- Antes de cada cambio se guarda una copia de las partidas que se van a modificar.
- Si algo se corta a medias, como mucho queda un Pokémon duplicado; nunca se pierde.
- El **banco** guarda Pokémon fuera de cualquier partida: 50 cajas de 30. Desde ahí van a cualquier juego que los
  admita, o se liberan.

### Pokédex

Reúne lo que has visto y capturado en todas tus partidas, o juego por juego, con filtros y la ficha de cada especie.

![Pokédex general filtrada por los capturados](docs/capturas/pokedex.jpg)

### Partidas y copias de seguridad

- **Partidas:** todas las del mismo juego juntas en una sola tarjeta, aunque sean de emuladores distintos. En cada
  emulador hay una activa, que es la que usa.
- **Historial:** cada copia se comprueba al guardarla y se puede restaurar.
- **Copias automáticas** en segundo plano, solo si la batería no está baja. Se conservan las 30 automáticas más
  recientes de cada partida; las que haces tú no se borran solas.
- **Todo en un ZIP** (Ajustes): guarda en un archivo las partidas, sus versiones y el banco, o envíalo a otra app. Dentro
  hay una carpeta por juego con los guardados tal cual, que también sirven sin SaveDex. Al recuperarlo se añade lo que
  falte: no borra nada ni toca los archivos de los emuladores.
- **Copia en la nube** (Ajustes): eliges una vez dónde crear el archivo y SaveDex lo mantiene al día, con Wi-Fi, cuando
  algo cambia. Usa el selector de archivos de Android, así que no hay que iniciar sesión en SaveDex. Vale Google Drive y
  cualquier otra nube que aparezca en ese selector. Lleva todas las versiones hechas por ti y las 5 últimas automáticas
  de cada partida.

### Modo avanzado: legalidad y edición

Viene desactivado; se enciende en **Ajustes → Avanzado**.

**Legalidad automática.** Cada Pokémon de la caja lleva su veredicto en la esquina superior izquierda: verde si es
legal, rojo si es ilegal y un aviso si es dudoso. La ficha explica los motivos. La estrella de variocolor va a la derecha.

**Editar o crear.** Especie, apodo, nivel, naturaleza, habilidad, movimientos y más, con la legalidad actualizada
mientras cambias cosas. **Legalizar** (X) busca una versión válida de lo que has puesto y **Guardar** (Y) la escribe en la
partida.

<img src="docs/capturas/editar.jpg" alt="Editor de Pokémon" width="440">

### Pantallas y mando

En la AYN Thor, la pantalla superior es el escaparate y la inferior los controles. SaveDex detecta cuántas pantallas
hay; en Ajustes puedes forzar una o dos, o intercambiarlas.

![Biblioteca en una sola pantalla](docs/capturas/una-pantalla.jpg)

| Botón | Acción |
|---|---|
| Cruceta | Moverse |
| A | Elegir |
| B | Atrás |
| X | Jugar en la biblioteca; coger y soltar un Pokémon en las cajas |
| Y | Abrir las opciones |
| L / R | Caja anterior / siguiente |
| Select | Ver las medallas |
| Start | Seguir en el tutorial |

**Sin mando se puede hacer todo igual.** Un toque selecciona y otro sobre lo mismo abre sus opciones; para mover un
Pokémon, mantén pulsado y arrastra, o usa el botón **Mover** si va a otra caja o al equipo. Deslizar el dedo cambia de
caja, y mantener pulsada una tarjeta de la biblioteca abre su menú.

<img src="docs/capturas/movil.jpg" alt="Biblioteca y caja en un móvil en vertical" width="440">

Además, hay música y efectos propios con volumen ajustable, y una opción para reducir el movimiento.

### Idiomas

Español, inglés, francés, alemán, italiano, portugués, japonés, coreano y chino simplificado. SaveDex usa el del
dispositivo (inglés si no está entre ellos), y en **Ajustes → Idioma** puedes elegir otro. Los nombres de Pokémon,
movimientos, objetos y lugares son los oficiales de cada idioma; en portugués salen en inglés, como en los propios juegos.

## Juegos y emuladores

SaveDex usa [PKHeX.Core](https://github.com/kwsch/PKHeX), que cubre los juegos principales de todas las generaciones.

| | Juegos |
|---|---|
| Probados con partidas reales | Esmeralda, Platino, SoulSilver, Blanca, Negra 2, Ultrasol, Espada |
| Compatibles, menos probados | 1.ª, 2.ª y 6.ª generación, Let's Go, Diamante Brillante/Perla Reluciente, Leyendas, Escarlata/Púrpura |

**Emuladores con carpetas reconocidas:** Azahar, Lime3DS, melonDS, mGBA, My Boy!, RetroArch, Eden, Sudachi y Ryujinx.
También busca en las carpetas de juegos habituales (`Roms`, `Emulation`, `Games`...), en la memoria interna, en la
tarjeta SD y en la carpeta que elijas tú. Si aun así falta alguna partida, añade el archivo a mano.

## Límites conocidos

- **Lugar de guardado:** en X/Y, Rubí Omega/Zafiro Alfa, Sol/Luna y Let's Go solo se conoce la región, con una imagen de ella.
  En Oro y Plata originales, y en algunos mapas sueltos, no sale ningún lugar.
- **Personaje:** de la 1.ª a la 5.ª generación anda de verdad; desde la 6.ª es una imagen de frente con un leve
  balanceo. Leyendas: Z-A usa un dibujo propio.
- **Transferencias:** solo existen los caminos que admiten los juegos. No se puede, por ejemplo, llevar un Pokémon de
  4.ª generación a la 3.ª.
- **Pokémon HOME:** los Pokémon de 3.ª a 7.ª generación llevados a Espada/Escudo o posteriores salen como ilegales,
  porque solo HOME puede darles el número de seguimiento que esos juegos esperan. SaveDex avisa antes.
- **Nube:** Proton Drive no deja que otras apps escriban en él, así que ahí la copia se sube a mano con «Enviar a otra
  app». Es una copia de seguridad, no una sincronización: usa un archivo distinto para cada dispositivo.
- Los Pokémon creados o modificados pueden no ser admitidos en línea ni en intercambios.

## Privacidad

No hay cuentas, anuncios ni estadísticas de uso, y las partidas no salen del dispositivo salvo que conectes tu propia nube
o las envíes tú. SaveDex entrega el archivo a la app de esa nube, que lo sube con tu cuenta. La otra conexión es para
descargar imágenes la primera vez que se muestran, y se puede apagar en Ajustes. Vienen de PokeAPI y los proyectos pret
(en GitHub), Pokémon Showdown, Pokémon Database, WikiDex, PokéWiki y Serebii; como con cualquier descarga, esos sitios ven tu
dirección IP. Sin conexión se usan dibujos propios y lo demás funciona igual.

## Licencia y créditos

Copyright (C) 2026 Protinger. Licencia **GNU GPL v3.0 o posterior**; consulta [`LICENSE`](LICENSE). Las obras derivadas
deben ser también GPLv3, con el código disponible.

- [PKHeX.Core](https://github.com/kwsch/PKHeX), de kwsch (GPLv3).
- Tipografía SaveDex Pixel, derivada de Press Start 2P ([SIL OFL 1.1](docs/licenses/OFL-SaveDexPixel.txt)); en japonés,
  coreano y chino, de Fusion Pixel ([SIL OFL 1.1](docs/licenses/OFL-FusionPixel.txt)).
- La música, los sonidos, los iconos y los fondos propios de SaveDex son originales.

SaveDex no incluye gráficos, música ni tipografías de los juegos: descarga las imágenes al usarse. Las que se ven en las
capturas pertenecen a sus dueños.

¿Quieres compilarlo o colaborar? Mira la [guía de desarrollo](docs/DESARROLLO.md).

SaveDex no es una herramienta oficial. No está afiliada, respaldada ni patrocinada por Nintendo, The Pokémon Company,
Game Freak ni Creatures.
