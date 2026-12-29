package bitacora.prueba

import android.app.Notification
import android.app.NotificationChannel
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
import bitacora.nucleo.Camino
import bitacora.nucleo.Intento
import bitacora.nucleo.Paquete
import bitacora.nucleo.Rol
import bitacora.nucleo.ServidorLan
import java.io.IOException
import kotlin.concurrent.thread

/**
 * La jornada del teléfono que envía. Mientras dura hay un aviso fijo, «Estás trabajando», con el
 * botón «Me voy», y el teléfono se anuncia por Bluetooth y por la WiFi para que el otro lo encuentre.
 */
class Jornada : Service() {
    private val h = Handler(Looper.getMainLooper())
    private var periferico: Periferico? = null
    private var lan: ServidorLan? = null
    private var nsd: NsdManager.RegistrationListener? = null
    private var activa = false
    private var oyeBluetooth = false

    private val terminar = Runnable { cerrar() }
    private val tope = Runnable { if (Estado.trabajando(this)) { Estado.avisar(this, "La jornada se cerró sola después de $TOPE_HORAS horas"); meVoy() } }
    private val refrescarIp = object : Runnable {
        override fun run() { thread(name = "ip") { try { Red.refrescarIp4(applicationContext) } catch (e: RuntimeException) { } }; h.postDelayed(this, 10 * 60_000L) }
    }
    private val alCambiarBluetooth = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                BluetoothAdapter.STATE_ON -> thread(name = "bt") { iniciarBluetooth() }
                BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> { periferico?.parar(); periferico = null }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            LLEGUE -> {
                h.removeCallbacks(terminar)
                if (activa) Estado.medirBateria(this, "con", "termina") // volvió a entrar antes de que se cerrara la anterior
                Estado.llegue(this)
                if (!alFrente()) { Estado.meFui(this); stopSelf(); return START_NOT_STICKY }
                Estado.medirBateria(this, "con", "empieza")
                arrancar()
            }
            ME_VOY -> { if (!alFrente()) { stopSelf(); return START_NOT_STICKY }; meVoy() }
            else -> { // el sistema reinició el servicio
                if (!Estado.trabajando(this) || !alFrente()) { stopSelf(); return START_NOT_STICKY }
                arrancar()
            }
        }
        return START_STICKY
    }

    /** Android exige mostrar el aviso enseguida. Devuelve false si no lo permitió. */
    private fun alFrente(): Boolean = try {
        val n = aviso()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) else startForeground(1, n)
        true
    } catch (e: RuntimeException) {
        Estado.avisar(this, "El teléfono no dejó mostrar el aviso fijo: ${e.javaClass.simpleName}"); false
    }

    private fun arrancar() {
        h.removeCallbacks(tope); h.postDelayed(tope, TOPE_HORAS * 3_600_000L)
        if (activa) return
        activa = true
        h.post(refrescarIp)
        val filtro = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(alCambiarBluetooth, filtro, Context.RECEIVER_NOT_EXPORTED) else registerReceiver(alCambiarBluetooth, filtro)
        oyeBluetooth = true
        thread(name = "caminos") {
            val v = Estado.vinculo(this) ?: return@thread
            try {
                val s = ServidorLan(v, 0, ::paquete) { acuse(Camino.WIFI, it) }
                lan = s; nsd = Nsd.anunciar(this, v.nombreLan, s.puerto)
            } catch (e: IOException) { Estado.avisar(this, "No se pudo abrir la conexión para la WiFi") }
            iniciarBluetooth()
        }
    }

    @Synchronized private fun iniciarBluetooth() {
        if (!activa || periferico != null) return
        val v = Estado.vinculo(this) ?: return
        val p = Periferico(this, v, ::paquete) { acuse(Camino.BLUETOOTH, it) }
        val error = p.iniciar()
        if (error == null) periferico = p else Estado.avisar(this, "Bluetooth: $error")
    }

    private fun paquete(): ByteArray =
        Paquete(Estado.jornada(this), System.currentTimeMillis(), Estado.trabajando(this), Red.paraGuardar(this), Red.tipo(this)).bytes()

    /** El otro teléfono confirmó que recibió. De paso deja sus direcciones para la prueba de internet directo. */
    private fun acuse(camino: Camino, b: ByteArray) {
        Paquete.de(b)?.let { Estado.guardadas(this, it.dirs) }
        Estado.acuse(this)
        Estado.anotar(this, Intento(System.currentTimeMillis(), camino, true, jornada = Estado.jornada(this), detalle = "el otro teléfono confirmó que lo recibió"))
    }

    private fun meVoy() {
        if (!Estado.trabajando(this)) { if (!activa) cerrar(); return }
        Estado.meFui(this)
        alFrente() // actualiza el texto del aviso
        val jornada = Estado.jornada(this)
        if (Estado.buzon(this) == true) thread(name = "salida") { try { Buzones.salida(applicationContext, jornada) } catch (e: RuntimeException) { } }
        // Sigue un rato más, para que el otro teléfono alcance a enterarse por Bluetooth, WiFi o internet.
        h.removeCallbacks(terminar); h.postDelayed(terminar, 5 * 60_000L)
    }

    private fun cerrar() {
        if (activa) Estado.medirBateria(this, "con", "termina")
        parar()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun parar() {
        activa = false
        h.removeCallbacks(terminar); h.removeCallbacks(tope); h.removeCallbacks(refrescarIp)
        if (oyeBluetooth) { try { unregisterReceiver(alCambiarBluetooth) } catch (e: RuntimeException) { }; oyeBluetooth = false }
        periferico?.parar(); periferico = null
        Nsd.quitar(this, nsd); nsd = null
        try { lan?.close() } catch (e: IOException) { }; lan = null
    }

    override fun onDestroy() { parar(); super.onDestroy() }

    private fun aviso(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL, "Jornada", NotificationManager.IMPORTANCE_LOW))
        val abrir = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val trabajando = Estado.trabajando(this)
        val n = Notification.Builder(this, CANAL).setSmallIcon(R.drawable.ic_aviso).setOngoing(true).setContentIntent(abrir).setOnlyAlertOnce(true)
            .setContentTitle(if (trabajando) "Estás trabajando" else "Te fuiste")
            .setContentText(if (trabajando) "Llegaste a las ${Estado.hora(Estado.llegada(this))}. Cuando te vayas, tocá «Me voy»." else "Se están terminando de pasar los datos. Este aviso se va solo.")
        if (trabajando) {
            val irme = PendingIntent.getForegroundService(this, 1, Intent(this, Jornada::class.java).setAction(ME_VOY), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            n.addAction(Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_aviso), "Me voy", irme).build())
        }
        return n.build()
    }

    companion object {
        const val LLEGUE = "bitacora.prueba.LLEGUE"
        const val ME_VOY = "bitacora.prueba.ME_VOY"
        private const val CANAL = "jornada"
        private const val TOPE_HORAS = 14

        fun mandar(c: Context, accion: String) { c.startForegroundService(Intent(c, Jornada::class.java).setAction(accion)) }
    }
}
