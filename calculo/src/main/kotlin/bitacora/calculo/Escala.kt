package bitacora.calculo

/** Las categorías del personal de casas particulares, con un resumen de qué abarca cada una. */
enum class Categoria(val nombre: String, val detalle: String) {
    GENERALES("Tareas generales", "limpieza, ropa, cocina de todos los días"), CUIDADO("Cuidado de personas", "chicos, personas mayores o enfermas"), ESPECIFICAS("Tareas específicas", "solo cocina, u otra especialidad"),
    SUPERVISION("Supervisión", "coordina a dos o más personas"), CASEROS("Caseros", "vive en la casa y la cuida")
}

/** Valor por hora de una categoría. Caseros no tiene «con retiro». */
data class Par(val conRetiro: Double?, val sinRetiro: Double?)

/** La escala de un mes, tal como se leyó de la fuente. Puede venir incompleta o mal. */
typealias Escala = Map<Categoria, Par>

enum class Modo { AUMENTOS, ESCALA, MANUAL }

/** Lo que la casa eligió para el valor hora. */
data class Acuerdo(val modo: Modo, val categoria: Categoria, val conRetiro: Boolean, val plus: Double = 0.0, val zona: Double = 0.0)

/** Qué hacer cuando llega una escala nueva. Solo [Aplicar] cambia el valor sin preguntar. */
sealed class Decision {
    /** La escala no pasó los controles: no se aplica y se pregunta. */
    data class NoCierra(val fallas: List<String>) : Decision()
    /** El valor se carga a mano: se avisa el mínimo nuevo. */
    data class AMano(val minimo: Double) : Decision()
    /** La actualización automática está apagada: se avisa cuánto daría. */
    data class Apagada(val sugerido: Double) : Decision()
    /** Daría menos que el valor actual. La app nunca baja el valor sola. */
    data class Baja(val sugerido: Double) : Decision()
    data class Aplicar(val valor: Double) : Decision()
}

object Escalas {
    /** La escala con la que arranca la app sin internet: ARCA, diciembre de 2026. La reemplaza la primera que lea. */
    const val MES_INICIAL = "2026-12"
    val INICIAL: Escala = mapOf(Categoria.GENERALES to Par(4237.25, 4518.27), Categoria.CUIDADO to Par(4518.27, 4997.36), Categoria.ESPECIFICAS to Par(4770.72, 5175.33),
        Categoria.SUPERVISION to Par(5002.21, 5424.5), Categoria.CASEROS to Par(null, 4518.27))

    private val CON_DOS = listOf(Categoria.GENERALES, Categoria.CUIDADO, Categoria.ESPECIFICAS, Categoria.SUPERVISION)

    private fun numero(n: Double): String = if (n == Math.rint(n)) n.toLong().toString() else n.toString()

    /**
     * Controles para no aplicar una lectura equivocada, por ejemplo con las columnas invertidas.
     * Devuelve los motivos por los que la escala [nueva] no cierra; vacío si pasa todos.
     */
    fun controlar(nueva: Escala, vigente: Escala, mes: String, esperado: String, topePct: Double): List<String> {
        val f = ArrayList<String>()
        if (mes != esperado) f += "El mes de la escala no es el esperado."
        fun positivo(x: Double?) = x != null && x > 0
        if (CON_DOS.any { !(positivo(nueva[it]?.conRetiro) && positivo(nueva[it]?.sinRetiro)) } || !positivo(nueva[Categoria.CASEROS]?.sinRetiro)) {
            f += "Faltan categorías o valores."; return f
        }
        fun con(e: Escala, k: Categoria) = e.getValue(k).conRetiro!!
        fun sin(e: Escala, k: Categoria) = e.getValue(k).sinRetiro!!
        if (CON_DOS.any { con(nueva, it) >= sin(nueva, it) }) f += "«Con retiro» aparece igual o más alto que «sin retiro»."
        if (!(sin(nueva, Categoria.GENERALES) == con(nueva, Categoria.CUIDADO) && con(nueva, Categoria.CUIDADO) == sin(nueva, Categoria.CASEROS)))
            f += "No coinciden tres valores que en las escalas de 2026 siempre son iguales."
        val q = CON_DOS.flatMap { listOf(con(nueva, it) / con(vigente, it) - 1, sin(nueva, it) / sin(vigente, it) - 1) }
        val a = q.min() * 100; val b = q.max() * 100
        if (a < 0) f += "Algún valor baja respecto del mes anterior."
        if (b > topePct) f += "El aumento supera el tope de ${numero(topePct)}%."
        if (b - a > 2) f += "Las categorías aumentan en proporciones muy distintas."
        return f
    }

    /** El mínimo legal para ese acuerdo según una escala. */
    fun minimo(a: Acuerdo, e: Escala): Double {
        val p = e.getValue(a.categoria)
        val base = (if (a.conRetiro) p.conRetiro else p.sinRetiro) ?: p.sinRetiro!!
        return Calculo.r2(base * (1 + a.zona / 100))
    }

    /** El valor que correspondería con la escala nueva. null si el valor se carga a mano. */
    fun sugerido(a: Acuerdo, valorActual: Double, nueva: Escala, anterior: Escala): Double? = when (a.modo) {
        Modo.MANUAL -> null
        Modo.ESCALA -> Calculo.r2(minimo(a, nueva) * (1 + a.plus / 100))
        Modo.AUMENTOS -> Calculo.r2(valorActual * minimo(a, nueva) / minimo(a, anterior))
    }

    fun decidir(a: Acuerdo, valorActual: Double, nueva: Escala, anterior: Escala, mes: String, esperado: String, topePct: Double, automatica: Boolean): Decision {
        val fallas = controlar(nueva, anterior, mes, esperado, topePct)
        if (fallas.isNotEmpty()) return Decision.NoCierra(fallas)
        val s = sugerido(a, valorActual, nueva, anterior) ?: return Decision.AMano(minimo(a, nueva))
        if (!automatica) return Decision.Apagada(s)
        return if (s < valorActual) Decision.Baja(s) else Decision.Aplicar(s)
    }
}
