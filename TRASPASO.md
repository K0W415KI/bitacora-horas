# Traspaso

Fecha: 28 de diciembre de 2026. Alcanza con este archivo, PLAN.md y docs/ para seguir.

## Qué se pidió

El dueño del repo autorizó crear un repo **privado** en su cuenta y programar **la app mínima de la prueba de conexión**: comprobar en dos teléfonos Android reales si los datos pasan por Bluetooth, WiFi e internet. Lo demás del plan depende de ese resultado.

No está autorizado: hacer el repo público, tocar otros repos, abrir cuentas ni publicar en Google Play.

Reglas fijas del dueño: sin servidor propio; sin WhatsApp; sin un teléfono extra en la casa; ningún nombre ni valor fijo; pensada para que la use cualquiera, sin conocimientos técnicos. En el repo, las pruebas y los commits no van datos reales de personas ni de recibos. La interfaz va en español rioplatense.

## Estado

| Parte | Estado |
|---|---|
| `nucleo/`: vínculo, cifrado, firma, buzón, red local, conexión directa, registro, resumen, paquete del encuentro y calendario de rondas | Compila. **Pasan sus 13 pruebas** en computadora |
| Módulo Android `prueba/`: pantalla, Bluetooth, servicio de la jornada, tareas en segundo plano, pruebas de buzón e internet directo | Compila. Lint: 0 errores. **Pasan 5 pruebas** en un Android simulado (Robolectric): primer uso de cada papel, resumen y compartir, aviso fijo de la jornada, y una que guarda imágenes en `docs/pantallas/prueba/`. Tampoco tiene scroll: se mide igual que la app |
| `calculo/`: cálculo del mes, controles de la escala y libro de registros (etapa 2 del plan) | Compila. **Pasan sus 7 pruebas**. Da lo mismo que el prototipo, al centavo, en 300 meses inventados y 27 controles de escala |
| `calculo/Cuaderno.kt`: lo que puede hacer quien trabaja (llegar, irse, volver, corregir, día olvidado, «no me acuerdo», deshacer) | **Pasan 7 pruebas más** (14 en el módulo) |
| `app/`: la app, por ahora solo la pantalla de quien trabaja (etapa 3). Guarda en el teléfono, no se conecta con nada | Compila. Lint: 0 errores. **Pasan 11 pruebas** en Android simulado: las siete tareas tocando la pantalla, con la comprobación de que nada necesita scroll, y una que guarda imágenes en `docs/pantallas/` |
| APK de prueba | Se genera: `prueba/build/outputs/apk/debug/prueba-debug.apk` (1,5 MB) |
| `docs/PRUEBA.md`: pasos para instalar y hacer la prueba | Escrito |

**Nada se probó en teléfonos físicos ni contra los servidores del buzón.** El Android simulado de las pruebas (Robolectric) no tiene Bluetooth, WiFi ni internet.

### Lo que sí se probó en un emulador (29/12)

Android 11 completo, emulado por software porque la máquina no tiene aceleración (arranca en unos 5 minutos y a veces avisa «System UI isn't responding»; se toca «Wait»).

- **App:** alta con los dos nombres, «Llegué», «Me voy», «Mi mes», cambio a modo oscuro con lo anotado intacto. Sin cierres inesperados.
- **App de prueba, envía:** el servicio queda en primer plano con el aviso «Estás trabajando» y el botón «Me voy»; al irse el aviso pasa a «Te fuiste». Sin cierres.
- **Camino de WiFi, de punta a punta:** con `adb forward`, la computadora hizo de teléfono que recibe (`ContraTelefonoTest`): la app entregó el paquete cifrado, no le contestó a otro código y anotó la confirmación.
- **Buzón:** desde ese entorno no se llega a los servidores. Sirvió para ver el camino de falla: quedó anotado «no conectó con ningún servidor».
- **App de prueba, recibe:** rechaza un código mal escrito, y con los permisos dados la búsqueda por Bluetooth queda armada y la tarea de 15 minutos, programada.
- **Defecto encontrado y corregido:** los botones de abajo quedaban en parte detrás de la barra de navegación. Robolectric no lo mostraba. Ahora `Kit.pantalla()` aplica a mano los márgenes de las barras, el recorte y el teclado.

Lo que el emulador no puede contestar: si el Bluetooth entre dos teléfonos despierta la app con la pantalla apagada, la batería, el internet directo y el buzón real. Y Android 15, donde el borde a borde es obligatorio: se probó en Android 11.

Para repetirlo: `sdkmanager "emulator" "system-images;android-30;default;x86_64"`, crear el AVD con `avdmanager` y arrancar con `ANDROID_I_WANT_MY_TCG=yes emulator -avd <nombre> -no-window -accel off -gpu swiftshader_indirect`. La imagen `aosp_atd` no sirve para mirar: no dibuja la pantalla ni tiene barras.

## Comandos

```
sh gradlew :nucleo:test :calculo:test :prueba:testDebugUnitTest :app:testDebugUnitTest   # 14 + 14 + 6 + 14 pruebas (una del núcleo se saltea si no hay un teléfono conectado)
sh gradlew :prueba:assembleDebug :app:assembleDebug  # deja prueba/build/outputs/apk/debug/prueba-debug.apk y app/build/outputs/apk/debug/app-debug.apk
sh gradlew :prueba:lintDebug
node docs/prueba-calculo.js
node docs/casos-calculo.js                           # rehace calculo/src/test/resources/casos.json desde el prototipo
```

Versiones: Gradle 8.14.9, JDK 21 (salida para Java 8), Kotlin 2.1.21, complemento de Android 8.11.1, compileSdk 35, OkHttp 4.12.0, org.json 20240303 (en el teléfono la trae Android), Robolectric 4.14.1 solo para pruebas.

**Entorno en la nube:**

- Maven Central contesta 429 (demasiados pedidos) muy seguido, y un 429 hace que Gradle deje de buscar en los demás repositorios. Por eso `settings.gradle.kts` pone primero el repositorio de Google (solo para sus grupos) y el espejo de Maven Central que mantiene Google (`maven-central.storage-download.googleapis.com`). Robolectric baja su Android simulado del mismo espejo.
- `dl.google.com` ya está permitido en el entorno Default. El SDK se instala con `sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"`, y `local.properties` (no va al repo) lleva `sdk.dir=` con esa carpeta.
- `prueba/prueba.keystore` es una clave **solo para pruebas** (contraseña `android`), guardada en el repo para que una versión nueva se instale encima de la anterior. La app definitiva se firma con otra, que no va al repo.
- `android.useAndroidX=true` está solo porque lo piden las bibliotecas de prueba. La app no usa AndroidX.

## Qué hay en `prueba/`

Paquete `bitacora.prueba`, minSdk 26, targetSdk 35, sin servicios de Google ni bibliotecas de interfaz.

- `MainActivity.kt`: elegir papel, código, aceptar el buzón y la pantalla de cada teléfono. Sin scroll: la principal tiene lo de todos los días, y «Otras pruebas» y «Resumen» son hojas aparte. El resumen es un renglón por camino; tocarlo muestra el detalle. Los textos de estado ocupan el lugar que queda y se cortan si no entran, con lo más urgente primero.
- `Jornada.kt`: servicio en primer plano `connectedDevice`. «Llegué» lo inicia; «Me voy» deja un aviso en el buzón y sigue 5 minutos. Se cierra solo a las 14 horas.
- `Ble.kt`: `Periferico` (anuncio y GATT del que envía) y `Central` (conecta, lee el paquete, escribe el acuse).
- `Recepcion.kt`: `Escaneo` con `PendingIntent` y filtro por UUID, en dos variantes (normal y por tandas de 10 s); `Receptor`; `Encuentro` (Bluetooth y después WiFi); `Tarea` cada 15 minutos con `JobScheduler`; permisos.
- `Red.kt`: tipo de red, direcciones propias, STUN y DNS-SD (`_bitacora._tcp`).
- `Buzones.kt`: aviso de salida, lectura con la app cerrada y la prueba de 20 envíos.
- `Directa.kt`: prueba de internet directo. Los teléfonos acuerdan por el buzón la ronda inicial; cada ronda dura 30 s (10 para pasarse direcciones, 20 de sondas). Rondas pares: dirección guardada; impares: recién pasada.
- `Estado.kt`: preferencias y registro. Las direcciones del otro teléfono se guardan en preferencias, nunca en el registro.

Decisiones de esta etapa que conviene revisar al compilar y probar:

- Tras un encuentro por Bluetooth, la búsqueda se corta 10 minutos (2 si falló).
- Una falla de WiFi se anota solo si el otro teléfono se acaba de ver por Bluetooth; si no, no encontrarlo puede ser que no esté.
- El teléfono que recibe atiende el Bluetooth dentro de `goAsync()` con un bloqueo de 45 s, sin servicio en primer plano.
- En Android 13 y posteriores se usa la devolución nueva de lectura GATT; en anteriores, la vieja.
- La lista de servidores del buzón y los de STUN siguen sin verificar: desde este entorno no se llega a ellos.

## Qué hay en `nucleo/`

- `Vinculo.kt`: de un código de 16 dígitos (14 al azar y 2 de control) salen la clave AES-GCM, el UUID de Bluetooth, el nombre en la red local y las claves del buzón. **Es solo para la prueba**, con datos inventados. La app definitiva intercambia claves propias con códigos QR.
- `Bip340.kt`: firma Schnorr para Nostr, hecha a mano. No es de tiempo constante. La app definitiva necesita una biblioteca auditada.
- `Buzon.kt`: cinco servidores públicos de Nostr a la vez, tipo 1059, tamaño fijo, vencimiento, e identificación NIP-42 si la piden. La lista de servidores **no está verificada**: la prueba tiene que decir cuáles aceptan.
- `Lan.kt`: intercambio por TCP en la red de la casa.
- `Directo.kt`: sondas UDP simultáneas, rondas de 20 s con puerto distinto en cada una, y consulta STUN de la IPv4 externa.
- `Registro.kt`: una línea por intento (camino, hora, resultado, demora, si llegó sin abrir la app, si la pantalla estaba apagada) y el resumen en palabras simples. No guarda direcciones IP.

## Qué hay en `calculo/`

Kotlin puro, sin Android. Todavía no lo usa ninguna pantalla.

- `Calculo.kt`: `liquidar()` y sus piezas, copiadas paso a paso del prototipo y en el mismo orden de operaciones, con números `Double` como allá. Así da lo mismo al centavo.
- `Escala.kt`: `controlar()` (los controles contra una lectura equivocada), mínimo, valor sugerido y `decidir()`, que es la única puerta por la que el valor cambia solo. Nunca lo baja.
- `Libro.kt`: el registro que solo crece. Una corrección o un borrado son asientos nuevos, cada uno con la huella SHA-256 del anterior. La copia del otro teléfono acepta un asiento solo si encadena. El campo `firma` queda vacío hasta la etapa de vinculación.

Pendiente de esta etapa, para cuando se junten las piezas:

- El plan dice «con octubre y noviembre como pruebas». Esos meses son recibos reales y no van al repo: el contraste se hizo con casos inventados. Quien tenga los recibos puede cargarlos en el prototipo y comparar a mano.
- Una escala repetida (la del mes anterior presentada como la nueva) pasa los controles si el mes declarado coincide. El control del mes depende de leer bien el mes del PDF.
- Cada envío tiene que llevar completos el mes en curso y el anterior: falta definir cómo la copia verifica un tramo del libro sin tener el principio.

## Qué hay en `ui/`

Biblioteca Android con las piezas de pantalla que comparten las dos apps, para que se vean iguales.

- `Kit.kt`: paleta del prototipo en dos juegos, claro y oscuro, que sigue al teléfono (la pared, la puerta y el amarillo no cambian; `TareasTest` comprueba el contraste de los dos), letra Rubik (la del prototipo; va en `assets/`, con su licencia abierta en `ui/LICENCIA-Rubik-OFL.txt`), botones redondeados con onda al tocar (principal, tonal, peligro), tarjetas, etiquetas de estado, renglones que se tocan enteros y `pantalla()`, que arma cada pantalla sin scroll y pinta lo que queda detrás de las barras del sistema.
- `PuertaView.kt`: la puerta, que se abre y se cierra animada. Vibra al tocarla.
- Las acciones de cada hoja van abajo, al alcance del pulgar; «Volver» siempre es el último botón.
- `Kit.animaciones = false` en las pruebas, para que nada quede a medio mover.

## Qué hay en `app/`

Paquete `bitacora.app`, sin permisos y sin bibliotecas de interfaz. El identificador `bitacora.horas` es provisorio: no se puede cambiar después de publicar, así que el dueño lo tiene que confirmar antes.

- `MainActivity.kt`: la pantalla principal tiene solo la puerta («Llegué» / «Me voy»), una franja de estado con deshacer, una franja amarilla de un renglón cuando falta una salida, y dos accesos: «Mi mes» y «Ayuda». Lo demás va en hojas que ocupan toda la pantalla y siempre tienen «Volver».
- **Regla de diseño del dueño: si una pantalla tiene scroll, está mal.** No hay ninguna vista con scroll. «Mi mes» se ve de a una semana; la hora se elige sin teclado (sugeridas y botones ± 5 min y ± 1 h); los días para anotar van de a dos por renglón. `TareasTest` mide cada pantalla después de cada toque en un teléfono chico (360 x 640 dp) y falla si no entra. Toda pantalla nueva tiene que pasar por esa comprobación.
- `Datos.kt`: nombres (ninguno viene puesto) y el libro, en un archivo del teléfono. `Reloj` se puede reemplazar en las pruebas.

Lo que esta pantalla todavía no tiene, porque depende de etapas siguientes:

- El aviso fijo «Estás trabajando» y el envío: van con la etapa 4. Hoy el texto dice «Cuando los dos teléfonos estén vinculados, le va a llegar solo».
- El monto estimado, los feriados, los días habituales y la pregunta «no anotaste nada, ¿trabajaste?»: dependen de lo que configura quien paga (etapa 5). «Fue feriado» se ofrece siempre.
- Varias casas.
- El criterio del plan, «resuelve sola seis de siete tareas», es con una persona real. Las pruebas automáticas solo confirman que cada tarea se puede hacer.

## Qué falta

1. La prueba de conexión en los dos teléfonos reales, con [docs/PRUEBA.md](docs/PRUEBA.md). La hace el dueño. **La etapa 4 espera ese resultado**: se programa con los caminos que pasen.
2. La prueba de la pantalla de quien trabaja con una persona, con `app-debug.apk`.
3. Etapa 4: vinculación con QR, firma y cifrado definitivos, y envío. Etapa 5: pantalla de quien paga, ajustes y actualización automática.

## Riesgos que la prueba tiene que contestar

- **Escaneo con la pantalla apagada.** En un foro de Nordic, un desarrollador cuenta que en un Xiaomi 12T y un OnePlus con Android 15 el escaneo con `PendingIntent` se frenó al apagar la pantalla, y que con `reportDelay` de 10 s volvió a funcionar, con demoras de hasta 5 minutos. Conviene probar las dos variantes y anotar cuál despertó la app.
- **Red en reposo.** Android corta la red de las apps en Doze. Un servicio en primer plano queda exento; el teléfono que recibe no tiene uno.
- **Dirección guardada.** Para saber la IPv4 externa hay que consultar un servidor público (STUN), que ve esa dirección. Con la IP compartida de las operadoras es probable que la dirección guardada casi no sirva. Si solo conecta con la dirección recién pasada por el buzón, el camino directo aporta poco: el buzón ya entregaba los datos.

## Decisiones tomadas

- **Orden de los caminos:** WiFi, Bluetooth, internet directo, buzón cifrado. Respaldo: código en pantalla.
- **Bluetooth propio y no Nearby de Google:** Nearby depende de los servicios de Google Play y pide aceptar cada conexión.
- **Buzón encendido de inicio**, pero cada persona lo acepta en su teléfono después de leer qué ven los servidores, y puede apagarlo.
- **iroh, libp2p y Tor quedaron afuera:** suman un tercero o batería, e igual exigen que los dos teléfonos estén conectados a la vez.
- **El prototipo y el plan son la referencia** para la app completa. El valor hora sale de la escala mensual de ARCA, con controles que se pueden leer en `controlar()` dentro del prototipo.

## Abierto

- Redondeo inicial: sugerida la media hora más cercana.
- Si antigüedad y viáticos se aplican sobre el recargo de feriado.
- Si Google Play exige declarar la app como herramienta de supervisión de empleados.
