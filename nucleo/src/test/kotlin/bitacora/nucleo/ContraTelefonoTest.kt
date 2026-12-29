package bitacora.nucleo

import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Prueba el camino de la red local contra la app de prueba instalada en un teléfono (o un emulador)
 * conectado por USB. La computadora hace de «teléfono que recibe». Solo corre si se le pasan el código
 * y el puerto; en una compilación común se saltea.
 *
 *   adb forward tcp:47000 tcp:<puerto en el que escucha la app>
 *   BITACORA_CODIGO=<los 16 números> BITACORA_PUERTO=47000 sh gradlew :nucleo:test --tests '*ContraTelefono*'
 */
class ContraTelefonoTest {
    @Test fun `la app entrega el paquete por la red local y rechaza otro codigo`() {
        val codigo = System.getenv("BITACORA_CODIGO") ?: return
        val destino = InetSocketAddress("127.0.0.1", System.getenv("BITACORA_PUERTO").toInt())
        val acuse = Paquete(0, System.currentTimeMillis(), false, emptyList(), "USB").bytes()

        val p = ClienteLan.pedir(Vinculo(codigo), destino, acuse)?.let { Paquete.de(it) }
        assertNotNull(p, "la app no entregó el paquete")
        println("PAQUETE RECIBIDO: jornada ${p.jornada}, trabajando ${p.trabajando}, red «${p.red}», ${p.dirs.size} direcciones, hace ${System.currentTimeMillis() - p.t} ms")
        assertTrue(p.jornada >= 1); assertEquals(true, p.trabajando)

        assertNull(ClienteLan.pedir(Vinculo(Vinculo.nuevoCodigo()), destino, acuse), "con otro código no tiene que contestar")
    }
}
