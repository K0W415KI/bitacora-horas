package bitacora.app

import android.view.View
import android.widget.TextView
import bitacora.calculo.Calculo
import bitacora.calculo.Cuentas
import bitacora.calculo.Textos
import bitacora.calculo.Tipo
import bitacora.calculo.Viatico
import bitacora.nucleo.Rol
import bitacora.ui.Estilo
import bitacora.ui.Kit
import bitacora.ui.Paleta

private const val POR_HOJA = 6

/** Mes a mes: cómo fue cada mes trabajado, con lo que regía entonces. Lo ven los dos; quien trabaja, con montos solo si se los comparten. */
class Historia(private val a: MainActivity) {
    private val k get() = a.k
    private val v get() = a.v
    private val paga get() = v.rol == Rol.RECIBE
    private val monto get() = v.cuentas != null && (paga || v.casa?.veMonto == true)
    private val actual get() = Reloj.mes()

    private fun nombre(m: String) = Textos.mes("$m-01") + if (m.take(4) != actual.take(4)) " ${m.take(4)}" else ""
    private fun String.mayus() = replaceFirstChar { it.uppercase() }

    /** Los meses con algo anotado, del más viejo al más nuevo. */
    fun meses(): List<String> = (v.nodo.libro.dias().map { it.fecha.take(7) } + (v.casa?.cierres?.keys ?: emptySet())).filter { it <= actual }.distinct().sorted()
    private fun horas(m: String): Double = v.casa?.cierres?.get(m)?.l?.horas ?: v.horasDelMes(m)
    private fun cuanto(m: String): Double = if (monto) v.cuentas!!.total(m) else horas(m)
    private fun escrito(x: Double) = if (monto) Textos.plata(x) else Textos.horas(x)

    /** La lista, de a seis. [salteados]: cuántos de los más nuevos ya se vieron. */
    fun lista(salteados: Int = 0, volver: () -> Unit) {
        val todos = meses(); val van = todos.dropLast(salteados).takeLast(POR_HOJA).reversed()
        val col = a.hoja("Mes a mes", if (todos.isEmpty()) "Todavía no hay ningún mes con días anotados." else "Tocá un mes para ver cómo se calculó.".let { if (monto) it else "Tocá un mes para ver cómo fue." }, volver)
        val mayor = todos.maxOfOrNull { cuanto(it) } ?: 0.0
        van.forEachIndexed { i, m ->
            val x = cuanto(m)
            col.addView(k.ajuste(nombre(m).mayus(), escrito(x) + if (m == actual && v.casa?.cierres?.containsKey(m) != true) ", hasta hoy" else "") { mes(m) { lista(salteados, volver) } }.apply {
                // El fondo es una barra: de un vistazo se ve qué mes fue más alto.
                background = k.barraDeFondo(if (mayor > 0) (x / mayor).coerceIn(0.0, 1.0).toFloat() else 0f); (getChildAt(1) as TextView).setTextColor(Paleta.tinta); if (i == 0) layoutParams = k.ancho(24)
            })
        }
        val hayMas = todos.size > salteados + POR_HOJA
        if (!hayMas && salteados == 0) { a.pie(col); return }
        a.pie(col, k.fila(k.boton("Volver", Estilo.TONAL) { volver() }, if (hayMas) k.boton("Anteriores", Estilo.TONAL) { lista(salteados + POR_HOJA, volver) } else k.boton("Últimos", Estilo.TONAL) { lista(0, volver) }), volver = false)
    }

    /** Un mes: con qué se calculó y cuánto cambió contra el anterior. */
    private fun mes(m: String, volver: () -> Unit) {
        val casa = v.casa; val cierre = casa?.cierres?.get(m); val todos = meses(); val i = todos.indexOf(m); val aca = { mes(m, volver) }
        val col = a.hoja(nombre(m).mayus(), if (cierre != null) "Cerrado el ${Textos.numeroDeDia(cierre.fecha)}." else if (m == actual) "Lo que va hasta hoy." else "Sin cerrar todavía.", volver)
        col.addView(k.dato("Días trabajados", "${v.nodo.libro.dias().count { it.fecha.startsWith(m) && it.tipo == Tipo.TRABAJO }}").apply { layoutParams = k.ancho(16) })
        col.addView(k.dato("Horas", Textos.horas(horas(m)), !monto))
        if (monto) {
            val q = v.cuentas!!; val l = cierre?.l ?: q.liquidar(m); val r = casa!!.reglasDe(m); val aj = (cierre?.llevado ?: q.ajustesPendientes(m)).values.sum()
            val hasta = minOf(Cuentas.fin(m), Reloj.hoy()); val desde = casa.valorEn("$m-01"); val fin = casa.valorEn(hasta)
            col.addView(k.dato("Valor de la hora", if (desde == fin) Textos.plata(fin, 2) else "${Textos.plata(desde)} a ${Textos.plata(fin)}"))
            col.addView(k.dato("Antigüedad, ${Textos.numero(l.pctAntiguedad)}%", Textos.plata(l.antiguedad, 2)))
            val via = if (r.viaTipo == Viatico.PORCENTAJE) "${Textos.numero(r.via)}%" else "${Textos.plata(r.viaMonto)} por día"
            col.addView(k.dato("Viáticos, $via", Textos.plata(l.viaticos, 2)))
            (l.recargo + l.extra).let { if (it != 0.0) col.addView(k.dato("Feriados y horas extras", Textos.plata(it, 2))) }
            (l.unica + aj).let { if (it != 0.0) col.addView(k.dato("Sumas y ajustes", Textos.plata(Calculo.r2(it), 2))) }
            col.addView(k.dato("Total", Textos.plata(q.total(m), 2), true))
        }
        // El mes en curso está a medias: compararlo daría siempre que bajó.
        if (i > 0 && (m != actual || cierre != null)) {
            val ant = todos[i - 1]; val x = cuanto(ant); val d = cuanto(m) - x
            val t = if (Math.abs(d) < 0.01) "Igual que ${nombre(ant)}." else "${escrito(Math.abs(d))} ${if (d > 0) "más" else "menos"} que ${nombre(ant)}."
            col.addView(k.texto(t, 16f, 600, Paleta.petroleo, 12))
        }
        val pasar = listOfNotNull(todos.getOrNull(i - 1)?.let { x -> k.boton(nombre(x).mayus(), Estilo.TONAL) { mes(x, volver) }.apply { contentDescription = "Mes anterior: ${nombre(x)}"; setCompoundDrawables(a.icono(R.drawable.ic_izquierda, Paleta.petroleo), null, null, null) } },
            todos.getOrNull(i + 1)?.let { x -> k.boton(nombre(x).mayus(), Estilo.TONAL) { mes(x, volver) }.apply { contentDescription = "Mes siguiente: ${nombre(x)}"; setCompoundDrawables(null, null, a.icono(R.drawable.ic_derecha, Paleta.petroleo), null) } })
        val dias = k.boton("Ver los días", Estilo.TONAL) { if (paga) a.paga.dias(m) else a.trabaja.miMes(m) }
        a.pie(col, *listOfNotNull<View>(if (pasar.isEmpty()) null else k.fila(*pasar.toTypedArray()), if (paga) k.fila(dias, k.boton("De dónde sale", Estilo.TONAL) { a.paga.mesVisto = if (m == actual) "" else m; a.paga.detalle(aca) }) else dias).toTypedArray())
    }
}
