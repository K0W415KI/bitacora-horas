package bitacora.prueba

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import bitacora.nucleo.Buzon
import bitacora.nucleo.Camino
import bitacora.nucleo.Intento
import bitacora.nucleo.Mensaje
import bitacora.nucleo.Respuesta
import bitacora.nucleo.Rol
import org.json.JSONObject
import kotlin.concurrent.thread

/** Texto que se muestra antes de usar el buzón. Es el mismo del plan y del prototipo. */
const val QUE_ES_EL_BUZON = "El buzón son servidores públicos, de terceros. Guardan el paquete cerrado hasta que el otro teléfono se conecta. " +
    "No ven nombres, horas ni montos. Sí ven que hubo un envío, cuándo, de qué tamaño y desde qué conexión."

object Buzones {
    fun corto(servidor: String): String = servidor.removePrefix("wss://")

    /** Una línea del registro por envío: dice en qué servidores quedó y qué contestaron los que no. */
    fun intento(r: List<Respuesta>, ms: Long, jornada: Int = 0, lote: Long = 0, indice: Int = 0, total: Int = 0): Intento {
        val detalle = r.joinToString("; ") { corto(it.servidor) + if (it.ok) ": quedó" else ": no (${it.detalle.take(60).ifEmpty { "sin motivo" }})" }
        return Intento(System.currentTimeMillis(), Camino.BUZON, r.any { it.ok }, ms, jornada = jornada, detalle = detalle, lote = lote, indice = indice, total = total)
    }

    /** Teléfono que envía, al tocar «Me voy». */
    fun salida(c: Context, jornada: Int) {
        val v = Estado.vinculo(c) ?: return
        val t0 = SystemClock.elapsedRealtime()
        Buzon(v, Rol.ENVIA).use { b ->
            if (b.conectar() == 0) { Estado.anotar(c, Intento(System.currentTimeMillis(), Camino.BUZON, false, SystemClock.elapsedRealtime() - t0, jornada = jornada, detalle = "no conectó con ningún servidor")); return }
            val r = b.publicar(JSONObject().put("k", "salida").put("j", jornada).put("t", System.currentTimeMillis()))
            Estado.anotar(c, intento(r, SystemClock.elapsedRealtime() - t0, jornada = jornada))
        }
    }

    /** Teléfono que recibe: trae lo que haya y anota lo nuevo. Devuelve un texto para mostrar. */
    @Synchronized fun leer(c: Context): String {
        val v = Estado.vinculo(c) ?: return ""
        val pm = c.getSystemService(PowerManager::class.java)
        val sola = !Estado.enPantalla; val apagada = !pm.isInteractive
        val llegados = LinkedHashMap<String, Pair<Mensaje, LinkedHashSet<String>>>()
        val b = Buzon(v, Rol.RECIBE) { m -> synchronized(llegados) { llegados.getOrPut(m.id) { m to LinkedHashSet() }.second.add(corto(m.servidor)) } }
        val estados: Map<String, String> = try {
            if (b.conectar() == 0) return "No se pudo conectar con ningún servidor del buzón."
            b.leer(System.currentTimeMillis() / 1000 - 15 * 86_400L)
        } finally { b.close() }
        val vistos = Estado.vistos(c).toMutableList(); val ya = vistos.toHashSet(); var nuevos = 0
        val copia = synchronized(llegados) { llegados.values.toList() }
        for ((m, servidores) in copia.sortedBy { it.first.creado }) {
            val id = m.id.take(16)
            if (!ya.add(id)) continue
            vistos += id
            val j = m.cuerpo; val demora = maxOf(0L, System.currentTimeMillis() - m.creado * 1000)
            when (j.optString("k")) {
                "salida" -> { Estado.recibido(c, j.optInt("j"), "por el buzón. Jornada ${j.optInt("j")}, ya se fue") }
                "lote" -> { }
                else -> continue // mensajes de coordinación de la prueba de internet directo
            }
            Estado.anotar(c, Intento(System.currentTimeMillis(), Camino.BUZON, true, demora, sola, apagada, jornada = j.optInt("j"),
                detalle = servidores.joinToString(", "), lote = j.optLong("l"), indice = j.optInt("i"), total = j.optInt("n")))
            nuevos++
        }
        Estado.vistos(c, vistos)
        val bien = estados.count { it.value == "ok" }
        return "Contestaron $bien de ${estados.size} servidores. " + when (nuevos) { 0 -> "No había nada nuevo."; 1 -> "Llegó 1 envío nuevo."; else -> "Llegaron $nuevos envíos nuevos." }
    }
}

/** Prueba del buzón: 20 envíos seguidos, para leer al día siguiente desde el otro teléfono. */
object Lote {
    const val TOTAL = 20
    @Volatile var estado = ""
    @Volatile var corriendo = false

    fun empezar(c: Context) {
        if (corriendo) return
        corriendo = true
        val ap = c.applicationContext
        thread(name = "lote") { try { correr(ap) } catch (e: RuntimeException) { estado = "Se cortó: ${e.message}" } finally { corriendo = false } }
    }

    private fun correr(c: Context) {
        val v = Estado.vinculo(c) ?: return
        val lote = System.currentTimeMillis()
        estado = "Conectando con los servidores del buzón…"
        Buzon(v, Rol.ENVIA).use { b ->
            val n = b.conectar()
            if (n == 0) {
                estado = "No se pudo conectar con ningún servidor. Revisá que este teléfono tenga internet."
                Estado.anotar(c, Intento(lote, Camino.BUZON, false, detalle = b.estado.entries.joinToString("; ") { "${Buzones.corto(it.key)}: ${it.value.take(60)}" }, lote = lote, indice = 1, total = TOTAL))
                return
            }
            var quedaron = 0
            for (i in 1..TOTAL) {
                estado = "Dejando el envío $i de $TOTAL. No cierres la app."
                val t0 = SystemClock.elapsedRealtime()
                val r = b.publicar(JSONObject().put("k", "lote").put("l", lote).put("i", i).put("n", TOTAL))
                if (r.any { it.ok }) quedaron++
                Estado.anotar(c, Buzones.intento(r, SystemClock.elapsedRealtime() - t0, lote = lote, indice = i, total = TOTAL))
                if (i < TOTAL) Thread.sleep(2_000)
            }
            estado = "Listo: quedaron $quedaron de $TOTAL envíos en el buzón. Mañana, prendé el otro teléfono y fijate cuántos llegaron."
        }
    }
}
