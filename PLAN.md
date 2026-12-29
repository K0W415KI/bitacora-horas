# Bitácora de horas: plan de la app

28 dic 2026. Copia del plan, sin datos personales.

La app puede pasar los datos sola, sin WhatsApp, sin un equipo en la casa y sin servidor propio. Mientras la persona trabaja, los dos teléfonos se sincronizan por la WiFi de la casa o por Bluetooth apenas coinciden. Cuando se va, el teléfono intenta mandarlos cifrados por internet, directo al otro. Si no conecta, los deja en un buzón cifrado hasta que el otro teléfono los recoge. Nada del cálculo ni de los nombres queda fijo. Todo se puede probar en el [prototipo](docs/prototipo.html), con nombres y horas inventados.

## Lo que tenés que decidir

1. **Redondeo inicial:** sugiero la media hora más cercana. En jornadas reales dio el mismo total que el reloj. Cada casa lo puede cambiar.
2. **Recargo de feriado:** si la antigüedad y los viáticos se aplican también sobre el recargo. El prototipo los aplica y se puede apagar. Conviene confirmarlo con tu contador.

## Cómo pasan los datos

La app prueba estos caminos en orden y sin preguntar. Los teléfonos se vinculan una sola vez, escaneando cada uno el código del otro.

| Orden | Camino | Cuándo funciona | Quién interviene | Qué hace la persona |
| --- | --- | --- | --- | --- |
| 1 | Misma WiFi | Los dos teléfonos en la red de la casa durante la jornada | Nadie | Nada |
| 2 | Bluetooth | Los dos en la casa, a pocos metros | Nadie | Nada |
| 3 | Internet, directo | Los dos conectados a la vez y con redes que lo permitan | Solo las operadoras | Nada |
| 4 | Internet, buzón cifrado | Siempre que cada uno tenga internet en algún momento | Servidores públicos que no pueden leerlo | Nada |
| Respaldo | Código en pantalla | Cuando se ven | Nadie | Mostrar y escanear |

- **Qué ve quien trabaja:** «Pablo ya tiene todo lo que anotaste» o «Guardado en tu teléfono. A Pablo le llega solo apenas los dos teléfonos se conecten». No tiene que elegir el camino.
- **Qué ve quien paga:** cuándo recibió el último dato, por dónde llegó y qué días están sin novedades. Un día sin datos nunca aparece como 0 horas.
- **Cada envío repara al anterior:** lleva completos el mes en curso y el anterior. Si uno se pierde, el siguiente lo cubre.

### Cerca: WiFi y Bluetooth

El momento de entrar y el de salir son demasiado cortos para depender de ellos. Por eso propongo aprovechar toda la jornada:

- Al tocar «Llegué», el teléfono de quien trabaja muestra un aviso fijo, «Estás trabajando», con el botón «Me voy». Mientras ese aviso está, la app puede anunciarse por Bluetooth y por la WiFi. Falta comprobarlo con la pantalla apagada.
- El teléfono de quien paga busca ese anuncio con la app cerrada. Android la despierta cuando lo detecta.
- Se acepta una sola vez, al vincular. Android 12 y posteriores piden el permiso «Dispositivos cercanos». En Android 11 y anteriores, buscar por Bluetooth exige el permiso de ubicación, aunque la app no la use.
- Si no coinciden, los datos salen por internet. Sin internet, esperan hasta el próximo encuentro, que puede tardar días.

**Lo que no se puede garantizar:** que funcione con Bluetooth apagado, con la app forzada a detenerse o en marcas que cierran las apps para ahorrar batería. El consumo hay que medirlo.

**Bluetooth propio o Nearby de Google:** sugiero Bluetooth propio. Nearby depende de los servicios de Google Play y pide aceptar cada conexión de los dos lados.

### Lejos: tu idea de guardar las IP

Es posible y la incluyo como tercer camino: en cada encuentro los teléfonos se pasan sus direcciones y sus claves, y después intentan hablarse directo y cifrado. Sola no alcanza, por cinco motivos:

- **La IP suele ser compartida.** Muchas operadoras ponen a varios clientes detrás de una misma dirección pública. Desde afuera no hay forma de llegar a un teléfono en particular.
- **Cambia.** Al salir de tu WiFi a los datos móviles, la dirección que guardaste ya no sirve.
- **Los dos tienen que estar conectados a la vez.** Android corta la red de las apps en reposo. El aviso fijo mantiene despierto el teléfono de quien trabaja, así que el otro intenta conectarse durante la jornada y unos minutos después de «Me voy».
- **Para conocer la IPv4 externa hay que preguntarla.** El teléfono solo ve su dirección interna. Un servidor público (STUN) le dice con cuál sale a internet, y por eso ve esa dirección. Con IPv6 no hace falta.
- **IPv6 ayuda, pero no está en todos lados.** Le da a cada teléfono su propia dirección. En Argentina rondaba el 34% del tráfico en abril de 2026 según APNIC, y menos del 30% en marzo según Google. No encontré datos por operadora ni si dejan entrar conexiones.

| Forma | ¿Los dos conectados a la vez? | Quién interviene y qué ve | Si desaparece | Costo con muchos usuarios |
| --- | --- | --- | --- | --- |
| IP guardada, como la planteaste | Sí | Nadie | No depende de nadie | Ninguno |
| Conexión con ayuda para atravesar las redes (iroh, libp2p) | Sí | Un punto de encuentro: ve direcciones y horarios, no el contenido | Hay que cambiar de punto o montar uno | Los públicos de iroh son solo para pruebas; en uso real se pagan |
| Buzón en varios servidores públicos (Nostr) | No | Quien opera cada servidor: ve hora, tamaño, conexión y una clave de destino | Se usan los otros de la lista | Gratis hoy, sin garantía; si crece, hay que pagar algunos |
| Tor | Sí | Voluntarios de la red, sin ver quién habla con quién | Poco probable | Ninguno, a cambio de más batería |

**Definido: la IP guardada más el buzón.** La primera no involucra a nadie y se prueba siempre. El buzón es lo único que entrega cuando los teléfonos no coinciden. Los caminos intermedios suman un tercero y aun así fallan si uno de los dos está dormido.

El buzón se usa con cinco servidores a la vez, porque son poco estables: en un estudio de 2023, el 20% estuvo caído más del 40% del tiempo. Como ninguno promete cuánto guarda los datos, cada envío va completo.

### El buzón cifrado

Viene encendido y cada persona lo acepta o lo rechaza en su teléfono, al empezar. Después se puede apagar en los ajustes. Alcanza con que uno de los dos lo apague para que ese vínculo no lo use.

La app lo explica así antes de usarlo:

> El buzón son servidores públicos, de terceros. Guardan el paquete cerrado hasta que el otro teléfono se conecta. No ven nombres, horas ni montos. Sí ven que hubo un envío, cuándo, de qué tamaño y desde qué conexión.

- **Para que vean menos:** cada vínculo usa claves propias, sin nombres, y todos los paquetes se rellenan hasta un mismo tamaño.
- **Borrado:** la app pide que cada paquete venza a los 60 días. Los servidores no están obligados a cumplirlo.
- **Lista de servidores:** se puede cambiar, y la app reemplaza al que deja de responder.
- **Si se apaga:** los datos esperan hasta que los teléfonos se conecten directo o se encuentren.

## Qué se actualiza solo y qué no

La app revisa una vez por día. Cada cambio avisa a los dos teléfonos, queda en el historial y se puede volver atrás.

| Dato | Fuente | Cada cuánto | Si falla |
| --- | --- | --- | --- |
| Valor hora | Escala de ARCA, un PDF por mes | Mensual | Sigue el valor anterior. Cuando llega, recalcula desde el día 1 |
| Antigüedad | La fecha de ingreso, 1% por año | Al cumplir cada año | No depende de internet |
| Feriados nacionales | ArgentinaDatos, que no es oficial, más la regla de traslado de la Ley 27.399 | Anual, y ante decretos | Quedan los ya cargados |
| Días habituales | Lo que la app observa | Los propone tras cuatro semanas | No cambia nada sin tu OK |
| Aguinaldo | Las liquidaciones cerradas | Cada mes | Se puede cargar a mano |

**No se pueden actualizar solos:**

- **Recargos, licencias y porcentaje del aguinaldo:** la ley no se publica en un formato que una app pueda interpretar. Vienen cargados con lo que fija hoy. La app avisa si aparece una norma que la modifica, y vos decidís.
- **Feriados provinciales y municipales:** no encontré una fuente que se pueda leer. El 11 de noviembre fue feriado en la provincia de Buenos Aires y no figura en la lista nacional.
- **Viáticos, redondeo, categoría y modalidad:** son acuerdos entre ustedes.
- **Sumas por única vez:** cambian de forma en cada paritaria. La app avisa y se cargan a mano.

### Cómo se evita una lectura equivocada

Una nota de noviembre tenía invertidas las columnas «con retiro» y «sin retiro». Para que eso no pase, la app aplica la escala solo si cumple todo esto:

- Es el mes esperado y están todas las categorías.
- «Con retiro» es menor que «sin retiro».
- Coinciden tres valores que en las escalas de 2026 siempre son iguales.
- Ningún valor baja y el aumento no supera un tope, 8% de inicio.
- Todas las categorías aumentan en proporciones parecidas.

Si algo no cierra, no lo aplica y te pregunta. La app nunca baja el valor hora sola. Probé los controles con las escalas de abril a diciembre: pasan las nueve, y rechazan la de noviembre con las columnas invertidas.

**Dato confirmado:** en la escala de ARCA de noviembre, para cuidado de personas, la hora vale $4.447,11 con retiro y $4.918,66 sin retiro.

## Todo se configura

| Grupo | Qué se puede cambiar |
| --- | --- |
| Nombres | Quién trabaja, quién paga y cómo se llama la casa |
| Valor hora | Tres modos: tu valor con los aumentos de la escala, igual a la escala más un porcentaje, o a mano. También categoría, modalidad y zona desfavorable |
| Antigüedad | Fecha de ingreso y porcentaje por año |
| Viáticos | Porcentaje o monto por jornada |
| Recargos | Feriado, hora extra, domingo y sábado a la tarde, desde cuántas horas y sobre qué base |
| Licencias | Cuánto se paga el feriado no trabajado y la enfermedad |
| Calendario | Feriados, días y horas habituales |
| Redondeo y aguinaldo | Cómo se redondea, porcentaje, mejor mes y sumas por única vez |
| Actualización | Encenderla, apagarla y el tope que hace que pregunte |
| Datos | Qué caminos usa y si la otra persona ve el monto |

- Los cambios del cálculo pueden regir este mes o desde el siguiente, y muestran antes cómo queda el total.
- Si ponés menos de lo que fija la ley o la escala, la app lo advierte y te deja seguir.
- **Dos reglas no se apagan:** las horas las corrige solo quien trabaja, y el historial no se borra. Son lo que hace confiable el registro para las dos partes.
- Un mes cerrado no se reabre. Lo que cambie después pasa como ajuste al siguiente.

## Para que la use cualquiera

La app tiene dos roles, quien trabaja y quien paga. Una persona puede trabajar en varias casas y una casa puede tener varias personas. Cada vínculo tiene sus propias claves, valores e historial, y una casa nunca ve las horas de otra.

Para empezar, cada uno elige su rol y escribe su nombre. Quien paga elige categoría, modalidad y fecha de ingreso, y el valor hora sale de la escala. Después se escanean los códigos.

### Qué pide Google Play

- **Prueba previa:** una cuenta personal nueva necesita al menos 12 personas probando la app durante 14 días seguidos.
- **Política de privacidad y formulario de datos:** son obligatorios. Google no cuenta como recolectado lo que viaja cifrado de punta a punta y solo leen quien envía y quien recibe. Eso cubre las horas y los montos, también cuando pasan por el buzón.
- **Lo que el buzón sí ve:** la conexión, la hora y el tamaño no quedan cubiertos por esa excepción. La política tiene que decirlo y nombrar los servidores. Google pide declarar las direcciones IP según el uso que se les dé, así que hay que resolverlo al completar el formulario.
- **Aviso antes de usar el buzón:** como la app envía datos en segundo plano, conviene mostrar la explicación dentro de la app y pedir que la persona acepte. Encenderlo sin avisar no alcanza.
- **Aviso fijo durante la jornada:** hay que justificarlo y mostrarlo en un video.
- **Apps que controlan empleados:** tienen reglas propias. Esta es una bitácora que lleva quien trabaja, con un aviso siempre visible. Falta confirmar si igual hay que declararla.
- **Datos oficiales:** la app tiene que citar la fuente y aclarar que no pertenece a ARCA ni al Estado.
- **Cuenta de desarrollador:** cuesta 25 dólares y pide documento. Abrirla y aceptar los términos te corresponde a vos. Para probarla antes en pocos teléfonos existe una cuenta gratuita, de hasta 50 dispositivos.

Al publicarla vas a ser responsable de una app con datos laborales de terceros. La mejor protección es no recibirlos: no hay cuenta, ni servidor tuyo, ni estadísticas de uso. Conviene que un abogado revise la política de privacidad y los textos sobre el cálculo.

## Seguridad

Los datos van firmados y cifrados por cualquier camino. Cambiar de WiFi a buzón no cambia quién puede leerlos.

| Riesgo | Medida | Lo que queda sin cubrir |
| --- | --- | --- |
| Teléfono perdido | El otro tiene la copia y da de baja la clave vieja | Lo que todavía no se había entregado |
| Alguien se hace pasar por el otro | Se vinculan en persona, con los dos códigos | Vincular el teléfono equivocado |
| Cambiar o borrar un registro | Cada corrección es un registro nuevo, firmado y encadenado | Ocultar algo que nunca se entregó |
| Hora del teléfono cambiada | Se marca «hora a revisar», sin bloquear | Un cambio hecho sin red y con reinicio |
| Un servidor del buzón guarda los paquetes | No tiene la clave y no sabe los nombres | Sabe que hubo envíos y cuándo |
| Clave de firma de la app perdida | Dos copias fuera de línea | Sin copias, hay que reinstalar y vincular de nuevo |

- **Claves:** firma ECDSA P-256 en Android Keystore y cifrado HPKE con Tink. El cifrado solo no dice quién mandó el paquete, así que la firma es obligatoria.
- **Copia de respaldo:** es el otro teléfono. La copia automática de Android usa Google Drive y viene apagada. Un PDF mensual cubre la pérdida de los dos.
- **No guarda** CUIL, domicilio ni ubicación.

## Pantallas y color

- La entrada y la salida se marcan tocando la puerta. Afuera, pared salmón y puerta cerrada; adentro, pared petróleo y puerta abierta.
- El amarillo aparece solo cuando falta algo, con un signo «!» y la pregunta escrita. Las preguntas salen de a una.
- Se puede corregir una llegada tardía, volver a entrar el mismo día, contestar «No me acuerdo» y deshacer cada paso.
- Si alguien sigue anotado en una casa y marca la llegada en otra, la app pide cerrar la primera.

## Plan para programarla

1. **Prueba de conexión en los dos teléfonos reales.** Una app mínima, sin pantallas terminadas. De esto depende todo lo demás.
2. **Cálculo y registros:** módulo de Kotlin sin pantallas, con casos inventados como pruebas.
3. **Pantalla de quien trabaja:** está lista cuando la persona que trabaja resuelve sin ayuda seis de siete tareas.
4. **Vinculación y envío:** códigos, firma, cifrado y los caminos que pasen la prueba.
5. **Pantalla de quien paga, ajustes y actualización automática.**
6. **Un mes en paralelo con el papel.**
7. **Varias casas y personas, política de privacidad y prueba con 12 personas.**
8. **Publicación en Google Play.**

### La prueba de conexión

| Qué se prueba | Cómo | Sirve si |
| --- | --- | --- |
| Bluetooth | Las dos pantallas apagadas y tu app cerrada, tres jornadas | Llega solo en las tres |
| WiFi | Los dos en la red de tu casa, tres jornadas | Llega solo en las tres |
| Batería | Una jornada con el aviso fijo y otra sin él | La diferencia no se nota en el uso diario |
| Internet directo | 20 intentos: datos con datos, y datos con tu WiFi | Conecta al menos la mitad |
| Buzón | 20 envíos con el otro teléfono apagado una noche | Llegan los 20 |

Si el envío directo no llega a la mitad, conviene sacarlo y dejar los demás caminos.

## Límites de esta investigación

- Nada se probó todavía en teléfonos reales. Lo de Bluetooth y WiFi sale de la documentación de Android.
- Revisé las pantallas del prototipo con pruebas automáticas, no viéndolas en un teléfono.
- El cálculo del prototipo se comparó con dos recibos reales fuera de este repo: uno da exacto y el otro difiere en un centavo.
- La lectura legal es una interpretación, no un dictamen.
- Los topes de los controles y de la prueba son criterio propio.

## Fuentes

- **Conexión cercana:** documentación de Android sobre Bluetooth en segundo plano, dispositivos asociados, servicios en primer plano, red local y permisos; Nearby Connections de Google.
- **Internet:** documentación de Android sobre reposo y límites de red; iroh; especificaciones de Nostr; Briar; un estudio de 2023 sobre disponibilidad de servidores Nostr. IPv6 en Argentina: APNIC y Google, citados por dev.to y Ayuda.LA.
- **Valores:** escalas mensuales de ARCA de abril a diciembre de 2026; leyes 26.844, 27.802 y 27.399; ArgentinaDatos.
- **Google Play:** requisitos de prueba, seguridad de los datos, datos del usuario, apps de supervisión, servicios en primer plano e información gubernamental; verificación de desarrolladores de Android.
- **Seguridad:** Android Keystore y Google Tink.
- **Cálculo:** recibos reales, consultados fuera de este repo.
