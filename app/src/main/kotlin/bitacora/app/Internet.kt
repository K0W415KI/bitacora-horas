package bitacora.app

import android.content.Context
import bitacora.nucleo.Buzon
import bitacora.nucleo.Directo
import bitacora.nucleo.Dirs
import bitacora.nucleo.Rol
import java.io.IOException
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketAddress
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Los servidores públicos del buzón. Se usan cinco a la vez. Al que falla varias veces seguidas lo
 * reemplaza el siguiente de la lista. En cada mensaje va dicho cuáles usa este teléfono, así el otro
 * lee en los mismos. La lista se puede cambiar en Ajustes.
 */
object Servidores {
    /** Los cinco comprobados, y dos conocidos de repuesto que ese día rechazaban conexiones por exceso de uso. */
    val INICIALES = Buzon.SERVIDORES + listOf("wss://relay.damus.io", "wss://nostr-pub.wellorder.net")
    private const val EN_USO = 5
    private const val FALLAS = 6
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("servidores", Context.MODE_PRIVATE)

    fun lista(c: Context): List<String> = (p(c).getString("lista", null) ?: INICIALES.joinToString(" ")).split(' ').filter { it.isNotEmpty() }
    /** Devuelve si la lista sirve: direcciones seguras y al menos una. */
    fun cambiar(c: Context, l: List<String>): Boolean {
        val x = l.map { it.trim().trimEnd('/') }.filter { it.isNotEmpty() }.map { if ("://" in it) it else "wss://$it" }.distinct()
        if (x.isEmpty() || !x.all(::sirve)) return false
        p(c).edit().clear().putString("lista", x.joinToString(" ")).apply(); return true
    }
    fun sirve(s: String): Boolean = Regex("wss://[A-Za-z0-9.-]+(:(\\d+))?(/[A-Za-z0-9._/-]*)?").matchEntire(s)?.let { m -> m.groupValues[2].let { it.isEmpty() || it.length < 6 && it.toInt() in 1..65535 } } ?: false
    fun restaurar(c: Context) = p(c).edit().clear().apply()
    fun enUso(c: Context): List<String> = lista(c).let { l -> (l.filter { fallas(c, it) < FALLAS } + l).distinct().take(EN_USO) }
    fun fallas(c: Context, s: String): Int = p(c).getInt("f-$s", 0)
    fun anotar(c: Context, s: String, bien: Boolean) = p(c).edit().putInt("f-$s", if (bien) 0 else fallas(c, s) + 1).apply()
}

/** El buzón cifrado: lo usan los dos teléfonos cuando no se encuentran. */
object Buzones {
    /** Deja el mensaje completo en los servidores. Devuelve si quedó en alguno. No repite lo mismo antes de tres días. */
    @Synchronized fun dejar(c: Context, v: Vinculo, aunqueRepita: Boolean = false): Boolean {
        val llaves = v.nodo.llaves ?: return true; if (!v.nodo.usaBuzon) return true
        val n = v.nodo; val que = "${n.estado.otro.hashCode()}|${n.libro.asientos.size}|${n.estado.respuestasV}|${n.casa?.v}|${n.estado.pide}|${n.estado.otroPide}|${n.estado.buzonMio}"
        if (!aunqueRepita && v.p.getString("dejado", "") == que && System.currentTimeMillis() - v.p.getLong("dejadoT", 0) < 3 * 86_400_000L) return true
        if (!Red.hay(c)) return false
        val srv = Servidores.enUso(c)
        Buzon(llaves, v.rol, srv).use { b ->
            if (b.conectar() == 0) return false // sin internet no es culpa de los servidores
            val r = b.publicar(Sincro.mensaje(c, v)); r.forEach { Servidores.anotar(c, it.servidor, it.ok) }
            if (r.none { it.ok }) return false
            v.p.edit().putString("dejado", que).putLong("dejadoT", System.currentTimeMillis()).apply(); return true
        }
    }

    /** Trae lo que haya. Devuelve si algún servidor contestó. */
    @Synchronized fun leer(c: Context, v: Vinculo): Boolean {
        val llaves = v.nodo.llaves ?: return false; if (!v.nodo.usaBuzon || !Red.hay(c)) return false
        val m = CopyOnWriteArrayList<bitacora.nucleo.Mensaje>(); val inicio = System.currentTimeMillis() / 1000
        val srv = (v.nodo.estado.servidores.filter(Servidores::sirve) + Servidores.enUso(c)).distinct().take(8)
        val bien = Buzon(llaves, v.rol, srv) { m += it }.use { b -> if (b.conectar() == 0) return false; b.leer(maxOf(0, v.nodo.estado.buzonLeido - 2 * 3600)).values.count { it == "ok" } }
        // Cada mensaje es completo: empezando por el último, los anteriores ya no agregan nada.
        var contestar = false
        for (x in m.distinctBy { it.id }.sortedByDescending { it.creado }) Sincro.llego(c, v, x.bytes, "el buzón cifrado")?.let { if (it.hay) contestar = true }
        if (bien > 0) v.nodo.cambiar { it.copy(buzonLeido = inicio) }
        if (contestar) dejar(c, v, aunqueRepita = true) // confirma lo recibido
        return bien > 0
    }
}

/**
 * Internet directo. Los dos teléfonos usan el reloj para intentar a la vez: cada tres minutos, durante
 * 20 segundos, a la última dirección que se pasaron. Quien trabaja lo intenta mientras dura la jornada
 * si tiene algo sin entregar; quien paga, cuando tiene motivo para esperar algo.
 */
object Internet {
    private const val TURNO = 180_000L
    fun proximo(ahora: Long = System.currentTimeMillis()): Long = (ahora / TURNO + 1) * TURNO

    /** Espera el turno (hasta tres minutos) e intenta una vez. Devuelve si los dos mensajes llegaron enteros. */
    fun probar(c: Context, v: Vinculo, seguir: () -> Boolean = { true }): Boolean {
        val llaves = v.nodo.llaves ?: return false; val dirs = v.nodo.estado.dirs
        if (dirs.isEmpty() || v.casa?.directo == false || !Red.hay(c)) return false
        val t = proximo(); while (System.currentTimeMillis() < t) { if (!seguir()) return false; if (v.borrado) return false; try { Thread.sleep(500) } catch (e: InterruptedException) { return false } }
        if (v.casa?.directo == false) return false // lo pudieron apagar mientras se esperaba
        val turno = t / TURNO; val puerto = Directo.puerto(turno)
        return try {
            DatagramSocket(null as SocketAddress?).use { s ->
                s.reuseAddress = true; s.bind(InetSocketAddress(puerto)); val uso = "sobre"
                val tenia = v.nodo.libro.asientos.size; val respuestas = v.nodo.estado.respuestasV; val version = v.casa?.v ?: 0 // lo que va en este mensaje
                val r = Directo.intercambiar(llaves, v.rol, turno, s, dirs.mapNotNull { Dirs.socket("$it/$puerto") }, t + 20_000, llaves.cifrar(uso, Sincro.mensaje(c, v))) { b -> llaves.abrir(uso, b)?.let { Sincro.llego(c, v, it, "internet, directo") } }
                // El otro confirmó cada parte: lo recibió entero.
                if (r.ok) v.nodo.cambiar { e -> if (e.pide) e else if (v.rol == Rol.ENVIA) e.copy(otroTiene = tenia, otroRespuestas = respuestas) else e.copy(otroVersion = version) }
                r.ok
            }
        } catch (e: IOException) { false } catch (e: IllegalArgumentException) { false }
    }
}
