package bitacora.nucleo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MensajesTest {
    private val v = Vinculo(Vinculo.nuevoCodigo())

    @Test fun `paquete va y vuelve, y cerrado entra en un valor de Bluetooth`() {
        val p = Paquete(3, 1_798_500_000_000, true, "WiFi")
        val q = Paquete.de(p.bytes())
        assertNotNull(q)
        assertEquals(3, q.jornada); assertEquals(true, q.trabajando); assertEquals("WiFi", q.red)
        assertTrue(v.cifrar("paquete", p.bytes()).size <= 512, "no entra en un valor de Bluetooth")
        assertNull(Paquete.de("no es un paquete".toByteArray()))
        assertEquals(3, Paquete.de("""{"j":3,"t":1,"e":true,"dirs":["203.0.113.5"],"red":"WiFi"}""".toByteArray())?.jornada, "de una versión anterior")
        assertNull(Paquete.de("{}".toByteArray()))
    }
}
