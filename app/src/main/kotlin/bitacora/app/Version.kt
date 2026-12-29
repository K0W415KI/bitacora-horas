package bitacora.app

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Las versiones nuevas de la app, mientras no esté en Google Play. Salen de los releases del repo: la dirección del
 * último redirige a su etiqueta (`v0.4`) y ahí está el APK. No se manda ningún dato. Android solo acepta la
 * actualización si está firmada con la misma clave que la instalada, así que un APK ajeno no puede entrar.
 *
 * La primera vez la persona toca «Actualizar» y confirma. Desde entonces la app figura como su propio instalador y,
 * en Android 12 y posteriores, se actualiza sola cuando nadie está trabajando, por WiFi y con la pantalla apagada.
 */
object Version {
    private const val RELEASES = "https://github.com/K0W415KI/bitacora-horas/releases"
    const val APK = "bitacora-horas.apk"
    const val RESULTADO = "bitacora.app.INSTALACION"
    private const val CADA = 6 * 3_600_000L

    interface Fuente {
        /** El número de la última versión publicada, o null si no se pudo saber. */
        fun ultima(): String?
        /** Baja el APK entero o devuelve false. [avance] va de 0 a 100. */
        fun bajar(version: String, destino: File, avance: (Int) -> Unit): Boolean
    }
    var fuente: Fuente = GitHub
    /** Para avisar en la pantalla de actualización que Android no la aceptó. */
    @Volatile var alFallar: ((String) -> Unit)? = null
    private val ocupado = AtomicBoolean(false)

    private fun p(c: Context) = c.applicationContext.getSharedPreferences("version", Context.MODE_PRIVATE)
    fun actual(c: Context): String = c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "0"

    /** De «…/releases/tag/v0.4» saca «0.4». Null si no hay ninguna versión publicada. */
    fun deDireccion(d: String?): String? = d?.substringAfter("/releases/tag/v", "")?.takeIf { it.matches(Regex("\\d+(\\.\\d+)*")) }

    /** «0.10» es más nueva que «0.9»; los números que faltan valen 0. */
    fun esNueva(otra: String, esta: String): Boolean {
        fun n(v: String) = v.split('.').map { it.toIntOrNull() ?: 0 }
        val a = n(otra)
        val b = n(esta)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrNull(i) ?: 0
            val y = b.getOrNull(i) ?: 0
            if (x != y) return x > y
        }
        return false
    }

    @Suppress("DEPRECATION")
    private fun instalador(c: Context): String? = try {
        if (Build.VERSION.SDK_INT >= 30) c.packageManager.getInstallSourceInfo(c.packageName).installingPackageName else c.packageManager.getInstallerPackageName(c.packageName)
    } catch (e: Exception) { null }
    /** Si vino de Google Play, de actualizarla se ocupa Google Play. */
    private fun dePlay(c: Context) = instalador(c) == "com.android.vending"

    fun disponible(c: Context): String? = p(c).getString("nueva", null)?.takeIf { esNueva(it, actual(c)) && !dePlay(c) }

    /** Pregunta cada seis horas como mucho si hay una versión nueva. */
    fun revisar(c: Context) {
        val t = System.currentTimeMillis(); if (dePlay(c) || t - p(c).getLong("t", 0) < CADA || !Red.hay(c)) return
        val u = fuente.ultima() ?: return
        p(c).edit().putLong("t", t).putString("nueva", u).apply()
        if (disponible(c) != null) Handler(Looper.getMainLooper()).post { Sincro.alCambiar?.invoke() }
    }

    /** Con la app cerrada: la instala sin molestar, solo si Android deja hacerlo sin preguntar. */
    fun sola(c: Context) {
        val v = disponible(c) ?: return
        val puede = Build.VERSION.SDK_INT >= 31 && instalador(c) == c.packageName && c.packageManager.canRequestPackageInstalls()
        if (!puede || molesta(c) || Red.wifi(c) == null || System.currentTimeMillis() - p(c).getLong("solaT", 0) < CADA) return
        p(c).edit().putLong("solaT", System.currentTimeMillis()).apply(); traer(c, v, { !molesta(c) }) { }
    }
    /** Instalar cierra la app: no se hace en plena jornada. Y con la pantalla prendida Play Protect puede abrir un cartel encima de lo que la persona esté haciendo. */
    fun molesta(c: Context) = c.getSystemService(android.os.PowerManager::class.java).isInteractive || Sincro.aLaVista || Jornada.activa.isNotEmpty() || Datos.vinculos(c).any { it.trabajando }

    /** Lo que hace el botón «Actualizar». [avance] y [falla] llegan en el hilo de la pantalla. */
    fun actualizar(c: Context, avance: (Int) -> Unit, falla: (String) -> Unit) {
        val v = disponible(c) ?: return; val ap = c.applicationContext; val h = Handler(Looper.getMainLooper()); alFallar = { x -> h.post { falla(x) } }
        thread(name = "version") { val e = traer(ap, v, { true }) { x -> h.post { avance(x) } }; if (e != null) h.post { falla(e) } }
    }

    /** Baja e instala. Devuelve qué salió mal, o null si Android ya la tiene. */
    private fun traer(c: Context, v: String, seguir: () -> Boolean, avance: (Int) -> Unit): String? {
        if (!ocupado.compareAndSet(false, true)) return "Ya se está bajando."
        val f = File(c.cacheDir, APK)
        return try {
            if (!fuente.bajar(v, f, avance)) "No se pudo bajar. Probá de nuevo con buena conexión." else { if (seguir()) instalar(c, f); null }
        } catch (e: IOException) { "No se pudo instalar. Fijate si queda lugar en el teléfono." } catch (e: RuntimeException) { "Android no dejó instalarla." } finally { f.delete(); ocupado.set(false) }
    }

    private fun instalar(c: Context, f: File) {
        val pi = c.packageManager.packageInstaller; pi.mySessions.forEach { try { pi.abandonSession(it.sessionId) } catch (e: RuntimeException) { } }
        val id = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(c.packageName); if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        })
        pi.openSession(id).use { s ->
            s.openWrite(APK, 0, f.length()).use { o -> f.inputStream().use { it.copyTo(o) }; s.fsync(o) }
            s.commit(PendingIntent.getBroadcast(c, 3, Intent(c, Receptor::class.java).setAction(RESULTADO), PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)).intentSender)
        }
    }

    /** Lo que contestó Android. Si pide confirmar y la app está a la vista, se abre esa pantalla; si no, queda el aviso en la app. */
    @Suppress("DEPRECATION")
    fun resultado(c: Context, i: Intent) {
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> { }
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val ver = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (Sincro.aLaVista && ver != null) c.startActivity(ver.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                else try { c.packageManager.packageInstaller.abandonSession(i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, 0)) } catch (e: RuntimeException) { }
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> alFallar?.invoke("No se instaló. Cuando quieras, tocá «Actualizar» otra vez.")
            PackageInstaller.STATUS_FAILURE_STORAGE -> alFallar?.invoke("No hay lugar en el teléfono para instalarla.")
            else -> alFallar?.invoke("Android no aceptó la versión nueva. La que tenés sigue andando.")
        }
    }

    fun permiso(c: Context): Intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))

    private object GitHub : Fuente {
        private fun <T> abrir(u: String, f: HttpURLConnection.() -> T?): T? = try {
            (URL(u).openConnection() as HttpURLConnection).run { connectTimeout = 15_000; readTimeout = 30_000; try { f() } finally { disconnect() } }
        } catch (e: IOException) { null }

        override fun ultima(): String? = abrir("$RELEASES/latest") { instanceFollowRedirects = false; requestMethod = "HEAD"; if (responseCode in 300..399) deDireccion(getHeaderField("Location")) else null }
        override fun bajar(version: String, destino: File, avance: (Int) -> Unit): Boolean = abrir("$RELEASES/download/v$version/$APK") {
            val total = contentLengthLong; if (responseCode != 200 || total <= 0) return@abrir false
            var hecho = 0L; var antes = -1
            inputStream.use { i -> destino.outputStream().use { o -> val b = ByteArray(65536); while (true) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); hecho += n; val x = (hecho * 100 / total).toInt(); if (x != antes) { antes = x; avance(x) } } } }
            hecho == total
        } ?: false
    }
}
