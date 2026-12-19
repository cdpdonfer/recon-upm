# Publicar Rebufo en Google Play

Lista de lo que hay preparado y de lo que tienes que hacer tú en Play Console.

## 1. Lo que ya está hecho en el código

| Requisito | Estado |
|---|---|
| Target API 36 (obligatorio para apps nuevas desde el 31-08-2026) | Hecho (`targetSdk = 36`) |
| Formato AAB | GitHub Actions lo genera en cada cambio: artefacto `rebufo-aab-google-play` |
| Código optimizado con R8 | Hecho (APK de ~1,5 MB en vez de ~10 MB) |
| Páginas de memoria de 16 KB | No aplica: la app no lleva código nativo |
| Pantallas grandes en Android 16 | La app se declara juego (`appCategory="game"`), que está exento de forzar el giro |
| Pantalla completa (edge-to-edge) | Hecho: se ocultan las barras y se respeta el notch |
| Permisos mínimos | Ubicación solo hasta Android 12; Wi-Fi cercano marcado `neverForLocation` |
| Funciona sin Bluetooth/Wi-Fi | Hecho (`uses-feature required=false`): no excluye tablets ni Chromebooks |
| Marcas registradas | Escuderías ficticias; circuitos con nombre geográfico (Montecarlo, Silverstone, Madrid IFEMA, Jarama), sin «GP», «F1» ni «Fórmula 1» |

## 2. Clave de firma (una sola vez)

Google Play necesita que el AAB esté firmado con una **clave de subida** que guardas tú. Créala en tu ordenador:

```bash
keytool -genkeypair -v -keystore rebufo-upload.jks -alias rebufo -keyalg RSA -keysize 4096 -validity 10000
```

Guarda el archivo y las contraseñas en un lugar seguro: si los pierdes hay que pedir a Google que la cambie.

Luego, en GitHub → Settings → Secrets and variables → Actions, crea estos secretos:

| Secreto | Valor |
|---|---|
| `REBUFO_KEYSTORE_B64` | el resultado de `base64 -w0 rebufo-upload.jks` |
| `REBUFO_KEYSTORE_PASSWORD` | contraseña del almacén |
| `REBUFO_KEY_ALIAS` | `rebufo` |
| `REBUFO_KEY_PASSWORD` | contraseña de la clave |

A partir de ahí, el AAB que genera GitHub sale firmado para Play. Activa también **Play App Signing** al subir la primera versión (es lo que Play propone por defecto).

## 3. Cuenta de desarrollador

- Cuenta de Google Play Console (pago único de 25 USD) y verificación de identidad.
- **Cuentas personales creadas después del 13-11-2023:** antes de poder publicar en producción hay que hacer una **prueba cerrada con al menos 12 testers durante 14 días seguidos**. Las cuentas de organización están exentas.

## 4. Ficha de la tienda

**Nombre (máx. 30):** Rebufo: carreras a dados

**Descripción breve (máx. 80):**
Carreras de dados por turnos en circuitos reales. Solo o con amigos, sin internet.

**Descripción completa:**

> Elige marcha, tira el dado y frena a tiempo. **Rebufo** es un juego de carreras por turnos inspirado en los clásicos juegos de mesa de carreras, en trazados reales dibujados casilla a casilla.
>
> 🏁 **Cuatro circuitos reales**: el callejero de Montecarlo junto al puerto, el rapidísimo Silverstone, el nuevo trazado de Madrid IFEMA y el clásico Jarama.
>
> 🎲 **Fácil de aprender, difícil de dominar**: cada marcha tiene su dado. Las curvas exigen paradas. Pásate de frenada y pagarás en neumáticos… o harás un trompo.
>
> 🔧 **Gestiona tu coche**: neumáticos blandos, medios o duros, frenos, caja de cambios, motor, ERS, rebufo y paradas en boxes.
>
> 🏆 **Campeonato**: los cuatro Grandes Premios seguidos con puntos, contra bots de tres niveles.
>
> 📱 **Multijugador sin internet**: hasta 4 jugadores, cada uno con su móvil, por Bluetooth/Wi-Fi. O pasaos un solo móvil.
>
> ⭐ **Consejos para aprender**: la estrella te indica la marcha y la jugada que elegiría un piloto experto.
>
> Sin anuncios. Sin compras. Sin recogida de datos.
>
> Rebufo es un juego independiente, sin relación con ningún campeonato, escudería ni circuito oficial.

**Categoría:** Juegos → Juegos de mesa (alternativa: Carreras).
**Etiquetas sugeridas:** juego de mesa, carreras, por turnos, multijugador local, sin conexión.

**Material gráfico** (en `docs/play/`, generado con `./gradlew :app:recordPaparazziDebug`):

| Recurso | Archivo |
|---|---|
| Icono 512×512 | `icono-512.png` |
| Gráfico destacado 1024×500 | `grafico-destacado-1024x500.png` |
| Capturas de teléfono 1920×1080 | `captura-1Monaco.png` … `captura-4Championship.png` |

Recomendación: añade 2-3 capturas hechas en un móvil real (menú y multijugador), que convierten mejor que las generadas.

## 5. Formularios de Play Console

**Política de privacidad:** obligatoria. El texto está en `docs/privacidad.md`. Hay que publicarlo en una URL pública (por ejemplo GitHub Pages, Google Sites o una página de Claude compartida públicamente) y poner tu correo de contacto.

**Seguridad de los datos:**
- ¿Recoge o comparte datos de usuario? **No.** El nombre de piloto se queda en el móvil, y lo que se envía a móviles cercanos no pasa por ningún servidor del desarrollador; según la definición de Google, eso no cuenta como recogida de datos.
- Cifrado en tránsito: no aplica (no hay transmisión a servidores).
- Eliminación de datos: no aplica (no hay cuentas).

**Clasificación de contenido (IARC):** juego sin violencia, sin lenguaje malsonante, sin apuestas con dinero real, sin compras y sin interacción con desconocidos por internet (solo con dispositivos cercanos). Debería salir PEGI 3 / Para todos.

**Público objetivo:** recomiendo **13 años o más**. Marcar menores de 13 activa el programa Familias, con requisitos extra que no aportan nada a esta versión.

**Anuncios:** No. **Acceso a la app:** todo accesible sin cuenta.

**Declaración de permisos:** si Play pregunta por la ubicación, explica que solo se pide en Android 12 o anterior, porque el sistema la exige para buscar dispositivos Bluetooth cercanos con los que jugar, y que nunca se lee la ubicación.

## 6. Pasos para la primera publicación

1. Crea la app en Play Console (nombre, idioma por defecto español, juego, gratis).
2. Rellena los formularios del punto 5 y la ficha del punto 4.
3. Sube el AAB firmado a **Prueba cerrada**, añade a tus 12+ testers por correo y espera 14 días.
4. Pide acceso a producción, sube el mismo AAB (o uno nuevo con `versionCode` mayor) y envíalo a revisión.

Cada nueva versión necesita un `versionCode` mayor en `app/build.gradle.kts`.
