package bitacora.nucleo

import java.nio.ByteBuffer

/**
 * Un mensaje partido para Bluetooth, donde cada valor puede medir como mucho 512 bytes.
 * Cada trozo lleva su número y el total: [número: 2][total: 2][datos].
 */
object Trozos {
    const val DATOS = 480
    fun partir(b: ByteArray): List<ByteArray> {
        val n = maxOf(1, (b.size + DATOS - 1) / DATOS); require(n <= 4000)
        return (0 until n).map { i -> val d = b.copyOfRange(i * DATOS, minOf(b.size, (i + 1) * DATOS)); ByteBuffer.allocate(4 + d.size).putShort(i.toShort()).putShort(n.toShort()).put(d).array() }
    }

    /** Junta los trozos en orden. [sumar] devuelve el mensaje entero con el último. */
    class Junta {
        private val partes = ArrayList<ByteArray>()
        var total = 0; private set
        val siguiente: Int get() = partes.size
        fun sumar(t: ByteArray): ByteArray? {
            if (t.size < 4) return null
            val b = ByteBuffer.wrap(t); val i = b.short.toInt(); val n = b.short.toInt()
            if (i == 0) { partes.clear(); total = n }
            if (n !in 1..4000 || n != total || i != partes.size) return null
            partes += t.copyOfRange(4, t.size)
            return if (partes.size == total) partes.fold(ByteArray(0)) { a, x -> a + x } else null
        }
    }
}
