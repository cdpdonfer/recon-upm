# Rebufo — carreras a dados para Android

Juego de carreras por turnos con dados para 1–4 jugadores (más bots), cada uno con su móvil
y **sin internet**: los móviles se conectan por Bluetooth/Wi-Fi con Nearby Connections.
También se puede jugar en un solo móvil pasándolo de mano en mano.

## Cómo conseguir la APK

1. En GitHub, pestaña **Actions** → workflow **Rebufo · APK Android** → última ejecución.
2. Descarga el artefacto `rebufo-apk` (un zip con `app-release.apk`, ~1,5 MB).
3. Pásalo a cada móvil e instálalo (hay que permitir «instalar apps de origen desconocido»).
4. Requiere Android 7.0+. El multijugador necesita Google Play Services.

Mientras no haya clave de subida configurada, cada compilación se firma con una clave de
pruebas distinta: para instalar una versión nueva encima hay que desinstalar la anterior.
Para publicar en Google Play, sigue [docs/google-play.md](docs/google-play.md).

## Modos de juego

- **Carrera rápida**: un circuito, contra bots (Fácil, Normal, Difícil) o pasándoos el móvil.
- **Campeonato**: los 4 circuitos seguidos con puntos 25-18-15-12-10-8.
- **Crear sala / Unirse**: multijugador con varios móviles.
- La carrera en curso se guarda sola: si Android cierra la app, aparece «Continuar carrera».

## Jugar en red local

- Todos con Bluetooth y Wi-Fi activados (no hace falta estar en la misma red Wi-Fi).
- Un móvil pulsa **Crear sala**; los demás **Unirse a sala** y tocan la sala que aparece.
- El anfitrión elige circuito, vueltas, parrilla y bots, y pulsa **Empezar carrera**.
- El anfitrión ejecuta las reglas; los demás envían sus decisiones. Si un invitado se
  desconecta, un bot sigue con su coche. Si el anfitrión sale, la carrera termina.

## Estructura

- `engine/` — Kotlin puro: circuitos, reglas, IA de los bots y protocolo de red. Con tests.
- `app/` — App Android (Jetpack Compose): menús, pista táctil con zoom, red Nearby.

## Circuitos

Montecarlo, Madrid IFEMA, Silverstone y Jarama, con su trazado real (en el juego se usan
nombres geográficos, sin «GP» ni marcas de campeonatos):

- Mónaco, Madring y Silverstone: [f1-circuits](https://github.com/bacinger/f1-circuits)
  © 2019-2025 Tomislav Bacinger, licencia MIT.
- Jarama: © colaboradores de OpenStreetMap, licencia ODbL (vías 15732824 y 1558812389).

`tools/gen_circuits.py` proyecta la geometría, la gira para pantalla apaisada y genera
`RealCircuits.kt`. El decorado (mar y yates, gradas, boxes, grava, árboles, edificios) se
genera de forma determinista en `Scenery.kt` y se pinta una vez en `BoardRender.kt`.

## Añadir un circuito

En `engine/src/main/kotlin/com/rebufo/engine/Circuits.kt`: una lista de puntos en sentido de
carrera (el primero en la recta de meta), el número de casillas por vuelta y las curvas
(`CornerDef(nombre, puntoInicial, puntoFinal, paradas)`). Los tests comprueban que las curvas
no se solapan, que caben sus paradas y que los bots terminan la carrera.

## Desarrollo

```
./gradlew :engine:test          # sin SDK de Android
./gradlew :app:assembleDebug    # necesita ANDROID_HOME o local.properties
```

Escuderías y nombres son ficticios a propósito: las marcas oficiales de la F1 y de sus equipos
están registradas.
