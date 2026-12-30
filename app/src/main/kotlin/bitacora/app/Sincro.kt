package bitacora.app

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import bitacora.calculo.Textos
import bitacora.enlace.Novedades
import bitacora.nucleo.Rol
import kotlin.concurrent.thread

/** Une los caminos con los datos: qué mandar, qué hacer con lo que llega y cuándo insistir. */
object Sincro {
    /** La app está abierta y a la vista. */
    @Volatile var aLaVista = false
    /** La pantalla se anota acá para volver a pintarse cuando llega algo. */
    @Volatile var alCambiar: (() -> Unit)? = null
    private fun pintar() { Handler(Looper.getMainLooper()).post { alCambiar?.invoke() } }

    /** El mensaje para el otro teléfono, sin cerrar. */
    fun mensaje(c: Context, v: Vinculo): ByteArray = v.nodo.armar(Reloj.hoy(), if (v.familia) emptyList() else Red.dirs(), Servidores.enUso(c))

    /** Llegó algo por un camino, ya abierto. Devuelve las novedades, o null si no servía. */
    fun llego(c: Context, v: Vinculo, claro: ByteArray, por: String): Novedades? {
        val n = v.nodo.recibir(claro, por, Reloj.ms()) ?: return null
        if (n.hay && !v.familia) { contar(c, v, n); compartir(c, v) }
        if (v.rol == Rol.ENVIA && !v.familia) Jornada.revisar(v)
        pintar(); return n
    }

    /** Cambió lo que ve un familiar: se le manda, sin apuro. */
    private fun compartir(c: Context, v: Vinculo) { if (Datos.compartidos(c, v).any { it.nodo.vinculado }) Pendiente.programar(c, 20_000L) }

    private fun contar(c: Context, v: Vinculo, n: Novedades) {
        val casa = v.casa
        if (v.rol == Rol.ENVIA) {
            val antes = n.casaAntes; val ahora = n.casa ?: return
            val hoy = Reloj.hoy(); val va = antes?.valorEn(hoy); val vn = ahora.valorEn(hoy)
            if (va != null && va != vn && ahora.veMonto) {
                v.p.edit().putString("valorNuevo", "Tu hora ahora vale ${Textos.plata(vn, 2)}. Antes valía ${Textos.plata(va, 2)}.").apply()
                Avisos.mostrar(c, v, "valor", "Cambió el valor de tu hora", "Ahora vale ${Textos.plata(vn, 2)}.")
            }
            // Uno programado para más adelante se avisa cuando llega: después ya no cambia nada que lo avise.
            val luego = ahora.proximoValor(hoy)
            if (antes != null && luego != null && ahora.veMonto && luego != antes.proximoValor(hoy)) {
                val t = "Desde el ${luego.desde.substring(8)}/${luego.desde.substring(5, 7)}, tu hora va a valer ${Textos.plata(luego.valor, 2)}."
                v.p.edit().putString("valorNuevo", if (va != vn) "Tu hora ahora vale ${Textos.plata(vn, 2)}. $t" else t).apply()
                Avisos.mostrar(c, v, "valor", "Cambia el valor de tu hora", if (va != vn) "Ahora vale ${Textos.plata(vn, 2)}. $t" else t)
            }
            if (antes != null) (ahora.familia - antes.familia.toSet()).firstOrNull()?.let { Avisos.mostrar(c, v, "familia", "${ahora.paga} comparte con $it", "$it puede ver tus días y horas. No puede cambiar nada.") }
            ahora.preguntas.filter { (f, x) -> antes?.preguntas?.get(f) != x && (v.nodo.estado.respuestas[f] ?: 0) < x }.keys.firstOrNull()?.let { Avisos.mostrar(c, v, "pregunta", "${ahora.paga} pregunta por un día", "¿El ${dicho(it)} está bien?") }
        } else {
            val corregidos = n.fechas.filter { it in (v.cuentas?.porRevisar() ?: emptyList()) }
            if (corregidos.isNotEmpty()) Avisos.mostrar(c, v, "correccion", "${v.otro} corrigió ${if (corregidos.size == 1) "el " + dicho(corregidos[0]) else "${corregidos.size} días"}", "Abrí la app para revisarlo.")
            if (n.respuestas.isNotEmpty()) {
                v.configurar { k -> k.con { copy(vistos = vistos + n.respuestas.mapNotNull { f -> preguntas[f]?.let { f to it } }) } }
                Avisos.mostrar(c, v, "respuesta", "${v.otro} contestó", "El ${dicho(n.respuestas.first())} está bien.")
            }
            if (n.conflicto) Avisos.mostrar(c, v, "conflicto", "Los registros no coinciden", "Lo que llegó de ${casa?.trabaja ?: v.otro} no sigue a lo que ya tenías. Lo tuyo no se cambió.")
        }
    }

    /**
     * Algo cambió en este teléfono. Durante la jornada se le da tiempo a la WiFi, al Bluetooth y a la
     * conexión directa; si el otro no confirma, sale por el buzón.
     */
    fun cambio(c: Context, v: Vinculo) {
        pintar(); compartir(c, v)
        if (!v.nodo.vinculado) return
        if (v.rol == Rol.ENVIA) Jornada.revisar(v) else thread(name = "escaneo") { Escaneo.armar(c) }
        Pendiente.programar(c, if (v.adentro || Jornada.activa == v.id) 10 * 60_000L else 20_000L)
    }

    /** Al abrir la app: buscar lo que haya y mandar lo que falte, sin esperar. */
    fun ahora(c: Context) {
        val ap = c.applicationContext
        thread(name = "sincro") {
            try {
                Escaneo.sinPausa(ap); Escaneo.armar(ap)
                // La dirección de hace un rato puede ser la de otra red: se averigua de nuevo antes de pasarla.
                if (Datos.vinculos(ap).any { it.nodo.vinculado && !it.mira && it.casa?.directo != false }) Red.refrescar()
                cada(Datos.todos(ap).filter { it.nodo.vinculado }) { v ->
                    // Lo de la familia va solo por el buzón: no hace falta que los teléfonos se encuentren.
                    if (v.familia) { if (v.nodo.usaBuzon) { Buzones.leer(ap, v); if (v.debe) Buzones.dejar(ap, v) }; return@cada }
                    val antes = v.nodo.estado.recibido; if (v.rol == Rol.RECIBE) Encuentro.porWifi(ap, v)
                    if (v.nodo.usaBuzon) { Buzones.leer(ap, v); if (v.nodo.pendiente && Jornada.activa != v.id) Buzones.dejar(ap, v) }
                    if (v.rol == Rol.RECIBE && (v.nodo.pendiente || v.nodo.estado.recibido == antes && Tarea.seEspera(v))) Internet.probar(ap, v)
                }
                Pases.revisar(ap); Tarea.programar(ap); Actualizador.revisar(ap)
            } catch (e: Exception) { }
        }
        // Aparte, para que no espere a los caminos.
        thread(name = "version") {
            try { Version.revisar(ap)
            } catch (e: Exception) { }
        }
    }

    /** La falla de una casa o de una persona no puede dejar sin datos a las demás, ni cerrar la app: se la saltea hasta la próxima. */
    fun cada(l: List<Vinculo>, f: (Vinculo) -> Unit) = l.forEach { v -> if (!v.borrado) try { f(v) } catch (e: InterruptedException) { throw e } catch (e: Exception) { } }

    private val mirando = java.util.concurrent.atomic.AtomicBoolean(false)
    /** Con la app a la vista, cada minuto: quien la dejó abierta ve lo nuevo sin tener que salir y volver a entrar. */
    fun seguir(c: Context) {
        val ap = c.applicationContext; if (!mirando.compareAndSet(false, true)) return
        thread(name = "seguir") {
            try { Pases.revisar(ap); cada(Datos.vinculos(ap).filter { it.nodo.vinculado }) { v -> if (v.mira || !(v.rol == Rol.RECIBE && Encuentro.porWifi(ap, v)) && v.nodo.usaBuzon) Buzones.leer(ap, v) } } catch (e: Exception) { } finally { mirando.set(false) }
        }
    }
}

/** Insiste con lo que el otro teléfono todavía no confirmó. Espera a que haya internet y sobrevive a un reinicio. */
class Pendiente : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        thread(name = "pendiente") {
            var falta = false
            try { Datos.todos(applicationContext).filter { it.debe && it.nodo.usaBuzon }.forEach { v -> try { if (!Buzones.dejar(applicationContext, v)) falta = true } catch (e: Exception) { if (!v.borrado) falta = true } } } catch (e: Exception) { falta = true }
            jobFinished(p, falta)
        }
        return true
    }
    override fun onStopJob(p: JobParameters): Boolean = true

    companion object {
        fun programar(c: Context, esperaMs: Long) {
            val js = c.getSystemService(JobScheduler::class.java) ?: return
            try { js.schedule(JobInfo.Builder(8, ComponentName(c, Pendiente::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setMinimumLatency(esperaMs).setPersisted(true).build()) } catch (e: RuntimeException) { }
        }
    }
}
