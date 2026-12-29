package bitacora.nucleo

import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.math.BigInteger
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlin.test.*

class NucleoTest {
    private val codigo = Vinculo.nuevoCodigo()
    private val v = Vinculo(codigo)
    private val lo = InetAddress.getLoopbackAddress()

    @Test fun `codigo con un digito mal no pasa`() {
        assertTrue(Vinculo.valido(Vinculo.legible(codigo)))
        for (i in 0 until 16) {
            val m = codigo.replaceRange(i, i + 1, ((codigo[i] - '0' + 3) % 10).toString())
            assertFalse(Vinculo.valido(m), m)
        }
        assertFalse(Vinculo.valido("123"))
    }

    @Test fun `los dos telefonos derivan lo mismo y otro codigo no abre`() {
        val b = Vinculo(Vinculo.legible(codigo)); val ajeno = Vinculo(Vinculo.nuevoCodigo())
        assertEquals(v.servicioBt, b.servicioBt); assertNotEquals(v.servicioBt, ajeno.servicioBt)
        val c = v.cifrar("paquete", "hola".toByteArray())
        assertEquals("hola", String(b.abrir("paquete", c)!!))
        assertNull(b.abrir("acuse", c)); assertNull(ajeno.abrir("paquete", c)); assertNull(b.abrir("paquete", ByteArray(5)))
        c[20] = (c[20] + 1).toByte(); assertNull(b.abrir("paquete", c))
    }

    @Test fun `BIP340 vectores oficiales`() {
        val z = ByteArray(32)
        assertEquals("F9308A019258C31049344F85F89D5229B531C845836F99B08601F113BCE036F9".lowercase(), Bip340.publica(BigInteger.valueOf(3)).hex())
        assertEquals("E907831F80848D1069A5371B402410364BDF1C5F8307B0084C55F1CE2DCA821525F66A4A85EA8B71E482A74F382D2CE5EBEEE8FDB2172F477DF4900D310536C0".lowercase(),
            Bip340.firmar(BigInteger.valueOf(3), z, z).hex())
        // Vector 1
        val d = BigInteger("B7E151628AED2A6ABF7158809CF4F3C762E7160F38B4DA56A784D9045190CFEF", 16)
        val m = "243F6A8885A308D313198A2E03707344A4093822299F31D0082EFA98EC4E6C89".deHex()
        assertEquals("dff1d77f2a671c5f36183726db2341be58feae1da2deced843240f7b502ba659", Bip340.publica(d).hex())
        assertEquals("6896BD60EEAE296DB48A229FF71DFE071BDE413E6D43F917DC8DCF8C78DE33418906D11AC976ABCCB20B091292BFF4EA897EFCB639EA871CFA95F6DE339E4B0A".lowercase(),
            Bip340.firmar(d, m, z.clone().also { it[31] = 1 }).hex())
        repeat(8) {
            val k = v.privada(Rol.ENVIA) + BigInteger.valueOf(it.toLong()); val f = Bip340.firmar(k, m)
            assertTrue(Bip340.verificar(Bip340.publica(k), m, f)); f[40] = (f[40] + 1).toByte(); assertFalse(Bip340.verificar(Bip340.publica(k), m, f))
        }
    }

    @Test fun `red de la casa entrega y rechaza ajenos`() {
        var acuse = ""
        ServidorLan(v, 0, { "paquete 7".toByteArray() }, { acuse = String(it) }).use { s ->
            val d = InetSocketAddress(lo, s.puerto)
            assertEquals("paquete 7", String(ClienteLan.pedir(Vinculo(codigo), d, "ok 7".toByteArray())!!))
            for (i in 1..50) if (acuse.isEmpty()) Thread.sleep(20)
            assertEquals("ok 7", acuse)
            assertNull(ClienteLan.pedir(Vinculo(Vinculo.nuevoCodigo()), d, ByteArray(1), 1000))
        }
        assertNull(ClienteLan.pedir(v, InetSocketAddress(lo, 1), ByteArray(1), 500))
    }

    @Test fun `en la casa cada vinculo tiene su puerto, y si esta ocupado usa otro`() {
        assertEquals(v.puertoLan, Vinculo(codigo).puertoLan); assertTrue(v.puertoLan in 20_000 until 30_000)
        ServidorLan(v, 0, { ByteArray(1) }, { }).use { a -> ServidorLan(v, a.puerto, { "hola".toByteArray() }, { }).use { b ->
            assertTrue(a.puerto != b.puerto); assertEquals("hola", String(ClienteLan.pedir(v, InetSocketAddress(lo, b.puerto), ByteArray(1))!!))
        } }
    }

    private fun par(destinoB: Int? = null, codigoB: String = codigo, bloquear: Boolean = false): Pair<Conexion, Conexion> {
        val a = DatagramSocket(0, lo); val b = DatagramSocket(0, lo); val hasta = System.currentTimeMillis() + 1500
        lateinit var rb: Conexion
        val t = thread { rb = Directo.sondear(Vinculo(codigoB), Rol.RECIBE, 9, b, if (bloquear) listOf(InetSocketAddress(lo, 9)) else listOf(InetSocketAddress(lo, destinoB ?: a.localPort)), hasta) }
        val ra = Directo.sondear(v, Rol.ENVIA, 9, a, listOf(InetSocketAddress(lo, if (bloquear) 9 else b.localPort)), hasta)
        t.join(); a.close(); b.close(); return ra to rb
    }

    @Test fun `directo conecta en los dos sentidos`() {
        val (a, b) = par(); assertTrue(a.ok && b.ok); assertEquals("IPv4", a.familia)
        // Uno no conoce bien la dirección del otro, pero contesta a la que le llegó.
        val (c, d) = par(destinoB = 9); assertTrue(c.ok && d.ok)
    }

    @Test fun `directo falla sin camino, con otro codigo o sin direccion`() {
        val (a, b) = par(bloquear = true); assertFalse(a.ok || b.ok); assertEquals("no llegó ninguna respuesta", a.detalle)
        val (c, d) = par(codigoB = Vinculo.nuevoCodigo()); assertFalse(c.ok || d.ok)
        DatagramSocket(0, lo).use { assertFalse(Directo.sondear(v, Rol.ENVIA, 1, it, emptyList(), System.currentTimeMillis() + 100).ok) }
    }

    @Test fun `direcciones publicas`() {
        for (x in listOf("8.8.8.8", "2800:810::1", "100.63.0.1")) assertTrue(Directo.publica(InetAddress.getByName(x)), x)
        for (x in listOf("192.168.1.5", "10.0.0.1", "100.64.3.2", "100.127.0.1", "fe80::1", "fd00::1", "127.0.0.1", "::1")) assertFalse(Directo.publica(InetAddress.getByName(x)), x)
        assertTrue((0..5000L).all { Directo.puerto(it + 90_000_000) in 20_000..59_999 })
    }

    @Test fun `STUN lee la direccion externa`() {
        val srv = DatagramSocket(0, lo)
        thread(isDaemon = true) {
            val b = ByteArray(100); val p = DatagramPacket(b, 100); srv.receive(p)
            val id = b.copyOfRange(8, 20); val m = Directo.MAGIA
            val r = ByteBuffer.allocate(40).putShort(0x0101).putShort(20).putInt(m).put(id)
                .putShort(0x8022.toShort()).putShort(3).put("abc".toByteArray()).put(0)
                .putShort(0x0020).putShort(8).put(0).put(1).putShort((54321 xor (m ushr 16)).toShort())
                .putInt(ByteBuffer.wrap(byteArrayOf(200.toByte(), 45, 1, 2)).int xor m)
            srv.send(DatagramPacket(r.array(), 40, p.socketAddress))
        }
        DatagramSocket(0, lo).use { assertEquals(InetSocketAddress("200.45.1.2", 54321), Directo.externa(it, InetSocketAddress(lo, srv.localPort))) }
        assertNull(Directo.leerStun(ByteArray(20), ByteArray(12)))
        // Un atributo que dice medir más de lo que mide no rompe nada.
        assertNull(Directo.leerStun(ByteBuffer.allocate(24).putShort(0x0101).putShort(4).putInt(Directo.MAGIA).put(ByteArray(12)).putShort(0x20).putShort(900).array(), ByteArray(12)))
    }

    /** Servidor de Nostr de mentira, que valida firmas y puede exigir identificación. */
    private class Falso(val exigir: Boolean = false, val rechazar: Boolean = false) {
        val guardados = CopyOnWriteArrayList<JSONObject>()
        val srv = MockWebServer()
        init {
            srv.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) = MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                    var quien: String? = null; val subs = mutableListOf<JSONObject>()
                    override fun onOpen(webSocket: WebSocket, response: okhttp3.Response) { if (exigir) webSocket.send("""["AUTH","desafio-1"]""") }
                    fun valido(e: JSONObject): Boolean {
                        val c = JSONArray().put(0).put(e["pubkey"]).put(e["created_at"]).put(e["kind"]).put(e["tags"]).put(e["content"]).toString().replace("\\/", "/")
                        val h = Bip340.sha256(c.toByteArray())
                        return h.hex() == e.getString("id") && Bip340.verificar(e.getString("pubkey").deHex(), h, e.getString("sig").deHex())
                    }
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        val m = JSONArray(text)
                        when (m.getString(0)) {
                            "AUTH" -> { val e = m.getJSONObject(1); val ok = valido(e) && e.getInt("kind") == 22242; if (ok) quien = e.getString("pubkey"); webSocket.send(JSONArray().put("OK").put(e["id"]).put(ok).put("").toString()) }
                            "EVENT" -> {
                                val e = m.getJSONObject(1); val ok = valido(e) && !rechazar
                                if (ok) guardados += e
                                webSocket.send(JSONArray().put("OK").put(e["id"]).put(ok).put(if (ok) "" else "blocked: no").toString())
                            }
                            "REQ" -> {
                                val p = m.getJSONObject(2).getJSONArray("#p").getString(0)
                                if (exigir && quien != p) { webSocket.send("""["CLOSED","b","auth-required: identificate"]"""); return }
                                guardados.filter { it.getJSONArray("tags").getJSONArray(0).getString(1) == p }.forEach { webSocket.send(JSONArray().put("EVENT").put("b").put(it).toString()) }
                                webSocket.send("""["EOSE","b"]""")
                            }
                        }
                    }
                })
            }
            srv.start()
        }
        val url get() = "ws://localhost:${srv.port}/"
    }

    @Test fun `buzon entrega aunque el otro no este, con servidores que fallan o exigen clave`() {
        val a = Falso(); val b = Falso(exigir = true); val c = Falso(rechazar = true); val urls = listOf(a.url, b.url, c.url, "ws://localhost:1/")
        Buzon(v, Rol.ENVIA, urls).use { z ->
            assertEquals(3, z.conectar())
            for (i in 1..3) assertEquals(listOf(true, true, false, false), z.publicar(JSONObject().put("i", i)).sortedBy { urls.indexOf(it.servidor) }.map { it.ok })
        }
        // El servidor no ve nada legible y todos los paquetes miden lo mismo.
        assertEquals(1, a.guardados.map { it.getString("content").length }.toSet().size)
        assertEquals(3, a.guardados.map { it.getString("pubkey") }.toSet().size)
        val r = CopyOnWriteArrayList<Mensaje>()
        Buzon(Vinculo(codigo), Rol.RECIBE, urls, { r += it }).use { z ->
            z.conectar(); val l = z.leer(0); assertEquals("ok", l[a.url]); assertEquals("ok", l[b.url]); assertNotEquals("ok", l["ws://localhost:1/"])
        }
        assertEquals(setOf(1, 2, 3), r.map { it.cuerpo.getInt("i") }.toSet()); assertEquals(6, r.size)
        val n = CopyOnWriteArrayList<Mensaje>()
        Buzon(v, Rol.ENVIA, urls, { n += it }).use { z -> z.conectar(); z.leer(0) }
        assertTrue(n.isEmpty())
    }

    @Test fun `la firma auditada y la propia dan lo mismo`() {
        assertTrue(Bip340.auditada)
        repeat(5) {
            val d = java.math.BigInteger(250, Vinculo.azar) + java.math.BigInteger.ONE; val m = Bip340.sha256(byteArrayOf(it.toByte())); val x = ByteArray(32) { 7 }
            assertEquals(Bip340.publicaPropia(d).hex(), Bip340.publica(d).hex()); assertEquals(Bip340.firmarPropia(d, m, x).hex(), Bip340.firmar(d, m, x).hex())
        }
    }

    /** Dos teléfonos en la misma máquina, con una red que pierde un paquete de cada tres. */
    private fun intercambio(tamA: Int, tamB: Int, perder: Boolean, conDireccion: Boolean = true): Pair<List<ByteArray?>, List<Conexion>> {
        val lo = java.net.InetAddress.getLoopbackAddress(); val azar = java.util.Random(3)
        class Red : DatagramSocket(0, lo) { override fun send(p: DatagramPacket) { if (!perder || synchronized(azar) { azar.nextInt(3) } != 0) super.send(p) } }
        val sa = Red(); val sb = Red(); val a = ByteArray(tamA) { (it * 7).toByte() }; val b = ByteArray(tamB) { (it * 3).toByte() }
        val llegadas = arrayOfNulls<ByteArray>(2); val r = arrayOfNulls<Conexion>(2); val fin = System.currentTimeMillis() + if (conDireccion) 12_000 else 700
        val t = listOf(
            kotlin.concurrent.thread { r[0] = Directo.intercambiar(v, Rol.ENVIA, 5, sa, listOf(InetSocketAddress(lo, sb.localPort)), fin, a) { llegadas[0] = it } },
            kotlin.concurrent.thread { r[1] = Directo.intercambiar(if (conDireccion) Vinculo(codigo) else Vinculo(Vinculo.nuevoCodigo()), Rol.RECIBE, 5, sb, listOf(InetSocketAddress(lo, sa.localPort)), fin, b) { llegadas[1] = it } })
        t.forEach { it.join() }; sa.close(); sb.close()
        if (conDireccion) { assertTrue(b.contentEquals(llegadas[0])); assertTrue(a.contentEquals(llegadas[1])) }
        return llegadas.toList() to r.map { it!! }
    }

    @Test fun `directo pasa mensajes grandes aunque se pierdan paquetes`() {
        val (_, r) = intercambio(30_500, 900, perder = true); assertTrue(r.all { it.ok }, r.map { it.detalle }.toString())
        val (_, q) = intercambio(64_000, 1, perder = false); assertTrue(q.all { it.ok })
        val (l, x) = intercambio(500, 500, perder = false, conDireccion = false); assertTrue(l.all { it == null } && x.none { it.ok }, "con otras claves no pasa nada")
    }

    @Test fun `resumen`() {
        val r = Registro(File.createTempFile("reg", ".jsonl")).also { it.borrar() }
        val h = 3_600_000L
        for (j in 1..3) r.anotar(Intento(j * 24 * h, Camino.BLUETOOTH, true, 3200, true, true, j))
        r.anotar(Intento(5, Camino.BLUETOOTH, false, 20_000, true, true, 3, "se cortó la conexión"))
        r.anotar(Intento(6, Camino.WIFI, true, 900, true, false, 1))
        for (i in 1..10) r.anotar(Intento(7, Camino.DIRECTO_GUARDADA, i <= 4, 800, red = "datos con WiFi", detalle = if (i <= 4) "IPv6" else "no llegó ninguna respuesta"))
        for (i in 1..19) r.anotar(Intento(8, Camino.BUZON, true, 5, lote = 9, indice = i, total = 20, detalle = "nos.lol, relay.damus.io"))
        assertEquals(3 + 1 + 1 + 10 + 19, r.leer().size)
        val x = Resumen.hacer(r.leer(), Rol.RECIBE, 3).associateBy { it.titulo }
        assertEquals(true, x.getValue("Bluetooth").bien); assertContains(x.getValue("Bluetooth").texto, "Llegó solo en 3 de 3 jornadas, 3 con la pantalla apagada. 3 de 4 intentos conectaron, en 3 s")
        assertEquals(false, x.getValue("WiFi de la casa").bien)
        assertEquals(false, x.getValue("Internet directo, dirección guardada (datos con WiFi)").bien)
        assertEquals(null, x.getValue("Internet directo, dirección recién pasada").bien)
        assertEquals(false, x.getValue("Buzón cifrado").bien); assertContains(x.getValue("Buzón cifrado").texto, "19 de 20")
        r.borrar()
        fun bat(t: Long, m: String, n: Int) = r.anotar(Intento(t, Camino.BATERIA, true, detalle = m, indice = n))
        bat(0, "con empieza", 80); bat(4 * h, "con termina", 74); bat(5 * h, "sin empieza", 70); bat(9 * h, "sin termina", 66)
        assertEquals("Con el aviso fijo: 1,5% por hora en 4 h. Sin el aviso: 1,0% por hora en 4 h.", Resumen.hacer(r.leer(), Rol.ENVIA, 1).last().texto)
        assertNull(Intento.de("{roto")); assertContains(Resumen.texto(r.leer(), Rol.ENVIA, 1, "X"), "con empieza, 80%")
    }
}
