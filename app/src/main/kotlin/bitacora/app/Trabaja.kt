package bitacora.app

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import bitacora.calculo.Calculo
import bitacora.calculo.Dia
import bitacora.calculo.NoSePuede
import bitacora.calculo.Textos
import bitacora.calculo.Tipo
import bitacora.ui.Estilo
import bitacora.ui.Kit
import bitacora.ui.Paleta
import bitacora.ui.PuertaView
import java.time.LocalDate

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
        if (hecho) {
            arriba.addView(k.resorte())
            arriba.addView(conMargen(k.tarjeta(Paleta.fondo, 22, 18).apply {
                addView(k.etiqueta("✓ Hoy", Paleta.verde, Paleta.verdeSuave)); addView(k.texto(Textos.detalle(dia!!).let { if (dia.tramos.size == 2) it.replace(" y ", "\n") else it }, 23f, 600, arriba = 10))
                Textos.cuenta(dia, redondeo(hoy)).let { if (it.isNotEmpty()) addView(k.texto(it, 17f, color = Paleta.suave, arriba = 4)) }
            }))
            arriba.addView(k.resorte()); puerta = 0f
        } else {
            val rotulo = if (adentro) "Me voy" else "Llegué"
            arriba.addView(PuertaView(a).apply {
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
        base.addView(
            k.boton(k.dosRenglones("Mi ${Textos.mes(hoy)}", resumenDelMes(hoy.take(7))), Estilo.TONAL) { miMes(hoy) }.apply { textSize = 15f; maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; layoutParams = k.ancho(12); contentDescription = "Mi ${Textos.mes(hoy)}: ${resumenDelMes(hoy.take(7))}" })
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
            col.addView(k.boton("No trabajé", Estilo.TONAL) { marcar(f, Tipo.NOVINO) }); col.addView(k.boton("Otra cosa", Estilo.TONAL) { queAnotamos(f) }); a.pie(col)
        }) } }
        if (v.nodo.vinculado && Permisos.faltan(a).isNotEmpty()) add(Falta("Falta un permiso para que los datos pasen solos", "Dar") { a.permisos { a.inicio(); if (Permisos.faltan(a).isNotEmpty()) a.ajustesDelTelefono() } })
        a.faltaVersion()?.let { add(it) }
    }

    private fun preguntarSalida(l: List<Dia>) {
        val d = l.first(); val e = d.tramos.last().entra
        val col = a.hoja("El ${Textos.bajo(d.fecha)} llegaste a las $e. ¿A qué hora te fuiste?", when (l.size) { 1 -> ""; 2 -> "Después queda 1 más."; else -> "Después quedan ${l.size - 1} más." })
        col.addView(k.fila(*sugeridas(d.fecha, e).map { t -> k.boton(t) { a.hacer { cambiar(d.fecha, d.tramos.lastIndex, true, t) } }.apply { textSize = 19f } }.toTypedArray(), arriba = 18))
        col.addView(k.boton("Otra hora", Estilo.TONAL) { pedirSalida(d) })
        a.pie(col, k.boton("No me acuerdo", Estilo.TONAL) { a.hacer { synchronized(v.nodo) { c.noRecuerdo(d.fecha, Reloj.ms()) } } })
    }

    private fun responder(f: String) {
        val d = c.dia(f); val col = a.hoja("${v.otro} pregunta: ¿el ${Textos.bajo(f)} está bien?", d?.let { Textos.detalle(it) } ?: "No está anotado")
        col.addView(k.boton("Sí, está bien") { v.nodo.responder(f); Sincro.cambio(a, v); a.listo("Respondido.") }.apply { layoutParams = k.ancho(18) })
        col.addView(k.boton("Corregir", Estilo.TONAL) { if (d != null) corregir(f) else queAnotamos(f) }); a.pie(col)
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
        if (Reloj.minutos() - Calculo.minutos(entra) > v.duracionHabitual() + 120) {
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
        fun poner(m: Int) { minutos = m.coerceIn(0, 1435); hora.text = Textos.hora(minutos); hora.contentDescription = "Hora elegida: ${hora.text}"; error.text = "" }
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

    /** Una semana de días, con flechas para ir de una a otra. La usan las dos partes. */
    fun semana(titulo: String, valor: String, enSemana: String, ir: (String) -> Unit, detalle: (Dia) -> String, tocar: (String) -> Unit, vacio: String): LinearLayout {
        val hoy = Reloj.hoy(); val f = LocalDate.parse(enSemana); val lunes = f.minusDays((f.dayOfWeek.value - 1).toLong()); val domingo = lunes.plusDays(6)
        a.dejar(); a.atras = { a.inicio() }; val col = k.pantalla()
        col.addView(LinearLayout(a).apply {
            gravity = Gravity.BOTTOM; addView(k.titulo(titulo).apply { layoutParams = k.parte(); setSingleLine() })
            addView(k.texto(valor, 20f, 700, Paleta.petroleo, 0).apply { setSingleLine(); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT) })
        })
        // La semana y sus flechas van en un solo renglón, arriba de los días.
        fun flecha(s: String, que: String, d: LocalDate) = k.boton(s, Estilo.TONAL) { ir(d.toString()) }.apply { contentDescription = que; textSize = 20f; minHeight = k.dp(48); minimumHeight = k.dp(48); layoutParams = LinearLayout.LayoutParams(k.dp(56), LinearLayout.LayoutParams.WRAP_CONTENT) }
        val antes = flecha("←", "Semana anterior", lunes.minusDays(7)); val despues = flecha("→", "Semana siguiente", lunes.plusDays(7)); val todos = v.nodo.libro.dias()
        if (lunes.minusDays(1).toString() < (todos.firstOrNull()?.fecha ?: hoy)) antes.visibility = View.INVISIBLE
        if (domingo.toString() >= hoy) despues.visibility = View.INVISIBLE
        col.addView(LinearLayout(a).apply {
            layoutParams = k.ancho(10); gravity = Gravity.CENTER_VERTICAL; addView(antes)
            addView(k.texto(if (lunes.month == domingo.month) "Semana del ${lunes.dayOfMonth} al ${domingo.dayOfMonth}" else "Semana del ${lunes.dayOfMonth}/${lunes.monthValue} al ${domingo.dayOfMonth}/${domingo.monthValue}", 16f, 500, arriba = 0).apply { gravity = Gravity.CENTER; setSingleLine(); layoutParams = k.parte() }); addView(despues)
        })
        val dias = todos.filter { it.fecha >= lunes.toString() && it.fecha <= domingo.toString() }
        if (dias.size <= 4) col.addView(k.texto(if (dias.isEmpty()) "Esta semana no hay nada anotado." else vacio, 15f, color = Paleta.suave, arriba = 8))
        for (d in dias) {
            val cuenta = Textos.cuenta(d, redondeo(d.fecha)).removePrefix("cuenta como ")
            col.addView(k.renglon(k.texto(Textos.largo(d.fecha), 16f, 600, arriba = 0).apply { setSingleLine(); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT) },
                detalle(d), cuenta) { tocar(d.fecha) }.apply { contentDescription = "${Textos.largo(d.fecha)}: ${detalle(d)}. $cuenta" })
        }
        col.addView(k.resorte()); return col
    }

    private fun miMes(enSemana: String) {
        val mes = Reloj.mes(); val col = semana("Mi ${Textos.mes("$mes-01")}", Textos.horas(v.horasDelMes(mes)), enSemana, ::miMes, { Textos.detalle(it) }, ::corregir, "Tocá un día para corregirlo.")
        col.addView(k.fila(k.boton("Volver", Estilo.TONAL) { a.inicio() }, k.boton("Me olvidé de un día", Estilo.TONAL) { meOlvide() }.apply { layoutParams = k.parte(peso = 1.6f) }))
    }

    private fun meOlvide() {
        val hoy = LocalDate.parse(Reloj.hoy()); val col = a.hoja("¿Qué día fue?") { miMes(hoy.toString()) }
        val otro = k.boton("Otro día", Estilo.TONAL) { a.alta.fecha(hoy.toString(), hoy.toString()) { f -> if (c.dia(f) != null) a.listo("El ${Textos.bajo(f)} ya está anotado. Se corrige desde «Mi ${Textos.mes(f)}».") else queAnotamos(f) } }
        // Los últimos siete días sin anotar, de a dos por renglón.
        a.grilla(col, (1..7).map { hoy.minusDays(it.toLong()).toString() }.filter { c.dia(it) == null }.map { f -> k.boton(Textos.largo(f)) { queAnotamos(f) } } + otro, 18); a.pie(col)
    }

    private fun queAnotamos(f: String) {
        val col = a.hoja("${Textos.largo(f)}: ¿qué anotamos?"); col.addView(k.boton("Trabajé") { anotarTrabajo(f) }.apply { layoutParams = k.ancho(18) })
        for (t in listOf(Tipo.ENFERMA, Tipo.VACACIONES, Tipo.FERIADO, Tipo.NOVINO)) if (t != Tipo.FERIADO || v.casa == null || Calculo.esFeriado(v.cuentas!!.ajustes(f.take(7)), f)) col.addView(k.boton(Textos.quePaso(t), Estilo.TONAL) { marcar(f, t) })
        a.pie(col)
    }

    private fun anotarTrabajo(f: String) {
        pedirHora("El ${Textos.bajo(f)}, ¿a qué hora llegaste?", emptyList(), llegadaHabitual()) { e ->
            if (f == Reloj.hoy() && e > hora()) throw NoSePuede("Esa hora todavía no pasó.")
            val s = sugeridas(f, e); pedirHora("Llegaste a las $e. ¿A qué hora te fuiste?", s, s[s.size / 2]) { h -> a.listo(synchronized(v.nodo) { c.anotarDia(f, e, h, Reloj.hoy(), hora(), Reloj.ms()) }) }
        }
    }

    /** Un renglón por entrada del día, con su llegada y su salida. Si hay muchas van de a cuatro, empezando por las últimas. */
    private fun corregir(f: String, hasta: Int = Int.MAX_VALUE) {
        val d = c.dia(f) ?: return a.inicio(); val fin = minOf(hasta, d.tramos.size); val desde = maxOf(0, fin - 4); val muchas = d.tipo == Tipo.TRABAJO && d.tramos.size > 4
        val col = a.hoja(Textos.largo(f), (if (muchas) "Entradas ${desde + 1} a $fin, de ${d.tramos.size}" else Textos.detalle(d)) + if (d.noRecuerda) ". Queda para hablarlo con ${v.otro}." else "")
        if (d.tipo == Tipo.TRABAJO) d.tramos.withIndex().toList().subList(desde, fin).forEach { (i, t) ->
            col.addView(k.fila(
                k.boton(k.dosRenglones("Llegada", t.entra)) { pedirHora("El ${Textos.bajo(f)}, ¿a qué hora llegaste?", emptyList(), t.entra) { h -> a.listo(cambiar(f, i, false, h)) } },
                k.boton(t.sale?.let { k.dosRenglones("Salida", it) } ?: "Anotar la salida") {
                    val s = sugeridas(f, t.entra); pedirHora("El ${Textos.bajo(f)}, ¿a qué hora te fuiste?", if (t.sale == null) s else emptyList(), t.sale ?: s[s.size / 2]) { h -> a.listo(cambiar(f, i, true, h)) }
                }, arriba = if (i == desde) 18 else 10))
        }
        if (muchas) col.addView(k.boton(if (desde > 0) "Ver las anteriores" else "Ver las últimas", Estilo.TONAL) { corregir(f, if (desde > 0) desde else Int.MAX_VALUE) })
        col.addView(k.boton(if (d.tipo == Tipo.TRABAJO) "No trabajé ese día" else "Cambiar lo que pasó", Estilo.TONAL) { queAnotamos(f) }); col.addView(k.resorte())
        col.addView(k.fila(k.boton("Volver", Estilo.TONAL) { a.inicio() }, k.boton("Borrar este día", Estilo.PELIGRO) { a.hacer { synchronized(v.nodo) { c.borrar(f, Reloj.ms()) } } }))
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
            k.ajuste("Más", "copiar, casas, teléfono…") { mas() },
            a.app.renglon(),
        ).forEachIndexed { i, x -> if (i == 0) x.layoutParams = k.ancho(14); col.addView(x) }
        a.pie(col)
    }

    private fun mas() {
        val col = a.hoja("Más") { ajustes() }; val nota = k.texto("", 16f, 500, Paleta.verde, 8)
        a.grilla(col, listOf(
            k.opcion("Copiar", "mis horas") { copiar(); nota.text = "Copiado. Lo podés pegar donde quieras." },
            if (v.nodo.vinculado) k.opcion("Pasar mis horas", "con un código") { a.alta.conCodigo { mas() } } else k.opcion("Vincular con", v.otro) { a.alta.buzon { a.alta.vincular() } },
            k.opcion("Cambié", "de teléfono") { cambie() },
            k.opcion("Agregar", "otra casa") { a.alta.agregar() },
            k.opcion("Dejar de usar", v.titulo) { dejarCasa() },
        ))
        col.addView(nota); a.pie(col)
    }

    private fun calculo() {
        val casa = v.casa!!; val mes = Reloj.mes(); val r = casa.reglasDe(mes); val l = v.cuentas!!.liquidar(mes); val col = a.hoja("Cómo se calcula mi pago") { ajustes() }
        col.addView(k.dato("Valor de la hora", Textos.plata(casa.valorEn(Reloj.hoy()), 2)).apply { layoutParams = k.ancho(14) })
        casa.minimo()?.let { col.addView(k.dato("Mínimo de ARCA, ${Textos.mes("${casa.ultimaEscala}-01")}", Textos.plata(it, 2))) }
        col.addView(k.dato("Categoría", casa.acuerdo.categoria.nombre)); col.addView(k.dato("Modalidad", if (casa.acuerdo.conRetiro) "con retiro" else "sin retiro"))
        col.addView(k.dato("Antigüedad", Textos.numero(l.pctAntiguedad) + "%")); col.addView(k.dato("Viáticos", if (r.viaTipo == bitacora.calculo.Viatico.PORCENTAJE) Textos.numero(r.via) + "%" else Textos.plata(r.viaMonto, 2) + " por jornada"))
        col.addView(k.dato("Feriado trabajado", "+${Textos.numero(r.recFer)}%")); col.addView(k.dato("Hora extra", "+${Textos.numero(r.ext)}%")); col.addView(k.dato("Redondeo", REDONDEOS.getValue(r.redondeo)))
        col.addView(k.dato("Lo que va del mes, estimado", Textos.plata(v.cuentas!!.total(mes), 2), true))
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
    private fun copiar() {
        val hoy = Reloj.hoy(); val dias = c.delMes(hoy)
        val t = "${Textos.mes(hoy).replaceFirstChar { it.uppercase() }} ${hoy.take(4)}\n" + dias.joinToString("\n") { d -> "${Textos.largo(d.fecha)}: ${Textos.detalle(d)}" + Textos.cuenta(d, redondeo(d.fecha)).let { if (it.isEmpty()) "" else ", $it" } } +
            "\nTotal: ${Textos.horas(v.horasDelMes(hoy.take(7)))}"
        a.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Mis horas", t))
    }
}
