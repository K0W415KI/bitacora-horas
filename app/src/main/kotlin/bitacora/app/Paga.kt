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
import bitacora.calculo.Tipo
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

    /** Hoy: cuánto va el mes, de un vistazo. Los meses anteriores y el cierre están en Mes. */
    fun principal(animar: Boolean = true) {
        val casa = v.casa; if (casa == null) { if (v.mira) a.familia.esperando() else esperando(); return }
        val q = v.cuentas!!; val hoy = Reloj.hoy(); val m = mes; val cierre = casa.cierres[m]; val l = cierre?.l ?: q.liquidar(m); val total = q.total(m); val enCentro = a.inicio.calendario
        val col = k.pantalla(arriba = Paleta.profundo, abajo = Paleta.fondo, animar = animar, barra = a.barra(Lugar.HOY)).apply { setBackgroundColor(Paleta.profundo) }
        fun blanco(s: String, sp: Float, peso: Int = 500, arriba: Int = 4) = k.texto(s, sp, peso, Color.WHITE, arriba)
        col.addView(a.encabezado(v.otro, "${nombre(m).replaceFirstChar { it.uppercase() }}, ${if (cierre != null) "cerrado" else "hasta hoy"}", Color.WHITE))
        col.addView(blanco(if (cierre != null) "Total" else "A pagar, estimado", 15f, arriba = 24))
        col.addView(blanco(Textos.plata(total), if (total >= 1e7) 38f else if (enCentro) 46f else 54f, 700).apply { setSingleLine(); letterSpacing = -0.02f })
        val dias = v.nodo.libro.dias().count { it.fecha.startsWith(m) && it.tipo == Tipo.TRABAJO }
        col.addView(LinearLayout(a).apply {
            gravity = Gravity.CENTER_VERTICAL; layoutParams = k.ancho(8); addView(blanco(Textos.horas(l.horas) + if (dias == 0) "" else " en " + if (dias == 1) "1 día" else "$dias días", 17f, arriba = 0).apply { layoutParams = k.parte() })
            addView(k.enlace("De dónde sale", Color.WHITE) { detalle() }.apply { textSize = 16f; setPadding(k.dp(8), 0, 0, 0); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = k.dp(12) } })
        })
        v.nodo.libro.vigente(hoy)?.takeIf { !Calculo.completo(it) }?.let { col.addView(blanco("Hoy llegó a las ${it.tramos.last().entra}", 17f, 600, 8)) }
        if (enCentro) col.addView(a.inicio.mes(m, faltan(m)) { dias(m) })
        if (Dato.ESTIMADO in a.inicio.datos && cierre == null && casa.habituales.isNotEmpty()) col.addView(LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; layoutParams = k.ancho(16); tag = bitacora.ui.Kit.OPCIONAL
            val p = q.proyectar(m, hoy); addView(barra(if (p.total > 0) (l.total / p.total).toFloat() else 0f)); addView(blanco("Si ${nombre(m)} sigue como siempre: ${Textos.plata(Calculo.r2(total - l.total + p.total))}", 15f, arriba = 8))
        })
        a.inicio.datos(m, Color.WHITE).forEach { col.addView(it) }
        // Sin el calendario, el lugar lo ocupa la ventana, de borde a borde.
        col.addView(if (enCentro) k.resorte() else bitacora.ui.ParedView(a, true).apply { layoutParams = k.elastico(16).apply { leftMargin = -k.dp(20); rightMargin = -k.dp(20) } }); val vacios = q.vacios(m, hoy)
        col.addView(blanco(if (a.aviso.isNotEmpty()) a.aviso else {
            (if (v.nodo.estado.recibido == 0L) "Todavía no llegó nada del teléfono de ${v.socio}." else if (v.mira) "Lo lleva ${v.socio}. Último dato: ${cuando(v.nodo.estado.recibido)}." else "Último dato: ${cuando(v.nodo.estado.recibido)}, por ${v.nodo.estado.recibidoPor}.") +
                (if (vacios.isEmpty()) "" else if (vacios.size > 2) " Sin novedades de ${vacios.size} días." else " Sin novedades del " + vacios.joinToString(" ni del ") { dicho(it) } + ".")
        }, if (a.aviso.isNotEmpty()) 17f else 15f, arriba = 16).apply { maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END; if (a.aviso.isEmpty()) tag = bitacora.ui.Kit.OPCIONAL })
        a.trabaja.amarillo(faltas(casa, q, hoy))?.let { col.addView(it) }
    }

    private fun barra(x: Float): View = LinearLayout(a).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, k.dp(8)); fun f(c: Int) = GradientDrawable().apply { cornerRadius = k.dpf(4f); setColor(c) }
        background = f(Color.parseColor("#2F6B72")); val p = x.coerceIn(0f, 1f); addView(View(a).apply { background = f(Color.WHITE) }, LinearLayout.LayoutParams(0, k.dp(8), p)); addView(View(a), LinearLayout.LayoutParams(0, 1, 1 - p))
    }

    fun cuando(t: Long): String {
        val d = java.time.Instant.ofEpochMilli(t).atZone(java.time.ZoneId.systemDefault()); val f = d.toLocalDate().toString(); val h = Textos.hora(d.hour * 60 + d.minute); val hoy = Reloj.hoy()
        return when { f == hoy -> "hoy, $h"; f == java.time.LocalDate.parse(hoy).minusDays(1).toString() -> "ayer, $h"; else -> "el ${dicho(f)}, $h" }
    }

    /** Teléfono nuevo de quien paga: los valores todavía no volvieron. */
    private fun esperando() {
        val col = a.hoja(if (v.nodo.vinculado) "Esperando los datos de ${v.otro}" else "Falta vincular el teléfono de ${v.otro}", if (v.nodo.vinculado) "Vuelven solos cuando los dos teléfonos se conecten. Si están juntos, se pueden pasar ahora con un código." else "Con los dos teléfonos juntos, escaneá el código del otro.")
        a.atras = null // es la principal: cuando lleguen los datos se vuelve a pintar sola
        a.pie(col, *listOfNotNull(if (v.nodo.vinculado) k.boton("Pasar con un código") { a.alta.conCodigo() } else null,
            k.boton(if (v.aMedias) "Terminar de vincular" else if (v.nodo.vinculado) "Vincular de nuevo" else "Vincular", if (v.nodo.vinculado) Estilo.TONAL else Estilo.PRINCIPAL) { if (v.nodo.vinculado && !v.aMedias) a.alta.vincular { a.inicio() } else a.pasos.abrir() },
            k.boton("No tengo de dónde recuperarlos", Estilo.TONAL) { sinCopia() },
            if (Datos.vinculos(a).size > 1) k.boton("Ver otra casa o persona", Estilo.TONAL) { a.elegir() } else null).toTypedArray(), volver = false)
    }
    /** Se eligió «cambié de teléfono» por error, o el otro ya no tiene la copia. */
    private fun sinCopia() {
        val v = v; val col = a.hoja("Empezar de cero con ${v.otro}", "Cargás de nuevo su trabajo y el valor de la hora. Si después se vinculan, sus horas llegan igual.")
        a.pie(col, k.boton("Cargar los valores") { a.alta.categoria(v.yo, v.otro, v) { sinCopia() } }, k.boton("Dejar de usar con ${v.otro}", Estilo.TONAL) { a.confirmar("¿Dejar de usar la app con ${v.otro}?", "Se borra de este teléfono. ${v.otro} conserva su copia.", "Borrar de este teléfono", { sinCopia() }) { Datos.quitar(a, v); a.inicio() } })
    }

    // Lo que falta

    private fun faltas(casa: Casa, q: Cuentas, hoy: String): List<Falta> = buildList {
        val m = hoy.take(7); val n = v.nodo
        if (v.mira) {
            if (!n.vinculado) add(Falta("Falta vincular con ${v.socio}", "Escanear") { a.alta.mirar(v) { a.inicio() } })
            a.faltaEnOtra()?.let { add(it) }; a.faltaVersion()?.let { add(it) }; return@buildList
        }
        if (!n.vinculado) add(Falta("Falta vincular el teléfono de ${v.otro}", "Vincular") { a.pasos.abrir() }) else if (v.aMedias) add(Falta("Falta terminar de vincular con ${v.otro}", "Seguir") { a.pasos.abrir() })
        if (n.estado.conflicto) add(Falta("Los registros no coinciden", "Ver") { conflicto() })
        Actualizador.novedad(v)?.let { x -> add(Falta(x.titulo, "Ver") { novedad(x) }) }
        q.porRevisar().let { l -> l.firstOrNull()?.let { f -> add(Falta("${v.otro} corrigió el ${dicho(f)}" + if (l.size > 1) " (1 de ${l.size})" else "", "Revisar") { revisar(f) }) } }
        q.sinCerrar(m)?.let { ant -> add(Falta("Falta cerrar ${nombre(ant)}", "Ver") { dias(ant) }) }
        q.abiertos(mes, hoy).firstOrNull()?.let { d -> add(Falta("Falta la salida del ${dicho(d.fecha)}", "Ver") {
            a.pie(a.hoja("Falta la salida del ${dicho(d.fecha)}", if (d.noRecuerda) "${v.otro} no la recuerda. Háblenlo y se completa desde su teléfono. Hasta entonces, ese día no suma." else "No suma hasta que ${v.otro} la complete. Si trabajó de noche, se completa cuando se va."))
        }) }
        if (casa.acuerdo.modo != Modo.MANUAL && casa.confirmado < m) add(Falta("Falta el valor hora de ${nombre(m)}", "Ver") { faltaEscala() })
        Cuentas.proponer(n.libro, casa.habituales, hoy)?.takeIf { it.toString() != v.p.getString("noHab", "") }?.let { p -> add(Falta("¿Cambiaron los días habituales?", "Ver") { proponer(p) }) }
        if (n.vinculado && (!Permisos.bluetooth(a) || Permisos.faltaFondo(a))) add(Falta("Falta un permiso para recibir los datos", "Dar") { a.darPermisos { a.inicio() } })
        if (n.vinculado && casa.habituales.isEmpty() && !v.p.getBoolean("sinFijos", false)) add(Falta("¿Qué días viene ${v.otro}?", "Elegir") {
            a.pie(a.hoja("¿Qué días viene ${v.otro}?", "Con los días y horas de siempre, la app te avisa si falta anotar uno y te estima cuánto vas a pagar a fin de mes."),
                k.boton("Elegir los días") { a.ajustes.habituales { a.inicio() } }, k.boton("No tiene días fijos", Estilo.TONAL) { v.p.edit().putBoolean("sinFijos", true).apply(); a.inicio() })
        })
        a.faltaEnOtra()?.let { add(it) }
        a.faltaVersion()?.let { add(it) }
        if (n.vinculado) a.faltanAvisos()?.let { add(it) }
    }

    private fun conflicto() {
        val col = a.hoja("Los registros no coinciden", "Lo que mandó el teléfono de ${v.otro} no sigue a lo que ya tenías, así que no se tomó. Lo tuyo no cambió. Suele pasar si se reinstaló la app en ese teléfono sin vincularlo de nuevo.")
        a.pie(col, k.boton("Vincular de nuevo") { a.alta.vincular { conflicto() } })
    }

    private fun revisar(f: String) {
        val n = v.nodo.libro.correccion(f); val d = v.nodo.libro.vigente(f); val visto = v.casa?.vistos?.get(f) ?: 0
        val antes = v.nodo.libro.antesDeCorregir(f, visto)
        val col = a.hoja("${v.otro} corrigió el ${dicho(f)}")
        col.addView(k.tarjeta().apply { layoutParams = k.ancho(24); addView(k.dato("Ahora", Textos.detalleOtro(d), true)); addView(k.dato("Antes", Textos.detalleOtro(antes))) })
        if (v.nodo.libro.dudosa(f)) col.addView(k.texto("Hora a revisar: el reloj del teléfono estaba cambiado cuando lo anotó.", 16f, 500, arriba = 12))
        a.pie(col, k.boton("Está bien") { v.configurar { c -> c.con { copy(vistos = vistos + (f to n)) } }; a.listo("Listo, revisado.") }, k.boton("Preguntarle", Estilo.TONAL) { preguntar(f) })
    }
    private fun preguntar(f: String) { val n = v.nodo.libro.historial(f).last().n; v.configurar { c -> c.con { copy(preguntas = preguntas + (f to n)) } }; a.listo("Le preguntamos a ${v.otro} por el ${dicho(f)}.") }

    private fun novedad(x: Actualizador.Novedad) {
        val col = a.hoja(x.titulo, x.texto)
        a.pie(col, *listOfNotNull(if (x.aMano) k.boton("Cargar a mano") { a.ajustes.valorAMano() } else null,
            k.boton("Entendido", if (x.aMano) Estilo.TONAL else Estilo.PRINCIPAL) { Actualizador.vista(v, x); a.aviso = ""; a.inicio() },
            if (x.antes != null) k.boton(if (x.feriados.isEmpty()) "Volver al anterior" else if (x.feriados.size == 1) "Quitarlo" else "Quitarlos", Estilo.TONAL) { Actualizador.volverAtras(v, x); a.listo(if (x.feriados.isEmpty()) "Se volvió al valor anterior." else "Listo, se quitó.") } else null).toTypedArray(), volver = false)
    }

    private fun faltaEscala() {
        val casa = v.casa!!; val m = Reloj.mes(); val col = a.hoja("Falta el valor hora de ${nombre(m)}", if (m in casa.escalas) "La escala ya llegó, pero el valor no cambió solo. Rige ${Textos.plata(casa.valorEn(Reloj.hoy()), 2)} la hora y el mínimo es ${casa.minimo()?.let { Textos.plata(it, 2) }}."
            else "La escala de ${nombre(m)} todavía no se leyó. Mientras tanto rige ${Textos.plata(casa.valorEn(Reloj.hoy()), 2)} la hora. Cuando llegue, se recalcula desde el día 1.")
        val nota = k.texto("", 16f, 500, arriba = 12); col.addView(nota)
        a.pie(col, *listOfNotNull(if (m in casa.escalas) null else k.boton("Buscar ahora") { nota.text = "Buscando…"; Actualizador.buscar(a) { nota.text = it; if (nota.isAttachedToWindow && Actualizador.novedad(v) != null) a.inicio() } }, k.boton("Cargar a mano", Estilo.TONAL) { a.ajustes.valorAMano() },
            k.boton("Seguir con el valor actual", Estilo.TONAL) { v.configurar { c -> c.con("${nombre(m).replaceFirstChar { it.uppercase() }} sigue con el valor hora anterior.") { copy(confirmado = m) } }; a.inicio() }).toTypedArray())
    }

    private fun proponer(p: Map<Int, Double>) {
        val col = a.hoja("¿Cambiaron los días habituales?", "En las últimas cuatro semanas ${v.otro} vino estos días. Sirven para avisarte si falta anotar uno y para estimar el mes.")
        (1..7).filter { it in p || it in v.casa!!.habituales }.forEachIndexed { i, d -> col.addView(k.dato(Textos.dia(d), (p[d]?.let { Textos.horas(it) } ?: "no viene") + (v.casa!!.habituales[d].let { if (it == p[d]) "" else if (it == null) " (nuevo)" else " (antes ${Textos.horas(it)})" })).apply { if (i == 0) layoutParams = k.ancho(24) }) }
        a.pie(col, k.boton("Sí, actualizarlos") { v.configurar { c -> c.con("Cambiaron los días y horas habituales.") { copy(habituales = p) } }; a.inicio() }, k.boton("No, dejarlos como están", Estilo.TONAL) { v.p.edit().putString("noHab", p.toString()).apply(); a.inicio() }, volver = false)
    }

    // De dónde sale, día por día

    fun detalle(volver: () -> Unit = { a.inicio() }) {
        val casa = v.casa!!; val q = v.cuentas!!; val m = mes; val c = casa.cierres[m]; val l = c?.l ?: q.liquidar(m); val r = casa.reglasDe(m); val aj = c?.llevado ?: q.ajustesPendientes(m)
        val col = a.hoja("De dónde sale", "${nombre(m).replaceFirstChar { it.uppercase() }}, ${if (c != null) "cerrado" else "estimado"}", volver)
        fun p(n: String, x: Double, siempre: Boolean = false) { if (siempre || x != 0.0) col.addView(k.dato(n, Textos.plata(x, 2))) }
        p("${Textos.horas(l.horas)} por valor hora", l.basico, true); p("Recargo por feriado trabajado", l.recargo); p("Recargo por horas extra", l.extra); p("Antigüedad ${Textos.numero(l.pctAntiguedad)}%", l.antiguedad, true)
        p(if (r.viaTipo == bitacora.calculo.Viatico.PORCENTAJE) "Viáticos ${Textos.numero(r.via)}%" else "Viáticos por jornada", l.viaticos); p("Suma por única vez", l.unica); aj.forEach { (x, n) -> p("Ajuste de ${nombre(x)}", n) }
        col.addView(k.dato("Para ${v.otro}", Textos.plata(q.total(m), 2), true))
        col.addView(k.tarjeta().apply {
            layoutParams = k.ancho(24); addView(k.texto("Aparte de ese total", 15f, 600, arriba = 0)); addView(k.dato("Aguinaldo, ${if (m.substring(5) <= "06") "primera" else "segunda"} cuota" + if (q.proporcion(m) < 1) ", proporcional" else "", Textos.plata(q.aguinaldo(m, Reloj.hoy())))); addView(k.dato("Cargas sociales (ARCA)", if (v.mira) "Se pagan aparte" else "Las pagás aparte"))
        })
        a.pie(col, k.boton("Guardar en PDF", Estilo.TONAL) { pdf() })
    }

    private fun marcaDe(d: Dia): String { val casa = v.casa!!; val q = v.cuentas!!; return when { d.fecha in q.sinContestar(v.nodo.estado.respuestas) -> "Le preguntaste. "; d.fecha in q.porRevisar() -> "Corregido. "; v.nodo.libro.dudosa(d.fecha) -> "Hora a revisar. "; else -> "" } + Textos.detalleOtro(d) }
    /** Los días que piden atención: van en amarillo. */
    private fun faltan(m: String): Set<String> = v.cuentas!!.let { q -> if (v.mira) q.vacios(m, Reloj.hoy()).toSet() else (q.vacios(m, Reloj.hoy()) + q.porRevisar() + q.sinContestar(v.nodo.estado.respuestas)).toSet() }
    fun dias(m: String) {
        mesVisto = if (m == Reloj.mes()) "" else m; val q = v.cuentas!!; val falta = faltan(m); val cerrado = m in v.casa!!.cierres
        a.trabaja.calendario(nombre(m).replaceFirstChar { it.uppercase() } + if (m.take(4) != Reloj.hoy().take(4)) " ${m.take(4)}" else "", Textos.horas((v.casa!!.cierres[m]?.l ?: q.liquidar(m)).horas) + " · " + Textos.plata(q.total(m)), m, falta, false, ::dias, ::marcaDe,
            listOfNotNull(k.opcion("Mes a mes", "") { a.historia.lista { dias(m) } }, if (v.mira) null else if (cerrado) k.opcion("Recibo de sueldo", "") { recibo(m) } else k.opcion("Cerrar ${nombre(m)}", "") { cerrar() })) { unDia(it) }
    }

    private fun unDia(f: String) {
        val l = v.nodo.libro; val d = l.vigente(f); val volver = { dias(f.take(7)) }
        if (d == null && l.historial(f).isEmpty()) {
            val col = a.hoja(dicho(f, true), if (v.mira) "${v.otro} no anotó nada ese día." else "${v.otro} no anotó nada ese día. Si corresponde pagarlo, lo puede anotar desde su teléfono tocando ese día en el calendario.", volver)
            a.pie(col, *listOfNotNull(if (!v.mira && f in v.cuentas!!.vacios(f.take(7), Reloj.hoy())) k.boton("Ya lo hablamos: no se suma", Estilo.TONAL) { v.configurar { c -> c.con("${Textos.largo(f)} de ${Textos.mes(f)}: lo hablaron, no se suma.") { copy(vistos = vistos + (f to 0)) } }; volver() } else null).toTypedArray()); return
        }
        val col = a.hoja(dicho(f, true), listOf(Textos.detalleOtro(d), d?.let { Textos.cuenta(it, v.redondeo(f.take(7))) } ?: "").filter { it.isNotEmpty() }.joinToString(" · "), volver); val h = l.historial(f)
        if (l.dudosa(f)) col.addView(k.texto("Hora a revisar: el reloj del teléfono estaba cambiado cuando lo anotó.", 16f, 500, arriba = 12))
        col.addView(k.tarjeta().apply {
            layoutParams = k.ancho(24); addView(k.texto(if (h.size > 4) "Lo último que se anotó" else "Lo que se anotó", 15f, 600, arriba = 0))
            h.takeLast(4).forEach { x -> addView(k.dato(Textos.detalleOtro(x.dia).let { if (x.dia == null) "Lo borró" else it }, java.time.Instant.ofEpochMilli(x.creado).atZone(java.time.ZoneId.systemDefault()).let { "%d/%d %02d:%02d".format(it.dayOfMonth, it.monthValue, it.hour, it.minute) })) }
        })
        if (v.mira) { a.pie(col); return }
        val sin = f in v.cuentas!!.sinContestar(v.nodo.estado.respuestas)
        if (sin) col.addView(k.texto("Le preguntaste a ${v.otro} y todavía no contestó.", 16f, 500, arriba = 12))
        a.pie(col, if (sin) k.boton("Ya lo hablamos, está bien") { v.configurar { c -> c.con("${Textos.largo(f)} de ${Textos.mes(f)}: lo hablaron, está bien.") { copy(vistos = vistos + (f to preguntas.getValue(f))) } }; dias(f.take(7)) } else k.boton("Preguntarle si está bien", Estilo.TONAL) { preguntar(f) })
    }

    // Cierre

    private fun cerrar(nota: String = "") {
        val m = mes; val q = v.cuentas!!; val hoy = Reloj.hoy(); val t = q.trabas(m, hoy, v.nodo.estado.respuestas); val volver = { dias(m) }
        if (t.isNotEmpty()) { val col = a.hoja("Todavía no se puede cerrar ${nombre(m)}", volver = volver); t.forEach { col.addView(k.texto("• $it", 17f, arriba = 12)) }; a.pie(col); return }
        val col = a.hoja("Cerrar ${nombre(m)}", (if (m == hoy.take(7) && hoy < Cuentas.fin(m)) "El mes todavía no terminó. Los días que falten van a pasar como ajuste al mes siguiente. " else "") + "Al cerrar, el total queda fijo y no se reabre. Lo que cambie después pasa como ajuste al mes siguiente.", volver)
        col.addView(k.tarjeta().apply { layoutParams = k.ancho(24); addView(k.dato("Total para ${v.otro}", Textos.plata(q.total(m), 2), true)); addView(k.dato("Horas", Textos.horas(q.liquidar(m).horas))) })
        if (nota.isNotEmpty()) col.addView(k.texto(nota, 16f, 600, arriba = 12))
        val visto = q.total(m)
        a.pie(col, k.boton("Cerrar ${nombre(m)}") {
            // Pudo llegar algo mientras se miraba esta hoja: se cierra solo lo que se vio.
            val ahora = v.cuentas!!; if (ahora.total(m) != visto || ahora.trabas(m, Reloj.hoy(), v.nodo.estado.respuestas).isNotEmpty()) { cerrar("Acaba de llegar un cambio. Este es el total nuevo."); return@boton }
            v.configurar { Cuentas(it, v.nodo.libro).cerrar(m, hoy) }; a.listo("${nombre(m).replaceFirstChar { it.uppercase() }} quedó cerrado. El recibo se hace desde Mes.")
        })
    }

    // Recibo de sueldo

    private fun recibo(m: String) {
        val d = v.recibo; if (d == null || !d.completo) { datosRecibo(m); return }
        val l = v.casa!!.cierres.getValue(m).l; val extras = Calculo.r2(Recibo.total(v, m, false) - l.basico - l.antiguedad)
        val col = a.hoja("Recibo de ${nombre(m)}", "El recibo obligatorio se emite en ARCA, en «Personal de Casas Particulares». Estos son los números para cargar ahí.") { dias(m) }
        col.addView(k.dato("Horas", Textos.horas(l.horas)).apply { layoutParams = k.ancho(16) }); col.addView(k.dato("Básico", Textos.plata(l.basico, 2))); col.addView(k.dato("Antigüedad", Textos.plata(l.antiguedad, 2)))
        if (extras != 0.0) col.addView(k.dato("Recargos, viáticos y ajustes", Textos.plata(extras, 2)))
        col.addView(k.dato("Total", Textos.plata(Recibo.total(v, m, false), 2), true))
        a.pie(col, k.boton("Guardar el recibo") { a.guardarPdf("Recibo ${v.otro} $m.pdf", m, "recibo") },
            if (Recibo.llevaAguinaldo(m)) k.fila(k.opcion("Recibo", "del aguinaldo") { a.guardarPdf("Recibo aguinaldo ${v.otro} $m.pdf", m, "aguinaldo") }, k.opcion("Cambiar", "los datos") { datosRecibo(m) }) else k.boton("Cambiar los datos", Estilo.TONAL) { datosRecibo(m) })
    }

    /** Se piden una sola vez, en dos pasos cortos, y no salen de este teléfono. */
    private fun datosRecibo(m: String) {
        val d = v.recibo ?: DatosRecibo("", "", "", "", ""); val mal = "Ese CUIT o CUIL no es válido. Revisá los once números."
        a.alta.pedirTextos("Tus datos para el recibo", listOf("Tu apellido y nombre" to d.empleador, "CUIT o CUIL" to d.cuit, "Domicilio de la casa" to d.domicilio), { if (v.recibo?.completo == true) recibo(m) else dias(m) }, 70, revisar = { if (Textos.cuit(it[1]) == null) mal else null }) { t ->
            val n = d.copy(empleador = t[0], cuit = Textos.cuit(t[1])!!, domicilio = t[2]); v.recibo = n
            a.alta.pedirTextos("Los datos de ${v.otro}", listOf("Su apellido y nombre" to n.trabaja, "CUIL" to n.cuil, "ART, si la sabés" to n.art), { datosRecibo(m) }, 70, setOf(2), { if (Textos.cuit(it[1]) == null) mal else null }) { x ->
                v.recibo = n.copy(trabaja = x[0], cuil = Textos.cuit(x[1])!!, art = x[2]); recibo(m)
            }
        }
    }

    private fun pdf() { val m = mes; a.guardarPdf("Horas de ${v.otro} $m.pdf", m) }
}
