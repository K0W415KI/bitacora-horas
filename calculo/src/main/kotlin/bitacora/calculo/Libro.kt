package bitacora.calculo

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Un renglón del libro. Nunca se cambia ni se borra: una corrección es otro asiento para la misma
 * fecha, y borrar un día es un asiento con [dia] en null. Cada uno lleva la huella del anterior,
 * así que no se puede sacar ni reordenar uno sin que se note.
 * No hace falta firmar cada uno: al enviar, el teléfono de quien trabaja firma la última huella,
 * y esa huella cubre a todos los anteriores.
 * [dudosa]: al anotarlo, el reloj del teléfono había cambiado. No bloquea nada; se muestra «hora a revisar».
 */
data class Asiento(val n: Int, val anterior: String, val creado: Long, val fecha: String, val dia: Dia?, val dudosa: Boolean = false) {
    /** Lo que se encadena. */
    val texto: String get() = "$n|$anterior|$creado|$fecha|" + (dia?.let { d ->
        d.tipo.name + "|" + d.tramos.joinToString(",") { it.entra + "-" + (it.sale ?: "") } + "|" + d.horas + (if (d.noRecuerda) "|no recuerda" else "")
    } ?: "borrado") + (if (dudosa) "|dudosa" else "")

    val huella: String get() = MessageDigest.getInstance("SHA-256").digest(texto.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 0xff) }

    fun json(): String = JSONObject().put("n", n).put("a", anterior).put("c", creado).put("f", fecha).also { j ->
        if (dudosa) j.put("du", true)
        if (dia != null) j.put("t", dia.tipo.name).put("h", dia.horas).put("nr", dia.noRecuerda).put("x", JSONArray(dia.tramos.map { JSONArray().put(it.entra).put(it.sale ?: "") }))
    }.toString()

    companion object {
        fun de(s: String): Asiento? = try {
            JSONObject(s).run {
                val f = getString("f")
                val dia = if (!has("t")) null else Dia(f, Tipo.valueOf(getString("t")), optJSONArray("x").let { x ->
                    if (x == null) emptyList() else (0 until x.length()).map { i -> x.getJSONArray(i).let { Tramo(it.getString(0), it.getString(1).ifEmpty { null }) } }
                }, optDouble("h", 0.0), optBoolean("nr"))
                Asiento(getInt("n"), getString("a"), getLong("c"), f, dia, optBoolean("du"))
            }
        } catch (e: JSONException) { null } catch (e: IllegalArgumentException) { null }
    }
}

/**
 * El registro de un vínculo: solo crece. Lo escribe únicamente quien trabaja; el otro teléfono
 * guarda una copia y acepta asientos solo si encadenan con los que ya tiene.
 */
class Libro(asientos: List<Asiento> = emptyList()) {
    private val lista = ArrayList<Asiento>()
    val asientos: List<Asiento> get() = lista

    init { asientos.forEach { require(aceptar(it)) { "El asiento ${it.n} no encadena con el anterior" } } }

    /** La huella del último asiento. Firmarla es firmar todo el libro. */
    val ultima: String get() = lista.lastOrNull()?.huella ?: ""

    /** Anota o corrige un día. Devuelve el asiento nuevo. */
    fun anotar(dia: Dia, ahora: Long, dudosa: Boolean = false): Asiento {
        validar(dia)
        return Asiento(lista.size + 1, ultima, ahora, dia.fecha, dia, dudosa).also { lista += it }
    }

    fun borrar(fecha: String, ahora: Long, dudosa: Boolean = false): Asiento {
        require(vigente(fecha) != null) { "Ese día no está anotado." }
        return Asiento(lista.size + 1, ultima, ahora, fecha, null, dudosa).also { lista += it }
    }

    /** Para la copia del otro teléfono: suma el asiento solo si es el que sigue. Repetir uno ya recibido no falla. */
    fun aceptar(a: Asiento): Boolean {
        if (a.n in 1..lista.size) return lista[a.n - 1] == a
        if (a.n != lista.size + 1 || a.anterior != ultima || (a.dia != null && a.dia.fecha != a.fecha)) return false
        lista += a; return true
    }

    /** Cómo quedó ese día después de todas las correcciones. null si no está anotado o se borró. */
    fun vigente(fecha: String): Dia? = lista.lastOrNull { it.fecha == fecha }?.dia

    /** Los días como están hoy, ordenados por fecha. Es lo que entra al cálculo. */
    fun dias(): List<Dia> = lista.map { it.fecha }.distinct().mapNotNull { vigente(it) }.sortedBy { it.fecha }

    /** Todo lo que se anotó para esa fecha, en orden. El historial no se borra. */
    fun historial(fecha: String): List<Asiento> = lista.filter { it.fecha == fecha }
    fun corregido(fecha: String): Boolean = historial(fecha).size > 1

    /**
     * Los asientos que quien paga tiene que revisar. Marcar la llegada y la salida en el día no es una
     * corrección; sí lo es anotar o cambiar un día más tarde, o tocar una entrada que ya estaba completa.
     */
    fun correcciones(fecha: String, zona: java.time.ZoneId = java.time.ZoneId.systemDefault()): List<Asiento> {
        val h = historial(fecha)
        return h.filterIndexed { i, a ->
            val creado = java.time.Instant.ofEpochMilli(a.creado).atZone(zona).toLocalDate().toString(); val antes = h.getOrNull(i - 1)?.dia
            // Trabajó de noche y marcó la salida después de medianoche: es el final de la jornada, no una corrección.
            val deNoche = creado == java.time.LocalDate.parse(fecha).plusDays(1).toString() && antes?.tramos?.lastOrNull()?.let { it.sale == null && a.dia == antes.copy(tramos = antes.tramos.dropLast(1) + it.copy(sale = "23:59")) } == true
            val tarde = creado > fecha && !deNoche; val cerrados = antes?.tramos?.filter { it.sale != null } ?: emptyList()
            tarde || antes != null && a.dia != antes && (a.dia == null || antes.tipo != a.dia.tipo || cerrados != a.dia.tramos.take(cerrados.size))
        }
    }
    /** El número de la última corrección, o 0. */
    fun correccion(fecha: String): Int = correcciones(fecha).lastOrNull()?.n ?: 0

    /** Cómo estaba ese día la última vez que quien paga lo vio: hasta el asiento [visto], o antes de la primera corrección. */
    fun antesDeCorregir(fecha: String, visto: Int): Dia? {
        val h = historial(fecha); val limite = if (visto > 0) visto + 1 else correcciones(fecha).firstOrNull()?.n ?: return null
        return h.lastOrNull { it.n < limite }?.dia
    }
    fun dudosa(fecha: String): Boolean = lista.lastOrNull { it.fecha == fecha }?.dudosa ?: false

    /** Recorre la cadena entera. false si alguien tocó, sacó o reordenó un asiento. */
    fun integro(): Boolean { var h = ""; return lista.withIndex().all { (i, a) -> (a.n == i + 1 && a.anterior == h).also { h = a.huella } } }

    fun lineas(): String = lista.joinToString("\n") { it.json() }

    companion object {
        private val HORA = Regex("""([01]\d|2[0-3]):[0-5]\d""")
        private val FECHA = Regex("""\d{4}-\d{2}-\d{2}""")

        /** null si alguna línea no se entiende o la cadena no cierra. */
        fun deLineas(s: String): Libro? = try {
            Libro(s.lines().filter { it.isNotBlank() }.map { Asiento.de(it) ?: return null })
        } catch (e: IllegalArgumentException) { null }

        /** Los mensajes están pensados para mostrarse tal cual a quien anota. */
        fun validar(d: Dia) {
            require(FECHA.matches(d.fecha)) { "La fecha no es válida." }
            java.time.LocalDate.parse(d.fecha)
            require(d.tipo != Tipo.HABITUAL) { "Ese tipo de día no se anota." }
            if (d.tipo != Tipo.TRABAJO) { require(d.tramos.isEmpty() && d.horas in 0.0..24.0) { "Las horas van de 0 a 24." }; return }
            require(d.tramos.isNotEmpty()) { "Falta la hora de llegada." }
            var antes = -1
            d.tramos.forEachIndexed { i, t ->
                require(HORA.matches(t.entra) && (t.sale == null || HORA.matches(t.sale))) { "Escribí la hora así: 8:30." }
                require(t.sale != null || i == d.tramos.lastIndex) { "Falta la salida de una entrada anterior." }
                val e = Calculo.minutos(t.entra)
                require(e > antes) { "Se superpone con otra entrada de ese día." }
                antes = t.sale?.let { s -> Calculo.minutos(s).also { require(it > e) { "La salida tiene que ser después de la llegada." } } } ?: e
            }
        }
    }
}
