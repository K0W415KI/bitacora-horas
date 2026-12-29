package bitacora.nucleo

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * Intercambio por la red de la casa: quien recibe se conecta, lee un paquete cerrado y deja el acuse.
 * [paquete] arma el mensaje en el momento; [acuse] recibe la respuesta ya abierta.
 */
class ServidorLan(private val v: Vinculo, puerto: Int, private val paquete: () -> ByteArray, private val acuse: (ByteArray) -> Unit) : AutoCloseable {
    private val s = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(puerto)) }
    val puerto: Int get() = s.localPort

    init {
        thread(isDaemon = true, name = "lan") {
            while (!s.isClosed) try {
                val c = s.accept(); thread(isDaemon = true) { atender(c) }
            } catch (e: IOException) { if (!s.isClosed) Thread.sleep(500) }
        }
    }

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
    fun pedir(v: Vinculo, destino: InetSocketAddress, acuse: ByteArray, espera: Int = 5000, preparar: (Socket) -> Unit = {}): ByteArray? = try {
        Socket().use {
            preparar(it); it.connect(destino, espera); it.soTimeout = espera
            val e = DataInputStream(it.getInputStream()); val o = DataOutputStream(it.getOutputStream())
            escribirBloque(o, v.cifrar("pedido", "hola".toByteArray()))
            v.abrir("paquete", leerBloque(e))?.also { escribirBloque(o, v.cifrar("acuse", acuse)) }
        }
    } catch (e: IOException) { null }
}

private fun escribirBloque(o: DataOutputStream, b: ByteArray) { o.writeInt(b.size); o.write(b); o.flush() }
private fun leerBloque(e: DataInputStream): ByteArray {
    val n = e.readInt(); if (n !in 1..65536) throw IOException("tamaño inválido")
    return ByteArray(n).also { e.readFully(it) }
}
