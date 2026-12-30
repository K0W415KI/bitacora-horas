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
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

object Permisos {
    /** Los que hacen falta para que los datos pasen solos y todavía no están dados. */
    fun faltan(c: Context): List<String> {
        val l = LinkedHashSet<String>(); val recibe = Datos.de(c, Rol.RECIBE).isNotEmpty(); val envia = Datos.de(c, Rol.ENVIA).isNotEmpty()
        if (!recibe && !envia && Datos.vinculos(c).isNotEmpty()) return emptyList() // quien solo mira no necesita ninguno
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
    /** Aunque ninguno tenga nada nuevo, cada tanto se encuentran igual: así se pasan las direcciones para internet directo. */
    private const val SIN_NOVEDAD = 60 * 60_000L

    private fun alDetectar(c: Context) = PendingIntent.getBroadcast(c, 1, Intent(c, Receptor::class.java).setAction(DETECTADO), PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0))
    private fun alRearmar(c: Context) = PendingIntent.getBroadcast(c, 2, Intent(c, Receptor::class.java).setAction(REARMAR), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun escaner(c: Context): BluetoothLeScanner? = c.getSystemService(BluetoothManager::class.java)?.adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner
    /**
     * Qué anuncios se esperan. El de «tengo algo nuevo», siempre, salvo un rato después de una falla. El otro
     * hace falta solo si hay algo para darle, o si pasó mucho desde el último encuentro.
     */
    internal fun buscados(c: Context): List<java.util.UUID> = System.currentTimeMillis().let { t -> Datos.de(c, Rol.RECIBE).filter { it.nodo.vinculado && it.casa?.bluetooth != false }.flatMap { v ->
        val k = v.nodo.llaves
        listOfNotNull(k?.takeIf { t >= v.p.getLong("falla", 0) }?.let { anuncioBt(it, true) }, k?.takeIf { t >= maxOf(v.p.getLong("falla", 0), v.p.getLong("pausa", 0)) && (v.nodo.pendiente || t - v.nodo.estado.recibido > SIN_NOVEDAD) }?.let { anuncioBt(it, false) })
    } }

    fun armar(c: Context) {
        try {
            val e = escaner(c) ?: return
            try { e.stopScan(alDetectar(c)) } catch (x: RuntimeException) { }
            if (!Permisos.bluetooth(c)) return
            val filtros = buscados(c).map { ScanFilter.Builder().setServiceUuid(ParcelUuid(it)).build() }
            if (filtros.isNotEmpty()) e.startScan(filtros, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_POWER).build(), alDetectar(c))
        } catch (x: RuntimeException) { }
    }

    fun deQuien(c: Context, r: ScanResult): Vinculo? = r.scanRecord?.serviceUuids?.map { it.uuid }?.let { u -> Datos.de(c, Rol.RECIBE).find { it.nodo.llaves?.let { k -> anuncioBt(k, true) in u || anuncioBt(k, false) in u } == true } }

    /**
     * Después de un encuentro se deja un rato de buscar a esa persona si no tiene nada nuevo. Lo nuevo se sigue
     * esperando, para no perder un «Me voy». Dos encuentros casi seguidos cuentan como falla: el otro no se entera de que ya llegó.
     */
    fun pausar(c: Context, v: Vinculo, bien: Boolean) {
        val t = System.currentTimeMillis(); val seguidos = t - v.p.getLong("encuentroT", 0) < 30_000; val ms = if (bien && !seguidos) PAUSA_BIEN else PAUSA_MAL
        v.p.edit().putLong("pausa", t + ms).putLong("falla", if (bien && !seguidos) 0 else t + ms).putLong("encuentroT", if (bien) t else 0).commit(); armar(c)
        c.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + ms, alRearmar(c))
    }
    /** La persona abrió la app: se busca ya, sin esperar que termine ninguna pausa. */
    fun sinPausa(c: Context) = Datos.de(c, Rol.RECIBE).forEach { it.p.edit().remove("pausa").remove("falla").commit() }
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
                        val r = i.getParcelableArrayListExtra<ScanResult>(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT)?.maxByOrNull { it.timestampNanos }; val v = r?.let { Escaneo.deQuien(ap, it) }
                        // Android entrega en fila lo que detectó mientras duraba el encuentro anterior: eso ya se atendió.
                        if (v != null && r.timestampNanos > Encuentro.fin && Encuentro.ocupado.compareAndSet(false, true)) try { Encuentro.porBluetooth(ap, v, r.device) } finally { Encuentro.ocupado.set(false) }
                    }
                    Escaneo.REARMAR -> Escaneo.armar(ap)
                    Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                        if (i.action == Intent.ACTION_MY_PACKAGE_REPLACED) Avisos.version(ap, "La app se actualizó", "Ya tenés la versión ${Version.actual(ap)}. Tocá para abrirla.", false)
                        Escaneo.armar(ap); Tarea.programar(ap); Datos.vinculos(ap).find { it.adentro }?.let { Jornada.actualizar(ap, it) }
                    }
                }
            } catch (e: Exception) { } finally { p.finish() }
        }
    }
}

/** Lo que hace el teléfono de quien paga cuando tiene cerca al otro. */
object Encuentro {
    val ocupado = AtomicBoolean(false)
    /** Cuándo terminó el último encuentro por Bluetooth, en el reloj de encendido. */
    @Volatile var fin = 0L

    private fun atender(c: Context, v: Vinculo, claro: ByteArray, por: String): ByteArray { Sincro.llego(c, v, claro, por); return Sincro.mensaje(c, v) }

    fun porBluetooth(c: Context, v: Vinculo, d: BluetoothDevice) {
        val k = v.nodo.llaves ?: return
        val despierto = c.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bitacora:encuentro").apply { acquire(45_000) }
        try {
            // La WiFi primero, si ya se sabe dónde está: es más rápida. Buscarlo en la red demoraría al Bluetooth, que ya lo tiene enfrente.
            var version = 0
            val bien = porWifi(c, v, buscar = false) || Central.pedir(c, k, d, 20_000, { v.nodo.cambiar { e -> if (e.pide) e else e.copy(otroVersion = version) } }) { version = v.casa?.v ?: 0; atender(c, v, it, "Bluetooth") }
            fin = SystemClock.elapsedRealtimeNanos(); Escaneo.pausar(c, v, bien)
        } finally { if (despierto.isHeld) despierto.release() }
    }

    /**
     * Devuelve si encontró al otro teléfono en la WiFi y se pasaron los datos. Primero lo llama donde estaba la
     * última vez: es más rápido, y con la pantalla apagada muchos teléfonos no oyen la búsqueda.
     */
    @Synchronized fun porWifi(c: Context, v: Vinculo, buscar: Boolean = true): Boolean {
        val k = v.nodo.llaves ?: return false; if (v.casa?.wifi == false) return false
        val red = Red.wifi(c) ?: return false
        fun pedir(d: InetSocketAddress, ms: Int = 5_000) = ClienteLan.pedir(k, d, ms, { red.bindSocket(it) }) { atender(c, v, it, "la WiFi de la casa") } != null
        // Si le dejamos algo nuestro, una segunda vuelta trae la confirmación de que lo recibió.
        fun pasar(d: InetSocketAddress, ms: Int) = pedir(d, ms).also { if (it && v.nodo.pendiente) pedir(d) }
        val antes = v.p.getString("lan", null)?.split(' ')?.let { InetSocketAddress(it[0], it[1].toInt()) }
        if (antes != null && pasar(antes, 2_500)) return true
        if (!buscar) return false
        val hallado = Nsd.buscar(c, k.nombreLan, 5_000) ?: return false
        if (hallado == antes) return false
        return pasar(hallado, 5_000).also { if (it) v.p.edit().putString("lan", "${hallado.address.hostAddress} ${hallado.port}").apply() }
    }
}

/**
 * Cada 15 minutos, también con la app cerrada y después de reiniciar: vuelve a buscar por los caminos que correspondan.
 * Son dos tareas. La que usa la red lo tiene que declarar: desde Android 15, a una que no lo dice se le corta toda
 * conexión con la app cerrada, incluso la WiFi de la casa. La otra corre aunque no haya red, para el Bluetooth.
 */
class Tarea : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        thread(name = "tarea") { try { if (p.jobId == SIN_RED) Escaneo.armar(applicationContext) else correr(applicationContext) } catch (e: Exception) { } finally { jobFinished(p, false) } }
        return true
    }
    override fun onStopJob(p: JobParameters): Boolean = false

    companion object {
        const val ID = 7
        const val SIN_RED = 9
        fun programar(c: Context) {
            val js = c.getSystemService(JobScheduler::class.java) ?: return
            if (Datos.vinculos(c).none { it.nodo.vinculado || it.rol == Rol.RECIBE }) { js.cancel(ID); js.cancel(SIN_RED); return }
            // Se compara la red y no solo el número, para reemplazar la que dejó programada una versión anterior.
            @Suppress("DEPRECATION") fun poner(id: Int, red: Int) { if (js.allPendingJobs.none { it.id == id && it.networkType == red }) js.schedule(JobInfo.Builder(id, ComponentName(c, Tarea::class.java)).setPeriodic(15 * 60_000L).setRequiredNetworkType(red).setPersisted(true).build()) }
            poner(ID, JobInfo.NETWORK_TYPE_ANY); poner(SIN_RED, JobInfo.NETWORK_TYPE_NONE)
        }

        /** Si hoy puede haber algo nuevo: está trabajando, o es un día habitual y todavía no se supo que terminó. */
        fun seEspera(v: Vinculo): Boolean {
            val hoy = Reloj.hoy(); val d = v.nodo.libro.vigente(hoy)
            return if (d != null) !bitacora.calculo.Calculo.completo(d) else v.casa?.let { k -> java.time.LocalDate.parse(hoy).dayOfWeek.value in k.habituales && Reloj.hora() >= k.llegada } ?: false
        }

        fun correr(c: Context) {
            val ahora = System.currentTimeMillis(); Escaneo.armar(c)
            val l = Datos.todos(c).filter { it.nodo.vinculado }
            Sincro.cada(l) { v ->
                val recibe = v.rol == Rol.RECIBE; val espera = recibe && seEspera(v)
                if (recibe && !v.familia) Encuentro.porWifi(c, v)
                // El buzón se lee seguido solo cuando se espera algo; si no, cada hora, y cada tres quien trabaja.
                if (ahora - v.p.getLong("buzonT", 0) > (if (espera) 14 else if (recibe) 55 else 175) * 60_000L) { v.p.edit().putLong("buzonT", ahora).apply(); Buzones.leer(c, v) }
                if (v.debe && Jornada.activa != v.id) Buzones.dejar(c, v)
            }
            if (l.any { it.rol == Rol.RECIBE } ) Red.refrescar()
            Actualizador.revisar(c); Version.revisar(c)
            // Lo directo va al final porque puede esperar su turno hasta tres minutos.
            l.firstOrNull { it.rol == Rol.RECIBE && !it.familia && seEspera(it) && ahora - it.nodo.estado.recibido > 60 * 60_000L && ahora - it.p.getLong("directoT", 0) > 55 * 60_000L }
                ?.let { it.p.edit().putLong("directoT", ahora).apply(); Internet.probar(c, it) }
        }
    }
}
