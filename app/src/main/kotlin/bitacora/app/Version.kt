package bitacora.app

import android.content.Context
import android.content.Intent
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
 * La app avisa y la persona toca «Actualizar». No se instala sola: aunque Android lo permita, Google Play Protect abre
 * un cartel con cada versión nueva (visto en los dos teléfonos, también con la pantalla apagada), y sin contexto confunde.
 */
object Version {
    private const val RELEASES = "https://github.com/K0W415KI/bitacora-horas/releases"
    const val APK = "bitacora-horas.apk"
    /** Siempre baja la última. */
    const val DESCARGA = "$RELEASES/latest/download/$APK"
    private const val CADA = 6 * 3_600_000L

    interface Fuente {
        /** El número de la última versión publicada, o null si no se pudo saber. */
        fun ultima(): String?
        /** Baja el APK entero o devuelve false. [avance] va de 0 a 100. */
        fun bajar(version: String, destino: File, avance: (Int) -> Unit): Boolean
    }
    var fuente: Fuente = GitHub
    private val ocupado = AtomicBoolean(false)
    private class Escucha(val avance: (Int) -> Unit, val lista: () -> Unit, val falla: (String) -> Unit)
    /** La última pantalla que pidió actualizar. */
    @Volatile private var escucha: Escucha? = null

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
    private fun origen(c: Context): String? = try {
        if (Build.VERSION.SDK_INT >= 30) c.packageManager.getInstallSourceInfo(c.packageName).installingPackageName else c.packageManager.getInstallerPackageName(c.packageName)
    } catch (e: Exception) { null }
    /** Si vino de Google Play, de actualizarla se ocupa Google Play. */
    private fun dePlay(c: Context) = origen(c) == "com.android.vending"

    fun disponible(c: Context): String? = p(c).getString("nueva", null)?.takeIf { esNueva(it, actual(c)) && !dePlay(c) }

    /** Pregunta cada seis horas como mucho si hay una versión nueva. */
    fun revisar(c: Context) {
        val t = System.currentTimeMillis(); if (dePlay(c) || t - p(c).getLong("t", 0) < CADA || !Red.hay(c)) return
        val u = fuente.ultima() ?: return
        p(c).edit().putLong("t", t).putString("nueva", u).apply()
        if (disponible(c) == null) return
        Handler(Looper.getMainLooper()).post { Sincro.alCambiar?.invoke() }
        // Un solo aviso por versión, y ninguno si la app está a la vista: ahí ya aparece en la pantalla.
        if (!Sincro.aLaVista && p(c).getString("avisada", null) != u) { p(c).edit().putString("avisada", u).apply(); Avisos.version(c, "Hay una versión nueva", "Tocá para actualizar la app. Tus horas quedan como están.", true) }
    }

    /** El botón «Buscar»: pregunta ahora. [listo] recibe si se pudo saber, en el hilo de la pantalla. */
    fun buscar(c: Context, listo: (Boolean) -> Unit) {
        val ap = c.applicationContext; val h = Handler(Looper.getMainLooper())
        thread(name = "version") { val u = fuente.ultima(); if (u != null) p(ap).edit().putLong("t", System.currentTimeMillis()).putString("nueva", u).putString("avisada", u).apply(); h.post { listo(u != null) } }
    }

    /** La primera vez que se abre después de actualizarse devuelve el número nuevo. */
    fun recienActualizada(c: Context): String? {
        val antes = p(c).getString("vista", null); val hoy = actual(c); if (antes != hoy) p(c).edit().putString("vista", hoy).apply()
        Avisos.quitarVersion(c); if (antes != hoy) File(c.cacheDir, APK).delete(); return hoy.takeIf { antes != null && esNueva(hoy, antes) }
    }

    /**
     * Lo que hace el botón «Actualizar»: baja la última, aunque el aviso guardado sea de una anterior, y abre el instalador
     * de Android. Ese instalador es otra app: sigue a la vista mientras esta se reemplaza y termina con «Abrir».
     * [avance], [lista] y [falla] llegan en el hilo de la pantalla.
     */
    fun actualizar(c: Context, avance: (Int) -> Unit, lista: () -> Unit, falla: (String) -> Unit) {
        val ap = c.applicationContext; val h = Handler(Looper.getMainLooper()); escucha = Escucha(avance, lista, falla); if (!ocupado.compareAndSet(false, true)) return // ya se está bajando: avisa a esta pantalla
        thread(name = "version") {
            try {
                fuente.ultima()?.let { p(ap).edit().putString("nueva", it).putString("avisada", it).apply() }
                val v = disponible(ap); val f = File(ap.cacheDir, APK)
                if (v == null) h.post { escucha?.falla?.invoke("Ya tenés la última versión.") }
                else if (!fuente.bajar(v, f) { x -> h.post { escucha?.avance?.invoke(x) } }) { f.delete(); h.post { escucha?.falla?.invoke("No se pudo bajar. Probá de nuevo con buena conexión.") } }
                else h.post { escucha?.lista?.invoke() }
            } catch (e: IOException) { h.post { escucha?.falla?.invoke("No se pudo guardar. Fijate si queda lugar en el teléfono.") } } finally { ocupado.set(false) }
        }
    }
    fun instalador(c: Context): Intent = Intent(Intent.ACTION_VIEW).setDataAndType(Paquete.uri(c.packageName), Paquete.TIPO).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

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
