# Traspaso

Fecha: 29 de diciembre de 2026. Alcanza con este archivo, PLAN.md y docs/ para seguir.

Límites del dueño: el repo es privado y sigue privado; no tocar otros repos, abrir cuentas ni publicar en Google Play. Sin servidor propio; sin WhatsApp; sin un teléfono extra en la casa; ningún nombre ni valor fijo; pensada para que la use cualquiera, sin conocimientos técnicos. En el repo, las pruebas y los commits no van datos reales de personas ni de recibos. La interfaz va en español rioplatense. **Si una pantalla tiene scroll, está mal.**

## Estado

Las etapas 1 a 5 del plan y las varias casas y personas de la 7 están programadas. Sigue probarla en teléfonos reales y pulir.

| Módulo | Qué es | Pruebas |
|---|---|---|
| `calculo/` | Cálculo del mes, libro que solo crece, casa (configuración de quien paga), cierres, feriados, escala de ARCA y lector de su PDF. Sin Android | 26 |
| `nucleo/` | Los caminos: WiFi, buzón, internet directo, trozos para Bluetooth, y la firma del buzón. Sin Android | 16 |
| `enlace/` | Claves, códigos QR, sobres firmados y cifrados, y qué se mandan los dos teléfonos. Sin Android | 12 |
| `ui/` | Piezas de pantalla compartidas: colores, letra, botones, la puerta | |
| `app/` | **La app**, para los dos papeles | 26 |
| `prueba/` | La app mínima de la prueba de conexión (etapa 1) | 6 |

Tres de esas pruebas necesitan red, un teléfono o los PDF del año, y sin eso se saltean solas.

### Probado de verdad y no

- **Buzón, contra servidores públicos reales** (29/12, datos inventados): cinco de diez aceptaron y devolvieron todo, dos veces. Son los que quedaron en la lista. `BuzonRealTest` lo repite.
- **Escala de ARCA:** el lector entiende los doce PDF de 2026 y todos pasan los controles encadenados. `LectorEscalaTest`.
- **Emulador de Android 11:** ver más abajo.
- **Nada se probó en teléfonos físicos:** Bluetooth, cámara, pantalla apagada, batería, internet directo entre dos redes, ni Android 12 o posterior.

## Comandos

```
sh gradlew test                              # todas; las que necesitan red o un teléfono se saltean solas
sh gradlew :app:assembleDebug :prueba:assembleDebug
sh gradlew :app:lintDebug
node docs/casos-calculo.js                   # rehace los casos de contraste con el prototipo
BITACORA_BUZON="wss://nos.lol wss://nostr.mom" sh gradlew :enlace:test --tests '*BuzonReal*' -i
BITACORA_PDF=<carpeta con esc-01.pdf a esc-12.pdf> sh gradlew :calculo:test --tests '*LectorEscala*' -i
```

Versiones: Gradle 8.14.9, JDK 21 (salida para Java 8), Kotlin 2.1.21, complemento de Android 8.11.1, compileSdk 35, minSdk 26, OkHttp 4.12.0, Tink 1.24.0, secp256k1-kmp 0.19.0 (las siguientes piden un Kotlin más nuevo), ZXing 3.5.3, Robolectric 4.14.1 solo para pruebas.

**Entorno en la nube:** Maven Central contesta 429 seguido; por eso `settings.gradle.kts` usa primero el repositorio de Google y su espejo de Maven Central. El SDK se instala con `sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"` y `local.properties` (no va al repo) lleva `sdk.dir=`. Están permitidos `dl.google.com`, ARCA, ArgentinaDatos y los servidores del buzón.

`prueba/prueba.keystore` es una clave **solo para pruebas** (contraseña `android`), en el repo para que una versión nueva se instale encima de la anterior. La definitiva no va al repo: ver [docs/PUBLICAR.md](docs/PUBLICAR.md).

## Cómo funciona

**Vinculación.** En persona y una sola vez. Quien paga escanea primero el código de quien trabaja y contesta con el suyo, que lleva la huella del primero: así el segundo código no puede ser de otro encuentro. Cada teléfono tiene por vínculo una clave de firma ECDSA P-256 en Android Keystore, una de cifrado HPKE (X25519, Tink) y una del buzón. De los dos códigos sale además una clave común para encontrarse (nombre en la WiFi, servicio Bluetooth, sondas de internet).

**Mensajes** (`enlace/Nodo.kt`). Cada uno es completo: quien trabaja manda los asientos desde el mes anterior y además todo lo que el otro no confirmó, con la última huella firmada; quien paga manda la configuración entera. Todos dicen qué se recibió, así se sabe si falta algo. Un mensaje viejo o repetido no hace nada. Un libro que no encadena con el ya recibido se rechaza entero y se avisa.

**Cambio de teléfono.** Se vinculan de nuevo; el código dice si ese lado tiene copia y el nuevo la pide. Lo que ya se había anotado en el nuevo se vuelve a anotar encima.

**Caminos** (en `app/`):
- `Jornada.kt`: mientras se trabaja, aviso fijo, anuncio por WiFi y Bluetooth e intento directo cada tres minutos si hay algo sin entregar. Tras «Me voy» sigue siete minutos; si el directo no alcanzó, deja en el buzón.
- `Recepcion.kt`: quien paga busca por Bluetooth con la app cerrada; al encontrar prueba primero la WiFi. `Tarea`, cada 15 minutos, prueba WiFi y buzón (el buzón seguido solo si se espera algo).
- `Internet.kt`: buzón e internet directo. `Sincro.kt` une todo; `Pendiente` insiste cuando vuelve internet.
- `Alta.conCodigo`: pasar los datos con la cámara, en códigos que se muestran uno tras otro.

**Quien paga** (`calculo/Casa.kt`, `Cuentas`). Las reglas rigen por mes: un cambio vale desde este mes o el siguiente y no toca los anteriores. Un mes cerrado no se reabre; la diferencia pasa una sola vez al siguiente cierre. Un día sin datos se avisa, nunca cuenta como 0.

**Actualización** (`Actualizador.kt`). Una vez por día. La escala se aplica solo si pasa los controles; si no, pregunta. Nunca baja el valor sola, avisa a los dos y se puede volver atrás. Si pasaron varios meses sin leerla, el tope de aumento vale por cada mes. A los feriados trasladables se les aplica la regla de la Ley 27.399, porque la lista de un año futuro los trae en su fecha original.

**Pantallas.** `MainActivity` lleva de una a otra; `Alta`, `Trabaja`, `Paga` y `Ajustes` las dibujan con las piezas de `ui/Kit.kt`. Los números y las horas se cargan con teclado propio, para que nada quede tapado. Las pruebas de `app/` (`Base.sinScroll`) miden cada pantalla después de cada toque en un teléfono de 360 x 640 dp y fallan si no entra. Imágenes en `docs/pantallas/`. Los APK listos para instalar están en `entrega/`; hay que reemplazarlos cuando cambie la app.

## Qué falta

1. La prueba en los dos teléfonos reales. Conectados a una PC: [docs/PRUEBA-CON-PC.md](docs/PRUEBA-CON-PC.md). A mano: [docs/PRUEBA.md](docs/PRUEBA.md) para los caminos, y la app misma. Si internet directo conecta menos de la mitad de las veces, el plan dice sacarlo.
2. Un mes en paralelo con el papel (etapa 6).
3. Avisar si aparece una norma que modifica la ley del sector: está en el plan y **no está hecho**. No hay una fuente que una app pueda interpretar; habría que elegir cuál mirar.
4. Contraste con recibos reales de octubre y noviembre: no van al repo. Se puede hacer cargando los valores en la app.
5. Lo de [docs/PUBLICAR.md](docs/PUBLICAR.md).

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

## La prueba dentro de un teléfono

`app/src/androidTest/.../EnTelefono.kt` corre dentro de un Android, emulador o teléfono, y hace de los dos lados en uno. **Borra los datos de la app.** Los comandos están al principio del archivo.

En un emulador de Android 11 (29/12), todo bien: claves en el Keystore, Tink, la firma auditada, leer un código dibujado por la app, guardar y volver a leer, el aviso de la jornada, **encontrarse por la WiFi con el anuncio de Android y pasarse los datos**, la conexión directa contra sí mismo, el lector de ARCA y el PDF. Después, tocando la pantalla: alta de los dos papeles, la cámara abre, «Me voy», «Volví a entrar», y al abrir la app se sincroniza sola. El emulador no tiene Bluetooth entre dos aparatos ni salida a internet desde ese entorno.

Para el emulador: `sdkmanager "emulator" "system-images;android-30;default;x86_64"`, crear el AVD y arrancar con `ANDROID_I_WANT_MY_TCG=yes emulator -avd <nombre> -no-window -accel off -gpu swiftshader_indirect`. Sin aceleración es lento: a veces el sistema se reinicia al arrancar y hay que esperar a que vuelva. La WiFi puede necesitar `adb shell cmd wifi connect-network AndroidWifi open`.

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
