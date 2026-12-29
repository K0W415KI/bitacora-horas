# Probar con los dos teléfonos conectados a la PC

Guía para una sesión de Claude Code que corre en la PC. Leer antes TRASPASO.md.

## Antes de empezar

- En cada teléfono: Opciones de desarrollador, «Depuración USB», y aceptar la huella de la PC. En Xiaomi, además, «Instalar vía USB» y «Depuración USB (ajustes de seguridad)», que permite simular toques.
- `adb devices -l` tiene que mostrar los dos como `device`. Todos los comandos llevan `-s <serie>`.
- Anotar marca, modelo y Android de cada uno: `adb -s X shell getprop ro.product.model` y `ro.build.version.release`.
- **Puede haber horas de verdad anotadas.** No borrar datos (`pm clear`, desinstalar, «Dejar de usar», `EnTelefono`) sin que el dueño diga que sí para ese teléfono. Las horas y los nombres reales no se copian al repo, a los commits ni a los informes.
- Los teléfonos son personales: usar solo las dos apps de este repo y los ajustes que la prueba necesita. No abrir otras apps ni leer notificaciones ajenas. Una captura puede mostrar algo privado: sacarla solo con la app a la vista y no guardarla en el repo.

## Instalar

`entrega/bitacora-horas.apk` (la app, `bitacora.horas`) y `entrega/prueba-bitacora.apk` (la de medir caminos, `bitacora.prueba`) se ponen encima sin perder datos con `adb -s X install -r <apk>`. Desde la 0.4 la app lleva la clave definitiva: en la PC que la tiene se compila con `:app:assembleRelease`; el debug, con la clave de pruebas, no entra encima. Si dice `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, parar y preguntar: seguir obliga a desinstalar y se pierden los datos.

Para compilar: JDK 21, SDK de Android (plataforma 35, build-tools 35.0.0) y `local.properties` con `sdk.dir=`. En Windows, `gradlew.bat test :app:assembleRelease :prueba:assembleDebug`.

## Mirar y tocar

- Leer la pantalla: `adb -s X shell uiautomator dump /sdcard/v.xml` y después `adb -s X shell cat /sdcard/v.xml`. Trae los textos y sus coordenadas; se toca el centro con `input tap x y`.
- Captura: `adb -s X shell screencap -p /sdcard/c.png` y `adb -s X pull /sdcard/c.png`. En PowerShell, redirigir `exec-out` con `>` arruina la imagen.
- Fallas: `adb -s X logcat -d -s AndroidRuntime:E`.
- Lo guardado (los APK permiten depurar): `adb -s X shell run-as bitacora.horas ls files/v`, y en cada carpeta `estado.json`: `ot` es hasta qué asiento confirmó el otro, `rt` y `rp`, cuándo y por dónde llegó lo último.
- El servicio de la jornada: `adb -s X shell dumpsys activity services bitacora.horas`.

## Qué necesita una persona

Escanear los códigos (un teléfono frente al otro), aceptar los permisos si no se pueden tocar por adb, alejar los teléfonos y sacar la tarjeta o cambiar de red. Pedirlo de a una cosa por vez.

## Trampas

- Si el teléfono tiene clave, al apagar la pantalla se bloquea y hay que pedir que lo desbloqueen. `run-as` sigue leyendo los datos.
- «Volví a entrar» no se anota en el mismo minuto de la salida: conviene confirmar que hay un asiento nuevo antes de medir.
- Para no esperar los 15 minutos: `adb -s X shell cmd jobscheduler run -f bitacora.horas 7`. Eso mide el camino, no cada cuánto Android corre la tarea.
- «Guardar en PDF» abre el selector de archivos, que muestra lo que haya en Descargas.

## Orden sugerido

Las dos pantallas y la vinculación primero; después cada camino **solo**, apagando los otros en Ajustes, «Cómo pasan los datos», del teléfono de quien paga. Ese cambio tiene que llegar al otro teléfono antes de medir.

| # | Qué | Cómo | Bien si |
|---|---|---|---|
| 1 | Se ve entera | Recorrer las pantallas de los dos papeles, de día y de noche, con la letra del sistema normal y grande | Nada tapado, cortado ni con scroll; importa sobre todo en Android 15 |
| 2 | Vincular | Alta en los dos y los dos códigos con la cámara | «Listo, ya están vinculados» en los dos |
| 3 | WiFi | Los dos en la misma red. «Llegué» en uno, abrir la app en el otro | «por la WiFi de la casa» |
| 4 | Bluetooth, app abierta | Solo Bluetooth prendido en Ajustes, WiFi apagada en uno | «por Bluetooth» |
| 5 | Bluetooth, app cerrada y pantalla apagada | Igual, con `input keyevent KEYCODE_SLEEP` en los dos. Salir con el botón de inicio, nunca con `force-stop`: Android deja de despertarla | Llega solo. Anotar cuánto tarda |
| 6 | Buzón | Solo buzón. Anotar algo con el otro en modo avión y después darle internet | «por el buzón cifrado» |
| 7 | Internet directo | Solo directo; uno en datos móviles y el otro en WiFi, y los dos en datos. Se intenta cada 3 minutos y hace falta un encuentro previo para tener la dirección | «por internet, directo». Para las 20 rondas del plan, la app `prueba` |
| 8 | Código en pantalla | Los dos en modo avión, Ajustes, «Más», «Pasar mis horas» | Llega sin red |
| 9 | Preguntas, correcciones, cierre, PDF | Con datos inventados | Lo que dice cada lado coincide |
| 10 | Reposo | `dumpsys battery unplug`, `dumpsys deviceidle force-idle`, y repetir 5 y 6 | Llega, aunque tarde. Al terminar, **siempre**: `dumpsys deviceidle unforce` y `dumpsys battery reset` |

Con el cable puesto el teléfono carga: la batería y el reposo verdadero se miden sin cable (`adb tcpip 5555` y `adb connect <ip>:5555`, y al terminar `adb usb`) y en jornadas reales, con [PRUEBA.md](PRUEBA.md).

`EnTelefono` (ver TRASPASO.md) comprueba las partes internas en un solo teléfono, pero **borra los datos de la app**.

## Dejar todo como estaba

Volver a prender WiFi, datos y Bluetooth, restaurar el tamaño de letra y el modo oscuro, y sacar `/sdcard/v.xml` y `/sdcard/c.png`.
