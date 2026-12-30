package bitacora.app

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import bitacora.ui.Estilo
import bitacora.ui.Kit
import bitacora.ui.Paleta
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * El bloqueo de la app, optativo: un PIN de cuatro números y, si el teléfono tiene, la huella. Cuida de
 * quien agarra el teléfono desbloqueado. Del PIN se guarda solo un resumen, cifrado con la clave del Keystore.
 */
object Candado {
    const val LARGO = 4
    private const val GRACIA = 60_000L
    private const val INTENTOS = 5
    private fun p(c: Context) = c.getSharedPreferences("candado", Context.MODE_PRIVATE)
    /** El tiempo desde que se prendió el teléfono: no cambia si alguien toca la hora. Las pruebas lo reemplazan. */
    var ahora: () -> Long = { SystemClock.elapsedRealtime() }

    private var abierto = false
    private var salio = 0L

    fun activo(c: Context) = p(c).contains("pin")
    /** Hay que pedirlo: la app recién arranca, o estuvo más de un minuto sin verse. */
    fun pide(c: Context) = activo(c) && (!abierto || salio > 0 && ahora() - salio > GRACIA)
    fun salir() { salio = ahora() }
    fun volver() { salio = 0 }
    fun abrir(c: Context) { abierto = true; salio = 0; p(c).edit().remove("fallos").remove("hasta").apply() }
    fun cerrar() { abierto = false }

    private fun resumen(pin: String, sal: ByteArray) = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), sal, 20_000, 256)).encoded
    fun poner(c: Context, pin: String) {
        val sal = ByteArray(16).also { SecureRandom().nextBytes(it) }
        p(c).edit().putString("pin", Base64.encodeToString(Boveda.actual.cerrar(sal + resumen(pin, sal)), Base64.NO_WRAP)).commit(); abrir(c)
    }
    fun sacar(c: Context) = p(c).edit().clear().apply()

    /** Cuántos segundos falta esperar por haber errado muchas veces. */
    fun espera(c: Context): Int {
        val hasta = p(c).getLong("hasta", 0); val cuanto = castigo(p(c).getInt("fallos", 0)); if (hasta == 0L || cuanto == 0L) return 0
        // Si se reinició el teléfono, la cuenta arranca de nuevo.
        if (hasta - ahora() > cuanto) { p(c).edit().putLong("hasta", ahora() + cuanto).apply(); return (cuanto / 1000).toInt() }
        return ((hasta - ahora() + 999) / 1000).toInt().coerceAtLeast(0)
    }
    /** Medio minuto a los cinco errores, y el doble con cada uno más, hasta una hora. */
    private fun castigo(fallos: Int): Long = if (fallos < INTENTOS) 0 else minOf(3_600_000L, 30_000L shl minOf(fallos - INTENTOS, 10))

    fun probar(c: Context, pin: String): Boolean {
        if (espera(c) > 0) return false
        val bien = try { Boveda.actual.abrir(Base64.decode(p(c).getString("pin", ""), Base64.NO_WRAP)).let { MessageDigest.isEqual(it.copyOfRange(16, it.size), resumen(pin, it.copyOf(16))) } } catch (e: GeneralSecurityException) { false } catch (e: RuntimeException) { false }
        if (bien) abrir(c) else { val f = p(c).getInt("fallos", 0) + 1; p(c).edit().putInt("fallos", f).putLong("hasta", ahora() + castigo(f)).commit() }
        return bien
    }

    // Huella

    fun conHuella(c: Context) = p(c).getBoolean("huella", false) && hayHuella(c)
    fun conHuella(c: Context, si: Boolean) = p(c).edit().putBoolean("huella", si).apply()
    /** Si el teléfono tiene lector. En Android 8 no hay una pantalla del sistema para pedirla: ahí queda el PIN. */
    fun tieneLector(c: Context) = Build.VERSION.SDK_INT >= 28 && c.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
    /** Si además hay una huella cargada. */
    @Suppress("DEPRECATION")
    fun hayHuella(c: Context): Boolean = tieneLector(c) && when {
        Build.VERSION.SDK_INT >= 30 -> c.getSystemService(BiometricManager::class.java).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
        Build.VERSION.SDK_INT == 29 -> c.getSystemService(BiometricManager::class.java).canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
        else -> c.getSystemService(android.hardware.fingerprint.FingerprintManager::class.java)?.hasEnrolledFingerprints() == true
    }
    /** La pantalla del sistema que pide la huella. La app nunca la ve: solo se entera de si coincidió. */
    fun pedirHuella(a: Activity, otra: String, si: () -> Unit) {
        if (Build.VERSION.SDK_INT < 28) return
        BiometricPrompt.Builder(a).setTitle("Bitácora de horas").setNegativeButton(otra, a.mainExecutor) { _, _ -> }.build()
            .authenticate(CancellationSignal(), a.mainExecutor, object : BiometricPrompt.AuthenticationCallback() { override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) = si() })
    }

    /** Los cuatro puntos y las teclas. [listo] recibe el PIN entero y devuelve qué salió mal, o vacío. */
    fun teclado(k: Kit, col: LinearLayout, izquierda: Pair<String, () -> Unit>?, listo: (String) -> String): TextView {
        var t = ""; val puntos = k.texto("", 32f, 700, Paleta.petroleo, 8).apply { gravity = Gravity.CENTER; letterSpacing = 0.3f }; val nota = k.texto("", 16f, 500, Paleta.rojo, 4).apply { gravity = Gravity.CENTER; minLines = 1; accessibilityLiveRegion = TextView.ACCESSIBILITY_LIVE_REGION_POLITE }
        fun ver() { puntos.text = "●".repeat(t.length) + "○".repeat(LARGO - t.length); puntos.contentDescription = "${t.length} de $LARGO números" }
        fun tecla(s: String) = k.boton(s, Estilo.TONAL) {
            if (s == "⌫") t = t.dropLast(1) else if (t.length < LARGO) { nota.text = ""; t += s }
            ver(); if (t.length == LARGO) { val x = t; t = ""; val mal = listo(x); if (mal.isNotEmpty()) { nota.text = mal; ver() } }
        }.apply { textSize = 22f; if (s == "⌫") contentDescription = "Borrar" }
        col.addView(puntos); col.addView(nota); listOf("123", "456", "789").forEach { f -> col.addView(k.fila(*f.map { tecla(it.toString()) }.toTypedArray(), arriba = 8)) }
        val otra = if (izquierda != null) k.boton(izquierda.first, Estilo.TONAL) { izquierda.second() } else android.widget.Space(col.context).apply { layoutParams = k.ancho() }
        col.addView(k.fila(otra, tecla("0"), tecla("⌫"), arriba = 8)); ver(); return nota
    }

    /** Pide el PIN nuevo dos veces. */
    fun nuevo(k: Kit, hoja: (String, String) -> LinearLayout, pie: (LinearLayout) -> Unit, error: String = "", guardado: () -> Unit) {
        val col = hoja("Elegí un PIN de $LARGO números", "Uno que recuerdes y que no sea fácil de adivinar.")
        teclado(k, col, null) { uno ->
            if (uno.toSet().size == 1 || uno in "0123456789" || uno in "9876543210") return@teclado "Ese es muy fácil. Probá con otro."
            val otra = hoja("Repetilo", "Así nos aseguramos de que quedó bien.")
            teclado(k, otra, null) { dos -> if (dos == uno) { poner(col.context, uno); guardado() } else nuevo(k, hoja, pie, "No coincidieron. Empezá de nuevo.", guardado); "" }; pie(otra); ""
        }.text = error
        pie(col)
    }

    /** Lo que se ve al pasar de una app a otra no puede mostrar las horas. */
    fun tapar(a: Activity) {
        val si = activo(a)
        if (Build.VERSION.SDK_INT >= 33) a.setRecentsScreenshotEnabled(!si) else if (si) a.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else a.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    /** Para las pruebas. */
    fun olvidar(c: Context) { p(c).edit().clear().commit(); abierto = false; salio = 0 }
}

/** La pantalla que pide la huella o el PIN. Va encima de la app, que queda como estaba. */
class Bloqueo : Activity() {
    private val k by lazy { Kit(this) }
    private var pedida = false
    /** Se abrió desde Ajustes, con la app ya abierta, solo para elegir otro PIN. */
    private val soloCambio get() = intent.getBooleanExtra(OLVIDE, false)
    private val h = Handler(Looper.getMainLooper())

    override fun attachBaseContext(c: Context) { super.attachBaseContext(c); applyOverrideConfiguration(Configuration().apply { fontScale = Letra.escala(c) }) }
    override fun onCreate(s: Bundle?) { super.onCreate(s); k; Candado.tapar(this); if (soloCambio) olvide() else pin() }
    override fun onResume() { super.onResume(); if (soloCambio) return; if (!Candado.pide(this)) { finish(); return }; if (!pedida && Candado.conHuella(this)) { pedida = true; huella() } }
    override fun onStop() { super.onStop(); pedida = false }
    override fun onDestroy() { h.removeCallbacksAndMessages(null); super.onDestroy() }
    @Deprecated("Sigue siendo la forma simple de atender «atrás» sin bibliotecas")
    override fun onBackPressed() { if (soloCambio) finish() else moveTaskToBack(true) }
    private fun volver() { if (soloCambio) finish() else pin() }

    private fun entrar() { Candado.abrir(this); finish() }
    private fun huella() = Candado.pedirHuella(this, "Usar el PIN") { entrar() }
    private fun hoja(titulo: String, detalle: String): LinearLayout = k.hoja(bitacora.ui.ParedView(this, true), Paleta.profundo).apply { addView(k.titulo(titulo)); if (detalle.isNotEmpty()) addView(k.texto(detalle, 16f, color = Paleta.suave)) }

    private fun pin() {
        val col = hoja("Escribí tu PIN", ""); lateinit var nota: TextView
        fun esperando(): String = Candado.espera(this).let { if (it == 0) "" else "Muchos intentos. Esperá " + if (it > 90) "${(it + 59) / 60} minutos." else "$it segundos." }
        nota = Candado.teclado(k, col, if (Candado.conHuella(this)) "Huella" to { huella() } else null) { x -> esperando().ifEmpty { if (Candado.probar(this, x)) { entrar(); "" } else esperando().ifEmpty { "No es ese. Probá otra vez." } } }
        nota.text = esperando(); col.addView(k.enlace("Olvidé mi PIN") { olvide() })
    }

    /** Quien sabe desbloquear el teléfono puede elegir otro PIN: no hay una cuenta con la que recuperarlo. */
    @Suppress("DEPRECATION")
    private fun olvide() {
        val i = getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent("Bitácora de horas", "Confirmá que es tu teléfono para elegir otro PIN.")
        val col = hoja("¿Olvidaste tu PIN?", if (i != null) "Desbloqueá el teléfono como siempre y elegí uno nuevo. Tus horas no se tocan." else "Este teléfono no tiene bloqueo de pantalla para comprobar que sos vos. La única salida es borrar todo y vincularla otra vez. Vuelve lo que ya le había llegado al otro teléfono; lo demás se pierde.")
        if (i != null) col.addView(k.boton("Seguir") { startActivityForResult(i, 1) }.apply { layoutParams = k.ancho(24) })
        else col.addView(k.boton("Borrar todo", Estilo.PELIGRO) { borrar() }.apply { layoutParams = k.ancho(24) })
        col.addView(k.boton("Volver", Estilo.TONAL) { volver() })
    }
    private fun borrar(nota: String = "Se borra todo de este teléfono y la app se cierra. No se puede deshacer.") {
        val col = hoja("¿Borrar todo de este teléfono?", nota)
        col.addView(k.boton("Sí, borrar todo", Estilo.PELIGRO) { if (!LaApp.borrar(this)) borrar(LaApp.NO_BORRO) }.apply { layoutParams = k.ancho(24) })
        col.addView(k.boton("Volver", Estilo.TONAL) { olvide() })
    }
    @Deprecated("Alcanza para un solo uso, sin bibliotecas")
    override fun onActivityResult(q: Int, r: Int, d: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(q, r, d)
        if (q == 1 && r == RESULT_OK) { pedida = true; Candado.nuevo(k, ::hoja, { it.addView(k.boton("Volver", Estilo.TONAL) { volver() }) }) { setResult(RESULT_OK); finish() } }
    }

    companion object { const val OLVIDE = "olvide" }
}
