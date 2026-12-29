package bitacora.app

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import bitacora.calculo.Calculo
import bitacora.calculo.Casa
import bitacora.calculo.Cuentas
import bitacora.calculo.Dia
import bitacora.calculo.Modo
import bitacora.calculo.Textos
import bitacora.ui.Estilo
import bitacora.ui.Paleta

/** Las pantallas de quien paga: cuánto va el mes, de dónde sale, día por día, y el cierre. */
class Paga(private val a: MainActivity) {
    private val k get() = a.k
    private val v get() = a.v
    /** El mes que se mira. Vacío: el actual. */
    var mesVisto = ""
    private val mes get() = mesVisto.ifEmpty { Reloj.mes() }
    private fun nombre(m: String) = Textos.mes("$m-01")

    fun principal(animar: Boolean = true) {
        val casa = v.casa; if (casa == null) { esperando(); return }
        val q = v.cuentas!!; val hoy = Reloj.hoy(); val m = mes; val actual = m == hoy.take(7); val cierre = casa.cierres[m]; val l = cierre?.l ?: q.liquidar(m); val total = q.total(m)
        val col = k.pantalla(arriba = Paleta.profundo, abajo = Paleta.fondo, relleno = false, animar = animar).apply { setBackgroundColor(Paleta.profundo) }
        val arriba = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(k.dp(20), k.dp(10), k.dp(20), k.dp(14)) }
        fun blanco(s: String, sp: Float, peso: Int = 400, arriba: Int = 4) = k.texto(s, sp, peso, Color.WHITE, arriba).apply { gravity = Gravity.CENTER }
        val varias = Datos.vinculos(a).size > 1; val enCentro = a.inicio.calendario
        val nombre = k.enlace(v.otro + if (varias) "  ▾" else "", Color.WHITE) { a.elegir() }.apply { if (!varias) { setOnClickListener(null); isClickable = false; isFocusable = false; background = null }; paintFlags = 0; textSize = 19f; typeface = k.letra(600); setSingleLine(); ellipsize = android.text.TextUtils.TruncateAt.END; layoutParams = k.parte() }
        arriba.addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; layoutParams = k.ancho(0); addView(View(a), LinearLayout.LayoutParams(k.dp(52), 1)); addView(nombre); addView(a.engranaje(Color.WHITE) { a.ajustes.menu() }) })
        // El mes, con flechas para mirar los anteriores.
        val primero = minOf(casa.desde.take(7), v.nodo.libro.dias().firstOrNull()?.fecha?.take(7) ?: "9999")
        fun flecha(s: String, que: String, a0: String, si: Boolean) = k.boton(s) { mesVisto = if (a0 == Reloj.mes()) "" else a0; a.inicio(false) }.apply {
            contentDescription = que; textSize = 20f; setTextColor(Color.WHITE); background = k.fondo(Color.parseColor("#1F565D"), 14, onda = 0x55FFFFFF); layoutParams = LinearLayout.LayoutParams(k.dp(52), k.dp(48)); minHeight = k.dp(48); minimumHeight = k.dp(48); if (!si) visibility = View.INVISIBLE
        }
        arriba.addView(LinearLayout(a).apply {
            gravity = Gravity.CENTER_VERTICAL; layoutParams = k.ancho(2); addView(flecha("←", "Mes anterior", Cuentas.anterior(m), m > primero))
            addView(blanco(nombre(m).replaceFirstChar { it.uppercase() } + (if (m.take(4) != hoy.take(4)) " " + m.take(4) else ""), 18f, 500, 0).apply { gravity = Gravity.CENTER; layoutParams = k.parte() }); addView(flecha("→", "Mes siguiente", Cuentas.siguiente(m), !actual))
        })
        arriba.addView(k.resorte())
        arriba.addView(blanco(if (cierre != null) "Total, cerrado" else "A pagar con lo recibido, estimado", 15f, arriba = 0).apply { alpha = 0.9f })
        arriba.addView(blanco(Textos.plata(total), if (enCentro) 32f else if (total >= 1e7) 38f else 46f, 700, 2).apply { setSingleLine(); letterSpacing = -0.02f })
        val d = v.nodo.libro.vigente(hoy).takeIf { actual }
        arriba.addView(blanco(Textos.horas(l.horas) + if (cierre == null && d != null && !Calculo.completo(d)) ". Hoy llegó a las ${d.tramos.last().entra}" else "", 17f, 500))
        if (enCentro) arriba.addView(a.inicio.mes(m, faltan(m)) { dias(m) })
        if (Dato.ESTIMADO in a.inicio.datos && cierre == null && actual && casa.habituales.isNotEmpty()) arriba.addView(LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; layoutParams = k.ancho(0); tag = bitacora.ui.Kit.OPCIONAL
            val p = q.proyectar(m, hoy); addView(barra(if (p.total > 0) (l.total / p.total).toFloat() else 0f)); addView(blanco("Si ${nombre(m)} sigue como siempre: ${Textos.plata(Calculo.r2(total - l.total + p.total))}", 15f, arriba = 8))
        })
        a.inicio.renglon(m) { d -> when (d) { Dato.HORA -> a.ajustes.valor(); Dato.AGUINALDO -> detalle(); Dato.PASADO -> dias(Cuentas.anterior(m)); else -> dias(m) } }?.let { arriba.addView(it) }
        arriba.addView(k.resorte()); col.addView(arriba, k.elastico())

        val base = a.trabaja.base(); val vacios = q.vacios(m, hoy)
        base.addView(k.texto(if (a.aviso.isNotEmpty()) a.aviso else {
            (if (v.nodo.estado.recibido == 0L) "Todavía no llegó nada del teléfono de ${v.otro}." else "Último dato: ${cuando(v.nodo.estado.recibido)}, por ${v.nodo.estado.recibidoPor}.") +
                (if (vacios.isEmpty()) "" else if (vacios.size > 2) " Sin novedades de ${vacios.size} días." else " Sin novedades del " + vacios.joinToString(" ni del ") { Textos.bajo(it) } + ".")
        }, 16f, color = if (a.aviso.isNotEmpty()) Paleta.tinta else Paleta.suave, arriba = 0).apply { maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END })
        a.trabaja.amarillo(base, faltas(casa, q, hoy))
        val sale = k.opcion("De dónde sale", "") { detalle() }; val fin = k.opcion(if (cierre == null) "Cerrar ${nombre(m)}" else "Guardar en PDF", "") { if (cierre == null) cerrar() else pdf() }
        if (enCentro) base.addView(k.fila(sale, fin, arriba = 12)) // el calendario ya está a la vista
        else { base.addView(k.fila(sale, k.opcion("Calendario", "") { dias(m) }, arriba = 12)); base.addView(k.fila(fin, arriba = 8)) }
        col.addView(base)
    }

    private fun barra(x: Float): View = LinearLayout(a).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, k.dp(12)).apply { topMargin = k.dp(12) }; fun f(c: Int) = GradientDrawable().apply { cornerRadius = k.dpf(6f); setColor(c) }
        background = f(Color.parseColor("#2F6B72")); val p = x.coerceIn(0f, 1f); addView(View(a).apply { background = f(Color.WHITE) }, LinearLayout.LayoutParams(0, k.dp(12), p)); addView(View(a), LinearLayout.LayoutParams(0, 1, 1 - p))
    }

    fun cuando(t: Long): String {
        val d = java.time.Instant.ofEpochMilli(t).atZone(java.time.ZoneId.systemDefault()); val f = d.toLocalDate().toString(); val h = Textos.hora(d.hour * 60 + d.minute); val hoy = Reloj.hoy()
        return when { f == hoy -> "hoy, $h"; f == java.time.LocalDate.parse(hoy).minusDays(1).toString() -> "ayer, $h"; else -> "el ${Textos.bajo(f)}, $h" }
    }

    /** Teléfono nuevo de quien paga: los valores todavía no volvieron. */
    private fun esperando() {
        val col = k.pantalla(); col.addView(k.titulo(if (v.nodo.vinculado) "Esperando los datos de ${v.otro}" else "Falta vincular el teléfono de ${v.otro}"))
        col.addView(k.texto(if (v.nodo.vinculado) "Vuelven solos cuando los dos teléfonos se conecten. Si están juntos, se pueden pasar ahora con un código." else "Con los dos teléfonos juntos, escaneá el código del otro.", 16f, color = Paleta.suave))
        a.pie(col, *listOfNotNull(if (Datos.vinculos(a).size > 1) k.boton("Ver otra casa o persona", Estilo.TONAL) { a.elegir() } else null, if (v.nodo.vinculado) k.boton("Pasar con un código") { a.alta.conCodigo() } else null,
            k.boton(if (v.nodo.vinculado) "Vincular de nuevo" else "Vincular", if (v.nodo.vinculado) Estilo.TONAL else Estilo.PRINCIPAL) { a.alta.vincular() }).toTypedArray(), volver = false)
    }

    // Lo que falta

    private fun faltas(casa: Casa, q: Cuentas, hoy: String): List<Falta> = buildList {
        val m = hoy.take(7); val n = v.nodo
        if (!n.vinculado) add(Falta("Falta vincular el teléfono de ${v.otro}", "Vincular") { a.alta.buzon { a.alta.vincular() } })
        if (n.estado.conflicto) add(Falta("Los registros no coinciden", "Ver") { conflicto() })
        Actualizador.novedad(v)?.let { x -> add(Falta(x.titulo, "Ver") { novedad(x) }) }
        q.porRevisar().let { l -> l.firstOrNull()?.let { f -> add(Falta("${v.otro} corrigió el ${Textos.bajo(f)}" + if (l.size > 1) " (1 de ${l.size})" else "", "Revisar") { revisar(f) }) } }
        val ant = Cuentas.anterior(m); if (ant !in casa.cierres && ant >= casa.desde.take(7) && q.dias(ant).isNotEmpty() && mes == m) add(Falta("Falta cerrar ${nombre(ant)}", "Ver") { mesVisto = ant; a.inicio() })
        q.abiertos(mes, hoy).firstOrNull()?.let { d -> add(Falta("Falta la salida del ${Textos.bajo(d.fecha)}", "Ver") {
            a.pie(a.hoja("Falta la salida del ${Textos.bajo(d.fecha)}", if (d.noRecuerda) "${v.otro} no la recuerda. Háblenlo y se completa desde su teléfono. Hasta entonces, ese día no suma." else "No suma hasta que ${v.otro} la complete. Ya le aparece en su pantalla."))
        }) }
        if (casa.acuerdo.modo != Modo.MANUAL && casa.confirmado < m) add(Falta("Falta el valor hora de ${nombre(m)}", "Ver") { faltaEscala() })
        Cuentas.proponer(n.libro, casa.habituales, hoy)?.takeIf { it.toString() != v.p.getString("noHab", "") }?.let { p -> add(Falta("¿Cambiaron los días habituales?", "Ver") { proponer(p) }) }
        if (n.vinculado && (Permisos.faltan(a).isNotEmpty() || Permisos.faltaFondo(a))) add(Falta("Falta un permiso para recibir los datos", "Dar") { a.permisos { a.inicio(); if (Permisos.faltan(a).isNotEmpty()) a.ajustesDelTelefono() } })
        if (n.vinculado && casa.habituales.isEmpty() && !v.p.getBoolean("sinFijos", false)) add(Falta("¿Qué días viene ${v.otro}?", "Elegir") {
            a.pie(a.hoja("¿Qué días viene ${v.otro}?", "Con los días y horas de siempre, la app te avisa si falta anotar uno y te estima cuánto vas a pagar a fin de mes."),
                k.boton("Elegir los días") { a.ajustes.habituales() }, k.boton("No tiene días fijos", Estilo.TONAL) { v.p.edit().putBoolean("sinFijos", true).apply(); a.inicio() })
        })
        a.faltaEnOtra()?.let { add(it) }
        a.faltaVersion()?.let { add(it) }
    }

    private fun conflicto() {
        val col = a.hoja("Los registros no coinciden", "Lo que mandó el teléfono de ${v.otro} no sigue a lo que ya tenías, así que no se tomó. Lo tuyo no cambió. Suele pasar si se reinstaló la app en ese teléfono sin vincularlo de nuevo.")
        a.pie(col, k.boton("Vincular de nuevo") { a.alta.vincular() })
    }

    private fun revisar(f: String) {
        val n = v.nodo.libro.correccion(f); val d = v.nodo.libro.vigente(f); val visto = v.casa?.vistos?.get(f) ?: 0
        val antes = v.nodo.libro.antesDeCorregir(f, visto)
        val col = a.hoja("${v.otro} corrigió el ${Textos.bajo(f)}")
        col.addView(k.tarjeta().apply { layoutParams = k.ancho(16); addView(k.dato("Ahora", Textos.detalleOtro(d), true)); addView(k.dato("Antes", Textos.detalleOtro(antes))) })
        if (v.nodo.libro.dudosa(f)) col.addView(k.texto("Hora a revisar: el reloj del teléfono estaba cambiado cuando lo anotó.", 16f, 500, arriba = 12))
        a.pie(col, k.boton("Está bien") { v.configurar { c -> c.con { copy(vistos = vistos + (f to n)) } }; a.inicio() }, k.boton("Preguntarle", Estilo.TONAL) { preguntar(f) })
    }
    private fun preguntar(f: String) { val n = v.nodo.libro.historial(f).last().n; v.configurar { c -> c.con { copy(preguntas = preguntas + (f to n)) } }; a.listo("Le preguntamos a ${v.otro} por el ${Textos.bajo(f)}.") }

    private fun novedad(x: Actualizador.Novedad) {
        val col = a.hoja(x.titulo, x.texto)
        a.pie(col, *listOfNotNull(if (x.aMano) k.boton("Cargar a mano") { a.ajustes.valorAMano() } else null,
            k.boton("Entendido", if (x.aMano) Estilo.TONAL else Estilo.PRINCIPAL) { Actualizador.vista(v, x); a.inicio() },
            if (x.antes != null) k.boton("Volver al anterior", Estilo.TONAL) { Actualizador.volverAtras(v, x); a.listo("Se volvió al valor anterior.") } else null).toTypedArray(), volver = false)
    }

    private fun faltaEscala() {
        val casa = v.casa!!; val m = Reloj.mes(); val col = a.hoja("Falta el valor hora de ${nombre(m)}", "La escala de ${nombre(m)} todavía no se leyó. Mientras tanto rige ${Textos.plata(casa.valorEn(Reloj.hoy()), 2)} la hora. Cuando llegue, se recalcula desde el día 1.")
        val nota = k.texto("", 16f, 500, arriba = 12); col.addView(nota)
        a.pie(col, k.boton("Buscar ahora") { nota.text = "Buscando…"; Actualizador.buscar(a) { nota.text = it; if (Actualizador.novedad(v) != null) a.inicio() } }, k.boton("Cargar a mano", Estilo.TONAL) { a.ajustes.valorAMano() },
            k.boton("Seguir con el valor actual", Estilo.TONAL) { v.configurar { c -> c.con("${nombre(m).replaceFirstChar { it.uppercase() }} sigue con el valor hora anterior.") { copy(confirmado = m) } }; a.inicio() })
    }

    private fun proponer(p: Map<Int, Double>) {
        val col = a.hoja("¿Cambiaron los días habituales?", "En las últimas cuatro semanas ${v.otro} vino estos días. Sirven para avisarte si falta anotar uno y para estimar el mes.")
        (1..7).filter { it in p || it in v.casa!!.habituales }.forEachIndexed { i, d -> col.addView(k.dato(Textos.dia(d), (p[d]?.let { Textos.horas(it) } ?: "no viene") + (v.casa!!.habituales[d].let { if (it == p[d]) "" else if (it == null) " (nuevo)" else " (antes ${Textos.horas(it)})" })).apply { if (i == 0) layoutParams = k.ancho(14) }) }
        a.pie(col, k.boton("Sí, actualizarlos") { v.configurar { c -> c.con("Cambiaron los días y horas habituales.") { copy(habituales = p) } }; a.inicio() }, k.boton("No, dejarlos como están", Estilo.TONAL) { v.p.edit().putString("noHab", p.toString()).apply(); a.inicio() }, volver = false)
    }

    // De dónde sale, día por día

    private fun detalle() {
        val casa = v.casa!!; val q = v.cuentas!!; val m = mes; val c = casa.cierres[m]; val l = c?.l ?: q.liquidar(m); val r = casa.reglasDe(m); val aj = c?.llevado ?: q.ajustesPendientes(m)
        val col = a.hoja("De dónde sale", "${nombre(m).replaceFirstChar { it.uppercase() }}, ${if (c != null) "cerrado" else "estimado"}")
        fun p(n: String, x: Double, siempre: Boolean = false) { if (siempre || x != 0.0) col.addView(k.dato(n, Textos.plata(x, 2))) }
        p("${Textos.horas(l.horas)} por valor hora", l.basico, true); p("Recargo por feriado trabajado", l.recargo); p("Recargo por horas extra", l.extra); p("Antigüedad ${Textos.numero(l.pctAntiguedad)}%", l.antiguedad, true)
        p(if (r.viaTipo == bitacora.calculo.Viatico.PORCENTAJE) "Viáticos ${Textos.numero(r.via)}%" else "Viáticos por jornada", l.viaticos); p("Suma por única vez", l.unica); aj.forEach { (x, n) -> p("Ajuste de ${nombre(x)}", n) }
        col.addView(k.dato("Para ${v.otro}", Textos.plata(q.total(m), 2), true))
        col.addView(k.tarjeta().apply {
            layoutParams = k.ancho(16); addView(k.texto("Aparte de ese total", 15f, 600, arriba = 0)); addView(k.dato("Aguinaldo, ${if (m.substring(5) <= "06") "primera" else "segunda"} cuota" + if (q.proporcion(m) < 1) ", proporcional" else "", Textos.plata(q.aguinaldo(m, Reloj.hoy())))); addView(k.dato("Cargas sociales (ARCA)", "Las pagás aparte"))
        })
        a.pie(col, k.boton("Guardar en PDF", Estilo.TONAL) { pdf() })
    }

    private fun marcaDe(d: Dia): String { val casa = v.casa!!; val q = v.cuentas!!; return when { d.fecha in q.sinContestar(v.nodo.estado.respuestas) -> "Le preguntaste. "; d.fecha in q.porRevisar() -> "Corregido. "; v.nodo.libro.dudosa(d.fecha) -> "Hora a revisar. "; else -> "" } + Textos.detalleOtro(d) }
    /** Los días que piden atención: van en amarillo. */
    private fun faltan(m: String): Set<String> = v.cuentas!!.let { q -> (q.vacios(m, Reloj.hoy()) + q.porRevisar() + q.sinContestar(v.nodo.estado.respuestas)).toSet() }
    private fun dias(m: String) {
        mesVisto = if (m == Reloj.mes()) "" else m; val q = v.cuentas!!; val falta = faltan(m)
        a.trabaja.calendario(nombre(m).replaceFirstChar { it.uppercase() } + if (m.take(4) != Reloj.hoy().take(4)) " ${m.take(4)}" else "", Textos.horas((v.casa!!.cierres[m]?.l ?: q.liquidar(m)).horas) + " · " + Textos.plata(q.total(m)), m, falta, false, ::dias, ::marcaDe) { unDia(it) }
    }

    private fun unDia(f: String) {
        val l = v.nodo.libro; val d = l.vigente(f); val volver = { dias(f.take(7)) }
        if (d == null && l.historial(f).isEmpty()) { a.pie(a.hoja(Textos.largo(f), "${v.otro} no anotó nada ese día. Si trabajó, lo puede anotar desde su teléfono tocando ese día en el calendario.", volver)); return }
        val col = a.hoja(Textos.largo(f), listOf(Textos.detalleOtro(d), d?.let { Textos.cuenta(it, v.redondeo(f.take(7))) } ?: "").filter { it.isNotEmpty() }.joinToString(" · "), volver); val h = l.historial(f)
        if (l.dudosa(f)) col.addView(k.texto("Hora a revisar: el reloj del teléfono estaba cambiado cuando lo anotó.", 16f, 500, arriba = 12))
        col.addView(k.tarjeta().apply {
            layoutParams = k.ancho(16); addView(k.texto(if (h.size > 4) "Lo último que se anotó" else "Lo que se anotó", 15f, 600, arriba = 0))
            h.takeLast(4).forEach { x -> addView(k.dato(Textos.detalleOtro(x.dia).let { if (x.dia == null) "Lo borró" else it }, java.time.Instant.ofEpochMilli(x.creado).atZone(java.time.ZoneId.systemDefault()).let { "%d/%d %02d:%02d".format(it.dayOfMonth, it.monthValue, it.hour, it.minute) })) }
        })
        a.pie(col, k.boton("Preguntarle si está bien", Estilo.TONAL) { preguntar(f) })
    }

    // Cierre

    private fun cerrar() {
        val m = mes; val q = v.cuentas!!; val hoy = Reloj.hoy(); val t = q.trabas(m, hoy, v.nodo.estado.respuestas)
        if (t.isNotEmpty()) { val col = a.hoja("Todavía no se puede cerrar ${nombre(m)}"); t.forEach { col.addView(k.texto("• $it", 17f, arriba = 12)) }; a.pie(col); return }
        val col = a.hoja("Cerrar ${nombre(m)}", (if (m == hoy.take(7) && hoy < Cuentas.fin(m)) "El mes todavía no terminó. Los días que falten van a pasar como ajuste al mes siguiente. " else "") + "Al cerrar, el total queda fijo y no se reabre. Lo que cambie después pasa como ajuste al mes siguiente.")
        col.addView(k.tarjeta().apply { layoutParams = k.ancho(16); addView(k.dato("Total para ${v.otro}", Textos.plata(q.total(m), 2), true)); addView(k.dato("Horas", Textos.horas(q.liquidar(m).horas))) })
        a.pie(col, k.boton("Cerrar ${nombre(m)}") { v.configurar { Cuentas(it, v.nodo.libro).cerrar(m, hoy) }; a.listo("${nombre(m).replaceFirstChar { it.uppercase() }} quedó cerrado.") })
    }

    private fun pdf() { val m = mes; a.guardarPdf("Horas de ${v.otro} $m.pdf", m) }
}
