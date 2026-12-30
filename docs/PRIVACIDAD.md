# Política de privacidad de «Bitácora de horas» (borrador)

Falta que la revise un abogado y completar el nombre y el contacto de quien publica la app: [NOMBRE], [CORREO].

## En pocas palabras

- La app no tiene cuentas, ni servidor propio, ni publicidad, ni estadísticas de uso. Quien la publica no recibe ningún dato.
- Los días, las horas y los montos quedan en los dos teléfonos vinculados: el de quien trabaja y el de quien paga. Si quien paga lo comparte con alguien de su familia, también queda una copia en ese teléfono.
- Entre los teléfonos viajan firmados y cifrados de punta a punta. Nadie más los puede leer.

## Qué guarda la app en el teléfono

Los nombres que escriben las personas, los días y horas anotados, el valor de la hora y las reglas del cálculo, los cierres de cada mes, las claves del vínculo y, de paso, las últimas direcciones de internet del otro teléfono, para intentar conectarse directo. No guarda la ubicación. Solo si quien paga usa la app para hacer el recibo de sueldo, guarda además los nombres completos, CUIT y CUIL, el domicilio de la casa y la ART: quedan cifrados en su teléfono y no se envían a nadie, tampoco al otro teléfono.

## Cómo pasan los datos de un teléfono al otro

1. **WiFi de la casa y Bluetooth:** directo entre los dos teléfonos.
2. **Internet, directo:** de un teléfono al otro. Para saber con qué dirección sale a internet, el teléfono consulta un servidor público (STUN) de Cloudflare o de Google, que ve esa dirección.
3. **Buzón cifrado, solo si las dos personas lo aceptan:** el paquete cerrado se deja en servidores públicos de terceros hasta que el otro teléfono lo recoge. Al inicio son nos.lol, relay.primal.net, nostr.mom, offchain.pub y relay.snort.social; la lista se puede ver y cambiar en Ajustes. **No ven** nombres, horas ni montos. **Sí ven** que hubo un envío, cuándo, de qué tamaño, desde qué dirección de internet y una clave de destino sin nombre. La app pide que cada paquete venza a los 60 días; los servidores no están obligados a cumplirlo. Se puede apagar cuando se quiera.
4. **Código en pantalla:** de una cámara a una pantalla, sin ninguna red.

## Compartir con la familia

Quien paga puede sumar hasta tres personas de su familia, cada una con sus propias claves. Se vinculan con un código que se escanea una sola vez, sirve para un solo teléfono y vence. El otro teléfono contesta por el buzón, cerrado con una clave que está solo en ese código: no hay que mostrárselo a nadie más ni sacarle una foto. Ven los días, las horas y lo que se paga, y no pueden cambiar nada. No reciben los datos del recibo de sueldo (CUIT, CUIL, domicilio, ART) ni el historial de cambios.

Quien trabaja se entera: recibe un aviso y ve los nombres en su app. La copia va por el buzón cifrado, y solo si quien trabaja y quien paga lo tienen encendido. Al dejar de compartir no se manda nada más; lo que ya se recibió queda en el teléfono de esa persona hasta que lo borre.

## Qué consulta en internet

El teléfono de quien paga baja una vez por día la escala de salarios de arca.gob.ar y los feriados de api.argentinadatos.com. Son páginas públicas; no se les manda ningún dato de las personas. Como cualquier página, ven la dirección de internet del teléfono.

Mientras la app no esté en Google Play, los dos teléfonos consultan varias veces por día en github.com si hay una versión nueva, y la bajan de ahí. Tampoco se manda ningún dato: GitHub ve la dirección de internet del teléfono.

## Entrada con huella o PIN

Es optativa. Del PIN se guarda en el teléfono solo un resumen cifrado, y no se envía a nadie. La huella la comprueba Android: la app nunca la ve ni la guarda, solo se entera de si coincidió. Sirve para que otra persona no abra la app en un teléfono desbloqueado.

## Permisos

- **Dispositivos cercanos** (Android 12 o posterior): encontrar al otro teléfono por Bluetooth.
- **Ubicación** (Android 11 o anterior): ese Android la exige para usar el Bluetooth. La app no consulta la ubicación.
- **Cámara:** leer el código del otro teléfono. No guarda imágenes.
- **Huella:** entrar a la app, si la persona lo elige.
- **Instalar apps:** solo para actualizarse a sí misma. Android acepta la versión nueva únicamente si está firmada por quien hizo la instalada.
- **Notificaciones:** el aviso «Estás trabajando» y las novedades.

## Cómo se borra

En «Ajustes», «Más», «Dejar de usar» borra ese vínculo del teléfono. En «Ajustes», «La app», «Restablecer o borrar», «Borrar todo» deja la app como recién instalada. Al desinstalar la app se borra todo lo de ese teléfono. La otra persona conserva su copia: es el registro de las dos partes.

## Fuentes y alcance

Los valores salen de las escalas que publica ARCA. La app no pertenece a ARCA ni al Estado. El cálculo es orientativo y no reemplaza el recibo de sueldo electrónico de ARCA ni asesoramiento profesional.
