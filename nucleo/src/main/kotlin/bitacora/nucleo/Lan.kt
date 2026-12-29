package bitacora.nucleo

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** El puerto en la WiFi de la casa: siempre el mismo para cada vínculo, así se lo puede volver a llamar sin buscarlo. */
val Llaves.puertoLan: Int get() = 20_000 + (nombreLan.substringAfterLast('-').toLong(16) % 10_000).toInt()

/**
 * Intercambio por la red de la casa: quien recibe se conecta, lee un paquete cerrado y deja el acuse.
 * [paquete] arma el mensaje en el momento; [acuse] recibe la respuesta ya abierta.
 */
class ServidorLan(private val v: Llaves, puerto: Int, private val paquete: () -> ByteArray, private val acuse: (ByteArray) -> Unit) : AutoCloseable {
    private val s = abrir(puerto)
    val puerto: Int get() = s.localPort

    init {
        thread(isDaemon = true, name = "lan") {
            while (!s.isClosed) try {
                val c = s.accept(); thread(isDaemon = true) { atender(c) }
            } catch (e: IOException) { if (!s.isClosed) Thread.sleep(500) }
        }
    }

    /** Si otra app ya usa ese puerto sirve cualquiera: el anuncio en la red dice cuál es. */
    private fun abrir(p: Int): ServerSocket = ServerSocket().let { s -> try { s.reuseAddress = true; s.bind(InetSocketAddress(p)); s } catch (e: IOException) { s.close(); if (p == 0) throw e; abrir(0) } }

    private fun atender(c: Socket) = try {
        c.use {
            it.soTimeout = 8000
            val e = DataInputStream(it.getInputStream()); val o = DataOutputStream(it.getOutputStream())
            // El pedido llega cerrado: un equipo ajeno de la red no obtiene respuesta.
            if (v.abrir("pedido", leerBloque(e)) != null) {
                escribirBloque(o, v.cifrar("paquete", paquete()))
                v.abrir("acuse", leerBloque(e))?.let(acuse)
            }
        }
    } catch (e: IOException) { }

    override fun close() = s.close()
}

object ClienteLan {
    /** Devuelve el paquete abierto, o null si del otro lado no está el teléfono vinculado. */
    fun pedir(v: Llaves, destino: InetSocketAddress, acuse: ByteArray, espera: Int = 5000, preparar: (Socket) -> Unit = {}): ByteArray? =
        pedir(v, destino, espera, preparar) { acuse }

    /** Igual, pero el acuse se arma después de leer el paquete: así ya cuenta lo que acaba de llegar. */
    fun pedir(v: Llaves, destino: InetSocketAddress, espera: Int, preparar: (Socket) -> Unit, acuse: (ByteArray) -> ByteArray): ByteArray? = try {
        Socket().use {
            preparar(it); it.connect(destino, espera); it.soTimeout = espera
            val e = DataInputStream(it.getInputStream()); val o = DataOutputStream(it.getOutputStream())
            escribirBloque(o, v.cifrar("pedido", "hola".toByteArray()))
            v.abrir("paquete", leerBloque(e))?.also { p -> escribirBloque(o, v.cifrar("acuse", acuse(p))) }
        }
    } catch (e: IOException) { null }
}

private fun escribirBloque(o: DataOutputStream, b: ByteArray) { o.writeInt(b.size); o.write(b); o.flush() }
private fun leerBloque(e: DataInputStream): ByteArray {
    val n = e.readInt(); if (n !in 1..1_048_576) throw IOException("tamaño inválido")
    return ByteArray(n).also { e.readFully(it) }
}
