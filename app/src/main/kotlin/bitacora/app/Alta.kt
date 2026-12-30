package bitacora.app

import android.app.DatePickerDialog
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import bitacora.calculo.Casa
import bitacora.calculo.Categoria
import bitacora.calculo.Escalas
import bitacora.calculo.Textos
import bitacora.nucleo.Rol
import bitacora.ui.Estilo
import bitacora.ui.Paleta
import java.time.LocalDate

const val QUE_ES_EL_BUZON = "El buzón son servidores públicos, de terceros. Guardan el paquete cerrado hasta que el otro teléfono se conecta. " +
    "No ven nombres, horas ni montos. Sí ven que hubo un envío, cuándo, de qué tamaño y desde qué conexión."

/** Qué pasa si alguno de los dos lo apaga: sin él, solo pasan de cerca. */
const val SIN_BUZON = "Con el buzón apagado, los datos esperan hasta que los dos teléfonos estén cerca."

/** Primer uso: para qué es, los nombres, la vinculación con los dos códigos y el buzón. */
class Alta(private val a: MainActivity) {
    private val k get() = a.k

    fun rol(volver: (() -> Unit)? = null) {
        a.dejar(); a.atras = volver
        // La primera imagen es la puerta: es lo que después se toca todos los días.
        val col = k.pantalla(arriba = Paleta.salmon, abajo = Paleta.fondo, relleno = false).apply { setBackgroundColor(Paleta.salmon) }
        col.addView(k.texto("Bitácora de horas", 28f, 700, Paleta.sobreSalmon, 24).apply { gravity = android.view.Gravity.CENTER })
        col.addView(k.texto("Las horas de trabajo, claras para los dos", 17f, color = Paleta.sobreSalmon, arriba = 8).apply { gravity = android.view.Gravity.CENTER; setPadding(k.dp(20), 0, k.dp(20), 0) })
        col.addView(bitacora.ui.PuertaView(a), k.elastico(12))
        col.addView(LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; setPadding(k.dp(20), k.dp(16), k.dp(20), k.dp(16)); val r = k.dpf(26f)
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Paleta.fondo); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
            addView(k.texto("¿Para qué vas a usar la app?", 20f, 600, arriba = 4))
            addView(k.boton("Para anotar mis horas") { nombres(Rol.ENVIA) }.apply { layoutParams = k.ancho(24); minHeight = k.dp(64); minimumHeight = k.dp(64) })
            addView(k.boton("Para saber cuánto pagar") { nombres(Rol.RECIBE) }.apply { minHeight = k.dp(64); minimumHeight = k.dp(64) })
            addView(k.boton("Para ver lo que paga mi familia", Estilo.TONAL) { mirar { rol(volver) } })
            addView(k.texto("Se puede hacer más de una cosa con el mismo teléfono.", 15f, color = Paleta.suave, arriba = 12))
            if (volver != null) addView(k.boton("Volver", Estilo.TONAL) { volver() })
        })
    }

    fun agregar(volver: () -> Unit) {
        val col = a.hoja("¿Qué querés agregar?", volver = volver)
        col.addView(k.boton("Otra casa donde trabajo") { nombres(Rol.ENVIA) { agregar(volver) } }.apply { layoutParams = k.ancho(24) })
        col.addView(k.boton("Una persona a la que le pago") { nombres(Rol.RECIBE) { agregar(volver) } })
        col.addView(k.boton("Lo que paga mi familia, para mirar") { mirar { agregar(volver) } })
        col.addView(k.texto("Cada una tiene sus propios valores y claves. Una casa nunca ve las horas de otra.", 15f, color = Paleta.suave, arriba = 12))
        a.pie(col)
    }

    private fun campo(col: LinearLayout, rotulo: String, valor: String): EditText {
        val r = k.texto(rotulo, 15f, 500, Paleta.suave, 12); col.addView(r)
        return EditText(a).apply {
            id = View.generateViewId(); r.labelFor = id
            setText(valor); textSize = 20f; typeface = k.letra(500); setTextColor(Paleta.tinta); setSingleLine(); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = k.dpf(14f); setColor(Paleta.panel) }; setPadding(k.dp(14), k.dp(12), k.dp(14), k.dp(12)); layoutParams = k.ancho(4); col.addView(this)
        }
    }

    /** Pide uno o dos textos. Corta y arriba, para que entre completa por encima del teclado. */
    fun pedirTextos(titulo: String, campos: List<Pair<String, String>>, volver: () -> Unit, max: Int = 24, opcionales: Set<Int> = emptySet(), revisar: (List<String>) -> String? = { null }, guardar: (List<String>) -> Unit) {
        val col = a.hoja(titulo, volver = volver); val c = campos.map { (r, x) -> campo(col, r, x).apply { if (r.startsWith("CUI")) inputType = InputType.TYPE_CLASS_PHONE } }
        val error = k.texto("", 16f, 500, Paleta.rojo, 6); col.addView(error)
        fun seguir() {
            val t = c.map { it.text.toString().trim().take(max) }; val falta = c.filterIndexed { i, _ -> i !in opcionales }.firstOrNull { it.text.isBlank() }; val mal = if (falta == null) revisar(t) else null
            if (falta != null) { error.text = if (max > 24) "Completá los datos." else if (t.size > 1) "Completá los nombres." else "Completá este dato."; falta.requestFocus() } else if (mal != null) error.text = mal else guardar(t)
        }
        // «Siguiente» y «Listo» del teclado hacen lo mismo que tocar la pantalla.
        c.forEach { it.imeOptions = if (it === c.last()) EditorInfo.IME_ACTION_DONE else EditorInfo.IME_ACTION_NEXT }
        c.last().setOnEditorActionListener { _, que, _ -> if (que == EditorInfo.IME_ACTION_DONE) { seguir(); true } else false }
        col.addView(k.fila(k.boton("Volver", Estilo.TONAL) { volver() }, k.boton("Seguir") { seguir() }, arriba = 8))
    }

    fun nombres(r: Rol, previos: List<String> = emptyList(), atras: () -> Unit = { rol() }) {
        val yo = Datos.vinculos(a).firstOrNull()?.yo ?: ""; val otras = Datos.de(a, r).isNotEmpty(); val quien = if (r == Rol.ENVIA) "Nombre de quien te paga" else "Nombre de quien trabaja en tu casa"
        pedirTextos(if (yo.isEmpty()) "¿Cómo se llaman?" else if (r == Rol.ENVIA) (if (otras) "¿De quién es la otra casa?" else "¿De quién es la casa?") else if (otras) "¿Quién es la otra persona?" else "¿A quién le pagás?",
            if (yo.isEmpty()) listOf("Tu nombre" to (previos.getOrNull(0) ?: ""), quien to (previos.getOrNull(1) ?: "")) else listOf(quien to (previos.lastOrNull() ?: "")), atras, revisar = { t -> if (Datos.de(a, r).any { it.otro.equals(t.last(), true) }) "Ya tenés a ${t.last()}. Agregale algo que distinga, por ejemplo el apellido." else null }) { t ->
            val mio = if (yo.isEmpty()) t[0] else yo; val otro = t.last()
            if (r == Rol.ENVIA) { Datos.nuevo(a, r, mio, otro); a.pasos.abrir(true) } else vieneDeAntes(mio, otro) { nombres(r, t, atras) }
        }
    }

    /** Un familiar administra y acá solo se mira: alcanza con escanear su código. Con [de], se vuelve a vincular ese. */
    fun mirar(de: Vinculo? = null, error: String = "", volver: () -> Unit) {
        val quien = de?.socio ?: "quien lleva las cuentas"
        a.conCamara({
            val col = a.hoja("Escaneá el código de $quien", if (error.isEmpty()) "En su teléfono está en Ajustes, «Quién puede ver»." else "", volver)
            if (error.isNotEmpty()) col.addView(k.texto(error, 16f, 500, Paleta.rojo, 6))
            val esc = Escaner(a) { leidoFamilia(it, de, volver) }; col.addView(esc, k.elastico(12)); a.alSalir = { esc.soltar() }
            col.addView(k.boton("Volver", Estilo.TONAL) { volver() })
        }, { sinCamara(volver) { mirar(de, volver = volver) } })
    }
    /** Se leyó un código para mirar. Los nombres vienen adentro: no hay nada que escribir. */
    fun leidoFamilia(texto: String, de: Vinculo? = null, volver: () -> Unit = { a.inicio() }) {
        val x = bitacora.enlace.Pase.de(texto)
        if (x == null) {
            val i = bitacora.enlace.Invitacion.de(texto)
            mirar(de, if (i == null) "Ese código no es de esta app." else if (i.familia) "${i.nombre} tiene una versión anterior de la app. Que la actualice y muestre el código otra vez." else "Ese código es de quien trabaja o de quien paga para vincularse entre ellos. Hace falta el de «Quién puede ver».", volver); return
        }
        val miran = Datos.vinculos(a).filter { it.mira }; fun firma(m: Vinculo) = bitacora.enlace.Invitacion.de(m.nodo.estado.otro)?.firma
        // El mismo código otra vez, el que se estaba por vincular, o uno que quedó sin terminar: no se crea otro.
        val m = miran.find { firma(it)?.contentEquals(x.invitacion.firma) == true } ?: de?.takeIf { inicial(it.socio) == inicial(x.invitacion.nombre) } ?: miran.find { !it.nodo.vinculado && inicial(it.socio) == inicial(x.invitacion.nombre) }
            ?: Datos.nuevo(a, Rol.RECIBE, Datos.vinculos(a).firstOrNull()?.yo ?: x.para, x.invitacion.nombre, papel = MIRA)
        val mal = Pases.leido(a, m, x); if (mal != null) { mirar(de, mal, volver); return }
        Datos.elegir(a, m); a.aviso = ""; a.inicio()
    }
    private fun sinCamara(volver: () -> Unit, otra: () -> Unit) {
        val col = a.hoja("Hace falta la cámara", "Se usa solo para leer el código del otro teléfono. No guarda imágenes.", volver)
        a.pie(col, k.boton("Dar permiso") { otra() }, k.boton("Abrir los ajustes del teléfono", Estilo.TONAL) { a.ajustesDelTelefono() })
    }

    // Quien paga

    private fun vieneDeAntes(yo: String, otro: String, volver: () -> Unit) {
        val aca = { vieneDeAntes(yo, otro, volver) }; val col = a.hoja("¿Ya usabas la app con $otro en otro teléfono?", volver = volver)
        col.addView(k.boton("No, es la primera vez") { categoria(yo, otro, null, aca) }.apply { layoutParams = k.ancho(24) })
        col.addView(k.boton("Sí, cambié de teléfono", Estilo.TONAL) { Datos.nuevo(a, Rol.RECIBE, yo, otro); a.pasos.abrir(true) })
        col.addView(k.texto("Si cambiaste de teléfono, los valores y las horas vuelven desde el teléfono de $otro.", 15f, color = Paleta.suave, arriba = 12))
        a.pie(col)
    }

    /** Con [de], completa ese vínculo, que no tenía de dónde recuperar los valores; si no, crea uno. */
    fun categoria(yo: String, otro: String, de: Vinculo?, volver: () -> Unit) {
        val col = a.hoja("¿Qué trabajo hace $otro?", "Con esto se toma el valor hora de la escala oficial. Después lo cambiás cuando quieras.", volver)
        val aca = { categoria(yo, otro, de, volver) }; Categoria.values().forEachIndexed { i, c -> col.addView(k.boton(k.conDetalle(c.nombre, c.detalle)) { if (c == Categoria.CASEROS) ingreso(yo, otro, c, false, de, aca) else modalidad(yo, otro, c, de, aca) }.apply { if (i == 0) layoutParams = k.ancho(24) }) }
        a.pie(col)
    }
    private fun modalidad(yo: String, otro: String, c: Categoria, de: Vinculo?, volver: () -> Unit) {
        val aca = { modalidad(yo, otro, c, de, volver) }; val col = a.hoja("¿Vive en la casa?", volver = volver)
        col.addView(k.boton("No, vuelve a su casa\n(con retiro)") { ingreso(yo, otro, c, true, de, aca) }.apply { layoutParams = k.ancho(24) }); col.addView(k.boton("Sí, vive en la casa\n(sin retiro)") { ingreso(yo, otro, c, false, de, aca) }); a.pie(col)
    }
    private fun ingreso(yo: String, otro: String, c: Categoria, conRetiro: Boolean, de: Vinculo?, volver: () -> Unit) {
        val hoy = Reloj.hoy(); val col = a.hoja("¿Desde cuándo trabaja con vos?", "La fecha define la antigüedad: 1% por cada año cumplido.", volver)
        fun crear(f: String) {
            val casa = Casa.nueva(otro, yo, c, conRetiro, f, hoy, Escalas.MES_INICIAL, Escalas.INICIAL)
            if (de == null) Datos.nuevo(a, Rol.RECIBE, yo, otro, casa) else de.empezar(casa)
            a.pasos.abrir(true)
        }
        col.addView(k.boton("Elegir la fecha") { fecha(hoy, hoy) { crear(it) } }.apply { layoutParams = k.ancho(24) })
        col.addView(k.boton("Empieza ahora", Estilo.TONAL) { crear(hoy) }); a.pie(col)
    }
    fun fecha(inicial: String, maxima: String?, minima: String? = null, elegida: (String) -> Unit) {
        val i = LocalDate.parse(inicial); fun ms(f: String) = LocalDate.parse(f).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        DatePickerDialog(a, { _, y, m, d -> elegida(LocalDate.of(y, m + 1, d).toString()) }, i.year, i.monthValue - 1, i.dayOfMonth).apply { maxima?.let { datePicker.maxDate = ms(it) }; minima?.let { datePicker.minDate = ms(it) }; show(); a.alSalir = { dismiss() } }
    }

    // Buzón y vinculación

    fun buzon(luego: () -> Unit) {
        val v = a.v; val col = a.hoja("Cuando los teléfonos no están juntos")
        col.addView(k.texto("Los datos viajan cerrados con una clave que solo tienen tu teléfono y el de ${v.otro}. Si los teléfonos no están cerca, la app los deja en un buzón.", 16f))
        col.addView(k.tarjeta().apply { addView(k.texto(QUE_ES_EL_BUZON, 15f, arriba = 0)) })
        col.addView(k.texto("Lo podés cambiar después. Cada uno elige en su teléfono.", 15f, color = Paleta.suave))
        a.pie(col, k.boton("Usar el buzón") { v.nodo.buzonMio(true); luego() }, k.boton("Seguir sin buzón", Estilo.TONAL) { v.nodo.buzonMio(false); luego() }, volver = false)
    }

    /** Quien paga escanea primero y después muestra el suyo; quien trabaja, al revés. Es una sola vez, en persona. */
    fun vincular(volver: () -> Unit = { a.pasos.abrir() }) { salida = volver; if (quien.rol == Rol.ENVIA) mostrar() else escanear() }
    private val quien: Vinculo get() = a.v
    private var salida: () -> Unit = { a.inicio() }
    /** Quien paga ya escaneó, pero el otro teléfono todavía no leyó el suyo: se sigue desde ahí. */
    fun terminar() { salida = { a.pasos.abrir() }; mostrar() }

    private fun mostrar() {
        val v = quien; val t = v.rol == Rol.ENVIA
        val col = a.hoja(if (t) "Mostrale este código a ${v.socio}" else "Ahora mostrale este a ${v.socio}", if (t) "Paso 1 de 2. Que toque «Vincular ahora» en su teléfono y apunte la cámara acá." else "Paso 2 de 2. Que toque «Ya lo escaneó» en su teléfono y apunte la cámara acá.") { if (t) salida() else escanear() }
        col.addView(Codigos.vista(a, listOf(v.nodo.invitacion(v.yo).texto())), k.elastico(12))
        a.brillo(true); a.alSalir = { a.brillo(false) }
        col.addView(k.boton("Ya lo escaneó") { if (t) escanear() else unidos() }); col.addView(k.boton("Volver", Estilo.TONAL) { a.atras!!() })
    }

    private fun escanear(error: String = "") {
        val v = quien; val t = v.rol == Rol.ENVIA
        a.conCamara({
            val col = a.hoja("Escaneá el código del teléfono de ${v.socio}", if (error.isEmpty() && !t) "Paso 1 de 2. Que toque «Vincular ahora» en su teléfono: aparece el código." else if (error.isEmpty()) "Paso 2 de 2. Ya casi está." else "") { if (t) mostrar() else salida() }
            if (error.isNotEmpty()) col.addView(k.texto(error, 16f, 500, Paleta.rojo, 6))
            val esc = Escaner(a) { leido(it) }; col.addView(esc, k.elastico(12)); a.alSalir = { esc.soltar() }
            col.addView(k.boton("Volver", Estilo.TONAL) { a.atras!!() })
        }, { sinCamara({ salida() }) { escanear() } })
    }

    /** Se leyó un código con la cámara. */
    fun leido(texto: String, seguro: Boolean = false) {
        val v = quien; val i = bitacora.enlace.Invitacion.de(texto)
        if (bitacora.enlace.Pase.de(texto) != null) { escanear("Ese código es para que un familiar mire. Acá hace falta el de ${v.socio}."); return }
        // Con varias casas o personas es fácil escanear el código de otra: sus horas se mezclarían.
        if (i != null && i.rol != v.rol) {
            Datos.todos(a).filter { it.rol == v.rol && !it.familia }.find { it !== v && bitacora.enlace.Invitacion.de(it.nodo.estado.otro)?.firma?.contentEquals(i.firma) == true }?.let { escanear("Ese código ya está vinculado con ${it.titulo}."); return }
            if (!seguro && inicial(i.nombre) != inicial(v.socio)) {
                val col = a.hoja("¿Es el teléfono de ${v.socio}?", "El código dice «${i.nombre}». Si es de otra persona, no lo vincules acá: agregala aparte.") { escanear() }
                a.pie(col, k.boton("Sí, es de ${v.socio}") { leido(texto, true) }, k.boton("No, escanear otro", Estilo.TONAL) { escanear() }, volver = false); return
            }
        }
        val error = v.nodo.vincular(texto, v.yo)
        if (error != null) { escanear(error); return }
        // Dos casas de gente que se llama igual: queda el nombre que se escribió acá, que las distingue.
        if (v.rol == Rol.ENVIA && i != null && v.apodo.isEmpty() && Datos.de(a, v.rol).any { it !== v && inicial(it.otro) == inicial(i.nombre) }) v.apodo = "Casa de ${v.otro}"
        if (v.casa == null && i != null) v.otro = i.nombre
        if (v.rol == Rol.RECIBE) { v.p.edit().putBoolean("aMedias", true).apply(); mostrar() } else unidos()
    }

    /** «Ana», «ana maría» y «Aná» son la misma. */
    private fun inicial(s: String) = java.text.Normalizer.normalize(s.trim().substringBefore(' ').lowercase(), java.text.Normalizer.Form.NFD).filter { it.isLetterOrDigit() }

    private fun unidos() {
        val v = quien; v.p.edit().remove("aMedias").apply()
        val col = a.hoja("Listo, ya están vinculados", if (v.rol == Rol.ENVIA) "Lo que anotes le llega solo a ${v.otro}." else "${v.otro} anota sus horas y te llegan solas. Las horas las cambia ${v.otro}; vos podés preguntar y ajustar los valores.")
        val fondo = android.os.Build.VERSION.SDK_INT in 29..30 && v.rol == Rol.RECIBE
        if (Permisos.faltan(a).isNotEmpty() || Permisos.faltaFondo(a)) col.addView(k.tarjeta().apply {
            layoutParams = k.ancho(24); addView(k.texto("Un último paso", 17f, 600, arriba = 0))
            addView(k.texto(when {
                android.os.Build.VERSION.SDK_INT >= 31 -> "El teléfono va a pedir «Dispositivos cercanos» y «Notificaciones». Con eso los dos se encuentran cuando están en la casa."
                fondo -> "El teléfono va a pedir la ubicación, y después «Permitir todo el tiempo». En este Android hace falta para usar el Bluetooth. La app no usa tu ubicación."
                else -> "El teléfono va a pedir la ubicación. En este Android hace falta para usar el Bluetooth. La app no usa tu ubicación."
            }, 16f, color = Paleta.suave, arriba = 8))
        })
        a.pie(col, k.boton("Seguir") { a.permisos { a.pasos.abrir() }; Sincro.ahora(a) }, volver = false)
    }

    // Pasar los datos con la cámara, sin ninguna conexión

    fun conCodigo(volver: () -> Unit = { a.inicio() }) {
        val v = a.v; val col = a.hoja("Pasar con un código", "Sirve sin internet ni Bluetooth, con los dos teléfonos juntos. Uno muestra y el otro escanea.", volver)
        col.addView(k.boton("Mostrar el mío") {
            val c = a.hoja("Que ${v.otro} lo escanee", "El código va cambiando: hay que dejar la cámara quieta hasta que avise.") { conCodigo(volver) }
            c.addView(Codigos.vista(a, bitacora.enlace.Cuadros.partir(v.nodo.llaves!!.cifrar("paquete", Sincro.mensaje(a, v)))), k.elastico(12)); a.brillo(true); val para = a.alSalir; a.alSalir = { a.brillo(false); para?.invoke() }
            c.addView(k.boton("Volver", Estilo.TONAL) { conCodigo(volver) })
        }.apply { layoutParams = k.ancho(24) })
        col.addView(k.boton("Escanear el de ${v.otro}") {
            a.conCamara({
                val c = a.hoja("Apuntá al código de ${v.otro}") { conCodigo(volver) }; val junta = bitacora.enlace.Cuadros.Junta(); val cuanto = k.texto("Buscando el código…", 16f, 500); c.addView(cuanto)
                lateinit var esc: Escaner
                esc = Escaner(a, seguido = true) { t ->
                    val b = junta.sumar(t); val (x, n) = junta.progreso; if (n > 0) cuanto.text = "Van $x de $n partes."
                    if (b != null) { val claro = v.nodo.llaves?.abrir("paquete", b); if (claro == null) cuanto.text = "Ese código no es del teléfono de ${v.otro}." else { Sincro.llego(a, v, claro, "un código en pantalla"); a.listo(if (v.nodo.estado.pide) "Falta un paso: mostrá tu código, que ${v.otro} lo escanee, y después escaneá el suyo otra vez." else "Listo: llegó lo de ${v.otro}.") } }
                }
                c.addView(esc, k.elastico(12)); a.alSalir = { esc.soltar() }; c.addView(k.boton("Volver", Estilo.TONAL) { conCodigo(volver) })
            }, {
                val c = a.hoja("Hace falta la cámara", "Se usa solo para leer el código del otro teléfono. No guarda imágenes.") { conCodigo(volver) }
                a.pie(c, k.boton("Abrir los ajustes del teléfono") { a.ajustesDelTelefono() })
            })
        })
        a.pie(col)
    }
}
