# Desarrollo

Cómo está organizado SaveDex y cómo compilarlo.

## Módulos

| Módulo | Contenido |
|---|---|
| `:app` | Interfaz en Compose, dos pantallas, mando, sonido e imágenes |
| `:core-domain` | Modelos y casos de uso en Kotlin puro, sin dependencias de Android |
| `:core-data` | Room, acceso a archivos, búsqueda de partidas, copias automáticas, ZIP y nube |
| `:core-pkhex-bridge` | Lado Kotlin del puente con PKHeX.Core y las librerías nativas ya compiladas |
| [`dotnet-bridge/`](../dotnet-bridge/README.md) | Código C# de esas librerías, con sus pruebas |
| [`tools/audio/`](../tools/audio/README.md) | Sintetizador que genera la música y los sonidos |
| `tools/fonts/` | Recorta las tipografías de japonés, coreano y chino |

Los textos se escriben en español en el código y se traducen en `app/src/main/assets/i18n/<idioma>.tsv`; un test avisa si
falta alguno. Los `terms-<idioma>.tsv` son los nombres de los juegos y los genera `dotnet-bridge/TermsGen`.

## Compilar

Hace falta JDK 17 o posterior y el SDK de Android (`compileSdk` 37). .NET solo se necesita para rehacer las librerías
nativas.

```bash
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest :core-domain:test
```

`-Psavedex.idSuffix=.prueba` genera una copia que se instala junto a la app normal, con sus propios datos: útil para
probar sin tocar tu biblioteca.

## Publicar

Para firmar `release` con tu clave, crea `keystore.properties` en la raíz (git lo ignora):

```properties
storeFile=ruta/a/tu.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Sin ese archivo se firma con la clave de depuración, que solo sirve para probar. Guarda bien la clave: sin ella no se
pueden publicar actualizaciones de la misma app. Android tampoco deja pasar de una versión firmada con una clave a otra
firmada con otra distinta sin desinstalar: guarda antes un ZIP desde Ajustes.

Con `-Psavedex.abi=arm64-v8a` sale un APK solo para ARM de 29 MB en vez de 52 MB, el adecuado para consolas y móviles.
Hace falta un sistema de 64 bits: el puente con PKHeX no existe en 32.

Más documentación: [rendimiento](../PERFORMANCE.md) (en inglés), [qué se puede leer de una partida](DATOS_DE_PARTIDA.md)
y [el puente con PKHeX](../dotnet-bridge/README.md) (en inglés).
