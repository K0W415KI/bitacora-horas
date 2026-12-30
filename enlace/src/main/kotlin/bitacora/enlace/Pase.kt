package bitacora.enlace

import bitacora.nucleo.Bip340
import bitacora.nucleo.Llaves
import bitacora.nucleo.Rol
import bitacora.nucleo.Vinculo
import bitacora.nucleo.hex
import java.math.BigInteger
import java.security.GeneralSecurityException
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * El código para compartir con la familia: se escanea una sola vez. Lleva la invitación de quien comparte, el nombre
 * del familiar y una clave de un solo uso. Con esa clave, el teléfono que lo leyó contesta con sus claves por el buzón.
 * Quien no vio el código no puede leer la respuesta ni contestar.
 */
class Pase(val invitacion: Invitacion, val clave: ByteArray, val para: String) {
    fun texto(): String = PREFIJO + b64(clave) + "." + invitacion.texto().removePrefix(Invitacion.PREFIJO) + "." + b64(para.take(24).toByteArray())

    companion object {
        const val PREFIJO = "BH3."
        private fun b64(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
        fun clave(): ByteArray = ByteArray(16).also { Vinculo.azar.nextBytes(it) }

        /** Puede venir solo o al final de una dirección, después de «#»: esa parte el navegador no se la manda a nadie. */
        fun de(t: String): Pase? {
            if (t.length > 900) return null
            val x = t.substringAfter('#', t); if (!x.startsWith(PREFIJO)) return null
            val p = x.removePrefix(PREFIJO).split('.'); if (p.size != 3) return null
            return try {
                val clave = Base64.getUrlDecoder().decode(p[0]); val i = Invitacion.de(Invitacion.PREFIJO + p[1])
                val para = String(Base64.getUrlDecoder().decode(p[2])).filter { !it.isISOControl() }.trim().take(24)
                if (clave.size != 16 || i == null || !i.familia || i.rol != Rol.ENVIA || para.isEmpty()) null else Pase(i, clave, para)
            } catch (e: IllegalArgumentException) { null }
        }
    }
}

/** El buzón de un pase: los dos teléfonos sacan la misma clave descartable del código. No tiene relación con la del vínculo. */
class CanalDelPase(private val clave: ByteArray) : Llaves {
    private fun derivar(uso: String): ByteArray = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(clave, "HmacSHA256")); doFinal("bitacora-pase-v1|$uso".toByteArray()) }
    private val aes = SecretKeySpec(derivar("cerrar"), "AES")
    private val una = BigInteger(1, derivar("buzon")).mod(Bip340.N - BigInteger.ONE) + BigInteger.ONE
    private val destino = Bip340.publica(una).hex()
    override fun privada(r: Rol): BigInteger = una
    override fun publica(r: Rol): String = destino
    override val servicioBt: UUID get() = throw UnsupportedOperationException("Un pase solo usa el buzón")
    override val nombreLan: String get() = throw UnsupportedOperationException("Un pase solo usa el buzón")

    override fun cifrar(uso: String, claro: ByteArray): ByteArray {
        val iv = ByteArray(12).also { Vinculo.azar.nextBytes(it) }
        return iv + Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.ENCRYPT_MODE, aes, GCMParameterSpec(128, iv)); updateAAD(uso.toByteArray()); doFinal(claro) }
    }
    override fun abrir(uso: String, datos: ByteArray): ByteArray? = if (datos.size < 28) null else try {
        Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.DECRYPT_MODE, aes, GCMParameterSpec(128, datos, 0, 12)); updateAAD(uso.toByteArray()); doFinal(datos, 12, datos.size - 12) }
    } catch (e: GeneralSecurityException) { null }
}
