package bitacora.enlace

import bitacora.calculo.Casa
import bitacora.calculo.Cuaderno
import bitacora.calculo.Libro
import bitacora.nucleo.Rol
import org.json.JSONObject
import java.io.File
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Dos teléfonos guardados por la 0.12.1, y un mensaje de cada uno, tal como los escribió esa versión: con
 * direcciones de internet («di» y «d») y con el camino directo prendido («c3»). Nombres, horas y claves inventados.
 */
class VersionAnteriorTest {
    private val hoy = "2026-12-14"; private val b64 = Base64.getDecoder()
    private val o = JSONObject(javaClass.getResource("/telefonos-0.12.1.json")!!.readText())
    private fun guardado(quien: String) = o.getJSONObject(quien)
    private fun nodo(r: Rol, j: JSONObject): Nodo {
        val f = KeyFactory.getInstance("EC"); val privada = f.generatePrivate(PKCS8EncodedKeySpec(b64.decode(j.getString("privada")))); val x509 = f.generatePublic(X509EncodedKeySpec(b64.decode(j.getString("publica")))).encoded
        val firmante = object : Firmante { override val publica = P256.corta(x509); override fun firmar(datos: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run { initSign(privada); update(datos); sign() } }
        return Nodo(r, Estado.de(j.getJSONObject("estado")), Libro.deLineas(j.getString("libro"))!!, Casa.de(j.getJSONObject("casa")), firmante, Secretos.de(j.getJSONObject("claves").toString()))
    }
    private val t = nodo(Rol.ENVIA, guardado("trabaja")); private val p = nodo(Rol.RECIBE, guardado("paga"))
    private fun entregar(a: Nodo, cual: String) = a.recibir(a.llaves!!.abrir("buzon", b64.decode(o.getString(cual)))!!, "el buzón cifrado", 9)!!
    private fun claro(n: Nodo) = JSONObject(Compacto.abrir(n.armar(hoy, listOf("wss://nos.lol")))!!)

    @Test fun `los datos guardados se abren igual`() {
        for (q in listOf("trabaja", "paga")) { assertEquals(2, guardado(q).getJSONObject("estado").getJSONArray("di").length()); assertTrue(guardado(q).getJSONObject("casa").getBoolean("c3")) }
        for (n in listOf(t, p)) {
            assertTrue(n.vinculado); assertFalse(n.pendiente); assertTrue(n.usaBuzon); assertEquals(2, n.libro.asientos.size); assertEquals("12:30", n.libro.vigente("2026-12-11")!!.tramos.single().sale)
            assertEquals("internet, directo", n.estado.recibidoPor); assertEquals(listOf("wss://nos.lol", "wss://nostr.mom"), n.estado.servidores)
        }
        assertEquals(4518.27, p.casa!!.valorEn(hoy)); assertEquals(mapOf(1 to 4.5), p.casa!!.habituales); assertEquals(listOf("Eva"), p.casa!!.familia); assertEquals(t.casa, p.casa)
        // Al volver a guardar solo se van las direcciones, y «c3» queda apagado.
        val e = guardado("paga").getJSONObject("estado").also { it.remove("di") }; assertTrue(e.similar(p.estado.json())); assertTrue(guardado("paga").getJSONObject("casa").put("c3", false).similar(JSONObject(p.casa!!.json().toString())))
    }

    @Test fun `lo que manda la version anterior llega, y las direcciones no se miran`() {
        assertEquals(listOf(hoy), entregar(p, "deTrabaja").fechas); assertFalse(p.estado.conflicto); assertEquals("08:00", p.libro.vigente(hoy)!!.tramos.single().entra)
        assertEquals(5000.0, entregar(t, "dePaga").casa!!.valorEn(hoy)); assertFalse("203.0.113.5" in t.estado.json().toString())
        assertNull(p.recibir(p.llaves!!.abrir("buzon", b64.decode(o.getString("deTrabaja")))!!, "", 10), "repetido no hace nada")
    }

    @Test fun `lo que se manda tiene todo lo que la version anterior exige`() {
        for (n in listOf(t, p)) claro(n).let { j -> for (k in listOf("s", "sv", "b", "d", "n", "cv", "pi")) assertTrue(j.has(k), k); assertEquals(0, j.getJSONArray("d").length()) }
        val c = claro(p).getJSONObject("c"); assertEquals(false, c.get("c3")); for (k in listOf("c1", "c2", "c4")) assertEquals(true, c.get(k), k)
        assertEquals(guardado("paga").getJSONObject("casa").keySet(), c.keySet()); assertNotNull(Casa.de(c))
        // Con BITACORA_PARA_ANTERIOR se guardan dos mensajes para que los lea el código de esa versión.
        System.getenv("BITACORA_PARA_ANTERIOR")?.let { f ->
            Cuaderno(t.libro).llegar(hoy, "08:00", 3); p.casa = p.casa!!.conValor("2026-12-01", 6000.0, "x"); val b = Base64.getEncoder()
            File(f).writeText(JSONObject().put("deTrabaja", b.encodeToString(t.llaves!!.cifrar("buzon", t.armar(hoy)))).put("dePaga", b.encodeToString(p.llaves!!.cifrar("buzon", p.armar(hoy)))).toString())
        }
    }
}
