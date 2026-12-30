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
 * teléfono se anuncia por Bluetooth y por la WiFi para que el otro lo encuentre. Después de «Me voy»
 * sigue unos minutos para terminar de pasar los datos, y lo que nadie vino a buscar queda en el buzón.
 */
class Jornada : Service() {
    private val h = Handler(Looper.getMainLooper())
    private var v: Vinculo? = null
    private var periferico: Periferico? = null
    private var lan: ServidorLan? = null
    private var nsd: NsdManager.RegistrationListener? = null
    @Volatile private var viva = false
    /** Cambia en cada arranque: el hilo de una jornada anterior se da cuenta de que ya no es el suyo. */
    @Volatile private var turno = 0
    private var motivo = ""
    private var oye = false

    private val terminar = Runnable { cerrar() }
    /** «Me voy» se tocó muy tarde: no se anota esa hora, se pregunta. */
    private var preguntar = false
    /** Cada tanto se mira si la jornada sigue: después de medianoche, o si quedó sin salida, el aviso no puede decir cualquier cosa. */
    private val vigilar = object : Runnable { override fun run() { if (v?.adentro == true) { mostrar(aviso()); h.postDelayed(this, CADA) } else cerrar() } }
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
        val id = intent?.getStringExtra("v"); val x = if (id != null) Datos.conId(this, id) else Datos.vinculos(this).find { it.adentro }
        if (x == null) {
            // Un aviso viejo de una casa que ya no está. Android cierra la app si no se muestra uno igual, aunque sea por un instante.
            if (v == null) { alFrente(); cerrar() } else alFrente()
            return START_NOT_STICKY
        }
        if (v != null && v !== x) parar()
        v = x; preguntar = false; motivo = ""
        if (intent?.action == ME_VOY && x.adentro) {
            if (x.demasiado(entrada(x))) preguntar = true
            else try { synchronized(x.nodo) { if (x.trabajando) x.cuaderno.salir(Reloj.hoy(), Reloj.hora(), Reloj.ms()) else x.cuaderno.salirDeAnoche(Reloj.hoy(), Reloj.hora(), Reloj.hora(), Reloj.ms()) } } catch (e: NoSePuede) { motivo = e.message ?: "" }
        }
        if (!alFrente()) { stopSelf(); return START_NOT_STICKY }
        h.removeCallbacks(terminar); h.removeCallbacks(recordar); h.removeCallbacks(vigilar)
        if (x.adentro) {
            if (x.trabajando) h.postDelayed(recordar, maxOf(60_000L, (bitacora.calculo.Calculo.minutos(entrada(x)) + x.duracionHabitual() + 30 - Reloj.minutos()) * 60_000L))
            h.postDelayed(vigilar, CADA)
        } else { h.postDelayed(terminar, DESPUES); Sincro.cambio(this, x) }
        arrancar(x)
        return START_STICKY
    }

    /** Android exige mostrar el aviso enseguida. Devuelve false si no lo permitió: se puede anotar igual, sin aviso. */
    private fun alFrente(): Boolean = try {
        Avisos.canales(this); val n = aviso()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) else startForeground(1, n); true
    } catch (e: RuntimeException) { false }

    private fun entrada(x: Vinculo): String = (x.nodo.libro.vigente(Reloj.hoy()) ?: x.cuaderno.deAnoche(Reloj.hoy(), Reloj.hora()))!!.tramos.last().entra

    private fun arrancar(x: Vinculo) {
        if (viva) return
        viva = true; val mio = ++turno; activa = x.id; enMarcha = this
        val filtro = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(alCambiarBluetooth, filtro, Context.RECEIVER_NOT_EXPORTED) else registerReceiver(alCambiarBluetooth, filtro)
        oye = true
        thread(name = "caminos") {
            caminos()
        }
        // Ya se fue y nadie lo vino a buscar por la WiFi ni por Bluetooth: al buzón. Si no hay internet, insiste.
        thread(name = "buzon") {
            while (viva && turno == mio) {
                try { Thread.sleep(vuelta) } catch (e: InterruptedException) { return@thread }
                try { if (viva && turno == mio && !x.adentro && x.nodo.pendiente) Buzones.dejar(this, x) } catch (e: Exception) { }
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
        h.removeCallbacks(terminar); h.removeCallbacks(recordar); h.removeCallbacks(vigilar)
        if (oye) { try { unregisterReceiver(alCambiarBluetooth) } catch (e: RuntimeException) { }; oye = false }
        synchronized(this) { periferico?.parar(); periferico = null; sinWifi() }
    }
    override fun onDestroy() { parar(); super.onDestroy() }

    private fun mostrar(n: Notification) = getSystemService(NotificationManager::class.java).notify(1, n)

    private fun aviso(pregunta: Boolean = false): Notification {
        val x = v ?: return Notification.Builder(this, Avisos.JORNADA).setSmallIcon(R.drawable.ic_aviso).setContentTitle("Bitácora de horas").build()
        val trabajando = x.adentro; val tarde = trabajando && preguntar; val desde = if (trabajando) (if (x.trabajando) "" else "ayer ") + "a las ${entrada(x)}" else ""
        val n = Notification.Builder(this, Avisos.JORNADA).setSmallIcon(R.drawable.ic_aviso).setOngoing(true).setContentIntent(Avisos.abrir(this, x)).setOnlyAlertOnce(!pregunta && !tarde)
            .setContentTitle(if (!trabajando) "Te fuiste" else if (tarde) "¿A qué hora te fuiste?" else if (pregunta) "¿Ya te fuiste?" else "Estás trabajando")
            .setContentText(if (motivo.isNotEmpty()) motivo else if (tarde) "Llegaste $desde. Tocá acá para contestar." else if (trabajando) "Llegaste $desde. Cuando te vayas, tocá «Me voy»." else if (x.nodo.pendiente && x.nodo.vinculado && !x.nodo.usaBuzon) "Tus horas quedaron guardadas. Pasan solas cuando los dos teléfonos estén cerca." else "Se están terminando de pasar los datos. Este aviso se va solo.")
        if (trabajando && !tarde) n.addAction(Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_aviso), "Me voy",
            PendingIntent.getForegroundService(this, 1, intento(this, x, ME_VOY), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build())
        return n.build()
    }

    companion object {
        private const val ME_VOY = "bitacora.app.ME_VOY"
        /** Cada cuánto se mira si quedó algo para el buzón. Es también lo que se les da a la WiFi y al Bluetooth. Se cambia solo en las pruebas. */
        @Volatile internal var vuelta = 30_000L
        private const val DESPUES = 7 * 60_000L
        private const val CADA = 15 * 60_000L
        /** El vínculo cuya jornada está en marcha en este momento, o vacío. */
        @Volatile var activa = ""
        @SuppressLint("StaticFieldLeak") // se vacía al terminar la jornada
        @Volatile private var enMarcha: Jornada? = null
        /** Cambió algo del vínculo, o el otro teléfono confirmó: puede haber caminos que prender o apagar, o un anuncio que cambiar. */
        fun revisar(v: Vinculo) { enMarcha?.takeIf { it.v === v }?.let { thread(name = "caminos") { try { it.caminos() } catch (e: Exception) { } } } }

        /** Se dejó de usar esa casa: el aviso se va con ella. */
        fun soltar(v: Vinculo) { enMarcha?.takeIf { it.v === v }?.cerrar() }

        private fun intento(c: Context, v: Vinculo, accion: String?) = Intent(c, Jornada::class.java).setAction(accion).putExtra("v", v.id)
        /** Pone el aviso al día con lo anotado: lo muestra al llegar, lo cambia al irse. */
        fun actualizar(c: Context, v: Vinculo) {
            if (!v.adentro && activa != v.id) return
            try { c.startForegroundService(intento(c, v, null)) } catch (e: RuntimeException) { }
        }
    }
}
