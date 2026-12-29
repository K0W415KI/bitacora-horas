package bitacora.nucleo

import fr.acinq.secp256k1.Secp256k1
import java.math.BigInteger
import java.security.MessageDigest

/**
 * Firma Schnorr sobre secp256k1 (BIP-340), la que piden los servidores del buzón.
 * Android ya no trae esta curva. En la app la hace libsecp256k1, la biblioteca auditada de Bitcoin,
 * por medio de secp256k1-kmp. Si no está incluida (la app de prueba no la lleva), queda esta versión:
 * corta, comprobada contra los vectores oficiales, y no de tiempo constante.
 */
object Bip340 {
    private val P = BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEFFFFFC2F", 16)
    val N = BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEBAAEDCE6AF48A03BBFD25E8CD0364141", 16)
    /** La biblioteca nativa, si el teléfono la pudo cargar. */
    private val nativa: Secp256k1? by lazy { try { Secp256k1.get().also { it.pubkeyCreate(b32(BigInteger.ONE)) } } catch (e: Throwable) { null } }
    val auditada: Boolean get() = nativa != null

    private val DOS = BigInteger.valueOf(2)
    private val TRES = BigInteger.valueOf(3)

    /** Punto en coordenadas jacobianas; z = 0 es el infinito. */
    private class Punto(val x: BigInteger, val y: BigInteger, val z: BigInteger) {
        fun afin(): Pair<BigInteger, BigInteger> {
            val i = z.modInverse(P); val i2 = i * i % P
            return x * i2 % P to y * i2 % P * i % P
        }
    }
    private val INF = Punto(BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)
    private val G = Punto(
        BigInteger("79BE667EF9DCBBAC55A06295CE870B07029BFCDB2DCE28D959F2815B16F81798", 16),
        BigInteger("483ADA7726A3C4655DA4FBFC0E1108A8FD17B448A68554199C47D08FFB10D4B8", 16), BigInteger.ONE)

    private fun doble(a: Punto): Punto {
        if (a.z.signum() == 0) return INF
        val yy = a.y * a.y % P
        val s = BigInteger.valueOf(4) * a.x * yy % P
        val m = TRES * a.x * a.x % P
        val x = (m * m - DOS * s).mod(P)
        return Punto(x, (m * (s - x) - BigInteger.valueOf(8) * yy * yy).mod(P), DOS * a.y * a.z % P)
    }

    private fun sumar(a: Punto, b: Punto): Punto {
        if (a.z.signum() == 0) return b
        if (b.z.signum() == 0) return a
        val za = a.z * a.z % P; val zb = b.z * b.z % P
        val u1 = a.x * zb % P; val u2 = b.x * za % P
        val s1 = a.y * zb % P * b.z % P; val s2 = b.y * za % P * a.z % P
        if (u1 == u2) return if (s1 == s2) doble(a) else INF
        val h = (u2 - u1).mod(P); val r = (s2 - s1).mod(P)
        val h2 = h * h % P; val h3 = h2 * h % P; val v = u1 * h2 % P
        val x = (r * r - h3 - DOS * v).mod(P)
        return Punto(x, (r * (v - x) - s1 * h3).mod(P), h * a.z % P * b.z % P)
    }

    private fun por(k: BigInteger, p: Punto): Punto {
        var r = INF
        for (i in k.bitLength() - 1 downTo 0) { r = doble(r); if (k.testBit(i)) r = sumar(r, p) }
        return r
    }

    private fun b32(n: BigInteger): ByteArray {
        val b = n.toByteArray(); val o = ByteArray(32)
        val l = minOf(32, b.size)
        System.arraycopy(b, b.size - l, o, 32 - l, l)
        return o
    }

    fun sha256(vararg b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").run { b.forEach { update(it) }; digest() }
    private fun etiqueta(t: String, vararg b: ByteArray): ByteArray = sha256(t.toByteArray()).let { sha256(it, it, *b) }

    fun publica(d: BigInteger): ByteArray = nativa?.pubkeyCreate(b32(d))?.copyOfRange(1, 33) ?: publicaPropia(d)
    internal fun publicaPropia(d: BigInteger): ByteArray = b32(por(d, G).afin().first)

    fun firmar(d0: BigInteger, mensaje: ByteArray, extra: ByteArray = ByteArray(32).also { Vinculo.azar.nextBytes(it) }): ByteArray {
        require(d0.signum() > 0 && d0 < N)
        if (mensaje.size == 32) nativa?.let { return it.signSchnorr(mensaje, b32(d0), extra) }
        return firmarPropia(d0, mensaje, extra)
    }

    internal fun firmarPropia(d0: BigInteger, mensaje: ByteArray, extra: ByteArray): ByteArray {
        val (px, py) = por(d0, G).afin()
        val d = if (py.testBit(0)) N - d0 else d0
        val h = etiqueta("BIP0340/aux", extra); val db = b32(d)
        val t = ByteArray(32) { (db[it].toInt() xor h[it].toInt()).toByte() }
        val k0 = BigInteger(1, etiqueta("BIP0340/nonce", t, b32(px), mensaje)).mod(N)
        check(k0.signum() > 0)
        val (rx, ry) = por(k0, G).afin()
        val k = if (ry.testBit(0)) N - k0 else k0
        val e = BigInteger(1, etiqueta("BIP0340/challenge", b32(rx), b32(px), mensaje)).mod(N)
        return b32(rx) + b32((k + e * d).mod(N))
    }

    fun verificar(publica: ByteArray, mensaje: ByteArray, firma: ByteArray): Boolean {
        if (publica.size != 32 || firma.size != 64) return false
        val x = BigInteger(1, publica); if (x >= P) return false
        val c = (x.modPow(TRES, P) + BigInteger.valueOf(7)).mod(P)
        val y0 = c.modPow((P + BigInteger.ONE).shiftRight(2), P)
        if (y0 * y0 % P != c) return false
        val y = if (y0.testBit(0)) P - y0 else y0
        val r = BigInteger(1, firma.copyOfRange(0, 32)); val s = BigInteger(1, firma.copyOfRange(32, 64))
        if (r >= P || s >= N) return false
        val e = BigInteger(1, etiqueta("BIP0340/challenge", b32(r), publica, mensaje)).mod(N)
        val q = sumar(por(s, G), por((N - e).mod(N), Punto(x, y, BigInteger.ONE)))
        if (q.z.signum() == 0) return false
        val (qx, qy) = q.afin()
        return !qy.testBit(0) && qx == r
    }
}
