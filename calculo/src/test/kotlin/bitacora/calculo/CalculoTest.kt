package bitacora.calculo

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Todos los datos son inventados. Los casos de casos.json salen del prototipo: ver docs/casos-calculo.js. */
class CalculoTest {
    private val casos = JSONObject(javaClass.getResource("/casos.json")!!.readText())

    private fun dia(j: JSONObject): Dia {
        val tipo = Tipo.valueOf(j.getString("tipo").uppercase())
        val t = j.optJSONArray("t") ?: JSONArray()
        return Dia(j.getString("f"), tipo, (0 until t.length()).map { i -> t.getJSONArray(i).let { Tramo(it.getString(0), it.getString(1).ifEmpty { null }) } }, j.optDouble("h", 0.0))
    }

    private fun ajustes(c: JSONObject): Ajustes {
        val v = c.getJSONArray("valores"); val f = c.getJSONObject("fer")
        return Ajustes(
            valores = (0 until v.length()).map { v.getJSONObject(it).let { x -> Valor(x.getString("desde"), x.getDouble("valor")) } },
            ingreso = c.getString("ingreso"), antPct = c.getDouble("antPct"),
            viaTipo = if (c.getString("viaTipo") == "dia") Viatico.POR_JORNADA else Viatico.PORCENTAJE, via = c.getDouble("via"), viaMonto = c.getDouble("viaMonto"),
            redondeo = Redondeo.valueOf(c.getString("redondeo").uppercase()),
            feriados = f.keys().asSequence().associateWith { Feriado(f.getJSONObject(it).getString("n"), puente = f.getJSONObject(it).has("puente")) },
            recFer = c.getDouble("recFer"), recDom = c.getDouble("recDom"), ext = c.getDouble("ext"), tope = c.getDouble("tope"), baseRec = c.getBoolean("baseRec"),
            pagaFer = c.getDouble("pagaFer"), pagaEnf = c.getDouble("pagaEnf"), unica = c.getDouble("unica"))
    }

    private fun escala(j: JSONObject): Escala = j.keys().asSequence().associate { k ->
        val p = j.getJSONArray(k); Categoria.valueOf(k.uppercase()) to Par(if (p.isNull(0)) null else p.getDouble(0), if (p.isNull(1)) null else p.getDouble(1))
    }

    @Test fun `da lo mismo que el prototipo en 300 meses inventados`() {
        val l = casos.getJSONArray("casos")
        assertEquals(300, l.length())
        for (i in 0 until l.length()) {
            val k = l.getJSONObject(i); val d = k.getJSONArray("dias"); val r = k.getJSONObject("r")
            val x = Calculo.liquidar((0 until d.length()).map { dia(d.getJSONObject(it)) }, ajustes(k.getJSONObject("c")), "2026-12-31")
            for ((nombre, mio) in listOf("horas" to x.horas, "basico" to x.basico, "recargo" to x.recargo, "extra" to x.extra, "pa" to x.pctAntiguedad,
                "ant" to x.antiguedad, "via" to x.viaticos, "unica" to x.unica, "total" to x.total))
                assertTrue(abs(r.getDouble(nombre) - mio) < 0.0001, "caso $i, $nombre: el prototipo da ${r.getDouble(nombre)} y acá $mio")
        }
    }

    @Test fun `los controles de la escala dicen lo mismo que el prototipo`() {
        val nov = escala(casos.getJSONObject("nov")); val l = casos.getJSONArray("escalas")
        var rechazadas = 0
        for (i in 0 until l.length()) {
            val k = l.getJSONObject(i); val r = k.getJSONArray("r")
            val mio = Escalas.controlar(escala(k.getJSONObject("e")), nov, k.getString("mes"), "2026-12", k.getDouble("tope"))
            assertEquals((0 until r.length()).map { r.getString(it) }, mio, k.getString("n") + ", " + k.getString("mes") + ", tope " + k.get("tope"))
            if (mio.isNotEmpty()) rechazadas++
        }
        assertTrue(rechazadas >= 20)
    }

    private val base = Ajustes(valores = listOf(Valor("2026-01-01", 1000.0)), ingreso = "2026-12-01")
    private fun total(d: Dia, c: Ajustes = base) = Calculo.liquidar(listOf(d), c, "2026-12-31").total
    private fun trabajo(f: String, vararg t: Pair<String, String?>) = Dia(f, Tipo.TRABAJO, t.map { Tramo(it.first, it.second) })

    @Test fun `casos sueltos`() {
        assertEquals(3, Calculo.aniosAl("2023-03-01", "2027-02-28")); assertEquals(4, Calculo.aniosAl("2023-03-01", "2027-03-31"))
        assertEquals(8000.0, total(trabajo("2026-12-08", "08:00" to "12:00"), base.copy(feriados = mapOf("2026-12-08" to Feriado("x")))))
        assertEquals(4000.0, total(trabajo("2026-12-07", "08:00" to "12:00"), base.copy(feriados = mapOf("2026-12-07" to Feriado("x", puente = true)))))
        assertEquals(11000.0, total(trabajo("2026-12-09", "08:00" to "18:00")))
        assertEquals(8000.0, total(trabajo("2026-12-12", "09:00" to "15:00")))
        assertEquals(8000.0, total(trabajo("2026-12-13", "09:00" to "13:00")))
        assertEquals(4500.0, total(trabajo("2026-12-09", "08:00" to "12:00"), base.copy(viaTipo = Viatico.POR_JORNADA, viaMonto = 500.0)))
        assertEquals(0.0, total(trabajo("2026-12-09", "08:00" to null)), "sin la salida no suma")
        assertEquals(4000.0, total(trabajo("2026-12-09", "08:00" to "12:00", "14:00" to null)), "volvió a entrar: lo de la mañana ya cuenta")
        assertEquals(4.5, Calculo.redondear(280, Redondeo.CERCANA)); assertEquals(4.5, Calculo.redondear(284, Redondeo.CERCANA)); assertEquals(5.0, Calculo.redondear(285, Redondeo.CERCANA)); assertEquals(4.5, Calculo.redondear(295, Redondeo.ABAJO))
        assertEquals(1000.0, Calculo.valorEn("2026-12-31", base.valores)); assertEquals(0.0, Calculo.valorEn("2025-12-31", base.valores))
    }

    @Test fun `la app nunca baja el valor sola y no aplica lo que no cierra`() {
        val nov = escala(casos.getJSONObject("nov")); val e = casos.getJSONArray("escalas")
        fun deNombre(n: String) = (0 until e.length()).map { e.getJSONObject(it) }.first { it.getString("n") == n }.let { escala(it.getJSONObject("e")) }
        val dic = deNombre("diciembre tal cual")
        val a = Acuerdo(Modo.AUMENTOS, Categoria.CUIDADO, conRetiro = true)
        fun decidir(a: Acuerdo, valor: Double, nueva: Escala = dic, automatica: Boolean = true) = Escalas.decidir(a, valor, nueva, nov, "2026-12", "2026-12", 8.0, automatica)

        assertEquals(4447.11, Escalas.minimo(a, nov)); assertEquals(4518.27, Escalas.minimo(a, dic))
        assertEquals(4447.11, Escalas.minimo(Acuerdo(Modo.ESCALA, Categoria.CASEROS, conRetiro = true), nov), "caseros no tiene con retiro")
        assertEquals(Decision.Aplicar(4997.37), decidir(a, 4918.66), "mismo aumento que la escala, sobre el valor propio")
        assertEquals(Decision.Aplicar(4518.27), decidir(a.copy(modo = Modo.ESCALA), 4447.11))
        assertEquals(Decision.Baja(4518.27), decidir(a.copy(modo = Modo.ESCALA), 6000.0))
        assertEquals(Decision.AMano(4518.27), decidir(a.copy(modo = Modo.MANUAL), 6000.0))
        assertEquals(Decision.Apagada(4997.37), decidir(a, 4918.66, automatica = false))
        assertTrue(decidir(a, 4918.66, deNombre("columnas invertidas")) is Decision.NoCierra)
    }

    @Test fun `el libro solo crece y una correccion es un asiento nuevo`() {
        val l = Libro()
        l.anotar(trabajo("2026-12-02", "08:00" to "12:00"), 1_000)
        l.anotar(trabajo("2026-12-04", "08:10" to null), 2_000)
        l.anotar(trabajo("2026-12-02", "08:00" to "12:30"), 3_000) // corrección
        l.anotar(Dia("2026-12-07", Tipo.NOVINO), 4_000)
        l.borrar("2026-12-07", 5_000)
        assertEquals(5, l.asientos.size); assertTrue(l.integro())
        assertEquals(listOf("2026-12-02", "2026-12-04"), l.dias().map { it.fecha })
        assertEquals("12:30", l.vigente("2026-12-02")!!.tramos.single().sale)
        assertTrue(l.corregido("2026-12-02")); assertFalse(l.corregido("2026-12-04")); assertNull(l.vigente("2026-12-07"))
        assertEquals(listOf("12:00", "12:30"), l.historial("2026-12-02").map { it.dia!!.tramos.single().sale }, "lo anterior sigue en el historial")
        assertEquals(4500.0, Calculo.liquidar(l.dias(), base, "2026-12-31").total, "cuenta la corrección y no el día sin salida")

        val copia = Libro.deLineas(l.lineas()); assertNotNull(copia)
        assertEquals(l.asientos, copia.asientos); assertTrue(copia.integro())
    }

    @Test fun `la copia rechaza lo que no encadena`() {
        val l = Libro(); val a1 = l.anotar(trabajo("2026-12-02", "08:00" to "12:00"), 1_000); val a2 = l.anotar(trabajo("2026-12-04", "08:00" to "12:00"), 2_000)
        val copia = Libro()
        assertFalse(copia.aceptar(a2), "falta el anterior")
        assertTrue(copia.aceptar(a1)); assertTrue(copia.aceptar(a1), "repetido no molesta"); assertTrue(copia.aceptar(a2))
        assertFalse(copia.aceptar(a1.copy(dia = trabajo("2026-12-02", "08:00" to "16:00"))), "no se puede cambiar uno ya recibido")
        assertFalse(copia.aceptar(Asiento(3, "0".repeat(64), 3_000, "2026-12-09", trabajo("2026-12-09", "08:00" to "12:00"))), "huella anterior inventada")
        assertEquals(2, copia.asientos.size)
        // Alguien edita el archivo guardado: la cadena deja de cerrar.
        val tocado = l.lineas().replace("12:00", "16:00").lines()
        assertNull(Libro.deLineas(tocado.joinToString("\n")))
        assertNull(Libro.deLineas(l.lineas().lines().reversed().joinToString("\n")))
    }

    @Test fun `no se anotan horas imposibles`() {
        val l = Libro()
        for (malo in listOf(trabajo("2026-12-02"), trabajo("2026-12-02", "12:00" to "08:00"), trabajo("2026-12-02", "08:00" to "12:00", "11:00" to "13:00"),
            trabajo("2026-12-02", "08:00" to null, "13:00" to "14:00"), trabajo("2026-12-02", "8:00" to "12:00"), trabajo("2026-12-02", "08:00" to "24:10"),
            trabajo("2026-13-02", "08:00" to "12:00"), Dia("2026-12-02", Tipo.HABITUAL, horas = 4.0), Dia("2026-12-02", Tipo.ENFERMA, horas = 30.0)))
            assertFailsWith<Exception>(malo.toString()) { l.anotar(malo, 1) }
        assertFailsWith<IllegalArgumentException> { l.borrar("2026-12-02", 1) }
        l.anotar(trabajo("2026-12-02", "08:00" to "12:00", "13:00" to null), 1) // volvió a entrar y sigue
        assertEquals(1, l.asientos.size)
    }
}
