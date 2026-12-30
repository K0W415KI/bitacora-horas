package bitacora.enlace

import bitacora.calculo.Casa
import bitacora.calculo.Categoria
import bitacora.calculo.Cuaderno
import bitacora.calculo.Libro
import bitacora.calculo.Par
import bitacora.nucleo.Rol
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FirmanteDePrueba : Firmante {
    private val k = KeyPairGenerator.getInstance("EC").run { initialize(ECGenParameterSpec("secp256r1")); generateKeyPair() }
    override val publica: ByteArray = P256.corta(k.public.encoded)
    override fun firmar(datos: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run { initSign(k.private); update(datos); sign() }
}

/** Dos teléfonos en la misma máquina, sin caminos de por medio. Nombres y horas inventados. */
class EnlaceTest {
    private val hoy = "2026-12-14"; private var reloj = 0L
    private val escala = mapOf(Categoria.GENERALES to Par(4237.25, 4518.27), Categoria.CUIDADO to Par(4518.27, 4997.36), Categoria.ESPECIFICAS to Par(4770.72, 5175.33), Categoria.SUPERVISION to Par(5002.21, 5424.5), Categoria.CASEROS to Par(null, 4518.27))
    private fun casaNueva() = Casa.nueva("Ana", "Pablo", Categoria.CUIDADO, true, "2023-06-01", hoy, "2026-12", escala)
    private fun nodo(r: Rol, libro: Libro = Libro(), casa: Casa? = null) = Nodo(r, Estado(), libro, casa, FirmanteDePrueba(), Secretos.nuevos())
    private fun Nodo.anotar(f: Cuaderno.() -> Unit) = Cuaderno(libro).f()

    private fun unir(t: Nodo, p: Nodo) {
        assertNull(p.vincular(t.invitacion("Ana").texto(), "Pablo")); assertNull(t.vincular(p.invitacion("Pablo").texto(), "Ana"))
    }
    private fun pasar(de: Nodo, a: Nodo, uso: String = "paquete"): Novedades? = a.llaves!!.abrir(uso, de.llaves!!.cifrar(uso, de.armar(hoy)))?.let { a.recibir(it, "WiFi", ++reloj) }

    @Test fun `los codigos se leen y cada uno responde al otro`() {
        val t = nodo(Rol.ENVIA); val p = nodo(Rol.RECIBE, casa = casaNueva()); val otro = nodo(Rol.RECIBE)
        val q = t.invitacion("Ana").texto(); assertTrue(q.length < 260, "${q.length}"); assertEquals("Ana", Invitacion.de(q)!!.nombre)
        for (malo in listOf("", "hola", "BH1.", q.dropLast(60), q.replaceRange(10, 14, "AAAA"), "https://x.com")) assertNull(Invitacion.de(malo), malo)
        assertEquals("Ese código es de otro teléfono que paga.", p.vincular(otro.invitacion("X").texto(), "Pablo"))
        assertNotNull(t.vincular(p.invitacion("Pablo").texto(), "Ana"), "quien paga tiene que escanear primero")
        assertNull(p.vincular(q, "Pablo")); assertNull(otro.vincular(nodo(Rol.ENVIA).invitacion("Eva").texto(), "X"))
        assertNotNull(t.vincular(otro.invitacion("X").texto(), "Ana"), "es respuesta a otro código"); assertFalse(t.vinculado)
        assertNull(t.vincular(p.invitacion("Pablo").texto(), "Ana"))
        assertEquals(t.llaves!!.servicioBt, p.llaves!!.servicioBt); assertEquals(t.llaves!!.nombreLan, p.llaves!!.nombreLan); assertEquals(t.llaves!!.publica(Rol.RECIBE), p.llaves!!.publica(Rol.RECIBE))
    }

    @Test fun `solo el otro telefono abre, y solo si lo firmo el vinculado`() {
        val t = nodo(Rol.ENVIA); val p = nodo(Rol.RECIBE); unir(t, p); val x = nodo(Rol.RECIBE); unir(nodo(Rol.ENVIA), x)
        val m = "hola".toByteArray(); val s = t.llaves!!.cifrar("paquete", m)
        assertContentEquals(m, p.llaves!!.abrir("paquete", s)); assertNull(x.llaves!!.abrir("paquete", s)); assertNull(t.llaves!!.abrir("paquete", s)); assertNull(p.llaves!!.abrir("buzon", s))
        assertNull(p.llaves!!.abrir("paquete", s.also { it[60] = (it[60] + 1).toByte() })); assertNull(p.llaves!!.abrir("paquete", ByteArray(5)))
        // Alguien que vio el código de Pablo puede cerrarle un sobre, pero no firmarlo como Ana.
        val intruso = Llavero(Rol.ENVIA, FirmanteDePrueba(), Secretos.nuevos(), p.invitacion("Pablo")); assertNull(p.llaves!!.abrir("paquete", intruso.cifrar("paquete", m)))
        assertContentEquals(m, p.llaves!!.abrir("pedido", t.llaves!!.cifrar("pedido", m)))
        assertEquals(1, listOf(1, 3000, 8000).map { t.llaves!!.cifrar("buzon", ByteArray(it)).size }.toSet().size, "en el buzón todos miden lo mismo")
        assertTrue(t.llaves!!.cifrar("buzon", ByteArray(9000)).size > 16000)
    }

    @Test fun `horas para un lado, configuracion para el otro, y nada pendiente`() {
        val t = nodo(Rol.ENVIA); val p = nodo(Rol.RECIBE, casa = casaNueva()); t.anotar { llegar(hoy, "08:00", 1) }; unir(t, p)
        assertTrue(t.pendiente && p.pendiente)
        assertEquals(listOf(hoy), pasar(t, p)!!.fechas); val n = pasar(p, t)!!; assertEquals("Casa de Pablo", n.casa!!.nombre); assertNull(n.casaAntes)
        assertFalse(t.pendiente); assertTrue(p.pendiente); pasar(t, p); assertFalse(p.pendiente)
        t.anotar { salir(hoy, "12:00", 2) }; assertTrue(t.pendiente); pasar(t, p); assertEquals("12:00", p.libro.vigente(hoy)!!.tramos.single().sale)
        assertTrue(p.estado.sello.startsWith("2|" + t.libro.ultima))
        p.casa = p.casa!!.conValor("2026-12-01", 5000.0, "x"); val v = pasar(p, t)!!; assertEquals(4518.27, v.casaAntes!!.valorEn(hoy)); assertEquals(5000.0, v.casa!!.valorEn(hoy))
        // Pregunta y respuesta.
        p.casa = p.casa!!.con { copy(preguntas = mapOf(hoy to 2)) }; pasar(p, t); t.responder(hoy); assertTrue(t.pendiente)
        assertEquals(listOf(hoy), pasar(t, p)!!.respuestas); pasar(p, t); assertFalse(t.pendiente)
        assertEquals(t.estado, Estado.de(org.json.JSONObject(t.estado.json().toString())))
    }

    @Test fun `un mensaje repetido o viejo no hace nada, y uno perdido lo cubre el siguiente`() {
        val t = nodo(Rol.ENVIA); val p = nodo(Rol.RECIBE, casa = casaNueva()); unir(t, p); t.anotar { anotarDia("2026-12-02", "08:00", "12:00", hoy, "09:00", 1) }
        val viejo = t.armar(hoy); t.anotar { anotarDia("2026-12-03", "08:00", "12:00", hoy, "09:00", 2) }; val nuevo = t.armar(hoy)
        assertEquals(2, p.recibir(nuevo, "", 1)!!.fechas.size); assertNull(p.recibir(viejo, "", 2)); assertNull(p.recibir(nuevo, "", 3)); assertNull(p.recibir(ByteArray(9), "", 3)); assertEquals(2, p.libro.asientos.size)
    }

    @Test fun `manda dos meses y todo lo no confirmado`() {
        val t = nodo(Rol.ENVIA); val p = nodo(Rol.RECIBE, casa = casaNueva()); unir(t, p)
        for (m in 6..12) for (d in 1..9) t.anotar { anotarDia("2026-%02d-%02d".format(m, d), "08:00", "12:00", hoy, "09:00", 1) }
        assertEquals(63, pasar(t, p)!!.fechas.size); val todo = t.armar(hoy).size; pasar(p, t); val corto = t.armar(hoy).size
        assertTrue(corto < todo, "$corto $todo"); assertNotNull(pasar(t, p)); assertEquals(63, p.libro.asientos.size)
        assertTrue(corto < 7000, "dos meses entran en un sobre del buzón: $corto")
    }

    @Test fun `un libro cambiado por atras no se acepta`() {
        val t = nodo(Rol.ENVIA); val p = nodo(Rol.RECIBE, casa = casaNueva()); unir(t, p); t.anotar { anotarDia("2026-12-02", "08:00", "12:00", hoy, "09:00", 1) }; pasar(t, p); pasar(p, t)
        t.libro = Libro(); t.anotar { anotarDia("2026-12-02", "08:00", "17:00", hoy, "09:00", 1) }
        assertTrue(pasar(t, p)!!.conflicto); assertTrue(p.estado.conflicto); assertEquals("12:00", p.libro.vigente("2026-12-02")!!.tramos.single().sale)
    }

    @Test fun `quien trabaja cambia de telefono y recupera sus horas, sin perder lo que ya anoto en el nuevo`() {
        val t = nodo(Rol.ENVIA); val p = nodo(Rol.RECIBE, casa = casaNueva()); unir(t, p); t.anotar { anotarDia("2026-12-02", "08:00", "12:00", hoy, "09:00", 1) }; pasar(t, p)
        val t2 = nodo(Rol.ENVIA); t2.anotar { llegar(hoy, "08:30", 5) }; unir(t2, p); assertTrue(t2.estado.pide)
        assertFalse(pasar(t2, p)!!.conflicto); assertEquals(1, p.libro.asientos.size); assertTrue(p.pendiente)
        assertTrue(pasar(p, t2)!!.recuperado); assertEquals(listOf("2026-12-02", hoy), t2.libro.dias().map { it.fecha }); assertNotNull(t2.casa)
        assertEquals(listOf(hoy), pasar(t2, p)!!.fechas); pasar(p, t2); assertFalse(t2.pendiente); assertFalse(p.estado.conflicto)
        assertNull(p.llaves!!.abrir("paquete", t.llaves!!.cifrar("paquete", t.armar(hoy))), "el teléfono viejo ya no entra")
    }

    @Test fun `quien paga cambia de telefono y recupera horas y configuracion`() {
        val t = nodo(Rol.ENVIA); val p = nodo(Rol.RECIBE, casa = casaNueva().conValor("2026-12-01", 5555.0, "x")); unir(t, p); t.anotar { anotarDia("2026-12-02", "08:00", "12:00", hoy, "09:00", 1) }; pasar(t, p); pasar(p, t)
        val p2 = nodo(Rol.RECIBE); unir(t, p2); assertTrue(p2.estado.pide)
        pasar(p2, t); assertTrue(pasar(t, p2)!!.recuperado); assertEquals(5555.0, p2.casa!!.valorEn(hoy)); assertEquals(1, p2.libro.asientos.size)
        p2.casa = p2.casa!!.con { copy(nombre = "Lo de Pablo") }; assertEquals("Lo de Pablo", pasar(p2, t)!!.casa!!.nombre)
        pasar(t, p2); assertFalse(p2.pendiente)
    }

    @Test fun `el buzon se usa solo si los dos lo aceptan`() {
        val t = nodo(Rol.ENVIA); val p = nodo(Rol.RECIBE, casa = casaNueva()); unir(t, p); pasar(p, t); assertTrue(t.usaBuzon)
        t.buzonMio(false); pasar(t, p); assertFalse(p.usaBuzon); assertFalse(t.usaBuzon); t.buzonMio(true); pasar(t, p); assertTrue(p.usaBuzon)
        p.casa = p.casa!!.con { copy(buzon = false) }; pasar(p, t); assertFalse(t.usaBuzon)
    }

    @Test fun `un familiar recibe la copia y nada de lo que mande cambia algo`() {
        val p = nodo(Rol.RECIBE, casa = casaNueva()); fun fam(r: Rol) = Nodo(r, Estado(), Libro(), null, FirmanteDePrueba(), Secretos.nuevos(), familia = true)
        val s = fam(Rol.ENVIA); s.casa = p.casa; s.anotar { anotarDia("2026-12-02", "08:00", "12:00", hoy, "09:00", 1) }; val m = fam(Rol.RECIBE)
        assertNull(m.vincular(s.invitacion("Pablo").texto(), "Eva")); assertNull(s.vincular(m.invitacion("Eva").texto(), "Pablo")); assertTrue(s.pendiente); assertFalse(m.pendiente)
        assertEquals(listOf("2026-12-02"), pasar(s, m)!!.fechas); assertEquals(p.casa, m.casa); pasar(m, s); assertFalse(s.pendiente)
        // Una copia modificada en el teléfono de quien mira no vuelve.
        m.casa = m.casa!!.con { copy(nombre = "Otra") }; m.anotar { anotarDia("2026-12-03", "08:00", "20:00", hoy, "09:00", 2) }; val antes = s.casa; assertFalse(pasar(m, s)!!.hay); assertEquals(antes, s.casa); assertEquals(1, s.libro.asientos.size)
        // Los códigos de familia y los de trabajo no se mezclan.
        val t = nodo(Rol.ENVIA); assertNotNull(m.vincular(t.invitacion("Ana").texto(), "Eva")); assertNotNull(p.vincular(s.invitacion("Pablo").texto(), "Pablo"))
        // Al vincular de nuevo se empieza con una copia limpia.
        val s2 = fam(Rol.ENVIA); s2.casa = p.casa!!.copy(v = 1); s2.anotar { anotarDia("2026-12-09", "08:00", "12:00", hoy, "09:00", 1) }; assertNull(m.vincular(s2.invitacion("Pablo").texto(), "Eva")); assertNull(s2.vincular(m.invitacion("Eva").texto(), "Pablo"))
        assertFalse(pasar(s2, m)!!.conflicto); assertEquals(listOf("2026-12-09"), m.libro.dias().map { it.fecha })
    }

    @Test fun `pasar con la camara en cualquier orden`() {
        val b = ByteArray(2500).also { Random(1).nextBytes(it) }; val l = Cuadros.partir(b); assertTrue(l.size in 5..12 && l.all { it.length < 460 })
        val j = Cuadros.Junta(); assertNull(j.sumar("cualquier cosa")); val mezcla = (l + l).shuffled(Random(2)); var r: ByteArray? = null
        for (x in mezcla) { r = j.sumar(x) ?: r }; assertContentEquals(b, r); assertEquals(l.size to l.size, j.progreso)
        assertNotEquals(l, Cuadros.partir(ByteArray(2500)))
    }

    @Test fun `secretos van y vuelven`() { val s = Secretos.nuevos(); val r = Secretos.de(s.json()); assertContentEquals(s.abrir, r.abrir); assertEquals(s.buzon, r.buzon); assertContentEquals(s.azar, r.azar) }
}
