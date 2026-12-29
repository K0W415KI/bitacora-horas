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
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import bitacora.calculo.Calculo
import bitacora.calculo.Cuaderno
import bitacora.calculo.Dia
import bitacora.calculo.Hecho
import bitacora.calculo.NoSePuede
import bitacora.calculo.Textos
import bitacora.calculo.Tipo
import bitacora.ui.Estilo
import bitacora.ui.Kit
import bitacora.ui.Paleta
import bitacora.ui.PuertaView
import java.time.LocalDate

/**
 * La pantalla de quien trabaja. Una sola cosa grande para tocar, la puerta, y abajo dos accesos.
 * Regla de diseño: ninguna pantalla tiene scroll. Lo que no entra va a una hoja aparte, que
 * ocupa toda la pantalla y siempre tiene «Volver» abajo, al alcance del pulgar. Las preguntas
 * salen de a una, la hora se elige sin teclado y cada paso se puede deshacer.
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
        override fun run() { if (!enHoja && datos.miNombre.isNotEmpty() && Reloj.minutos() != minutoPintado) principal(animar = false); h.postDelayed(this, 15_000) }
    }

    private val k by lazy { Kit(this) }
    /** Cómo quedó dibujada la puerta la última vez, para animar desde ahí. */
    private var puerta = -1f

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

    /** Una hoja con un título, que ocupa toda la pantalla. Siempre se puede volver. */
    private fun hoja(titulo: String, detalle: String = ""): LinearLayout {
        enHoja = true
        val col = k.pantalla()
        col.addView(k.titulo(titulo))
        if (detalle.isNotEmpty()) col.addView(k.texto(detalle, 16f, color = Paleta.suave, arriba = 6))
        return col
    }

    /** Las acciones de una hoja van abajo, al alcance del pulgar. */
    private fun pie(col: LinearLayout, vararg antes: View) {
        col.addView(k.resorte())
        antes.forEach { col.addView(it) }
        if (datos.miNombre.isNotEmpty()) col.addView(k.boton("Volver", Estilo.TONAL) { principal() })
    }

    private fun listo(r: Hecho) { aviso = r.aviso; deshacer = r.deshacer; principal() }

    /** Hace algo en el cuaderno y vuelve a la pantalla principal, con el resultado o con el motivo por el que no se pudo. */
    private fun hacer(f: () -> Hecho) {
        try { listo(f()) } catch (e: NoSePuede) { aviso = e.message ?: ""; deshacer = ""; principal() }
    }

    private fun ahora(): String = Textos.hora(Reloj.minutos())
    private fun fechaLarga(f: String) = "${Textos.largo(f)} de ${Textos.mes(f)}"
    private fun horasDelMes(hoy: String) = Textos.horas(c.delMes(hoy).sumOf { Calculo.horasDia(it, datos.redondeo) })

    /** Dos renglones en un botón: arriba chico, abajo grande. */
    private fun dosRenglones(arriba: String, abajo: String): CharSequence = SpannableString("$arriba\n$abajo").apply {
        setSpan(RelativeSizeSpan(0.8f), 0, arriba.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(StyleSpan(Typeface.BOLD), arriba.length + 1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    // Primer uso

    /** Corta y arriba, para que entre completa por encima del teclado. */
    private fun alta() {
        val primera = datos.miNombre.isEmpty()
        val col = hoja(if (primera) "¿Cómo te llamás?" else "Los nombres")
        fun campo(rotulo: String, valor: String): EditText {
            col.addView(k.texto(rotulo, 15f, 500, Paleta.suave, 12))
            return EditText(this).apply {
                setText(valor); textSize = 20f; typeface = k.letra(500); setTextColor(Paleta.tinta); setSingleLine()
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
                background = GradientDrawable().apply { cornerRadius = k.dpf(14f); setColor(Paleta.panel) }; setPadding(k.dp(14), k.dp(12), k.dp(14), k.dp(12))
                layoutParams = k.ancho(4); col.addView(this)
            }
        }
        val yo = campo("Tu nombre", datos.miNombre)
        val otro = campo("Nombre de quien te paga", datos.suNombre)
        val error = k.texto("", 16f, 500, Paleta.rojo, 6); col.addView(error)
        val seguir = k.boton("Seguir") {
            val a = yo.text.toString().trim().take(24); val b = otro.text.toString().trim().take(24)
            if (a.isEmpty() || b.isEmpty()) error.text = "Completá los dos nombres."
            else { datos.miNombre = a; datos.suNombre = b; if (primera) bienvenida() else principal() }
        }
        if (primera) col.addView(seguir.apply { layoutParams = k.ancho(6) }) else col.addView(k.fila(k.boton("Volver", Estilo.TONAL) { principal() }, seguir, arriba = 6))
    }

    private fun bienvenida() {
        val col = hoja("Listo, ${datos.miNombre}")
        col.addView(k.tarjeta().apply {
            addView(k.texto("Cuando llegues, tocá la puerta. Cuando te vayas, también.", 18f, 500, arriba = 0))
            addView(k.texto("Si te equivocás, todo se puede corregir."))
        })
        col.addView(k.texto("La app guarda tus días y horas en este teléfono. No usa tu ubicación, tus contactos ni tus fotos.", 16f, color = Paleta.suave, arriba = 14))
        col.addView(k.resorte())
        col.addView(k.boton("Empezar") { principal() })
    }

    // Pantalla principal: la puerta, el botón, una franja de estado y dos accesos. Nada más.

    private fun principal(animar: Boolean = true) {
        enHoja = false; minutoPintado = Reloj.minutos()
        val hoy = Reloj.hoy(); val dia = c.dia(hoy); val adentro = c.enCurso(hoy); val hecho = dia != null && !adentro
        val pared = if (adentro) Paleta.profundo else Paleta.salmon; val sobre = if (adentro) Color.WHITE else Paleta.sobreSalmon
        val col = k.pantalla(arriba = pared, abajo = Paleta.blanco, relleno = false, animar = animar).apply { setBackgroundColor(pared) }

        // La pared no tiene relleno a los costados: el piso del dibujo llega de borde a borde.
        val arriba = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, k.dp(14), 0, k.dp(6)) }
        fun conMargen(v: View): View = v.apply { (layoutParams as LinearLayout.LayoutParams).apply { leftMargin = k.dp(20); rightMargin = k.dp(20) } }
        arriba.addView(k.texto(fechaLarga(hoy), 25f, 600, sobre, 0).apply { gravity = Gravity.CENTER })
        val estado = when { adentro -> "Llegaste a las ${dia!!.tramos.last().entra}"; hecho -> "Listo por hoy"; else -> "Son las ${ahora()}" }
        arriba.addView(k.texto(estado, 17f, 400, sobre, 4).apply { gravity = Gravity.CENTER; alpha = 0.9f })
        if (hecho) {
            arriba.addView(k.resorte())
            arriba.addView(conMargen(k.tarjeta(Paleta.blanco, 22, 18).apply {
                addView(k.etiqueta("✓ Hoy", Paleta.verde, Paleta.verdeSuave))
                addView(k.texto(Textos.detalle(dia!!), 23f, 600, arriba = 10))
                Textos.cuenta(dia, datos.redondeo).let { if (it.isNotEmpty()) addView(k.texto(it, 17f, color = Paleta.suave, arriba = 4)) }
            }))
            arriba.addView(k.resorte())
            puerta = 0f
        } else {
            val rotulo = if (adentro) "Me voy" else "Llegué"
            arriba.addView(PuertaView(this).apply {
                apertura = if (puerta < 0f) (if (adentro) 1f else 0f) else puerta
                abrir(adentro, Kit.animaciones); puerta = if (adentro) 1f else 0f
                contentDescription = rotulo; setOnClickListener { k.vibrar(it); tocarPuerta() }
            }, k.elastico())
            arriba.addView(conMargen(k.boton(rotulo) { tocarPuerta() }.apply {
                textSize = 30f; typeface = k.letra(700); minHeight = k.dp(76); minimumHeight = k.dp(76); layoutParams = k.ancho(0)
                setTextColor(if (adentro) Paleta.profundo else Color.WHITE)
                background = k.fondo(if (adentro) Color.WHITE else Paleta.petroleo, 24, onda = if (adentro) 0x33000000 else 0x55FFFFFF)
                setOnClickListener { k.vibrar(it); tocarPuerta() }
            }))
        }
        when {
            adentro -> arriba.addView(k.enlace("Llegué antes", sobre) { llegueAntes(hoy, dia!!) })
            hecho && dia!!.tipo == Tipo.TRABAJO -> arriba.addView(k.enlace("Volví a entrar", sobre) { hacer { c.llegar(hoy, ahora(), Reloj.ms()) } })
            else -> arriba.addView(View(this), LinearLayout.LayoutParams(1, k.dp(12)))
        }
        col.addView(arriba, k.elastico())

        // La base blanca, con las puntas redondeadas sobre la pared.
        val base = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(k.dp(20), k.dp(16), k.dp(20), k.dp(14))
            background = GradientDrawable().apply { setColor(Paleta.blanco); val r = k.dpf(26f); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
        }
        if (aviso.isNotEmpty()) {
            base.addView(k.texto(aviso, 17f, 500, arriba = 0).apply { maxLines = 2 })
            if (deshacer.isNotEmpty() && c.sePuedeDeshacer) base.addView(k.enlace(deshacer) { hacer { c.deshacer(Reloj.ms()) } }.apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL; setPadding(0, 0, k.dp(8), 0)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            })
        } else base.addView(k.texto(if (c.libro.asientos.isEmpty()) "Tocá la puerta cuando llegues." else "Guardado en tu teléfono.", 16f, color = Paleta.suave, arriba = 0))

        // El amarillo aparece solo cuando falta algo, y ocupa un renglón.
        c.abiertos(hoy).firstOrNull()?.let { d ->
            base.addView(k.tarjeta(Paleta.amarillo, 16, 8).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(k.texto("Falta la salida del ${Textos.bajo(d.fecha)}", 16f, 600, Paleta.sobreAmarillo, 0).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
                addView(k.boton("Contestar", Estilo.SOBRE_AMARILLO) { preguntar() }.apply {
                    minHeight = k.dp(48); minimumHeight = k.dp(48); setPadding(k.dp(16), 0, k.dp(16), 0)
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = k.dp(8) }
                })
            })
        }
        base.addView(k.fila(
            k.boton(dosRenglones("Mi ${Textos.mes(hoy)}", horasDelMes(hoy)), Estilo.TONAL) { miMes(hoy) }.apply { layoutParams = k.parte(peso = 1.7f); contentDescription = "Mi ${Textos.mes(hoy)}: ${horasDelMes(hoy)}" },
            k.boton("Ayuda", Estilo.TONAL) { ayuda() }, arriba = 12))
        col.addView(base)
    }

    /** Las preguntas salen de a una. */
    private fun preguntar() {
        val l = c.abiertos(Reloj.hoy()); val d = l.firstOrNull() ?: return principal()
        val e = d.tramos.last().entra
        val col = hoja("El ${Textos.bajo(d.fecha)} llegaste a las $e. ¿A qué hora te fuiste?", when (l.size) { 1 -> ""; 2 -> "Después queda 1 más."; else -> "Después quedan ${l.size - 1} más." })
        col.addView(k.fila(*sugeridas(e).map { t -> k.boton(t) { hacer { c.cambiarHora(d.fecha, d.tramos.lastIndex, true, t, Reloj.hoy(), ahora(), Reloj.ms()) } }.apply { textSize = 19f } }.toTypedArray(), arriba = 18))
        col.addView(k.boton("Otra hora", Estilo.TONAL) { pedirSalida(d) })
        pie(col, k.boton("No me acuerdo", Estilo.TONAL) { hacer { c.noRecuerdo(d.fecha, Reloj.ms()) } })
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
            col.addView(k.boton("Recién ahora") { hacer { c.salir(hoy, ahora(), Reloj.ms()) } }.apply { layoutParams = k.ancho(18) })
            col.addView(k.boton("Me fui antes", Estilo.TONAL) { pedirSalida(dia) })
            pie(col)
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
        val hora = k.texto(valor, 54f, 700, arriba = 0).apply { gravity = Gravity.CENTER; setSingleLine(); contentDescription = "Hora elegida: $valor" }
        val error = k.texto("", 16f, 500, Paleta.rojo, 10)
        fun poner(m: Int) { minutos = m.coerceIn(0, 1435); hora.text = Textos.hora(minutos); hora.contentDescription = "Hora elegida: ${hora.text}"; error.text = "" }
        fun paso(s: String, cuanto: Int) = k.boton(s, Estilo.TONAL) { poner(minutos + cuanto) }.apply { background = k.fondo(Paleta.blanco, 14); setPadding(0, 0, 0, 0) }
        if (sugeridas.isNotEmpty()) col.addView(k.fila(*sugeridas.map { s -> k.boton(s, Estilo.TONAL) { poner(Calculo.minutos(s)) } }.toTypedArray(), arriba = 16))
        col.addView(k.tarjeta(Paleta.panel, 22, 12).apply {
            layoutParams = k.ancho(14)
            addView(hora)
            addView(k.fila(paso("− 1 h", -60), paso("− 5 min", -5), paso("+ 5 min", 5), paso("+ 1 h", 60), arriba = 10).apply { (0 until childCount).forEach { i -> if (i > 0) (getChildAt(i).layoutParams as LinearLayout.LayoutParams).leftMargin = k.dp(6) } })
        })
        col.addView(error)
        pie(col, k.boton("Guardar") { try { guardar(Textos.hora(minutos)) } catch (e: NoSePuede) { error.text = e.message } })
    }

    /** A qué hora suele llegar, según lo anotado. Sirve de punto de partida al anotar un día olvidado. */
    private fun llegadaHabitual(): String =
        c.libro.dias().filter { it.tipo == Tipo.TRABAJO }.map { it.tramos.first().entra }.sorted().let { if (it.isEmpty()) "08:00" else it[it.size / 2] }

    /** El mes, de a una semana por pantalla. Tocar un día lo abre para corregirlo. */
    private fun miMes(enSemana: String) {
        val hoy = Reloj.hoy(); val f = LocalDate.parse(enSemana)
        val lunes = f.minusDays((f.dayOfWeek.value - 1).toLong()); val domingo = lunes.plusDays(6)
        enHoja = true
        val col = k.pantalla()
        col.addView(LinearLayout(this).apply {
            gravity = Gravity.BOTTOM
            addView(k.titulo("Mi ${Textos.mes(hoy)}").apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
            addView(k.texto(horasDelMes(hoy), 24f, 700, Paleta.petroleo, 0).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT) })
        })
        // La semana y sus flechas van en un solo renglón, arriba de los días.
        fun flecha(s: String, que: String, a: LocalDate) = k.boton(s, Estilo.TONAL) { miMes(a.toString()) }.apply {
            contentDescription = que; textSize = 20f; minHeight = k.dp(48); minimumHeight = k.dp(48)
            layoutParams = LinearLayout.LayoutParams(k.dp(56), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val antes = flecha("←", "Semana anterior", lunes.minusDays(7)); val despues = flecha("→", "Semana siguiente", lunes.plusDays(7))
        if (lunes.minusDays(1).toString() < (c.libro.dias().firstOrNull()?.fecha ?: hoy)) antes.visibility = View.INVISIBLE
        if (domingo.toString() >= hoy) despues.visibility = View.INVISIBLE
        col.addView(LinearLayout(this).apply {
            layoutParams = k.ancho(10); gravity = Gravity.CENTER_VERTICAL
            addView(antes)
            addView(k.texto("Semana del ${lunes.dayOfMonth} al ${domingo.dayOfMonth}", 16f, 500, arriba = 0).apply { gravity = Gravity.CENTER; setSingleLine(); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
            addView(despues)
        })
        val dias = c.libro.dias().filter { it.fecha >= lunes.toString() && it.fecha <= domingo.toString() }
        // Con pocos días se explica que se tocan; con la semana llena el renglón no entra y sobra.
        if (dias.size <= 4) col.addView(k.texto(if (dias.isEmpty()) "Esta semana no hay nada anotado." else "Tocá un día para corregirlo.", 15f, color = Paleta.suave, arriba = 8))
        for (d in dias) {
            val cuenta = Textos.cuenta(d, datos.redondeo).removePrefix("cuenta como ")
            col.addView(k.renglon(k.texto(Textos.largo(d.fecha), 16f, 600, arriba = 0).apply { setSingleLine(); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT) },
                Textos.detalle(d), cuenta) { corregir(d.fecha) }.apply { contentDescription = "${Textos.largo(d.fecha)}: ${Textos.detalle(d)}. $cuenta. Tocá para corregir" })
        }
        col.addView(k.resorte())
        col.addView(k.fila(k.boton("Volver", Estilo.TONAL) { principal() }, k.boton("Me olvidé de un día", Estilo.TONAL) { meOlvide() }.apply { layoutParams = k.parte(peso = 1.6f) }))
    }

    private fun meOlvide() {
        val hoy = LocalDate.parse(Reloj.hoy())
        val col = hoja("¿Qué día fue?")
        val otro = k.boton("Otro día", Estilo.TONAL) {
            DatePickerDialog(this, { _, a, m, d ->
                val f = LocalDate.of(a, m + 1, d).toString()
                if (c.dia(f) != null) { aviso = "El ${Textos.bajo(f)} ya está anotado. Se corrige desde «Mi ${Textos.mes(f)}»."; deshacer = ""; principal() } else queAnotamos(f)
            }, hoy.year, hoy.monthValue - 1, hoy.dayOfMonth).apply { datePicker.maxDate = Reloj.ms() }.show()
        }
        // Los últimos siete días sin anotar, de a dos por renglón.
        val libres: List<View> = (1..7).map { hoy.minusDays(it.toLong()).toString() }.filter { c.dia(it) == null }.map { f -> k.boton(Textos.largo(f)) { queAnotamos(f) } }
        (libres + otro).chunked(2).forEachIndexed { i, par -> col.addView(k.fila(*par.toTypedArray(), arriba = if (i == 0) 18 else 10)) }
        pie(col)
    }

    private fun queAnotamos(f: String) {
        val col = hoja("${Textos.largo(f)}: ¿qué anotamos?")
        col.addView(k.boton("Trabajé") { anotarTrabajo(f) }.apply { layoutParams = k.ancho(18) })
        val horas = Math.round(datos.duracionHabitual() / 30.0) / 2.0
        for (t in listOf(Tipo.ENFERMA, Tipo.VACACIONES, Tipo.FERIADO, Tipo.NOVINO))
            col.addView(k.boton(Textos.quePaso(t), Estilo.TONAL) { hacer { c.marcar(f, t, horas, Reloj.hoy(), Reloj.ms()) } })
        pie(col)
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
            col.addView(k.fila(
                k.boton(dosRenglones("Llegada", t.entra)) {
                    pedirHora("El ${Textos.bajo(f)}, ¿a qué hora llegaste?", emptyList(), t.entra) { v -> listo(c.cambiarHora(f, i, false, v, Reloj.hoy(), ahora(), Reloj.ms())) }
                },
                k.boton(t.sale?.let { dosRenglones("Salida", it) } ?: "Anotar la salida") {
                    val s = sugeridas(t.entra)
                    pedirHora("El ${Textos.bajo(f)}, ¿a qué hora te fuiste?", if (t.sale == null) s else emptyList(), t.sale ?: s[s.size / 2]) { v ->
                        listo(c.cambiarHora(f, i, true, v, Reloj.hoy(), ahora(), Reloj.ms()))
                    }
                }, arriba = if (i == 0) 18 else 10))
        }
        col.addView(k.boton(if (d.tipo == Tipo.TRABAJO) "No trabajé ese día" else "Cambiar lo que pasó", Estilo.TONAL) { queAnotamos(f) })
        col.addView(k.resorte())
        col.addView(k.fila(k.boton("Volver", Estilo.TONAL) { principal() }, k.boton("Borrar este día", Estilo.PELIGRO) { hacer { c.borrar(f, Reloj.ms()) } }))
    }

    private fun ayuda() {
        val col = hoja("Ayuda")
        col.addView(k.tarjeta().apply {
            layoutParams = k.ancho(16)
            addView(k.texto("Tus datos quedan en este teléfono", 17f, 600, arriba = 0))
            addView(k.texto("La app no usa tu ubicación, tus contactos ni tus fotos. Todavía no le pasa nada a nadie: cuando los dos teléfonos estén vinculados, a ${datos.suNombre} le va a llegar solo.", 16f, color = Paleta.suave, arriba = 6))
        })
        col.addView(k.texto("Lo que anotás no se borra: si corregís un día, queda guardado también cómo estaba antes.", 16f, color = Paleta.suave, arriba = 12))
        val nota = k.texto("", 16f, 500, Paleta.verde, 8)
        col.addView(nota)
        pie(col, k.boton("Copiar mis horas", Estilo.TONAL) {
            val hoy = Reloj.hoy(); val dias = c.delMes(hoy)
            val t = "${Textos.mes(hoy).replaceFirstChar { it.uppercase() }} ${hoy.take(4)}\n" +
                dias.joinToString("\n") { d -> "${Textos.largo(d.fecha)}: ${Textos.detalle(d)}" + Textos.cuenta(d, datos.redondeo).let { if (it.isEmpty()) "" else ". $it" } } +
                "\nTotal: ${Textos.horas(dias.sumOf { Calculo.horasDia(it, datos.redondeo) })}"
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Mis horas", t))
            nota.text = "Copiado. Lo podés pegar donde quieras."
        }, k.boton("Cambiar los nombres", Estilo.TONAL) { alta() })
    }
}
