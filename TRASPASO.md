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
| Módulo Android `prueba/`: pantalla, Bluetooth, servicio de la jornada, tareas en segundo plano, pruebas de buzón e internet directo | Compila. Lint: 0 errores. **Pasan 4 pruebas** en un Android simulado (Robolectric): primer uso de cada papel, resumen y compartir, aviso fijo de la jornada |
| APK de prueba | Se genera: `prueba/build/outputs/apk/debug/prueba-debug.apk` (1,5 MB) |
| `docs/PRUEBA.md`: pasos para instalar y hacer la prueba | Escrito |

**Nada se probó en teléfonos ni contra servidores reales.** El Android simulado no tiene Bluetooth, WiFi ni internet: esas pruebas confirman que las pantallas y el servicio no se caen, no que los datos pasen. Eso lo contesta la prueba en los dos teléfonos.

## Comandos

```
sh gradlew :nucleo:test :prueba:testDebugUnitTest   # 13 + 4 pruebas
sh gradlew :prueba:assembleDebug                    # deja prueba/build/outputs/apk/debug/prueba-debug.apk
sh gradlew :prueba:lintDebug
node docs/prueba-calculo.js
```

Versiones: Gradle 8.14.9, JDK 21 (salida para Java 8), Kotlin 2.1.21, complemento de Android 8.11.1, compileSdk 35, OkHttp 4.12.0, org.json 20240303 (en el teléfono la trae Android), Robolectric 4.14.1 solo para pruebas.

**Entorno en la nube:**

- Maven Central contesta 429 (demasiados pedidos) muy seguido, y un 429 hace que Gradle deje de buscar en los demás repositorios. Por eso `settings.gradle.kts` pone primero el repositorio de Google (solo para sus grupos) y el espejo de Maven Central que mantiene Google (`maven-central.storage-download.googleapis.com`). Robolectric baja su Android simulado del mismo espejo.
- `dl.google.com` ya está permitido en el entorno Default. El SDK se instala con `sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"`, y `local.properties` (no va al repo) lleva `sdk.dir=` con esa carpeta.
- `prueba/prueba.keystore` es una clave **solo para pruebas** (contraseña `android`), guardada en el repo para que una versión nueva se instale encima de la anterior. La app definitiva se firma con otra, que no va al repo.
- `android.useAndroidX=true` está solo porque lo piden las bibliotecas de prueba. La app no usa AndroidX.

## Qué hay en `prueba/`

Paquete `bitacora.prueba`, minSdk 26, targetSdk 35, sin servicios de Google ni bibliotecas de interfaz.

- `MainActivity.kt`: elegir papel, código, aceptar el buzón, y la pantalla de cada teléfono con el resumen.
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

## Qué falta

1. La prueba en los dos teléfonos reales, con [docs/PRUEBA.md](docs/PRUEBA.md). La hace el dueño.
2. Con ese resultado, seguir con las etapas de PLAN.md en su orden: cálculo y registros, pantalla de quien trabaja, vinculación y envío, pantalla de quien paga.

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
