package bitacora.app

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.net.nsd.NsdManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import bitacora.calculo.NoSePuede
import bitacora.nucleo.ServidorLan
import bitacora.nucleo.puertoLan
import java.io.IOException
import kotlin.concurrent.thread

/**
 * Mientras se trabaja hay un aviso fijo, «Estás trabajando», con el botón «Me voy». Con ese aviso el
 * teléfono se anuncia por Bluetooth y por la WiFi para que el otro lo encuentre, e intenta la conexión
 * directa si hay algo sin entregar. Después de «Me voy» sigue unos minutos para terminar de pasar los datos.
 */
class Jornada : Service() {
    private val h = Handler(Looper.getMainLooper())
    private var v: Vinculo? = null
    private var periferico: Periferico? = null
    private var lan: ServidorLan? = null
    private var nsd: NsdManager.RegistrationListener? = null
    @Volatile private var viva = false
    private var oye = false

    private val terminar = Runnable { cerrar() }
    private val recordar = Runnable { if (v?.trabajando == true && Datos.marca(this, "recordar")) mostrar(aviso(pregunta = true)) }
    private val alCambiarBluetooth = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                BluetoothAdapter.STATE_ON -> thread { bluetooth() }
                BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> { periferico?.parar(); periferico = null }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val x = Datos.conId(this, intent?.getStringExtra("v")) ?: Datos.vinculos(this).find { it.trabajando }
        if (x == null) { stopSelf(); return START_NOT_STICKY }
        if (v != null && v !== x) parar()
        v = x
        if (intent?.action == ME_VOY && x.trabajando) try { x.cuaderno.salir(Reloj.hoy(), Reloj.hora(), Reloj.ms()) } catch (e: NoSePuede) { }
        if (!alFrente()) { stopSelf(); return START_NOT_STICKY }
        h.removeCallbacks(terminar); h.removeCallbacks(recordar)
        if (x.trabajando) {
            val entra = bitacora.calculo.Calculo.minutos(x.nodo.libro.vigente(Reloj.hoy())!!.tramos.last().entra)
            h.postDelayed(recordar, maxOf(60_000L, (entra + x.duracionHabitual() + 30 - Reloj.minutos()) * 60_000L))
        } else { h.postDelayed(terminar, DESPUES); Sincro.cambio(this, x) }
        arrancar(x)
        return START_STICKY
    }

    /** Android exige mostrar el aviso enseguida. Devuelve false si no lo permitió: se puede anotar igual, sin aviso. */
    private fun alFrente(): Boolean = try {
        Avisos.canales(this); val n = aviso()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) else startForeground(1, n); true
    } catch (e: RuntimeException) { false }

    private fun arrancar(x: Vinculo) {
        if (viva) return
        viva = true; activa = x.id; enMarcha = this
        val filtro = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(alCambiarBluetooth, filtro, Context.RECEIVER_NOT_EXPORTED) else registerReceiver(alCambiarBluetooth, filtro)
        oye = true
        thread(name = "caminos") {
            caminos()
        }
        thread(name = "directo") {
            var vuelta = 0
            while (viva) {
                try {
                    if (x.nodo.vinculado && x.casa?.directo != false && vuelta++ % 10 == 0) Red.refrescar()
                    if (!(x.nodo.pendiente && Internet.probar(this, x) { viva })) Thread.sleep(30_000)
                    // Ya se fue y el camino directo no alcanzó: al buzón, sin esperar más.
                    if (viva && !x.trabajando && x.nodo.pendiente) Buzones.dejar(this, x)
                } catch (e: InterruptedException) { return@thread } catch (e: RuntimeException) { try { Thread.sleep(30_000) } catch (i: InterruptedException) { return@thread } }
            }
        }
    }

    /** Prende y apaga cada camino según los ajustes, que pueden cambiar en plena jornada, y pone al día el anuncio. */
    @Synchronized private fun caminos() {
        val x = v ?: return; val llaves = x.nodo.llaves ?: return; if (!viva) return
        // Por la WiFi se atiende siempre, aunque ese camino esté apagado: quien paga decide si llama, y si lo vuelve a prender este teléfono se entera.
        if (lan == null) try { val s = ServidorLan(llaves, llaves.puertoLan, { Sincro.mensaje(this, x) }) { Sincro.llego(this, x, it, "la WiFi de la casa") }; lan = s; nsd = Nsd.anunciar(this, llaves.nombreLan, s.puerto) } catch (e: IOException) { }
        if (x.casa?.bluetooth == false) { periferico?.parar(); periferico = null } else bluetooth()
        periferico?.revisar()
    }
    private fun sinWifi() { Nsd.quitar(this, nsd); nsd = null; try { lan?.close() } catch (e: IOException) { }; lan = null }

    @Synchronized private fun bluetooth() {
        val x = v ?: return; val llaves = x.nodo.llaves ?: return
        if (!viva || periferico != null || x.casa?.bluetooth == false) return
        val p = Periferico(this, llaves, { x.nodo.pendiente }, { Sincro.mensaje(this, x) }) { Sincro.llego(this, x, it, "Bluetooth") }
        if (p.iniciar()) periferico = p
    }

    private fun cerrar() { parar(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
    private fun parar() {
        viva = false; activa = ""; enMarcha = null
        h.removeCallbacks(terminar); h.removeCallbacks(recordar)
        if (oye) { try { unregisterReceiver(alCambiarBluetooth) } catch (e: RuntimeException) { }; oye = false }
        synchronized(this) { periferico?.parar(); periferico = null; sinWifi() }
    }
    override fun onDestroy() { parar(); super.onDestroy() }

    private fun mostrar(n: Notification) = getSystemService(NotificationManager::class.java).notify(1, n)

    private fun aviso(pregunta: Boolean = false): Notification {
        val x = v!!; val trabajando = x.trabajando
        val n = Notification.Builder(this, Avisos.JORNADA).setSmallIcon(R.drawable.ic_aviso).setOngoing(true).setContentIntent(Avisos.abrir(this, x)).setOnlyAlertOnce(!pregunta)
            .setContentTitle(if (!trabajando) "Te fuiste" else if (pregunta) "¿Ya te fuiste?" else "Estás trabajando")
            .setContentText(if (trabajando) "Llegaste a las ${x.nodo.libro.vigente(Reloj.hoy())!!.tramos.last().entra}. Cuando te vayas, tocá «Me voy»." else "Se están terminando de pasar los datos. Este aviso se va solo.")
        if (trabajando) n.addAction(Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_aviso), "Me voy",
            PendingIntent.getForegroundService(this, 1, intento(this, x, ME_VOY), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build())
        return n.build()
    }

    companion object {
        private const val ME_VOY = "bitacora.app.ME_VOY"
        private const val DESPUES = 7 * 60_000L
        /** El vínculo cuya jornada está en marcha en este momento, o vacío. */
        @Volatile var activa = ""
        @SuppressLint("StaticFieldLeak") // se vacía al terminar la jornada
        @Volatile private var enMarcha: Jornada? = null
        /** Cambió algo del vínculo, o el otro teléfono confirmó: puede haber caminos que prender o apagar, o un anuncio que cambiar. */
        fun revisar(v: Vinculo) { enMarcha?.takeIf { it.v === v }?.let { thread(name = "caminos") { try { it.caminos() } catch (e: RuntimeException) { } } } }

        private fun intento(c: Context, v: Vinculo, accion: String?) = Intent(c, Jornada::class.java).setAction(accion).putExtra("v", v.id)
        /** Pone el aviso al día con lo anotado: lo muestra al llegar, lo cambia al irse. */
        fun actualizar(c: Context, v: Vinculo) {
            if (!v.trabajando && activa != v.id) return
            if (!Permisos.bluetooth(c) && Build.VERSION.SDK_INT >= 34) return // sin ese permiso Android 14 no permite este aviso
            try { c.startForegroundService(intento(c, v, null)) } catch (e: RuntimeException) { }
        }
    }
}
