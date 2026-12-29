package bitacora.prueba

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.os.PowerManager
import android.os.SystemClock
import bitacora.nucleo.Camino
import bitacora.nucleo.ClienteLan
import bitacora.nucleo.Intento
import bitacora.nucleo.Paquete
import bitacora.nucleo.Rol
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

object Permisos {
    /** Los que hay que pedir en pantalla y todavía no están dados. */
    fun faltan(c: Context, rol: Rol): List<String> {
        val l = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            l += Manifest.permission.BLUETOOTH_CONNECT
            l += if (rol == Rol.ENVIA) Manifest.permission.BLUETOOTH_ADVERTISE else Manifest.permission.BLUETOOTH_SCAN
        } else if (rol == Rol.RECIBE) l += Manifest.permission.ACCESS_FINE_LOCATION
        if (Build.VERSION.SDK_INT >= 33 && rol == Rol.ENVIA) l += Manifest.permission.POST_NOTIFICATIONS
        return l.filter { c.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
    }

    /** Android 10 y 11: para buscar con la app cerrada hace falta «Permitir todo el tiempo». */
    fun faltaFondo(c: Context, rol: Rol): Boolean = rol == Rol.RECIBE && Build.VERSION.SDK_INT in 29..30 &&
        c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) != PackageManager.PERMISSION_GRANTED

    fun bluetooth(c: Context, rol: Rol): Boolean = faltan(c, rol).none { it != Manifest.permission.POST_NOTIFICATIONS }
}

/** Búsqueda del otro teléfono por Bluetooth, que sigue con la app cerrada: Android la despierta al detectarlo. */
@SuppressLint("MissingPermission")
object Escaneo {
    const val DETECTADO = "bitacora.prueba.DETECTADO"
    const val REARMAR = "bitacora.prueba.REARMAR"
    /** Cómo quedó el último intento de armar la búsqueda, para mostrarlo en pantalla. */
    @Volatile var estado = ""

    private fun mutable() = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
    private fun alDetectar(c: Context) = PendingIntent.getBroadcast(c, 1, Intent(c, Receptor::class.java).setAction(DETECTADO), PendingIntent.FLAG_UPDATE_CURRENT or mutable())
    private fun alRearmar(c: Context) = PendingIntent.getBroadcast(c, 2, Intent(c, Receptor::class.java).setAction(REARMAR), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun escaner(c: Context): BluetoothLeScanner? = c.getSystemService(BluetoothManager::class.java)?.adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner

    /** Deja la búsqueda andando. Respeta la pausa que sigue a cada encuentro, salvo que se fuerce. */
    fun armar(c: Context, forzar: Boolean = false) {
        estado = armarYDecir(c, forzar)
    }

    private fun armarYDecir(c: Context, forzar: Boolean): String {
        if (Estado.rol(c) != Rol.RECIBE) return ""
        val v = Estado.vinculo(c) ?: return ""
        if (!Permisos.bluetooth(c, Rol.RECIBE)) return "Falta dar el permiso para buscar el otro teléfono."
        if (!forzar && System.currentTimeMillis() < Estado.pausaHasta(c)) return "Lo encontró hace poco. Vuelve a buscar a las ${Estado.hora(Estado.pausaHasta(c))}."
        try {
            val e = escaner(c) ?: return "El Bluetooth está apagado. Prendelo para que este teléfono pueda buscar al otro."
            try { e.stopScan(alDetectar(c)) } catch (x: RuntimeException) { }
            val ajustes = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_POWER)
            if (Estado.variante(c) == 1) ajustes.setReportDelay(10_000)
            val r = e.startScan(listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(v.servicioBt)).build()), ajustes.build(), alDetectar(c))
            return if (r == 0) "Buscando el otro teléfono, también con la app cerrada (${Estado.varianteNombre(c)})."
            else "El teléfono no aceptó la búsqueda (código $r)."
        } catch (x: SecurityException) { return "Falta dar el permiso para buscar el otro teléfono." }
    }

    fun cortar(c: Context) { try { escaner(c)?.stopScan(alDetectar(c)) } catch (x: RuntimeException) { } }

    /** Después de un encuentro se deja de buscar un rato, para no despertar el teléfono a cada momento. */
    fun pausar(c: Context, ms: Long) {
        cortar(c)
        Estado.pausaHasta(c, System.currentTimeMillis() + ms)
        c.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + ms, alRearmar(c))
        estado = "Lo encontró recién. Vuelve a buscar a las ${Estado.hora(Estado.pausaHasta(c))}."
    }

    fun olvidar(c: Context) { cortar(c); c.getSystemService(AlarmManager::class.java)?.cancel(alRearmar(c)) }
}

/** Recibe los avisos del sistema: «apareció el otro teléfono», «hora de volver a buscar» y «el teléfono se reinició». */
class Receptor : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val ap = c.applicationContext
        when (i.action) {
            Escaneo.DETECTADO -> {
                @Suppress("DEPRECATION")
                val d = i.getParcelableArrayListExtra<ScanResult>(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT)?.firstOrNull()?.device ?: return
                if (!Encuentro.ocupado.compareAndSet(false, true)) return
                val p = goAsync()
                thread(name = "encuentro") { try { Encuentro.porBluetooth(ap, d) } catch (e: RuntimeException) { } finally { Encuentro.ocupado.set(false); p.finish() } }
            }
            Escaneo.REARMAR, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                val p = goAsync()
                thread(name = "rearmar") { try { Escaneo.armar(ap, forzar = true); Tarea.programar(ap) } catch (e: RuntimeException) { } finally { p.finish() } }
            }
        }
    }
}

/** Lo que hace el teléfono que recibe cuando tiene cerca al otro. */
object Encuentro {
    val ocupado = AtomicBoolean(false)
    private const val PAUSA_BIEN = 10 * 60_000L
    private const val PAUSA_MAL = 2 * 60_000L

    private fun acuse(c: Context): ByteArray = Paquete(0, System.currentTimeMillis(), false, Red.paraGuardar(c), Red.tipo(c)).bytes()

    private fun recibido(c: Context, p: Paquete, por: String) {
        Estado.guardadas(c, p.dirs)
        Estado.recibido(c, p.jornada, "por $por. Jornada ${p.jornada}, ${if (p.trabajando) "sigue trabajando" else "ya se fue"}")
    }

    fun porBluetooth(c: Context, d: BluetoothDevice) {
        val v = Estado.vinculo(c) ?: return
        val pm = c.getSystemService(PowerManager::class.java)
        val despierto = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bitacora:encuentro").apply { acquire(45_000) }
        try {
            val t0 = SystemClock.elapsedRealtime(); val sola = !Estado.enPantalla; val apagada = !pm.isInteractive
            var r = Central.pedir(c, v, d, acuse(c), 12_000)
            if (r.paquete == null && SystemClock.elapsedRealtime() - t0 < 7_000) r = Central.pedir(c, v, d, acuse(c), 8_000)
            val p = r.paquete?.let { Paquete.de(it) }
            if (p != null) recibido(c, p, "Bluetooth")
            Estado.anotar(c, Intento(System.currentTimeMillis(), Camino.BLUETOOTH, p != null, SystemClock.elapsedRealtime() - t0, sola, apagada,
                jornada = p?.jornada ?: Estado.jornadas(c), detalle = if (p != null) "" else r.error.ifEmpty { "no se entendió el paquete" }, red = Estado.varianteNombre(c)))
            Escaneo.pausar(c, if (p != null) PAUSA_BIEN else PAUSA_MAL)
            porWifi(c, presente = true)
        } finally { if (despierto.isHeld) despierto.release() }
    }

    /**
     * [presente]: el otro teléfono se acaba de ver por Bluetooth, así que si no aparece en la WiFi
     * es una falla. Sin esa certeza, no encontrarlo no se anota: puede no estar en la casa.
     */
    @Synchronized fun porWifi(c: Context, presente: Boolean) {
        val v = Estado.vinculo(c) ?: return
        val red = Red.wifi(c) ?: return
        val pm = c.getSystemService(PowerManager::class.java)
        val t0 = SystemClock.elapsedRealtime(); val sola = !Estado.enPantalla; val apagada = !pm.isInteractive
        fun anotar(ok: Boolean, jornada: Int, detalle: String) = Estado.anotar(c, Intento(System.currentTimeMillis(), Camino.WIFI, ok,
            SystemClock.elapsedRealtime() - t0, sola, apagada, jornada = jornada, detalle = detalle))
        val destino = Nsd.buscar(c, v.nombreLan, 6_000)
        if (destino == null) { if (presente) anotar(false, Estado.jornadas(c), "estaba cerca pero no apareció en la WiFi"); return }
        val p = ClienteLan.pedir(v, destino, acuse(c), 5_000) { red.bindSocket(it) }?.let { Paquete.de(it) }
        if (p != null) { recibido(c, p, "la WiFi de la casa"); anotar(true, p.jornada, "") }
        else if (presente) anotar(false, Estado.jornadas(c), "apareció en la WiFi pero no contestó")
    }
}

/** Cada 15 minutos, también con la app cerrada y después de reiniciar: vuelve a buscar, prueba la WiFi y lee el buzón. */
class Tarea : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        thread(name = "tarea") { try { correr(applicationContext) } catch (e: RuntimeException) { } finally { jobFinished(p, false) } }
        return true
    }

    override fun onStopJob(p: JobParameters): Boolean = false

    companion object {
        private const val ID = 7

        fun programar(c: Context) {
            if (Estado.rol(c) != Rol.RECIBE) return
            val js = c.getSystemService(JobScheduler::class.java) ?: return
            if (js.allPendingJobs.any { it.id == ID }) return
            js.schedule(JobInfo.Builder(ID, ComponentName(c, Tarea::class.java)).setPeriodic(15 * 60_000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build())
        }

        fun cancelar(c: Context) { c.getSystemService(JobScheduler::class.java)?.cancel(ID) }

        fun correr(c: Context) {
            if (Estado.rol(c) != Rol.RECIBE) return
            Escaneo.armar(c)
            Red.refrescarIp4(c)
            Encuentro.porWifi(c, presente = false)
            if (Estado.buzon(c) == true) Buzones.leer(c)
        }
    }
}
