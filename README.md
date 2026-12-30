<p align="center"><img src="docs/promo/logo.png" alt="Bitácora de horas" width="600"></p>

<p align="center"><b>Las horas de trabajo en casas particulares, claras para los dos.</b><br>
Quien trabaja marca su llegada y su salida. Quien paga ve cuánto va el mes y de dónde sale.<br>
<a href="https://k0w415ki.github.io/bitacora-horas/">Ver la página</a></p>

---

**Bitácora de horas** es una app gratuita para Android, para quienes trabajan en casas particulares y para quienes les pagan. No hay cuentas ni servidor propio: los datos quedan en los dos teléfonos y pasan de uno al otro cifrados.

| Llegar | Irse | Cuánto va el mes | De dónde sale |
|---|---|---|---|
| ![](docs/pantallas/t1-afuera.png) | ![](docs/pantallas/t4-adentro.png) | ![](docs/pantallas/p1-principal.png) | ![](docs/pantallas/p3-detalle.png) |

> **Es una versión de prueba.** Se probó en dos teléfonos reales, pero falta usarla durante meses completos. Conviene llevar el papel en paralelo el primer mes. El cálculo es orientativo, no reemplaza el recibo de sueldo, y la app no pertenece a ARCA ni al Estado.

## Qué hace

- **Un toque al llegar y otro al irse.** Si hubo un olvido, la app pregunta. Todo se puede corregir, y queda guardado cómo estaba antes. Las horas las cambia solo quien trabaja.
- **La cuenta del mes.** Parte de la escala que publica ARCA y suma antigüedad, feriados, horas extra y viáticos. Todo se puede cambiar, y las dos partes ven cómo se calcula.
- **Se actualiza sola.** Busca la escala nueva y los feriados nacionales, controla que cierren y avisa cada cambio. Nunca baja el valor de la hora por su cuenta.
- **Preguntas y cierre.** Quien paga puede preguntar por un día, cerrar el mes y guardar un PDF. Un mes cerrado no se reabre: si algo cambia, pasa como ajuste al siguiente.
- **Varias casas y varias personas.** Cada vínculo tiene sus propios valores, y una casa nunca ve las horas de otra. También se puede compartir con la familia, solo para mirar.

## Cómo pasan los datos

Los teléfonos se vinculan una sola vez, en persona, escaneando cada uno el código del otro. Después la app los pasa sola, por la WiFi de la casa o por Bluetooth. Si los teléfonos no se encuentran, deja un paquete cerrado en un **buzón**: servidores públicos de terceros que no ven nombres, horas ni montos. Sí ven que hubo un envío, cuándo, de qué tamaño y desde qué conexión. Cada persona decide si lo usa.

La app no usa la ubicación, los contactos ni las fotos. En Android 11 y anteriores el sistema pide el permiso de ubicación para usar el Bluetooth. Más detalle en el [borrador de privacidad](docs/PRIVACIDAD.md).

## Instalarla

1. En los dos teléfonos, bajá `bitacora-horas.apk` de la [última versión](https://github.com/K0W415KI/bitacora-horas/releases/latest) y abrilo. Funciona en Android 8 o posterior.
2. Como todavía no está en Google Play, Android pide permiso para instalar desde el navegador y puede mostrar un aviso de Play Protect.
3. Abrila y elegí «Para anotar mis horas» en uno y «Para saber cuánto pagar» en el otro. La app acompaña el resto.

Las versiones siguientes las avisa la misma app.

**¿Algo no anda o falta?** Contalo en [Issues](https://github.com/K0W415KI/bitacora-horas/issues), sin nombres, montos ni capturas con datos reales: es público.

## English

**Bitácora de horas** ("hours logbook") is a free Android app for domestic workers and the households that employ them in Argentina. The worker taps on arrival and departure; the employer sees the month's hours and an estimate based on the official pay scale. No accounts and no server of our own: data stays on the two phones and travels end-to-end encrypted over local WiFi or Bluetooth, or through an encrypted mailbox on public servers that cannot read it. Beta. UI in Spanish.

## Para seguir el desarrollo

- [TRASPASO.md](TRASPASO.md): qué está hecho, qué falta y cómo seguir.
- [docs/PRUEBA.md](docs/PRUEBA.md): cómo instalar la app de prueba y qué probar.
- [PLAN.md](PLAN.md): el plan completo de la app.
- [docs/prototipo.html](docs/prototipo.html): prototipo navegable. Se abre en cualquier navegador.

En este repo no van datos reales de personas ni de recibos.

- [docs/PRIVACIDAD.md](docs/PRIVACIDAD.md): borrador de la política de privacidad.
- [docs/PUBLICAR.md](docs/PUBLICAR.md): lo que falta para Google Play.
- `docs/pantallas/`: cómo se ve, de día y de noche.

## Licencia

[Apache 2.0](LICENSE). La tipografía Rubik se distribuye bajo SIL Open Font License 1.1 ([detalle](NOTICE)).
