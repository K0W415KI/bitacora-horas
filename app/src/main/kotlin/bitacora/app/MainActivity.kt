package bitacora.app

import android.app.Activity
import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import bitacora.calculo.Calculo
import bitacora.calculo.Cuaderno
import bitacora.calculo.Dia
import bitacora.calculo.Hecho
import bitacora.calculo.NoSePuede
import bitacora.calculo.Textos
import bitacora.calculo.Tipo
import java.time.LocalDate

/**
 * La pantalla de quien trabaja. Una sola cosa grande para tocar, la puerta, y abajo dos accesos.
 * Regla de diseño: ninguna pantalla tiene scroll. Lo que no entra va a una hoja aparte, que
 * ocupa toda la pantalla y siempre tiene «Volver». Las preguntas salen de a una, la hora se
 * elige sin teclado y cada paso se puede deshacer.
 */
class MainActivity : Activity() {
    private lateinit var datos: Datos
    private val c: Cuaderno get() = datos.cuaderno
    private val h = Handler(Looper.getMainLooper())
    private var aviso = ""
    private var deshacer = ""
    private var enHoja = false
    private var minutoPintado = -1
    private val tic = object : Runnable {
        override fun run() { if (!enHoja && datos.miNombre.isNotEmpty() && Reloj.minutos() != minutoPintado) principal(); h.postDelayed(this, 15_000) }
    }

    private val petroleo = Color.parseColor("#0B4F56")
    private val profundo = Color.parseColor("#0B3F45")
    private val salmon = Color.parseColor("#F7BDA9")
    private val sobreSalmon = Color.parseColor("#3A150B")
    private val tinta = Color.parseColor("#10302F")
    private val suave = Color.parseColor("#3F5856")
    private val panel = Color.parseColor("#EEF5F4")
    private val amarillo = Color.parseColor("#FFD76A")
    private val sobreAmarillo = Color.parseColor("#3B2A00")
    private val rojo = Color.parseColor("#A3210B")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        datos = Datos(this)
        if (datos.miNombre.isEmpty()) alta() else principal()
    }

    override fun onResume() { super.onResume(); h.removeCallbacks(tic); h.post(tic) }
    override fun onPause() { super.onPause(); h.removeCallbacks(tic) }

    @Deprecated("Sigue siendo la forma simple de atender «atrás» sin bibliotecas")
    override fun onBackPressed() { if (enHoja && datos.miNombre.isNotEmpty()) principal() else @Suppress("DEPRECATION") super.onBackPressed() }

    // Piezas

    private fun dp(n: Int): Int = (n * resources.displayMetrics.density).toInt()
    private fun ancho(arriba: Int = 10) = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(arriba) }
    private fun parte(izquierda: Int = 0) = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(izquierda) }

    private fun texto(s: String, sp: Float = 18f, negrita: Boolean = false, color: Int = tinta, arriba: Int = 8): TextView = TextView(this).apply {
        text = s; textSize = sp; setTextColor(color); setLineSpacing(0f, 1.1f)
        if (negrita) setTypeface(typeface, Typeface.BOLD)
        layoutParams = ancho(arriba)
    }

    private fun boton(s: String, fondo: Int = petroleo, letra: Int = Color.WHITE, borde: Int? = null, alTocar: () -> Unit): Button = Button(this).apply {
        text = s; textSize = 18f; isAllCaps = false; minHeight = dp(56); minimumHeight = dp(56); setPadding(dp(8), dp(6), dp(8), dp(6)); stateListAnimator = null
        setTextColor(letra)
        background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(fondo); if (borde != null) setStroke(dp(2), borde) }
        layoutParams = ancho()
        setOnClickListener { alTocar() }
    }

    private fun botonClaro(s: String, alTocar: () -> Unit): Button = boton(s, Color.WHITE, petroleo, petroleo, alTocar)

    /** Un texto subrayado que se toca: para lo secundario. */
    private fun enlace(s: String, color: Int = petroleo, alTocar: () -> Unit): Button = Button(this).apply {
        text = s; textSize = 18f; isAllCaps = false; minHeight = dp(48); minimumHeight = dp(48); stateListAnimator = null; setBackgroundColor(Color.TRANSPARENT)
        setTextColor(color); setTypeface(typeface, Typeface.BOLD); paintFlags = paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
        layoutParams = ancho(0)
        setOnClickListener { alTocar() }
    }

    /** Varios botones repartidos en un renglón. */
    private fun fila(vararg botones: View, arriba: Int = 10): LinearLayout = LinearLayout(this).apply {
        layoutParams = ancho(arriba); gravity = Gravity.CENTER_VERTICAL
        botones.forEachIndexed { i, b -> addView(b, parte(if (i == 0) 0 else 8)) }
    }

    private fun seccion(fondo: Int = Color.WHITE): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(10), dp(16), dp(12)); setBackgroundColor(fondo)
    }

    /** Todo el contenido va en una columna del alto de la pantalla. No hay scroll. */
    private fun raiz(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.WHITE) }
        setContentView(FrameLayout(this).apply { fitsSystemWindows = true; setBackgroundColor(Color.WHITE); addView(col, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)) })
        return col
    }

    /** Una hoja con un título, que ocupa toda la pantalla. Siempre se puede volver. */
    private fun hoja(titulo: String, detalle: String = ""): LinearLayout {
        enHoja = true
        val col = seccion().apply { setPadding(dp(16), dp(18), dp(16), dp(16)) }
        raiz().addView(col, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT))
        col.addView(texto(titulo, 23f, true, arriba = 0))
        if (detalle.isNotEmpty()) col.addView(texto(detalle, 17f, arriba = 4))
        return col
    }

    private fun volver(col: LinearLayout) { if (datos.miNombre.isNotEmpty()) col.addView(botonClaro("Volver") { principal() }) }

    private fun listo(r: Hecho) { aviso = r.aviso; deshacer = r.deshacer; principal() }

    /** Hace algo en el cuaderno y vuelve a la pantalla principal, con el resultado o con el motivo por el que no se pudo. */
    private fun hacer(f: () -> Hecho) {
        try { listo(f()) } catch (e: NoSePuede) { aviso = e.message ?: ""; deshacer = ""; principal() }
    }

    private fun ahora(): String = Textos.hora(Reloj.minutos())
    private fun fechaLarga(f: String) = "${Textos.largo(f)} de ${Textos.mes(f)}"
    private fun horasDelMes(hoy: String) = Textos.horas(c.delMes(hoy).sumOf { Calculo.horasDia(it, datos.redondeo) })

    // Primer uso

    /** Corta y arriba, para que entre completa por encima del teclado. */
    private fun alta() {
        val col = hoja(if (datos.miNombre.isEmpty()) "¿Cómo te llamás?" else "Los nombres")
        fun campo(rotulo: String, valor: String): EditText {
            col.addView(texto(rotulo, 16f, true, arriba = 8))
            return EditText(this).apply { setText(valor); textSize = 20f; setSingleLine(); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS; layoutParams = ancho(0); col.addView(this) }
        }
        val yo = campo("Tu nombre", datos.miNombre)
        val otro = campo("Nombre de quien te paga", datos.suNombre)
        val error = texto("", 17f, true, rojo, 2); col.addView(error)
        val seguir = boton("Seguir") {
            val a = yo.text.toString().trim().take(24); val b = otro.text.toString().trim().take(24)
            if (a.isEmpty() || b.isEmpty()) error.text = "Completá los dos nombres."
            else { val primera = datos.miNombre.isEmpty(); datos.miNombre = a; datos.suNombre = b; if (primera) bienvenida() else principal() }
        }
        if (datos.miNombre.isEmpty()) col.addView(seguir.apply { layoutParams = ancho(4) }) else col.addView(fila(seguir, botonClaro("Volver") { principal() }, arriba = 4))
    }

    private fun bienvenida() {
        val col = hoja("Listo, ${datos.miNombre}")
        col.addView(texto("La app guarda tus días y horas en este teléfono. No usa tu ubicación, tus contactos ni tus fotos."))
        col.addView(texto("Cuando llegues, tocá la puerta. Cuando te vayas, también. Si te equivocás, todo se puede corregir."))
        col.addView(boton("Empezar") { principal() })
    }

    // Pantalla principal: la puerta, el botón, una franja de estado y dos accesos. Nada más.

    private fun principal() {
        enHoja = false; minutoPintado = Reloj.minutos()
        val hoy = Reloj.hoy(); val dia = c.dia(hoy); val adentro = c.enCurso(hoy); val hecho = dia != null && !adentro
        val col = raiz()

        val sobre = if (adentro) Color.WHITE else sobreSalmon
        val pared = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(if (adentro) profundo else salmon); setPadding(0, dp(12), 0, 0) }
        pared.addView(texto(fechaLarga(hoy), 25f, true, sobre, 0).apply { gravity = Gravity.CENTER })
        val estado = when { adentro -> "Llegaste a las ${dia!!.tramos.last().entra}"; hecho -> ""; else -> "Son las ${ahora()}" }
        if (estado.isNotEmpty()) pared.addView(texto(estado, 19f, false, sobre, 2).apply { gravity = Gravity.CENTER })
        val elastico = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        if (hecho) {
            val resumen = seccion(panel).apply { gravity = Gravity.CENTER_VERTICAL }
            resumen.addView(texto("✓ Hoy: ${Textos.detalle(dia!!)}", 22f, true, arriba = 0))
            Textos.cuenta(dia, datos.redondeo).let { if (it.isNotEmpty()) resumen.addView(texto(it, 18f, arriba = 2)) }
            pared.addView(resumen, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(12) })
        } else {
            val rotulo = if (adentro) "Me voy" else "Llegué"
            pared.addView(PuertaView(this).apply { abierta = adentro; contentDescription = rotulo; setOnClickListener { tocarPuerta() } }, elastico)
            pared.addView(Button(this).apply {
                text = rotulo; textSize = 32f; isAllCaps = false; minHeight = dp(80); minimumHeight = dp(80); stateListAnimator = null; setTypeface(typeface, Typeface.BOLD)
                setTextColor(if (adentro) profundo else Color.WHITE); setBackgroundColor(if (adentro) Color.WHITE else petroleo)
                setOnClickListener { tocarPuerta() }
            })
        }
        if (adentro) pared.addView(enlace("Llegué antes", sobre) { llegueAntes(hoy, dia!!) })
        if (hecho && dia!!.tipo == Tipo.TRABAJO) pared.addView(enlace("Volví a entrar", sobre) { hacer { c.llegar(hoy, ahora(), Reloj.ms()) } })
        col.addView(pared, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val est = seccion(panel)
        if (aviso.isNotEmpty()) {
            est.addView(texto(aviso, 18f, true, arriba = 0).apply { maxLines = 2 })
            if (deshacer.isNotEmpty() && c.sePuedeDeshacer) est.addView(enlace(deshacer) { hacer { c.deshacer(Reloj.ms()) } }.apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL })
        } else est.addView(texto(if (c.libro.asientos.isEmpty()) "Tocá la puerta cuando llegues." else "Guardado en tu teléfono.", 17f, arriba = 0))
        col.addView(est)

        // El amarillo aparece solo cuando falta algo, y ocupa un renglón.
        c.abiertos(hoy).firstOrNull()?.let { d ->
            col.addView(LinearLayout(this).apply {
                setBackgroundColor(amarillo); setPadding(dp(16), dp(6), dp(16), dp(6)); gravity = Gravity.CENTER_VERTICAL
                addView(texto("! Falta la salida del ${Textos.bajo(d.fecha)}", 18f, true, sobreAmarillo, 0).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
                addView(boton("Contestar", sobreAmarillo, amarillo) { preguntar() }.apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT); setPadding(dp(16), 0, dp(16), 0) })
            })
        }

        col.addView(fila(botonClaro("Mi ${Textos.mes(hoy)}: ${horasDelMes(hoy)}") { miMes(hoy) }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f) },
            botonClaro("Ayuda") { ayuda() }, arriba = 0).apply { setPadding(dp(16), dp(8), dp(16), dp(10)) })
    }

    /** Las preguntas salen de a una. */
    private fun preguntar() {
        val l = c.abiertos(Reloj.hoy()); val d = l.firstOrNull() ?: return principal()
        val e = d.tramos.last().entra
        val col = hoja("El ${Textos.bajo(d.fecha)} llegaste a las $e. ¿A qué hora te fuiste?", when (l.size) { 1 -> ""; 2 -> "Después queda 1 más."; else -> "Después quedan ${l.size - 1} más." })
        col.addView(fila(*sugeridas(e).map { t -> boton(t) { hacer { c.cambiarHora(d.fecha, d.tramos.lastIndex, true, t, Reloj.hoy(), ahora(), Reloj.ms()) } } }.toTypedArray(), arriba = 14))
        col.addView(botonClaro("Otra hora") { pedirSalida(d) })
        col.addView(botonClaro("No me acuerdo") { hacer { c.noRecuerdo(d.fecha, Reloj.ms()) } })
        volver(col)
    }

    /** Tres horas cercanas a la salida habitual, siempre posteriores a la llegada. */
    private fun sugeridas(entra: String): List<String> {
        val e = Calculo.minutos(entra); val base = e + datos.duracionHabitual()
        return listOf(-30, 0, 30).map { Textos.hora(minOf(1439, maxOf(e + 30, base + it))) }.distinct()
    }

    // Acciones

    private fun tocarPuerta() {
        val hoy = Reloj.hoy(); val dia = c.dia(hoy)
        if (!c.enCurso(hoy)) { hacer { c.llegar(hoy, ahora(), Reloj.ms()) }; return }
        val entra = dia!!.tramos.last().entra
        if (Reloj.minutos() - Calculo.minutos(entra) > datos.duracionHabitual() + 120) {
            // Pasó mucho más que una jornada: puede que se haya olvidado de marcar la salida.
            val col = hoja("Son las ${ahora()}. ¿A qué hora te fuiste?", "Llegaste a las $entra.")
            col.addView(boton("Recién ahora") { hacer { c.salir(hoy, ahora(), Reloj.ms()) } })
            col.addView(botonClaro("Me fui antes") { pedirSalida(dia) })
            volver(col)
        } else hacer { c.salir(hoy, ahora(), Reloj.ms()) }
    }

    private fun llegueAntes(hoy: String, dia: Dia) {
        val i = dia.tramos.lastIndex
        pedirHora("¿A qué hora llegaste?", emptyList(), dia.tramos[i].entra) { v -> listo(c.cambiarHora(hoy, i, false, v, hoy, ahora(), Reloj.ms())) }
    }

    private fun pedirSalida(d: Dia) {
        val i = d.tramos.lastIndex; val s = sugeridas(d.tramos[i].entra)
        pedirHora(if (d.fecha == Reloj.hoy()) "¿A qué hora te fuiste?" else "El ${Textos.bajo(d.fecha)}, ¿a qué hora te fuiste?", s, s[s.size / 2]) { v ->
            listo(c.cambiarHora(d.fecha, i, true, v, Reloj.hoy(), ahora(), Reloj.ms()))
        }
    }

    /**
     * Pide una hora sin teclado: se toca una sugerida o se ajusta la que está, de a 5 minutos o de a
     * una hora. Así no hay forma de escribirla mal y el botón «Guardar» nunca queda tapado.
     * [guardar] recibe la hora elegida; si no se puede, el motivo se muestra acá mismo.
     */
    private fun pedirHora(titulo: String, sugeridas: List<String>, valor: String, guardar: (String) -> Unit) {
        val col = hoja(titulo)
        var minutos = Calculo.minutos(valor)
        val hora = texto(valor, 46f, true, arriba = 10).apply { gravity = Gravity.CENTER; contentDescription = "Hora elegida: $valor" }
        val error = texto("", 17f, true, rojo, 4)
        fun poner(m: Int) { minutos = m.coerceIn(0, 1435); hora.text = Textos.hora(minutos); hora.contentDescription = "Hora elegida: ${hora.text}"; error.text = "" }
        if (sugeridas.isNotEmpty()) col.addView(fila(*sugeridas.map { s -> botonClaro(s) { poner(Calculo.minutos(s)) } }.toTypedArray(), arriba = 12))
        col.addView(hora)
        col.addView(fila(botonClaro("− 1 h") { poner(minutos - 60) }, botonClaro("− 5 min") { poner(minutos - 5) }, botonClaro("+ 5 min") { poner(minutos + 5) }, botonClaro("+ 1 h") { poner(minutos + 60) }, arriba = 6))
        col.addView(error)
        col.addView(boton("Guardar") { try { guardar(Textos.hora(minutos)) } catch (e: NoSePuede) { error.text = e.message } })
        volver(col)
    }

    /** A qué hora suele llegar, según lo anotado. Sirve de punto de partida al anotar un día olvidado. */
    private fun llegadaHabitual(): String =
        c.libro.dias().filter { it.tipo == Tipo.TRABAJO }.map { it.tramos.first().entra }.sorted().let { if (it.isEmpty()) "08:00" else it[it.size / 2] }

    /** El mes, de a una semana por pantalla. Tocar un día lo abre para corregirlo. */
    private fun miMes(enSemana: String) {
        val hoy = Reloj.hoy(); val f = LocalDate.parse(enSemana)
        val lunes = f.minusDays((f.dayOfWeek.value - 1).toLong()); val domingo = lunes.plusDays(6)
        val col = hoja("Mi ${Textos.mes(hoy)}: ${horasDelMes(hoy)}")
        // La semana y sus flechas van en un solo renglón, arriba de los días.
        val antes = botonClaro("← Antes") { miMes(lunes.minusDays(7).toString()) }.apply { contentDescription = "Semana anterior" }
        val despues = botonClaro("Después →") { miMes(lunes.plusDays(7).toString()) }.apply { contentDescription = "Semana siguiente" }
        if (lunes.minusDays(1).toString() < (c.libro.dias().firstOrNull()?.fecha ?: hoy)) antes.visibility = View.INVISIBLE
        if (domingo.toString() >= hoy) despues.visibility = View.INVISIBLE
        col.addView(LinearLayout(this).apply {
            layoutParams = ancho(6); gravity = Gravity.CENTER_VERTICAL
            addView(antes, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(texto("Semana del ${lunes.dayOfMonth} al ${domingo.dayOfMonth}", 16f, true, arriba = 0).apply { setSingleLine() }.apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(despues, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        })
        val dias = c.libro.dias().filter { it.fecha >= lunes.toString() && it.fecha <= domingo.toString() }
        // Con pocos días se explica que se tocan; con la semana llena el renglón no entra y los botones hablan solos.
        if (dias.size <= 4) col.addView(texto(if (dias.isEmpty()) "Esta semana no hay nada anotado." else "Tocá un día para corregirlo.", 16f, false, suave, 6))
        for (d in dias) {
            val cuenta = Textos.cuenta(d, datos.redondeo).removePrefix("cuenta como ")
            // Primero cuánto suma, que es lo que más se mira; el detalle se corta si no entra y está completo al tocar.
            col.addView(botonClaro(Textos.largo(d.fecha) + (if (cuenta.isNotEmpty()) " · $cuenta" else "") + " · " + Textos.detalle(d)) { corregir(d.fecha) }.apply {
                textSize = 16f; minHeight = dp(48); minimumHeight = dp(48); setSingleLine(); ellipsize = android.text.TextUtils.TruncateAt.END; gravity = Gravity.START or Gravity.CENTER_VERTICAL; setPadding(dp(12), 0, dp(12), 0); layoutParams = ancho(4)
            })
        }
        col.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f)) // empuja los botones al pie
        col.addView(fila(botonClaro("Me olvidé de anotar un día") { meOlvide() }.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f) }, botonClaro("Volver") { principal() }))
    }

    private fun meOlvide() {
        val hoy = LocalDate.parse(Reloj.hoy())
        val col = hoja("¿Qué día fue?")
        val otro = botonClaro("Otro día") {
            DatePickerDialog(this, { _, a, m, d ->
                val f = LocalDate.of(a, m + 1, d).toString()
                if (c.dia(f) != null) { aviso = "El ${Textos.bajo(f)} ya está anotado. Se corrige desde «Mi ${Textos.mes(f)}»."; deshacer = ""; principal() } else queAnotamos(f)
            }, hoy.year, hoy.monthValue - 1, hoy.dayOfMonth).apply { datePicker.maxDate = Reloj.ms() }.show()
        }
        // Los últimos siete días sin anotar, de a dos por renglón.
        val libres: List<View> = (1..7).map { hoy.minusDays(it.toLong()).toString() }.filter { c.dia(it) == null }.map { f -> boton(Textos.largo(f)) { queAnotamos(f) } }
        (libres + otro + botonClaro("Volver") { principal() }).chunked(2).forEach { par -> col.addView(fila(*par.toTypedArray())) }
    }

    private fun queAnotamos(f: String) {
        val col = hoja("${Textos.largo(f)}: ¿qué anotamos?")
        col.addView(boton("Trabajé") { anotarTrabajo(f) })
        val horas = Math.round(datos.duracionHabitual() / 30.0) / 2.0
        for (t in listOf(Tipo.ENFERMA, Tipo.VACACIONES, Tipo.FERIADO, Tipo.NOVINO))
            col.addView(botonClaro(Textos.quePaso(t)) { hacer { c.marcar(f, t, horas, Reloj.hoy(), Reloj.ms()) } })
        volver(col)
    }

    private fun anotarTrabajo(f: String) {
        pedirHora("El ${Textos.bajo(f)}, ¿a qué hora llegaste?", emptyList(), llegadaHabitual()) { e ->
            if (f == Reloj.hoy() && e > ahora()) throw NoSePuede("Esa hora todavía no pasó.")
            val s = sugeridas(e)
            pedirHora("Llegaste a las $e. ¿A qué hora te fuiste?", s, s[s.size / 2]) { v -> listo(c.anotarDia(f, e, v, Reloj.hoy(), ahora(), Reloj.ms())) }
        }
    }

    /** Un renglón por entrada del día, con su llegada y su salida. */
    private fun corregir(f: String) {
        val d = c.dia(f) ?: return principal()
        val col = hoja(Textos.largo(f), Textos.detalle(d))
        if (d.tipo == Tipo.TRABAJO) d.tramos.forEachIndexed { i, t ->
            col.addView(fila(
                boton("Llegada ${t.entra}") {
                    pedirHora("El ${Textos.bajo(f)}, ¿a qué hora llegaste?", emptyList(), t.entra) { v -> listo(c.cambiarHora(f, i, false, v, Reloj.hoy(), ahora(), Reloj.ms())) }
                },
                boton(if (t.sale != null) "Salida ${t.sale}" else "Anotar la salida") {
                    val s = sugeridas(t.entra)
                    pedirHora("El ${Textos.bajo(f)}, ¿a qué hora te fuiste?", if (t.sale == null) s else emptyList(), t.sale ?: s[s.size / 2]) { v ->
                        listo(c.cambiarHora(f, i, true, v, Reloj.hoy(), ahora(), Reloj.ms()))
                    }
                }))
        }
        col.addView(botonClaro(if (d.tipo == Tipo.TRABAJO) "No trabajé ese día" else "Cambiar lo que pasó") { queAnotamos(f) })
        col.addView(fila(botonClaro("Volver") { principal() }, boton("Borrar este día", Color.WHITE, rojo, rojo) { hacer { c.borrar(f, Reloj.ms()) } }))
    }

    private fun ayuda() {
        val col = hoja("Ayuda")
        col.addView(texto("La app guarda tus días y horas en este teléfono. No usa tu ubicación, tus contactos ni tus fotos.", 17f))
        col.addView(texto("Todavía no le pasa nada a nadie. Cuando los dos teléfonos estén vinculados, a ${datos.suNombre} le va a llegar solo.", 17f))
        col.addView(texto("Lo que anotás no se borra: si corregís un día, queda guardado también cómo estaba antes.", 17f))
        val nota = texto("", 17f, true, arriba = 4)
        col.addView(botonClaro("Copiar mis horas") {
            val hoy = Reloj.hoy(); val dias = c.delMes(hoy)
            val t = "${Textos.mes(hoy).replaceFirstChar { it.uppercase() }} ${hoy.take(4)}\n" +
                dias.joinToString("\n") { d -> "${Textos.largo(d.fecha)}: ${Textos.detalle(d)}" + Textos.cuenta(d, datos.redondeo).let { if (it.isEmpty()) "" else ". $it" } } +
                "\nTotal: ${Textos.horas(dias.sumOf { Calculo.horasDia(it, datos.redondeo) })}"
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Mis horas", t))
            nota.text = "Copiado. Lo podés pegar donde quieras."
        })
        col.addView(nota)
        col.addView(botonClaro("Cambiar los nombres") { alta() })
        volver(col)
    }
}
