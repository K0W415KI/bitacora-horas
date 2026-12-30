package bitacora.app

import bitacora.calculo.Escalas
import bitacora.calculo.Feriado
import bitacora.calculo.Tipo
import bitacora.nucleo.Rol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Lo que encontró el repaso de QA del 29/12, una prueba por defecto. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class QaTest : Base() {
    @Test fun `quien eligio cambie de telefono por error puede empezar de cero o salir`() {
        abrir(); tocar("Para saber cuánto pagar"); escribir("Pablo", "Ana"); tocar("Seguir", "Volver"); hay("¿Cómo se llaman?")
        assertEquals(listOf("Pablo", "Ana"), vistas(a.window.decorView).filterIsInstance<android.widget.EditText>().map { it.text.toString() })
        tocar("Seguir", "Sí, cambié de teléfono", "Seguir después"); hay("Falta vincular"); tocar("No tengo de dónde", "Cargar los valores", "Cuidado", "No, vuelve a su casa", "Empieza ahora", "Seguir después"); hay("A pagar"); assertEquals(1, Datos.vinculos(ctx).size)
        val otro = Datos.nuevo(ctx, Rol.RECIBE, "Pablo", "Luz"); abrir(otro); tocar("No tengo de dónde", "Dejar de usar", "Borrar de este teléfono"); assertEquals(1, Datos.vinculos(ctx).size)
    }

    @Test fun `si quien paga escaneo y cerro, puede terminar de vincular`() {
        conPermisos(); val t = trabajadora(); val p = pagador(); abrir(p); a.alta.leido(t.nodo.invitacion("Ana").texto()); hay("Ahora mostrale este")
        abrir(p); hay("Falta terminar de vincular"); tocar("Seguir"); hay("Falta que Ana escanee tu código"); tocar("Mostrar mi código"); hay("Ahora mostrale este"); tocar("Ya lo escaneó"); abrir(p); noHay("Falta terminar")
    }

    @Test fun `girar o cambiar la letra no vuelve a la casa del aviso`() {
        val (t, _) = par(); val eva = Datos.nuevo(ctx, Rol.ENVIA, "Ana", "Eva")
        val c = Robolectric.buildActivity(MainActivity::class.java, android.content.Intent().putExtra("v", t.id)).setup(); assertEquals(t.id, Datos.elegido(ctx)!!.id)
        Datos.elegir(ctx, eva); c.recreate(); assertEquals(eva.id, Datos.elegido(ctx)!!.id)
    }

    @Test fun `me fui antes de la otra casa anota tambien la llegada aca`() {
        val t = trabajadora(); val eva = Datos.nuevo(ctx, Rol.ENVIA, "Ana", "Eva"); abrir(t); tocar("Llegué"); son("11:00"); abrir(eva); tocar("Llegué", "Me fui antes de ahí", "Volver"); hay("Casa de Eva"); assertTrue(t.trabajando)
        tocar("Llegué", "Me fui antes de ahí", "Guardar"); hay("Casa de Eva", "Llegaste a las 11:00"); assertFalse(t.trabajando); assertTrue(eva.trabajando)
    }

    @Test fun `dos casas de personas que se llaman igual se distinguen`() {
        conPermisos(); val (t, _) = par(); val t2 = Datos.nuevo(ctx, Rol.ENVIA, "Ana", "Pablo Ruiz"); val p2 = Datos.nuevo(ctx, Rol.RECIBE, "Pablo", "Ana", casa())
        assertNull(p2.nodo.vincular(t2.nodo.invitacion("Ana").texto(), "Pablo")); abrir(t2); a.alta.leido(p2.nodo.invitacion("Pablo").texto()); pasar(p2, t2)
        assertEquals("Casa de Pablo", t.titulo); assertEquals("Casa de Pablo Ruiz", t2.titulo)
        abrir(t); tocar("Ajustes", "Nombres"); escribir("Ana", "La del centro"); tocar("Seguir"); hay("La del centro")
    }

    @Test fun `un feriado habitual sin anotar se pregunta, y uno que no es habitual no`() {
        val (t, p) = par(); p.configurar { it.copy(feriados = mapOf("2026-12-07" to Feriado("De ejemplo"), "2026-12-15" to Feriado("Otro"))) }; pasar(p, t)
        assertTrue("2026-12-07" in p.cuentas!!.vacios("2026-12", hoy)); abrir(t); t.cuaderno.anotarDia("2026-12-02", "08:00", "12:00", hoy, "08:00", Reloj.ms()); t.cuaderno.anotarDia("2026-12-04", "08:00", "12:00", hoy, "08:00", Reloj.ms())
        abrir(t); hay("El lunes 7 fue feriado"); tocar("Contestar", "No, fue feriado"); assertEquals(Tipo.FERIADO, t.nodo.libro.vigente("2026-12-07")!!.tipo)
        son("08:00", 15); abrir(t); noHay("¿Trabajás?")
    }

    @Test fun `una pregunta sin contestar no traba el cierre para siempre`() {
        val (t, p) = par(); t.cuaderno.anotarDia("2026-12-02", "08:00", "12:00", hoy, "08:00", ms("2026-12-02")); pasar(t, p); abrir(p); tocar("Mes", "Miércoles 2", "Preguntarle"); assertEquals(1, p.cuentas!!.sinContestar(emptyMap()).size)
        tocar("Mes", "Miércoles 2"); hay("todavía no contestó"); tocar("Ya lo hablamos"); assertTrue(p.cuentas!!.sinContestar(emptyMap()).isEmpty())
    }

    @Test fun `dos noches seguidas - se puede llegar otra vez y no figura como correccion`() {
        val t = trabajadora(); son("21:00", 14); abrir(t); tocar("Llegué"); son("02:00", 15); abrir(t); tocar("Me voy"); hay("Listo por hoy"); son("21:00", 15); abrir(t); tocar("Llegué"); hay("Llegaste a las 21:00")
        assertTrue(Datos.conId(ctx, t.id)!!.nodo.libro.correcciones("2026-12-14").isEmpty())
    }

    @Test fun `quitar un feriado agregado solo no toca lo demas`() {
        val (_, p) = par(); Actualizador.aplicarFeriados(ctx, p, mapOf("2026-12-22" to Feriado("De ejemplo"))); p.configurar { it.conValor("2026-12-01", 9000.0, "A mano").copy(feriados = it.feriados + ("2026-12-29" to Feriado("Propio"))) }
        abrir(p); tocar("Ver", "Quitarlo"); val c = p.casa!!; assertFalse("2026-12-22" in c.feriados); assertTrue("2026-12-29" in c.feriados); assertEquals(9000.0, c.valorEn(hoy), 0.0)
        Actualizador.aplicarFeriados(ctx, p, mapOf("2026-12-22" to Feriado("De ejemplo"))); assertFalse("no vuelve solo", "2026-12-22" in p.casa!!.feriados)
    }

    @Test fun `volver lleva a la pantalla de la que se venia`() {
        conPermisos(); val (t, p) = par(); pasar(p, t); abrir(t); tocar("Ajustes", "Más", "Cambio", "Vincular de nuevo", "Volver"); hay("Teléfono nuevo")
        val eva = Datos.nuevo(ctx, Rol.ENVIA, "Ana", "Eva"); eva.p.edit().putBoolean("instalada", true).putBoolean("buzonVisto", true).commit(); abrir(eva); tocar("Vincular con", "Vincular ahora", "Volver"); hay("Primeros pasos con Eva")
    }

    private fun abrirCon(v: Vinculo) = Robolectric.buildActivity(MainActivity::class.java, android.content.Intent().putExtra("v", v.id)).setup()

    @Test fun `un calendario abierto no guarda en la persona del aviso que se toco`() {
        val (_, ana) = par(); val bea = Datos.nuevo(ctx, Rol.RECIBE, "Pablo", "Bea", casa()); val c = abrirCon(ana); a = c.get(); tocar("Ajustes", "Valor hora", "Cargar un valor a mano", "Escribir el valor nuevo"); for (x in "9000") tocar(x.toString()); tocar("Guardar", "Otro día de este mes")
        val d = org.robolectric.shadows.ShadowDatePickerDialog.getLatestDialog(); assertTrue(d.isShowing); c.newIntent(android.content.Intent().putExtra("v", bea.id)); assertFalse(d.isShowing); assertEquals(bea.id, Datos.elegido(ctx)!!.id)
    }

    @Test fun `una hoja vieja se redibuja si mientras tanto se eligio a otra persona`() {
        val (_, ana) = par(); val bea = Datos.nuevo(ctx, Rol.RECIBE, "Pablo", "Bea", casa()); val c = abrirCon(ana); a = c.get(); tocar("Ajustes", "Valor hora"); c.pause(); Datos.elegir(ctx, bea); c.resume(); noHay("Cargar un valor a mano"); hay("Falta vincular")
    }

    private fun escala(x: Double) = Escalas.INICIAL.mapValues { (_, p) -> p.copy(conRetiro = p.conRetiro?.let { it * x }, sinRetiro = p.sinRetiro?.let { it * x }) }
    @Test fun `si el valor del mes ya se cargo a mano, la escala no lo aumenta otra vez`() {
        val (_, p) = par(); val act = p.casa!!.valorEn(hoy); p.configurar { it.conValor("2026-12-01", act * 1.02, "A mano").copy(confirmado = "2026-12", escalas = mapOf("2026-11" to Escalas.INICIAL)) }; Actualizador.aplicarEscala(ctx, p, escala(1.02), "2026-12"); assertEquals(act * 1.02, p.casa!!.valorEn(hoy), 0.0)
    }
    @Test fun `la escala conserva lo programado, y volver atras no pisa lo demas`() {
        val (_, p) = par(); val act = p.casa!!.valorEn("2026-12-01"); p.configurar { it.copy(v = it.v + 1, valores = listOf(bitacora.calculo.Valor("2026-11-01", act), bitacora.calculo.Valor("2027-02-01", 9999.0)), confirmado = "2026-11", escalas = mapOf("2026-11" to Escalas.INICIAL)) }
        Actualizador.aplicarEscala(ctx, p, escala(1.02), "2026-12"); assertTrue(p.casa!!.valorEn(hoy) > act); assertEquals(9999.0, p.casa!!.valorEn("2027-02-01"), 0.0)
        Actualizador.volverAtras(p, Actualizador.novedad(p)!!); assertEquals(act, p.casa!!.valorEn(hoy), 0.0); assertEquals(9999.0, p.casa!!.valorEn("2027-02-01"), 0.0)
    }

    @Test fun `si las claves no vinieron con la copia la app abre y conserva las horas`() {
        val (t, _) = par(); t.dia("2026-12-02", "08:00", "12:00"); val b = Boveda.actual; Datos.soltar()
        Boveda.actual = object : Boveda by b { override fun abrir(b: ByteArray): ByteArray = throw javax.crypto.AEADBadTagException() }
        try { val x = Datos.conId(ctx, t.id)!!; assertFalse(x.nodo.vinculado); assertEquals(1, x.nodo.libro.dias().size); abrir(x); hay("Vincular con") } finally { Boveda.actual = b }
        Datos.soltar(); assertFalse(Datos.conId(ctx, t.id)!!.nodo.vinculado)
    }

    @Test fun `volver a vincular los mismos telefonos no repite los dias`() {
        val (t, p) = par(); t.dia("2026-12-02", "08:00", "12:00"); t.dia("2026-12-04", "08:00", "12:00"); pasar(t, p); pasar(p, t); val n = t.nodo.libro.asientos.size
        assertNull(p.nodo.vincular(t.nodo.invitacion("Ana").texto(), "Pablo")); assertNull(t.nodo.vincular(p.nodo.invitacion("Pablo").texto(), "Ana")); t.dia("2026-12-07", "08:00", "12:00"); val m = t.nodo.libro.asientos.size
        pasar(t, p); pasar(p, t); pasar(t, p); pasar(p, t); assertTrue(m > n); assertEquals(m, t.nodo.libro.asientos.size); assertEquals(m, p.nodo.libro.asientos.size); assertTrue(p.cuentas!!.porRevisar().isEmpty()); assertFalse(t.nodo.pendiente)
    }

    @Test fun `una persona que falla no deja sin datos a las demas`() {
        val (t, p) = par(); val vistos = ArrayList<String>(); Sincro.cada(listOf(t, p)) { vistos += it.id; if (it === t) throw java.security.InvalidKeyException() }; assertEquals(listOf(t.id, p.id), vistos)
        assertFalse(Servidores.cambiar(ctx, listOf("x.com:99999"))); assertFalse(Servidores.cambiar(ctx, listOf("x.com:0"))); assertTrue(Servidores.cambiar(ctx, listOf("x.com:7777"))); Servidores.restaurar(ctx)
    }

    @Test fun `no se cierra un total distinto del que se vio`() {
        val (t, p) = par(); p.configurar { it.copy(v = it.v + 1, habituales = emptyMap(), confirmado = "2026-12") }; t.dia("2026-12-02", "08:00", "12:00"); pasar(t, p); abrir(p); tocar("Mes", "Cerrar diciembre"); t.dia("2026-12-04", "08:00", "12:00"); pasar(t, p)
        tocar("Cerrar diciembre"); assertTrue(p.casa!!.cierres.isEmpty()); hay("Acaba de llegar un cambio"); tocar("Cerrar diciembre"); assertEquals(1, p.casa!!.cierres.size)
    }

    @Test fun `me voy en el mismo minuto explica por que no se anoto`() {
        val t = trabajadora(); t.cuaderno.llegar(hoy, "08:00", ms(hoy)); val s = Robolectric.buildService(Jornada::class.java, android.content.Intent("bitacora.app.ME_VOY").putExtra("v", t.id)).create().startCommand(0, 1)
        assertTrue(org.robolectric.Shadows.shadowOf(s.get()).lastForegroundNotification.extras.getString("android.text")!!.startsWith("Tiene que ser después")); s.destroy()
    }

    @Test fun `la fecha elegida se mantiene en los pasos siguientes y se ve`() {
        val (_, p) = par(); abrir(p); tocar("Ajustes", "Cómo se calcula", "Viáticos", "Cómo se pagan", "Monto por jornada", "Desde enero"); hay("Así queda desde enero", "Monto por jornada")
        tocar("Monto por jornada\n"); for (x in "2500") tocar(x.toString()); tocar("Guardar"); noHay("¿Desde cuándo rige?"); hay("Así queda desde enero", "$ 2.500")
        assertEquals(2500.0, p.casa!!.reglasDe("2027-01").viaMonto, 0.0); assertEquals(bitacora.calculo.Viatico.PORCENTAJE, p.casa!!.reglasDe("2026-12").viaTipo); assertEquals(0.0, p.casa!!.reglasDe("2026-12").viaMonto, 0.0)
        tocar("Volver", "Recargos", "Hora extra", "2", "0", "Guardar"); hay("Lo que pusiste es menos"); tocar("Desde enero"); hay("20%"); assertEquals(20.0, p.casa!!.reglasDe("2027-01").ext, 0.0); assertEquals(50.0, p.casa!!.reglasDe("2026-12").ext, 0.0)
        tocar("Volver"); hay("lo que rige hoy, en diciembre"); noHay("$ 2.500"); tocar("Cambia en enero"); hay("0% → $ 2.500 por día", "50% → 20%"); tocar("Quitar estos cambios"); noHay("Cambia en enero"); assertEquals(1, p.casa!!.reglas.size); assertEquals(0.0, p.casa!!.reglasDe("2027-01").viaMonto, 0.0)
        tocar("Volver", "Cómo se calcula", "Redondeo", "Minuto exacto"); hay("¿Desde cuándo rige?")
    }

    @Test fun `cada numero de las reglas respeta la fecha elegida y lo dice`() {
        val (_, p) = par(); p.configurar { it.conReglas("2027-01", "x") { r -> r.copy(via = 12.0) } }; abrir(p); tocar("Ajustes", "Cómo se calcula", "Cambia en enero", "Cambiar algo de enero"); val dic = p.casa!!.reglasDe("2026-12")
        fun cargar(vararg ir: String) { tocar(*ir); tocar("7"); hay("esde enero"); tocar("Guardar"); if (textos().any { it == "Guardar igual" }) tocar("Guardar igual"); noHay("¿Desde cuándo rige?") }
        cargar("Antigüedad", "Por año cumplido"); tocar("Volver"); cargar("Viáticos", "Porcentaje"); tocar("Volver")
        cargar("Recargos", "Feriado trabajado"); cargar("Hora extra\n"); cargar("Domingo"); cargar("Extra después"); tocar("Antigüedad y viáticos sobre"); noHay("¿Desde cuándo rige?"); tocar("Volver")
        cargar("Feriado y enfermedad", "Feriado no trabajado"); cargar("Enfermedad"); tocar("Volver", "Redondeo"); hay("Así queda desde enero"); tocar("Minuto exacto"); cargar("Aguinaldo", "Porcentaje del mejor")
        tocar("Suma por única vez, enero"); tocar("7"); tocar("Guardar"); assertEquals(mapOf("2027-01" to 7.0), p.casa!!.unicas.filterValues { it != 0.0 })
        val ene = p.casa!!.reglasDe("2027-01"); assertEquals(dic, p.casa!!.reglasDe("2026-12"))
        assertEquals(bitacora.calculo.Reglas(dic.ingreso, 7.0, dic.viaTipo, 7.0, dic.viaMonto, bitacora.calculo.Redondeo.EXACTO, 7.0, 7.0, 7.0, 7.0, !dic.baseRec, 7.0, 7.0, 7.0), ene)
    }

    /** Ocho meses con días, dos de ellos cerrados. */
    private fun conHistoria(): Pair<Vinculo, Vinculo> {
        val (t, p) = par(); p.configurar { it.copy(v = it.v + 1, veMonto = true, desde = "2026-05-01") }
        (5..12).forEach { m -> (1..(m - 3)).forEach { d -> t.dia("2026-%02d-%02d".format(m, d), "08:00", "12:00") } }; pasar(t, p)
        p.configurar { it.con("x") { copy(cierres = cierres + ("2026-10" to bitacora.calculo.Cierre(bitacora.calculo.Cuentas(this, p.nodo.libro).liquidar("2026-10"), "2026-11-02"))) } }; pasar(p, t); return t to p
    }

    @Test fun `mes a mes se ve como fue cada mes`() {
        val (t, p) = conHistoria()
        for (x in listOf(t, p)) {
            abrir(x); tocar("Mes", "Mes a mes"); hay("Diciembre", "hasta hoy", "Julio"); noHay("Junio"); tocar("Anteriores"); hay("Junio", "Mayo"); noHay("Julio"); tocar("Últimos", "Octubre")
            hay("Cerrado el 02/11/2026", "Días trabajados", "28 h", "Valor de la hora", "Total", "más que septiembre", "Septiembre", "Noviembre"); tocar("Noviembre"); hay("Sin cerrar todavía"); tocar("Diciembre"); hay("Lo que va hasta hoy"); noHay("que noviembre")
            tocar("Noviembre", "Ver los días"); hay("oviembre", "Tocá un día")
        }
        tocar("Mes a mes", "Octubre", "De dónde sale"); hay("Octubre, cerrado"); tocar("Volver"); hay("Cerrado el")
    }

    @Test fun `mes a mes, quien no ve montos ve solo horas`() {
        val (t, _) = conHistoria(); t.nodo.casa!!.let { c -> val (_, p2) = Datos.vinculos(ctx).filter { it !== t }.let { l -> t to l.first() }; p2.configurar { it.copy(v = c.v + 5, veMonto = false) }; pasar(p2, t) }
        abrir(t); tocar("Mes", "Mes a mes"); hay("Noviembre", "32 h"); noHay("$"); tocar("Noviembre"); hay("4 h más que octubre"); noHay("$")
    }

    @Test @Config(qualifiers = "w360dp-h568dp-xhdpi") fun `mes a mes entra con letra grande`() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f); Letra.elegir(ctx, Letra.GRANDE)
        try { val (t, p) = conHistoria(); for (x in listOf(t, p)) { abrir(x); tocar("Mes", "Mes anterior", "Mes a mes", "Anteriores", "Últimos", "Octubre", "Noviembre", "Ver los días") } } finally { org.robolectric.RuntimeEnvironment.setFontScale(1f) }
    }

    @Test fun `restablecer los ajustes no toca las horas`() {
        val (t, p) = par(); t.dia("2026-12-02", "08:00", "12:30"); Candado.poner(ctx, "2580"); Candado.abrir(ctx)
        for (letra in listOf(Letra.NORMAL, Letra.GRANDE)) {
            Letra.elegir(ctx, letra); abrir(t); a.inicio.calendario = true; Servidores.cambiar(ctx, listOf("wss://uno.example")); val libro = t.nodo.libro.lineas()
            tocar("Ajustes", "La app", "o borrar", "Restablecer los ajustes", "Volver"); hay("Son dos cosas"); assertTrue(a.inicio.calendario); tocar("Restablecer los ajustes", "Restablecer")
            assertFalse(a.inicio.calendario); assertEquals(Letra.NORMAL, Letra.de(ctx)); assertEquals(Servidores.INICIALES, Servidores.lista(ctx)); assertEquals(libro, t.nodo.libro.lineas()); assertTrue(Candado.activo(ctx)); assertTrue(p.nodo.vinculado)
            if (letra == Letra.NORMAL) hay("los ajustes quedaron como vinieron")
        }
    }

    @Test @Config(qualifiers = "w360dp-h568dp-xhdpi") fun `borrar todo avisa que se pierde, pide el PIN y recien ahi borra`() {
        var borro = 0; LaApp.borrar = { borro++; true }
        try {
            for (grande in listOf(false, true)) {
                if (grande) { org.robolectric.RuntimeEnvironment.setFontScale(1.5f); Letra.elegir(ctx, Letra.GRANDE) }; borro = 0; Candado.olvidar(ctx)
                val (t, p) = par(); t.dia("2026-12-02", "08:00", "12:30"); abrir(t); tocar("Ajustes", "La app", "o borrar", "Borrar todo"); hay("Hay cosas sin copia", "Casa de Pablo"); tocar("Seguir"); hay("Última pregunta"); tocar("Volver"); assertEquals(0, borro)
                Datos.vinculos(ctx).filter { it !== t && it !== p }.forEach { Datos.quitar(ctx, it) }; pasar(t, p); pasar(p, t); pasar(t, p); pasar(p, t); assertFalse(t.nodo.pendiente || p.nodo.pendiente)
                Candado.poner(ctx, "2580"); Candado.abrir(ctx); abrir(p); tocar("Ajustes", "La app", "o borrar", "Borrar todo"); noHay("sin copia"); tocar("Seguir"); hay("Escribí tu PIN actual")
                for (x in "1379") tocar(x.toString()); hay("No es ese"); assertEquals(0, borro); for (x in "2580") tocar(x.toString()); hay("Última pregunta"); assertEquals(0, borro); tocar("Sí, borrar todo"); assertEquals(1, borro)
            }
        } finally { LaApp.borrar = LaApp.DE_ANDROID; org.robolectric.RuntimeEnvironment.setFontScale(1f) }
    }

    @Test @Config(qualifiers = "w360dp-h568dp-xhdpi") fun `si se olvida el PIN, lo cambia desde cualquier lugar que lo pida`() {
        val llave = shadowOf(ctx.getSystemService(android.app.KeyguardManager::class.java)); var borro = 0; LaApp.borrar = { borro++; true }
        fun botones(b: Bloqueo) = vistas(b.window.decorView).filterIsInstance<android.widget.Button>()
        fun Bloqueo.toca(x: String) { botones(this).first { it.text == x }.performClick() }
        try {
            for (grande in listOf(false, true)) {
                if (grande) { org.robolectric.RuntimeEnvironment.setFontScale(1.5f); Letra.elegir(ctx, Letra.GRANDE) }
                val (t, _) = par(); Candado.poner(ctx, "2580"); Candado.abrir(ctx)
                for (camino in listOf(arrayOf("Huella y PIN", "Cambiar el PIN"), arrayOf("Huella y PIN", "Dejar de pedirlo"), arrayOf("o borrar", "Borrar todo", "Seguir"))) {
                    llave.setIsDeviceSecure(true); abrir(t); tocar("Ajustes", "La app", *camino); hay("Escribí tu PIN actual"); tocar("Olvidé mi PIN")
                    val pedido = shadowOf(a).nextStartedActivityForResult; assertEquals(Bloqueo::class.java.name, pedido.intent.component!!.className)
                    val b = Robolectric.buildActivity(Bloqueo::class.java, pedido.intent).setup().get(); assertFalse("no se cierra sola", b.isFinishing); b.toca("Seguir")
                    // Sin desbloquear el teléfono no se puede cambiar.
                    val llaves = shadowOf(b).nextStartedActivityForResult.intent; assertTrue(botones(b).none { it.text == "5" }); shadowOf(b).receiveResult(llaves, android.app.Activity.RESULT_CANCELED, null); assertTrue(botones(b).none { it.text == "5" }); assertTrue(Candado.probar(ctx, "2580"))
                    b.toca("Seguir"); shadowOf(b).receiveResult(shadowOf(b).nextStartedActivityForResult.intent, android.app.Activity.RESULT_OK, null); repeat(2) { "1470".forEach { n -> b.toca(n.toString()) } }
                    assertTrue(b.isFinishing); assertFalse(Candado.probar(ctx, "2580")); assertTrue(Candado.probar(ctx, "1470"))
                    shadowOf(a).receiveResult(pedido.intent, android.app.Activity.RESULT_OK, null); hay("Listo: cambiaste el PIN."); assertTrue(t.nodo.vinculado); Candado.poner(ctx, "2580")
                }
                // Sin bloqueo de pantalla no hay cómo comprobar quién es: queda empezar de cero.
                borro = 0; llave.setIsDeviceSecure(false); Candado.cerrar(); val b = Robolectric.buildActivity(Bloqueo::class.java).setup().get(); b.toca("Olvidé mi PIN"); assertTrue(botones(b).none { it.text == "Seguir" }); b.toca("Borrar todo"); assertEquals(0, borro); b.toca("Volver"); b.toca("Volver"); assertTrue(botones(b).any { it.text == "5" }); b.toca("Olvidé mi PIN"); b.toca("Borrar todo"); b.toca("Sí, borrar todo"); assertEquals(1, borro)
            }
        } finally { LaApp.borrar = LaApp.DE_ANDROID; org.robolectric.RuntimeEnvironment.setFontScale(1f) }
    }

    @Test fun `al terminar con un dia de otro mes se vuelve a ese mes`() {
        val (t, p) = par(); abrir(t); tocar("Mes", "Mes anterior", "Viernes 13", "Trabajé", "Guardar", "Guardar"); hay("Mi noviembre"); assertTrue(t.nodo.libro.vigente("2026-11-13") != null)
        tocar("Viernes 20", "No trabajé"); hay("Mi noviembre"); tocar("Hoy", "Mes"); hay("Mi diciembre")
        p.configurar { it }; abrir(p); tocar("Mes", "Mes anterior", "Viernes 13"); hay("noviembre")
    }

    @Test fun `quien trabaja se entera de un valor programado`() {
        val (t, p) = par(); p.configurar { it.copy(v = it.v + 1, veMonto = true) }; pasar(p, t); p.configurar { it.conValor("2027-01-01", 9000.0, "x") }; pasar(p, t)
        abrir(t); hay("Cambió el valor de tu hora"); tocar("Ver"); hay("Desde el 01/01, tu hora va a valer $ 9.000"); tocar("Entendido", "Ajustes", "Cómo se calcula mi pago"); hay("Desde el 01/01", "$ 9.000")
    }

    @Test fun `el valor hora programado se ve y no se pierde al cambiar el de este mes`() {
        val (_, p) = par(); abrir(p); tocar("Ajustes", "Valor hora", "Cargar un valor a mano", "Escribir el valor nuevo"); for (x in "9000") tocar(x.toString()); tocar("Guardar", "Desde el 1 de enero"); hay("Desde el 01/01 va a valer $ 9.000")
        tocar("Cargar un valor a mano", "Escribir el valor nuevo"); for (x in "8000") tocar(x.toString()); tocar("Guardar", "Desde el 1 de diciembre"); hay("Desde el 01/01 va a valer $ 9.000", "$ 8.000"); assertEquals(8000.0, p.casa!!.valorEn(hoy), 0.0)
    }

    @Test @Config(qualifiers = "w360dp-h568dp-xhdpi") fun `los cambios programados entran con letra grande`() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f); Letra.elegir(ctx, Letra.GRANDE)
        try { val (_, p) = par(); p.configurar { it.conValor("2027-01-01", 9000.0, "x").conReglas("2027-01", "x") { r -> r.copy(via = 12.0) } }; abrir(p); tocar("Ajustes", "Valor hora", "Volver", "Cómo se calcula", "Cambia en enero", "Cambiar algo de enero", "Recargos", "Volver", "Aguinaldo")
            val (t, q) = par(); q.configurar { it.copy(v = it.v + 1, veMonto = true) }; pasar(q, t); q.configurar { it.conValor("2027-01-01", 9000.0, "Desde el 01/01, la hora vale $ 9.000. Cargado a mano.") }; pasar(q, t)
            abrir(t); tocar("Ajustes", "Cómo se calcula mi pago"); hay("Desde el 01/01"); tocar("Volver", "Mes", "Mes anterior", "Viernes 13", "Trabajé", "Guardar", "Guardar"); hay("Mi noviembre")
        } finally { org.robolectric.RuntimeEnvironment.setFontScale(1f) }
    }

    @Test fun `una correccion de otro mes dice de que mes es`() {
        val (t, p) = par(); p.configurar { it.copy(v = it.v + 1, desde = "2026-11-01") }; t.dia("2026-11-04", "08:00", "12:00", "2026-12-10"); pasar(t, p); abrir(p); hay("Ana corrigió el miércoles 4 de noviembre"); tocar("Revisar", "Está bien"); hay("Listo, revisado."); noHay("corrigió")
    }

    @Test fun `negar solo las notificaciones no dice que los datos no pasan`() {
        org.robolectric.Shadows.shadowOf(ctx as android.app.Application).grantPermissions(android.Manifest.permission.BLUETOOTH_CONNECT, android.Manifest.permission.BLUETOOTH_SCAN, android.Manifest.permission.BLUETOOTH_ADVERTISE)
        val (t, p) = par(); pasar(p, t); val sin = p.casa!!.copy(habituales = emptyMap(), v = 99); p.configurar { sin }; pasar(p, t); abrir(t); noHay("Falta un permiso"); hay("Los avisos del teléfono están apagados")
    }
}
