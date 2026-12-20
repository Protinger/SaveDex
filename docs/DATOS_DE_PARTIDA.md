# Qué se puede leer de una partida guardada

Investigación hecha sobre PKHeX.Core 26.8.26, la versión que usa la app: código fuente completo, catálogo por
reflexión de sus 33 tipos de partida y lectura real de siete partidas.

**Nivel de certeza**

- ✅ Leído de una partida real: Esmeralda, Platino, SoulSilver, Blanca, Negro 2, Ultrasol, Espada.
  SoulSilver, Ultrasol y Espada estaban recién empezadas, así que muchos de sus campos salieron vacíos.
- 📄 Solo visto en el código de PKHeX, sin partida con la que probarlo: 1.ª, 2.ª y 6.ª generación, Let's Go,
  Diamante Brillante/Perla Reluciente (DBPR), Leyendas: Arceus, Escarlata/Púrpura y Leyendas: Z-A.

## 1. Lo que la app lee hoy

- **Partida:** juego, generación, entrenador, ID, tiempo, dinero, vistos y capturados (solo el total), equipo y cajas;
  además, sexo del protagonista, medallas, estrellas del carnet (3.ª y 4.ª generación) y lugar donde se guardó.
- **Criatura:** especie, forma, mote, nivel, variocolor, huevo, sexo, tipos, naturaleza, habilidad, objeto,
  entrenador original, movimientos (solo el nombre), estadísticas, IV, EV, amistad, lugar y nivel de encuentro.

## 2. Lo que falta de la partida

### Entrenador y progreso

| Dato | Dónde | Certeza |
|---|---|---|
| Sexo del entrenador, idioma | Todas (en 1.ª no hay sexo) | ✅ |
| Medallas | Todas las clásicas. Es una máscara de bits, no un número: 127 son 7 medallas | ✅ |
| Especies con las que se ganó cada gimnasio | 5.ª ✅, 6.ª 📄 | ✅ |
| Nombre del rival | 1.ª, 2.ª, Rojo Fuego/Verde Hoja, 4.ª, Negro 2/Blanco 2, Let's Go, DBPR | ✅ 4.ª y N2 |
| Fecha de inicio de la aventura | 4.ª, 5.ª, 6.ª, 7.ª, Espada/Escudo, DBPR, Arceus, E/P, Z-A | ✅ salvo 6.ª y lo posterior a Espada |
| Fecha de la primera victoria en la Liga | 4.ª a 7.ª | ✅ 4.ª y N2 |
| Último guardado según el juego | 5.ª en adelante | ✅ 5.ª, 7.ª, Espada |
| Cumpleaños del jugador | 5.ª, E/P, Z-A | ✅ 5.ª |
| Posición y mapa actual | 3.ª en adelante | ✅ (ver límites) |
| Fichas, PB, puntos de Liga, vatios, coronas... | Según el juego | ✅ / 📄 |
| Inicial elegido | Variable de evento en 2.ª a 7.ª; campo propio en 1.ª, Let's Go y DBPR | ✅ 3.ª a 7.ª |
| Opciones del juego (texto, sonido, estilo de combate) | Casi todas | ✅ |
| Ropa y aspecto | 6.ª en adelante, como códigos numéricos | ✅ |

### Pokédex completa, especie por especie

- Visto y capturado por especie en todas las generaciones ✅.
- En 4.ª a 7.ª: formas, sexos, variocolores vistos e idiomas registrados.
- Rubí Omega/Zafiro Alfa: veces vista y obtenida. Espada/Escudo: veces combatida y Gigamax.
- Let's Go: cuántas has capturado de cada una y récords de tamaño.
- Leyendas: Arceus: nivel de investigación y progreso de cada tarea.

### Mochila ✅

Todos los bolsillos con nombre en español y cantidad. También existe la marca de «nuevo» y «favorito» en los juegos
modernos. Es uno de los datos más completos y fiables.

### Salón de la Fama

- 1.ª, 3.ª, 4.ª, 6.ª y 7.ª guardan los equipos campeones. 1.ª, 3.ª, 4.ª y 6.ª con mote
  y nivel; 4.ª y 6.ª además con la fecha.
- ✅ Platino: se recuperaron las dos victorias, con su fecha y los seis miembros de cada equipo. PKHeX tiene la
  estructura (`Dendou4`), pero no la conecta a la partida: hay que localizar el bloque. En Platino empieza en
  `0x20000` (y su copia en `0x60000`), y se reconoce por el tamaño `0x2AB0` en su pie. En Diamante/Perla y HG/SS
  hay que buscarlo igual.
- 7.ª guarda solo las especies del primer equipo campeón y del último.

### Estadísticas de juego

- 3.ª ✅: pasos, combates salvajes y contra entrenadores, capturas, huevos, evoluciones, visitas al Centro Pokémon,
  combates en línea, concursos, veces que viste la tele... Etiquetas fiables.
- 7.ª ✅ y Espada/Escudo ✅: etiquetas de PKHeX (en inglés).
- 6.ª y DBPR 📄.
- 4.ª: se leen los números, pero PKHeX **no** trae qué significa cada uno.
- 5.ª: las etiquetas de PKHeX **no son fiables**. En dos partidas, los primeros 15 valores van desplazados: el total
  de combates (435) es la suma de los dos siguientes (233 + 202), y PKHeX lo llama «veces en bici». Los pasos están
  en el campo que llama `Revision`. A partir del 20 sí cuadran.

### Historia y mundo

- **Eventos** con etiqueta: legendarios capturados o perdidos, regalos pendientes, objetos ocultos, revanchas,
  ciudades a las que puedes volar, entrenadores derrotados. ✅ 3.ª a 7.ª.
  La traducción al español es completa en 4.ª a 7.ª, pero en Esmeralda, RF/VH y Rubí/Zafiro buena parte sigue en inglés.
- **Guardería:** criaturas, pasos y si hay huevo esperando ✅.
- **Legendarios errantes**, brotes masivos, árboles de miel, Safari.
- **Regalos misteriosos** recibidos, con su título ✅.
- **Cartas** con autor y mensaje ✅. **Fondos** de cada caja ✅.
- Bases secretas (3.ª y 6.ª), Frente Batalla, Metro Batalla, Torre, Mansión y Árbol de Combate.
- **Propio de cada juego:** Subsuelo, Pokéreloj y sellos (Sinnoh); Pokéathlon, bonguris y Pokéwalker (HG/SS); medallas
  coleccionables, Galería Unión, Pokéwood y torneo PWT (N2/B2) ✅; Festi Plaza, Poké Resort y células de Zygarde (7.ª);
  Tarjeta de Liga e incursiones (Espada/Escudo); teraincursiones (E/P); donuts e hiperespacio (Z-A).

### Imágenes y audio guardados dentro

- 6.ª: una foto JPEG. E/P y Z-A: foto de perfil e icono. 📄
- 4.ª y 5.ª: grabación de voz de Chatot. 4.ª: dibujo del Pokéreloj. 5.ª: fondos del C-Gear y de la Pokédex. 📄

Son del propio jugador, así que se pueden mostrar sin incluir arte ajeno en la app.

## 3. Lo que falta de cada criatura

**Guardado en la criatura**

- PP actuales y PP extra de cada movimiento, PS actuales, estado, experiencia.
- Poké Ball, fecha de captura, fecha y lugar del huevo, juego e idioma de origen, encuentro predestinado.
- Cintas y marcas (nombres en español), Pokérus, marcas de caja.
- Estadísticas de concurso y brillo (3.ª a 7.ª y DBPR).
- Entrenador actual, recuerdos, afecto y países visitados (6.ª en adelante).
- Superentrenamiento y entrenamiento extremo, sociabilidad, saciedad.
- Movimientos para recordar (6.ª en adelante), DT y MT aprendidos (8.ª y 9.ª).
- Nivel Dinamax y Gigamax, teratipo, tamaño, alfa, nivel de esfuerzo, rastreador de HOME.

**Calculable sin conexión con las tablas de PKHeX**

- Experiencia hasta el siguiente nivel y barra de progreso.
- Potencial de IV, frase característica, tipo de Poder Oculto, tipo/poder/PP de movimientos, estadísticas base.
- A qué evoluciona y cómo. Qué movimientos aprende y cuándo.
- Tipo de encuentro del que procede y legalidad con sus motivos en español.

**Colección completa** (todas las partidas y el banco juntos)

- Qué especies tienes, en qué juego están, cuáles faltan y cuáles están repetidas.
- Variocolores, criaturas de otros entrenadores, origen por juego, objetos equipados, huevos, Pokérus.

## 4. Límites y trampas encontradas

1. **Baya Zreza sin nombre (fallo actual).** En 4.ª, PKHeX devuelve vacío el nombre en español del objeto 149. La app
   enseña «Ninguno» si una criatura la lleva. Es el único objeto afectado de las nueve combinaciones comprobadas.
   Solución: usar la lista general cuando el nombre esté vacío.
2. **PKHeX puede cerrar la app.** Pedir un récord fuera de rango en 6.ª u 8.ª ejecuta `Trace.Fail`, que mata el
   proceso. La lista de etiquetas de Espada/Escudo se sale del rango real (50). Hay que respetar el límite y ejecutar
   `Trace.Listeners.Clear()` al iniciar; comprobado en PC que con eso no se cierra.
3. **Falsos «ilegal».** Una criatura original de un emulador de 3DS sale ilegal si la región de la consola no
   corresponde al país. Conviene explicarlo en vez de mostrar solo «ilegal».
4. **No hay tabla de mapa → nombre.** Los números de mapa de 4.ª se pueden traducir con los proyectos `pret`
   (comprobado un caso de Platino). Para 5.ª en adelante no he buscado fuente.
5. **Fechas dudosas.** Salen del reloj del emulador. En Espada hay una fecha de «Salón de la Fama» a los 30 segundos
   de partida: no prueba que se haya ganado la Liga.
6. **Valores sin estrenar.** 255, 65535 y -1 suelen significar «sin datos» (tarjeta de Espada).
7. **Récords de 4.ª y 5.ª.** Leerlos los descifra dentro de la partida abierta, y en 4.ª cada acceso a la propiedad
   crea otro lector que invierte el cifrado. Hay que usar una sola instancia y nunca guardar desde esa copia.
8. **No hay** ruta recorrida, historial por sesiones ni lista de capturas liberadas. Eso solo se puede reconstruir
   comparando las copias de seguridad que ya guarda la app.

## 5. Propuestas, por orden recomendado

| # | Propuesta | Qué aporta | Dificultad |
|---|---|---|---|
| 0 | Corregir la Baya Zreza y proteger frente a `Trace.Fail` | Fiabilidad | Baja |
| 1 | **Tarjeta de entrenador** en la pantalla superior: medallas, Pokédex en %, inicio, Liga, último guardado, rival, inicial | Cada partida se reconoce de un vistazo | Baja |
| 2 | **Ficha de criatura ampliada:** Ball, fecha, origen, PP, tipo de movimiento, experiencia, cintas, evolución | La pantalla que más se usa | Baja-media |
| 3 | **Transferencia más lista:** avisar antes de qué se pierde (objeto, movimientos, cintas) y si completa la Pokédex de destino | Mejora la función principal | Media |
| 4 | **Colección global:** Pokédex de todas las partidas y el banco, con lo que falta, repetidos y en qué juego está cada una | Lo que ningún juego ofrece por sí solo | Media |
| 5 | **Buscador y filtros** en cajas y banco: tipo, variocolor, Ball, IV, origen, repetidas | Útil con cientos de criaturas | Media |
| 6 | **Mochila** en modo lectura | Datos ya completos | Baja |
| 7 | **Salón de la Fama** con equipos y fechas en la pantalla superior | Muy vistoso | Media |
| 8 | **Diario:** comparar copias y contar qué cambió (capturas, niveles, medallas) | Hace útiles las copias | Media |
| 9 | **Estadísticas**, guardería con aviso de huevo, regalos y cartas | Curiosidades con encanto | Media |
| 10 | Pendientes: legendarios, regalos y objetos ocultos por recoger | Guía de la partida. Con aviso de destripes | Media-alta |

### Aspecto

- Color de acento y fondo distinto por generación o región, siempre con arte propio.
- Medallas, Balls y cintas dibujadas por nosotros: las imágenes de PKHeX son arte de Nintendo.
- Mostrar solo las secciones con datos: una partida nueva no debe parecer rota.

### Cómo encajarlo sin perder velocidad

- Añadir una lectura por secciones (`details(data, sección)`) en lugar de ampliar `inspect`.
- Guardar en la base de datos solo el resumen de la tarjeta; el inicio seguiría sin cargar PKHeX.
- Calcular la legalidad al pedirla. 268 criaturas tardaron 0,14 s en el PC; en la Thor está sin medir.
- Todo en modo lectura al principio. Editar mochila, medallas o eventos tiene más riesgo y debería ir al modo avanzado.
