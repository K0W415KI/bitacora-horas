package bitacora.app

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color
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
 * Las pantallas de quien trabaja. Una sola cosa grande para tocar: la puerta.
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

    /** El amarillo aparece solo cuando falta algo, de a uno por vez, y queda justo arriba de la barra. */
    fun amarillo(l: List<Falta>): View? = l.firstOrNull()?.let { f ->
        k.tarjeta(Paleta.amarillo, 16, 8).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; layoutParams = k.ancho(16); setPadding(k.dp(16), k.dp(8), k.dp(8), k.dp(8))
            addView(k.texto(f.texto, 16f, 600, Paleta.sobreAmarillo, 0).apply { maxLines = 2; layoutParams = k.parte() })
            addView(k.boton(f.boton, Estilo.SOBRE_AMARILLO) { f.ver() }.apply {
                minHeight = k.dp(48); minimumHeight = k.dp(48); setPadding(k.dp(16), 0, k.dp(16), 0)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = k.dp(12) }
            })
        }
    }

    /** Entró anoche y puede seguir adentro. Si pasó mucho más que una jornada, lo probable es que se haya olvidado: ahí se pregunta. */
    private fun deNoche(): Dia? = c.deAnoche(Reloj.hoy(), hora())?.takeIf { !v.demasiado(it.tramos.last().entra) }

    /** Hoy: la puerta en el centro y un solo botón grande. Abajo, cómo va el mes y lo que falte. */
    fun principal(animar: Boolean = true) {
        val hoy = Reloj.hoy(); val dia = c.dia(hoy); val noche = deNoche(); val adentro = c.enCurso(hoy) || noche != null; val hecho = dia != null && !adentro && !c.soloDeMadrugada(hoy, hora()); val n = v.nodo; val enCentro = a.inicio.calendario
        val pared = if (adentro) Paleta.profundo else Paleta.salmon; val sobre = if (adentro) Color.WHITE else Paleta.sobreSalmon
        val col = k.pantalla(arriba = pared, abajo = Paleta.fondo, relleno = false, animar = animar, barra = a.barra(Lugar.HOY)).apply { setBackgroundColor(pared); setPadding(0, k.dp(16), 0, k.dp(16)) }
        // La pared no tiene relleno a los costados: el piso del dibujo llega de borde a borde.
        fun poner(x: View) = col.addView(x.apply { (layoutParams as LinearLayout.LayoutParams).apply { leftMargin = k.dp(20); rightMargin = k.dp(20) } })

        val feriado = v.casa?.feriados?.get(hoy)
        poner(a.encabezado(Textos.largo(hoy), v.titulo, sobre))
        when { noche != null -> "Llegaste ayer a las ${noche.tramos.last().entra}"; adentro -> "Llegaste a las ${dia!!.tramos.last().entra}"; feriado != null && !feriado.puente -> "Hoy es feriado: ${feriado.nombre}"; else -> "" }.let { if (it.isNotEmpty()) poner(k.texto(it, 17f, 500, sobre)) }

        val rotulo = if (adentro) "Me voy" else "Llegué"
        if (enCentro) { poner(a.inicio.mes(hoy.take(7), faltan(hoy.take(7))) { miMes(hoy.take(7)) }); col.addView(k.resorte()) }
        else col.addView(PuertaView(a).apply {
            apertura = if (puerta < 0f) (if (adentro) 1f else 0f) else puerta; abrir(adentro, Kit.animaciones); puerta = if (adentro) 1f else 0f
            if (!hecho) { contentDescription = rotulo; setOnClickListener { k.vibrar(it); tocarPuerta() } }
        }, k.elastico(16))
        if (hecho) {
            poner(k.texto("Listo por hoy", 17f, 500, sobre, 16))
            poner(k.texto(Textos.detalle(dia!!).let { if (dia.tramos.size == 2 && !enCentro) it.replace(" y ", "\n") else it }, if (enCentro) 20f else 28f, 700, sobre, 4).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
            Textos.cuenta(dia, redondeo(hoy)).let { if (it.isNotEmpty()) poner(k.texto(it, 17f, 500, sobre, 4)) }
        } else poner(k.boton(rotulo) { tocarPuerta() }.apply {
            textSize = 28f; typeface = k.letra(700); val alto = k.dp(if (enCentro) 64 else 72); minHeight = alto; minimumHeight = alto; layoutParams = k.ancho(16)
            setTextColor(if (adentro) Paleta.profundo else Paleta.sobrePrimario); background = k.fondo(if (adentro) Color.WHITE else Paleta.petroleo, 24, onda = if (adentro || Paleta.oscuro) 0x33000000 else 0x55FFFFFF)
            setOnClickListener { k.vibrar(it); tocarPuerta() }
        })

        // Lo secundario, en un renglón: corregir lo que se acaba de marcar o deshacerlo.
        val otras = listOfNotNull(
            when { noche != null -> null; adentro -> k.enlace("Llegué antes", sobre) { llegueAntes(hoy, dia!!) }; hecho && dia!!.tipo == Tipo.TRABAJO -> k.enlace("Volví a entrar", sobre) { entrar() }; hecho -> k.enlace("Al final trabajo", sobre) { entrar() }; else -> null },
            if (a.aviso.isNotEmpty() && a.deshacer.isNotEmpty() && c.sePuedeDeshacer) k.enlace(a.deshacer, sobre) { a.hacer { synchronized(n) { c.deshacer(Reloj.ms()) } } } else null)
        if (otras.isNotEmpty()) poner(k.fila(*otras.onEach { it.textSize = 16f; it.setPadding(0, 0, 0, 0) }.toTypedArray<View>(), arriba = 8))
        fun nota(s: String) = k.texto(s, if (a.aviso.isNotEmpty()) 17f else 15f, 500, sobre, 12).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; if (a.aviso.isEmpty()) tag = Kit.OPCIONAL }
        if (a.aviso.isNotEmpty()) poner(nota(a.aviso))
        val va = resumenDelMes(hoy.take(7)); poner(k.dato(Textos.mes(hoy).replaceFirstChar { it.uppercase() } + if (va.length > 16) "" else ", hasta hoy", va, true, sobre).apply { layoutParams = k.ancho(16) })
        a.inicio.datos(hoy.take(7), sobre).forEach { poner(it) }
        when {
            a.aviso.isNotEmpty() -> {}
            !n.vinculado -> poner(k.enlace("Vincular con el teléfono de ${v.otro}", sobre) { a.pasos.abrir() }.apply { maxLines = 1; tag = Kit.OPCIONAL })
            n.libro.asientos.isEmpty() -> poner(nota("Tocá la puerta cuando llegues."))
            !n.pendiente -> poner(nota("${v.otro} ya tiene todo lo que anotaste."))
            !n.usaBuzon -> poner(nota("Guardado en tu teléfono. A ${v.otro} le llega cuando estén cerca."))
            else -> poner(nota("Guardado en tu teléfono. A ${v.otro} le llega solo apenas los dos teléfonos se conecten."))
        }
        amarillo(faltas(hoy))?.let { poner(it) }
    }

    private fun faltas(hoy: String): List<Falta> = buildList {
        val casa = v.casa; val valor = v.p.getString("valorNuevo", "") ?: ""
        if (valor.isNotEmpty() && casa?.veMonto == true) add(Falta("Cambió el valor de tu hora", "Ver") {
            val col = a.hoja("Cambió el valor de tu hora", valor); a.pie(col, k.boton("Entendido") { v.p.edit().remove("valorNuevo").apply(); a.inicio() }, volver = false)
        })
        c.abiertos(hoy).filter { it.fecha != deNoche()?.fecha }.let { l -> l.firstOrNull()?.let { d -> add(Falta("Falta la salida del ${dicho(d.fecha)}") { preguntarSalida(l) }) } }
        casa?.let { k0 -> bitacora.calculo.Cuentas(k0, v.nodo.libro).sinContestar(v.nodo.estado.respuestas).firstOrNull()?.let { f -> add(Falta("${v.otro} pregunta por el ${dicho(f)}") { responder(f) }) } }
        if (casa != null && c.dia(hoy) == null && deNoche() == null && (casa.habituales.isEmpty() || java.time.LocalDate.parse(hoy).dayOfWeek.value in casa.habituales) && Calculo.esFeriado(v.cuentas!!.ajustes(hoy.take(7)), hoy)) add(Falta("Hoy es feriado. ¿Trabajás?") {
            val col = a.hoja("Hoy es feriado. ¿Trabajás?", casa.feriados[hoy]!!.nombre)
            col.addView(k.boton("Sí, trabajo") { entrar() }.apply { layoutParams = k.ancho(24) })
            col.addView(k.boton("No, es feriado", Estilo.TONAL) { marcar(hoy, Tipo.FERIADO) }); a.pie(col)
        })
        v.cuentas?.let { q -> (q.vacios(bitacora.calculo.Cuentas.anterior(hoy.take(7)), hoy) + q.vacios(hoy.take(7), hoy)).firstOrNull()?.let { f -> val feriado = Calculo.esFeriado(q.ajustes(f.take(7)), f); add(Falta(if (feriado) "El ${dicho(f)} fue feriado. ¿Trabajaste?" else "El ${dicho(f)} no anotaste nada") {
            val col = a.hoja(if (feriado) "El ${dicho(f)} fue feriado. ¿Trabajaste?" else "El ${dicho(f)} no anotaste nada. ¿Trabajaste?"); col.addView(k.boton("Sí, anotarlo") { anotarTrabajo(f) }.apply { layoutParams = k.ancho(24) })
            col.addView(k.boton(if (feriado) "No, fue feriado" else "No trabajé", Estilo.TONAL) { marcar(f, if (feriado) Tipo.FERIADO else Tipo.NOVINO) }); col.addView(k.boton("Otra cosa", Estilo.TONAL) { queAnotamos(f) { a.inicio() } }); a.pie(col)
        }) } }
        if (v.nodo.vinculado && (!Permisos.bluetooth(a) || Permisos.faltaFondo(a))) add(Falta("Falta un permiso para que los datos pasen solos", "Dar") { a.darPermisos { a.inicio() } })
        a.faltaEnOtra()?.let { add(it) }
        a.faltaVersion()?.let { add(it) }
        if (v.nodo.vinculado) a.faltanAvisos()?.let { add(it) }
    }

    private fun preguntarSalida(l: List<Dia>) {
        val d = l.first(); val e = d.tramos.last().entra
        val col = a.hoja("El ${dicho(d.fecha)} llegaste a las $e. ¿A qué hora te fuiste?", when (l.size) { 1 -> ""; 2 -> "Después queda 1 más."; else -> "Después quedan ${l.size - 1} más." })
        // Trabajó de noche y ya es otro día: la salida es de hoy.
        if (c.deAnoche(Reloj.hoy(), hora())?.fecha == d.fecha) {
            fun irse(h: String) = synchronized(v.nodo) { c.salirDeAnoche(Reloj.hoy(), h, hora(), Reloj.ms()) }
            col.addView(k.boton("Recién ahora, ${hora()}") { a.hacer { irse(hora()) } }.apply { layoutParams = k.ancho(24) })
            col.addView(k.boton("Hoy, a otra hora", Estilo.TONAL) { pedirHora("Hoy, ¿a qué hora te fuiste?", emptyList(), hora()) { h -> a.listo(irse(h)) } })
            col.addView(k.boton("Ayer, antes de medianoche", Estilo.TONAL) { pedirSalida(d) })
            a.pie(col, k.boton("No me acuerdo", Estilo.TONAL) { a.hacer { synchronized(v.nodo) { c.noRecuerdo(d.fecha, Reloj.ms()) } } }); return
        }
        col.addView(k.fila(*sugeridas(d.fecha, e).map { t -> k.boton(t) { a.hacer { cambiar(d.fecha, d.tramos.lastIndex, true, t) } }.apply { textSize = 19f } }.toTypedArray(), arriba = 24))
        col.addView(k.boton("Otra hora", Estilo.TONAL) { pedirSalida(d) })
        a.pie(col, k.boton("No me acuerdo", Estilo.TONAL) { a.hacer { synchronized(v.nodo) { c.noRecuerdo(d.fecha, Reloj.ms()) } } })
    }

    private fun responder(f: String) {
        val d = c.dia(f); val col = a.hoja("${v.otro} pregunta: ¿el ${dicho(f)} está bien?", d?.let { Textos.detalle(it) } ?: "No está anotado")
        col.addView(k.boton("Sí, está bien") { v.nodo.responder(f); Sincro.cambio(a, v); a.listo("Respondido.") }.apply { layoutParams = k.ancho(24) })
        col.addView(k.boton("Corregir", Estilo.TONAL) { if (d != null) corregir(f) { a.inicio() } else queAnotamos(f) { a.inicio() } }); a.pie(col)
    }

    /** Tres horas cercanas a la salida habitual, siempre posteriores a la llegada. */
    private fun sugeridas(fecha: String, entra: String): List<String> {
        val e = Calculo.minutos(entra); val base = e + v.duracionHabitual(fecha)
        return listOf(-30, 0, 30).map { Textos.hora(minOf(1439, maxOf(e + 30, base + it))) }.distinct()
            .let { l -> if (fecha == Reloj.hoy()) l.filter { it <= hora() }.ifEmpty { listOf(hora()) } else l } // la que todavía no pasó no sirve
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
            }, k.boton("Me fui antes de ahí", Estilo.TONAL) { Datos.elegir(a, otra); pedirSalida(otra.cuaderno.dia(Reloj.hoy())!!, { Datos.elegir(a, aca); a.inicio() }) { Datos.elegir(a, aca); entrar() } })
            return
        }
        a.hacer { synchronized(v.nodo) { c.llegar(Reloj.hoy(), hora(), Reloj.ms()) } }
    }

    private fun tocarPuerta() {
        val hoy = Reloj.hoy(); if (deNoche() != null) { a.hacer { synchronized(v.nodo) { c.salirDeAnoche(hoy, hora(), hora(), Reloj.ms()) } }; return }; if (!c.enCurso(hoy)) { entrar(); return }
        val dia = c.dia(hoy)!!; val entra = dia.tramos.last().entra
        if (v.demasiado(entra)) {
            // Pasó mucho más que una jornada: puede que se haya olvidado de marcar la salida.
            val col = a.hoja("Son las ${hora()}. ¿A qué hora te fuiste?", "Llegaste a las $entra.")
            col.addView(k.boton("Recién ahora") { a.hacer { salir() } }.apply { layoutParams = k.ancho(24) }); col.addView(k.boton("Me fui antes", Estilo.TONAL) { pedirSalida(dia) }); a.pie(col)
        } else a.hacer { salir() }
    }
    private fun salir() = synchronized(v.nodo) { c.salir(Reloj.hoy(), hora(), Reloj.ms()) }

    private fun llegueAntes(hoy: String, dia: Dia) { val i = dia.tramos.lastIndex; pedirHora("¿A qué hora llegaste?", emptyList(), dia.tramos[i].entra) { h -> a.listo(cambiar(hoy, i, false, h)) } }
    private fun pedirSalida(d: Dia, volver: () -> Unit = { a.inicio() }, luego: (() -> Unit)? = null) {
        val i = d.tramos.lastIndex; val s = sugeridas(d.fecha, d.tramos[i].entra)
        pedirHora(if (d.fecha == Reloj.hoy()) "¿A qué hora te fuiste?" else "El ${dicho(d.fecha)}, ¿a qué hora te fuiste?", s, s[s.size / 2], volver) { h -> val r = cambiar(d.fecha, i, true, h); if (luego != null) { Jornada.actualizar(a, v); luego() } else a.listo(r) }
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
            layoutParams = k.ancho(24); addView(hora)
            addView(k.fila(paso("− 1 h", -60), paso("− 5 min", -5), paso("+ 5 min", 5), paso("+ 1 h", 60), arriba = 12).apply { (1 until childCount).forEach { i -> (getChildAt(i).layoutParams as LinearLayout.LayoutParams).leftMargin = k.dp(8) } })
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
    fun calendario(titulo: String, valor: String, mes: String, falta: Set<String>, yo: Boolean, ir: (String) -> Unit, detalle: (Dia) -> String, acciones: List<View> = emptyList(), tocar: (String) -> Unit) {
        val hoy = Reloj.hoy(); val todos = v.nodo.libro.dias(); val dias = todos.filter { it.fecha.startsWith(mes) }.associateBy { it.fecha }; val modo = v.redondeo(mes)
        a.dejar(); a.atras = { a.inicio() }; a.mesDeVuelta = mes; val aviso = if (a.avisarEnMes) a.aviso else ""; a.avisarEnMes = false; val col = k.pantalla(barra = a.barra(Lugar.MES))
        col.addView(LinearLayout(a).apply {
            gravity = Gravity.CENTER_VERTICAL
            // Se puede ir al mes pasado aunque no haya nada: quien recién empieza quizá quiera anotarlo.
            val primero = minOf(todos.firstOrNull()?.fecha?.take(7) ?: "9999", Cuentas.anterior(hoy.take(7)))
            addView(a.flecha(R.drawable.ic_izquierda, "Mes anterior", mes > primero) { ir(Cuentas.anterior(mes)) }); addView(k.titulo(titulo).apply { gravity = Gravity.CENTER; layoutParams = k.parte(8).apply { rightMargin = k.dp(8) }; setSingleLine() }); addView(a.flecha(R.drawable.ic_derecha, "Mes siguiente", mes < hoy.take(7)) { ir(Cuentas.siguiente(mes)) })
        })
        col.addView(k.texto(valor, 18f, 700, Paleta.petroleo).apply { setSingleLine(); gravity = Gravity.CENTER })

        fun celda(x: View) = x.apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { val m = k.dp(2); setMargins(m, m, m, m) } }
        col.addView(LinearLayout(a).apply { layoutParams = k.ancho(16); "LMMJVSD".forEach { d -> addView(celda(k.texto(d.toString(), 14f, 600, Paleta.suave, 0).apply { gravity = Gravity.CENTER; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })) } })
        val uno = LocalDate.parse("$mes-01"); val huecos = uno.dayOfWeek.value - 1
        val semanas = (huecos + uno.lengthOfMonth() + 6) / 7; val dibujo = k.grupo(semanas * 76, 0); col.addView(dibujo)
        for (s in 0 until semanas) dibujo.addView(LinearLayout(a).apply {
            layoutParams = k.elastico(); minimumHeight = k.dp(48); tag = Kit.RENGLON // si hay lugar, los días crecen
            for (i in 0..6) { val n = s * 7 + i - huecos; addView(celda(if (n !in 0 until uno.lengthOfMonth()) View(a) else dia(uno.plusDays(n.toLong()).toString(), hoy, dias, falta, modo, detalle, tocar))) }
        })
        val leyenda = if (yo) listOf("Trabajé", "No trabajé", "Falta algo") else listOf("Trabajó", "No trabajó", "Falta algo")
        col.addView(LinearLayout(a).apply {
            layoutParams = k.ancho(12); gravity = Gravity.CENTER
            listOf(Paleta.petroleo, Paleta.tonal, Paleta.amarillo).zip(leyenda).forEachIndexed { i, (c, t) ->
                addView(View(a).apply { background = k.fondo(c, 4) }, LinearLayout.LayoutParams(k.dp(12), k.dp(12)).apply { leftMargin = k.dp(if (i == 0) 0 else 16); rightMargin = k.dp(8) })
                addView(k.texto(t, 14f, color = Paleta.suave, arriba = 0).apply { setSingleLine(); setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, minOf(textSize, k.dpf(16f))); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT) })
            }
        })
        if (aviso.isNotEmpty()) {
            col.addView(k.texto(aviso, 16f, 600, Paleta.petroleo, 8).apply { gravity = Gravity.CENTER; maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
        } else col.addView(k.texto(if (yo) "Tocá un día para anotarlo o corregirlo." else "Tocá un día para ver el detalle.", 15f, color = Paleta.suave, arriba = 8).apply { gravity = Gravity.CENTER; tag = Kit.OPCIONAL })
        val trabajados = dias.values.count { it.tipo == Tipo.TRABAJO }; val faltan = (falta.filter { it.startsWith(mes) } + dias.values.filter { !Calculo.completo(it) && it.fecha < hoy }.map { it.fecha }).toSet().size
        col.addView(k.dato("Días trabajados", "$trabajados").apply { layoutParams = k.ancho(16); tag = Kit.OPCIONAL })
        col.addView(k.dato(if (yo) "Días por completar" else "Días para revisar", if (faltan == 0) "ninguno" else "$faltan").apply { tag = Kit.OPCIONAL })
        val abajo = if (yo && aviso.isNotEmpty() && a.deshacer.isNotEmpty() && c.sePuedeDeshacer) listOf(k.opcion(a.deshacer, "") { a.hacer { synchronized(v.nodo) { c.deshacer(Reloj.ms()) } } }) + acciones else acciones
        if (abajo.isNotEmpty()) col.addView(k.fila(*abajo.toTypedArray(), arriba = 16))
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
    fun miMes(mes: String) {
        calendario("Mi ${nombre(mes)}", resumenDelMes(mes), mes, faltan(mes), true, ::miMes, { Textos.detalle(it) }, listOf(k.opcion("Mes a mes", "") { a.historia.lista { miMes(mes) } })) { f -> if (c.dia(f) == null) queAnotamos(f) { miMes(mes) } else corregir(f) }
    }
    private fun nombre(m: String) = Textos.mes("$m-01") + if (m.take(4) != Reloj.hoy().take(4)) " ${m.take(4)}" else ""

    private fun queAnotamos(f: String, volver: () -> Unit) {
        val col = a.hoja("${dicho(f, true)}: ¿qué anotamos?", volver = volver); col.addView(k.boton("Trabajé") { anotarTrabajo(f) { queAnotamos(f, volver) } }.apply { layoutParams = k.ancho(24) })
        for (t in listOf(Tipo.ENFERMA, Tipo.VACACIONES, Tipo.FERIADO, Tipo.NOVINO)) if (t != Tipo.FERIADO || v.casa == null || Calculo.esFeriado(v.cuentas!!.ajustes(f.take(7)), f)) col.addView(k.boton(Textos.quePaso(t), Estilo.TONAL) { marcar(f, t) })
        a.pie(col)
    }

    private fun anotarTrabajo(f: String, volver: () -> Unit = { a.inicio() }) {
        pedirHora("El ${dicho(f)}, ¿a qué hora llegaste?", emptyList(), llegadaHabitual(), volver) { e ->
            if (f == Reloj.hoy() && e > hora()) throw NoSePuede("Esa hora todavía no pasó.")
            val s = sugeridas(f, e); pedirHora("Llegaste a las $e. ¿A qué hora te fuiste?", s, s[s.size / 2], { anotarTrabajo(f, volver) }) { h -> a.listo(synchronized(v.nodo) { c.anotarDia(f, e, h, Reloj.hoy(), hora(), Reloj.ms()) }) }
        }
    }

    /** Un renglón por entrada del día, con su llegada y su salida. Si hay muchas van de a cuatro, empezando por las últimas. */
    private fun corregir(f: String, hasta: Int = Int.MAX_VALUE, volver: () -> Unit = { miMes(f.take(7)) }) {
        val d = c.dia(f) ?: return volver(); val aca = { corregir(f, hasta, volver) }; val fin = minOf(hasta, d.tramos.size); val desde = maxOf(0, fin - 4); val muchas = d.tipo == Tipo.TRABAJO && d.tramos.size > 4
        val col = a.hoja(dicho(f, true), (if (muchas) "Entradas ${desde + 1} a $fin, de ${d.tramos.size}" else Textos.detalle(d)) + if (d.noRecuerda) ". Queda para hablarlo con ${v.otro}." else "", volver)
        if (d.tipo == Tipo.TRABAJO) d.tramos.withIndex().toList().subList(desde, fin).forEach { (i, t) ->
            col.addView(k.fila(
                k.boton(k.dosRenglones("Llegada", t.entra)) { pedirHora("El ${dicho(f)}, ¿a qué hora llegaste?", emptyList(), t.entra, aca) { h -> a.listo(cambiar(f, i, false, h)) } },
                k.boton(t.sale?.let { k.dosRenglones("Salida", it) } ?: "Anotar la salida") {
                    val s = sugeridas(f, t.entra); pedirHora("El ${dicho(f)}, ¿a qué hora te fuiste?", if (t.sale == null) s else emptyList(), t.sale ?: s[s.size / 2], aca) { h -> a.listo(cambiar(f, i, true, h)) }
                }, arriba = if (i == desde) 18 else 10))
        }
        if (muchas) col.addView(k.boton(if (desde > 0) "Ver las anteriores" else "Ver las últimas", Estilo.TONAL) { corregir(f, if (desde > 0) desde else Int.MAX_VALUE, volver) })
        col.addView(k.boton(if (d.tipo == Tipo.TRABAJO) "No trabajé ese día" else "Cambiar lo que pasó", Estilo.TONAL) { queAnotamos(f, aca) })
        col.addView(k.fila(k.boton("Volver", Estilo.TONAL) { volver() }, k.boton("Borrar este día", Estilo.PELIGRO) { a.hacer { synchronized(v.nodo) { c.borrar(f, Reloj.ms()) } } }, arriba = 24))
    }

    // Ajustes

    fun ajustes() {
        val col = a.hojaDe(Lugar.AJUSTES); val n = v.nodo; val recordar = Datos.marca(a, "recordar")
        a.repartir(col, listOfNotNull(
            if (v.casa != null && veMonto) k.ajuste("Cómo se calcula mi pago", "") { calculo() } else null,
            k.ajuste("Mis casas", Datos.de(a, bitacora.nucleo.Rol.ENVIA).size.let { if (it == 1) "agregar otra" else "$it" }) { a.elegir(rol = bitacora.nucleo.Rol.ENVIA) { ajustes() } },
            k.ajuste("Recordar la salida", if (recordar) "sí" else "no") { Datos.marca(a, "recordar", !recordar); ajustes() },
            k.ajuste("Buzón", if (v.casa?.buzon == false) "apagado por ${v.otro}" else if (!n.estado.buzonMio) "apagado" else if (n.vinculado && !n.estado.buzonOtro) "apagado por ${v.otro}" else "encendido") { buzon() },
            k.ajuste("Nombres", "${v.yo} y ${v.otro}") { a.alta.pedirTextos("Los nombres", listOfNotNull("Tu nombre" to v.yo, if (v.casa == null) "Nombre de quien te paga" to v.otro else null, "Cómo le decís a esta casa" to v.titulo), { ajustes() }, 40) { t ->
                v.yo = t[0]; if (t.last() != v.titulo) v.apodo = t.last(); if (t.size > 2) v.otro = t[1]; a.inicio() } },
            k.ajuste("Mis datos", "quién los ve") { misDatos() },
            a.app.fila { mas() },
        ))
    }

    private fun mas() {
        val col = a.hoja("Más") { ajustes() }; val nota = k.texto("", 16f, 500, Paleta.verde, 8)
        a.grilla(col, listOf(
            k.opcion("Copiar", "mis horas") { val m = Reloj.mes(); val ant = Cuentas.anterior(m)
                fun ya(x: String) { copiar(x); nota.text = "Copiado ${Textos.mes("$x-01")}. Lo podés pegar donde quieras." }
                if (v.nodo.libro.dias().none { it.fecha.startsWith(ant) }) ya(m) else { val h = a.hoja("¿Qué mes querés copiar?") { mas() }; listOf(m, ant).forEachIndexed { i, x -> h.addView(k.boton(nombre(x).replaceFirstChar { it.uppercase() }, if (i == 0) Estilo.PRINCIPAL else Estilo.TONAL) { copiar(x); a.listo("Copiado. Lo podés pegar donde quieras.") }.apply { if (i == 0) layoutParams = k.ancho(24) }) }; a.pie(h) }
            },
            if (v.nodo.vinculado) k.opcion("Pasar mis horas", "con un código") { a.alta.conCodigo { mas() } } else k.opcion("Vincular con", v.otro) { a.pasos.abrir() },
            k.opcion("Cambio", "de teléfono") { cambie() },
            k.opcion("También le pago", "a alguien") { a.alta.nombres(bitacora.nucleo.Rol.RECIBE) { mas() } },
            k.opcion("Dejar de usar", v.titulo) { dejarCasa() },
        ))
        col.addView(nota); a.pie(col)
    }

    private fun calculo() {
        val casa = v.casa!!; val mes = Reloj.mes(); val r = casa.reglasDe(mes); val l = v.cuentas!!.liquidar(mes); val col = a.hoja("Cómo se calcula mi pago") { ajustes() }
        col.addView(k.dato("Valor de la hora", Textos.plata(casa.valorEn(Reloj.hoy()), 2)).apply { layoutParams = k.ancho(24) })
        casa.proximoValor(Reloj.hoy())?.let { col.addView(k.dato("Desde el ${it.desde.substring(8)}/${it.desde.substring(5, 7)}", Textos.plata(it.valor, 2))) }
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
            layoutParams = k.ancho(24); addView(k.texto(Familia.quienesVen(v), 17f, 600, arriba = 0))
            addView(k.texto("La app guarda tus días y horas en este teléfono. No usa tu ubicación, tus contactos ni tus fotos. Cada casa ve únicamente sus horas.", 16f, color = Paleta.suave, arriba = 8))
        })
        col.addView(k.texto(if (v.casa?.familia.isNullOrEmpty()) "Van cerradas con una clave que tienen los dos teléfonos y nadie más." else "Viajan cifradas. La familia de ${v.otro} solo mira: no puede cambiar nada.", 16f, color = Paleta.suave, arriba = 12))
        col.addView(k.texto("Lo que anotás no se borra: si corregís un día, queda guardado también cómo estaba antes.", 16f, color = Paleta.suave, arriba = 12)); a.pie(col)
    }
    private fun buzon() {
        val col = a.hoja("El buzón") { ajustes() }; val si = v.nodo.estado.buzonMio; col.addView(k.tarjeta().apply { layoutParams = k.ancho(24); addView(k.texto(QUE_ES_EL_BUZON, 16f, arriba = 0)) })
        if (v.casa?.buzon == false || v.nodo.vinculado && !v.nodo.estado.buzonOtro) col.addView(k.texto("${v.otro} tiene el buzón apagado, así que por ahora no se usa.", 16f, 500))
        if (!v.nodo.usaBuzon) col.addView(k.texto(SIN_BUZON, 16f, 500))
        a.pie(col, k.boton(if (si) "Dejar de usar el buzón" else "Usar el buzón", if (si) Estilo.TONAL else Estilo.PRINCIPAL) { v.nodo.buzonMio(!si); Sincro.cambio(a, v); ajustes() })
    }
    private fun cambie() {
        val col = a.hoja("Teléfono nuevo") { mas() }
        col.addView(k.texto("Si vos cambiás de teléfono: instalá la app en el nuevo y vinculalo otra vez con ${v.otro}. Te devuelve tus horas desde su copia. Solo se pierde lo que todavía no le había llegado."))
        col.addView(k.texto("Si cambió ${v.otro}: vinculalos de nuevo desde acá. Le vuelven tus horas y los valores.", arriba = 12))
        a.pie(col, k.boton("Vincular de nuevo") { a.alta.vincular { cambie() } })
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
