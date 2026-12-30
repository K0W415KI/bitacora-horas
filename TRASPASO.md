# Traspaso

Fecha: 29 de diciembre de 2026. Alcanza con este archivo, PLAN.md y docs/ para seguir.

Límites del dueño: el repo es público desde el 29/12 (lo decidió para que la app se actualice desde sus releases), así que nada personal puede entrar; no tocar otros repos, abrir cuentas ni publicar en Google Play. Sin servidor propio; sin WhatsApp; sin un teléfono extra en la casa; ningún nombre ni valor fijo; pensada para que la use cualquiera, sin conocimientos técnicos. En el repo, las pruebas y los commits no van datos reales de personas ni de recibos. La interfaz va en español rioplatense. **Si una pantalla tiene scroll, está mal.**

## Estado

Las etapas 1 a 5 del plan y las varias casas y personas de la 7 están programadas. Los caminos se midieron con la versión 0.3 en dos teléfonos reales el 29/12. La 0.5.2 sumó la actualización desde GitHub. La 0.6, del mismo día, suma el calendario, el tamaño de la letra, la pantalla principal a elección y las correcciones de un repaso de los dos papeles. La 0.7 es el rediseño «La puerta»: barra Hoy / Mes / Ajustes, un solo botón principal por pantalla y una escala de espacios en `Kit`; las pruebas fallan si algo que se toca queda a menos de 8 dp de lo demás. La 0.8 suma el recibo de sueldo y corrige el turno que pasa la medianoche. La 0.9 suma los primeros pasos acompañados, la entrada con huella o PIN y deja a mano sumar casas y personas, varias de cada lado. La 0.9.1 corrige lo que salió de un QA de punta a punta (ver «Defectos corregidos en la 0.9.1»). La 0.14 saca «Internet, directo». Sigue usarla en jornadas reales.

| Módulo | Qué es | Pruebas |
|---|---|---|
| `calculo/` | Cálculo del mes, libro que solo crece, casa (configuración de quien paga), cierres, feriados, escala de ARCA y lector de su PDF. Sin Android | 31 |
| `nucleo/` | Los caminos: WiFi, buzón, trozos para Bluetooth, y la firma del buzón. Sin Android | 10 |
| `enlace/` | Claves, códigos QR, sobres firmados y cifrados, y qué se mandan los dos teléfonos. Sin Android | 16 |
| `ui/` | Piezas de pantalla compartidas: colores, letra, botones, la puerta | |
| `app/` | **La app**, para los dos papeles y para la familia que solo mira | 107 |
| `prueba/` | La app mínima de la prueba de conexión (etapa 1) | 6 |

Tres de esas pruebas necesitan red, un teléfono o los PDF del año, y sin eso se saltean solas.

### Probado de verdad y no

- **Buzón, contra servidores públicos reales** (29/12, datos inventados): cinco de diez aceptaron y devolvieron todo, dos veces. Son los que quedaron en la lista. `BuzonRealTest` lo repite.
- **Escala de ARCA:** el lector entiende los doce PDF de 2026 y todos pasan los controles encadenados. `LectorEscalaTest`.
- **Emulador de Android 11:** ver más abajo.
- **Dos teléfonos reales** (29/12, datos inventados, conectados por cable): ver la tabla.
- **Emulador de Android 14** (0.8, datos inventados, con el reloj cambiado): turno de 21:10 a 02:06, con el aviso puesto toda la noche y la salida con un toque; y el recibo de un mes cerrado, guardado con el selector de archivos.
- **Emulador de Android 14** (0.9): primeros pasos hasta mostrar el código, PIN, cinco errores y espera, PIN olvidado, huella simulada buena y mala, y volver a los 20 y a los 70 segundos.
- **Emulador de Android 14** (0.9.1, datos inventados): los dos papeles vinculados en el mismo teléfono, de punta a punta: listas por papel, salida de «cambié de teléfono», jornada, paso de datos, feriado quitado, correcciones, cierre, recibo y cambio de valor con el mes cerrado. También `EnTelefono`.
- **PDF de las horas** guardado en el Motorola: bien.
- **Compartir con la familia** (0.11): `Familia.kt`. Quien paga tiene, además del vínculo con quien trabaja, uno por familiar (`COMPARTE`), donde hace de emisor de una copia (`Vinculo.alDia`). El familiar tiene un vínculo `MIRA`: rol RECIBE, pero `Datos.de` no lo cuenta y `configurar` no hace nada. `Nodo.familia` ignora todo lo que mande quien mira, salvo qué tiene. Va solo por el buzón, y respeta que quien trabaja o quien paga lo apaguen. `Datos.vinculos` no trae los `COMPARTE`; `Datos.todos`, sí. `FamiliaTest` recorre sola todas las pantallas de quien mira. Lo probó el dueño con teléfonos reales, con la 0.12.1 y los dos escaneos de entonces.
- **Vincular a un familiar con un solo escaneo** (0.13): `Pases.kt` y `enlace/Pase.kt`. El código es la dirección de descarga y, después de «#», el pase: la invitación de quien paga, el nombre del familiar y una clave de un solo uso. El teléfono que lo lee contesta con sus claves por el buzón, en una casilla que sale de esa clave. Vale la primera respuesta, y vence a los 15 minutos de dejar de mostrarlo. Lo que protege es no dejar que otro escanee la pantalla: quien lo haga antes que el familiar queda vinculado, y quien paga ve «Listo» sin que su familiar haya escaneado. En un emulador de Android 14, por el buzón real: 3 s para vincular y 12 s para los datos. **Falta con dos cámaras reales.** Los dos teléfonos necesitan la 0.13; lo ya vinculado sigue igual. El vínculo entre quien trabaja y quien paga no cambió: dos escaneos, y sirve sin internet.
- **Escala de ARCA en Android 14 y anteriores** (0.11): desde el 30/10/2026 el certificado de ARCA cuelga de la raíz Sectigo R46, que esos teléfonos pueden no tener, y la escala no bajaba. `res/xml/red.xml` la acepta solo para `arca.gob.ar`; la raíz se comparó con la del almacén de Mozilla.
- **Restablecer o borrar todo** (0.12), en «La app»: lo primero solo toca pantalla, letra y servidores; lo segundo usa `clearApplicationUserData` de Android, pide el PIN si hay y avisa si algo no está en el otro teléfono. Probado en el emulador de Android 14: quedan cero archivos.
- **PIN olvidado** (0.12.1): «Olvidé mi PIN» está al entrar y también en Ajustes (cambiar, dejar de pedirlo, borrar todo). Hay que desbloquear el teléfono para elegir otro; si no tiene bloqueo de pantalla, solo queda borrar todo. Probado en el emulador de Android 14.
- **Huella en un teléfono real** (Motorola, 0.9.1): bien, lo probó el dueño. También la actualización desde la app.
- **Falta probar en teléfonos reales** (0.9): los primeros pasos completos con las dos cámaras.
- **Falta medir:** batería, reposo largo sin cable, varias jornadas seguidas, y cerrar un mes y sacar su recibo en un teléfono real.

### Medido en dos teléfonos

Samsung A05 (Android 14) de quien trabaja y Motorola Edge 60 Fusion (Android 16) de quien paga. Cada camino solo, con los otros apagados. Es una medición por condición, no un promedio.

| Camino | Condición | Tardó |
|---|---|---|
| Vincular | Con las dos cámaras | Bien |
| WiFi | Al abrir la app de quien paga | 0,8 s |
| WiFi | App a la vista, sin tocar nada | 12,4 s (como mucho, un minuto) |
| WiFi | App cerrada y pantalla apagada | 3,1 s desde que corre la tarea, que Android corre cada 15 minutos. Se forzó; antes del arreglo no llegaba |
| Bluetooth | Al abrir la app | 4,9 s |
| Bluetooth | Las dos pantallas apagadas | 9,2 s |
| Bluetooth | Proceso cerrado y pantalla apagada, «Me voy» | 4,2 s |
| Bluetooth | Reposo profundo forzado | 3,5 s |
| Buzón | Quien paga en modo avión, app cerrada y pantalla apagada | «Me voy» quedó en el buzón a los 17 s; con internet, 10,5 s desde que corre la tarea (forzada) |
| Buzón | De quien paga a quien trabaja, app a la vista | 77 s |
| Internet directo (sacado en la 0.14) | Los dos en la misma WiFi | Conectó en la primera ronda |
| Internet directo (sacado en la 0.14) | Uno en datos móviles (IPv4 compartida de la operadora) y otro en WiFi, con direcciones recién pasadas | **0 de 6** |
| Código en pantalla | Los dos en modo avión | Llegó; no se midió el tiempo |

No se probó con los dos en datos móviles: el Samsung no tiene tarjeta.

### Sin «Internet, directo» (0.14, dos emuladores con Android 14, 30/12)

Las dos apps cerradas, las pantallas apagadas y Bluetooth apagado, por el buzón real. Falta repetirlo en los teléfonos.

| Quien trabaja | Quien paga | Resultado |
|---|---|---|
| 0.14 | 0.12.1 | El «Me voy» ya estaba en el buzón a los 26 s. El cambio de valor volvió bien |
| 0.12.1 | 0.14 | Llegó, pero la 0.12.1 primero insiste con el camino directo: puede tardar unos 3 minutos en dejarlo, como antes |
| 0.14, después de actualizar con datos | 0.14, después de actualizar con datos | Los datos se abren y siguen vinculados; el «Me voy» llegó en la primera lectura |
| 0.14 sin internet durante un minuto y medio | 0.12.1 | Salió solo: estaba en el buzón a los 27 s de volver la conexión |

Se forzó la lectura del otro teléfono. En la vida real, con la app cerrada, quien paga lee el buzón cada 15 minutos si espera algo y cada hora si no; eso no cambió.

### Lo que enseñó la prueba

- **Android 15 y posteriores cortan la red a una tarea de fondo que no declara que la usa** (`setRequiredNetworkType`). Sin eso, con la app cerrada no andaban WiFi, buzón ni internet, y no daba ningún error. Se ve en `dumpsys netpolicy`: `blocked=APP_BACKGROUND`.
- **Con la pantalla apagada, el Motorola no oye la búsqueda en la WiFi**, ni con `MulticastLock`. Por eso cada vínculo usa siempre el mismo puerto y quien paga llama primero a la última dirección.
- **El anuncio de Bluetooth cambia cuando hay algo nuevo.** Así la pausa después de un encuentro no hace perder un «Me voy».
- **En la jornada siempre se atiende por WiFi**, aunque ese camino esté apagado en Ajustes; si no, volver a prenderlo no llegaba al otro teléfono.
- **Una VPN dice que también es WiFi:** hay que pedir `NOT_VPN`.
- En Windows, `File.renameTo` no reemplaza: se usa `Files.move`.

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

`prueba/prueba.keystore` es una clave **solo para pruebas** (contraseña `android`), en el repo para que una versión nueva se instale encima de la anterior. La definitiva no va al repo: ver [docs/PUBLICAR.md](docs/PUBLICAR.md). El debug lleva la de pruebas y no se instala encima del release.

**Sacar una versión nueva.** Subir `versionCode` y `versionName`, compilar con `sh gradlew test :app:assembleRelease` en la PC que tiene la clave, renombrar el resultado a `bitacora-horas.apk`, copiarlo a `entrega/` y crear el release con la etiqueta `v` + `versionName` y ese archivo: `gh release create v0.5 entrega/bitacora-horas.apk`. El nombre del archivo y el de la etiqueta no pueden cambiar: la app los busca así.

**Cómo se actualiza la app** (`Version.kt`). Cada seis horas como mucho mira a qué etiqueta redirige `releases/latest`. Si es más nueva, llega un aviso y aparece «Hay una versión nueva» en la pantalla principal, después de lo que falta anotar. También se busca a mano en Ajustes, «La app», donde está la versión. La primera vez hay que dar el permiso de instalar. Baja siempre la última y abre el instalador de Android, que queda a la vista y termina con «Abrir»: instalando por dentro (`PackageInstaller`), la app se cerraba de golpe y parecía una falla. **No se instala sola**: se probó el 29/12 en los dos teléfonos y Google Play Protect abre un cartel con cada versión nueva, también con la pantalla apagada y aunque el otro teléfono ya la haya analizado. Google Play no permite esto: ver [docs/PUBLICAR.md](docs/PUBLICAR.md).

## Cómo funciona

**Vinculación.** En persona y una sola vez. Quien paga escanea primero el código de quien trabaja y contesta con el suyo, que lleva la huella del primero: así el segundo código no puede ser de otro encuentro. Cada teléfono tiene por vínculo una clave de firma ECDSA P-256 en Android Keystore, una de cifrado HPKE (X25519, Tink) y una del buzón. De los dos códigos sale además una clave común para encontrarse (nombre en la WiFi, servicio Bluetooth, pedido por la WiFi).

**Mensajes** (`enlace/Nodo.kt`). Cada uno es completo: quien trabaja manda los asientos desde el mes anterior y además todo lo que el otro no confirmó, con la última huella firmada; quien paga manda la configuración entera. Todos dicen qué se recibió, así se sabe si falta algo. Un mensaje viejo o repetido no hace nada. Un libro que no encadena con el ya recibido se rechaza entero y se avisa.

**Cambio de teléfono.** Se vinculan de nuevo; el código dice si ese lado tiene copia y el nuevo la pide. Lo que ya se había anotado en el nuevo se vuelve a anotar encima; si es el mismo teléfono, su libro queda como está. Los archivos no se copian a otro teléfono (`res/xml/sin_copia.xml`): sus claves no pueden salir del viejo. Si igual llegan sin las claves, quedan las horas y se vuelve a vincular.

**Vinculación a medias.** Quien paga escanea primero, así que puede quedar vinculado de un solo lado. `Vinculo.aMedias` lo recuerda hasta que llega el primer dato y la app ofrece mostrar el código otra vez.

**Caminos** (en `app/`):
- `Jornada.kt`: mientras se trabaja, aviso fijo, anuncio por WiFi y Bluetooth. Tras «Me voy» sigue siete minutos: cada 30 segundos mira si quedó algo sin entregar y lo deja en el buzón (el hilo «buzon»); sin internet, insiste. Pasados los siete minutos queda `Pendiente`.
- `Recepcion.kt`: quien paga busca por Bluetooth con la app cerrada; al encontrar prueba primero la última dirección en la WiFi. `Tarea`, cada 15 minutos, prueba WiFi y buzón (el buzón seguido solo si se espera algo); una segunda tarea, sin red, solo rearma el Bluetooth.
- `Internet.kt`: el buzón y sus servidores. `Sincro.kt` une todo; `Pendiente` insiste cuando vuelve internet.
- `Alta.conCodigo`: pasar los datos con la cámara, en códigos que se muestran uno tras otro.

**Quien paga** (`calculo/Casa.kt`, `Cuentas`). Las reglas rigen por mes: un cambio vale desde este mes o el siguiente y no toca los anteriores. «Cómo se calcula» muestra siempre lo que rige hoy. Al elegir «Desde enero», los pasos siguientes de esa misma pantalla usan esa fecha (`Ajustes.vista`); lo programado se ve, se cambia o se quita en «Cambia en enero». «Mes a mes» (`Historia.kt`), en Mes, muestra cada mes trabajado con lo que regía entonces, en los dos papeles. Un mes cerrado no se reabre; la diferencia pasa una sola vez al siguiente cierre. Un día sin datos se avisa, nunca cuenta como 0.

**Actualización** (`Actualizador.kt`). Una vez por día. La escala se aplica solo si pasa los controles; si no, pregunta. Nunca baja el valor sola, avisa a los dos y se puede volver atrás. Si pasaron varios meses sin leerla, el tope de aumento vale por cada mes. A los feriados trasladables se les aplica la regla de la Ley 27.399, porque la lista de un año futuro los trae en su fecha original.

**Pantallas.** `MainActivity` lleva de una a otra; `Alta`, `Trabaja`, `Paga` y `Ajustes` las dibujan con las piezas de `ui/Kit.kt`. Los números y las horas se cargan con teclado propio, para que nada quede tapado. Las pruebas de `app/` (`Base.sinScroll`) miden cada pantalla después de cada toque en un teléfono de 360 x 640 dp y fallan si no entra. También las repiten con la letra al máximo. Imágenes en `docs/pantallas/`. `RecorridoTest` toca al azar durante miles de pasos en cuatro armados (desde cero, quien trabaja, quien paga y varios de cada lado) y controla en cada uno que entre sin scroll, que no se mezclen los papeles, que haya salida y que «atrás» llegue al inicio. Si falla, dice la semilla y el camino. `QaTest` tiene una prueba por defecto encontrado.

**Una pantalla es de una sola persona.** `MainActivity.dibujado` guarda de quién es lo que se ve: si se eligió a otra mientras tanto, se vuelve a Hoy en vez de dejar una hoja vieja que actuaría sobre la equivocada.

**Primeros pasos** (`Pasos.kt`). Después de los nombres: la app en el otro teléfono (código con el enlace de descarga), vincular, permisos, días habituales si es quien paga, y huella o PIN. Lo hecho se deduce del estado, no se guarda por dónde iba; se puede dejar y se retoma desde «Vincular con…». Vale para cada casa o persona que se agrega.

**Varias casas y personas, de los dos lados.** Cada par es un `Vinculo` con claves, libro y cuenta propios: una persona puede trabajar en varias casas, una casa pagarle a varias personas, y un mismo teléfono hacer las dos cosas. Se cambia y se agrega tocando el nombre de arriba, o en Ajustes. Al escanear, `Alta.leido` frena si el código ya es de otro vínculo o si trae otro nombre. No contempla que dos personas paguen juntas por el mismo trabajo.

**Entrada con huella o PIN** (`Candado.kt`). Optativa y para toda la app. Se pide al abrir y tras más de un minuto afuera, en `Bloqueo`, una pantalla encima de `MainActivity`. Del PIN se guarda un resumen PBKDF2 con sal, cifrado con `Boveda`; a los cinco errores espera 30 segundos, y el doble con cada uno más. La huella la verifica Android (`BiometricPrompt`, desde Android 9). El PIN olvidado se cambia con el bloqueo del teléfono. Es una traba de entrada: no cifra el libro. «Me voy» en el aviso anda sin PIN.

**Pantalla principal a elección** (`Inicio.kt`). Cada uno elige en Ajustes, «Pantalla», qué va en el centro (la puerta o el total, o el calendario) y hasta tres datos; se guarda por papel y no viaja al otro teléfono. Lo opcional lleva la marca `Kit.OPCIONAL`: si no entra, `Kit.Columna` lo saca antes de achicar la letra, y así nunca hay scroll. El tamaño de la letra (`Letra`, en `LaApp.kt`) se multiplica por el del teléfono.

**Calendario** (`Trabaja.calendario`). El mismo para los dos papeles: oscuro es trabajado, suave es no trabajado, amarillo pide atención. Tocar un día lo abre.

**Noche.** Una salida que faltaba, si es de anoche y pasaron menos de 16 horas, se parte en dos días a medianoche (`Cuaderno.salirDeAnoche`). La primera parte se anota hasta las 23:59 y `Calculo` la cuenta hasta las 24. De madrugada la pantalla principal sigue en «Me voy» (`Trabaja.deNoche`), salvo que haya pasado mucho más que una jornada: ahí pregunta.

**Recibo de sueldo** (`Recibo.kt`, y `recibo` en `Paga.kt`). Solo quien paga y solo con el mes cerrado: Mes, «Recibo de sueldo». Una hoja A4 con original y duplicado, y en junio y diciembre también el del aguinaldo. Nombres completos, CUIT, CUIL, domicilio y ART van en `recibo.bin`, cifrado, **nunca en `Casa`**, que viaja al otro teléfono. Desde el período mayo de 2026 el recibo obligatorio es el electrónico de ARCA (RG 5850/2026): la pantalla y el PDF lo dicen, y los números sirven para cargarlo ahí.

 Los APK listos para instalar están en `entrega/`; hay que reemplazarlos cuando cambie la app.

## Qué falta

1. Jornadas reales sin cable: batería, reposo largo, y si Android corre la tarea cada 15 minutos. Guía: [docs/PRUEBA.md](docs/PRUEBA.md); con una PC, [docs/PRUEBA-CON-PC.md](docs/PRUEBA-CON-PC.md).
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
- `Red.kt`: tipo de red y DNS-SD (`_bitacora._tcp`).
- `Buzones.kt`: aviso de salida, lectura con la app cerrada y la prueba de 20 envíos.
- `Estado.kt`: preferencias y registro. Las direcciones del otro teléfono se guardan en preferencias, nunca en el registro.

Decisiones de esta etapa que conviene revisar al compilar y probar:

- Tras un encuentro por Bluetooth, la búsqueda se corta 10 minutos (2 si falló).
- Una falla de WiFi se anota solo si el otro teléfono se acaba de ver por Bluetooth; si no, no encontrarlo puede ser que no esté.
- El teléfono que recibe atiende el Bluetooth dentro de `goAsync()` con un bloqueo de 45 s, sin servicio en primer plano.
- En Android 13 y posteriores se usa la devolución nueva de lectura GATT; en anteriores, la vieja.

## La prueba dentro de un teléfono

`app/src/androidTest/.../EnTelefono.kt` corre dentro de un Android, emulador o teléfono, y hace de los dos lados en uno. **Borra los datos de la app.** Los comandos están al principio del archivo.

En un emulador de Android 11 (29/12), todo bien: claves en el Keystore, Tink, la firma auditada, leer un código dibujado por la app, guardar y volver a leer, el aviso de la jornada, **encontrarse por la WiFi con el anuncio de Android y pasarse los datos**, el lector de ARCA y el PDF. Después, tocando la pantalla: alta de los dos papeles, la cámara abre, «Me voy», «Volví a entrar», y al abrir la app se sincroniza sola. El emulador no tiene Bluetooth entre dos aparatos ni salida a internet desde ese entorno.

Para el emulador: `sdkmanager "emulator" "system-images;android-30;default;x86_64"`, crear el AVD y arrancar con `ANDROID_I_WANT_MY_TCG=yes emulator -avd <nombre> -no-window -accel off -gpu swiftshader_indirect`. Sin aceleración es lento: a veces el sistema se reinicia al arrancar y hay que esperar a que vuelva. La WiFi puede necesitar `adb shell cmd wifi connect-network AndroidWifi open`.

## Riesgos que la prueba tiene que contestar

- **Escaneo con la pantalla apagada.** En un foro de Nordic, un desarrollador cuenta que en un Xiaomi 12T y un OnePlus con Android 15 el escaneo con `PendingIntent` se frenó al apagar la pantalla, y que con `reportDelay` de 10 s volvió a funcionar, con demoras de hasta 5 minutos. Conviene probar las dos variantes y anotar cuál despertó la app.
- **Red en reposo.** Android corta la red de las apps en Doze. Un servicio en primer plano queda exento; el teléfono que recibe no tiene uno. Con reposo forzado el Bluetooth llegó igual; WiFi y buzón en reposo no se midieron.

## Decisiones tomadas

- **Orden de los caminos:** WiFi, Bluetooth, buzón cifrado. Respaldo: código en pantalla.
- **Bluetooth propio y no Nearby de Google:** Nearby depende de los servicios de Google Play y pide aceptar cada conexión.
- **Buzón encendido de inicio**, pero cada persona lo acepta en su teléfono después de leer qué ven los servidores, y puede apagarlo.
- **Internet directo se sacó en la 0.14.** Entre datos y WiFi conectó 0 de 6 veces, también con direcciones recién pasadas, y el buzón ya entregaba esos datos. No quedó ninguna consulta STUN, tampoco en `prueba/`. Para entenderse con las versiones anteriores, los mensajes siguen llevando «d» (vacío) y la configuración «c3» (en false); lo que llegue en ellos no se mira. `VersionAnteriorTest` lo comprueba con datos y mensajes escritos por la 0.12.1. El encuentro por Bluetooth de cada hora sin novedades se dejó: además de las direcciones, avisa que el otro apagó el buzón o cambió los servidores, que no cuentan como pendientes.
- **iroh, libp2p y Tor quedaron afuera:** suman un tercero o batería, e igual exigen que los dos teléfonos estén conectados a la vez.
- **El prototipo y el plan son la referencia** para la app completa. El valor hora sale de la escala mensual de ARCA, con controles que se pueden leer en `controlar()` dentro del prototipo.

## Defectos corregidos en la 0.9.1

- **Listas:** «A quiénes les pago» y «Mis casas» muestran y agregan solo lo de su papel.
- **Sin salida:** elegir «Sí, cambié de teléfono» por error; vinculación a medias; pregunta sin contestar o día sin anotar que impedían cerrar el mes («Ya lo hablamos», y queda en el historial).
- **Persona equivocada:** al girar o cambiar a modo noche se volvía a la casa del último aviso; un calendario abierto guardaba en la persona del aviso que se tocó.
- **Horas y plata:** un feriado habitual sin anotar se pagaba 0 sin avisar; el aumento de la escala se sumaba otra vez al valor ya cargado a mano; volver atrás una novedad deshacía de más; el cierre podía tomar un total distinto del que se veía; «Me fui antes de ahí» no anotaba la llegada en la casa nueva.
- **Turno de noche:** la salida de madrugada figuraba como corrección, y a la noche siguiente no aparecía «Llegué».
- **Caminos:** una falla de un vínculo cortaba a los demás o cerraba la app; volver a vincular los mismos teléfonos duplicaba el libro.
- **Navegación y textos:** «Volver» lleva a la pantalla de la que se venía; los días de otro mes dicen de qué mes son; permisos, buzón, cambio de teléfono y privacidad dicen lo que pasa de verdad.

### Defectos corregidos en la 0.9.2: la fecha elegida

- Al elegir «Desde enero», los pasos siguientes de «Cómo se calcula» usan enero, no vuelven a preguntar y lo dicen. Antes volvían a diciembre, y el monto por jornada ni aparecía.
- Cambiar una regla o el valor hora de este mes no pisa lo que ya estaba programado distinto para después (`Reglas.siguiendo`, `Casa.conValor`).
- «Suma por única vez» va al mes que se está mirando.
- Al terminar con un día de un mes anterior, o al cerrarlo, se vuelve a ese mes y no a Hoy (`MainActivity.mesDeVuelta`).
- Un valor hora programado se ve en «Valor hora», y quien trabaja recibe el aviso y lo ve en «Cómo se calcula mi pago».

## Abierto

- Si falta la escala de este mes y se carga a mano solo el valor del mes siguiente, deja de avisar que falta la de este (`Casa.confirmado` guarda un solo mes).

- Si quien trabaja no contesta, quien paga puede cerrar con «Ya lo hablamos». Queda en el historial, pero no se le avisa aparte.
- Si se paga el feriado que cae en un día no habitual. Hoy no se pregunta; se puede anotar a mano.
- Si hay que avisar a quien trabaja que está corrigiendo un mes ya cerrado, y a la otra persona cuando se deja de usar un vínculo.

- Redondeo inicial: sugerida la media hora más cercana.
- Si antigüedad y viáticos se aplican sobre el recargo de feriado.
- Si Google Play exige declarar la app como herramienta de supervisión de empleados.
