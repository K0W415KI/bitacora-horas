package bitacora.nucleo

import org.json.JSONObject
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer

/** Resultado de un intento de conexión directa. [familia] es IPv4 o IPv6. */
class Conexion(val ok: Boolean, val ms: Long, val familia: String, val detalle: String)

object Directo {
    const val RONDA_MS = 20_000L

    /** Puerto de cada ronda: cambia siempre, para que un permiso abierto antes en el router no ayude a la siguiente. */
    fun puerto(ronda: Long): Int = 20_000 + ((ronda * 7919) % 40_000).toInt()

    /** Dirección a la que se puede intentar llegar desde afuera de la red. */
    fun publica(a: InetAddress): Boolean {
        if (a.isAnyLocalAddress || a.isLoopbackAddress || a.isLinkLocalAddress || a.isSiteLocalAddress || a.isMulticastAddress) return false
        val b = a.address
        return if (a is Inet6Address) (b[0].toInt() and 0xe0) == 0x20 // 2000::/3
        else !(b[0].toInt() == 100 && (b[1].toInt() and 0xc0) == 64) // 100.64/10: IP compartida de la operadora
    }

    /**
     * Los dos teléfonos mandan sondas a la vez hacia las direcciones del otro. Cuenta como conexión
     * solo si las sondas llegaron en los dos sentidos.
     */
    fun sondear(v: Llaves, yo: Rol, ronda: Long, s: DatagramSocket, destinos: Collection<InetSocketAddress>, hastaMs: Long, reloj: () -> Long = System::currentTimeMillis): Conexion {
        val inicio = reloj()
        val a = LinkedHashSet(destinos)
        if (a.isEmpty()) return Conexion(false, 0, "", "no había una dirección del otro teléfono")
        var vio = false; var familia = ""; var enviados = 0
        fun mandar() {
            val m = v.cifrar("sonda", JSONObject().put("r", ronda).put("q", yo.name).put("v", vio).toString().toByteArray())
            a.forEach { d -> try { s.send(DatagramPacket(m, m.size, d)); enviados++ } catch (e: IOException) { /* sin ruta para esa familia */ } }
        }
        val b = ByteArray(1500); s.soTimeout = 100
        var proximo = 0L
        while (reloj() < hastaMs) {
            if (reloj() >= proximo) { mandar(); proximo = reloj() + 250 }
            val p = DatagramPacket(b, b.size)
            try { s.receive(p) } catch (e: SocketTimeoutException) { continue } catch (e: IOException) { continue }
            val j = v.abrir("sonda", b.copyOf(p.length))?.let { JSONObject(String(it)) } ?: continue
            if (j.optLong("r") != ronda || j.optString("q") != yo.otro.name) continue
            a.add(p.socketAddress as InetSocketAddress)
            if (!vio) { vio = true; familia = if (p.address is Inet4Address) "IPv4" else "IPv6"; mandar() }
            if (j.optBoolean("v")) {
                val ms = reloj() - inicio
                repeat(4) { mandar(); Thread.sleep(60) } // que el otro también se entere
                return Conexion(true, ms, familia, "")
            }
        }
        return Conexion(false, reloj() - inicio, familia, when {
            enviados == 0 -> "el teléfono no tiene salida hacia esa dirección"
            vio -> "llegó en un solo sentido"
            else -> "no llegó ninguna respuesta"
        })
    }

    private const val TROZO = 1000

    /**
     * Encuentra al otro teléfono igual que [sondear] y, con la misma conexión, los dos se pasan un
     * mensaje ya cerrado. Va en trozos numerados que se repiten hasta que el otro confirma haberlos
     * recibido. [mio] puede medir hasta 64 trozos. [alRecibir] recibe el mensaje completo del otro.
     * El resultado es bueno solo si los dos mensajes llegaron enteros.
     */
    fun intercambiar(v: Llaves, yo: Rol, ronda: Long, s: DatagramSocket, destinos: Collection<InetSocketAddress>, hastaMs: Long, mio: ByteArray,
                     reloj: () -> Long = System::currentTimeMillis, alRecibir: (ByteArray) -> Unit): Conexion {
        val inicio = reloj(); val a = LinkedHashSet(destinos)
        if (a.isEmpty()) return Conexion(false, 0, "", "no había una dirección del otro teléfono")
        val trozos = mio.toList().chunked(TROZO).map { it.toByteArray() }
        require(trozos.size in 1..64) { "El mensaje es demasiado grande para este camino" }
        var vio = false; var familia = ""; var enviados = 0; var suTotal = 0; var recibidos = 0L; var confirmados = 0L; var completo = false; var camino: InetSocketAddress? = null
        val suyos = HashMap<Int, ByteArray>()
        fun todos(n: Int) = if (n == 64) -1L else (1L shl n) - 1
        // Encabezado: ronda, quién, cuántos trozos mando, cuáles recibí (un bit por trozo), si me falta algo, y qué trozo viene.
        fun mandar(i: Int) {
            val t = if (i < 0) ByteArray(0) else trozos[i]
            val m = v.cifrar("sonda", ByteBuffer.allocate(20 + t.size).putLong(ronda).put(yo.ordinal.toByte()).put(trozos.size.toByte()).putLong(recibidos).put(if (vio) 1 else 0).put(i.toByte()).put(t).array())
            (camino?.let { listOf(it) } ?: a).forEach { d -> try { s.send(DatagramPacket(m, m.size, d)); enviados++ } catch (e: IOException) { /* sin ruta para esa familia */ } }
        }
        fun tanda() { if (!vio) mandar(-1) else trozos.indices.filter { confirmados and (1L shl it) == 0L }.take(12).ifEmpty { listOf(-1) }.forEach(::mandar) }
        val b = ByteArray(1500); s.soTimeout = 80; var proximo = 0L; var despedida = 0
        while (reloj() < hastaMs) {
            if (reloj() >= proximo) { tanda(); proximo = reloj() + 200; if (completo && confirmados == todos(trozos.size) && ++despedida > 5) break }
            val p = DatagramPacket(b, b.size)
            try { s.receive(p) } catch (e: SocketTimeoutException) { continue } catch (e: IOException) { continue }
            val r = v.abrir("sonda", b.copyOf(p.length))?.takeIf { it.size >= 20 }?.let { ByteBuffer.wrap(it) } ?: continue
            if (r.long != ronda || r.get().toInt() != yo.otro.ordinal) continue
            val total = r.get().toInt(); val tiene = r.long; val elVio = r.get().toInt() == 1; val i = r.get().toInt()
            if (!vio) { vio = true; familia = if (p.address is Inet4Address) "IPv4" else "IPv6"; proximo = 0 }
            if (elVio && camino == null) camino = p.socketAddress as InetSocketAddress
            if (camino == null) a.add(p.socketAddress as InetSocketAddress)
            confirmados = confirmados or tiene
            if (total in 1..64) suTotal = total
            if (i in 0 until suTotal && suyos[i] == null) {
                suyos[i] = ByteArray(r.remaining()).also { r.get(it) }; recibidos = recibidos or (1L shl i)
                if (suyos.size == suTotal) { completo = true; alRecibir((0 until suTotal).map { suyos.getValue(it) }.fold(ByteArray(0)) { x, y -> x + y }); proximo = 0 }
            }
        }
        val ok = completo && confirmados == todos(trozos.size)
        return Conexion(ok, reloj() - inicio, familia, when {
            ok -> ""; enviados == 0 -> "el teléfono no tiene salida hacia esa dirección"
            completo -> "llegó lo del otro, pero no confirmó lo propio"; vio -> "se cortó antes de terminar"; else -> "no llegó ninguna respuesta"
        })
    }

    /**
     * Le pregunta a un servidor público (STUN, RFC 5389) con qué dirección IPv4 se ve este teléfono
     * desde afuera. Es la única forma de conocerla cuando la IP es de la operadora o del router.
     */
    fun externa(s: DatagramSocket, servidor: InetSocketAddress, espera: Int = 1500): InetSocketAddress? {
        val id = ByteArray(12).also { Vinculo.azar.nextBytes(it) }
        val q = ByteBuffer.allocate(20).putShort(1).putShort(0).putInt(MAGIA).put(id).array()
        val b = ByteArray(600)
        repeat(2) {
            try {
                s.send(DatagramPacket(q, q.size, servidor)); s.soTimeout = espera / 2
                val fin = System.currentTimeMillis() + espera / 2
                while (System.currentTimeMillis() < fin) {
                    val p = DatagramPacket(b, b.size); s.receive(p)
                    leerStun(b.copyOf(p.length), id)?.let { r -> return r }
                }
            } catch (e: IOException) { }
        }
        return null
    }

    internal const val MAGIA = 0x2112A442
    internal fun leerStun(b: ByteArray, id: ByteArray): InetSocketAddress? {
        if (b.size < 20) return null
        val r = ByteBuffer.wrap(b)
        if (r.short.toInt() != 0x0101) return null
        val largo = r.short.toInt() and 0xffff
        if (r.int != MAGIA || !ByteArray(12).also { r.get(it) }.contentEquals(id) || largo > b.size - 20) return null
        while (r.remaining() >= 4) {
            val tipo = r.short.toInt() and 0xffff; val n = r.short.toInt() and 0xffff
            if (n > r.remaining()) return null
            val sig = r.position() + ((n + 3) and 3.inv())
            if ((tipo == 0x0020 || tipo == 0x0001) && n >= 8) {
                r.get(); val fam = r.get().toInt(); var puerto = r.short.toInt() and 0xffff
                val dir = ByteArray(if (fam == 1) 4 else 16); if (dir.size > n - 4) return null
                r.get(dir)
                if (tipo == 0x0020) {
                    puerto = puerto xor (MAGIA ushr 16)
                    val x = ByteBuffer.allocate(16).putInt(MAGIA).put(id).array()
                    for (i in dir.indices) dir[i] = (dir[i].toInt() xor x[i].toInt()).toByte()
                }
                return InetSocketAddress(InetAddress.getByAddress(dir), puerto)
            }
            if (sig > r.limit()) return null
            r.position(sig)
        }
        return null
    }

    val STUN = listOf("stun.cloudflare.com" to 3478, "stun.l.google.com" to 19302)
}
