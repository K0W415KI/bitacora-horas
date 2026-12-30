package bitacora.enlace

import bitacora.nucleo.Bip340
import bitacora.nucleo.Llaves
import bitacora.nucleo.Rol
import bitacora.nucleo.Vinculo
import bitacora.nucleo.deHex
import bitacora.nucleo.hex
import com.google.crypto.tink.HybridDecrypt
import com.google.crypto.tink.HybridEncrypt
import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.hybrid.HpkeParameters
import com.google.crypto.tink.hybrid.HpkePrivateKey
import com.google.crypto.tink.hybrid.HpkePublicKey
import com.google.crypto.tink.hybrid.HybridConfig
import com.google.crypto.tink.util.Bytes
import com.google.crypto.tink.util.SecretBytes
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.math.BigInteger
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Firma ECDSA P-256. En el teléfono la clave vive en Android Keystore y no se puede sacar de ahí. */
interface Firmante {
    /** El punto público, 64 bytes: x e y. */
    val publica: ByteArray
    fun firmar(datos: ByteArray): ByteArray
}

object P256 {
    private val ENCABEZADO = "3059301306072a8648ce3d020106082a8648ce3d03010703420004".deHex()
    private val P = BigInteger("ffffffff00000001000000000000000000000000ffffffffffffffffffffffff", 16)
    private val B = BigInteger("5ac635d8aa3a93e7b3ebbd55769886bc651d06b0cc53b0f63bce3c3e27d2604b", 16)

    /** De la clave pública en formato X.509 a los 64 bytes que viajan en el código. */
    fun corta(x509: ByteArray): ByteArray { require(x509.size == ENCABEZADO.size + 64); return x509.copyOfRange(ENCABEZADO.size, x509.size) }

    fun enLaCurva(p: ByteArray): Boolean {
        if (p.size != 64) return false
        val x = BigInteger(1, p.copyOfRange(0, 32)); val y = BigInteger(1, p.copyOfRange(32, 64))
        return x < P && y < P && (y * y - (x * x * x - BigInteger.valueOf(3) * x + B)).mod(P).signum() == 0
    }

    fun verificar(publica: ByteArray, datos: ByteArray, firma: ByteArray): Boolean = enLaCurva(publica) && try {
        Signature.getInstance("SHA256withECDSA").run {
            initVerify(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(ENCABEZADO + publica))); update(datos); verify(firma)
        }
    } catch (e: GeneralSecurityException) { false }
}

/** Lo que un vínculo guarda en secreto en este teléfono, además de la clave de firma. Se guarda cerrado con una clave del Keystore. */
class Secretos(val abrir: ByteArray, val abrirPublica: ByteArray, val buzon: BigInteger, val azar: ByteArray) {
    fun json(): String = JSONObject().put("a", abrir.hex()).put("p", abrirPublica.hex()).put("b", buzon.toString(16)).put("z", azar.hex()).toString()

    companion object {
        init { HybridConfig.register() }
        internal val PARAMETROS: HpkeParameters = HpkeParameters.builder().setVariant(HpkeParameters.Variant.NO_PREFIX).setKemId(HpkeParameters.KemId.DHKEM_X25519_HKDF_SHA256)
            .setKdfId(HpkeParameters.KdfId.HKDF_SHA256).setAeadId(HpkeParameters.AeadId.AES_256_GCM).build()

        fun nuevos(): Secretos {
            val k = KeysetHandle.generateNew(PARAMETROS).primary.key as HpkePrivateKey
            return Secretos(k.privateKeyBytes.toByteArray(InsecureSecretKeyAccess.get()), k.publicKey.publicKeyBytes.toByteArray(),
                BigInteger(1, ByteArray(32).also { Vinculo.azar.nextBytes(it) }).mod(Bip340.N - BigInteger.ONE) + BigInteger.ONE, ByteArray(16).also { Vinculo.azar.nextBytes(it) })
        }
        fun de(s: String): Secretos = JSONObject(s).run { Secretos(getString("a").deHex(), getString("p").deHex(), BigInteger(getString("b"), 16), getString("z").deHex()) }
    }
}

/**
 * Lo que va en el código QR de cada teléfono: sus claves públicas, un número al azar y el nombre.
 * [copia]: este teléfono ya tiene datos de esa persona o casa (alguno de los dos cambió de teléfono).
 * [responde]: huella del código que este teléfono ya escaneó. Quien paga escanea primero y contesta
 * con el suyo; así quien trabaja comprueba que el segundo código es respuesta al que mostró.
 */
class Invitacion(val rol: Rol, val firma: ByteArray, val cifrado: ByteArray, val buzon: ByteArray, val azar: ByteArray, val nombre: String, val copia: Boolean, val responde: ByteArray?,
    /** Es para que un familiar mire, no para anotar ni pagar. */
    val familia: Boolean = false) {
    fun texto(): String = PREFIJO + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes())
    private fun bytes(): ByteArray {
        val n = nombre.toByteArray()
        return ByteBuffer.allocate(1 + 64 + 32 + 32 + 16 + 8 + n.size).put(((if (rol == Rol.RECIBE) 1 else 0) or (if (copia) 2 else 0) or (if (responde != null) 4 else 0) or (if (familia) 8 else 0)).toByte())
            .put(firma).put(cifrado).put(buzon).put(azar).put(responde ?: ByteArray(8)).put(n).array()
    }
    val huella: ByteArray get() = Bip340.sha256(bytes()).copyOf(8)

    companion object {
        const val PREFIJO = "BH1."
        /** null si no es un código de esta app o está dañado. */
        fun de(t: String): Invitacion? {
            if (!t.startsWith(PREFIJO) || t.length > 600) return null
            val d = try { Base64.getUrlDecoder().decode(t.removePrefix(PREFIJO)) } catch (e: IllegalArgumentException) { return null }
            if (d.size !in 154..300) return null
            val b = ByteBuffer.wrap(d); fun leer(n: Int) = ByteArray(n).also { b.get(it) }
            val f = b.get().toInt(); if (f !in 0..15) return null
            val i = Invitacion(if (f and 1 == 1) Rol.RECIBE else Rol.ENVIA, leer(64), leer(32), leer(32), leer(16), "", f and 2 != 0, leer(8).takeIf { f and 4 != 0 })
            val nombre = String(leer(b.remaining())).filter { !it.isISOControl() }.trim().take(24)
            if (nombre.isEmpty() || !P256.enLaCurva(i.firma)) return null
            return Invitacion(i.rol, i.firma, i.cifrado, i.buzon, i.azar, nombre, i.copia, i.responde, f and 8 != 0)
        }
    }
}

/**
 * Las claves de un vínculo ya hecho. Lo que viaja por cualquier camino va firmado por quien lo manda
 * (ECDSA P-256) y cerrado para quien lo recibe (HPKE con Tink). Lo mínimo para encontrarse (nombre en
 * la WiFi, servicio Bluetooth y pedido por la WiFi) usa una clave común que sale de los dos códigos.
 */
class Llavero(private val yo: Rol, private val firmante: Firmante, private val secretos: Secretos, private val otro: Invitacion) : Llaves {
    private val comun: ByteArray = run {
        val (e, r) = if (yo == Rol.ENVIA) (secretos.azar + secretos.abrirPublica) to (otro.azar + otro.cifrado) else (otro.azar + otro.cifrado) to (secretos.azar + secretos.abrirPublica)
        Bip340.sha256("bitacora-comun-v1".toByteArray(), e, r)
    }
    private fun derivar(uso: String): ByteArray = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(comun, "HmacSHA256")); doFinal(uso.toByteArray()) }
    // Se llama «sondas» por un camino que ya no está. Cambiarlo cortaría la WiFi con las versiones anteriores.
    private val claveComun = SecretKeySpec(derivar("sondas"), "AES")

    override val servicioBt: UUID = derivar("bluetooth").let { b ->
        b[6] = ((b[6].toInt() and 0x0f) or 0x40).toByte(); b[8] = ((b[8].toInt() and 0x3f) or 0x80).toByte()
        ByteBuffer.wrap(b).let { UUID(it.long, it.long) }
    }
    override val nombreLan: String = "bitacora-" + derivar("lan").hex().take(10)
    override fun privada(r: Rol): BigInteger { require(r == yo) { "La clave del otro teléfono no está acá" }; return secretos.buzon }
    private val miBuzon = Bip340.publica(secretos.buzon).hex()
    override fun publica(r: Rol): String = if (r == yo) miBuzon else otro.buzon.hex()

    private val cerrador: HybridEncrypt by lazy {
        KeysetHandle.importKey(HpkePublicKey.create(Secretos.PARAMETROS, Bytes.copyFrom(otro.cifrado), null)).withFixedId(1).makePrimary()
            .let { KeysetHandle.newBuilder().addEntry(it).build() }.getPrimitive(RegistryConfiguration.get(), HybridEncrypt::class.java)
    }
    private val abridor: HybridDecrypt by lazy {
        val pub = HpkePublicKey.create(Secretos.PARAMETROS, Bytes.copyFrom(secretos.abrirPublica), null)
        KeysetHandle.importKey(HpkePrivateKey.create(pub, SecretBytes.copyFrom(secretos.abrir, InsecureSecretKeyAccess.get()))).withFixedId(1).makePrimary()
            .let { KeysetHandle.newBuilder().addEntry(it).build() }.getPrimitive(RegistryConfiguration.get(), HybridDecrypt::class.java)
    }

    /** La firma cubre para qué es, quién lo manda y a quién: un paquete no se puede reenviar a otro ni usar en otro camino. */
    private fun aFirmar(uso: String, de: ByteArray, para: ByteArray, datos: ByteArray) = "bitacora-sobre-v1|$uso|".toByteArray() + de + para + datos

    override fun cifrar(uso: String, claro: ByteArray): ByteArray {
        if (uso in COMUNES) {
            val iv = ByteArray(12).also { Vinculo.azar.nextBytes(it) }
            return iv + Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.ENCRYPT_MODE, claveComun, GCMParameterSpec(128, iv)); updateAAD(uso.toByteArray()); doFinal(claro) }
        }
        val firma = firmante.firmar(aFirmar(uso, firmante.publica, otro.cifrado, claro))
        val largo = 1 + firma.size + 4 + claro.size
        // En el buzón todos los sobres miden lo mismo; si no entra, se pasa al doble.
        var tam = largo; if (uso == "buzon") { tam = TAMANIO_BUZON; while (tam < largo) tam *= 2 }
        val b = ByteBuffer.allocate(tam).put(firma.size.toByte()).put(firma).putInt(claro.size).put(claro)
        return cerrador.encrypt(b.array(), "bitacora-v1|$uso".toByteArray())
    }

    override fun abrir(uso: String, datos: ByteArray): ByteArray? = try {
        if (uso in COMUNES) {
            if (datos.size < 28) null
            else Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.DECRYPT_MODE, claveComun, GCMParameterSpec(128, datos, 0, 12)); updateAAD(uso.toByteArray()); doFinal(datos, 12, datos.size - 12) }
        } else {
            val b = ByteBuffer.wrap(abridor.decrypt(datos, "bitacora-v1|$uso".toByteArray()))
            val firma = ByteArray(b.get().toInt() and 0xff).also { b.get(it) }; val n = b.int
            if (n !in 0..b.remaining()) null
            else ByteArray(n).also { b.get(it) }.takeIf { P256.verificar(otro.firma, aFirmar(uso, otro.firma, secretos.abrirPublica, it), firma) }
        }
    } catch (e: GeneralSecurityException) { null } catch (e: java.nio.BufferUnderflowException) { null }

    /** La firma de quien trabaja sobre todo el libro hasta ese asiento. Queda guardada como constancia. */
    fun sellar(n: Int, huella: String): ByteArray = firmante.firmar(sello(n, huella, firmante.publica))
    fun selloValido(n: Int, huella: String, firma: ByteArray): Boolean = P256.verificar(otro.firma, sello(n, huella, otro.firma), firma)
    private fun sello(n: Int, huella: String, de: ByteArray) = "bitacora-libro-v1|$n|$huella|".toByteArray() + de

    companion object {
        private val COMUNES = setOf("pedido")
        const val TAMANIO_BUZON = 8192
    }
}

object Compacto {
    fun comprimir(s: String): ByteArray = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(s.toByteArray()) } }.toByteArray()
    /** null si no se entiende o si al abrirlo crece más de lo razonable. */
    fun abrir(b: ByteArray): String? = try {
        GZIPInputStream(ByteArrayInputStream(b)).use { g ->
            val o = ByteArrayOutputStream(); val t = ByteArray(8192)
            while (true) { val n = g.read(t); if (n < 0) break; o.write(t, 0, n); if (o.size() > 8_000_000) return null }
            String(o.toByteArray())
        }
    } catch (e: IOException) { null }
}

/** Pasar los datos con la cámara: el sobre se parte en varios códigos que se muestran uno tras otro. */
object Cuadros {
    private const val PREFIJO = "BH2:"
    private const val TROZO = 420
    fun partir(b: ByteArray): List<String> {
        val t = Base64.getUrlEncoder().withoutPadding().encodeToString(b).chunked(TROZO); val id = Bip340.sha256(b).hex().take(6)
        return t.mapIndexed { i, x -> "$PREFIJO$id:$i:${t.size}:$x" }
    }

    class Junta {
        private var id = ""; private var total = 0; private val partes = HashMap<Int, String>()
        val progreso: Pair<Int, Int> get() = partes.size to total
        /** Devuelve el sobre cuando están todos los trozos; mientras tanto, null. */
        fun sumar(s: String): ByteArray? {
            val p = s.takeIf { it.startsWith(PREFIJO) }?.removePrefix(PREFIJO)?.split(':') ?: return null
            val i = p.getOrNull(1)?.toIntOrNull(); val n = p.getOrNull(2)?.toIntOrNull()
            if (p.size != 4 || i == null || n == null || n !in 1..400 || i !in 0 until n) return null
            if (p[0] != id || n != total) { id = p[0]; total = n; partes.clear() }
            partes[i] = p[3]
            if (partes.size < total) return null
            return try { Base64.getUrlDecoder().decode((0 until total).joinToString("") { partes.getValue(it) }).takeIf { Bip340.sha256(it).hex().take(6) == id } } catch (e: IllegalArgumentException) { null }
        }
    }
}
