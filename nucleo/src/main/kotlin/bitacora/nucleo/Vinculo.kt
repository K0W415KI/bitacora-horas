package bitacora.nucleo

import java.math.BigInteger
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Papel de cada teléfono en la prueba. */
enum class Rol { ENVIA, RECIBE; val otro: Rol get() = if (this == ENVIA) RECIBE else ENVIA }

/**
 * Las claves de un vínculo, vistas por los caminos (WiFi, Bluetooth, internet y buzón). Cada camino
 * lleva bytes ya cerrados y no sabe con qué: la prueba usa [Vinculo] y la app, claves propias de cada teléfono.
 */
interface Llaves {
    val servicioBt: UUID
    val nombreLan: String
    /** Clave privada propia para identificarse en el buzón. */
    fun privada(r: Rol): BigInteger
    fun publica(r: Rol): String
    fun cifrar(uso: String, claro: ByteArray): ByteArray
    /** Devuelve null si no es un mensaje de este vínculo, está dañado o es de otro uso. */
    fun abrir(uso: String, datos: ByteArray): ByteArray?
}

/**
 * Todo lo que los dos teléfonos comparten, derivado de un código de 16 dígitos.
 *
 * Es un vínculo SOLO PARA LA PRUEBA: un código corto se puede adivinar con tiempo y
 * por eso acá viajan únicamente datos inventados. La app definitiva usa claves propias
 * de cada teléfono, intercambiadas en persona con códigos QR.
 */
class Vinculo(codigo: String) : Llaves {
    private val maestra: ByteArray

    init {
        val c = limpiar(codigo)
        require(valido(c)) { "Código inválido" }
        maestra = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(c.toCharArray(), "bitacora-prueba-v1".toByteArray(), 60_000, 256)).encoded
    }

    private fun derivar(uso: String): ByteArray =
        Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(maestra, "HmacSHA256")); doFinal(uso.toByteArray()) }

    private val clave = SecretKeySpec(derivar("cifrado"), "AES")

    /** Servicio Bluetooth propio de este par: el otro teléfono solo se despierta con este. */
    override val servicioBt: UUID = derivar("bluetooth").let { b ->
        b[6] = ((b[6].toInt() and 0x0f) or 0x40).toByte(); b[8] = ((b[8].toInt() and 0x3f) or 0x80).toByte()
        ByteBuffer.wrap(b).let { UUID(it.long, it.long) }
    }

    /** Nombre del servicio en la red local. */
    override val nombreLan: String = "bitacora-" + derivar("lan").hex().take(10)

    private val privadas = Rol.entries.associateWith { r ->
        BigInteger(1, derivar("buzon-$r")).mod(Bip340.N - BigInteger.ONE) + BigInteger.ONE
    }
    override fun privada(r: Rol): BigInteger = privadas.getValue(r)
    private val publicas = Rol.entries.associateWith { Bip340.publica(privada(it)).hex() }
    override fun publica(r: Rol): String = publicas.getValue(r)

    override fun cifrar(uso: String, claro: ByteArray): ByteArray {
        val iv = ByteArray(12).also { azar.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, clave, GCMParameterSpec(128, iv)); c.updateAAD(uso.toByteArray())
        return iv + c.doFinal(claro)
    }

    override fun abrir(uso: String, datos: ByteArray): ByteArray? {
        if (datos.size < 28) return null
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, clave, GCMParameterSpec(128, datos, 0, 12)); c.updateAAD(uso.toByteArray())
            c.doFinal(datos, 12, datos.size - 12)
        } catch (e: GeneralSecurityException) { null }
    }

    companion object {
        val azar = SecureRandom()
        fun limpiar(s: String) = s.filter { it in '0'..'9' }
        private fun control(d: String) = 97 - BigInteger(d + "00").mod(BigInteger.valueOf(97)).toInt()
        fun valido(s: String): Boolean = limpiar(s).let { it.length == 16 && it.takeLast(2) == "%02d".format(control(it.take(14))) }
        fun nuevoCodigo(): String {
            val d = buildString { repeat(14) { append(azar.nextInt(10)) } }
            return d + "%02d".format(control(d))
        }
        fun legible(c: String) = limpiar(c).chunked(4).joinToString(" ")
    }
}

fun ByteArray.hex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }
fun String.deHex(): ByteArray = ByteArray(length / 2) { substring(it * 2, it * 2 + 2).toInt(16).toByte() }
