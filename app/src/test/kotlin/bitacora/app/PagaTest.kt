package bitacora.app

import android.app.NotificationManager
import android.content.Intent
import bitacora.calculo.Escala
import bitacora.calculo.Feriado
import bitacora.calculo.Par
import bitacora.calculo.Tipo
import bitacora.enlace.Cuadros
import bitacora.nucleo.Rol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Quien paga, y los dos teléfonos juntos: alta, vinculación, preguntas, ajustes, cierre y actualización. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class PagaTest : Base() {
    @Before fun permisos() = conPermisos()

    @Test fun `primer uso de quien trabaja, hasta quedar vinculada`() {
        abrir(); hay("¿Para qué vas a usar la app?"); tocar("Para anotar mis horas", "Seguir"); hay("Completá los nombres."); escribir("Ana", "Pablo"); tocar("Seguir"); hay("Hola, Ana", "La app en los dos teléfonos", "Huella o PIN")
        tocar("Instalar en el de Pablo"); hay("La app en el teléfono de Pablo", "Mandar el enlace"); tocar("Ya la tiene"); hay("Para saber cuánto pagar"); tocar("Seguir después"); hay("Llegué"); tocar("Vincular con el teléfono de Pablo")
        tocar("Vincular ahora"); hay("servidores públicos, de terceros"); tocar("Usar el buzón"); hay("Mostrale este código a Pablo")
        val t = Datos.elegido(ctx)!!; val p = pagador(); assertNull(p.nodo.vincular(t.nodo.invitacion("Ana").texto(), "Pablo")); Datos.elegir(ctx, t)
        tocar("Ya lo escaneó"); hay("Escaneá el código del teléfono de Pablo"); a.alta.leido("cualquier cosa"); hay("Ese código no es de esta app."); sinScroll()
        a.alta.leido(p.nodo.invitacion("Pablo").texto()); hay("Listo, ya están vinculados"); tocar("Seguir"); hay("Primeros pasos con Pablo", "Crear un PIN"); tocar("Ahora no"); hay("Ya está todo listo", "no usa tu ubicación", "agregala"); tocar("Empezar"); hay("Llegué"); assertTrue(t.nodo.vinculado); noHay("Vincular con")
    }

    @Test fun `primer uso de quien paga, con el valor de la escala`() {
        abrir(); tocar("Para saber cuánto pagar"); escribir("Pablo", "Ana"); tocar("Seguir", "No, es la primera vez"); hay("¿Qué trabajo hace Ana?"); tocar("Cuidado de personas", "No, vuelve a su casa", "Empieza ahora"); hay("Hola, Pablo", "Los días que viene"); tocar("Instalar en el de Ana", "Ya la tiene", "Vincular ahora", "Usar el buzón"); hay("Escaneá el código del teléfono de Ana")
        val p = Datos.elegido(ctx)!!; assertEquals(4518.27, p.casa!!.valorEn(hoy), 0.0); val t = trabajadora(); Datos.elegir(ctx, p)
        a.alta.leido(t.nodo.invitacion("Ana").texto()); hay("Ahora mostrale este a Ana"); tocar("Ya lo escaneó"); hay("te llegan solas"); tocar("Seguir", "Elegir los días", "Lunes", "4", "Guardar"); hay("Días y horas habituales"); tocar("Volver"); hay("Huella o PIN"); tocar("Ahora no", "Empezar"); hay("Diciembre", "A pagar, estimado", "$ 0", "Todavía no llegó nada")
    }

    @Test fun `las horas llegan, se corrigen, se preguntan y se contestan`() {
        val (t, p) = par(); t.cuaderno.llegar(hoy, "08:00", ms(hoy, 8)); pasar(p, t); pasar(t, p)
        abrir(p); hay("Hoy llegó a las 08:00", "Último dato: hoy, 08:00, por la WiFi de la casa.", "Sin novedades de 5 días"); t.cuaderno.salir(hoy, "12:30", ms(hoy)); pasar(t, p)
        for (d in listOf("02", "04", "09", "11")) t.dia("2026-12-$d", "08:00", "12:30"); t.cuaderno.marcar("2026-12-07", Tipo.NOVINO, 0.0, hoy, ms("2026-12-07")); pasar(t, p); abrir(p)
        hay("22 h 30 min", "$ 104.711"); noHay("corrigió"); noHay("Sin novedades") // 5 jornadas de 4,5 h más 3% de antigüedad
        t.cuaderno.cambiarHora("2026-12-09", 0, true, "13:30", hoy, "14:00", ms(hoy)); pasar(t, p); abrir(p); hay("Ana corrigió el miércoles 9"); tocar("Revisar"); hay("08:00 a 13:30", "08:00 a 12:30"); tocar("Preguntarle"); hay("Le preguntamos a Ana")
        pasar(p, t); a.aviso = ""; abrir(t); hay("Pablo pregunta por el miércoles 9"); tocar("Contestar"); hay("08:00 a 13:30"); tocar("Sí, está bien"); hay("Respondido."); noHay("pregunta por")
        pasar(t, p); abrir(p); noHay("corrigió"); tocar("Mes", "Miércoles 9"); hay("Lo que se anotó", "14/12 13:00"); assertTrue(p.cuentas!!.porRevisar().isEmpty())
        pasar(p, t); abrir(t); hay("Pablo ya tiene todo lo que anotaste."); hay("Diciembre", "23 h 30 min · $ 109.365")
    }

    @Test fun `cerrar el mes y pasar la diferencia al siguiente`() {
        val (t, p) = par(); for (d in listOf("02", "04", "07", "09", "11")) t.dia("2026-12-$d", "08:00", "12:30"); pasar(t, p); son("20:00", 31)
        abrir(p); tocar("Mes", "Cerrar diciembre"); hay("Todavía no se puede cerrar diciembre", "días sin novedades"); tocar("Volver")
        for (d in listOf("14", "16", "18", "21", "23", "28", "30")) t.dia("2026-12-$d", "08:00", "12:30"); pasar(t, p); abrir(p); tocar("Mes", "Viernes 25", "Ya lo hablamos: no se suma", "Cerrar diciembre", "Cerrar diciembre"); hay("Diciembre quedó cerrado.", "Diciembre, cerrado"); tocar("Mes"); hay("Recibo de sueldo")
        val fijo = p.casa!!.cierres.getValue("2026-12").total
        Reloj.ahora = { java.time.LocalDateTime.parse("2027-01-04T10:00:00") }; t.cuaderno.borrar("2026-12-30", ms("2027-01-04")); pasar(t, p)
        a.aviso = ""; abrir(p); hay("Enero", "- $ 20.942"); tocar("Revisar"); hay("sin anotar"); tocar("Está bien", "De dónde sale"); hay("Ajuste de diciembre"); tocar("Volver", "Mes", "Mes anterior"); hay("Diciembre 2026", bitacora.calculo.Textos.plata(fijo))
    }

    @Test fun `ajustes - todos los grupos abren, entran y guardan`() {
        val (t, p) = par(); t.dia("2026-12-02", "08:00", "12:30"); pasar(t, p); abrir(p); tocar("Ajustes", "Cómo se calcula")
        tocar("Viáticos", "Porcentaje"); tocar("1", "1", "Guardar"); hay("¿Desde cuándo rige?", "Si rige este mes: Con lo recibido, diciembre pasaría de"); tocar("Este mes"); hay("11%"); assertEquals(11.0, p.casa!!.reglasDe("2026-12").via, 0.0)
        tocar("Cómo se pagan", "Monto por jornada", "Desde enero"); assertEquals(bitacora.calculo.Viatico.PORCENTAJE, p.casa!!.reglasDe("2026-12").viaTipo); assertEquals(bitacora.calculo.Viatico.POR_JORNADA, p.casa!!.reglasDe("2027-02").viaTipo); hay("Así queda desde enero"); tocar("Volver"); hay("lo que rige hoy, en diciembre", "Cambia en enero")
        tocar("Recargos", "Hora extra", "2", "0"); hay("La ley fija 50% en días comunes. Es menos."); tocar("Guardar"); hay("Lo que pusiste es menos."); tocar("Este mes"); assertEquals(20.0, p.casa!!.reglasDe("2026-12").ext, 0.0); tocar("Antigüedad y viáticos sobre", "Volver", "Volver", "Volver")
        tocar("Valor hora", "Cargar un valor a mano", "Escribir el valor nuevo"); tocar("4", "0", "0", "0"); hay("Es menos que el mínimo de la escala"); tocar("⌫", "⌫", "⌫", "⌫", "5", "2", "0", "0", ",", "5", "Guardar"); hay("$ 5.200,50 la hora"); tocar("Desde el 1 de diciembre"); assertEquals(5200.5, p.casa!!.valorEn(hoy), 0.0)
        tocar("Categoría", "Supervisión"); hay("La hora pasaría a $ 5.002,21"); tocar("Dejar el valor como está"); assertEquals(5200.5, p.casa!!.valorEn(hoy), 0.0); tocar("Se actualiza", "Solo a mano", "Zona desfavorable", "Volver", "Volver")
        tocar("Días habituales", "Martes", "4", ",", "5", "Guardar"); assertEquals(4.5, p.casa!!.habituales[2]!!, 0.0); tocar("Hora de llegada", "+ 5 min", "Guardar"); assertEquals("08:05", p.casa!!.llegada); tocar("Volver")
        tocar("Feriados", "enero"); hay("Año Nuevo"); tocar("diciembre", "Navidad", "Es un puente"); assertTrue(p.casa!!.feriados["2026-12-25"]!!.puente); tocar("Navidad", "Quitar"); assertFalse("2026-12-25" in p.casa!!.feriados); tocar("Volver")
        tocar("Más", "Cómo pasan", "2. Bluetooth", "Servidores"); hay("nos.lol", "De repuesto: relay.damus.io"); tocar("Agregar uno"); escribir("relay.ejemplo.com"); tocar("Seguir"); hay("En uso: relay.ejemplo.com"); tocar("Quitar uno", "nos.lol"); noHay("nos.lol"); tocar("Volver", "Volver", "Volver"); assertFalse(p.casa!!.bluetooth); assertTrue("los caminos no son parte de la cuenta", p.casa!!.historial.none { "Bluetooth" in it })
        tocar("Cómo se calcula", "Redondeo", "Minuto exacto", "Volver", "Aguinaldo y sumas", "Suma por única vez", "9", "0", "0", "Guardar"); assertEquals(900.0, p.casa!!.unicas["2026-12"]!!, 0.0); tocar("Volver", "Feriado y enfermedad", "Volver", "Antigüedad", "Volver", "Volver", "Quién puede ver", "Qué ve Ana"); assertFalse(p.casa!!.veMonto)
        tocar("Volver", "Más", "Historial"); hay("Ana ve solo las horas."); tocar("Anteriores", "Volver", "Escala y feriados", "Volver", "Nombres"); escribir("Ana", "Pablo", "Lo de Pablo"); tocar("Seguir"); hay("Lo de Pablo")
        pasar(p, t); abrir(t); noHay("$"); hay("Diciembre, hasta hoy"); tocar("Ajustes", "Buzón", "Dejar de usar el buzón"); assertFalse(t.nodo.usaBuzon); tocar("Más", "Cambio", "Volver", "Volver", "Recordar la salida"); hay("sí")
    }

    private fun escala(f: Double): Escala = bitacora.calculo.Escalas.INICIAL.mapValues { (_, p) -> Par(p.conRetiro?.let { bitacora.calculo.Calculo.r2(it * f) }, p.sinRetiro?.let { bitacora.calculo.Calculo.r2(it * f) }) }

    @Test fun `la escala nueva se aplica sola, avisa a los dos y se puede volver atras`() {
        val (t, p) = par(); pasar(p, t); Reloj.ahora = { java.time.LocalDateTime.parse("2027-01-04T10:00:00") }
        abrir(p); hay("Falta el valor hora de enero"); tocar("Ver"); hay("Mientras tanto rige $ 4.518,27"); tocar("Volver")
        val pedidos = ArrayList<String>(); Actualizador.fuente = object : Actualizador.Fuente { override fun escala(mes: String): Pair<String, Escala>? = (mes to escala(1.02)).also { pedidos += mes }; override fun feriados(anio: Int) = mapOf("2027-01-15" to Feriado("Feriado de ejemplo"), "2027-01-01" to Feriado("Año Nuevo")) }
        Actualizador.correr(ctx); assertEquals(listOf("2027-01"), pedidos); assertEquals(4608.64, p.casa!!.valorEn("2027-01-04"), 0.0); assertEquals(4518.27, p.casa!!.valorEn("2026-12-31"), 0.0)
        abrir(p); hay("La hora se actualizó sola"); noHay("Falta el valor hora"); tocar("Ver"); hay("Pasó todos los controles"); tocar("Entendido"); hay("Se agregó un feriado nacional"); tocar("Ver", "Entendido")
        pasar(p, t); abrir(t); hay("Cambió el valor de tu hora"); tocar("Ver"); hay("Tu hora ahora vale $ 4.608,64. Antes valía $ 4.518,27."); tocar("Entendido"); noHay("Cambió el valor")
        // Una que no cierra no se aplica; volver atrás restaura el valor.
        Reloj.ahora = { java.time.LocalDateTime.parse("2027-02-02T10:00:00") }; Actualizador.aplicarEscala(ctx, p, escala(1.5), "2027-02"); assertEquals(4608.64, p.casa!!.valorEn("2027-02-02"), 0.0); abrir(p); hay("Llegó la escala de febrero, pero no cierra"); tocar("Ver", "Entendido")
        Actualizador.aplicarEscala(ctx, p, escala(1.03), "2027-02"); assertTrue(p.casa!!.valorEn("2027-02-02") > 4608.64); abrir(p); tocar("Ver", "Volver al anterior"); assertEquals(4608.64, p.casa!!.valorEn("2027-02-02"), 0.0); assertTrue(p.casa!!.historial.last().startsWith("Se volvió"))
    }

    @Test fun `varias casas y personas - no se mezclan y no se esta en dos a la vez`() {
        val (t, p) = par(); val eva = Datos.nuevo(ctx, Rol.ENVIA, "Ana", "Eva"); abrir(t); tocar("Llegué"); hay("Casa de Pablo"); tocar("Casa de Pablo"); hay("¿Cuál querés ver?", "Casa de Eva"); tocar("Casa de Eva"); hay("Casa de Eva", "Llegué")
        son("09:00"); tocar("Llegué"); hay("Todavía figurás en Casa de Pablo"); tocar("Marcar la salida y entrar acá"); hay("Llegaste a las 09:00"); assertEquals("09:00", t.nodo.libro.vigente(hoy)!!.tramos.single().sale); assertTrue(eva.trabajando)
        pasar(t, p); val otro = Datos.nuevo(ctx, Rol.RECIBE, "Pablo", "Luz", casa().copy(trabaja = "Luz")); abrir(otro); tocar("Luz"); hay("Entre todas las personas", "le pago"); assertEquals(4, Datos.vinculos(ctx).size)
        tocar("Agregar otra"); hay("Otra casa donde trabajo"); tocar("Volver", "Volver", "Ajustes", "Más", "Dejar de usar"); hay("¿Dejar de usar la app con Luz?"); tocar("Borrar de este teléfono"); assertEquals(3, Datos.vinculos(ctx).size)
    }

    @Test fun `varias empleadas con varios empleadores - cada par es independiente`() {
        // Ana y Luz trabajan las dos en lo de Pablo y en lo de Eva.
        class Par(val t: Vinculo, val p: Vinculo)
        val pares = listOf("Ana" to "Pablo", "Ana" to "Eva", "Luz" to "Pablo", "Luz" to "Eva").mapIndexed { i, (trabaja, paga) ->
            val t = Datos.nuevo(ctx, Rol.ENVIA, trabaja, paga); val p = Datos.nuevo(ctx, Rol.RECIBE, paga, trabaja, casa().copy(trabaja = trabaja, paga = paga, nombre = "Casa de $paga"))
            assertNull(p.nodo.vincular(t.nodo.invitacion(trabaja).texto(), paga)); assertNull(t.nodo.vincular(p.nodo.invitacion(paga).texto(), trabaja)); t.dia("2026-12-02", "08:00", "%02d:00".format(9 + i)); Par(t, p)
        }
        pares.forEach { pasar(it.p, it.t) }; pares.forEach { pasar(it.t, it.p) }
        pares.forEachIndexed { i, x -> assertEquals(i + 1.0, x.p.horasDelMes("2026-12"), 0.0); assertEquals(x.t.titulo, x.p.casa!!.nombre) }
        // Lo de una no lo puede abrir otra.
        for (x in pares) for (y in pares) if (x !== y) assertNull(y.p.nodo.llaves!!.abrir("paquete", x.t.nodo.llaves!!.cifrar("paquete", Sincro.mensaje(ctx, x.t))))
        pares[0].p.configurar { it.copy(veMonto = false) }; assertTrue(pares[2].p.casa!!.veMonto)
        abrir(pares[0].p); tocar("Ajustes", "A quiénes les pago"); hay("Ana", "Luz", "Entre todas las personas", "Agregar otra persona"); noHay("Casa de"); tocar("Agregar otra persona"); noHay("casa donde trabajo"); tocar("Volver", "Volver", "Hoy", "Ana"); hay("¿Cuál querés ver?", "Casa de Pablo", "Ana"); noHay("Luz"); tocar("Ver más"); hay("Casa de Eva", "Luz"); noHay("Ana")
        abrir(pares[0].t); tocar("Ajustes", "Mis casas"); hay("Casa de Eva", "Agregar otra casa"); noHay("le pago"); noHay("Entre todas"); tocar("Volver", "Más", "También le pago"); hay("¿Quién es la otra persona?"); tocar("Volver"); hay("Copiar")
    }

    @Test fun `no se vincula el codigo de otra persona por error`() {
        val (t, p) = par(); val luz = Datos.nuevo(ctx, Rol.RECIBE, "Pablo", "Luz", casa().copy(trabaja = "Luz")); abrir(luz)
        a.alta.leido(t.nodo.invitacion("Ana").texto()); hay("Ese código ya está vinculado con Ana."); assertFalse(luz.nodo.vinculado)
        val eva = Datos.nuevo(ctx, Rol.ENVIA, "Eva", "Pablo"); Datos.elegir(ctx, luz); a.alta.leido(eva.nodo.invitacion("Eva").texto()); hay("¿Es el teléfono de Luz?", "«Eva»"); tocar("No, escanear otro"); assertFalse(luz.nodo.vinculado)
        val buena = Datos.nuevo(ctx, Rol.ENVIA, "Luz María", "Pablo"); Datos.elegir(ctx, luz); a.alta.leido(buena.nodo.invitacion("Luz María").texto()); hay("Ahora mostrale este a Luz"); assertTrue(luz.nodo.vinculado); assertTrue(p.nodo.vinculado)
        abrir(p); tocar("Ajustes", "A quiénes les pago", "Agregar otra persona"); escribir("ana"); tocar("Seguir"); hay("Ya tenés a ana")
    }

    private fun pin(x: String) = x.forEach { tocar(it.toString()) }
    @Test fun `sumar una segunda casa desde el nombre de arriba`() {
        val (t, p) = par(); Datos.quitar(ctx, p); abrir(t); tocar("Casa de Pablo"); hay("Tu casa"); tocar("Agregar otra casa"); hay("¿De quién es la otra casa?"); escribir("Eva"); tocar("Seguir"); hay("Hola, Ana", "Instalar en el de Eva")
        tocar("Seguir después"); hay("Casa de Eva", "Vincular con el teléfono de Eva"); tocar("Ajustes", "Mis casas"); hay("Casa de Pablo", "Casa de Eva"); tocar("Volver"); hay("Mis casas"); assertTrue(t.nodo.vinculado); assertEquals(2, Datos.vinculos(ctx).size)
    }

    @Test fun `el PIN se crea, se pide al volver y frena los intentos`() {
        val (t, _) = par(); abrir(t); tocar("Ajustes", "La app", "Huella y PIN", "Crear un PIN"); pin("1111"); hay("muy fácil"); pin("1234"); hay("muy fácil"); pin("2580"); hay("Repetilo"); pin("2581"); hay("No coincidieron"); pin("2580"); pin("2580"); hay("Listo: ya hay que entrar con el PIN.")
        assertFalse("el PIN no se guarda", ctx.getSharedPreferences("candado", 0).all.values.any { "2580" in it.toString() })
        var ya = 100_000L; Candado.ahora = { ya }; Candado.salir(); ya += 30_000; assertFalse(Candado.pide(ctx)); ya += 31_000; assertTrue(Candado.pide(ctx)); Candado.cerrar()
        // Al abrir de nuevo no se ve nada y aparece la pantalla del PIN.
        val c = Robolectric.buildActivity(MainActivity::class.java).setup(); assertEquals(android.view.View.INVISIBLE, c.get().findViewById<android.view.View>(android.R.id.content).visibility); assertEquals(Bloqueo::class.java.name, shadowOf(c.get()).nextStartedActivity.component!!.className)
        repeat(4) { assertFalse(Candado.probar(ctx, "0000")) }; assertEquals(0, Candado.espera(ctx)); assertFalse(Candado.probar(ctx, "0000")); assertEquals(30, Candado.espera(ctx)); assertFalse("durante la espera no sirve ni el bueno", Candado.probar(ctx, "2580"))
        ya = 5_000; assertEquals("al reiniciar se espera de nuevo, y termina", 30, Candado.espera(ctx)); ya += 30_000; assertFalse(Candado.probar(ctx, "0000")); assertEquals(60, Candado.espera(ctx)); ya += 60_000
        val b = Robolectric.buildActivity(Bloqueo::class.java).setup().get(); val teclas = { vistas(b.window.decorView).filterIsInstance<android.widget.Button>() }; assertTrue(teclas().any { it.text == "Olvidé mi PIN" }); "2580".forEach { n -> teclas().first { it.text == n.toString() }.performClick() }
        assertTrue(b.isFinishing); assertFalse(Candado.pide(ctx)); c.pause().resume(); assertEquals(android.view.View.VISIBLE, c.get().findViewById<android.view.View>(android.R.id.content).visibility)
        abrir(t); tocar("Ajustes", "La app", "Huella y PIN", "Dejar de pedirlo"); pin("2580"); hay("Ya no se pide para entrar."); assertFalse(Candado.activo(ctx))
    }

    @Test fun `quien trabaja contesta por los dias vacios y los feriados`() {
        val (t, p) = par(); pasar(p, t); son("08:00", 25); abrir(t); hay("Hoy es feriado: Navidad", "Hoy es feriado. ¿Trabajás?"); tocar("Contestar", "No, es feriado"); hay("Anotado: viernes 25, fue feriado."); assertEquals(4.5, t.nodo.libro.vigente("2026-12-25")!!.horas, 0.0)
        hay("El miércoles 2 no anotaste nada"); tocar("Contestar", "No trabajé"); hay("El viernes 4 no anotaste nada"); tocar("Contestar", "Sí, anotarlo", "Guardar", "Guardar"); assertEquals("12:30", t.nodo.libro.vigente("2026-12-04")!!.tramos.single().sale)
    }

    @Test fun `pasar con la camara y cambiar de telefono`() {
        val (t, p) = par(); t.dia("2026-12-02", "08:00", "12:00"); val j = Cuadros.Junta(); var b: ByteArray? = null
        for (x in Cuadros.partir(t.nodo.llaves!!.cifrar("paquete", Sincro.mensaje(ctx, t)))) { assertEquals(x, leerQr(x)); b = j.sumar(x) ?: b }; Sincro.llego(ctx, p, p.nodo.llaves!!.abrir("paquete", b!!)!!, "un código en pantalla"); assertEquals(1, p.nodo.libro.dias().size)
        assertEquals(t.nodo.invitacion("Ana").texto(), leerQr(t.nodo.invitacion("Ana").texto())); abrir(t); tocar("Ajustes", "Más", "Pasar mis horas", "Mostrar el mío"); hay("Que Pablo lo escanee")
        // Pablo reinstala: arranca sin valores y le vuelven.
        val p2 = pagador(null); assertNull(p2.nodo.vincular(t.nodo.invitacion("Ana").texto(), "Pablo")); pasar(p, t); assertNull(p2.nodo.vincular(t.nodo.invitacion("Ana").texto(), "Pablo")); abrir(p2); hay("Esperando los datos de Ana")
        assertNull(t.nodo.vincular(p2.nodo.invitacion("Pablo").texto(), "Ana")); pasar(p2, t); pasar(t, p2); abrir(p2); hay("A pagar, estimado"); assertEquals(1, p2.nodo.libro.dias().size)
    }
    /** Con la cámara cada cuadro sale distinto; acá se imita girando un poco la imagen y cambiando el tamaño. */
    private fun leerQr(t: String): String? {
        val b = Codigos.imagen(t)
        for (e in listOf(4.0, 4.7, 5.6)) for (g in listOf(0.0, 0.03, -0.05)) {
            val w = (b.width * e * 1.15).toInt(); val c = Math.cos(g); val s = Math.sin(g)
            val px = IntArray(w * w) { val x = it % w - w / 2.0; val y = it / w - w / 2.0; val u = ((x * c - y * s) / e + b.width / 2.0).toInt(); val v = ((x * s + y * c) / e + b.width / 2.0).toInt(); if (u in 0 until b.width && v in 0 until b.width) b.getPixel(u, v) else -1 }
            Codigos.leer(com.google.zxing.RGBLuminanceSource(w, w, px))?.let { return it }
        }
        return null
    }

    @Test fun `los codigos se leen siempre`() { val r = java.util.Random(5); repeat(25) { val t = Cuadros.partir(ByteArray(300).also { r.nextBytes(it) }).single(); assertEquals(t, leerQr(t)) } }

    @Test fun `el aviso de la jornada aparece, pregunta y se va`() {
        val (t, _) = par(); t.cuaderno.llegar(hoy, "08:00", 1); val s = Robolectric.buildService(Jornada::class.java, Intent().putExtra("v", t.id)).create().startCommand(0, 1); val sh = shadowOf(s.get())
        assertEquals("Estás trabajando", sh.lastForegroundNotification.extras.getString("android.title")); assertEquals("Me voy", sh.lastForegroundNotification.actions.single().title); assertEquals(t.id, Jornada.activa)
        son("12:00"); s.withIntent(Intent("bitacora.app.ME_VOY").putExtra("v", t.id)).startCommand(0, 2); assertFalse(t.trabajando); assertEquals("Te fuiste", sh.lastForegroundNotification.extras.getString("android.title")); s.destroy(); assertEquals("", Jornada.activa)
    }

    @Test fun `despues de un encuentro se deja de buscar, pero lo nuevo se sigue esperando`() {
        val (t, p) = par(); t.dia("2026-12-02", "08:00", "12:00"); pasar(t, p); pasar(p, t); pasar(t, p); assertFalse(p.nodo.pendiente)
        val nuevo = anuncioBt(p.nodo.llaves!!, true); val tranquilo = anuncioBt(p.nodo.llaves!!, false); assertNotEquals(nuevo, tranquilo)
        Escaneo.pausar(ctx, p, true); assertEquals("un «Me voy» no se puede perder", listOf(nuevo), Escaneo.buscados(ctx))
        p.p.edit().remove("encuentroT").commit(); p.configurar { c -> c.con { copy(veMonto = false) } }; assertEquals("en la pausa no se insiste con lo propio", listOf(nuevo), Escaneo.buscados(ctx))
        Escaneo.sinPausa(ctx); assertEquals("con algo para darle, sirve cualquiera", listOf(nuevo, tranquilo), Escaneo.buscados(ctx))
        Escaneo.pausar(ctx, p, false); assertTrue("después de una falla se espera", Escaneo.buscados(ctx).isEmpty())
        Escaneo.sinPausa(ctx); p.configurar { c -> c.con { copy(bluetooth = false) } }; assertTrue(Escaneo.buscados(ctx).isEmpty())
    }

    @Suppress("DEPRECATION") @Test fun `la tarea de fondo declara que usa la red y reemplaza a la que no lo decia`() {
        par(); val js = ctx.getSystemService(android.app.job.JobScheduler::class.java); js.cancelAll()
        js.schedule(android.app.job.JobInfo.Builder(Tarea.ID, android.content.ComponentName(ctx, Tarea::class.java)).setPeriodic(15 * 60_000L).build())
        Tarea.programar(ctx); assertEquals(android.app.job.JobInfo.NETWORK_TYPE_ANY, js.getPendingJob(Tarea.ID)!!.networkType); assertEquals(android.app.job.JobInfo.NETWORK_TYPE_NONE, js.getPendingJob(Tarea.SIN_RED)!!.networkType)
    }

    @Test fun `en el PDF un renglon largo sigue abajo y no se sale de la hoja`() {
        val t = "Martes 29   08:00 a 09:00 y 10:00 a 11:00 y 12:00 a 13:00 y 14:00 a 15:00"; val r = Informe.partir(t, 30f) { it.length.toFloat() }
        assertTrue(r.size > 1); assertTrue(r.all { it.length <= 30 }); assertEquals(t, r.joinToString(" ")); assertEquals(listOf("corto"), Informe.partir("corto", 30f) { it.length.toFloat() })
    }

    @Test fun `un dia con muchas entradas entra en la pantalla`() {
        val t = trabajadora(); for (h in 8..15) { son("%02d:00".format(h)); t.cuaderno.llegar(hoy, "%02d:00".format(h), ms(hoy, h)); t.cuaderno.salir(hoy, "%02d:30".format(h), ms(hoy, h)) }
        son("16:00"); abrir(t); tocar("Mes", "Lunes 14"); hay("Entradas 5 a 8, de 8", "15:30"); tocar("Ver las anteriores"); hay("Entradas 1 a 4, de 8", "08:30"); tocar("Ver las últimas", "Volver", "Volver")
    }

    @Test fun `la version nueva se reconoce y avisa en los dos papeles`() {
        assertEquals("0.4", Version.deDireccion("https://github.com/K0W415KI/bitacora-horas/releases/tag/v0.4")); assertNull(Version.deDireccion("https://github.com/K0W415KI/bitacora-horas/releases")); assertNull(Version.deDireccion(null)); assertNull(Version.deDireccion("https://github.com/x/releases/tag/v1/../../mal"))
        assertTrue(Version.esNueva("0.10", "0.9")); assertTrue(Version.esNueva("1.0", "0.9.9")); assertFalse(Version.esNueva("0.4", "0.4.0")); assertFalse(Version.esNueva("0.3", "0.4"))
        val (t, p) = par(); 
        Version.fuente = object : Version.Fuente { override fun ultima() = "99.0"; override fun bajar(version: String, destino: java.io.File, avance: (Int) -> Unit) = false }
        abrir(p); noHay("versión nueva"); ctx.getSharedPreferences("version", 0).edit().putString("nueva", "99.0").commit()
        abrir(t); son("08:01"); Datos.elegir(ctx, p); abrir(p); assertEquals("99.0", Version.disponible(ctx))
        a.versionNueva(); hay("Hay una versión nueva", "Tus horas y tus ajustes quedan como están.", "Android pide un permiso"); sinScroll(); tocar("Volver")
        ctx.getSharedPreferences("version", 0).edit().putString("nueva", "0.1").commit(); assertNull("una más vieja no se ofrece", Version.disponible(ctx))
    }

    @Test fun `la app dice su version, busca una nueva y confirma cuando se actualizo`() {
        val (t, p) = par(); val esta = Version.actual(ctx)
        for ((v, quien) in listOf(t to "Pablo", p to "Ana")) {
            abrir(v); tocar("Ajustes", "La app"); hay("Bitácora de horas $esta", "Permisos", "Avisos", "Privacidad", "Buscar una versión nueva"); tocar("Privacidad"); hay("Solo los ven vos, la persona con la que te vinculaste y la familia"); tocar("Volver", "Volver"); hay("La app\n$esta"); tocar("Volver")
        }
        ctx.getSharedPreferences("version", 0).edit().putString("nueva", "99.0").commit(); abrir(t); tocar("Ajustes"); hay("hay nueva"); tocar("La app"); hay("Ya salió la versión 99.0."); tocar("Actualizar"); hay("Hay una versión nueva"); tocar("Volver"); hay("La app")
        assertNull(Version.recienActualizada(ctx)); ctx.getSharedPreferences("version", 0).edit().putString("vista", "0.1").putString("nueva", esta).commit()
        abrir(t); hay("Listo: ya tenés la versión $esta."); abrir(t); noHay("Listo: ya tenés")
    }

    @Test fun `actualizar baja la ultima aunque el aviso guardado sea de una anterior`() {
        ctx.getSharedPreferences("version", 0).edit().putString("nueva", "98.0").commit(); var bajada = ""; var como = ""
        Version.fuente = object : Version.Fuente { override fun ultima() = "99.0"; override fun bajar(version: String, destino: java.io.File, avance: (Int) -> Unit): Boolean { bajada = version; destino.writeText("apk"); return true } }
        Version.actualizar(ctx, { }, { como = "lista" }) { como = it }
        for (i in 1..100) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); if (como.isNotEmpty()) break; Thread.sleep(20) }
        assertEquals("99.0", bajada); assertEquals("lista", como)
        assertEquals("apk", org.robolectric.Robolectric.setupContentProvider(Paquete::class.java, "bitacora.horas.paquete").openFile(Version.instalador(ctx).data!!, "r").let { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).use { x -> String(x.readBytes()) } })
    }

    @Test fun `guardar encima de lo que ya habia`() {
        val (t, _) = par(); t.dia("2026-12-02", "08:00", "12:00"); t.dia("2026-12-04", "08:00", "12:30"); Datos.soltar(); assertEquals(2, Datos.vinculos(ctx).first { it.id == t.id }.nodo.libro.dias().size)
    }

    @Test fun `con la app cerrada, las novedades avisan`() {
        val (t, p) = par(); pasar(p, t); t.dia("2026-12-02", "08:00", "12:00", hoy); pasar(t, p); val nm = shadowOf(ctx.getSystemService(NotificationManager::class.java)); assertTrue(nm.allNotifications.any { it.extras.getString("android.title") == "Ana corrigió el miércoles 2" })
    }

    // Fallas encontradas al usarla en los dos papeles

    private fun aviso(s: org.robolectric.android.controller.ServiceController<Jornada>, que: String) = shadowOf(s.get()).lastForegroundNotification.extras.getString("android.$que")

    @Test fun `un aviso viejo de una casa que ya no esta no cierra la app`() {
        val t = trabajadora(); t.cuaderno.llegar(hoy, "08:00", ms(hoy, 8)); val s = Robolectric.buildService(Jornada::class.java, Intent().putExtra("v", t.id)).create().startCommand(0, 1); assertEquals(t.id, Jornada.activa)
        Datos.quitar(ctx, t); assertEquals("el aviso se va con la casa", "", Jornada.activa); assertTrue(shadowOf(s.get()).isStoppedBySelf)
        t.nodo.cambiar { it } // un camino que estaba a medio recibir: no falla ni vuelve a crear los archivos
        assertFalse(java.io.File(ctx.filesDir, "v/${t.id}").exists())
        val otra = Datos.nuevo(ctx, Rol.ENVIA, "Ana", "Eva"); otra.cuaderno.llegar(hoy, "08:00", ms(hoy, 8)); son("09:00")
        val s2 = Robolectric.buildService(Jornada::class.java, Intent("bitacora.app.ME_VOY").putExtra("v", t.id)).create().startCommand(0, 1)
        assertTrue("Android exige pasar por un aviso antes de cerrar", shadowOf(s2.get()).isForegroundStopped); assertTrue(shadowOf(s2.get()).isStoppedBySelf); assertTrue("no marca la salida de otra casa", otra.trabajando)
    }

    @Test fun `me voy desde el aviso - de noche se anota, muy tarde se pregunta`() {
        val t = trabajadora(); son("22:00", 13); t.cuaderno.llegar("2026-12-13", "22:00", ms("2026-12-13", 22)); son("02:00")
        val s = Robolectric.buildService(Jornada::class.java, Intent().putExtra("v", t.id)).create().startCommand(0, 1); assertEquals("Estás trabajando", aviso(s, "title")); assertTrue("ayer a las 22:00" in aviso(s, "text")!!)
        s.withIntent(Intent("bitacora.app.ME_VOY").putExtra("v", t.id)).startCommand(0, 2); assertEquals("Te fuiste", aviso(s, "title"))
        assertEquals("23:59", t.nodo.libro.vigente("2026-12-13")!!.tramos.single().sale); assertEquals("02:00", t.nodo.libro.vigente(hoy)!!.tramos.single().sale); s.destroy()
        son("08:00", 15); t.cuaderno.llegar("2026-12-15", "08:00", ms("2026-12-15", 8)); son("21:00", 15)
        val s2 = Robolectric.buildService(Jornada::class.java, Intent("bitacora.app.ME_VOY").putExtra("v", t.id)).create().startCommand(0, 1)
        assertEquals("¿A qué hora te fuiste?", aviso(s2, "title")); assertTrue("no se inventa la hora", t.trabajando); s2.destroy()
    }

    @Test fun `de madrugada la puerta sigue abierta y se sale con un toque`() {
        val t = trabajadora(); son("21:00", 13); abrir(t); tocar("Llegué"); son("02:00"); abrir(t); hay("Llegaste ayer a las 21:00", "Me voy"); noHay("Falta la salida"); noHay("Llegué")
        tocar("Me voy"); hay("Anotamos tu salida: hoy, 02:00.", "Listo por hoy"); assertEquals(5.0, t.horasDelMes("2026-12"), 0.0); tocar("Borrar esta salida"); hay("Llegaste ayer a las 21:00")
    }

    @Test fun `trabajar de noche - la salida es del dia siguiente`() {
        val t = trabajadora(); son("21:00", 13); abrir(t); tocar("Llegué"); son("06:00"); abrir(t); hay("Falta la salida del domingo 13"); tocar("Contestar", "Recién ahora, 06:00"); hay("Anotamos tu salida: hoy, 06:00.", "Diciembre, hasta hoy", "9 h")
        tocar("Borrar esta salida"); assertNull(t.nodo.libro.vigente(hoy)); assertNull(t.nodo.libro.vigente("2026-12-13")!!.tramos.single().sale)
        tocar("Contestar", "Ayer, antes de medianoche", "23:59", "Guardar"); assertEquals("23:59", t.nodo.libro.vigente("2026-12-13")!!.tramos.single().sale)
    }

    @Test fun `quien trabaja ve el mes que ya paso y lo copia`() {
        val (t, p) = par(); t.dia("2026-12-02", "08:00", "12:30"); pasar(p, t); Reloj.ahora = { java.time.LocalDateTime.parse("2027-01-02T10:00:00") }; abrir(t); hay("Enero, hasta hoy", "0 h")
        tocar("Mes", "Mes anterior"); hay("Mi diciembre 2026", "4 h 30 min · $ 20.942"); assertEquals("falta anotarlo", enCalendario("Viernes 4")); tocar("Viernes 4"); hay("Viernes 4 de diciembre: ¿qué anotamos?"); tocar("Volver"); hay("Mi diciembre 2026"); tocar("Volver")
        tocar("Ajustes", "Más", "Copiar", "Diciembre 2026"); assertTrue(ctx.getSystemService(android.content.ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.startsWith("Diciembre 2026\nMiércoles 2: 08:00 a 12:30"))
    }

    @Test fun `lo que se acaba de hacer se dice un rato y no tapa como esta todo`() {
        val t = trabajadora(); val eva = Datos.nuevo(ctx, Rol.ENVIA, "Ana", "Eva"); abrir(t); tocar("Llegué"); hay("Anotamos tu llegada: 08:00.", "Borrar esta llegada")
        a.ver(eva); a.inicio(); noHay("Anotamos"); a.ver(t); a.inicio(); noHay("Anotamos")
        son("12:00"); tocar("Me voy"); hay("Anotamos tu salida"); son("12:03"); a.inicio(); noHay("Anotamos"); noHay("Borrar esta salida"); hay("Vincular con el teléfono de Pablo")
    }

    @Test fun `el calendario de quien paga, y un dia que se borro mientras se miraba`() {
        val (t, p) = par(); t.dia("2026-12-02", "08:00", "12:30"); t.cuaderno.marcar("2026-12-04", Tipo.ENFERMA, 4.5, hoy, ms("2026-12-04")); pasar(t, p); abrir(p); tocar("Mes")
        hay("Diciembre", "Trabajó", "4,5 h", "enferm."); assertEquals("falta anotarlo", enCalendario("Lunes 7")); tocar("Lunes 7"); hay("Ana no anotó nada ese día."); tocar("Volver")
        t.cuaderno.borrar("2026-12-02", ms(hoy)); pasar(t, p); tocar("Miércoles 2"); hay("sin anotar", "Lo borró"); tocar("Volver", "Mes anterior"); hay("Noviembre"); tocar("Hoy"); hay("Diciembre, hasta hoy")
        val luz = Datos.nuevo(ctx, Rol.RECIBE, "Pablo", "Luz", casa().copy(trabaja = "Luz")); luz.nodo.vincular(Datos.nuevo(ctx, Rol.ENVIA, "Luz", "Pablo").nodo.invitacion("Luz").texto(), "Pablo"); a.ver(luz); a.inicio(); hay("Diciembre", "Falta revisar algo de Ana"); tocar("Ver"); hay("Ana corrigió el miércoles 2")
    }

    @Test fun `quien paga elige los dias habituales o dice que no hay`() {
        val t = trabajadora(); val p = pagador(casa().copy(habituales = emptyMap(), confirmado = "2026-12")); p.nodo.vincular(t.nodo.invitacion("Ana").texto(), "Pablo"); abrir(p)
        hay("¿Qué días viene Ana?"); tocar("Elegir", "Elegir los días"); hay("Días y horas habituales"); tocar("Volver", "Volver", "Elegir", "No tiene días fijos"); noHay("¿Qué días viene Ana?")
        tocar("Mes", "Cerrar diciembre"); hay("No hay nada anotado en diciembre.")
    }

    @Test fun `si dijo que no trabajaba y al final trabaja`() {
        val t = trabajadora(); t.cuaderno.marcar(hoy, Tipo.NOVINO, 0.0, hoy, ms(hoy, 7)); abrir(t); tocar("Al final trabajo"); hay("Llegaste a las 08:00"); assertTrue(t.trabajando)
    }

    @Test fun `el PDF se guarda aunque Android haya cerrado la app al elegir la carpeta`() {
        val (t, p) = par(); t.dia("2026-12-02", "08:00", "12:30"); pasar(t, p); Datos.elegir(ctx, p); val uno = Robolectric.buildActivity(MainActivity::class.java).setup(); a = uno.get(); tocar("De dónde sale", "Guardar en PDF")
        val estado = android.os.Bundle(); uno.saveInstanceState(estado).pause().stop().destroy(); val dos = Robolectric.buildActivity(MainActivity::class.java).create(estado).start(); a = dos.get(); var hecho = ""; a.informe = { _, x, m -> hecho = "${x.id} $m" }
        val u = android.net.Uri.parse("content://prueba/x.pdf"); shadowOf(ctx.contentResolver).registerOutputStream(u, java.io.ByteArrayOutputStream()); shadowOf(a).receiveResult(shadowOf(uno.get()).nextStartedActivityForResult.intent, android.app.Activity.RESULT_OK, Intent().setData(u)); dos.resume(); hay("Guardado."); assertEquals("${p.id} 2026-12", hecho)
    }

    @Test fun `el recibo de un mes cerrado pide los datos una vez y suma justo`() {
        val (t, p) = par(); t.dia("2026-12-02", "08:00", "12:30"); t.dia("2026-12-09", "08:00", "12:00"); pasar(t, p); p.configurar { bitacora.calculo.Cuentas(it, p.nodo.libro).cerrar("2026-12", hoy) }
        abrir(p); tocar("Mes", "Recibo de sueldo"); hay("Tus datos para el recibo"); tocar("Seguir"); hay("Completá los datos.")
        escribir("Pérez Pablo", "20-12345678-9", "Calle 1"); tocar("Seguir"); hay("no es válido"); escribir("Pérez Pablo", "20123456786", "Calle 1"); tocar("Seguir"); hay("Los datos de Ana")
        escribir("Gómez Ana", "27-12345678-0"); tocar("Seguir"); hay("Recibo de diciembre", "8 h 30 min", "Total"); assertEquals("20-12345678-6", p.recibo!!.cuit)
        for (x in listOf(false, true)) assertEquals(Recibo.total(p, "2026-12", x), Recibo.conceptos(p, "2026-12", x).sumOf { it.second }, 0.005)
        assertEquals(p.cuentas!!.total("2026-12"), Recibo.total(p, "2026-12", false), 0.0)
        assertFalse("los datos del recibo no viajan", "12345678" in String(Sincro.mensaje(ctx, p)))
        var hecho = ""; a.recibo = { _, _, m, ag -> hecho = "$m $ag" }; val u = android.net.Uri.parse("content://prueba/r.pdf")
        for ((boton, espera) in listOf("Guardar el recibo" to "2026-12 false", "Recibo\ndel aguinaldo" to "2026-12 true")) {
            shadowOf(ctx.contentResolver).registerOutputStream(u, java.io.ByteArrayOutputStream()); tocar(boton); shadowOf(a).receiveResult(shadowOf(a).nextStartedActivityForResult.intent, android.app.Activity.RESULT_OK, Intent().setData(u)); assertEquals(espera, hecho); hay("Guardado."); tocar("Mes", "Recibo de sueldo")
        }
    }

    @Test fun `el tamano de la letra se elige en los ajustes de los dos papeles`() {
        val (t, p) = par(); fun alto() = vistas(a.window.decorView).filterIsInstance<android.widget.TextView>().first { "Tamaño de la letra" in it.text }.textSize
        for (v in listOf(t, p)) {
            Letra.elegir(ctx, Letra.NORMAL); abrir(v); tocar("Ajustes", "Pantalla", "Tamaño de la letra"); elegida("Normal"); val normal = alto(); tocar("Grande"); assertEquals(Letra.GRANDE, Letra.de(ctx)); abrir(v); tocar("Ajustes", "Pantalla"); hay("grande"); tocar("Tamaño de la letra"); elegida("Grande"); assertTrue(alto() > normal); tocar("Volver", "Volver"); hay("Ajustes")
            Letra.elegir(ctx, Letra.CHICA); abrir(v); tocar("Ajustes", "Pantalla", "Tamaño de la letra"); assertTrue(alto() < normal)
        }
    }

    @Test fun `cada uno elige que ver en la pantalla principal`() {
        pagador(); abrir(); tocarNombre("Ana"); Datos.olvidarTodo(ctx) // con una sola persona el nombre no lleva a ningún lado
        val (t, p) = par(); t.dia("2026-12-02", "08:00", "12:30"); t.cuaderno.llegar(hoy, "08:00", ms(hoy, 8)); pasar(p, t); pasar(t, p)
        abrir(p); hay("en 2 días", "Si diciembre sigue como siempre"); tocar("Ajustes", "Pantalla"); elegida("Fin de mes"); hay("el calendario"); tocar("Esta semana", "Días", "Aguinaldo"); hay("Ya hay tres."); tocar("Fin de mes", "Aguinaldo", "En el centro"); hay("el total"); tocar("En el centro"); hay("el calendario"); tocar("Volver", "Volver")
        hay("Esta semana", "Aguinaldo", "Días trabajados", "De dónde sale"); noHay("sigue como siempre"); vistas(a.window.decorView).first { it.contentDescription?.startsWith("Calendario de diciembre: 2 días trabajados") == true }.performClick(); hay("Tocá un día para ver el detalle.")
        // Lo que elige quien paga no cambia lo de quien trabaja.
        abrir(t); hay("Esta semana", "0 h"); assertTrue(vistas(a.window.decorView).any { it is bitacora.ui.PuertaView }); tocar("Ajustes", "Pantalla"); noHay("Fin de mes"); tocar("Valor hora", "En el centro", "Volver", "Volver"); hay("Valor hora", "$ 4.518", "Me voy"); assertFalse(vistas(a.window.decorView).any { it is bitacora.ui.PuertaView })
        son("12:30"); tocar("Me voy"); hay("08:00 a 12:30", "Esta semana", "4 h 30 min"); tocar("Ajustes", "Cómo se calcula mi pago"); hay("Aguinaldo, estimado"); tocar("Volver", "Hoy"); hay("Listo por hoy")
        // Un mes de seis semanas, el más alto, también entra.
        Reloj.ahora = { java.time.LocalDateTime.parse("2027-05-03T12:30:00") }; t.cuaderno.llegar("2027-05-03", "08:00", 0); abrir(t); tocar("Me voy"); hay("31"); abrir(p); hay("31"); son("12:30")
        // Si quien paga oculta el monto, los datos de plata desaparecen.
        p.configurar { it.con { copy(veMonto = false) } }; pasar(p, t); abrir(t); noHay("$")
    }
    private fun tocarNombre(n: String) { val x = vistas(a.window.decorView).filterIsInstance<android.widget.TextView>().first { it.text.toString() == n }; assertFalse(x.isClickable); assertFalse(x.hasOnClickListeners()) }
}
