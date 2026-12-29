package bitacora.nucleo

import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class Camino(val nombre: String) {
    BLUETOOTH("Bluetooth"), WIFI("WiFi de la casa"), DIRECTO_GUARDADA("Internet directo, dirección guardada"),
    DIRECTO_FRESCA("Internet directo, dirección recién pasada"), BUZON("Buzón cifrado"),
    BATERIA("Batería"), AVISO("Aviso")
}

/**
 * Una línea del registro. No guarda direcciones IP ni ubicación.
 * [sola]: llegó sin que nadie tuviera la app abierta. [apagada]: con la pantalla apagada.
 */
data class Intento(
    val t: Long, val camino: Camino, val ok: Boolean, val ms: Long = 0, val sola: Boolean = false, val apagada: Boolean = false,
    val jornada: Int = 0, val detalle: String = "", val red: String = "", val lote: Long = 0, val indice: Int = 0, val total: Int = 0,
) {
    fun json(): String = JSONObject().put("t", t).put("c", camino.name).put("ok", ok).put("ms", ms).put("sola", sola).put("ap", apagada)
        .put("j", jornada).put("d", detalle).put("red", red).put("l", lote).put("i", indice).put("n", total).toString()

    companion object {
        fun de(s: String): Intento? = try {
            JSONObject(s).run {
                Intento(getLong("t"), Camino.valueOf(getString("c")), getBoolean("ok"), optLong("ms"), optBoolean("sola"), optBoolean("ap"),
                    optInt("j"), optString("d"), optString("red"), optLong("l"), optInt("i"), optInt("n"))
            }
        } catch (e: JSONException) { null } catch (e: IllegalArgumentException) { null }
    }
}

class Registro(private val archivo: File) {
    @Synchronized fun anotar(i: Intento) = archivo.appendText(i.json() + "\n")
    @Synchronized fun leer(): List<Intento> = if (archivo.exists()) archivo.readLines().mapNotNull(Intento::de) else emptyList()
    @Synchronized fun borrar() { archivo.delete() }
}

/** [bien] es null cuando todavía falta probar. */
class Renglon(val titulo: String, val bien: Boolean?, val texto: String)

object Resumen {
    fun duracion(ms: Long): String = when {
        ms < 950 -> "menos de 1 s"
        ms < 90_000 -> "${(ms / 1000.0).roundToInt()} s"
        ms < 90 * 60_000 -> "${(ms / 60_000.0).roundToInt()} min"
        else -> (ms / 60_000.0).roundToInt().let { "${it / 60} h" + if (it % 60 > 0) " ${it % 60} min" else "" }
    }
    private fun mediana(l: List<Long>) = l.sorted()[l.size / 2]
    private fun Double.uno() = String.format(Locale("es", "AR"), "%.1f", this)

    /** [jornadas]: cuántas se empezaron, según el teléfono que envía. */
    fun hacer(l: List<Intento>, rol: Rol, jornadas: Int): List<Renglon> = buildList {
        if (rol == Rol.RECIBE) {
            for (c in listOf(Camino.BLUETOOTH, Camino.WIFI)) add(cerca(l.filter { it.camino == c }, c, jornadas))
        }
        for (c in listOf(Camino.DIRECTO_GUARDADA, Camino.DIRECTO_FRESCA)) directo(l.filter { it.camino == c }, c).forEach { add(it) }
        add(if (rol == Rol.RECIBE) buzonRecibe(l) else buzonEnvia(l))
        if (rol == Rol.ENVIA) add(bateria(l))
    }

    private fun cerca(l: List<Intento>, c: Camino, jornadas: Int): Renglon {
        if (jornadas == 0) return Renglon(c.nombre, null, "Falta empezar la primera jornada.")
        val solas = l.filter { it.ok && it.sola }
        val con = solas.map { it.jornada }.toSet().size
        val ap = solas.filter { it.apagada }.map { it.jornada }.toSet().size
        val t = StringBuilder("Llegó solo en $con de $jornadas ${if (jornadas == 1) "jornada" else "jornadas"}")
        if (con > 0) t.append(", $ap con la pantalla apagada")
        t.append(". ${l.count { it.ok }} de ${l.size} intentos conectaron")
        if (solas.isNotEmpty()) t.append(", en ${duracion(mediana(solas.map { it.ms }))} cada uno")
        t.append(".")
        l.lastOrNull { !it.ok }?.let { t.append(" Última falla: ${it.detalle}.") }
        return Renglon(c.nombre, if (ap == jornadas && jornadas >= 3) true else if (jornadas < 3) null else false, t.toString())
    }

    private fun directo(l: List<Intento>, c: Camino): List<Renglon> {
        if (l.isEmpty()) return listOf(Renglon(c.nombre, null, "Falta probar."))
        return l.groupBy { it.red }.map { (red, x) ->
            val ok = x.filter { it.ok }
            var t = "Conectó ${ok.size} de ${x.size} veces"
            if (ok.isNotEmpty()) t += ", en ${duracion(mediana(ok.map { it.ms }))}, por ${ok.groupingBy { it.detalle }.eachCount().maxByOrNull { it.value }!!.key}"
            t += "."
            x.lastOrNull { !it.ok }?.let { t += " Última falla: ${it.detalle}." }
            Renglon("${c.nombre} ($red)", if (x.size < 10) null else ok.size * 2 >= x.size, t)
        }
    }

    private fun buzonRecibe(l: List<Intento>): Renglon {
        val b = l.filter { it.camino == Camino.BUZON && it.ok }
        val lote = b.filter { it.lote > 0 }.groupBy { it.lote }.maxByOrNull { it.key }?.value
            ?: return Renglon(Camino.BUZON.nombre, null, if (b.isEmpty()) "Falta probar." else "Llegaron ${b.size} avisos de salida. Falta la prueba de los 20 envíos.")
        val n = lote.map { it.indice }.toSet().size; val total = lote.first().total
        return Renglon(Camino.BUZON.nombre, n == total, "Llegaron $n de $total envíos. Por servidor: " +
            lote.flatMap { it.detalle.split(", ") }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.joinToString(", ") { "${it.key} ${it.value}" } + ".")
    }

    private fun buzonEnvia(l: List<Intento>): Renglon {
        val b = l.filter { it.camino == Camino.BUZON }
        val lote = b.filter { it.lote > 0 }.groupBy { it.lote }.maxByOrNull { it.key }?.value
            ?: return Renglon(Camino.BUZON.nombre, null, "Falta probar.")
        return Renglon(Camino.BUZON.nombre, null, "Se dejaron ${lote.count { it.ok }} de ${lote.first().total} envíos en al menos un servidor. Cuántos llegaron lo dice el otro teléfono.")
    }

    /** Las mediciones van de a pares: detalle «con»/«sin» y «empieza»/«termina», con el nivel en [Intento.indice]. */
    private fun bateria(l: List<Intento>): Renglon {
        fun gasto(modo: String): String? {
            var ini: Intento? = null; var pts = 0; var ms = 0L; var n = 0
            for (i in l.filter { it.camino == Camino.BATERIA && it.detalle.startsWith(modo) }) {
                if (i.detalle.endsWith("empieza")) ini = i
                else ini?.let { a -> if (i.ok && a.ok) { pts += a.indice - i.indice; ms += i.t - a.t; n++ }; ini = null }
            }
            return if (ms < 30 * 60_000) null else "${(pts * 3_600_000.0 / ms).uno()}% por hora en ${duracion(ms)}"
        }
        val con = gasto("con"); val sin = gasto("sin")
        return Renglon("Batería", null, listOfNotNull(con?.let { "Con el aviso fijo: $it." } ?: "Falta una jornada con el aviso fijo.",
            sin?.let { "Sin el aviso: $it." } ?: "Falta la medición sin el aviso.").joinToString(" "))
    }

    private val F get() = SimpleDateFormat("dd/MM HH:mm:ss", Locale("es", "AR"))
    fun texto(l: List<Intento>, rol: Rol, jornadas: Int, equipo: String): String = buildString {
        appendLine("Prueba de conexión. Teléfono que ${if (rol == Rol.ENVIA) "envía" else "recibe"}: $equipo"); appendLine()
        hacer(l, rol, jornadas).forEach { appendLine("${when (it.bien) { true -> "[BIEN]"; false -> "[NO ALCANZA]"; null -> "[FALTA]" }} ${it.titulo}: ${it.texto}") }
        appendLine(); appendLine("Detalle"); val f = F
        l.takeLast(400).forEach { appendLine(renglon(it, f)) }
    }
    fun renglon(i: Intento, f: SimpleDateFormat = F): String = f.format(Date(i.t)) + "  " + i.camino.nombre + ": " + when (i.camino) {
        Camino.BATERIA -> "${i.detalle}, ${i.indice}%"
        Camino.AVISO -> i.detalle
        else -> (if (i.ok) "llegó en ${duracion(i.ms)}" else "falló") + (if (i.sola) ", solo" else "") + (if (i.apagada) ", pantalla apagada" else "") +
            (if (i.indice > 0) ", ${i.indice} de ${i.total}" else "") + (if (i.red.isNotEmpty()) ", ${i.red}" else "") + (if (i.detalle.isNotEmpty()) " (${i.detalle})" else "")
    }
}
