package bitacora.nucleo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MensajesTest {
    private val v = Vinculo(Vinculo.nuevoCodigo())

    @Test fun `paquete va y vuelve, y cerrado entra en un valor de Bluetooth`() {
        val largas = List(9) { "2001:0db8:85a3:0000:0000:8a2e:0370:733$it" }
        val p = Paquete(3, 1_798_500_000_000, true, largas, "WiFi")
        val q = Paquete.de(p.bytes())
        assertNotNull(q)
        assertEquals(3, q.jornada); assertEquals(true, q.trabajando); assertEquals("WiFi", q.red)
        assertEquals(largas.take(Paquete.MAX_DIRS), q.dirs)
        assertTrue(v.cifrar("paquete", p.bytes()).size <= 512, "no entra en un valor de Bluetooth")
        assertNull(Paquete.de("no es un paquete".toByteArray()))
        assertNull(Paquete.de("{}".toByteArray()))
    }

    @Test fun `direcciones solo numericas`() {
        assertEquals(31234, Dirs.socket("203.0.113.5/31234")?.port)
        assertEquals("203.0.113.5", Dirs.socket("203.0.113.5/31234")?.let { Dirs.ip(it.address) })
        assertNotNull(Dirs.socket("2001:db8::1/20000"))
        for (mala in listOf("", "203.0.113.5", "203.0.113.5/0", "203.0.113.5/70000", "ejemplo.com/80", "dead.beef/80", "1.2.3/80", "999.1.1.1/80", "/80", "2001:db8::zz/80"))
            assertNull(Dirs.socket(mala), mala)
    }

    @Test fun `rondas`() {
        val ahora = 1_798_500_012_345
        val r = Rondas.propuesta(ahora)
        assertTrue(Rondas.empieza(r) - ahora in 30_001..60_000)
        assertEquals(Rondas.termina(r), Rondas.empieza(r + 1))
        assertEquals(Directo.RONDA_MS, Rondas.termina(r) - Rondas.sondaDesde(r))
        val caminos = (r until r + Rondas.TOTAL).map(Rondas::camino)
        assertEquals(10, caminos.count { it == Camino.DIRECTO_GUARDADA }); assertEquals(10, caminos.count { it == Camino.DIRECTO_FRESCA })
        assertTrue((r until r + Rondas.TOTAL).map(Directo::puerto).toSet().size == Rondas.TOTAL, "cada ronda usa un puerto distinto")
        assertEquals("datos con WiFi", Rondas.redes("WiFi", "datos")); assertEquals(Rondas.redes("datos", "WiFi"), Rondas.redes("WiFi", "datos"))
    }
}
