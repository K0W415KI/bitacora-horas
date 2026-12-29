package bitacora.calculo

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Contra los PDF que publicó ARCA. Con BITACORA_PDF apuntando a una carpeta de esc-01.pdf a esc-12.pdf, prueba el año entero. */
class LectorEscalaTest {
    private fun pdf(n: String) = javaClass.getResource("/arca/$n")!!.readBytes()

    @Test fun `lee las dos formas en que ARCA publica la escala`() {
        assertEquals(Escalas.MES_INICIAL to Escalas.INICIAL, LectorEscala.leer(pdf("esc-12.pdf")))
        val (mes, nov) = LectorEscala.leer(pdf("esc-11.pdf"))!!; assertEquals("2026-11", mes); assertEquals(Par(4447.11, 4918.66), nov[Categoria.CUIDADO]); assertEquals(Par(null, 4447.11), nov[Categoria.CASEROS])
        assertEquals(emptyList(), Escalas.controlar(Escalas.INICIAL, nov, "2026-12", "2026-12", 8.0))
    }

    @Test fun `lo que no es una escala no se lee`() {
        assertNull(LectorEscala.leer(ByteArray(0))); assertNull(LectorEscala.leer("<html>No existe</html>".toByteArray())); assertNull(LectorEscala.leer(pdf("esc-12.pdf").copyOf(5000)))
        assertNull(LectorEscala.leer("%PDF-1.7 vacío".toByteArray()))
    }

    @Test fun `todas las del año encadenan`() {
        val dir = System.getenv("BITACORA_PDF") ?: return; var antes: Escala? = null
        for (m in 1..12) { val mes = "2026-%02d".format(m); val r = assertNotNull(LectorEscala.leer(File(dir, "esc-%02d.pdf".format(m)).readBytes()), mes); assertEquals(mes, r.first); antes?.let { println("ESCALA $mes " + Escalas.controlar(r.second, it, r.first, mes, 8.0)) }; antes = r.second }
    }
}
