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
import android.widget.LinearLayout
import android.widget.ScrollView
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
 * La pantalla de quien trabaja. Una sola cosa grande para tocar, la puerta, y debajo lo que hace
 * falta de vez en cuando. Las preguntas salen de a una y cada paso se puede deshacer.
 */
class MainActivity : Activity() {
    private lateinit var datos: Datos
    private val c: Cuaderno get() = datos.cuaderno
    private val h = Handler(Looper.getMainLooper())
    private var aviso = ""
    private var deshacer = ""
    private var enHoja = false
    private var minutoPintado = -1
    private var lista: ScrollView? = null
    private val tic = object : Runnable {
        override fun run() { if (!enHoja && datos.miNombre.isNotEmpty() && Reloj.minutos() != minutoPintado) principal(conservar = true); h.postDelayed(this, 15_000) }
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
    private fun ancho(arriba: Int = 12) = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(arriba) }

    private fun texto(s: String, sp: Float = 18f, negrita: Boolean = false, color: Int = tinta, arriba: Int = 8): TextView = TextView(this).apply {
        text = s; textSize = sp; setTextColor(color); setLineSpacing(0f, 1.15f)
        if (negrita) setTypeface(typeface, Typeface.BOLD)
        layoutParams = ancho(arriba)
    }

    private fun boton(s: String, fondo: Int = petroleo, letra: Int = Color.WHITE, borde: Int? = null, alTocar: () -> Unit): Button = Button(this).apply {
        text = s; textSize = 19f; isAllCaps = false; minHeight = dp(58); setPadding(dp(14), dp(10), dp(14), dp(10)); stateListAnimator = null
        setTextColor(letra)
        background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(fondo); if (borde != null) setStroke(dp(2), borde) }
        layoutParams = ancho()
        setOnClickListener { alTocar() }
    }

    private fun botonClaro(s: String, alTocar: () -> Unit): Button = boton(s, Color.WHITE, petroleo, petroleo, alTocar)

    /** Un texto subrayado que se toca: para lo secundario. */
    private fun enlace(s: String, color: Int = petroleo, alTocar: () -> Unit): Button = Button(this).apply {
        text = s; textSize = 18f; isAllCaps = false; minHeight = dp(52); stateListAnimator = null; setBackgroundColor(Color.TRANSPARENT)
        setTextColor(color); setTypeface(typeface, Typeface.BOLD); paintFlags = paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
        layoutParams = ancho(0)
        setOnClickListener { alTocar() }
    }

    private fun seccion(fondo: Int = Color.WHITE): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(14), dp(18), dp(18)); setBackgroundColor(fondo)
    }

    private fun raiz(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val s = ScrollView(this).apply { fitsSystemWindows = true; setBackgroundColor(Color.WHITE); addView(col) }
        setContentView(s); lista = s
        return col
    }

    /** Una hoja con un título, que ocupa toda la pantalla. Siempre se puede volver. */
    private fun hoja(titulo: String, detalle: String = ""): LinearLayout {
        enHoja = true
        val col = seccion().apply { setPadding(dp(18), dp(22), dp(18), dp(32)) }
        raiz().addView(col)
        col.addView(texto(titulo, 25f, true, arriba = 0))
        if (detalle.isNotEmpty()) col.addView(texto(detalle))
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

    // Primer uso

    private fun alta() {
        val col = hoja(if (datos.miNombre.isEmpty()) "¿Cómo te llamás?" else "Los nombres")
        fun campo(rotulo: String, valor: String): EditText {
            col.addView(texto(rotulo, 17f, true, arriba = 16))
            return EditText(this).apply { setText(valor); textSize = 22f; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS; layoutParams = ancho(2); col.addView(this) }
        }
        val yo = campo("Tu nombre", datos.miNombre)
        val otro = campo("Nombre de quien te paga", datos.suNombre)
        val error = texto("", 18f, true, rojo); col.addView(error)
        col.addView(boton("Seguir") {
            val a = yo.text.toString().trim().take(24); val b = otro.text.toString().trim().take(24)
            if (a.isEmpty() || b.isEmpty()) error.text = "Completá los dos nombres."
            else { val primera = datos.miNombre.isEmpty(); datos.miNombre = a; datos.suNombre = b; if (primera) bienvenida() else principal() }
        })
        volver(col)
    }

    private fun bienvenida() {
        val col = hoja("Listo, ${datos.miNombre}")
        col.addView(texto("La app guarda tus días y horas en este teléfono. No usa tu ubicación, tus contactos ni tus fotos."))
        col.addView(texto("Cuando llegues, tocá la puerta. Cuando te vayas, también. Si te equivocás, todo se puede corregir."))
        col.addView(boton("Empezar") { principal() })
    }

    // Pantalla principal

    private fun principal(conservar: Boolean = false) {
        val y = if (conservar) lista?.scrollY ?: 0 else 0
        enHoja = false; minutoPintado = Reloj.minutos()
        val hoy = Reloj.hoy(); val dia = c.dia(hoy); val adentro = c.enCurso(hoy); val hecho = dia != null && !adentro
        val col = raiz()

        val sobre = if (adentro) Color.WHITE else sobreSalmon
        val pared = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(if (adentro) profundo else salmon); setPadding(0, dp(18), 0, 0) }
        pared.addView(texto(fechaLarga(hoy), 27f, true, sobre, 0).apply { gravity = Gravity.CENTER })
        val estado = when { adentro -> "Llegaste a las ${dia!!.tramos.last().entra}"; hecho -> ""; else -> "Son las ${ahora()}" }
        if (estado.isNotEmpty()) pared.addView(texto(estado, 20f, false, sobre, 4).apply { gravity = Gravity.CENTER })
        if (hecho) {
            val resumen = seccion(panel)
            resumen.addView(texto("✓ Hoy: ${Textos.detalle(dia!!)}", 23f, true, arriba = 0))
            Textos.cuenta(dia, datos.redondeo).let { if (it.isNotEmpty()) resumen.addView(texto(it, 18f, arriba = 2)) }
            pared.addView(resumen, ancho(14))
        } else {
            val rotulo = if (adentro) "Me voy" else "Llegué"
            pared.addView(PuertaView(this).apply { abierta = adentro; contentDescription = rotulo; setOnClickListener { tocarPuerta() } })
            pared.addView(Button(this).apply {
                text = rotulo; textSize = 34f; isAllCaps = false; minHeight = dp(84); stateListAnimator = null; setTypeface(typeface, Typeface.BOLD)
                setTextColor(if (adentro) profundo else Color.WHITE); setBackgroundColor(if (adentro) Color.WHITE else petroleo)
                setOnClickListener { tocarPuerta() }
            })
        }
        if (adentro) pared.addView(enlace("Llegué antes", sobre) { llegueAntes(hoy, dia!!) })
        if (hecho && dia!!.tipo == Tipo.TRABAJO) pared.addView(enlace("Volví a entrar", sobre) { hacer { c.llegar(hoy, ahora(), Reloj.ms()) } })
        col.addView(pared)

        val est = seccion(panel)
        if (aviso.isNotEmpty()) est.addView(texto(aviso, 19f, true, arriba = 0))
        if (aviso.isNotEmpty() && deshacer.isNotEmpty() && c.sePuedeDeshacer) est.addView(enlace(deshacer) { hacer { c.deshacer(Reloj.ms()) } }.apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL })
        est.addView(texto(if (c.libro.asientos.isEmpty()) "Tocá la puerta cuando llegues."
            else "Guardado en tu teléfono. Cuando los dos teléfonos estén vinculados, a ${datos.suNombre} le va a llegar solo.", 17f, arriba = if (aviso.isEmpty()) 0 else 6))
        col.addView(est)

        c.abiertos(hoy).let { l -> if (l.isNotEmpty()) col.addView(pregunta(l.first(), l.size - 1)) }

        val mes = seccion()
        val dias = c.delMes(hoy)
        mes.addView(LinearLayout(this).apply {
            addView(texto("Mi ${Textos.mes(hoy)}", 21f, true, arriba = 0).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
            addView(texto(Textos.horas(dias.sumOf { Calculo.horasDia(it, datos.redondeo) }), 30f, true, arriba = 0).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT) })
            gravity = Gravity.BOTTOM
        })
        mes.addView(botonClaro("Me olvidé de anotar un día") { meOlvide() })
        for (d in dias.sortedByDescending { it.fecha }) {
            mes.addView(View(this).apply { setBackgroundColor(Color.parseColor("#CFDEDC")); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply { topMargin = dp(12) } })
            mes.addView(texto(Textos.largo(d.fecha), 19f, true))
            mes.addView(texto(Textos.detalle(d) + if (d.noRecuerda) ". Queda para hablarlo con ${datos.suNombre}" else "", 17f, false, suave, 0))
            Textos.cuenta(d, datos.redondeo).let { if (it.isNotEmpty()) mes.addView(texto(it, 17f, false, suave, 0)) }
            mes.addView(enlace("Corregir") { corregir(d.fecha) }.apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL; contentDescription = "Corregir el ${Textos.bajo(d.fecha)}" })
        }
        col.addView(mes)
        col.addView(seccion().apply { addView(botonClaro("Ayuda y ajustes") { ayuda() }) })
        if (y > 0) lista?.post { lista?.scrollTo(0, y) }
    }

    /** El amarillo aparece solo cuando falta algo. De a una pregunta por vez. */
    private fun pregunta(d: Dia, quedan: Int): View {
        val e = d.tramos.last().entra; val base = Calculo.minutos(e) + datos.duracionHabitual()
        val caja = seccion(amarillo)
        caja.addView(texto("! El ${Textos.bajo(d.fecha)} llegaste a las $e. ¿A qué hora te fuiste?", 21f, true, sobreAmarillo, 0))
        for (t in sugeridas(e, base)) caja.addView(boton(t, sobreAmarillo, amarillo) { hacer { c.cambiarHora(d.fecha, d.tramos.lastIndex, true, t, Reloj.hoy(), ahora(), Reloj.ms()) } })
        caja.addView(boton("Otra hora", amarillo, sobreAmarillo, sobreAmarillo) { pedirSalida(d) })
        caja.addView(boton("No me acuerdo", amarillo, sobreAmarillo, sobreAmarillo) { hacer { c.noRecuerdo(d.fecha, Reloj.ms()) } })
        if (quedan > 0) caja.addView(texto(if (quedan > 1) "Después quedan $quedan más." else "Después queda 1 más.", 17f, false, sobreAmarillo))
        return caja
    }

    /** Tres horas cercanas a la salida habitual, siempre posteriores a la llegada. */
    private fun sugeridas(entra: String, base: Int): List<String> =
        listOf(-30, 0, 30).map { Textos.hora(minOf(1439, maxOf(Calculo.minutos(entra) + 30, base + it))) }.distinct()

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
        val i = d.tramos.lastIndex; val e = d.tramos[i].entra
        pedirHora(if (d.fecha == Reloj.hoy()) "¿A qué hora te fuiste?" else "El ${Textos.bajo(d.fecha)}, ¿a qué hora te fuiste?",
            sugeridas(e, Calculo.minutos(e) + datos.duracionHabitual()), "") { v -> listo(c.cambiarHora(d.fecha, i, true, v, Reloj.hoy(), ahora(), Reloj.ms())) }
    }

    /**
     * Pide una hora. Se puede tocar una sugerida, escribirla o ajustarla de a 5 minutos.
     * [guardar] recibe la hora ya entendida; si no se puede, el motivo se muestra acá mismo.
     */
    private fun pedirHora(titulo: String, sugeridas: List<String>, valor: String, guardar: (String) -> Unit) {
        val col = hoja(titulo)
        val campo = EditText(this).apply {
            setText(valor); hint = "0:00"; textSize = 38f; gravity = Gravity.CENTER; inputType = InputType.TYPE_CLASS_PHONE; setTypeface(typeface, Typeface.BOLD)
            contentDescription = "Hora"; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val error = texto("", 18f, true, rojo)
        for (s in sugeridas) col.addView(botonClaro(s) { campo.setText(s); error.text = "" })
        fun mover(minutos: Int) {
            val v = Textos.leerHora(campo.text.toString())
            if (v == null) error.text = "Primero elegí o escribí una hora."
            else { campo.setText(Textos.hora((Calculo.minutos(v) + minutos).coerceIn(0, 1435))); error.text = "" }
        }
        col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; layoutParams = ancho(16)
            addView(botonClaro("− 5 min") { mover(-5) }.apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(72)) })
            addView(campo)
            addView(botonClaro("+ 5 min") { mover(5) }.apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(72)) })
        })
        col.addView(error)
        col.addView(boton("Guardar") {
            val v = Textos.leerHora(campo.text.toString())
            if (v == null) error.text = "Escribí la hora así: 8:30."
            else try { guardar(v) } catch (e: NoSePuede) { error.text = e.message }
        })
        volver(col)
    }

    private fun meOlvide() {
        val hoy = LocalDate.parse(Reloj.hoy())
        val col = hoja("¿Qué día fue?")
        (1..7).map { hoy.minusDays(it.toLong()).toString() }.filter { c.dia(it) == null }.forEach { f -> col.addView(boton(Textos.largo(f)) { queAnotamos(f) }) }
        col.addView(botonClaro("Otro día") {
            DatePickerDialog(this, { _, a, m, d ->
                val f = LocalDate.of(a, m + 1, d).toString()
                if (c.dia(f) != null) { aviso = "El ${Textos.bajo(f)} ya está anotado. Tocá «Corregir» en la lista."; deshacer = ""; principal() } else queAnotamos(f)
            }, hoy.year, hoy.monthValue - 1, hoy.dayOfMonth).apply { datePicker.maxDate = Reloj.ms() }.show()
        })
        volver(col)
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
        pedirHora("El ${Textos.bajo(f)}, ¿a qué hora llegaste?", emptyList(), "") { e ->
            if (f == Reloj.hoy() && e > ahora()) throw NoSePuede("Esa hora todavía no pasó.")
            pedirHora("Llegaste a las $e. ¿A qué hora te fuiste?", sugeridas(e, Calculo.minutos(e) + datos.duracionHabitual()), "") { s ->
                listo(c.anotarDia(f, e, s, Reloj.hoy(), ahora(), Reloj.ms()))
            }
        }
    }

    private fun corregir(f: String) {
        val d = c.dia(f) ?: return principal()
        val col = hoja(Textos.largo(f), Textos.detalle(d))
        if (d.tipo == Tipo.TRABAJO) d.tramos.forEachIndexed { i, t ->
            val vez = if (d.tramos.size > 1) (if (i == 0) " de la primera vez" else " de la segunda vez") else ""
            col.addView(boton("Cambiar la llegada$vez: ${t.entra}") {
                pedirHora("El ${Textos.bajo(f)}, ¿a qué hora llegaste?", emptyList(), t.entra) { v -> listo(c.cambiarHora(f, i, false, v, Reloj.hoy(), ahora(), Reloj.ms())) }
            })
            col.addView(boton(if (t.sale != null) "Cambiar la salida$vez: ${t.sale}" else "Anotar la salida") {
                pedirHora("El ${Textos.bajo(f)}, ¿a qué hora te fuiste?", if (t.sale == null) sugeridas(t.entra, Calculo.minutos(t.entra) + datos.duracionHabitual()) else emptyList(), t.sale ?: "") { v ->
                    listo(c.cambiarHora(f, i, true, v, Reloj.hoy(), ahora(), Reloj.ms()))
                }
            })
        }
        col.addView(botonClaro(if (d.tipo == Tipo.TRABAJO) "No trabajé ese día" else "Cambiar lo que pasó") { queAnotamos(f) })
        volver(col)
        col.addView(enlace("Borrar este día", rojo) { hacer { c.borrar(f, Reloj.ms()) } }.apply { layoutParams = ancho(20) })
    }

    private fun ayuda() {
        val col = hoja("Ayuda y ajustes")
        col.addView(texto("Mis datos", 20f, true, arriba = 16))
        col.addView(texto("La app guarda tus días y horas en este teléfono. No usa tu ubicación, tus contactos ni tus fotos. Todavía no le pasa nada a nadie: eso llega cuando se vinculen los dos teléfonos."))
        col.addView(texto("Lo que anotás no se borra: si corregís un día, queda guardado también cómo estaba antes."))
        val nota = texto("", 17f, true)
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
