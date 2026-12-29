package bitacora.calculo

import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Qué pasó un día. HABITUAL no se anota: lo usa la proyección del mes para los días que faltan. */
enum class Tipo { TRABAJO, FERIADO, ENFERMA, VACACIONES, NOVINO, HABITUAL }

/** Una entrada y su salida, como «HH:mm». [sale] es null mientras la persona sigue en la casa. */
data class Tramo(val entra: String, val sale: String? = null)

/**
 * [fecha] va como «aaaa-mm-dd». [horas] se usa en los días que no son de trabajo.
 * [noRecuerda]: falta una salida y quien trabaja dijo que no se acuerda; queda para hablarlo.
 */
data class Dia(val fecha: String, val tipo: Tipo, val tramos: List<Tramo> = emptyList(), val horas: Double = 0.0, val noRecuerda: Boolean = false)

enum class Redondeo { CERCANA, ABAJO, EXACTO }
enum class Viatico { PORCENTAJE, POR_JORNADA }

/** El valor de la hora rige desde una fecha. Un aumento es un valor nuevo, no un cambio del anterior. */
data class Valor(val desde: String, val valor: Double)

/** Un puente turístico es día no laborable: si se trabaja, no lleva recargo. */
data class Feriado(val nombre: String, val alcance: String = "Nacional", val puente: Boolean = false)

/**
 * Todo lo que interviene en el cálculo. Nada está fijo en el código: los valores de inicio son
 * los que hoy fija la ley y cada casa los puede cambiar.
 */
data class Ajustes(
    val valores: List<Valor>,
    val ingreso: String,
    val antPct: Double = 1.0,
    val viaTipo: Viatico = Viatico.PORCENTAJE,
    val via: Double = 0.0,
    val viaMonto: Double = 0.0,
    val redondeo: Redondeo = Redondeo.CERCANA,
    val feriados: Map<String, Feriado> = emptyMap(),
    val recFer: Double = 100.0,
    val recDom: Double = 100.0,
    val ext: Double = 50.0,
    val tope: Double = 8.0,
    val baseRec: Boolean = true,
    val pagaFer: Double = 100.0,
    val pagaEnf: Double = 100.0,
    val unica: Double = 0.0,
)

data class Liquidacion(
    val horas: Double, val basico: Double, val recargo: Double, val extra: Double,
    val pctAntiguedad: Double, val antiguedad: Double, val viaticos: Double, val unica: Double, val total: Double,
)

/**
 * El cálculo del mes. Sigue paso a paso el del prototipo (docs/prototipo.html), que reprodujo
 * liquidaciones reales: mismas operaciones y en el mismo orden, para que dé lo mismo al centavo.
 */
object Calculo {
    /** Redondeo a centavos, con medio centavo hacia arriba. */
    fun r2(n: Double): Double = Math.round((n + Math.ulp(1.0)) * 100).toDouble() / 100

    fun minutos(hora: String): Int = hora.split(':').let { it[0].toInt() * 60 + it[1].toInt() }

    fun redondear(minutos: Int, modo: Redondeo): Double = when (modo) {
        Redondeo.EXACTO -> minutos / 60.0
        Redondeo.ABAJO -> floor(minutos / 30.0) / 2
        Redondeo.CERCANA -> Math.round(minutos / 30.0).toDouble() / 2
    }

    /** El valor vigente ese día. 0 si todavía no había ninguno. */
    fun valorEn(fecha: String, valores: List<Valor>): Double = valores.filter { it.desde <= fecha }.maxByOrNull { it.desde }?.valor ?: 0.0

    /** Una jornada que pasa la medianoche se parte y su primera parte se anota hasta las 23:59: ese último minuto también se trabajó. */
    private fun hasta(sale: String): Int = if (sale == "23:59") 1440 else minutos(sale)

    fun completo(d: Dia): Boolean = d.tipo != Tipo.TRABAJO || d.tramos.all { it.sale != null }
    fun minutos(d: Dia): Int = d.tramos.sumOf { t -> t.sale?.let { hasta(it) - minutos(t.entra) } ?: 0 }

    /** Una entrada sin su salida no suma hasta que se complete. Si ese día hubo otra ya completa, esa sí cuenta. */
    fun horasDia(d: Dia, modo: Redondeo): Double = if (d.tipo != Tipo.TRABAJO) d.horas else redondear(minutos(d), modo)

    /** Años cumplidos entre el ingreso y esa fecha. */
    fun aniosAl(ingreso: String, fecha: String): Int {
        var a = fecha.take(4).toInt() - ingreso.take(4).toInt()
        if (fecha.substring(5) < ingreso.substring(5)) a--
        return max(0, a)
    }

    fun esFeriado(c: Ajustes, fecha: String): Boolean = c.feriados[fecha]?.let { !it.puente } ?: false

    /** Horas trabajadas después de las 13, que el sábado llevan recargo. */
    fun tras13(d: Dia): Double = d.tramos.sumOf { t -> t.sale?.let { max(0, hasta(it) - max(780, minutos(t.entra))) } ?: 0 } / 60.0

    /** [fin] es el último día del mes que se liquida: fija la antigüedad. */
    fun liquidar(dias: List<Dia>, c: Ajustes, fin: String): Liquidacion {
        var horas = 0.0; var basico = 0.0; var recargo = 0.0; var extra = 0.0; var jornadas = 0
        for (d in dias) {
            val v = valorEn(d.fecha, c.valores); val h = horasDia(d, c.redondeo)
            val pago = when (d.tipo) { Tipo.FERIADO -> c.pagaFer / 100; Tipo.ENFERMA -> c.pagaEnf / 100; else -> 1.0 }
            horas += h; basico += h * v * pago
            if (d.tipo != Tipo.TRABAJO || h == 0.0) continue
            jornadas++
            val dia = LocalDate.parse(d.fecha).dayOfWeek
            if (esFeriado(c, d.fecha)) recargo += h * v * c.recFer / 100
            else if (dia == DayOfWeek.SUNDAY) extra += h * v * c.recDom / 100
            else {
                val s = if (dia == DayOfWeek.SATURDAY) min(h, tras13(d)) else 0.0
                extra += s * v * c.recDom / 100 + max(0.0, h - s - c.tope) * v * c.ext / 100
            }
        }
        val base = basico + if (c.baseRec) recargo + extra else 0.0
        val pa = aniosAl(c.ingreso, fin) * c.antPct
        val ant = r2(base * pa / 100)
        val via = r2(if (c.viaTipo == Viatico.POR_JORNADA) jornadas * c.viaMonto else base * c.via / 100)
        val b = r2(basico); val r = r2(recargo); val e = r2(extra)
        return Liquidacion(horas, b, r, e, pa, ant, via, c.unica, r2(b + r + e + ant + via + c.unica))
    }
}
