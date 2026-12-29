package bitacora.app

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import bitacora.calculo.Calculo
import bitacora.calculo.Cuentas
import bitacora.calculo.Dia
import bitacora.calculo.NoSePuede
import bitacora.calculo.Textos
import bitacora.calculo.Tipo
import bitacora.ui.Estilo
import bitacora.ui.Kit
import bitacora.ui.Paleta
import bitacora.ui.PuertaView
import java.time.LocalDate

/** Por qué no se trabajó, en lo que entra en un casillero del calendario. */
private val CORTO = mapOf(Tipo.FERIADO to "feriado", Tipo.ENFERMA to "enferm.", Tipo.VACACIONES to "vacac.", Tipo.NOVINO to "no", Tipo.HABITUAL to "")

/** Algo que falta y se resuelve tocando: sale de a uno, en amarillo. */
class Falta(val texto: String, val boton: String = "Contestar", val ver: () -> Unit)

/**
 * Las pantallas de quien trabaja. Una sola cosa grande para tocar, la puerta, y abajo dos accesos.
 * Las preguntas salen de a una, la hora se elige sin teclado y cada paso se puede deshacer.
 */
class Trabaja(private val a: MainActivity) {
    private val k get() = a.k
    private val v get() = a.v
    private val c get() = v.cuaderno
    /** Cómo quedó dibujada la puerta la última vez, para animar desde ahí. */
    private var puerta = -1f

    private fun hora() = Reloj.hora()
    private fun redondeo(f: String) = v.redondeo(f.take(7))
    private val veMonto get() = v.casa?.veMonto == true
    private fun resumenDelMes(mes: String): String = Textos.horas(v.horasDelMes(mes)) + if (veMonto) " · " + Textos.plata(v.cuentas!!.total(mes)) else ""

    /** La franja de abajo, común a las dos pantallas principales. */
    fun base(): LinearLayout = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL; setPadding(k.dp(20), k.dp(14), k.dp(20), k.dp(12))
        background = GradientDrawable().apply { setColor(Paleta.fondo); val r = k.dpf(26f); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
    }
    /** El amarillo aparece solo cuando falta algo, y ocupa un renglón. */
    fun amarillo(base: LinearLayout, l: List<Falta>) {
        val f = l.firstOrNull() ?: return
        base.addView(k.tarjeta(Paleta.amarillo, 16, 8).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(k.texto(f.texto, 16f, 600, Paleta.sobreAmarillo, 0).apply { maxLines = 2; layoutParams = k.parte() })
            addView(k.boton(f.boton, Estilo.SOBRE_AMARILLO) { f.ver() }.apply {
                minHeight = k.dp(48); minimumHeight = k.dp(48); setPadding(k.dp(16), 0, k.dp(16), 0)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = k.dp(8) }
            })
        })
    }
    fun corto(b: View): View = b.apply { (this as android.widget.Button).gravity = Gravity.START or Gravity.CENTER_VERTICAL; setPadding(0, 0, k.dp(8), 0); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT) }

    fun principal(animar: Boolean = true) {
        val hoy = Reloj.hoy(); val dia = c.dia(hoy); val adentro = c.enCurso(hoy); val hecho = dia != null && !adentro; val varias = Datos.vinculos(a).size > 1
        val pared = if (adentro) Paleta.profundo else Paleta.salmon; val sobre = if (adentro) Color.WHITE else Paleta.sobreSalmon
        val col = k.pantalla(arriba = pared, abajo = Paleta.fondo, relleno = false, animar = animar).apply { setBackgroundColor(pared) }

        // La pared no tiene relleno a los costados: el piso del dibujo llega de borde a borde.
        val arriba = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(0, k.dp(14), 0, k.dp(6)) }
        fun conMargen(x: View): View = x.apply { (layoutParams as LinearLayout.LayoutParams).apply { leftMargin = k.dp(20); rightMargin = k.dp(20) } }
        val feriado = v.casa?.feriados?.get(hoy)
        val estado = when { adentro -> (if (varias) "Desde las " else "Llegaste a las ") + dia!!.tramos.last().entra; hecho -> "Listo por hoy"; feriado != null && !feriado.puente -> "Hoy es feriado: ${feriado.nombre}"; else -> "Son las ${hora()}" }
        val titulo = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; layoutParams = k.parte()
            addView(k.texto("${Textos.largo(hoy)} de ${Textos.mes(hoy)}", 22f, 600, sobre, 0))
            // Con más de una casa, el nombre va en el mismo renglón: así la pantalla no crece.
            addView(k.texto(if (varias) "$estado  ·  ${v.titulo.take(20)} ▾" else estado, if (varias) 16f else 17f, if (varias) 500 else 400, sobre, 2).apply { alpha = 0.9f; setSingleLine(); ellipsize = android.text.TextUtils.TruncateAt.END })
            if (varias) { contentDescription = "${v.titulo}. $estado. Tocá para cambiar de casa"; background = k.fondo(Color.TRANSPARENT, 12, onda = 0x22000000); setOnClickListener { a.elegir() } }
        }
        arriba.addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; layoutParams = k.ancho(0); setPadding(k.dp(20), 0, k.dp(10), 0); addView(titulo); addView(a.engranaje(sobre) { ajustes() }) })
        val enCentro = a.inicio.calendario
        if (enCentro) { arriba.addView(k.resorte()); arriba.addView(conMargen(a.inicio.mes(hoy.take(7), faltan(hoy.take(7))) { miMes(hoy.take(7)) })) }
        if (hecho) {
            arriba.addView(k.resorte())
            arriba.addView(conMargen(k.tarjeta(Paleta.fondo, if (enCentro) 18 else 22, if (enCentro) 10 else 18).apply {
                val cuenta = Textos.cuenta(dia!!, redondeo(hoy)); val horas = Textos.detalle(dia).let { if (dia.tramos.size == 2) it.replace(" y ", "\n") else it }
                // Con el calendario a la vista, lo de hoy va en un renglón.
                if (enCentro) { addView(k.texto(listOf(Textos.detalle(dia), cuenta).filter { it.isNotEmpty() }.joinToString(" · "), 17f, 600, arriba = 0).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }); return@apply }
                addView(k.etiqueta("✓ Hoy", Paleta.verde, Paleta.verdeSuave)); addView(k.texto(horas, 23f, 600, arriba = 10))
                if (cuenta.isNotEmpty()) addView(k.texto(cuenta, 17f, color = Paleta.suave, arriba = 4))
            }))
            arriba.addView(k.resorte()); puerta = 0f
        } else {
            val rotulo = if (adentro) "Me voy" else "Llegué"
            if (enCentro) arriba.addView(k.resorte()) else arriba.addView(PuertaView(a).apply {
                apertura = if (puerta < 0f) (if (adentro) 1f else 0f) else puerta; abrir(adentro, Kit.animaciones); puerta = if (adentro) 1f else 0f
                contentDescription = rotulo; setOnClickListener { k.vibrar(it); tocarPuerta() }
            }, k.elastico())
            arriba.addView(conMargen(k.boton(rotulo) { tocarPuerta() }.apply {
                textSize = 30f; typeface = k.letra(700); minHeight = k.dp(76); minimumHeight = k.dp(76); layoutParams = k.ancho(0)
                setTextColor(if (adentro) Paleta.profundo else Color.WHITE)
                background = k.fondo(if (adentro) Color.WHITE else Paleta.petroleoFijo, 24, onda = if (adentro) 0x33000000 else 0x55FFFFFF)
                setOnClickListener { k.vibrar(it); tocarPuerta() }
            }))
        }
        when {
            adentro -> arriba.addView(k.enlace("Llegué antes", sobre) { llegueAntes(hoy, dia!!) })
            hecho && dia!!.tipo == Tipo.TRABAJO -> arriba.addView(k.enlace("Volví a entrar", sobre) { entrar() })
            hecho -> arriba.addView(k.enlace("Al final trabajo", sobre) { entrar() })
            else -> arriba.addView(View(a), LinearLayout.LayoutParams(1, k.dp(12)))
        }
        col.addView(arriba, k.elastico())

        val base = base(); val n = v.nodo
        if (a.aviso.isNotEmpty()) {
            base.addView(k.texto(a.aviso, 17f, 500, arriba = 0).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
            if (a.deshacer.isNotEmpty() && c.sePuedeDeshacer) base.addView(corto(k.enlace(a.deshacer) { a.hacer { synchronized(n) { c.deshacer(Reloj.ms()) } } }))
        } else {
            base.addView(k.texto(when {
                n.libro.asientos.isEmpty() -> "Tocá la puerta cuando llegues."
                !n.vinculado -> "Guardado en tu teléfono."
                !n.pendiente -> "${v.otro} ya tiene todo lo que anotaste."
                else -> "Guardado en tu teléfono. A ${v.otro} le llega solo apenas los dos teléfonos se conecten."
            }, 16f, color = Paleta.suave, arriba = 0).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
            if (!n.vinculado) base.addView(corto(k.enlace("Vincular con el teléfono de ${v.otro}") { a.alta.buzon { a.alta.vincular() } }.apply { maxLines = 1 }))
        }
        amarillo(base, faltas(hoy))
        a.inicio.renglon(hoy.take(7)) { d -> if (d == Dato.HORA || d == Dato.AGUINALDO) calculo { a.inicio() } else miMes(if (d == Dato.PASADO) Cuentas.anterior(hoy.take(7)) else hoy.take(7)) }?.let { base.addView(it) }
        base.addView(
            k.boton(k.dosRenglones("Mi ${Textos.mes(hoy)}", resumenDelMes(hoy.take(7))), Estilo.TONAL) { miMes(hoy.take(7)) }.apply { textSize = 15f; maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; layoutParams = k.ancho(12); contentDescription = "Mi ${Textos.mes(hoy)}: ${resumenDelMes(hoy.take(7))}" })
        col.addView(base)
    }

    private fun faltas(hoy: String): List<Falta> = buildList {
        val casa = v.casa; val valor = v.p.getString("valorNuevo", "") ?: ""
        if (valor.isNotEmpty() && casa?.veMonto == true) add(Falta("Cambió el valor de tu hora", "Ver") {
            val col = a.hoja("Cambió el valor de tu hora", valor); a.pie(col, k.boton("Entendido") { v.p.edit().remove("valorNuevo").apply(); a.inicio() }, volver = false)
        })
        c.abiertos(hoy).let { l -> l.firstOrNull()?.let { d -> add(Falta("Falta la salida del ${Textos.bajo(d.fecha)}") { preguntarSalida(l) }) } }
        casa?.let { k0 -> bitacora.calculo.Cuentas(k0, v.nodo.libro).sinContestar(v.nodo.estado.respuestas).firstOrNull()?.let { f -> add(Falta("${v.otro} pregunta por el ${Textos.bajo(f)}") { responder(f) }) } }
        if (casa != null && c.dia(hoy) == null && Calculo.esFeriado(v.cuentas!!.ajustes(hoy.take(7)), hoy)) add(Falta("Hoy es feriado. ¿Trabajás?") {
            val col = a.hoja("Hoy es feriado. ¿Trabajás?", casa.feriados[hoy]!!.nombre)
            col.addView(k.boton("Sí, trabajo") { entrar() }.apply { layoutParams = k.ancho(18) })
            col.addView(k.boton("No, es feriado", Estilo.TONAL) { marcar(hoy, Tipo.FERIADO) }); a.pie(col)
        })
        v.cuentas?.let { q -> (q.vacios(bitacora.calculo.Cuentas.anterior(hoy.take(7)), hoy) + q.vacios(hoy.take(7), hoy)).firstOrNull()?.let { f -> add(Falta("El ${Textos.bajo(f)} no anotaste nada") {
            val col = a.hoja("El ${Textos.bajo(f)} no anotaste nada. ¿Trabajaste?"); col.addView(k.boton("Sí, anotarlo") { anotarTrabajo(f) }.apply { layoutParams = k.ancho(18) })
            col.addView(k.boton("No trabajé", Estilo.TONAL) { marcar(f, Tipo.NOVINO) }); col.addView(k.boton("Otra cosa", Estilo.TONAL) { queAnotamos(f) { a.inicio() } }); a.pie(col)
        }) } }
        if (v.nodo.vinculado && Permisos.faltan(a).isNotEmpty()) add(Falta("Falta un permiso para que los datos pasen solos", "Dar") { a.permisos { a.inicio(); if (Permisos.faltan(a).isNotEmpty()) a.ajustesDelTelefono() } })
        a.faltaEnOtra()?.let { add(it) }
        a.faltaVersion()?.let { add(it) }
    }

    private fun preguntarSalida(l: List<Dia>) {
        val d = l.first(); val e = d.tramos.last().entra
        val col = a.hoja("El ${Textos.bajo(d.fecha)} llegaste a las $e. ¿A qué hora te fuiste?", when (l.size) { 1 -> ""; 2 -> "Después queda 1 más."; else -> "Después quedan ${l.size - 1} más." })
        // Trabajó de noche y ya es otro día: la salida es de hoy.
        if (c.deAnoche(Reloj.hoy(), hora())?.fecha == d.fecha) {
            fun irse(h: String) = synchronized(v.nodo) { c.salirDeAnoche(Reloj.hoy(), h, hora(), Reloj.ms()) }
            col.addView(k.boton("Recién ahora, ${hora()}") { a.hacer { irse(hora()) } }.apply { layoutParams = k.ancho(18) })
            col.addView(k.boton("Hoy, a otra hora", Estilo.TONAL) { pedirHora("Hoy, ¿a qué hora te fuiste?", emptyList(), hora()) { h -> a.listo(irse(h)) } })
            col.addView(k.boton("Ayer, antes de medianoche", Estilo.TONAL) { pedirSalida(d) })
            a.pie(col, k.boton("No me acuerdo", Estilo.TONAL) { a.hacer { synchronized(v.nodo) { c.noRecuerdo(d.fecha, Reloj.ms()) } } }); return
        }
        col.addView(k.fila(*sugeridas(d.fecha, e).map { t -> k.boton(t) { a.hacer { cambiar(d.fecha, d.tramos.lastIndex, true, t) } }.apply { textSize = 19f } }.toTypedArray(), arriba = 18))
        col.addView(k.boton("Otra hora", Estilo.TONAL) { pedirSalida(d) })
        a.pie(col, k.boton("No me acuerdo", Estilo.TONAL) { a.hacer { synchronized(v.nodo) { c.noRecuerdo(d.fecha, Reloj.ms()) } } })
    }

    private fun responder(f: String) {
        val d = c.dia(f); val col = a.hoja("${v.otro} pregunta: ¿el ${Textos.bajo(f)} está bien?", d?.let { Textos.detalle(it) } ?: "No está anotado")
        col.addView(k.boton("Sí, está bien") { v.nodo.responder(f); Sincro.cambio(a, v); a.listo("Respondido.") }.apply { layoutParams = k.ancho(18) })
        col.addView(k.boton("Corregir", Estilo.TONAL) { if (d != null) corregir(f) { a.inicio() } else queAnotamos(f) { a.inicio() } }); a.pie(col)
    }

    /** Tres horas cercanas a la salida habitual, siempre posteriores a la llegada. */
    private fun sugeridas(fecha: String, entra: String): List<String> {
        val e = Calculo.minutos(entra); val base = e + v.duracionHabitual(fecha)
        return listOf(-30, 0, 30).map { Textos.hora(minOf(1439, maxOf(e + 30, base + it))) }.distinct()
    }

    // Acciones

    private fun cambiar(f: String, i: Int, salida: Boolean, h: String) = synchronized(v.nodo) { c.cambiarHora(f, i, salida, h, Reloj.hoy(), hora(), Reloj.ms()) }
    private fun marcar(f: String, t: Tipo) = a.hacer { synchronized(v.nodo) { c.marcar(f, t, Math.round(v.duracionHabitual(f) / 30.0) / 2.0, Reloj.hoy(), Reloj.ms()) } }

    private fun entrar() {
        val otra = Datos.vinculos(a).find { it !== v && it.trabajando }
        if (otra != null) {
            val aca = v; val col = a.hoja("Todavía figurás en ${otra.titulo}", "Primero marcá la salida de ahí.")
            a.pie(col, k.boton("Marcar la salida y entrar acá") {
                try { synchronized(otra.nodo) { otra.cuaderno.salir(Reloj.hoy(), hora(), Reloj.ms()) }; Datos.elegir(a, aca); entrar() } catch (e: NoSePuede) { a.listo(e.message ?: "") }
            }, k.boton("Me fui antes de ahí", Estilo.TONAL) { Datos.elegir(a, otra); pedirSalida(otra.cuaderno.dia(Reloj.hoy())!!) })
            return
        }
        a.hacer { synchronized(v.nodo) { c.llegar(Reloj.hoy(), hora(), Reloj.ms()) } }
    }

    private fun tocarPuerta() {
        val hoy = Reloj.hoy(); if (!c.enCurso(hoy)) { entrar(); return }
        val dia = c.dia(hoy)!!; val entra = dia.tramos.last().entra
        if (v.demasiado(entra)) {
            // Pasó mucho más que una jornada: puede que se haya olvidado de marcar la salida.
            val col = a.hoja("Son las ${hora()}. ¿A qué hora te fuiste?", "Llegaste a las $entra.")
            col.addView(k.boton("Recién ahora") { a.hacer { salir() } }.apply { layoutParams = k.ancho(18) }); col.addView(k.boton("Me fui antes", Estilo.TONAL) { pedirSalida(dia) }); a.pie(col)
        } else a.hacer { salir() }
    }
    private fun salir() = synchronized(v.nodo) { c.salir(Reloj.hoy(), hora(), Reloj.ms()) }

    private fun llegueAntes(hoy: String, dia: Dia) { val i = dia.tramos.lastIndex; pedirHora("¿A qué hora llegaste?", emptyList(), dia.tramos[i].entra) { h -> a.listo(cambiar(hoy, i, false, h)) } }
    private fun pedirSalida(d: Dia) {
        val i = d.tramos.lastIndex; val s = sugeridas(d.fecha, d.tramos[i].entra)
        pedirHora(if (d.fecha == Reloj.hoy()) "¿A qué hora te fuiste?" else "El ${Textos.bajo(d.fecha)}, ¿a qué hora te fuiste?", s, s[s.size / 2]) { h -> a.listo(cambiar(d.fecha, i, true, h)) }
    }
    private fun MainActivity.listo(r: bitacora.calculo.Hecho) { listo(r.aviso, r.deshacer); Jornada.actualizar(this, v) }

    /**
     * Pide una hora sin teclado: se toca una sugerida o se ajusta la que está, de a 5 minutos o de a
     * una hora. [guardar] recibe la hora elegida; si no se puede, el motivo se muestra acá mismo.
     */
    fun pedirHora(titulo: String, sugeridas: List<String>, valor: String, volver: () -> Unit = { a.inicio() }, guardar: (String) -> Unit) {
        val col = a.hoja(titulo, volver = volver); var minutos = Calculo.minutos(valor)
        val hora = k.texto(valor, 54f, 700, arriba = 0).apply { gravity = Gravity.CENTER; setSingleLine(); contentDescription = "Hora elegida: $valor" }
        val error = k.texto("", 16f, 500, Paleta.rojo, 10)
        fun poner(m: Int) { minutos = m.coerceIn(0, 1439); hora.text = Textos.hora(minutos); hora.contentDescription = "Hora elegida: ${hora.text}"; error.text = "" }
        fun paso(s: String, cuanto: Int) = k.boton(s, Estilo.TONAL) { poner(minutos + cuanto) }.apply { background = k.fondo(Paleta.fondo, 14); setPadding(0, 0, 0, 0) }
        if (sugeridas.isNotEmpty()) col.addView(k.fila(*sugeridas.map { s -> k.boton(s, Estilo.TONAL) { poner(Calculo.minutos(s)) } }.toTypedArray(), arriba = 16))
        col.addView(k.tarjeta(Paleta.panel, 22, 12).apply {
            layoutParams = k.ancho(14); addView(hora)
            addView(k.fila(paso("− 1 h", -60), paso("− 5 min", -5), paso("+ 5 min", 5), paso("+ 1 h", 60), arriba = 10).apply { (1 until childCount).forEach { i -> (getChildAt(i).layoutParams as LinearLayout.LayoutParams).leftMargin = k.dp(6) } })
        })
        col.addView(error)
        a.pie(col, k.boton("Guardar") { try { guardar(Textos.hora(minutos)) } catch (e: NoSePuede) { error.text = e.message } })
    }

    /** A qué hora suele llegar. Sirve de punto de partida al anotar un día olvidado. */
    private fun llegadaHabitual(): String = v.casa?.takeIf { it.habituales.isNotEmpty() }?.llegada
        ?: v.nodo.libro.dias().filter { it.tipo == Tipo.TRABAJO }.map { it.tramos.first().entra }.sorted().let { if (it.isEmpty()) "08:00" else it[it.size / 2] }

    /**
     * El mes en un calendario: se ve de un vistazo qué días se trabajó y cuáles no, y se toca uno para
     * verlo o anotarlo. Lo usan las dos partes. En amarillo, los días de [falta]: les falta algo.
     */
    fun calendario(titulo: String, valor: String, mes: String, falta: Set<String>, yo: Boolean, ir: (String) -> Unit, detalle: (Dia) -> String, tocar: (String) -> Unit): LinearLayout {
        val hoy = Reloj.hoy(); val todos = v.nodo.libro.dias(); val dias = todos.filter { it.fecha.startsWith(mes) }.associateBy { it.fecha }; val modo = v.redondeo(mes)
        a.dejar(); a.atras = { a.inicio() }; val col = k.pantalla()
        col.addView(LinearLayout(a).apply {
            gravity = Gravity.CENTER_VERTICAL
            // Se puede ir al mes pasado aunque no haya nada: quien recién empieza quizá quiera anotarlo.
            val primero = minOf(todos.firstOrNull()?.fecha?.take(7) ?: "9999", Cuentas.anterior(hoy.take(7)))
            fun flecha(s: String, que: String, m: String, si: Boolean) = k.boton(s, Estilo.TONAL) { ir(m) }.apply { contentDescription = que; textSize = 20f; minHeight = k.dp(48); minimumHeight = k.dp(48); setPadding(0, 0, 0, 0); layoutParams = LinearLayout.LayoutParams(k.dp(52), LinearLayout.LayoutParams.WRAP_CONTENT); if (!si) visibility = View.INVISIBLE }
            addView(flecha("←", "Mes anterior", Cuentas.anterior(mes), mes > primero)); addView(k.titulo(titulo).apply { gravity = Gravity.CENTER; layoutParams = k.parte(); setSingleLine() }); addView(flecha("→", "Mes siguiente", Cuentas.siguiente(mes), mes < hoy.take(7)))
        })
        col.addView(k.texto(valor, 18f, 700, Paleta.petroleo, 4).apply { setSingleLine(); gravity = Gravity.CENTER })

        fun celda(x: View) = x.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { val m = k.dp(2); setMargins(m, m, m, m) } }
        col.addView(LinearLayout(a).apply { layoutParams = k.ancho(8); "LMMJVSD".forEach { d -> addView(celda(k.texto(d.toString(), 14f, 600, Paleta.suave, 0).apply { gravity = Gravity.CENTER; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })) } })
        val uno = LocalDate.parse("$mes-01"); val huecos = uno.dayOfWeek.value - 1
        for (s in 0 until (huecos + uno.lengthOfMonth() + 6) / 7) col.addView(LinearLayout(a).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, k.dp(48))
            for (i in 0..6) { val n = s * 7 + i - huecos; addView(celda(if (n !in 0 until uno.lengthOfMonth()) View(a) else dia(uno.plusDays(n.toLong()).toString(), hoy, dias, falta, modo, detalle, tocar))) }
        })
        val leyenda = if (yo) listOf("Trabajé", "No trabajé", "Falta algo") else listOf("Trabajó", "No trabajó", "Falta algo")
        col.addView(LinearLayout(a).apply {
            layoutParams = k.ancho(8); gravity = Gravity.CENTER
            listOf(Paleta.petroleo, Paleta.tonal, Paleta.amarillo).zip(leyenda).forEachIndexed { i, (c, t) ->
                addView(View(a).apply { background = k.fondo(c, 4) }, LinearLayout.LayoutParams(k.dp(12), k.dp(12)).apply { leftMargin = k.dp(if (i == 0) 0 else 14); rightMargin = k.dp(5) })
                addView(k.texto(t, 14f, color = Paleta.suave, arriba = 0).apply { setSingleLine(); setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, minOf(textSize, k.dpf(16f))); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT) })
            }
        })
        col.addView(k.texto(if (yo) "Tocá un día para anotarlo o corregirlo." else "Tocá un día para ver el detalle.", 15f, color = Paleta.suave, arriba = 8).apply { gravity = Gravity.CENTER })
        a.pie(col); return col
    }

    /** Un casillero del calendario: el número y, debajo, cuántas horas o qué pasó. */
    private fun dia(f: String, hoy: String, dias: Map<String, Dia>, falta: Set<String>, modo: bitacora.calculo.Redondeo, detalle: (Dia) -> String, tocar: (String) -> Unit): View {
        val d = dias[f]; val n = f.substring(8).toInt().toString(); val abierto = d != null && !Calculo.completo(d); val amarillo = f in falta || abierto && f < hoy
        val abajo = when { d == null -> if (amarillo) "?" else ""; abierto -> if (f == hoy) "adentro" else "?"; d.tipo == Tipo.TRABAJO -> Textos.numero(Calculo.horasDia(d, modo)) + " h"; else -> CORTO.getValue(d.tipo) }
        val (fondo, letra) = when { amarillo -> Paleta.amarillo to Paleta.sobreAmarillo; d == null -> Color.TRANSPARENT to (if (f > hoy) Paleta.suave else Paleta.tinta); d.tipo == Tipo.TRABAJO -> Paleta.petroleo to Paleta.sobrePrimario; else -> Paleta.tonal to Paleta.petroleo }
        val s = android.text.SpannableString(if (abajo.isEmpty()) n else "$n\n$abajo"); if (abajo.isNotEmpty()) s.setSpan(android.text.style.RelativeSizeSpan(0.76f), n.length, s.length, 0)
        return k.texto(s, 16f, 600, letra, 0).apply {
            gravity = Gravity.CENTER; maxLines = 2; background = k.fondo(fondo, 10, borde = if (f == hoy) Paleta.suave else null, onda = 0x33888888)
            // El casillero no crece: la letra tampoco puede pasarse de él.
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, minOf(textSize, k.dpf(17f)))
            contentDescription = Textos.largo(f) + ": " + when { d != null -> detalle(d) + Textos.cuenta(d, modo).let { if (it.isEmpty()) "" else ". $it" }; f > hoy -> "todavía no llegó"; amarillo -> "falta anotarlo"; else -> "sin anotar" }
            if (f <= hoy) setOnClickListener { tocar(f) }
        }
    }

    private fun faltan(mes: String): Set<String> = (v.cuentas?.let { it.vacios(mes, Reloj.hoy()) + it.sinContestar(v.nodo.estado.respuestas) } ?: emptyList()).toSet()
    private fun miMes(mes: String) {
        calendario("Mi ${nombre(mes)}", resumenDelMes(mes), mes, faltan(mes), true, ::miMes, { Textos.detalle(it) }) { f -> if (c.dia(f) == null) queAnotamos(f) { miMes(mes) } else corregir(f) }
    }
    private fun nombre(m: String) = Textos.mes("$m-01") + if (m.take(4) != Reloj.hoy().take(4)) " ${m.take(4)}" else ""

    private fun queAnotamos(f: String, volver: () -> Unit) {
        val col = a.hoja("${Textos.largo(f)}: ¿qué anotamos?", volver = volver); col.addView(k.boton("Trabajé") { anotarTrabajo(f) { queAnotamos(f, volver) } }.apply { layoutParams = k.ancho(18) })
        for (t in listOf(Tipo.ENFERMA, Tipo.VACACIONES, Tipo.FERIADO, Tipo.NOVINO)) if (t != Tipo.FERIADO || v.casa == null || Calculo.esFeriado(v.cuentas!!.ajustes(f.take(7)), f)) col.addView(k.boton(Textos.quePaso(t), Estilo.TONAL) { marcar(f, t) })
        a.pie(col)
    }

    private fun anotarTrabajo(f: String, volver: () -> Unit = { a.inicio() }) {
        pedirHora("El ${Textos.bajo(f)}, ¿a qué hora llegaste?", emptyList(), llegadaHabitual(), volver) { e ->
            if (f == Reloj.hoy() && e > hora()) throw NoSePuede("Esa hora todavía no pasó.")
            val s = sugeridas(f, e); pedirHora("Llegaste a las $e. ¿A qué hora te fuiste?", s, s[s.size / 2], { anotarTrabajo(f, volver) }) { h -> a.listo(synchronized(v.nodo) { c.anotarDia(f, e, h, Reloj.hoy(), hora(), Reloj.ms()) }) }
        }
    }

    /** Un renglón por entrada del día, con su llegada y su salida. Si hay muchas van de a cuatro, empezando por las últimas. */
    private fun corregir(f: String, hasta: Int = Int.MAX_VALUE, volver: () -> Unit = { miMes(f.take(7)) }) {
        val d = c.dia(f) ?: return volver(); val aca = { corregir(f, hasta, volver) }; val fin = minOf(hasta, d.tramos.size); val desde = maxOf(0, fin - 4); val muchas = d.tipo == Tipo.TRABAJO && d.tramos.size > 4
        val col = a.hoja(Textos.largo(f), (if (muchas) "Entradas ${desde + 1} a $fin, de ${d.tramos.size}" else Textos.detalle(d)) + if (d.noRecuerda) ". Queda para hablarlo con ${v.otro}." else "", volver)
        if (d.tipo == Tipo.TRABAJO) d.tramos.withIndex().toList().subList(desde, fin).forEach { (i, t) ->
            col.addView(k.fila(
                k.boton(k.dosRenglones("Llegada", t.entra)) { pedirHora("El ${Textos.bajo(f)}, ¿a qué hora llegaste?", emptyList(), t.entra, aca) { h -> a.listo(cambiar(f, i, false, h)) } },
                k.boton(t.sale?.let { k.dosRenglones("Salida", it) } ?: "Anotar la salida") {
                    val s = sugeridas(f, t.entra); pedirHora("El ${Textos.bajo(f)}, ¿a qué hora te fuiste?", if (t.sale == null) s else emptyList(), t.sale ?: s[s.size / 2], aca) { h -> a.listo(cambiar(f, i, true, h)) }
                }, arriba = if (i == desde) 18 else 10))
        }
        if (muchas) col.addView(k.boton(if (desde > 0) "Ver las anteriores" else "Ver las últimas", Estilo.TONAL) { corregir(f, if (desde > 0) desde else Int.MAX_VALUE, volver) })
        col.addView(k.boton(if (d.tipo == Tipo.TRABAJO) "No trabajé ese día" else "Cambiar lo que pasó", Estilo.TONAL) { queAnotamos(f, aca) }); col.addView(k.resorte())
        col.addView(k.fila(k.boton("Volver", Estilo.TONAL) { volver() }, k.boton("Borrar este día", Estilo.PELIGRO) { a.hacer { synchronized(v.nodo) { c.borrar(f, Reloj.ms()) } } }))
    }

    // Ajustes

    fun ajustes() {
        val col = a.hoja("Ajustes"); val n = v.nodo; val recordar = Datos.marca(a, "recordar")
        listOfNotNull(
            if (v.casa != null && veMonto) k.ajuste("Cómo se calcula mi pago", "") { calculo() } else null,
            k.ajuste("Recordar la salida", if (recordar) "sí" else "no") { Datos.marca(a, "recordar", !recordar); ajustes() },
            k.ajuste("Buzón", if (v.casa?.buzon == false) "apagado por ${v.otro}" else if (n.estado.buzonMio) "encendido" else "apagado") { buzon() },
            k.ajuste("Nombres", "${v.yo} y ${v.otro}") { a.alta.pedirTextos("Los nombres", listOfNotNull("Tu nombre" to v.yo, if (v.casa == null) "Nombre de quien te paga" to v.otro else null), { ajustes() }) { t -> v.yo = t[0]; if (t.size > 1) v.otro = t[1]; a.inicio() } },
            k.ajuste("Mis datos", "quién los ve") { misDatos() },
            a.app.fila { mas() },
        ).forEachIndexed { i, x -> if (i == 0) x.layoutParams = k.ancho(14); col.addView(x) }
        a.pie(col)
    }

    private fun mas() {
        val col = a.hoja("Más") { ajustes() }; val nota = k.texto("", 16f, 500, Paleta.verde, 8)
        a.grilla(col, listOf(
            k.opcion("Copiar", "mis horas") { val m = Reloj.mes(); val ant = Cuentas.anterior(m)
                fun ya(x: String) { copiar(x); nota.text = "Copiado ${Textos.mes("$x-01")}. Lo podés pegar donde quieras." }
                if (v.nodo.libro.dias().none { it.fecha.startsWith(ant) }) ya(m) else { val h = a.hoja("¿Qué mes querés copiar?") { mas() }; listOf(m, ant).forEachIndexed { i, x -> h.addView(k.boton(nombre(x).replaceFirstChar { it.uppercase() }, if (i == 0) Estilo.PRINCIPAL else Estilo.TONAL) { copiar(x); a.listo("Copiado. Lo podés pegar donde quieras.") }.apply { if (i == 0) layoutParams = k.ancho(18) }) }; a.pie(h) }
            },
            if (v.nodo.vinculado) k.opcion("Pasar mis horas", "con un código") { a.alta.conCodigo { mas() } } else k.opcion("Vincular con", v.otro) { a.alta.buzon { a.alta.vincular() } },
            k.opcion("Cambié", "de teléfono") { cambie() },
            k.opcion("Agregar", "otra casa") { a.alta.agregar() },
            k.opcion("Dejar de usar", v.titulo) { dejarCasa() },
        ))
        col.addView(nota); a.pie(col)
    }

    private fun calculo(volver: () -> Unit = { ajustes() }) {
        val casa = v.casa!!; val mes = Reloj.mes(); val r = casa.reglasDe(mes); val l = v.cuentas!!.liquidar(mes); val col = a.hoja("Cómo se calcula mi pago", volver = volver)
        col.addView(k.dato("Valor de la hora", Textos.plata(casa.valorEn(Reloj.hoy()), 2)).apply { layoutParams = k.ancho(14) })
        casa.minimo()?.let { col.addView(k.dato("Mínimo de ARCA, ${Textos.mes("${casa.ultimaEscala}-01")}", Textos.plata(it, 2))) }
        col.addView(k.dato("Categoría", casa.acuerdo.categoria.nombre)); col.addView(k.dato("Modalidad", if (casa.acuerdo.conRetiro) "con retiro" else "sin retiro"))
        col.addView(k.dato("Antigüedad", Textos.numero(l.pctAntiguedad) + "%")); col.addView(k.dato("Viáticos", if (r.viaTipo == bitacora.calculo.Viatico.PORCENTAJE) Textos.numero(r.via) + "%" else Textos.plata(r.viaMonto, 2) + " por jornada"))
        col.addView(k.dato("Feriado trabajado", "+${Textos.numero(r.recFer)}%")); col.addView(k.dato("Hora extra", "+${Textos.numero(r.ext)}%")); col.addView(k.dato("Redondeo", REDONDEOS.getValue(r.redondeo)))
        col.addView(k.dato("Lo que va del mes, estimado", Textos.plata(v.cuentas!!.total(mes), 2), true))
        col.addView(k.dato("Aguinaldo, estimado", Textos.plata(v.cuentas!!.aguinaldo(mes, Reloj.hoy()), 2)))
        casa.historial.lastOrNull()?.let { col.addView(k.texto("Último cambio: $it", 15f, color = Paleta.suave, arriba = 12).apply { maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END }) }
        a.pie(col)
    }
    private fun misDatos() {
        val col = a.hoja("Mis datos") { ajustes() }
        col.addView(k.tarjeta().apply {
            layoutParams = k.ancho(16); addView(k.texto("Solo los ven vos y ${v.otro}", 17f, 600, arriba = 0))
            addView(k.texto("La app guarda tus días y horas en este teléfono. No usa tu ubicación, tus contactos ni tus fotos. Cada casa ve únicamente sus horas.", 16f, color = Paleta.suave, arriba = 6))
        })
        col.addView(k.texto("Van cerradas con una clave que tienen los dos teléfonos y nadie más.", 16f, color = Paleta.suave, arriba = 12))
        col.addView(k.texto("Lo que anotás no se borra: si corregís un día, queda guardado también cómo estaba antes.", 16f, color = Paleta.suave, arriba = 10)); a.pie(col)
    }
    private fun buzon() {
        val col = a.hoja("El buzón") { ajustes() }; val si = v.nodo.estado.buzonMio; col.addView(k.tarjeta().apply { layoutParams = k.ancho(14); addView(k.texto(QUE_ES_EL_BUZON, 16f, arriba = 0)) })
        if (v.casa?.buzon == false) col.addView(k.texto("${v.otro} tiene el buzón apagado, así que por ahora no se usa.", 16f, 500))
        a.pie(col, k.boton(if (si) "Dejar de usar el buzón" else "Usar el buzón", if (si) Estilo.TONAL else Estilo.PRINCIPAL) { v.nodo.buzonMio(!si); Sincro.cambio(a, v); ajustes() })
    }
    private fun cambie() {
        val col = a.hoja("Teléfono nuevo") { mas() }
        col.addView(k.texto("Si vos cambiás de teléfono: instalá la app en el nuevo y vinculalo otra vez con ${v.otro}. Te devuelve tus horas desde su copia. Solo se pierde lo que todavía no le había llegado."))
        col.addView(k.texto("Si cambió ${v.otro}: vinculalos de nuevo desde acá. Le vuelven tus horas y los valores.", arriba = 12))
        a.pie(col, k.boton("Vincular de nuevo") { a.alta.vincular() })
    }
    private fun dejarCasa() = a.confirmar("¿Dejar de usar ${v.titulo}?", "Se borran de este teléfono tus horas de esa casa y el vínculo. ${if (v.nodo.pendiente) "Todavía hay cosas que a ${v.otro} no le llegaron. " else ""}Si querés guardarlas, copialas antes.", "Borrar de este teléfono", { mas() }) {
        Datos.quitar(a, v); a.aviso = ""; a.inicio()
    }
    private fun copiar(mes: String) {
        val hoy = "$mes-01"; val dias = c.delMes(hoy)
        val t = "${Textos.mes(hoy).replaceFirstChar { it.uppercase() }} ${hoy.take(4)}\n" + dias.joinToString("\n") { d -> "${Textos.largo(d.fecha)}: ${Textos.detalle(d)}" + Textos.cuenta(d, redondeo(d.fecha)).let { if (it.isEmpty()) "" else ", $it" } } +
            "\nTotal: ${Textos.horas(v.horasDelMes(hoy.take(7)))}"
        a.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Mis horas", t))
    }
}
