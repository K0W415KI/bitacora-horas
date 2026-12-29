package bitacora.app

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import bitacora.enlace.Firmante
import bitacora.enlace.P256
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Dónde viven las claves de este teléfono. */
interface Boveda {
    /** La clave de firma de un vínculo. La crea si no existe. */
    fun firmante(id: String): Firmante
    fun cerrar(b: ByteArray): ByteArray
    fun abrir(b: ByteArray): ByteArray
    fun olvidar(id: String)

    companion object { /** Las pruebas en computadora la reemplazan: ahí no hay Android Keystore. */ @Volatile var actual: Boveda = DelTelefono }
}

/** Android Keystore: las claves no salen del teléfono, ni siquiera para la propia app. */
object DelTelefono : Boveda {
    private const val CAJA = "bitacora-caja"
    private val ks: KeyStore by lazy { KeyStore.getInstance("AndroidKeyStore").apply { load(null) } }

    @Synchronized override fun firmante(id: String): Firmante {
        val alias = "bitacora-firma-$id"
        if (!ks.containsAlias(alias)) KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").run {
            initialize(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN).setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1")).setDigests(KeyProperties.DIGEST_SHA256).build()); generateKeyPair()
        }
        val privada = ks.getKey(alias, null) as PrivateKey; val pub = P256.corta(ks.getCertificate(alias).publicKey.encoded)
        return object : Firmante {
            override val publica = pub
            override fun firmar(datos: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run { initSign(privada); update(datos); sign() }
        }
    }

    @Synchronized private fun caja(): SecretKey = (ks.getKey(CAJA, null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
        init(KeyGenParameterSpec.Builder(CAJA, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()); generateKey()
    }
    override fun cerrar(b: ByteArray): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.ENCRYPT_MODE, caja()); iv + doFinal(b) }
    override fun abrir(b: ByteArray): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.DECRYPT_MODE, caja(), GCMParameterSpec(128, b, 0, 12)); doFinal(b, 12, b.size - 12) }
    @Synchronized override fun olvidar(id: String) { ks.deleteEntry("bitacora-firma-$id") }
}
