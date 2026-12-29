package bitacora.calculo

import org.json.JSONArray
import org.json.JSONException
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Los feriados nacionales según la Ley 27.399. Sirven de base sin internet; lo que publique la
 * fuente del año (puentes, decretos) se suma encima. Los provinciales y municipales se cargan a mano.
 */
object Feriados {
    /** Domingo de Pascua, por el método de Meeus. */
    fun pascua(anio: Int): LocalDate {
        val a = anio % 19; val b = anio / 100; val c = anio % 100; val d = b / 4; val e = b % 4; val f = (b + 8) / 25; val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30; val i = c / 4; val k = c % 4; val l = (32 + 2 * e + 2 * i - h - k) % 7; val m = (a + 11 * h + 22 * l) / 451
        val x = h + l - 7 * m + 114
        return LocalDate.of(anio, x / 31, x % 31 + 1)
    }

    /** Los trasladables: martes y miércoles pasan al lunes anterior; jueves y viernes, al siguiente. */
    fun trasladar(f: LocalDate): LocalDate = when (f.dayOfWeek) {
        DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY -> f.minusDays((f.dayOfWeek.value - 1).toLong())
        DayOfWeek.THURSDAY, DayOfWeek.FRIDAY -> f.plusDays((8 - f.dayOfWeek.value).toLong())
        else -> f
    }

    fun nacionales(anio: Int): Map<String, Feriado> {
        val p = pascua(anio); fun f(m: Int, d: Int) = LocalDate.of(anio, m, d)
        return (listOf(
            f(1, 1) to "Año Nuevo", p.minusDays(48) to "Carnaval", p.minusDays(47) to "Carnaval", f(3, 24) to "Memoria por la Verdad y la Justicia",
            f(4, 2) to "Veteranos y Caídos en Malvinas", p.minusDays(2) to "Viernes Santo", f(5, 1) to "Día del Trabajador", f(5, 25) to "Revolución de Mayo",
            f(6, 20) to "Paso a la Inmortalidad de Belgrano", f(7, 9) to "Día de la Independencia", f(12, 8) to "Inmaculada Concepción", f(12, 25) to "Navidad",
        ) + listOf(
            f(6, 17) to "Paso a la Inmortalidad de Güemes", f(8, 17) to "Paso a la Inmortalidad de San Martín",
            f(10, 12) to "Respeto a la Diversidad Cultural", f(11, 20) to "Soberanía Nacional",
        ).map { (d, n) -> trasladar(d) to n }).associate { (d, n) -> d.toString() to Feriado(n) }.toSortedMap()
    }

    /**
     * Lee la lista de ArgentinaDatos. null si no se entiende o no parece la lista de ese año.
     * A los trasladables se les aplica la regla: la lista de un año futuro los trae en su fecha original.
     */
    fun leer(json: String, anio: Int): Map<String, Feriado>? = try {
        val a = JSONArray(json)
        val m = (0 until a.length()).associate { i ->
            a.getJSONObject(i).let { o -> LocalDate.parse(o.getString("fecha")).let { d -> if (o.optString("tipo") == "trasladable") trasladar(d) else d }.toString() to Feriado(o.getString("nombre").trim().take(60), puente = o.optString("tipo").let { it == "puente" || it == "nolaborable" }) }
        }
        m.takeIf { it.size >= 12 && it.keys.all { f -> f.startsWith("$anio-") } && listOf("01-01", "05-01", "07-09", "12-25").all { d -> "$anio-$d" in it } }
    } catch (e: JSONException) { null } catch (e: java.time.DateTimeException) { null }
}
