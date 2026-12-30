package bitacora.calculo

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

/** Las reglas del cálculo que pueden cambiar de un mes a otro. De inicio, lo que hoy fija la ley. */
data class Reglas(
    val ingreso: String, val antPct: Double = 1.0,
    val viaTipo: Viatico = Viatico.PORCENTAJE, val via: Double = 0.0, val viaMonto: Double = 0.0,
    val redondeo: Redondeo = Redondeo.CERCANA,
    val recFer: Double = 100.0, val recDom: Double = 100.0, val ext: Double = 50.0, val tope: Double = 8.0, val baseRec: Boolean = true,
    val pagaFer: Double = 100.0, val pagaEnf: Double = 100.0, val sacPct: Double = 50.0,
) {
    /** Toma lo que cambió de [antes] a [ahora], menos lo que acá ya era distinto a propósito. */
    fun siguiendo(antes: Reglas, ahora: Reglas): Reglas {
        fun <T> x(que: (Reglas) -> T): T = if (que(this) == que(antes)) que(ahora) else que(this)
        return Reglas(x { it.ingreso }, x { it.antPct }, x { it.viaTipo }, x { it.via }, x { it.viaMonto }, x { it.redondeo }, x { it.recFer }, x { it.recDom }, x { it.ext }, x { it.tope }, x { it.baseRec }, x { it.pagaFer }, x { it.pagaEnf }, x { it.sacPct })
    }
}

/** Un mes cerrado. [llevado]: cuánto de cada mes cerrado antes se ajustó en este. */
data class Cierre(val l: Liquidacion, val fecha: String, val llevado: Map<String, Double> = emptyMap()) {
    val total: Double get() = Calculo.r2(l.total + llevado.values.sum())
}

/**
 * Lo que configura quien paga sobre un vínculo. Es suyo: el otro teléfono recibe una copia y la
 * reemplaza entera cuando llega una con [v] más alto. Ningún nombre ni valor viene puesto en el código.
 */
data class Casa(
    val v: Int = 1,
    val trabaja: String, val paga: String, val nombre: String,
    /** Desde cuándo se usa la app: antes de esa fecha no se pregunta por días vacíos. */
    val desde: String,
    val valores: List<Valor>, val acuerdo: Acuerdo,
    /** Escalas leídas, por mes. Se guardan las últimas. */
    val escalas: Map<String, Escala>,
    /** Reglas por mes de inicio: rige la última que no sea posterior. */
    val reglas: Map<String, Reglas>,
    val unicas: Map<String, Double> = emptyMap(),
    val feriados: Map<String, Feriado> = emptyMap(),
    /** Horas habituales por día de la semana, de 1 (lunes) a 7 (domingo). */
    val habituales: Map<Int, Double> = emptyMap(), val llegada: String = "08:00",
    val veMonto: Boolean = true,
    /** Con quiénes de su familia comparte quien paga. Va dicho para que quien trabaja lo sepa. */
    val familia: List<String> = emptyList(),
    val wifi: Boolean = true, val bluetooth: Boolean = true, val buzon: Boolean = true,
    val autoValor: Boolean = true, val autoFeriados: Boolean = true, val salto: Double = 8.0,
    /** Mejor mes del semestre cargado a mano, para cuando la app empezó a usarse después. */
    val mejorMes: Double = 0.0,
    /** Último mes cuyo valor hora está confirmado: por la escala o por la persona. */
    val confirmado: String = "",
    /** Días por los que se preguntó, y el asiento que se estaba mirando. */
    val preguntas: Map<String, Int> = emptyMap(),
    /** Correcciones ya revisadas: hasta qué asiento, por día. */
    val vistos: Map<String, Int> = emptyMap(),
    val cierres: Map<String, Cierre> = emptyMap(),
    val historial: List<String> = emptyList(),
) {
    fun reglasDe(mes: String): Reglas = reglas.filterKeys { it <= mes }.maxByOrNull { it.key }?.value ?: reglas.minByOrNull { it.key }!!.value
    val ultimaEscala: String get() = escalas.keys.maxOrNull() ?: ""
    fun valorEn(fecha: String): Double = Calculo.valorEn(fecha, valores).let { if (it > 0) it else valores.minByOrNull { x -> x.desde }?.valor ?: 0.0 }

    /** Una versión nueva, con lo que cambió anotado en el historial. */
    fun con(nota: String? = null, f: Casa.() -> Casa): Casa = f().let { it.copy(v = v + 1, historial = if (nota == null) it.historial else (it.historial + nota).takeLast(100)) }

    /** El próximo cambio ya programado del valor hora, si hay. */
    fun proximoValor(hoy: String): Valor? = valores.filter { it.desde > hoy }.minByOrNull { it.desde }

    /** Cambia reglas desde un mes. Los meses siguientes también reciben el cambio, salvo lo que ya tenían programado distinto. */
    fun conReglas(desdeMes: String, nota: String, f: (Reglas) -> Reglas): Casa = con(nota) {
        val base = if (desdeMes in reglas) reglas else reglas + (desdeMes to reglasDe(desdeMes))
        val antes = base.getValue(desdeMes); val ahora = f(antes)
        copy(reglas = base.mapValues { (m, r) -> if (m < desdeMes) r else if (m == desdeMes) ahora else r.siguiendo(antes, ahora) })
    }

    /** Un valor hora desde una fecha. Los que ya estaban programados para meses posteriores quedan. */
    fun conValor(desdeFecha: String, valor: Double, nota: String): Casa =
        con(nota) { copy(valores = valores.filter { it.desde < desdeFecha } + Valor(desdeFecha, valor) + valores.filter { it.desde.take(7) > desdeFecha.take(7) }) }

    /** El mínimo de la escala vigente para lo acordado. null si no hay ninguna escala. */
    fun minimo(): Double? = escalas[ultimaEscala]?.let { Escalas.minimo(acuerdo, it) }

    /** «c3» era internet directo, que se sacó: va siempre en false porque hasta la 0.12.1 la app no entiende una configuración sin ese dato. */
    fun json(): JSONObject = JSONObject().put("v", v).put("t", trabaja).put("p", paga).put("n", nombre).put("de", desde)
        .put("va", JSONArray(valores.map { JSONArray().put(it.desde).put(it.valor) }))
        .put("ac", JSONObject().put("m", acuerdo.modo.name).put("c", acuerdo.categoria.name).put("r", acuerdo.conRetiro).put("p", acuerdo.plus).put("z", acuerdo.zona))
        .put("es", mapa(escalas) { it.json() }).put("re", mapa(reglas) { r ->
            JSONObject().put("i", r.ingreso).put("a", r.antPct).put("vt", r.viaTipo.name).put("vp", r.via).put("vm", r.viaMonto).put("r", r.redondeo.name)
                .put("rf", r.recFer).put("rd", r.recDom).put("x", r.ext).put("t", r.tope).put("b", r.baseRec).put("pf", r.pagaFer).put("pe", r.pagaEnf).put("s", r.sacPct)
        }).put("un", mapa(unicas) { it }).put("fe", mapa(feriados) { JSONArray().put(it.nombre).put(it.alcance).put(it.puente) })
        .put("ha", mapa(habituales.mapKeys { it.key.toString() }) { it }).put("ll", llegada).put("vmo", veMonto)
        .put("c1", wifi).put("c2", bluetooth).put("c3", false).put("c4", buzon).put("av", autoValor).put("af", autoFeriados).put("sa", salto)
        .put("mm", mejorMes).put("co", confirmado).put("pr", mapa(preguntas) { it }).put("vi", mapa(vistos) { it })
        .put("ci", mapa(cierres) { c -> JSONObject().put("f", c.fecha).put("l", mapa(c.llevado) { it }).put("x", JSONArray(c.l.run { listOf(horas, basico, recargo, extra, pctAntiguedad, antiguedad, viaticos, unica, total) })) })
        .put("hi", JSONArray(historial)).put("fa", JSONArray(familia))

    companion object {
        private fun <T> mapa(m: Map<String, T>, f: (T) -> Any): JSONObject = JSONObject().also { j -> m.forEach { (k, x) -> j.put(k, f(x)) } }
        private fun <T> JSONObject.leer(k: String, f: JSONObject.(String) -> T): Map<String, T> = optJSONObject(k)?.let { j -> j.keys().asSequence().associateWith { j.f(it) } } ?: emptyMap()

        /** null si no se entiende: una copia que llegó mal no reemplaza a la que está. */
        fun de(j: JSONObject): Casa? = try {
            val va = j.getJSONArray("va"); val ac = j.getJSONObject("ac"); val hi = j.optJSONArray("hi") ?: JSONArray()
            Casa(j.getInt("v"), j.getString("t"), j.getString("p"), j.getString("n"), LocalDate.parse(j.getString("de")).toString(),
                (0 until va.length()).map { i -> va.getJSONArray(i).let { Valor(it.getString(0), it.getDouble(1)) } },
                Acuerdo(Modo.valueOf(ac.getString("m")), Categoria.valueOf(ac.getString("c")), ac.getBoolean("r"), ac.getDouble("p"), ac.getDouble("z")),
                j.leer("es") { escalaDe(getJSONObject(it)) }, j.leer("re") { k -> getJSONObject(k).run {
                    Reglas(getString("i"), getDouble("a"), Viatico.valueOf(getString("vt")), getDouble("vp"), getDouble("vm"), Redondeo.valueOf(getString("r")),
                        getDouble("rf"), getDouble("rd"), getDouble("x"), getDouble("t"), getBoolean("b"), getDouble("pf"), getDouble("pe"), getDouble("s"))
                } }.also { require(it.isNotEmpty()) },
                j.leer("un") { getDouble(it) }, j.leer("fe") { k -> getJSONArray(k).let { Feriado(it.getString(0), it.getString(1), it.getBoolean(2)) } },
                j.leer("ha") { getDouble(it) }.mapKeys { it.key.toInt() }, j.getString("ll"), j.getBoolean("vmo"), j.optJSONArray("fa")?.let { f -> (0 until f.length()).map { f.getString(it) } } ?: emptyList(),
                j.getBoolean("c1"), j.getBoolean("c2"), j.getBoolean("c4"), j.getBoolean("av"), j.getBoolean("af"), j.getDouble("sa"),
                j.getDouble("mm"), j.getString("co"), j.leer("pr") { getInt(it) }, j.leer("vi") { getInt(it) },
                j.leer("ci") { k -> getJSONObject(k).let { c -> val x = c.getJSONArray("x"); fun d(i: Int) = x.getDouble(i)
                    Cierre(Liquidacion(d(0), d(1), d(2), d(3), d(4), d(5), d(6), d(7), d(8)), c.getString("f"), c.leer("l") { getDouble(it) }) } },
                (0 until hi.length()).map { hi.getString(it) })
        } catch (e: JSONException) { null } catch (e: IllegalArgumentException) { null } catch (e: java.time.DateTimeException) { null }

        /** Una casa nueva: arranca con el mínimo de la escala, los feriados nacionales y lo que fija la ley. */
        fun nueva(trabaja: String, paga: String, categoria: Categoria, conRetiro: Boolean, ingreso: String, hoy: String, mesEscala: String, escala: Escala): Casa {
            val a = Acuerdo(Modo.ESCALA, categoria, conRetiro); val v = Escalas.minimo(a, escala); val mes = hoy.take(7); val anio = hoy.take(4).toInt()
            return Casa(trabaja = trabaja, paga = paga, nombre = "Casa de $paga", desde = hoy, valores = listOf(Valor("$mes-01", v)), acuerdo = a,
                escalas = mapOf(mesEscala to escala), reglas = mapOf(mes to Reglas(ingreso)), feriados = Feriados.nacionales(anio) + Feriados.nacionales(anio + 1),
                confirmado = if (mesEscala >= mes) mes else "", historial = listOf("Se empezó con la escala de ${Textos.mes("$mesEscala-01")}: ${Textos.plata(v, 2)} la hora."))
        }
    }
}

fun Escala.json(): JSONObject = JSONObject().also { j -> forEach { (k, p) -> j.put(k.name, JSONArray().put(p.conRetiro ?: JSONObject.NULL).put(p.sinRetiro ?: JSONObject.NULL)) } }
fun escalaDe(j: JSONObject): Escala = j.keys().asSequence().associate { k ->
    val p = j.getJSONArray(k); Categoria.valueOf(k) to Par(if (p.isNull(0)) null else p.getDouble(0), if (p.isNull(1)) null else p.getDouble(1))
}

/** Las cuentas del mes de una casa: lo que ve quien paga y, si se le muestra el monto, quien trabaja. */
class Cuentas(val casa: Casa, val libro: Libro) {
    fun dias(mes: String): List<Dia> = libro.dias().filter { it.fecha.startsWith(mes) }

    fun ajustes(mes: String): Ajustes = casa.reglasDe(mes).let { r ->
        // Un día anterior al primer valor cargado se paga con ese primero, igual que en [Casa.valorEn]: nunca a cero.
        val primero = casa.valores.minByOrNull { it.desde }
        Ajustes(casa.valores.map { if (it === primero) it.copy(desde = "0000-01-01") else it }, r.ingreso, r.antPct, r.viaTipo, r.via, r.viaMonto, r.redondeo, casa.feriados, r.recFer, r.recDom, r.ext, r.tope, r.baseRec, r.pagaFer, r.pagaEnf, casa.unicas[mes] ?: 0.0)
    }

    fun liquidar(mes: String, dias: List<Dia> = dias(mes)): Liquidacion = Calculo.liquidar(dias, ajustes(mes), fin(mes))

    /** Cómo terminaría el mes si sigue como siempre: los días habituales que faltan se dan por trabajados. */
    fun proyectar(mes: String, hoy: String): Liquidacion {
        if (mes < hoy.take(7)) return liquidar(mes) // ya pasó: no queda nada por suponer
        val l = dias(mes).toMutableList(); var d = LocalDate.parse(if (hoy.take(7) == mes) hoy else "$mes-01")
        while (d.toString().startsWith(mes)) {
            val f = d.toString(); val h = casa.habituales[d.dayOfWeek.value]; val y = l.find { it.fecha == f }
            if (h != null && (y == null || !Calculo.completo(y))) { if (y != null) l.remove(y); l += Dia(f, Tipo.HABITUAL, horas = h) }
            d = d.plusDays(1)
        }
        return liquidar(mes, l)
    }

    /** El mes más viejo con algo anotado que todavía no se cerró, antes de [mes]. */
    fun sinCerrar(mes: String): String? = libro.dias().map { it.fecha.take(7) }.distinct().sorted().firstOrNull { it < mes && it >= casa.desde.take(7) && it !in casa.cierres }

    /** Días habituales ya pasados sin nada anotado, también los feriados: si no se anotan, no se pagan. Los que ya hablaron no se vuelven a preguntar. Nunca se cuentan como 0 horas: se avisan. */
    fun vacios(mes: String, hoy: String): List<String> {
        val l = ArrayList<String>(); var d = LocalDate.parse("$mes-01"); val anotados = dias(mes).map { it.fecha }.toSet()
        while (d.toString().startsWith(mes) && d.toString() < hoy) {
            val f = d.toString(); if (f >= casa.desde && d.dayOfWeek.value in casa.habituales && f !in anotados && f !in casa.vistos) l += f
            d = d.plusDays(1)
        }
        return l
    }

    fun abiertos(mes: String, hoy: String): List<Dia> = dias(mes).filter { it.fecha < hoy && !Calculo.completo(it) }

    /** Correcciones que quien paga todavía no miró ni preguntó. Incluye las de meses anteriores. */
    fun porRevisar(): List<String> = libro.asientos.map { it.fecha }.distinct().filter { f -> libro.correccion(f).let { it > (casa.vistos[f] ?: 0) && it > (casa.preguntas[f] ?: 0) } }.sorted()

    /** Preguntas sin contestar. Se contestan diciendo que está bien o corrigiendo el día. */
    fun sinContestar(respuestas: Map<String, Int>): List<String> =
        casa.preguntas.filter { (f, n) -> (respuestas[f] ?: 0) < n && (libro.historial(f).lastOrNull()?.n ?: 0) <= n && (casa.vistos[f] ?: 0) < n }.keys.sorted()

    /** Lo que cambió en meses cerrados y todavía no se ajustó en otro cierre. Por mes. */
    fun ajustesPendientes(mes: String): Map<String, Double> = casa.cierres.filterKeys { it < mes }.mapValues { (m, c) ->
        val yaLlevado = casa.cierres.values.sumOf { it.llevado[m] ?: 0.0 }
        Calculo.r2(liquidar(m).total - c.l.total - yaLlevado)
    }.filterValues { it != 0.0 }

    /** Lo que se paga por el mes: cerrado, el total fijo; abierto, lo calculado más los ajustes de meses cerrados. */
    fun total(mes: String): Double = casa.cierres[mes]?.total ?: Calculo.r2(liquidar(mes).total + ajustesPendientes(mes).values.sum())

    /** Por qué todavía no se puede cerrar. Vacío si se puede. */
    fun trabas(mes: String, hoy: String, respuestas: Map<String, Int>): List<String> = buildList {
        if (dias(mes).isEmpty()) add("No hay nada anotado en ${Textos.mes("$mes-01")}.")
        val hasta = if (hoy.take(7) > mes) LocalDate.parse(fin(mes)).plusDays(1).toString() else hoy
        abiertos(mes, hasta).size.let { if (it > 0) add(if (it == 1) "Hay un día sin la salida." else "Hay $it días sin la salida.") }
        vacios(mes, hasta).size.let { if (it > 0) add(if (it == 1) "Hay un día sin novedades." else "Hay $it días sin novedades.") }
        porRevisar().size.let { if (it > 0) add(if (it == 1) "Hay una corrección para revisar." else "Hay $it correcciones para revisar.") }
        if (sinContestar(respuestas).isNotEmpty()) add("Hay preguntas sin contestar.")
        if (casa.acuerdo.modo != Modo.MANUAL && casa.confirmado < mes) add("Falta el valor hora de ${Textos.mes("$mes-01")}.")
    }

    fun cerrar(mes: String, hoy: String): Casa = Cierre(liquidar(mes), hoy, ajustesPendientes(mes)).let { c ->
        casa.con("Se cerró ${Textos.mes("$mes-01")}: ${Textos.plata(c.total, 2)}.") { copy(cierres = cierres + (mes to c)) }
    }

    /**
     * La cuota del aguinaldo: un porcentaje del mejor mes del semestre, contando el que está en curso y los
     * que todavía no se cerraron. Si entró con el semestre empezado, va en proporción a los días.
     */
    fun aguinaldo(mes: String, hoy: String): Double {
        val meses = generateSequence(semestre(mes)) { siguiente(it) }.takeWhile { it < mes }.map { casa.cierres[it]?.l?.total ?: liquidar(it).total }.toList()
        val actual = casa.cierres[mes]?.l?.total ?: proyectar(mes, hoy).total
        // Lo cargado a mano es de antes de usar la app: vale solo para el semestre en que se empezó.
        val aMano = if (semestre(casa.desde.take(7)) == semestre(mes)) casa.mejorMes else 0.0
        return Calculo.r2((meses + actual + aMano).max() * casa.reglasDe(mes).sacPct / 100 * proporcion(mes))
    }

    /** Qué parte del semestre abarca el trabajo: 1 si ya trabajaba cuando empezó. */
    fun proporcion(mes: String): Double {
        val ini = LocalDate.parse(semestre(mes) + "-01"); val fin = ini.plusMonths(6); val ingreso = LocalDate.parse(casa.reglasDe(mes).ingreso)
        fun dias(a: LocalDate) = java.time.temporal.ChronoUnit.DAYS.between(a, fin).toDouble()
        return if (ingreso <= ini) 1.0 else (dias(ingreso) / dias(ini)).coerceIn(0.0, 1.0)
    }

    companion object {
        fun fin(mes: String): String = YearMonth.parse(mes).atEndOfMonth().toString()
        fun siguiente(mes: String): String = YearMonth.parse(mes).plusMonths(1).toString()
        fun anterior(mes: String): String = YearMonth.parse(mes).minusMonths(1).toString()
        /** El primer mes de su semestre: enero o julio. */
        fun semestre(mes: String): String = mes.take(5) + if (mes.substring(5) <= "06") "01" else "07"

        /**
         * Los días y horas que se repiten. Con cuatro semanas de datos propone un cambio si un día de la
         * semana se trabajó al menos tres de las cuatro, o si uno habitual casi no se trabajó. null si
         * no hay nada que proponer.
         */
        fun proponer(libro: Libro, actuales: Map<Int, Double>, hoy: String): Map<Int, Double>? {
            val fin = LocalDate.parse(hoy); val ini = fin.minusDays(28).toString()
            val l = libro.dias().filter { it.fecha in ini..fin.minusDays(1).toString() }
            if (libro.dias().none { it.fecha <= fin.minusDays(21).toString() }) return null
            val porDia = l.filter { it.tipo == Tipo.TRABAJO && Calculo.completo(it) }.groupBy { LocalDate.parse(it.fecha).dayOfWeek.value }
            val ausencias = l.filter { it.tipo == Tipo.FERIADO || it.tipo == Tipo.ENFERMA || it.tipo == Tipo.VACACIONES }.groupBy { LocalDate.parse(it.fecha).dayOfWeek.value }
            val n = (1..7).mapNotNull { d ->
                val t = porDia[d] ?: emptyList(); val a = ausencias[d]?.size ?: 0
                val horas = t.map { Calculo.redondear(Calculo.minutos(it), Redondeo.CERCANA) }.sorted().let { if (it.isEmpty()) 0.0 else it[it.size / 2] }
                when { t.size >= 3 && horas > 0 -> d to horas; d in actuales && t.size + a >= 2 -> d to actuales.getValue(d); else -> null }
            }.toMap()
            return n.takeIf { it.isNotEmpty() && it != actuales }
        }
    }
}
