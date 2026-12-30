package bitacora.app

import android.view.Gravity
import android.widget.LinearLayout
import bitacora.calculo.Acuerdo
import bitacora.calculo.Calculo
import bitacora.calculo.Casa
import bitacora.calculo.Categoria
import bitacora.calculo.Cuentas
import bitacora.calculo.Escalas
import bitacora.calculo.Feriado
import bitacora.calculo.Modo
import bitacora.calculo.Redondeo
import bitacora.calculo.Reglas
import bitacora.calculo.Textos
import bitacora.calculo.Viatico
import bitacora.ui.Estilo
import bitacora.ui.Paleta

val REDONDEOS = mapOf(Redondeo.CERCANA to "a la media hora", Redondeo.ABAJO to "media hora hacia abajo", Redondeo.EXACTO to "minuto exacto")
private val MODOS = mapOf(Modo.AUMENTOS to "Mi valor, con los aumentos de la escala", Modo.ESCALA to "Igual a la escala, más un porcentaje", Modo.MANUAL to "Solo a mano")

/**
 * Los ajustes de quien paga. Todo lo del cálculo se puede cambiar, y antes de guardar se ve cómo queda
 * el total. Si se pone menos de lo que fija la ley o la escala, se advierte y se deja seguir.
 */
class Ajustes(private val a: MainActivity) {
    private val k get() = a.k
    private val v get() = a.v
    private val casa: Casa get() = v.casa!!
    private val mes get() = Reloj.mes()
    /** El mes que se está mirando en las reglas: el actual, o el siguiente si se eligió que un cambio rija desde ahí. */
    private var vista = ""
    /** Se están cambiando varias reglas del mes siguiente: la lista se queda ahí hasta volver. */
    private var programando = false
    private val ver: String get() = if (vista > mes) vista else mes
    private val r: Reglas get() = casa.reglasDe(ver)
    private fun cuando(t: String) = if (ver == mes) t else "Así queda desde ${nombre(ver)}. $t".trim()
    private fun n(x: Double) = Textos.numero(x)
    private fun fecha(f: String) = f.split('-').reversed().joinToString("/")
    private fun nombre(m: String) = Textos.mes("$m-01")

    fun menu() {
        vista = ""; programando = false; val col = a.hojaDe(Lugar.AJUSTES)
        a.repartir(col, listOf(
            k.ajuste("A quiénes les pago", Datos.vinculos(a).count { it.rol == bitacora.nucleo.Rol.RECIBE }.let { if (it == 1) "agregar otra" else "$it" }) { a.elegir(rol = bitacora.nucleo.Rol.RECIBE, volver = ::menu) },
            k.ajuste("Valor hora", Textos.plata(casa.valorEn(Reloj.hoy()), 2)) { valor() },
            k.ajuste("Días habituales", if (casa.habituales.isEmpty()) "sin definir" else casa.habituales.keys.sorted().joinToString(" ") { Textos.dia(it).take(3).lowercase() }) { habituales() },
            k.ajuste("Feriados", casa.feriados.keys.count { it.startsWith(mes) }.let { if (it == 0) "ninguno este mes" else "$it este mes" }) { feriados(mes) },
            k.ajuste("Cómo se calcula", "recargos y viáticos") { calculo() },
            k.ajuste("Qué ve ${v.otro}", if (casa.veMonto) "horas y monto" else "solo horas") { v.configurar { c -> c.con(if (c.veMonto) "${c.trabaja} ve solo las horas." else "${c.trabaja} ve las horas y el monto.") { copy(veMonto = !veMonto) } }; menu() },
            // Juntos en un renglón: nueve no entran en un teléfono chico.
            a.app.fila { mas() },
        ))
    }

    /** Lo que se toca una vez y casi nunca más: las reglas con las que se saca la cuenta. */
    private fun calculo() {
        if (!programando) vista = "" // siempre lo de hoy: lo programado se mira aparte
        val col = if (programando) a.hoja("Desde ${nombre(ver)}", "Tocá lo que quieras cambiar. Se aplica solo.", ::programado) else a.hoja("Cómo se calcula", "Es lo que rige hoy, en ${nombre(mes)}.", ::menu)
        listOf(
            k.ajuste("Antigüedad", n(Calculo.aniosAl(r.ingreso, Cuentas.fin(ver)) * r.antPct) + "%") { antiguedad() },
            k.ajuste("Viáticos", if (r.viaTipo == Viatico.PORCENTAJE) n(r.via) + "%" else Textos.plata(r.viaMonto) + " por día") { viaticos() },
            k.ajuste("Recargos", "feriado ${n(r.recFer)}%, extra ${n(r.ext)}%") { recargos() },
            k.ajuste("Feriado y enfermedad", if (r.pagaFer == r.pagaEnf) "se pagan al ${n(r.pagaFer)}%" else "al ${n(r.pagaFer)}% y ${n(r.pagaEnf)}%") { licencias() },
            k.ajuste("Redondeo", REDONDEOS.getValue(r.redondeo)) { redondeo() },
            k.ajuste("Aguinaldo y sumas", "${n(r.sacPct)}% del mejor mes") { aguinaldo() },
        ).forEachIndexed { i, x -> if (i == 0) x.layoutParams = k.ancho(24); col.addView(x) }
        val sig = Cuentas.siguiente(mes)
        // Va junto a «Volver»: otro renglón no entra en un teléfono chico.
        if (programando || cambios().isEmpty()) a.pie(col) else a.pie(col, k.fila(k.boton("Volver", Estilo.TONAL) { menu() }, k.boton("Cambia en ${nombre(sig)}", Estilo.TONAL) { programado() }), volver = false)
    }

    /** Lo que va a ser distinto el mes que viene: qué, cómo es hoy y cómo va a ser. */
    private fun cambios(): List<Triple<String, String, String>> {
        fun si(x: Boolean) = if (x) "sí" else "no"
        fun todo(r: Reglas) = listOf("Fecha de ingreso" to fecha(r.ingreso), "Antigüedad por año" to n(r.antPct) + "%", "Viáticos" to if (r.viaTipo == Viatico.PORCENTAJE) n(r.via) + "%" else Textos.plata(r.viaMonto) + " por día",
            "Feriado trabajado" to n(r.recFer) + "%", "Hora extra" to n(r.ext) + "%", "Domingo y sábado tarde" to n(r.recDom) + "%", "Extra después de" to n(r.tope) + " h", "Antigüedad y viáticos sobre los recargos" to si(r.baseRec),
            "Feriado no trabajado" to n(r.pagaFer) + "%", "Enfermedad" to n(r.pagaEnf) + "%", "Redondeo" to REDONDEOS.getValue(r.redondeo), "Aguinaldo" to n(r.sacPct) + "%")
        val sig = todo(casa.reglasDe(Cuentas.siguiente(mes))); return todo(casa.reglasDe(mes)).zip(sig).filter { (x, y) -> x.second != y.second }.map { (x, y) -> Triple(x.first, x.second, y.second) }
    }
    private fun programado() {
        val sig = Cuentas.siguiente(mes); vista = ""; programando = false; val l = cambios(); if (l.isEmpty()) { calculo(); return }
        val col = a.hoja("Cambia en ${nombre(sig)}", "Se aplica solo el 1 de ${nombre(sig)}. Hasta entonces se usa lo de hoy.", ::calculo)
        l.take(5).forEachIndexed { i, (que, hoy, va) -> col.addView(k.dato(que, "$hoy → $va").apply { contentDescription = "$que: hoy $hoy, desde ${nombre(sig)} $va"; if (i == 0) layoutParams = k.ancho(24) }) }
        if (l.size > 5) col.addView(k.texto("Y ${l.size - 5} más.", 15f, color = Paleta.suave))
        a.pie(col, k.boton("Cambiar algo de ${nombre(sig)}", Estilo.TONAL) { vista = sig; programando = true; calculo() },
            k.boton("Quitar estos cambios", Estilo.PELIGRO) { v.configurar { c -> c.con("Se quitaron los cambios de reglas desde ${nombre(sig)}.") { copy(reglas = reglas.filterKeys { it <= mes }) } }; calculo() })
    }
    private fun buzonPrendido() = casa.buzon && v.nodo.estado.buzonMio

    private fun mas() {
        val col = a.hoja("Más") { menu() }
        a.grilla(col, listOf(k.opcion("Historial", "de cambios") { historial(0) }, k.opcion("Cómo pasan", "los datos") { caminos() },
            if (v.nodo.vinculado) k.opcion("Pasar los datos", "con un código") { a.alta.conCodigo { mas() } } else k.opcion("Vincular con", v.otro) { a.pasos.abrir() },
            k.opcion("Cambio", "de teléfono") { cambio() },
            k.opcion("Nombres", casa.nombre) { nombres() }, k.opcion("Escala y feriados", if (casa.autoValor) "automática" else "a mano") { actualizacion() }, k.opcion("También trabajo", "en una casa") { a.alta.nombres(bitacora.nucleo.Rol.ENVIA) { mas() } }, k.opcion("Dejar de usar", "con ${v.otro}") { quitar() }), 16)
        col.addView(k.texto("${if (casa.veMonto) "${v.otro} ve los valores y el último cambio." else "${v.otro} ve solo las horas."} Los valores salen de las escalas que publica ARCA. Esta app no pertenece a ARCA ni al Estado, y el cálculo es orientativo.", 15f, color = Paleta.suave, arriba = 16)); a.pie(col)
    }
    private fun cambio() {
        val c = a.hoja("Teléfono nuevo") { mas() }
        c.addView(k.texto("Si cambió ${v.otro}: con la app instalada en el nuevo, vinculalos otra vez desde acá. Le vuelven sus horas desde tu copia, y el teléfono viejo deja de poder entrar."))
        c.addView(k.texto("Si cambiás vos: instalá la app en el nuevo y elegí «Sí, cambié de teléfono». Los valores y las horas vuelven desde el de ${v.otro}.", arriba = 12))
        a.pie(c, k.boton("Vincular de nuevo") { a.alta.vincular { cambio() } })
    }
    private fun quitar() = a.confirmar("¿Dejar de usar la app con ${v.otro}?", "Se borran de este teléfono sus horas, los cierres y los ajustes. Guardá antes los PDF que necesites. ${v.otro} conserva su copia.", "Borrar de este teléfono", { mas() }) { Datos.quitar(a, v); a.paga.mesVisto = ""; a.inicio() }

    private fun historial(desde: Int) {
        val l = casa.historial.reversed(); val col = a.hoja("Historial de cambios") { mas() }
        l.drop(desde).take(6).forEach { col.addView(k.texto(it, 15f, color = Paleta.suave, arriba = 12).apply { maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END }) }
        a.pie(col, *listOfNotNull(if (l.size > desde + 6) k.boton("Anteriores", Estilo.TONAL) { historial(desde + 6) } else null).toTypedArray())
    }

    private fun nombres() = a.alta.pedirTextos("Los nombres", listOf("Quién trabaja" to casa.trabaja, "Quién paga" to casa.paga, "Nombre de la casa" to casa.nombre), { mas() }) { t ->
        v.yo = t[1]; v.configurar { c -> c.con("Nombres: ${t[0]}, ${t[1]}, ${t[2]}.") { copy(trabaja = t[0], paga = t[1], nombre = t[2]) } }; mas()
    }

    // Piezas: elegir de una lista, escribir un número con teclado propio, y desde cuándo rige

    /** Las opciones de una regla, con la actual marcada. */
    private fun <T> elegir(titulo: String, detalle: String, l: List<Pair<T, String>>, actual: T, volver: () -> Unit, elegido: (T) -> Unit) {
        val col = a.hoja(titulo, detalle, volver); l.forEachIndexed { i, (x, t) -> col.addView(k.boton(t, if (x == actual) Estilo.PRINCIPAL else Estilo.TONAL) { elegido(x) }.apply { if (x == actual) a.elegida(this); if (i == 0) layoutParams = k.ancho(24) }) }; a.pie(col)
    }

    /** Un número, con teclado propio para que entre todo sin tapar nada. [previa] dice qué pasaría con ese valor. */
    fun numero(titulo: String, detalle: String, valor: Double, unidad: String, max: Double, min: Double = 0.0, volver: () -> Unit, previa: (Double) -> String = { "" }, guardar: (Double) -> Unit) {
        val col = a.hoja(titulo, detalle, volver); var t = n(valor); var nuevo = true
        val num = k.texto("", 38f, 700, arriba = 8).apply { gravity = Gravity.CENTER; setSingleLine() }; val nota = k.texto("", 15f, 500, arriba = 4).apply { gravity = Gravity.CENTER; minLines = 2; maxLines = 3 }
        fun leido() = t.replace(',', '.').toDoubleOrNull()
        fun ver() { num.text = if (unidad == "$") "$ $t" else "$t $unidad"; num.contentDescription = num.text; val x = leido(); nota.setTextColor(Paleta.suave); nota.text = if (x == null || x !in min..max) "" else previa(x) }
        fun tecla(s: String) = k.boton(s, Estilo.TONAL) {
            if (s == "⌫") t = if (nuevo) "" else t.dropLast(1) else { if (nuevo) t = ""; if (s == ",") { if (',' !in t) t += if (t.isEmpty()) "0," else "," } else if (t.length < 11 && !(',' in t && t.substringAfter(',').length >= 2)) t = if (t == "0") s else t + s }
            nuevo = false; ver()
        }.apply { textSize = 21f; minHeight = k.dp(48); minimumHeight = k.dp(48); if (s == "⌫") contentDescription = "Borrar" }
        col.addView(num); col.addView(nota)
        listOf("123", "456", "789", ",0⌫").forEach { f -> col.addView(k.fila(*f.map { tecla(it.toString()) }.toTypedArray(), arriba = 8)) }
        col.addView(k.fila(k.boton("Volver", Estilo.TONAL) { volver() }, k.boton("Guardar") { val x = leido(); if (x == null || x !in min..max) { nota.setTextColor(Paleta.rojo); nota.text = "Tiene que estar entre ${n(min)} y ${n(max)}." } else guardar(x) }, arriba = 12)); ver()
    }

    private fun total(c: Casa) = Cuentas(c, v.nodo.libro).total(mes)
    private fun previa(c: Casa): String { if (ver != mes) return "Rige desde ${nombre(ver)}."; val x = total(casa); val y = total(c); return if (x == y) "" else "Con lo recibido, ${nombre(mes)} pasaría de ${Textos.plata(x)} a ${Textos.plata(y)}." }

    /** Un cambio en las reglas: pregunta desde cuándo rige y muestra cómo queda el total. */
    private fun regla(nota: String, advertencia: String = "", volver: () -> Unit, f: (Reglas) -> Reglas) {
        val sig = Cuentas.siguiente(mes)
        fun guardar(m: String) { v.configurar { c -> c.conReglas(m, "$nota, desde ${nombre(m)}.", f) }; vista = m; volver() }
        // Ya se eligió desde cuándo en un paso anterior: no se vuelve a preguntar.
        if (ver != mes) {
            if (advertencia.isEmpty()) { guardar(ver); return }
            val m = ver; a.pie(a.hoja("$nota, desde ${nombre(m)}", advertencia, volver), k.boton("Guardar igual") { guardar(m) }); return
        }
        val col = a.hoja("¿Desde cuándo rige?", nota, volver); val nueva = casa.conReglas(mes, nota, f)
        if (advertencia.isNotEmpty()) col.addView(k.tarjeta(Paleta.amarillo).apply { layoutParams = k.ancho(24); addView(k.texto(advertencia, 16f, 500, Paleta.sobreAmarillo, 0)) })
        previa(nueva).let { if (it.isNotEmpty()) col.addView(k.texto("Si rige este mes: $it", 16f, arriba = 16)) }
        val cerrado = mes in casa.cierres
        a.pie(col, *listOfNotNull(if (!cerrado) k.boton("Este mes") { guardar(mes) } else null, k.boton("Desde ${nombre(sig)}", if (cerrado) Estilo.PRINCIPAL else Estilo.TONAL) { guardar(sig) }).toTypedArray())
    }
    private fun pct(titulo: String, actual: Double, max: Double, minimoLegal: Double, ley: String, volver: () -> Unit, f: Reglas.(Double) -> Reglas) =
        numero(titulo, "", actual, "%", max, volver = volver, previa = { x -> if (x < minimoLegal) "$ley Es menos." + if (ver == mes) "" else " Rige desde ${nombre(ver)}." else previa(casa.conReglas(mes, "") { it.f(x) }) }) { x -> regla("$titulo: ${n(x)}%", if (x < minimoLegal) "$ley Lo que pusiste es menos." else "", volver) { it.f(x) } }

    // Grupos

    fun valor() {
        vista = ""; val c = casa; val ac = c.acuerdo; val m = c.minimo()
        val luego = c.proximoValor(Reloj.hoy())
        val col = a.hoja("Valor hora", luego?.let { "Desde el ${fecha(it.desde).take(5)} va a valer ${Textos.plata(it.valor, 2)}." } ?: "", ::menu)
        col.addView(k.dato("Hoy vale", Textos.plata(c.valorEn(Reloj.hoy()), 2), true)); if (m != null) col.addView(k.dato("Mínimo de ARCA, ${nombre(c.ultimaEscala)}", Textos.plata(m, 2)))
        listOf(k.ajuste("Se actualiza", when (ac.modo) { Modo.AUMENTOS -> "con los aumentos"; Modo.ESCALA -> "igual a la escala"; Modo.MANUAL -> "solo a mano" }) { elegir("Cómo se actualiza", "", MODOS.toList(), ac.modo, ::valor) { acuerdo(ac.copy(modo = it), "Valor hora: ${MODOS.getValue(it).lowercase()}") } },
            k.ajuste("Categoría", ac.categoria.nombre.lowercase()) { elegir("Categoría", "", Categoria.values().map { it to it.nombre }, ac.categoria, ::valor) { acuerdo(ac.copy(categoria = it, conRetiro = ac.conRetiro && it != Categoria.CASEROS), "Categoría: ${it.nombre}") } },
            k.ajuste("Modalidad", if (ac.conRetiro) "con retiro" else "sin retiro") { elegir("Modalidad", "Con retiro: vuelve a su casa. Sin retiro: vive en la casa.", listOf(true to "Con retiro", false to "Sin retiro"), ac.conRetiro, ::valor) { acuerdo(ac.copy(conRetiro = it), "Modalidad: ${if (it) "con" else "sin"} retiro") } },
            k.ajuste("Sobre la escala", "+${n(ac.plus)}%") { numero("Porcentaje sobre la escala", "Se usa en el modo «Igual a la escala».", ac.plus, "%", 300.0, volver = ::valor) { acuerdo(ac.copy(plus = it), "Sobre la escala: ${n(it)}%") } },
            k.ajuste("Zona desfavorable", "+${n(ac.zona)}%") { numero("Zona desfavorable", "Sube el mínimo de la escala.", ac.zona, "%", 100.0, volver = ::valor) { acuerdo(ac.copy(zona = it), "Zona desfavorable: ${n(it)}%") } }).forEachIndexed { i, x -> if (i == 0) x.layoutParams = k.ancho(24); col.addView(x) }
        a.pie(col, k.boton("Cargar un valor a mano", Estilo.TONAL) { valorAMano() })
    }
    /** Al cambiar lo acordado en modo «Igual a la escala», el valor de este mes se recalcula. */
    private fun acuerdo(x: Acuerdo, nota: String) {
        val e = casa.escalas[casa.ultimaEscala]; val nuevo = if (x.modo == Modo.ESCALA && e != null) Calculo.r2(Escalas.minimo(x, e) * (1 + x.plus / 100)) else null
        // Un mes cerrado no se toca: el cambio rige desde el siguiente.
        val cual = if (mes in casa.cierres) Cuentas.siguiente(mes) else mes; val con = { o: Casa -> o.con("$nota.") { copy(acuerdo = x) } }
        if (nuevo == null || nuevo == casa.valorEn(Reloj.hoy())) { v.configurar(con); valor(); return }
        val valer = { o: Casa -> con(o).conValor("$cual-01", nuevo, "Desde el 1/${cual.substring(5).toInt()}, la hora vale ${Textos.plata(nuevo, 2)}, por el cambio de ajustes.") }
        val col = a.hoja("La hora pasaría a ${Textos.plata(nuevo, 2)}", "Hoy vale ${Textos.plata(casa.valorEn(Reloj.hoy()), 2)}. ${previa(valer(casa))}", ::valor)
        a.pie(col, k.boton(if (cual == mes) "Cambiarlo desde este mes" else "Cambiarlo desde ${nombre(cual)}") { v.configurar(valer); valor() }, k.boton("Dejar el valor como está", Estilo.TONAL) { v.configurar(con); valor() })
    }

    fun valorAMano() {
        vista = ""; val act = casa.valorEn(Reloj.hoy()); val min = casa.minimo(); val col = a.hoja("Cargar un valor hora", "Hoy la hora vale ${Textos.plata(act, 2)}.", ::valor)
        fun bajo(x: Double) = if (min != null && x < min) "Es menos que el mínimo de la escala, ${Textos.plata(min, 2)}." else ""
        fun desde(x: Double) {
            val sig = Cuentas.siguiente(mes); fun guardar(f: String) { v.configurar { it.conValor(f, x, "Desde el ${fecha(f).take(5)}, la hora vale ${Textos.plata(x, 2)}. Cargado a mano.").copy(confirmado = maxOf(it.confirmado, f.take(7))) }; Actualizador.cargado(v); valor() }
            val c = a.hoja("${Textos.plata(x, 2)} la hora, ¿desde cuándo?", previa(casa.conValor("$mes-01", x, "")).let { if (it.isEmpty()) "" else "Si rige desde el 1: $it" }) { valorAMano() }
            if (bajo(x).isNotEmpty()) c.addView(k.tarjeta(Paleta.amarillo).apply { layoutParams = k.ancho(24); addView(k.texto(bajo(x), 16f, 500, Paleta.sobreAmarillo, 0)) })
            a.pie(c, *listOfNotNull(if (mes !in casa.cierres) k.boton("Desde el 1 de ${nombre(mes)}") { guardar("$mes-01") } else null, k.boton("Desde el 1 de ${nombre(sig)}", Estilo.TONAL) { guardar("$sig-01") },
                if (mes !in casa.cierres) k.boton("Otro día de este mes", Estilo.TONAL) { a.alta.fecha(Reloj.hoy(), Cuentas.fin(mes), "$mes-01") { guardar(it) } } else null).toTypedArray())
        }
        col.addView(k.boton("Escribir el valor nuevo") { numero("Valor nuevo de la hora", "", act, "$", 1e7, 1.0, ::valorAMano, ::bajo) { desde(it) } }.apply { layoutParams = k.ancho(24) })
        col.addView(k.boton("Aumentar un porcentaje", Estilo.TONAL) { numero("¿Cuánto aumenta?", "", 0.0, "%", 1000.0, volver = ::valorAMano, previa = { "Quedaría en ${Textos.plata(Calculo.r2(act * (1 + it / 100)), 2)}." }) { desde(Calculo.r2(act * (1 + it / 100))) } }); a.pie(col)
    }

    private fun antiguedad() {
        val col = a.hoja("Antigüedad", cuando("Se actualiza sola al cumplirse cada año."), ::calculo)
        col.addView(k.opcion("Fecha de ingreso", fecha(r.ingreso)) { a.alta.fecha(r.ingreso, Reloj.hoy()) { f -> regla("Fecha de ingreso: ${fecha(f)}", volver = ::antiguedad) { it.copy(ingreso = f) } } }.apply { layoutParams = k.ancho(24) })
        col.addView(k.opcion("Por año cumplido", n(r.antPct) + "%") { pct("Antigüedad por año", r.antPct, 10.0, 1.0, "La norma fija 1% por año.", ::antiguedad) { copy(antPct = it) } }); a.pie(col)
    }
    private fun viaticos() {
        val porc = r.viaTipo == Viatico.PORCENTAJE; val col = a.hoja("Viáticos", cuando("Es un acuerdo entre ustedes."), ::calculo)
        col.addView(k.opcion("Cómo se pagan", if (porc) "porcentaje del básico" else "monto por jornada") { elegir("Cómo se pagan", cuando(""), listOf(Viatico.PORCENTAJE to "Porcentaje del básico", Viatico.POR_JORNADA to "Monto por jornada"), r.viaTipo, ::viaticos) { x -> regla("Viáticos: ${if (x == Viatico.PORCENTAJE) "porcentaje del básico" else "monto por jornada"}", volver = ::viaticos) { it.copy(viaTipo = x) } } }.apply { layoutParams = k.ancho(24) })
        if (porc) col.addView(k.opcion("Porcentaje", n(r.via) + "%") { pct("Viáticos", r.via, 100.0, 0.0, "", ::viaticos) { copy(via = it) } })
        else col.addView(k.opcion("Monto por jornada", Textos.plata(r.viaMonto, 2)) { numero("Viáticos por jornada", "", r.viaMonto, "$", 1e6, volver = ::viaticos, previa = { x -> previa(casa.conReglas(mes, "") { it.copy(viaMonto = x) }) }) { x -> regla("Viáticos por jornada: ${Textos.plata(x, 2)}", volver = ::viaticos) { it.copy(viaMonto = x) } } }); a.pie(col)
    }
    private fun recargos() {
        val col = a.hoja("Recargos", cuando(""), ::calculo)
        a.grilla(col, listOf(k.opcion("Feriado trabajado", n(r.recFer) + "%") { pct("Feriado trabajado", r.recFer, 300.0, 100.0, "La ley fija 100% en feriados.", ::recargos) { copy(recFer = it) } }, k.opcion("Hora extra", n(r.ext) + "%") { pct("Hora extra en día común", r.ext, 300.0, 50.0, "La ley fija 50% en días comunes.", ::recargos) { copy(ext = it) } },
            k.opcion("Domingo y sábado tarde", n(r.recDom) + "%") { pct("Domingo, y sábado después de las 13", r.recDom, 300.0, 100.0, "La ley fija 100% esos días.", ::recargos) { copy(recDom = it) } },
            k.opcion("Extra después de", n(r.tope) + " h por día") { numero("Hora extra después de", "Cuántas horas por día son comunes.", r.tope, "h", 12.0, 1.0, ::recargos, { x -> previa(casa.conReglas(mes, "") { it.copy(tope = x) }) }) { x -> regla("Hora extra después de ${n(x)} h", if (x > 8) "La jornada legal es de 8 horas." else "", ::recargos) { it.copy(tope = x) } } }))
        col.addView(k.opcion("Antigüedad y viáticos sobre los recargos", if (r.baseRec) "sí" else "no") { val x = !r.baseRec; regla("Antigüedad y viáticos sobre los recargos: ${if (x) "sí" else "no"}", volver = ::recargos) { it.copy(baseRec = x) } })
        col.addView(k.texto("Vienen con lo que fija la ley. Si la ley cambia hay que ajustarlos acá.", 15f, color = Paleta.suave, arriba = 12)); a.pie(col)
    }
    private fun licencias() {
        val col = a.hoja("Feriado y enfermedad", cuando("Qué parte del día se paga."), ::calculo)
        col.addView(k.opcion("Feriado no trabajado", n(r.pagaFer) + "%") { pct("Feriado no trabajado", r.pagaFer, 100.0, 100.0, "Corresponde pagar el feriado completo.", ::licencias) { copy(pagaFer = it) } }.apply { layoutParams = k.ancho(24) })
        col.addView(k.opcion("Enfermedad", n(r.pagaEnf) + "%") { pct("Enfermedad", r.pagaEnf, 100.0, 100.0, "La ley mantiene el pago durante la enfermedad.", ::licencias) { copy(pagaEnf = it) } }); a.pie(col)
    }
    private fun redondeo() = elegir("Redondeo", cuando("Cómo se cuenta cada jornada."), listOf(Redondeo.CERCANA to "Media hora más cercana", Redondeo.ABAJO to "Media hora hacia abajo", Redondeo.EXACTO to "Minuto exacto"), r.redondeo, ::calculo) { x -> regla("Redondeo: ${REDONDEOS.getValue(x)}", volver = ::calculo) { it.copy(redondeo = x) } }

    private fun aguinaldo() {
        val um = if (ver in casa.cierres) Cuentas.siguiente(ver) else ver; val u = casa.unicas[um] ?: 0.0; val col = a.hoja("Aguinaldo y sumas", cuando("El aguinaldo es una parte del mejor mes del semestre."), ::calculo)
        col.addView(k.opcion("Porcentaje del mejor mes", n(r.sacPct) + "%") { pct("Aguinaldo", r.sacPct, 100.0, 50.0, "La ley fija el 50%.", ::aguinaldo) { copy(sacPct = it) } }.apply { layoutParams = k.ancho(24) })
        // Sirve solo en el semestre en que se empezó a usar la app.
        if (Cuentas.semestre(casa.desde.take(7)) == Cuentas.semestre(ver)) col.addView(k.opcion("Mejor mes antes de usar la app", Textos.plata(casa.mejorMes, 2)) { numero("Mejor mes del semestre", "Si hubo uno mejor antes de empezar a usar la app.", casa.mejorMes, "$", 1e8, volver = ::aguinaldo) { x -> v.configurar { c -> c.con("Mejor mes del semestre: ${Textos.plata(x, 2)}.") { copy(mejorMes = x) } }; aguinaldo() } })
        col.addView(k.opcion("Suma por única vez, ${nombre(um)}", Textos.plata(u, 2)) { numero("Suma por única vez", "Se agrega solo al total de ${nombre(um)}.", u, "$", 1e8, volver = ::aguinaldo) { x -> v.configurar { c -> c.con("Suma por única vez en ${nombre(um)}: ${Textos.plata(x, 2)}.") { copy(unicas = unicas + (um to x)) } }; aguinaldo() } }); a.pie(col)
    }

    private fun feriados(m: String) {
        val col = a.hoja("Feriados de ${nombre(m)}" + if (m.take(4) != mes.take(4)) " ${m.take(4)}" else "", "Los nacionales se agregan solos. Los provinciales y municipales, acá.", ::menu); val l = casa.feriados.filterKeys { it.startsWith(m) }.toSortedMap()
        if (l.isEmpty()) col.addView(k.texto("No hay ninguno este mes.", 16f, arriba = 16))
        l.entries.take(6).forEachIndexed { i, (f, x) -> col.addView(k.renglon(k.texto(Textos.largo(f), 16f, 600, arriba = 0).apply { setSingleLine(); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT) }, x.nombre + if (x.puente && "puente" !in x.nombre.lowercase()) ", puente" else "", "›") { feriado(f, x) }.apply { if (i == 0) layoutParams = k.ancho(24) }) }
        a.pie(col, k.fila(k.boton(nombre(Cuentas.anterior(m)), Estilo.TONAL) { feriados(Cuentas.anterior(m)) }.apply { setCompoundDrawables(a.icono(R.drawable.ic_izquierda, Paleta.petroleo), null, null, null) }, k.boton(nombre(Cuentas.siguiente(m)), Estilo.TONAL) { feriados(Cuentas.siguiente(m)) }.apply { setCompoundDrawables(null, null, a.icono(R.drawable.ic_derecha, Paleta.petroleo), null) }), k.boton("Agregar un feriado", Estilo.TONAL) {
            a.alta.fecha(if (m == mes) Reloj.hoy() else "$m-01", null) { f -> a.alta.pedirTextos("Feriado del ${dicho(f)}", listOf("Nombre" to ""), { feriados(m) }) { t ->
                elegir("¿De dónde es?", "", listOf("Provincial", "Municipal", "Nacional", "Acuerdo").map { it to it }, "", { feriados(m) }) { al -> v.configurar { c -> c.con("Feriado agregado: ${t[0]}, ${fecha(f).take(5)}.") { copy(feriados = feriados + (f to Feriado(t[0], al))) } }; feriados(f.take(7)) }
            } }
        })
    }
    private fun feriado(f: String, x: Feriado) {
        val m = f.take(7); val col = a.hoja(x.nombre, "${Textos.largo(f)} de ${Textos.mes(f)}. ${x.alcance}${if (x.puente) ". Es un puente: no laborable, sin recargo" else ". Si se trabaja, lleva recargo"}.") { feriados(m) }
        a.pie(col, k.boton(if (x.puente) "Es feriado, con recargo" else "Es un puente, sin recargo", Estilo.TONAL) { v.configurar { c -> c.con("${x.nombre}, ${fecha(f).take(5)}: ${if (x.puente) "con" else "sin"} recargo.") { copy(feriados = feriados + (f to x.copy(puente = !x.puente))) } }; feriados(m) },
            k.boton("Quitar", Estilo.PELIGRO) { v.configurar { c -> c.con("Feriado quitado: ${x.nombre}, ${fecha(f).take(5)}.") { copy(feriados = feriados - f) } }; feriados(m) })
    }

    fun habituales(volver: () -> Unit = ::menu) {
        val col = a.hoja("Días y horas habituales", "Sirven para avisar si falta anotar un día y para estimar el mes. Si cambian, la app te lo propone.", volver)
        a.grilla(col, (1..7).map { d -> val h = casa.habituales[d]; k.opcion(Textos.dia(d), if (h == null) "no viene" else Textos.horas(h)) {
            numero(Textos.dia(d), "Cuántas horas suele trabajar. Con 0, ese día no viene.", h ?: 0.0, "h", 16.0, volver = { habituales(volver) }) { x -> v.configurar { c -> c.con("Días habituales: ${Textos.dia(d).lowercase()}, ${if (x == 0.0) "no viene" else Textos.horas(x)}.") { copy(habituales = if (x == 0.0) habituales - d else (habituales + (d to x)).toSortedMap()) } }; habituales(volver) }
        } } + k.opcion("Hora de llegada", casa.llegada) { a.trabaja.pedirHora("¿A qué hora suele llegar?", emptyList(), casa.llegada, { habituales(volver) }) { h -> v.configurar { c -> c.con("Hora de llegada habitual: $h.") { copy(llegada = h) } }; habituales(volver) } }); a.pie(col)
    }

    private fun caminos() {
        val c = casa; val col = a.hoja("Cómo pasan los datos", "La app prueba en este orden, sola.", { mas() }); val sn = { x: Boolean -> if (x) "sí" else "no" }; val buzon = buzonPrendido()
        fun op(t: String, x: Boolean, f: Casa.() -> Casa) = k.ajuste(t, sn(x)) { v.configurar { it.con(f = f) }; Escaneo.armar(a); caminos() }
        listOf(op("1. WiFi de la casa", c.wifi) { copy(wifi = !wifi) }, op("2. Bluetooth", c.bluetooth) { copy(bluetooth = !bluetooth) }, op("3. Internet, directo", c.directo) { copy(directo = !directo) }, k.ajuste("4. Buzón cifrado", sn(buzon)) { v.nodo.buzonMio(!buzon); v.configurar { it.con { copy(buzon = !buzon) } }; caminos() }, if (buzon) k.ajuste("Servidores del buzón", "") { servidores() } else null).filterNotNull().forEachIndexed { i, x -> if (i == 0) x.layoutParams = k.ancho(24); col.addView(x) }
        col.addView(k.texto(QUE_ES_EL_BUZON, 15f, color = Paleta.suave, arriba = 12)); if (!v.nodo.estado.buzonOtro) col.addView(k.texto("${v.otro} tiene el buzón apagado, así que no se usa.", 15f, 500)); a.pie(col)
    }
    private fun servidores() {
        val l = Servidores.lista(a); val uso = Servidores.enUso(a); val col = a.hoja("Servidores del buzón", "Son públicos y de terceros. Se usan cinco a la vez, y si uno deja de responder lo reemplaza otro.", ::caminos)
        col.addView(k.texto("En uso: " + uso.joinToString(", ") { it.removePrefix("wss://") }, 15f, arriba = 16)); (l - uso.toSet()).let { if (it.isNotEmpty()) col.addView(k.texto("De repuesto: " + it.joinToString(", ") { x -> x.removePrefix("wss://") }, 15f, color = Paleta.suave)) }
        a.pie(col, k.boton("Agregar uno", Estilo.TONAL) { a.alta.pedirTextos("Agregar un servidor", listOf("Dirección, por ejemplo relay.ejemplo.com" to ""), ::servidores) { t -> Servidores.cambiar(a, listOf(t[0]) + l); servidores() } },
            k.boton("Quitar uno", Estilo.TONAL) { quitarServidor() }, k.boton("Volver a la lista inicial", Estilo.TONAL) { Servidores.restaurar(a); servidores() })
    }
    private fun quitarServidor() { val l = Servidores.lista(a); val col = a.hoja("¿Cuál quitar?", volver = ::servidores); a.grilla(col, l.take(12).map { s -> k.opcion(s.removePrefix("wss://"), "") { Servidores.cambiar(a, l - s); servidores() } }); a.pie(col) }

    private fun actualizacion() {
        val c = casa; val col = a.hoja("Escala y feriados", "Una vez por día se busca la escala nueva y los feriados. Todo cambio avisa y se puede volver atrás.", ::mas); val nota = k.texto(Actualizador.ultima(a), 15f, color = Paleta.suave, arriba = 16)
        col.addView(k.opcion("Aplicar sola la escala nueva", if (c.autoValor) "sí" else "no") { v.configurar { it.con("Aplicar sola la escala: ${if (c.autoValor) "no" else "sí"}.") { copy(autoValor = !autoValor) } }; actualizacion() }.apply { layoutParams = k.ancho(24) })
        col.addView(k.opcion("Agregar solos los feriados nacionales", if (c.autoFeriados) "sí" else "no") { v.configurar { it.con("Agregar solos los feriados: ${if (c.autoFeriados) "no" else "sí"}.") { copy(autoFeriados = !autoFeriados) } }; actualizacion() })
        col.addView(k.opcion("Preguntarme si el aumento supera", n(c.salto) + "%") { numero("Preguntarme si el aumento supera", "", c.salto, "%", 50.0, 1.0, ::actualizacion) { x -> v.configurar { it.con("Tope de aumento sin preguntar: ${n(x)}%.") { copy(salto = x) } }; actualizacion() } })
        col.addView(nota); a.pie(col, k.boton("Buscar ahora", Estilo.TONAL) { nota.text = "Buscando…"; Actualizador.buscar(a) { nota.text = it } })
    }
}
