package bitacora.calculo

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Las cuentas de quien paga. Nombres, horas y montos inventados; la escala es la de 2026. */
class CasaTest {
    private val nov: Escala = mapOf(Categoria.GENERALES to Par(4170.52, 4447.11), Categoria.CUIDADO to Par(4447.11, 4918.66), Categoria.ESPECIFICAS to Par(4695.59, 5093.82), Categoria.SUPERVISION to Par(4923.44, 5339.08), Categoria.CASEROS to Par(null, 4447.11))
    private val hoy = "2026-12-14"
    private fun casa() = Casa.nueva("Ana", "Pablo", Categoria.CUIDADO, true, "2023-06-01", "2026-11-01", "2026-11", nov).copy(habituales = mapOf(1 to 5.0, 3 to 4.5, 5 to 4.5), confirmado = "2026-12")
    private fun ms(f: String, h: Int = 13) = LocalDate.parse(f).atTime(LocalTime.of(h, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun t(f: String, e: String, s: String?) = Dia(f, Tipo.TRABAJO, listOf(Tramo(e, s)))

    @Test fun `una casa nueva arranca con la escala y va y vuelve entera`() {
        val c = casa(); assertEquals(4447.11, c.valorEn("2026-11-10")); assertEquals("Casa de Pablo", c.nombre)
        val rica = c.conValor("2026-12-01", 5000.0, "Aumento").conReglas("2026-12", "Viáticos") { it.copy(via = 10.0) }
            .con { copy(preguntas = mapOf("2026-12-02" to 3), unicas = mapOf("2026-12" to 100.5), mejorMes = 5.0, cierres = mapOf("2026-11" to Cierre(Liquidacion(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0), "2026-12-01", mapOf("2026-10" to -3.5)))) }
        assertEquals(rica, Casa.de(org.json.JSONObject(rica.json().toString()))); assertEquals(4, rica.v)
        assertNull(Casa.de(org.json.JSONObject("{\"v\":1}")))
    }

    @Test fun `cambiar este mes no pisa lo programado distinto para despues`() {
        val c = casa().conReglas("2027-01", "x") { it.copy(via = 12.0) }.conReglas("2026-12", "x") { it.copy(via = 11.0, sacPct = 60.0) }
        assertEquals(11.0, c.reglasDe("2026-12").via); assertEquals(12.0, c.reglasDe("2027-01").via); assertEquals(60.0, c.reglasDe("2027-01").sacPct)
    }

    @Test fun `las reglas cambian desde un mes sin tocar los anteriores`() {
        val c = casa().conReglas("2027-01", "Desde enero") { it.copy(via = 12.0) }.conReglas("2026-12", "Este mes") { it.copy(ext = 75.0) }
        assertEquals(0.0, c.reglasDe("2026-12").via); assertEquals(12.0, c.reglasDe("2027-03").via)
        assertEquals(50.0, c.reglasDe("2026-11").ext); assertEquals(75.0, c.reglasDe("2026-12").ext); assertEquals(75.0, c.reglasDe("2027-01").ext)
    }

    @Test fun `un dia sin datos se avisa y no cuenta como cero`() {
        val l = Libro(); l.anotar(t("2026-12-02", "08:00", "12:30"), ms("2026-12-02")); l.anotar(t("2026-12-09", "08:00", null), ms("2026-12-09"))
        val k = Cuentas(casa(), l)
        assertEquals(listOf("2026-12-04", "2026-12-07", "2026-12-11"), k.vacios("2026-12", hoy))
        assertEquals(listOf("2026-12-09"), k.abiertos("2026-12", hoy).map { it.fecha })
        val trabas = k.trabas("2026-12", hoy, emptyMap()); assertTrue("Hay un día sin la salida." in trabas && "Hay 3 días sin novedades." in trabas)
        assertTrue(k.proyectar("2026-12", hoy).total > k.liquidar("2026-12").total)
        assertTrue("Falta el valor hora de diciembre." in Cuentas(casa().copy(confirmado = "2026-11"), l).trabas("2026-12", hoy, emptyMap()))
    }

    @Test fun `corregir se revisa o se pregunta, y marcar llegada y salida no es corregir`() {
        val l = Libro(); val f = "2026-12-02"
        l.anotar(t(f, "08:00", null), ms(f, 8)); l.anotar(t(f, "07:50", null), ms(f, 9)); l.anotar(t(f, "07:50", "12:00"), ms(f, 12))
        assertEquals(0, l.correccion(f)); assertTrue(Cuentas(casa(), l).porRevisar().isEmpty())
        val a = l.anotar(t(f, "07:50", "12:30"), ms("2026-12-04")); assertEquals(a.n, l.correccion(f))
        assertEquals("12:00", l.antesDeCorregir(f, 0)!!.tramos.single().sale)
        var c = casa(); assertEquals(listOf(f), Cuentas(c, l).porRevisar())
        assertTrue(Cuentas(c.con { copy(vistos = mapOf(f to a.n)) }, l).porRevisar().isEmpty())
        c = c.con { copy(preguntas = mapOf(f to a.n)) }; assertTrue(Cuentas(c, l).porRevisar().isEmpty())
        assertEquals(listOf(f), Cuentas(c, l).sinContestar(emptyMap())); assertTrue(Cuentas(c, l).sinContestar(mapOf(f to a.n)).isEmpty())
        l.anotar(t(f, "07:50", "12:20"), ms("2026-12-05")); assertTrue(Cuentas(c, l).sinContestar(emptyMap()).isEmpty()); assertEquals(listOf(f), Cuentas(c, l).porRevisar())
        val tarde = "2026-12-03"; l.anotar(t(tarde, "08:00", "12:00"), ms("2026-12-05")); assertTrue(l.correccion(tarde) > 0, "anotado otro día")
    }

    @Test fun `un mes cerrado no se reabre y la diferencia pasa una sola vez al siguiente`() {
        val l = Libro(); l.anotar(t("2026-11-04", "08:00", "12:00"), ms("2026-11-04"))
        var c = Cuentas(casa(), l).cerrar("2026-11", "2026-12-01"); val cerrado = c.cierres.getValue("2026-11").total
        l.anotar(t("2026-11-04", "08:00", "13:00"), ms("2026-12-03"))
        val dif = 4580.53 // una hora más, con 3% de antigüedad, cada parte redondeada a centavos
        assertEquals(cerrado, Cuentas(c, l).total("2026-11")); assertEquals(mapOf("2026-11" to dif), Cuentas(c, l).ajustesPendientes("2026-12").mapValues { Calculo.r2(it.value) })
        assertEquals(dif, Cuentas(c, l).total("2026-12"))
        c = Cuentas(c, l).cerrar("2026-12", "2026-12-31"); assertEquals(dif, c.cierres.getValue("2026-12").total)
        assertTrue(Cuentas(c, l).ajustesPendientes("2027-01").isEmpty())
        l.borrar("2026-11-04", ms("2027-01-04")); assertEquals(-Calculo.r2(cerrado + dif), Cuentas(c, l).total("2027-01"))
    }

    @Test fun `aguinaldo sobre el mejor mes del semestre`() {
        val c = casa().copy(habituales = emptyMap(), mejorMes = 1000.0, cierres = mapOf("2026-06" to Cierre(Liquidacion(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 90000.0), "x"), "2026-08" to Cierre(Liquidacion(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 50000.0), "x")))
        assertEquals(25000.0, Cuentas(c, Libro()).aguinaldo("2026-12", hoy))
    }

    @Test fun `feriados nacionales y fuente externa`() {
        val f = Feriados.nacionales(2026)
        assertEquals("2026-04-05", Feriados.pascua(2026).toString()); assertEquals("2027-03-28", Feriados.pascua(2027).toString())
        for (d in listOf("2026-02-16", "2026-02-17", "2026-04-03", "2026-06-15", "2026-08-17", "2026-10-12", "2026-11-23", "2026-12-08")) assertTrue(d in f, d)
        assertEquals(16, f.size)
        fun j(vararg x: Pair<String, String>) = org.json.JSONArray(x.map { org.json.JSONObject().put("fecha", it.first).put("tipo", it.second).put("nombre", "x") }).toString()
        val buena = j(*(f.keys.map { it to "inamovible" } + ("2026-12-07" to "puente")).toTypedArray())
        assertEquals(17, Feriados.leer(buena, 2026)!!.size); assertTrue(Feriados.leer(buena, 2026)!!.getValue("2026-12-07").puente)
        val sinTrasladar = j(*(Feriados.nacionales(2027).keys.filter { it != "2027-06-21" }.map { it to "inamovible" } + ("2027-06-17" to "trasladable")).toTypedArray())
        assertEquals(Feriados.nacionales(2027).keys, Feriados.leer(sinTrasladar, 2027)!!.keys, "el jueves 17 de junio pasa al lunes 21")
        assertNull(Feriados.leer(buena, 2027)); assertNull(Feriados.leer("<html>", 2026)); assertNull(Feriados.leer(j("2026-01-01" to "x"), 2026))
    }

    @Test fun `propone dias habituales despues de cuatro semanas`() {
        val l = Libro(); val ini = LocalDate.parse("2026-11-16")
        for (s in 0..3L) { l.anotar(t(ini.plusWeeks(s).toString(), "08:00", "13:00"), 1); l.anotar(t(ini.plusWeeks(s).plusDays(3).toString(), "08:00", "12:00"), 1) }
        assertNull(Cuentas.proponer(l, emptyMap(), "2026-12-01"), "todavía no hay cuatro semanas")
        assertEquals(mapOf(1 to 5.0, 4 to 4.0), Cuentas.proponer(l, mapOf(1 to 5.0, 5 to 4.0), hoy))
        assertNull(Cuentas.proponer(l, mapOf(1 to 5.0, 4 to 4.0), hoy))
    }

    @Test fun `reloj cambiado queda marcado y encadenado`() {
        var cambio = false; val c = Cuaderno(Libro(), { cambio })
        c.llegar(hoy, "08:00", 1); assertFalse(c.libro.dudosa(hoy)); cambio = true; c.salir(hoy, "12:00", 2); assertTrue(c.libro.dudosa(hoy)); c.marcar("2026-12-10", Tipo.NOVINO, 0.0, hoy, 3)
        assertTrue(Libro.deLineas(c.libro.lineas())!!.dudosa(hoy)); assertNull(Libro.deLineas(c.libro.lineas().lines().let { l -> listOf(l[0], l[1].replace(",\"du\":true", "").replace("\"du\":true,", ""), l[2]) }.joinToString("\n")), "sacar la marca rompe la cadena")
        assertEquals("- $ 1.234,50", Textos.plata(-1234.5, 2)); assertEquals("1,5", Textos.numero(1.5))
    }

    @Test fun `aguinaldo - meses sin cerrar, semestre empezado y lo cargado a mano`() {
        val l = Libro(); l.anotar(t("2026-11-04", "08:00", "18:00"), ms("2026-11-04")); val c = casa(); val nov = Cuentas(c, l).liquidar("2026-11").total
        // Un mes pasado sin cerrar cuenta por lo que se trabajó, no por lo habitual.
        assertEquals(nov, Cuentas(c, l).proyectar("2026-11", hoy).total); assertEquals(Calculo.r2(nov / 2), Cuentas(c, l).aguinaldo("2026-11", hoy)); assertEquals(Calculo.r2(nov / 2), Cuentas(c.copy(habituales = emptyMap()), l).aguinaldo("2026-12", hoy))
        // Entró el 1 de octubre: 92 de los 184 días del semestre.
        val nueva = c.copy(habituales = emptyMap(), mejorMes = 100000.0).conReglas("2026-11", "") { it.copy(ingreso = "2026-10-01") }; assertEquals(25000.0, Cuentas(nueva, Libro()).aguinaldo("2026-12", hoy))
        assertEquals(0.0, Cuentas(nueva, Libro()).aguinaldo("2027-01", "2027-01-05"), "lo cargado a mano es de otro semestre")
        assertTrue(Cuentas(c, Libro()).trabas("2026-12", hoy, emptyMap()).first().startsWith("No hay nada anotado"))
    }
}
