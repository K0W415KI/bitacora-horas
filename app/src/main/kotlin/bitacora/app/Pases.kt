package bitacora.app

import android.content.Context
import android.util.Base64
import bitacora.enlace.CanalDelPase
import bitacora.enlace.Invitacion
import bitacora.enlace.Pase
import bitacora.nucleo.Buzon
import bitacora.nucleo.Rol
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Vincular a un familiar con un solo escaneo. Quien paga muestra el código y espera; el otro teléfono lo lee y contesta
 * solo por el buzón. La clave del código sirve una vez y vence: una foto vieja no alcanza para entrar.
 */
object Pases {
    /** Desde que se dejó de mostrar el código. */
    const val VIDA = 15 * 60_000L
    /** Lo que sale a internet. Las pruebas lo reemplazan. */
    interface Camino {
        /** Escucha hasta que [recibir] acepte algo, se corte [seguir] o pase [ms]. Devuelve si pudo conectarse. */
        fun escuchar(c: Context, canal: CanalDelPase, ms: Long, seguir: () -> Boolean, recibir: (ByteArray) -> Boolean): Boolean
        fun mandar(c: Context, canal: CanalDelPase, b: ByteArray): Boolean
        fun dejar(c: Context, v: Vinculo): Boolean = Buzones.dejar(c, v, aunqueRepita = true)
        fun leer(c: Context, v: Vinculo): Boolean = Buzones.leer(c, v)
        fun hay(c: Context): Boolean = Red.hay(c)
    }
    val REAL = object : Camino {
        private fun servidores(c: Context) = (Servidores.enUso(c) + Buzon.SERVIDORES).distinct().take(8)
        override fun escuchar(c: Context, canal: CanalDelPase, ms: Long, seguir: () -> Boolean, recibir: (ByteArray) -> Boolean): Boolean {
            val cola = LinkedBlockingQueue<ByteArray>(100); val fin = System.currentTimeMillis() + ms
            return Buzon(canal, Rol.ENVIA, servidores(c)) { cola.offer(it.bytes) }.use { b ->
                if (b.conectar(4000) == 0) return false
                // Primero lo que ya habían dejado; después, la conexión queda abierta y avisa sola.
                val bien = b.leer(System.currentTimeMillis() / 1000 - 2 * 3600, 4000).values.any { it == "ok" }
                do { val x = cola.poll(300, TimeUnit.MILLISECONDS); if (x != null && recibir(x)) return true } while (seguir() && (cola.isNotEmpty() || System.currentTimeMillis() < fin))
                bien
            }
        }
        override fun mandar(c: Context, canal: CanalDelPase, b: ByteArray): Boolean = Buzon(canal, Rol.RECIBE, servidores(c)).use { x -> x.conectar(5000) > 0 && x.publicar(b.copyOf(maxOf(Buzon.TAMANIO, b.size)).also { it.fill(' '.code.toByte(), b.size, it.size) }, 6000, venceEnDias = 1).any { it.ok } }
    }
    @Volatile var camino: Camino = REAL

    private fun clave(v: Vinculo): ByteArray? {
        if (v.borrado || System.currentTimeMillis() - v.p.getLong("paseT", 0) !in 0..VIDA) return null
        return try { v.p.getString("pase", null)?.let { Boveda.actual.abrir(Base64.decode(it, Base64.NO_WRAP)) } } catch (e: java.security.GeneralSecurityException) { null } catch (e: IllegalArgumentException) { null }
    }
    private fun guardar(v: Vinculo, clave: ByteArray) = v.p.edit().putString("pase", Base64.encodeToString(Boveda.actual.cerrar(clave), Base64.NO_WRAP)).putLong("paseT", System.currentTimeMillis()).remove("paseFue").commit()
    private fun gastar(v: Vinculo) = v.p.edit().remove("pase").remove("paseT").remove("paseFue").commit()

    // Quien comparte

    /** El código para el familiar de [s]. Es el mismo mientras no venza ni se use. */
    fun codigo(s: Vinculo): Pase { val k = clave(s) ?: Pase.clave().also { guardar(s, it) }; return Pase(s.nodo.invitacion(s.yo), k, s.otro) }
    /** Con la dirección de descarga adelante: la cámara del teléfono baja la app, y la app lee el resto. */
    fun texto(s: Vinculo): String = "${Version.DESCARGA}#${codigo(s).texto()}"

    /** Contestaron al código de [s]. Solo vale la primera respuesta. */
    @Synchronized fun contestaron(c: Context, s: Vinculo, b: ByteArray): Boolean {
        clave(s) ?: return false; val t = String(b).trim()
        if (Invitacion.de(t) == null || s.nodo.vincular(t, s.yo) != null) return false
        gastar(s); Familia.anotar(c, s); s.alDia(); return true
    }

    /** Mientras se muestra el código. [aviso] dice si hay internet; [listo], que quedó vinculado. Los dos llegan en otro hilo. */
    fun esperar(c: Context, s: Vinculo, seguir: () -> Boolean, aviso: (Boolean) -> Unit, listo: () -> Unit) {
        val ap = c.applicationContext; val canal = CanalDelPase(codigo(s).clave)
        thread(name = "pase") {
            try {
                while (seguir() && !s.borrado) {
                    if (!Sincro.aLaVista) { Thread.sleep(500); continue }
                    s.p.edit().putLong("paseT", System.currentTimeMillis()).apply() // se sigue mostrando: no vence
                    var entro = false; val bien = camino.hay(ap) && camino.escuchar(ap, canal, 25_000, seguir) { b -> contestaron(ap, s, b).also { if (it) entro = true } }
                    if (entro) { listo(); mandarle(ap, s); return@thread }
                    if (!seguir()) return@thread
                    aviso(bien); if (!bien) Thread.sleep(2000)
                }
            } catch (e: Exception) { }
        }
    }
    private fun mandarle(c: Context, s: Vinculo) { if (!s.nodo.usaBuzon || !camino.dejar(c, s)) Pendiente.programar(c, 5_000L) }

    // Quien mira

    /** Se leyó el código [x]: [m] queda vinculado de este lado y le contesta al otro teléfono. Devuelve qué salió mal, o null. */
    fun leido(c: Context, m: Vinculo, x: Pase): String? {
        m.nodo.vincular(x.invitacion.texto(), m.yo)?.let { return it }
        m.otro = x.invitacion.nombre; guardar(m, x.clave); contestar(c, m); return null
    }
    /** Se escaneó, pero los datos no llegaron y el código ya venció. */
    fun vencio(m: Vinculo): Boolean = m.nodo.vinculado && m.nodo.estado.recibido == 0L && m.p.contains("pase") && clave(m) == null

    private val contestando = java.util.Collections.synchronizedSet(HashSet<String>())
    /** Contesta, y mientras la app está a la vista busca seguido hasta que llegan los datos. */
    fun contestar(c: Context, m: Vinculo) {
        val ap = c.applicationContext; if (clave(m) == null || !contestando.add(m.id)) return
        thread(name = "contestar") {
            try {
                val fin = System.currentTimeMillis() + 3 * 60_000L
                while (System.currentTimeMillis() < fin && !m.borrado && m.nodo.estado.recibido == 0L) {
                    responder(ap, m); if (m.p.getBoolean("paseFue", false)) camino.leer(ap, m)
                    if (m.nodo.estado.recibido == 0L) Thread.sleep(2500)
                }
                if (m.nodo.estado.recibido != 0L && !m.borrado) gastar(m)
            } catch (e: Exception) { } finally { contestando.remove(m.id) }
        }
    }
    private fun responder(c: Context, m: Vinculo) {
        val k = clave(m) ?: return; if (m.p.getBoolean("paseFue", false) || !camino.hay(c)) return
        if (camino.mandar(c, CanalDelPase(k), m.nodo.invitacion(m.yo).texto().toByteArray())) m.p.edit().putBoolean("paseFue", true).commit()
    }

    /** Lo que quedó a medias si alguno de los dos salió de la pantalla antes de tiempo. */
    fun revisar(c: Context) = Datos.todos(c).filter { it.familia && clave(it) != null }.forEach { v ->
        if (v.mira) contestar(c, v) else if (camino.hay(c)) { var entro = false; camino.escuchar(c, CanalDelPase(clave(v)!!), 0, { false }) { b -> contestaron(c, v, b).also { if (it) entro = true } }; if (entro) mandarle(c, v) }
    }
}
