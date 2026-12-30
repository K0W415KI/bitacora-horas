package bitacora.calculo

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** Cómo se dicen las cosas en pantalla. Mismas palabras que el prototipo. */
object Textos {
    private val DIAS = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")
    private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")

    /** «Lunes 14». */
    fun largo(fecha: String): String = LocalDate.parse(fecha).let { DIAS[it.dayOfWeek.value - 1] + " " + it.dayOfMonth }
    fun bajo(fecha: String): String = largo(fecha).lowercase()
    /** «31/12/2026». */
    fun numeroDeDia(fecha: String): String = fecha.split('-').reversed().joinToString("/")
    fun mes(fecha: String): String = MESES[fecha.substring(5, 7).toInt() - 1]

    fun hora(minutos: Int): String = "%02d:%02d".format(minutos / 60, minutos % 60)

    /** Acepta «8», «830», «8:30», «8.30», «8 30» y «8h30». null si no es una hora. */
    fun leerHora(s: String): String? {
        val m = Regex("""(\d{1,2})(?:[:.,h ]?(\d{2}))?""").matchEntire(s.trim()) ?: return null
        val h = m.groupValues[1].toInt(); val min = m.groupValues[2].ifEmpty { "0" }.toInt()
        return if (h < 24 && min < 60) hora(h * 60 + min) else null
    }

    /** «4 h 30 min». */
    fun horas(n: Double): String {
        val m = (n * 60).roundToInt(); val h = floor(m / 60.0).toInt(); val r = m % 60
        return if (r != 0) (if (h != 0) "$h h " else "") + "$r min" else "$h h"
    }

    /** «$ 4.918,66». */
    fun plata(n: Double, decimales: Int = 0): String = (if (n < 0) "- " else "") + "$ " +
        String.format(java.util.Locale("es", "AR"), "%,.${decimales}f", abs(n))

    /** «ciento cuatro mil setecientos diez con 91/100», para el recibo. */
    fun enLetras(n: Double): String {
        val c = Math.round(abs(n) * 100); val cent = c % 100
        return entero(c / 100) + if (cent != 0L) " con %02d/100".format(cent) else ""
    }
    private val HASTA_29 = "cero un dos tres cuatro cinco seis siete ocho nueve diez once doce trece catorce quince dieciséis diecisiete dieciocho diecinueve veinte veintiún veintidós veintitrés veinticuatro veinticinco veintiséis veintisiete veintiocho veintinueve".split(' ')
    private val DECENAS = "treinta cuarenta cincuenta sesenta setenta ochenta noventa".split(' ')
    private val CIENTOS = "ciento doscientos trescientos cuatrocientos quinientos seiscientos setecientos ochocientos novecientos".split(' ')
    private fun entero(n: Long): String = when {
        n < 30 -> HASTA_29[n.toInt()]
        n < 100 -> DECENAS[(n / 10 - 3).toInt()] + if (n % 10 != 0L) " y " + entero(n % 10) else ""
        n == 100L -> "cien"
        n < 1000 -> CIENTOS[(n / 100 - 1).toInt()] + resto(n % 100)
        n < 1_000_000 -> (if (n / 1000 == 1L) "mil" else entero(n / 1000) + " mil") + resto(n % 1000)
        else -> (if (n / 1_000_000 == 1L) "un millón" else entero(n / 1_000_000) + " millones") + resto(n % 1_000_000)
    }
    private fun resto(n: Long) = if (n == 0L) "" else " " + entero(n)

    /** Un CUIT o CUIL como «20-12345678-6», o null si no tiene once números o no cierra su dígito de control. */
    fun cuit(s: String): String? {
        val x = s.filter { it.isDigit() }; if (x.length != 11 || s.any { !it.isDigit() && it !in "-. " }) return null
        val z = 11 - "5432765432".indices.sumOf { (x[it] - '0') * ("5432765432"[it] - '0') } % 11
        return if ((if (z == 11) 0 else z) == x[10] - '0') "${x.take(2)}-${x.substring(2, 10)}-${x[10]}" else null
    }

    fun numero(n: Double): String = java.text.DecimalFormat("0.##", java.text.DecimalFormatSymbols(java.util.Locale("es", "AR"))).format(n)
    fun dia(semana: Int): String = DIAS[semana - 1]

    private val QUE_PASO = mapOf(Tipo.FERIADO to "Fue feriado", Tipo.ENFERMA to "Falté por enfermedad", Tipo.VACACIONES to "Estuve de vacaciones", Tipo.NOVINO to "No trabajé")
    fun quePaso(t: Tipo): String = QUE_PASO[t] ?: ""

    private fun tramos(d: Dia, llegaste: String) = d.tramos.mapIndexed { i, t -> if (t.sale != null) "${t.entra} a ${t.sale}" else "${if (i == 0) llegaste else llegaste.lowercase()} ${t.entra}" }.joinToString(" y ")

    /** El día contado a quien trabaja. */
    fun detalle(d: Dia): String = when {
        d.tipo != Tipo.TRABAJO -> quePaso(d.tipo)
        !Calculo.completo(d) -> tramos(d, "Llegaste") + ". Falta la salida"
        else -> tramos(d, "")
    }

    private val QUE_PASO_OTRO = mapOf(Tipo.FERIADO to "Feriado", Tipo.ENFERMA to "Enfermedad", Tipo.VACACIONES to "Vacaciones", Tipo.NOVINO to "No trabajó")

    /** El mismo día contado a quien paga. */
    fun detalleOtro(d: Dia?): String = when {
        d == null -> "sin anotar"
        d.tipo != Tipo.TRABAJO -> QUE_PASO_OTRO[d.tipo] ?: ""
        !Calculo.completo(d) -> tramos(d, "Llegó") + ". Falta la salida"
        else -> tramos(d, "")
    }

    /** Cuánto suma ese día. Vacío si no suma o todavía no se sabe. */
    fun cuenta(d: Dia, modo: Redondeo): String {
        if (d.tipo == Tipo.NOVINO || !Calculo.completo(d)) return ""
        val h = Calculo.horasDia(d, modo)
        val reloj = if (d.tipo == Tipo.TRABAJO) Calculo.minutos(d).toDouble() else h * 60
        return if (abs(h * 60 - reloj) > .5) "cuenta como ${horas(h)}" else horas(h)
    }
}

/** Lo que se le dice a la persona después de anotar algo, y cómo se llama el botón para volver atrás. */
class Hecho(val aviso: String, val deshacer: String)

/** No se pudo anotar. El mensaje está escrito para mostrarse tal cual. */
class NoSePuede(mensaje: String) : Exception(mensaje)

/**
 * Lo que puede hacer quien trabaja con su libro. Cada acción es un asiento nuevo, y deshacer
 * también: vuelve a anotar el día como estaba. Las horas las cambia solo quien trabaja.
 * [alGuardar] se llama después de cada cambio.
 */
class Cuaderno(val libro: Libro, private val dudosa: () -> Boolean = { false }, private val alGuardar: (Libro) -> Unit = {}) {
    private var previo: List<Pair<String, Dia?>>? = null
    val sePuedeDeshacer: Boolean get() = previo != null

    private fun poner(d: Dia, ahora: Long) {
        val antes = libro.vigente(d.fecha)
        try { libro.anotar(d, ahora, dudosa()) } catch (e: IllegalArgumentException) { throw NoSePuede(e.message ?: "No se pudo anotar.") } catch (e: java.time.DateTimeException) { throw NoSePuede("La fecha no es válida.") }
        previo = listOf(d.fecha to antes); alGuardar(libro)
    }

    fun dia(fecha: String): Dia? = libro.vigente(fecha)
    fun enCurso(fecha: String): Boolean = dia(fecha)?.let { it.tipo == Tipo.TRABAJO && !Calculo.completo(it) } ?: false

    /** Días anteriores a [hoy] con la salida sin anotar, sobre los que todavía hay que preguntar. */
    fun abiertos(hoy: String): List<Dia> = libro.dias().filter { it.fecha < hoy && !Calculo.completo(it) && !it.noRecuerda }
    fun delMes(fecha: String): List<Dia> = libro.dias().filter { it.fecha.take(7) == fecha.take(7) }

    private fun futuro(fecha: String, hora: String, hoy: String, horaActual: String) = fecha > hoy || (fecha == hoy && hora > horaActual)
    private fun dicho(f: String, hoy: String) = Textos.bajo(f) + if (f.take(7) == hoy.take(7)) "" else " de ${Textos.mes(f)}"
    private fun deHoy(fecha: String, hoy: String) = if (fecha == hoy) "" else "el ${dicho(fecha, hoy)} "

    /** «Llegué». Si hoy ya hubo una entrada con su salida, es que volvió a entrar. */
    fun llegar(hoy: String, hora: String, ahora: Long): Hecho {
        val d = dia(hoy)
        if (d != null && d.tipo == Tipo.TRABAJO) {
            if (!Calculo.completo(d)) throw NoSePuede("Ya anotaste tu llegada de hoy.")
            if (hora <= d.tramos.last().sale!!) throw NoSePuede("Te fuiste a las ${d.tramos.last().sale}. Para volver a entrar tiene que ser más tarde.")
            poner(d.copy(tramos = d.tramos + Tramo(hora)), ahora)
            return Hecho("Anotamos que volviste: $hora.", "Borrar esta llegada")
        }
        poner(Dia(hoy, Tipo.TRABAJO, listOf(Tramo(hora))), ahora)
        return Hecho("Anotamos tu llegada: $hora.", "Borrar esta llegada")
    }

    /** «Me voy». */
    fun salir(hoy: String, hora: String, ahora: Long): Hecho {
        val d = dia(hoy)?.takeIf { enCurso(hoy) } ?: throw NoSePuede("Primero anotá tu llegada.")
        val t = d.tramos.last()
        if (hora <= t.entra) throw NoSePuede("Tiene que ser después de las ${t.entra}, cuando llegaste.")
        poner(d.copy(tramos = d.tramos.dropLast(1) + t.copy(sale = hora)), ahora)
        return Hecho("Anotamos tu salida: $hora.", "Borrar esta salida")
    }

    /** Si llegó ayer y puede seguir adentro: la salida falta, hoy no hay nada anotado y pasaron hasta 16 horas. */
    fun deAnoche(hoy: String, hora: String): Dia? = dia(java.time.LocalDate.parse(hoy).minusDays(1).toString())?.takeIf {
        !Calculo.completo(it) && !it.noRecuerda && dia(hoy) == null && 1440 - Calculo.minutos(it.tramos.last().entra) + Calculo.minutos(hora) <= 16 * 60
    }

    /** Hoy solo tiene el final de la noche anterior, de hace tres horas o más: puede llegar a una jornada nueva. */
    fun soloDeMadrugada(hoy: String, hora: String): Boolean = dia(hoy)?.tramos?.singleOrNull()?.let { it.entra == "00:00" && it.sale != null && Calculo.minutos(hora) >= Calculo.minutos(it.sale) + 180 } ?: false

    /** Se va después de medianoche. La jornada queda en dos partes, una por día: así cada mes cuenta lo suyo. */
    fun salirDeAnoche(hoy: String, hora: String, horaActual: String, ahora: Long): Hecho {
        val d = deAnoche(hoy, hora) ?: throw NoSePuede("Primero anotá tu llegada.")
        if (hora > horaActual) throw NoSePuede("Esa hora todavía no pasó.")
        poner(d.copy(tramos = d.tramos.dropLast(1) + d.tramos.last().copy(sale = "23:59")), ahora)
        if (hora > "00:00") { poner(Dia(hoy, Tipo.TRABAJO, listOf(Tramo("00:00", hora))), ahora); previo = listOf(d.fecha to d, hoy to null) }
        return Hecho("Anotamos tu salida: hoy, $hora.", "Borrar esta salida")
    }

    /** Cambia la llegada o la salida de una de las entradas del día. [tramo] cuenta desde 0. */
    fun cambiarHora(fecha: String, tramo: Int, esSalida: Boolean, hora: String, hoy: String, horaActual: String, ahora: Long): Hecho {
        val d = dia(fecha)?.takeIf { it.tipo == Tipo.TRABAJO && tramo in it.tramos.indices } ?: throw NoSePuede("Ese día no tiene una entrada para cambiar.")
        val t = d.tramos[tramo]; val antes = d.tramos.getOrNull(tramo - 1)?.sale; val despues = d.tramos.getOrNull(tramo + 1)?.entra
        if (futuro(fecha, hora, hoy, horaActual)) throw NoSePuede("Esa hora todavía no pasó.")
        if (esSalida && hora <= t.entra) throw NoSePuede("Tiene que ser después de las ${t.entra}, cuando llegaste.")
        if (!esSalida && t.sale != null && hora >= t.sale) throw NoSePuede("Tiene que ser antes de las ${t.sale}, cuando te fuiste.")
        if ((!esSalida && antes != null && hora <= antes) || (esSalida && despues != null && hora >= despues)) throw NoSePuede("Se superpone con otra entrada de ese día.")
        val n = d.tramos.toMutableList(); n[tramo] = if (esSalida) t.copy(sale = hora) else t.copy(entra = hora)
        poner(d.copy(tramos = n, noRecuerda = false), ahora)
        return Hecho("Listo: ${deHoy(fecha, hoy)}${if (esSalida) "saliste" else "llegaste"} a las $hora.", "Deshacer este cambio")
    }

    /** «Me olvidé de anotar un día». */
    fun anotarDia(fecha: String, entra: String, sale: String, hoy: String, horaActual: String, ahora: Long): Hecho {
        if (futuro(fecha, entra, hoy, horaActual) || futuro(fecha, sale, hoy, horaActual)) throw NoSePuede("Esa hora todavía no pasó.")
        if (sale <= entra) throw NoSePuede("Tiene que ser después de las $entra.")
        poner(Dia(fecha, Tipo.TRABAJO, listOf(Tramo(entra, sale))), ahora)
        return Hecho("Anotado: ${dicho(fecha, hoy)}, $entra a $sale.", "Borrar lo que anoté")
    }

    /** Un día sin trabajo: feriado, enfermedad, vacaciones o «no trabajé». */
    fun marcar(fecha: String, tipo: Tipo, horas: Double, hoy: String, ahora: Long): Hecho {
        if (fecha > hoy) throw NoSePuede("Ese día todavía no llegó.")
        if (tipo == Tipo.TRABAJO || tipo == Tipo.HABITUAL) throw NoSePuede("Para un día de trabajo hacen falta las horas.")
        poner(Dia(fecha, tipo, horas = if (tipo == Tipo.NOVINO) 0.0 else horas), ahora)
        return Hecho("Anotado: ${dicho(fecha, hoy)}, ${Textos.quePaso(tipo).lowercase()}.", "Deshacer este cambio")
    }

    /** No se acuerda de a qué hora se fue: el día queda pendiente y no se vuelve a preguntar. */
    fun noRecuerdo(fecha: String, ahora: Long): Hecho {
        val d = dia(fecha)?.takeIf { !Calculo.completo(it) } ?: throw NoSePuede("A ese día no le falta la salida.")
        poner(d.copy(noRecuerda = true), ahora)
        return Hecho("No pasa nada. Queda pendiente para hablarlo.", "Deshacer")
    }

    fun borrar(fecha: String, ahora: Long): Hecho {
        val antes = dia(fecha) ?: throw NoSePuede("Ese día no está anotado.")
        libro.borrar(fecha, ahora, dudosa()); previo = listOf(fecha to antes); alGuardar(libro)
        return Hecho("Borramos el ${Textos.bajo(fecha)}.", "Recuperar ese día")
    }

    /** Vuelve atrás el último cambio. En el libro queda como un asiento más. */
    fun deshacer(ahora: Long): Hecho {
        (previo ?: throw NoSePuede("No hay nada para deshacer.")).forEach { (fecha, antes) -> if (antes != null) libro.anotar(antes, ahora) else if (dia(fecha) != null) libro.borrar(fecha, ahora) }
        previo = null; alGuardar(libro)
        return Hecho("Listo, quedó como antes.", "")
    }
}
