package bitacora.calculo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Las siete tareas que quien trabaja tiene que poder resolver, más los errores esperables. Datos inventados. */
class CuadernoTest {
    private var guardados = 0
    private val c = Cuaderno(Libro(), alGuardar = { guardados++ })
    private val hoy = "2026-12-14" // lunes
    private var reloj = 0L
    private fun t() = ++reloj
    private fun error(f: () -> Unit) = assertFailsWith<NoSePuede> { f() }.message!!

    @Test fun `1 y 2 - llegar e irse`() {
        assertEquals("Anotamos tu llegada: 08:00.", c.llegar(hoy, "08:00", t()).aviso)
        assertTrue(c.enCurso(hoy)); assertEquals("Llegaste 08:00. Falta la salida", Textos.detalle(c.dia(hoy)!!))
        assertEquals("Ya anotaste tu llegada de hoy.", error { c.llegar(hoy, "08:05", t()) })
        assertEquals("Tiene que ser después de las 08:00, cuando llegaste.", error { c.salir(hoy, "08:00", t()) })
        assertEquals("Anotamos tu salida: 12:25.", c.salir(hoy, "12:25", t()).aviso)
        assertFalse(c.enCurso(hoy)); assertEquals("08:00 a 12:25", Textos.detalle(c.dia(hoy)!!))
        assertEquals("cuenta como 4 h 30 min", Textos.cuenta(c.dia(hoy)!!, Redondeo.CERCANA)); assertEquals("4 h 25 min", Textos.cuenta(c.dia(hoy)!!, Redondeo.EXACTO))
        assertEquals(2, guardados)
        assertEquals("Primero anotá tu llegada.", error { c.salir(hoy, "13:00", t()) })
    }

    @Test fun `3 - llegue antes de lo que marque`() {
        c.llegar(hoy, "08:20", t())
        assertEquals("Esa hora todavía no pasó.", error { c.cambiarHora(hoy, 0, false, "09:00", hoy, "08:21", t()) })
        assertEquals("Listo: llegaste a las 08:00.", c.cambiarHora(hoy, 0, false, "08:00", hoy, "08:21", t()).aviso)
        assertEquals("08:00", c.dia(hoy)!!.tramos.single().entra); assertTrue(c.enCurso(hoy))
        assertEquals(2, c.libro.historial(hoy).size, "la hora anterior queda en el historial")
    }

    @Test fun `4 - completar la salida de un dia anterior, o decir que no se acuerda`() {
        c.llegar("2026-12-09", "08:00", t()); c.llegar("2026-12-11", "08:10", t())
        assertEquals(listOf("2026-12-09", "2026-12-11"), c.abiertos(hoy).map { it.fecha })
        assertEquals("Tiene que ser después de las 08:00, cuando llegaste.", error { c.cambiarHora("2026-12-09", 0, true, "07:00", hoy, "08:00", t()) })
        assertEquals("Listo: el miércoles 9 saliste a las 12:30.", c.cambiarHora("2026-12-09", 0, true, "12:30", hoy, "08:00", t()).aviso)
        assertEquals("No pasa nada. Queda pendiente para hablarlo.", c.noRecuerdo("2026-12-11", t()).aviso)
        assertTrue(c.abiertos(hoy).isEmpty(), "no vuelve a preguntar")
        assertTrue(c.dia("2026-12-11")!!.noRecuerda); assertEquals("", Textos.cuenta(c.dia("2026-12-11")!!, Redondeo.CERCANA))
        c.cambiarHora("2026-12-11", 0, true, "12:40", hoy, "08:00", t())
        assertFalse(c.dia("2026-12-11")!!.noRecuerda, "al completarla deja de estar pendiente")
        assertTrue(Libro.deLineas(c.libro.lineas())!!.integro())
    }

    @Test fun `5 - me olvide de anotar un dia`() {
        assertEquals("Anotado: viernes 11, 08:00 a 12:30.", c.anotarDia("2026-12-11", "08:00", "12:30", hoy, "09:00", t()).aviso)
        assertEquals("Tiene que ser después de las 10:00.", error { c.anotarDia("2026-12-10", "10:00", "09:00", hoy, "09:00", t()) })
        assertEquals("Esa hora todavía no pasó.", error { c.anotarDia(hoy, "08:00", "12:00", hoy, "09:00", t()) })
        assertEquals("Esa hora todavía no pasó.", error { c.anotarDia("2026-12-15", "08:00", "12:00", hoy, "09:00", t()) })
        assertEquals("Anotado: jueves 10, falté por enfermedad.", c.marcar("2026-12-10", Tipo.ENFERMA, 4.5, hoy, t()).aviso)
        assertEquals("Falté por enfermedad", Textos.detalle(c.dia("2026-12-10")!!)); assertEquals("4 h 30 min", Textos.cuenta(c.dia("2026-12-10")!!, Redondeo.CERCANA))
        c.marcar("2026-12-09", Tipo.NOVINO, 4.5, hoy, t()); assertEquals(0.0, c.dia("2026-12-09")!!.horas)
        assertEquals(listOf("2026-12-09", "2026-12-10", "2026-12-11"), c.delMes(hoy).map { it.fecha })
    }

    @Test fun `6 - volver a entrar el mismo dia`() {
        c.llegar(hoy, "08:00", t()); c.salir(hoy, "12:00", t())
        assertEquals("Te fuiste a las 12:00. Para volver a entrar tiene que ser más tarde.", error { c.llegar(hoy, "12:00", t()) })
        assertEquals("Anotamos que volviste: 14:00.", c.llegar(hoy, "14:00", t()).aviso)
        assertTrue(c.enCurso(hoy)); c.salir(hoy, "15:30", t())
        assertEquals("08:00 a 12:00 y 14:00 a 15:30", Textos.detalle(c.dia(hoy)!!)); assertEquals("5 h 30 min", Textos.cuenta(c.dia(hoy)!!, Redondeo.CERCANA))
        assertEquals("Se superpone con otra entrada de ese día.", error { c.cambiarHora(hoy, 1, false, "11:30", hoy, "16:00", t()) })
        assertEquals("Se superpone con otra entrada de ese día.", error { c.cambiarHora(hoy, 0, true, "14:30", hoy, "16:00", t()) })
    }

    @Test fun `7 - deshacer cada paso`() {
        assertFalse(c.sePuedeDeshacer)
        assertEquals("Borrar esta llegada", c.llegar(hoy, "08:00", t()).deshacer)
        assertEquals("Listo, quedó como antes.", c.deshacer(t()).aviso); assertNull(c.dia(hoy)); assertFalse(c.sePuedeDeshacer)
        c.llegar(hoy, "08:00", t()); c.salir(hoy, "12:00", t()); c.deshacer(t())
        assertTrue(c.enCurso(hoy), "borrar la salida deja la llegada")
        c.salir(hoy, "12:10", t())
        assertEquals("Borramos el lunes 14.", c.borrar(hoy, t()).aviso); assertNull(c.dia(hoy))
        c.deshacer(t()); assertEquals("08:00 a 12:10", Textos.detalle(c.dia(hoy)!!))
        assertEquals(8, c.libro.asientos.size, "nada se borra de verdad: todo quedó anotado"); assertTrue(c.libro.integro())
        assertEquals("No hay nada para deshacer.", error { c.deshacer(t()) })
    }

    @Test fun `como se escriben las horas y los dias`() {
        for ((escrito, hora) in listOf("8" to "08:00", "830" to "08:30", "8:30" to "08:30", "8.30" to "08:30", "8 30" to "08:30", "8h30" to "08:30", " 17,05 " to "17:05", "0:00" to "00:00"))
            assertEquals(hora, Textos.leerHora(escrito), escrito)
        for (malo in listOf("", "24", "8:60", "ocho", "8:3", "12345", "-8")) assertNull(Textos.leerHora(malo), malo)
        assertEquals("Lunes 14", Textos.largo(hoy)); assertEquals("domingo 13", Textos.bajo("2026-12-13")); assertEquals("diciembre", Textos.mes(hoy))
        assertEquals("4 h", Textos.horas(4.0)); assertEquals("30 min", Textos.horas(0.5)); assertEquals("0 h", Textos.horas(0.0)); assertEquals("103 h 30 min", Textos.horas(103.5))
    }
    @Test fun `la medianoche no se come el ultimo minuto`() {
        val d = Dia("2026-12-13", Tipo.TRABAJO, listOf(Tramo("21:00", "23:59")))
        for (r in Redondeo.values()) assertEquals(3.0, Calculo.horasDia(d, r), 0.0)
    }

    @Test fun `el total en letras y el digito del CUIT`() {
        for ((n, t) in listOf(380035.0 to "trescientos ochenta mil treinta y cinco", 104710.91 to "ciento cuatro mil setecientos diez con 91/100", 21001.0 to "veintiún mil un", 100.0 to "cien", 1000.05 to "mil con 05/100", 1_000_000.0 to "un millón", 2_131_516.0 to "dos millones ciento treinta y un mil quinientos dieciséis")) assertEquals(t, Textos.enLetras(n))
        assertEquals("20-12345678-6", Textos.cuit("20 12345678 6")); for (m in listOf("20-12345678-9", "2012345678", "", "20-12345678-6x")) assertNull(Textos.cuit(m))
    }
    @Test fun `un dia anterior al primer valor hora no se paga a cero`() {
        val casa = Casa.nueva("Ana", "Pablo", Categoria.CUIDADO, true, "2023-06-01", "2026-12-14", Escalas.MES_INICIAL, Escalas.INICIAL); val l = Libro(); val c = Cuaderno(l) {}
        c.anotarDia("2026-11-30", "08:00", "12:00", hoy, "08:00", 1)
        assertEquals(Calculo.r2(4 * casa.valorEn("2026-11-30")), Cuentas(casa, l).liquidar("2026-11").basico, 0.0)
    }
}
