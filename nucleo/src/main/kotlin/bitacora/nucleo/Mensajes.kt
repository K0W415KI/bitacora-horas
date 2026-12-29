package bitacora.nucleo

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress

internal fun lista(a: JSONArray?): List<String> = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }

/**
 * Lo que un teléfono le pasa al otro en cada encuentro. Son datos inventados: número de jornada,
 * hora y si la jornada sigue. [dirs] son las direcciones propias, para probar después el camino directo.
 * El acuse usa el mismo formato, con jornada 0.
 */
data class Paquete(val jornada: Int, val t: Long, val trabajando: Boolean, val dirs: List<String> = emptyList(), val red: String = "") {
    /** Cerrado tiene que entrar en un valor de Bluetooth (512 bytes): por eso van como mucho [MAX_DIRS] direcciones. */
    fun bytes(): ByteArray = JSONObject().put("j", jornada).put("t", t).put("e", trabajando)
        .put("dirs", JSONArray(dirs.take(MAX_DIRS))).put("red", red.take(12)).toString().toByteArray()

    companion object {
        const val MAX_DIRS = 4
        fun de(b: ByteArray): Paquete? = try {
            JSONObject(String(b)).run { Paquete(getInt("j"), getLong("t"), optBoolean("e"), lista(optJSONArray("dirs")), optString("red")) }
        } catch (e: JSONException) { null }
    }
}

/** Direcciones escritas como «ip/puerto». Solo se aceptan números: nunca se consulta un nombre. */
object Dirs {
    fun texto(a: InetAddress, puerto: Int): String = ip(a) + "/" + puerto
    fun ip(a: InetAddress): String = (a.hostAddress ?: "").substringBefore('%')

    fun socket(s: String): InetSocketAddress? {
        val i = s.lastIndexOf('/'); if (i <= 0) return null
        val ip = s.substring(0, i); val puerto = s.substring(i + 1).toIntOrNull() ?: return null
        if (puerto !in 1..65535 || ip.length > 45) return null
        val v6 = ':' in ip
        if (v6 && !ip.all { it in "0123456789abcdefABCDEF:." }) return null
        if (!v6 && !(ip.split('.').let { p -> p.size == 4 && p.all { it.length in 1..3 && it.all(Char::isDigit) && it.toInt() <= 255 } })) return null
        return try { InetSocketAddress(InetAddress.getByName(ip), puerto) } catch (e: IOException) { null }
    }
}

/**
 * Calendario de la prueba de internet directo. Los dos teléfonos usan el reloj: cada ronda dura
 * [PASO_MS]; los primeros [PREPARA_MS] son para pasarse las direcciones y el resto para las sondas.
 */
object Rondas {
    const val PASO_MS = 30_000L
    const val PREPARA_MS = PASO_MS - Directo.RONDA_MS
    const val TOTAL = 20

    fun actual(ahora: Long): Long = ahora / PASO_MS
    /** Primera ronda que propone un teléfono: deja entre 30 y 60 s para que el otro se entere. */
    fun propuesta(ahora: Long): Long = actual(ahora) + 2
    fun empieza(ronda: Long): Long = ronda * PASO_MS
    fun sondaDesde(ronda: Long): Long = empieza(ronda) + PREPARA_MS
    fun termina(ronda: Long): Long = empieza(ronda) + PASO_MS

    /** Depende del número de ronda y no de cuándo empezó cada teléfono: así los dos prueban lo mismo a la vez. */
    fun camino(ronda: Long): Camino = if (ronda % 2 == 0L) Camino.DIRECTO_GUARDADA else Camino.DIRECTO_FRESCA

    /** «datos con WiFi» es lo mismo que «WiFi con datos». */
    fun redes(a: String, b: String): String = listOf(a, b).map { it.ifEmpty { "red sin identificar" } }.sortedBy { it.lowercase() }.joinToString(" con ")
}
