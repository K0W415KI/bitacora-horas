package bitacora.enlace

import bitacora.calculo.Casa
import bitacora.calculo.Categoria
import bitacora.calculo.Cuaderno
import bitacora.calculo.Escalas
import bitacora.calculo.Libro
import bitacora.nucleo.Buzon
import bitacora.nucleo.Mensaje
import bitacora.nucleo.Rol
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Contra servidores públicos de verdad, con datos inventados. Solo corre si se le pide:
 *   BITACORA_BUZON="wss://relay.damus.io" sh gradlew :enlace:test --tests '*BuzonReal*' -i
 */
class BuzonRealTest {
    @Test fun `un telefono deja sus horas y el otro las recoge despues`() {
        val srv = System.getenv("BITACORA_BUZON")?.split(' ') ?: return; val hoy = "2026-12-14"
        fun nodo(r: Rol, l: Libro, c: Casa?) = Nodo(r, Estado(), l, c, FirmanteDePrueba(), Secretos.nuevos())
        val t = nodo(Rol.ENVIA, Libro(), null); val p = nodo(Rol.RECIBE, Libro(), Casa.nueva("Ana", "Pablo", Categoria.CUIDADO, true, "2023-06-01", hoy, "2026-12", Escalas.INICIAL))
        assertNull(p.vincular(t.invitacion("Ana").texto(), "Pablo")); assertNull(t.vincular(p.invitacion("Pablo").texto(), "Ana")); Cuaderno(t.libro).anotarDia("2026-12-02", "08:00", "12:00", hoy, "09:00", 1)
        Buzon(t.llaves!!, Rol.ENVIA, srv).use { b ->
            b.conectar(); println("BUZON estado ${b.estado}"); for (i in 1..3) b.publicar(t.armar(hoy), venceEnDias = 1).forEach { println("BUZON dejar $i ${it.servidor} ${it.ok} «${it.detalle}»") }
        }
        val m = CopyOnWriteArrayList<Mensaje>(); Buzon(p.llaves!!, Rol.RECIBE, srv) { m += it }.use { b -> b.conectar(); println("BUZON leer ${b.leer(System.currentTimeMillis() / 1000 - 600)}") }
        println("BUZON llegaron ${m.map { it.servidor }.groupingBy { it }.eachCount()}")
        m.sortedByDescending { it.creado }.forEach { p.recibir(it.bytes, "el buzón", 1) }; assertEquals("12:00", p.libro.vigente("2026-12-02")?.tramos?.single()?.sale)
    }
}
