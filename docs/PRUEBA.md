# La prueba de conexión, paso a paso

La app «Prueba Bitácora» sirve solo para saber si dos teléfonos Android se pueden pasar datos solos. Usa datos inventados: un número de jornada y la hora. No guarda horas, nombres ni montos de nadie.

## Instalar (una vez, en los dos teléfonos)

1. Pasá el archivo `prueba-bitacora.apk` a cada teléfono (por cable, por Drive o por mail).
2. Abrilo desde «Archivos». Android va a pedir permiso para «instalar apps desconocidas» desde esa app: aceptalo, instalá y después podés volver a apagar ese permiso.
3. Si Play Protect avisa que no conoce al desarrollador, elegí «Instalar de todas formas». Es esperable: la app todavía no está en Google Play.

## Vincular (una vez, con los dos teléfonos juntos)

1. En el teléfono de quien trabaja: abrir la app y tocar **«Este teléfono envía»**. Muestra un código de 16 números.
2. En el teléfono de quien paga: tocar **«Este teléfono recibe»** y escribir ese código.
3. En los dos: leer qué es el buzón y elegir «Usar el buzón» (o no).
4. En los dos: tocar **«Dar los permisos que faltan»** y aceptar.
   - Android 12 o posterior: «Dispositivos cercanos». En el que envía, también «Notificaciones».
   - Android 11 o anterior, en el que recibe: «Ubicación», y después «Permitir todo el tiempo». La app no usa la ubicación; Android lo exige para buscar por Bluetooth.
5. Dejá el Bluetooth prendido en los dos.

## Qué probar

Los criterios son los de la tabla «La prueba de conexión» de [PLAN.md](../PLAN.md).

| Prueba | Qué hacer | Sirve si |
|---|---|---|
| Bluetooth y WiFi | Tres jornadas. Quien trabaja toca «Llegué» al llegar y «Me voy» al irse. El teléfono que recibe queda con la app **cerrada** y la pantalla apagada, en la WiFi de la casa. | En el resumen del que recibe, Bluetooth y WiFi dicen «Llegó solo en 3 de 3 jornadas, 3 con la pantalla apagada» |
| Batería | Una de esas jornadas cuenta como «con el aviso». Otro día, sin tocar «Llegué»: «Medir la batería sin el aviso» al llegar y «Terminar» al irse. Sin cargar el teléfono en el medio. | La diferencia de «% por hora» no se nota en el uso diario |
| Internet directo | Con los teléfonos lejos y las dos apps abiertas: «Probar internet directo» en uno y, antes de un minuto, en el otro. Tarda unos 10 minutos. Una vez con los dos en datos móviles y otra con uno en datos y el otro en WiFi. | Conecta al menos la mitad |
| Buzón | A la noche, apagar el teléfono que recibe. En el que envía: «Probar el buzón: dejar 20 envíos». A la mañana, prender el otro, abrir la app y tocar «Leer el buzón ahora». | Llegan los 20 |

Si en el teléfono que recibe el Bluetooth no llega con la pantalla apagada, tocá «Búsqueda por Bluetooth: normal» para cambiar a «por tandas de 10 s» y repetí una jornada. El resumen anota con cuál de las dos llegó cada dato.

## Al terminar

En cada teléfono, «Compartir el resumen» arma un texto con el resultado de cada camino y el detalle de los intentos. No incluye direcciones IP ni ubicación. Con esos dos textos se decide qué caminos quedan en la app.

## Cosas que la prueba no arregla sola

- Si alguien fuerza el cierre de la app desde los ajustes, Android deja de despertarla hasta que se vuelva a abrir.
- Algunas marcas (Xiaomi, Huawei, Oppo, Samsung con «apps en suspensión») cierran las apps para ahorrar batería. Probá primero sin tocar nada: justamente se quiere saber qué pasa en un teléfono común.
- La prueba de internet directo usa el reloj de los teléfonos. Tienen que estar en hora automática.
