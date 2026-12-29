package bitacora.app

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
import bitacora.nucleo.ClienteLan
import bitacora.nucleo.Rol
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

object Permisos {
    /** Los que hacen falta para que los datos pasen solos y todavía no están dados. */
    fun faltan(c: Context): List<String> {
        val l = LinkedHashSet<String>(); val recibe = Datos.de(c, Rol.RECIBE).isNotEmpty(); val envia = Datos.de(c, Rol.ENVIA).isNotEmpty()
        if (Build.VERSION.SDK_INT >= 31) { l += Manifest.permission.BLUETOOTH_CONNECT; if (envia) l += Manifest.permission.BLUETOOTH_ADVERTISE; if (recibe) l += Manifest.permission.BLUETOOTH_SCAN }
        else if (recibe) l += Manifest.permission.ACCESS_FINE_LOCATION
        if (Build.VERSION.SDK_INT >= 33) l += Manifest.permission.POST_NOTIFICATIONS
        return l.filter { c.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
    }
    /** Android 10 y 11: para buscar con la app cerrada hace falta «Permitir todo el tiempo». */
    fun faltaFondo(c: Context): Boolean = Build.VERSION.SDK_INT in 29..30 && Datos.de(c, Rol.RECIBE).isNotEmpty() && c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) != PackageManager.PERMISSION_GRANTED
    fun bluetooth(c: Context): Boolean = faltan(c).none { it != Manifest.permission.POST_NOTIFICATIONS }
}

/** Quien paga busca a los otros teléfonos por Bluetooth también con la app cerrada: Android la despierta al detectarlos. */
@SuppressLint("MissingPermission")
object Escaneo {
    const val DETECTADO = "bitacora.app.DETECTADO"
    const val REARMAR = "bitacora.app.REARMAR"
    private const val PAUSA_BIEN = 10 * 60_000L
    private const val PAUSA_MAL = 2 * 60_000L

    private fun alDetectar(c: Context) = PendingIntent.getBroadcast(c, 1, Intent(c, Receptor::class.java).setAction(DETECTADO), PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0))
    private fun alRearmar(c: Context) = PendingIntent.getBroadcast(c, 2, Intent(c, Receptor::class.java).setAction(REARMAR), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun escaner(c: Context): BluetoothLeScanner? = c.getSystemService(BluetoothManager::class.java)?.adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner
    private fun buscados(c: Context) = Datos.de(c, Rol.RECIBE).filter { it.nodo.vinculado && it.casa?.bluetooth != false && System.currentTimeMillis() >= it.p.getLong("pausa", 0) }

    fun armar(c: Context) {
        try {
            val e = escaner(c) ?: return
            try { e.stopScan(alDetectar(c)) } catch (x: RuntimeException) { }
            if (!Permisos.bluetooth(c)) return
            val filtros = buscados(c).mapNotNull { v -> v.nodo.llaves?.let { ScanFilter.Builder().setServiceUuid(ParcelUuid(it.servicioBt)).build() } }
            if (filtros.isNotEmpty()) e.startScan(filtros, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_POWER).build(), alDetectar(c))
        } catch (x: RuntimeException) { }
    }

    fun deQuien(c: Context, r: ScanResult): Vinculo? = r.scanRecord?.serviceUuids?.map { it.uuid }?.let { u -> Datos.de(c, Rol.RECIBE).find { it.nodo.llaves?.servicioBt in u } }

    /** Después de un encuentro se deja de buscar un rato a esa persona, para no despertar el teléfono a cada momento. */
    fun pausar(c: Context, v: Vinculo, bien: Boolean) {
        val ms = if (bien) PAUSA_BIEN else PAUSA_MAL; v.p.edit().putLong("pausa", System.currentTimeMillis() + ms).commit(); armar(c)
        c.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + ms, alRearmar(c))
    }
}

/** Avisos del sistema: «apareció el otro teléfono», «hora de volver a buscar» y «el teléfono se reinició». */
class Receptor : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val ap = c.applicationContext; val p = goAsync()
        thread(name = "receptor") {
            try {
                when (i.action) {
                    Escaneo.DETECTADO -> {
                        @Suppress("DEPRECATION")
                        val r = i.getParcelableArrayListExtra<ScanResult>(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT)?.firstOrNull(); val v = r?.let { Escaneo.deQuien(ap, it) }
                        if (v != null && Encuentro.ocupado.compareAndSet(false, true)) try { Encuentro.porBluetooth(ap, v, r.device) } finally { Encuentro.ocupado.set(false) }
                    }
                    Escaneo.REARMAR -> Escaneo.armar(ap)
                    Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                        Escaneo.armar(ap); Tarea.programar(ap); Datos.vinculos(ap).find { it.trabajando }?.let { Jornada.actualizar(ap, it) }
                    }
                }
            } catch (e: RuntimeException) { } finally { p.finish() }
        }
    }
}

/** Lo que hace el teléfono de quien paga cuando tiene cerca al otro. */
object Encuentro {
    val ocupado = AtomicBoolean(false)

    private fun atender(c: Context, v: Vinculo, claro: ByteArray, por: String): ByteArray { Sincro.llego(c, v, claro, por); return Sincro.mensaje(c, v) }

    fun porBluetooth(c: Context, v: Vinculo, d: BluetoothDevice) {
        val k = v.nodo.llaves ?: return
        val despierto = c.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bitacora:encuentro").apply { acquire(45_000) }
        try {
            // La WiFi primero: es más rápida y no molesta al Bluetooth.
            val bien = porWifi(c, v) || Central.pedir(c, k, d, 20_000) { atender(c, v, it, "Bluetooth") }
            Escaneo.pausar(c, v, bien)
        } finally { if (despierto.isHeld) despierto.release() }
    }

    /** Devuelve si encontró al otro teléfono en la WiFi y se pasaron los datos. */
    @Synchronized fun porWifi(c: Context, v: Vinculo): Boolean {
        val k = v.nodo.llaves ?: return false; if (v.casa?.wifi == false) return false
        val red = Red.wifi(c) ?: return false; val destino = Nsd.buscar(c, k.nombreLan, 5_000) ?: return false
        return ClienteLan.pedir(k, destino, 5_000, { red.bindSocket(it) }) { atender(c, v, it, "la WiFi de la casa") } != null
    }
}

/** Cada 15 minutos, también con la app cerrada y después de reiniciar: vuelve a buscar por los caminos que correspondan. */
class Tarea : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        thread(name = "tarea") { try { correr(applicationContext) } catch (e: RuntimeException) { } finally { jobFinished(p, false) } }
        return true
    }
    override fun onStopJob(p: JobParameters): Boolean = false

    companion object {
        private const val ID = 7
        fun programar(c: Context) {
            val js = c.getSystemService(JobScheduler::class.java) ?: return
            if (Datos.vinculos(c).none { it.nodo.vinculado || it.rol == Rol.RECIBE }) { js.cancel(ID); return }
            if (js.allPendingJobs.none { it.id == ID }) js.schedule(JobInfo.Builder(ID, ComponentName(c, Tarea::class.java)).setPeriodic(15 * 60_000L).setPersisted(true).build())
        }

        /** Si hoy puede haber algo nuevo: está trabajando, o es un día habitual y todavía no se supo que terminó. */
        fun seEspera(v: Vinculo): Boolean {
            val hoy = Reloj.hoy(); val d = v.nodo.libro.vigente(hoy)
            return if (d != null) !bitacora.calculo.Calculo.completo(d) else v.casa?.let { k -> java.time.LocalDate.parse(hoy).dayOfWeek.value in k.habituales && Reloj.hora() >= k.llegada } ?: false
        }

        fun correr(c: Context) {
            val ahora = System.currentTimeMillis(); Escaneo.armar(c)
            val l = Datos.vinculos(c).filter { it.nodo.vinculado }
            for (v in l) {
                val recibe = v.rol == Rol.RECIBE; val espera = recibe && seEspera(v)
                if (recibe) Encuentro.porWifi(c, v)
                // El buzón se lee seguido solo cuando se espera algo; si no, cada hora, y cada tres quien trabaja.
                if (ahora - v.p.getLong("buzonT", 0) > (if (espera) 14 else if (recibe) 55 else 175) * 60_000L) { v.p.edit().putLong("buzonT", ahora).apply(); Buzones.leer(c, v) }
                if (v.nodo.pendiente && Jornada.activa != v.id) Buzones.dejar(c, v)
            }
            if (l.any { it.rol == Rol.RECIBE } ) Red.refrescar()
            Actualizador.revisar(c)
            // Lo directo va al final porque puede esperar su turno hasta tres minutos.
            l.firstOrNull { it.rol == Rol.RECIBE && seEspera(it) && ahora - it.nodo.estado.recibido > 60 * 60_000L && ahora - it.p.getLong("directoT", 0) > 55 * 60_000L }
                ?.let { it.p.edit().putLong("directoT", ahora).apply(); Internet.probar(c, it) }
        }
    }
}
