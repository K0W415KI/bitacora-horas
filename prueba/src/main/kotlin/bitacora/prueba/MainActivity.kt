package bitacora.prueba

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.FrameLayout
import android.widget.TextView
import bitacora.nucleo.Resumen
import bitacora.nucleo.Rol
import bitacora.nucleo.Vinculo
import bitacora.ui.Estilo
import bitacora.ui.Kit
import bitacora.ui.Paleta
import bitacora.ui.PuertaView
import kotlin.concurrent.thread

/**
 * La app de la prueba. Regla de diseño: ninguna pantalla tiene scroll. La principal muestra lo de
 * todos los días; las otras pruebas y el resumen van en hojas aparte, que siempre tienen «Volver».
 */
class MainActivity : Activity() {
    private val h = Handler(Looper.getMainLooper())
    private var refrescar: (() -> Unit)? = null
    private var mensaje = ""
    /** Qué hoja está abierta: "" es la pantalla principal. Sirve para volver a pintarla tras un permiso o un diálogo. */
    private var hoja = ""
    private val tic = object : Runnable { override fun run() { refrescar?.invoke(); h.postDelayed(this, 4_000) } }

    private val suave: Int get() = Paleta.suave
    /** Cómo quedó dibujada la puerta la última vez, para animar desde ahí. */
    private var puerta = -1f
    private var pintadoTrabajando: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); mostrar() }

    override fun onResume() {
        super.onResume()
        Estado.enPantalla = true
        h.removeCallbacks(tic); h.post(tic)
        prepararRecepcion()
    }

    override fun onPause() { super.onPause(); Estado.enPantalla = false; h.removeCallbacks(tic) }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        prepararRecepcion(); refrescar?.invoke()
    }

    /** En el teléfono que recibe, deja andando la búsqueda y la tarea de cada 15 minutos. */
    private fun prepararRecepcion() {
        if (Estado.rol(this) != Rol.RECIBE || Estado.buzon(this) == null) return
        val ap = applicationContext
        thread(name = "preparar") { try { Escaneo.armar(ap); Tarea.programar(ap) } catch (e: RuntimeException) { } }
    }

    private fun mostrar() {
        refrescar = null
        val rol = Estado.rol(this)
        when {
            rol == null -> elegirPapel()
            Estado.buzon(this) == null -> preguntarBuzon()
            hoja == "pruebas" -> otrasPruebas(rol)
            hoja == "resumen" -> resumen(rol)
            rol == Rol.ENVIA -> principalEnvia()
            else -> principalRecibe()
        }
    }

    // Piezas de pantalla: las mismas de la app, del módulo :ui.

    private val k by lazy { Kit(this) }
    private fun columna(): LinearLayout = k.pantalla()
    private fun texto(s: String, sp: Float = 16f, negrita: Boolean = false, color: Int = Paleta.tinta, arriba: Int = 8): TextView = k.texto(s, sp, if (negrita) 600 else 400, color, arriba)
    private fun textoElastico(sp: Float = 16f): TextView = k.textoElastico(sp)
    private fun TextView.ajustar(s: String) = k.ajustar(this, s)
    private fun titulo(s: String): TextView = k.titulo(s)
    private fun boton(s: String, principal: Boolean = true, alTocar: () -> Unit): Button = k.boton(s, if (principal) Estilo.PRINCIPAL else Estilo.TONAL, alTocar)
    private fun fila(vararg piezas: View): LinearLayout = k.fila(*piezas)
    private fun elastico(arriba: Int = 0) = k.elastico(arriba)
    private fun ancho(arriba: Int = 10) = k.ancho(arriba)
    private fun dp(n: Int) = k.dp(n)

    private fun ir(a: String) { hoja = a; mensaje = ""; mostrar() }

    // Primer uso

    private fun elegirPapel() {
        val col = columna()
        col.addView(titulo("Prueba de conexión"))
        col.addView(texto("Esta app sirve solo para probar si dos teléfonos se pueden pasar datos solos. Usa datos inventados: no guarda horas, nombres ni montos de nadie."))
        col.addView(View(this), elastico())
        col.addView(texto("¿Qué hace este teléfono?", 19f, true, arriba = 0))
        col.addView(boton("Este teléfono envía\n(el de quien trabaja)") {
            Estado.vincular(this, Rol.ENVIA, Vinculo.nuevoCodigo()); mostrar()
        })
        col.addView(boton("Este teléfono recibe\n(el de quien paga)") { pedirCodigo() })
    }

    /** Corta y arriba, para que entre completa por encima del teclado. */
    private fun pedirCodigo() {
        val col = columna()
        col.addView(titulo("Escribí el código"))
        col.addView(texto("Son los 16 números que muestra el otro teléfono.", 16f, arriba = 4))
        val campo = EditText(this).apply { inputType = InputType.TYPE_CLASS_PHONE; textSize = 24f; hint = "0000 0000 0000 0000"; setSingleLine(); layoutParams = ancho(4) }
        val error = texto("", 16f, true, Color.parseColor("#A3210B"), 0)
        col.addView(campo); col.addView(error)
        col.addView(fila(boton("Seguir") {
            if (Vinculo.valido(campo.text.toString())) { Estado.vincular(this, Rol.RECIBE, campo.text.toString()); mostrar() }
            else error.text = "Ese código no es. Revisá los 16 números."
        }, boton("Volver", false) { mostrar() }))
    }

    private fun preguntarBuzon() {
        val col = columna()
        col.addView(titulo("Cuando los teléfonos no están juntos"))
        col.addView(texto("Los datos viajan por internet, cerrados con una clave que solo tienen estos dos teléfonos. Si no se pueden conectar directo, la app los deja en un buzón.", 16f))
        col.addView(k.tarjeta().apply { addView(texto(QUE_ES_EL_BUZON, 15f, arriba = 0)) })
        col.addView(texto("En esta prueba viajan datos inventados. Lo podés cambiar después; cada uno elige en su teléfono.", 16f, false, suave))
        col.addView(View(this), elastico())
        col.addView(boton("Usar el buzón") { Estado.buzon(this, true); mostrar(); prepararRecepcion() })
        col.addView(boton("Seguir sin buzón", false) { Estado.buzon(this, false); mostrar(); prepararRecepcion() })
    }

    // Teléfono que envía

    private fun principalEnvia() {
        val trabajando = Estado.trabajando(this); pintadoTrabajando = trabajando
        val pared = if (trabajando) Paleta.profundo else Paleta.salmon; val sobre = if (trabajando) Color.WHITE else Paleta.sobreSalmon
        val col = k.pantalla(arriba = pared, abajo = Paleta.fondo, relleno = false).apply { setBackgroundColor(pared) }
        fun conMargen(v: View): View = v.apply { (layoutParams as LinearLayout.LayoutParams).apply { leftMargin = k.dp(20); rightMargin = k.dp(20) } }
        val arriba = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, k.dp(14), 0, k.dp(16)) }
        arriba.addView(k.texto("Teléfono que envía", 22f, 600, sobre, 0).apply { gravity = Gravity.CENTER })
        arriba.addView(k.texto("Código para el otro teléfono", 14f, 400, sobre, 6).apply { gravity = Gravity.CENTER; alpha = 0.85f })
        arriba.addView(k.texto(Vinculo.legible(Estado.codigo(this) ?: ""), 20f, 600, sobre, 2).apply { gravity = Gravity.CENTER; letterSpacing = 0.04f })
        val rotulo = if (trabajando) "Me voy" else "Llegué"
        arriba.addView(PuertaView(this).apply {
            apertura = if (puerta < 0f) (if (trabajando) 1f else 0f) else puerta
            abrir(trabajando, Kit.animaciones); puerta = if (trabajando) 1f else 0f
            contentDescription = rotulo; setOnClickListener { k.vibrar(it); tocarPuerta() }
        }, k.elastico())
        arriba.addView(conMargen(k.boton(rotulo) { tocarPuerta() }.apply {
            textSize = 30f; typeface = k.letra(700); minHeight = k.dp(72); minimumHeight = k.dp(72); layoutParams = k.ancho(0)
            setTextColor(if (trabajando) Paleta.profundo else Color.WHITE)
            background = k.fondo(if (trabajando) Color.WHITE else Paleta.petroleoFijo, 24, onda = if (trabajando) 0x33000000 else 0x55FFFFFF)
            setOnClickListener { k.vibrar(it); tocarPuerta() }
        }))
        col.addView(arriba, k.elastico())

        val base = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(k.dp(20), k.dp(16), k.dp(20), k.dp(14))
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Paleta.fondo); val r = k.dpf(26f); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
        }
        val estado = texto("", 15f, arriba = 0).apply { maxLines = 4; ellipsize = TextUtils.TruncateAt.END }
        val permisos = boton("Dar los permisos que faltan") { pedirPermisos(Rol.ENVIA) }
        base.addView(estado); base.addView(permisos)
        base.addView(fila(boton("Otras pruebas", false) { ir("pruebas") }, boton("Resumen", false) { ir("resumen") }))
        col.addView(base)

        refrescar = {
            if (Estado.trabajando(this) != pintadoTrabajando) mostrar() // cambió de afuera a adentro: se vuelve a dibujar con la otra pared
            else {
                val faltan = Permisos.faltan(this, Rol.ENVIA)
                permisos.visibility = if (faltan.isEmpty()) View.GONE else View.VISIBLE
                // Lo más urgente primero: si no entra todo, lo que se corta es lo último.
                estado.text = listOfNotNull(
                    mensaje.ifEmpty { null },
                    if (faltan.isNotEmpty()) "Faltan permisos: sin ellos el otro teléfono no puede encontrar a este." else null,
                    if (!bluetoothPrendido()) "El Bluetooth está apagado. Prendelo para la prueba." else null,
                    if (trabajando) "Llegaste a las ${Estado.hora(Estado.llegada(this))}. Jornada ${Estado.jornada(this)}. Podés cerrar la app y apagar la pantalla: el aviso «Estás trabajando» sigue."
                    else if (Estado.jornada(this) == 0) "Tocá «Llegué» cuando empiece la jornada de prueba." else "Jornadas hechas: ${Estado.jornada(this)}.",
                    Estado.ultimoAcuse(this).takeIf { it > 0 }?.let { "El otro teléfono confirmó por última vez el ${Estado.diaHora(it)}." },
                ).joinToString("\n")
                mantenerPantalla()
            }
        }
        refrescar?.invoke()
    }

    private fun tocarPuerta() {
        mensaje = ""
        if (Estado.trabajando(this)) { Jornada.mandar(this, Jornada.ME_VOY); mensaje = "Anotamos tu salida. El aviso sigue unos 5 minutos más, mientras se terminan de pasar los datos." }
        else if (!Permisos.bluetooth(this, Rol.ENVIA)) { pedirPermisos(Rol.ENVIA); mensaje = "Primero hay que dar el permiso de «Dispositivos cercanos». Después tocá «Llegué» otra vez." }
        else if (Estado.midiendoSin(this)) mensaje = "Primero terminá la medición de batería sin el aviso, en «Otras pruebas»."
        else Jornada.mandar(this, Jornada.LLEGUE)
        h.postDelayed({ refrescar?.invoke() }, 400)
    }

    private fun probarBuzon() {
        if (Estado.buzon(this) != true) { mensaje = "El buzón está apagado en este teléfono. Encendelo para probarlo."; refrescar?.invoke(); return }
        if (Lote.corriendo) return
        AlertDialog.Builder(this).setTitle("Probar el buzón")
            .setMessage("Apagá el otro teléfono antes de empezar y dejalo apagado toda la noche. Este va a dejar 20 envíos en el buzón; tarda cerca de un minuto. Mañana, prendé el otro y abrí la app.")
            .setPositiveButton("Empezar") { _, _ -> Lote.empezar(this); refrescar?.invoke() }.setNegativeButton("Ahora no", null).show()
    }

    private fun medirSinAviso() {
        mensaje = ""
        if (Estado.trabajando(this)) mensaje = "La medición sin el aviso se hace un día sin tocar «Llegué»."
        else if (Estado.midiendoSin(this)) { Estado.medirBateria(this, "sin", "termina"); Estado.midiendoSin(this, false); mensaje = "Medición terminada. Está en el resumen." }
        else { Estado.medirBateria(this, "sin", "empieza"); Estado.midiendoSin(this, true); mensaje = "Medición empezada. Usá el teléfono como siempre, sin cargarlo, y tocá «Terminar» después de unas horas." }
        refrescar?.invoke()
    }

    // Teléfono que recibe

    private fun principalRecibe() {
        val col = columna()
        col.addView(titulo("Teléfono que recibe"))
        col.addView(texto("No hace falta dejar la app abierta. Cerrala y apagá la pantalla: de eso se trata la prueba.", 15f, false, suave, 6))
        fun caja(rotulo: String): TextView {
            val t = texto("", 16f, arriba = 6).apply { maxLines = 3; ellipsize = TextUtils.TruncateAt.END }
            col.addView(k.tarjeta().apply { layoutParams = k.ancho(12); addView(k.texto(rotulo, 13f, 600, Paleta.petroleo, 0).apply { letterSpacing = 0.03f }); addView(t) })
            return t
        }
        val busqueda = caja("BÚSQUEDA POR BLUETOOTH"); val ultimo = caja("ÚLTIMO DATO RECIBIDO")
        val estado = textoElastico(15f)
        val permisos = boton("Dar los permisos que faltan") { pedirPermisos(Rol.RECIBE) }
        col.addView(estado); col.addView(permisos)
        col.addView(fila(boton("Otras pruebas", false) { ir("pruebas") }, boton("Resumen", false) { ir("resumen") }))

        refrescar = {
            val faltan = Permisos.faltan(this, Rol.RECIBE); val fondo = Permisos.faltaFondo(this, Rol.RECIBE)
            permisos.visibility = if (faltan.isEmpty() && !fondo) View.GONE else View.VISIBLE
            busqueda.text = Escaneo.estado.ifEmpty { "Preparando la búsqueda…" }
            ultimo.text = if (Estado.ultimo(this) > 0) "${Estado.diaHora(Estado.ultimo(this))}, ${Estado.ultimoTexto(this)}." else "Todavía no llegó ningún dato del otro teléfono."
            estado.ajustar(listOfNotNull(
                mensaje.ifEmpty { null },
                if (faltan.isEmpty() && fondo) "Falta un paso: en el permiso de ubicación elegí «Permitir todo el tiempo». En este Android, sin eso no se puede buscar con la app cerrada. La app no usa la ubicación." else null,
                if (Build.VERSION.SDK_INT <= 30) "En este Android también tiene que estar prendida la ubicación del teléfono." else null,
            ).joinToString("\n\n"))
            mantenerPantalla()
        }
        refrescar?.invoke()
    }

    private fun leerBuzon() {
        if (Estado.buzon(this) != true) { mensaje = "El buzón está apagado en este teléfono."; refrescar?.invoke(); return }
        mensaje = "Leyendo el buzón…"; refrescar?.invoke()
        val ap = applicationContext
        thread(name = "leer") {
            val r = try { Buzones.leer(ap) } catch (e: RuntimeException) { "No se pudo leer el buzón." }
            h.post { mensaje = r; refrescar?.invoke() }
        }
    }

    private fun cambiarVariante() {
        Estado.variante(this, 1 - Estado.variante(this))
        Estado.avisar(this, "Cambió la búsqueda por Bluetooth: ${Estado.varianteNombre(this)}")
        val ap = applicationContext
        thread(name = "variante") { try { Escaneo.armar(ap, forzar = true) } catch (e: RuntimeException) { }; h.post { refrescar?.invoke() } }
    }

    // Hojas, comunes a los dos

    /** Las pruebas que se hacen de vez en cuando. */
    private fun otrasPruebas(rol: Rol) {
        val col = columna()
        col.addView(titulo("Otras pruebas"))
        val estado = textoElastico()
        col.addView(estado)
        val directa = boton("", false) { probarDirecto() }
        val buzon = boton("", false) { cambiarBuzon() }
        var bateria: Button? = null; var variante: Button? = null
        if (rol == Rol.ENVIA) {
            col.addView(boton("Probar el buzón: dejar 20 envíos", false) { probarBuzon() })
            col.addView(directa)
            bateria = boton("", false) { medirSinAviso() }.also { col.addView(it) }
        } else {
            col.addView(directa)
            col.addView(boton("Leer el buzón ahora", false) { leerBuzon() })
            variante = boton("", false) { cambiarVariante() }.also { col.addView(it) }
        }
        col.addView(buzon)
        col.addView(fila(boton("Empezar de nuevo", false) { confirmarBorrado() }, boton("Volver") { ir("") }))
        refrescar = {
            estado.ajustar(listOf(mensaje, Lote.estado, Directa.estado).filter { it.isNotEmpty() }.joinToString("\n"))
            directa.text = if (Directa.corriendo) "Cancelar la prueba de internet directo" else "Probar internet directo"
            bateria?.text = if (Estado.midiendoSin(this)) "Terminar la medición de batería" else "Medir la batería sin el aviso"
            variante?.text = if (Estado.variante(this) == 1) "Búsqueda Bluetooth: por tandas. Cambiar" else "Búsqueda Bluetooth: normal. Cambiar"
            buzon.text = if (Estado.buzon(this) == true) "Apagar el buzón en este teléfono" else "Encender el buzón en este teléfono"
            mantenerPantalla()
        }
        refrescar?.invoke()
    }

    private fun marca(bien: Boolean?): TextView = when (bien) {
        true -> k.etiqueta("Bien", Paleta.verde, Paleta.verdeSuave); false -> k.etiqueta("No alcanza", Paleta.rojo, Paleta.rojoSuave); null -> k.etiqueta("Falta", Paleta.suave, Paleta.tonal)
    }

    /** Un renglón por camino, con su resultado. Tocarlo muestra el detalle. */
    private fun resumen(rol: Rol) {
        refrescar = null
        val col = columna()
        col.addView(titulo("Resumen"))
        val l = Estado.registro(this).leer()
        col.addView(texto("Tocá un renglón para ver el detalle.", 15f, false, suave, 6))
        Resumen.hacer(l, rol, jornadas(rol)).take(7).forEachIndexed { i, r ->
            col.addView(k.renglon(marca(r.bien), r.titulo, "›") { detalle(r.titulo, r.bien, r.texto) }.apply { if (i == 0) layoutParams = k.ancho(10); contentDescription = r.titulo })
        }
        col.addView(View(this), elastico())
        col.addView(fila(boton("Lo último", false) { ultimo() }, boton("Compartir", false) { compartir() }))
        col.addView(boton("Volver") { ir("") })
    }

    private fun detalle(nombre: String, bien: Boolean?, cuerpo: String) {
        refrescar = null
        val col = columna()
        col.addView(titulo(nombre)); col.addView(marca(bien).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = k.dp(10) })
        col.addView(textoElastico(17f).apply { ajustar(cuerpo) })
        col.addView(boton("Volver") { mostrar() })
    }

    private fun ultimo() {
        refrescar = null
        val col = columna()
        col.addView(titulo("Lo último que pasó"))
        val l = Estado.registro(this).leer().takeLast(6).reversed()
        if (l.isEmpty()) col.addView(texto("Todavía no pasó nada."))
        l.forEach { col.addView(texto(Resumen.renglon(it), 15f, false, suave).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }) }
        col.addView(texto("El detalle completo va en «Compartir».", 15f))
        col.addView(View(this), elastico())
        col.addView(boton("Volver") { mostrar() })
    }

    private fun bluetoothPrendido(): Boolean = try { getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true } catch (e: SecurityException) { true }

    private fun pedirPermisos(rol: Rol) {
        val faltan = Permisos.faltan(this, rol)
        if (faltan.isNotEmpty()) requestPermissions(faltan.toTypedArray(), 1)
        else if (Permisos.faltaFondo(this, rol)) requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), 2)
    }

    private fun probarDirecto() {
        mensaje = ""
        if (Directa.corriendo) { Directa.cancelar(); return }
        if (Estado.buzon(this) != true) { mensaje = "Esta prueba necesita el buzón para coordinar los dos teléfonos, y en este está apagado."; refrescar?.invoke(); return }
        AlertDialog.Builder(this).setTitle("Probar internet directo")
            .setMessage("Hace falta que los dos teléfonos tengan la app abierta. Tocá «Empezar» acá y, antes de un minuto, lo mismo en el otro. Son 20 intentos y tarda unos 10 minutos. Hacela una vez con los dos en datos móviles, y otra con uno en datos y el otro en WiFi.")
            .setPositiveButton("Empezar") { _, _ -> Directa.empezar(this); refrescar?.invoke() }.setNegativeButton("Ahora no", null).show()
    }

    private fun cambiarBuzon() {
        if (Estado.buzon(this) == true) { Estado.buzon(this, false); Estado.avisar(this, "Se apagó el buzón en este teléfono"); refrescar?.invoke(); return }
        AlertDialog.Builder(this).setTitle("Encender el buzón").setMessage(QUE_ES_EL_BUZON)
            .setPositiveButton("Usar el buzón") { _, _ -> Estado.buzon(this, true); Estado.avisar(this, "Se encendió el buzón en este teléfono"); refrescar?.invoke() }
            .setNegativeButton("Ahora no", null).show()
    }

    /** Las pruebas largas necesitan la app a la vista: mientras corren, la pantalla no se apaga. */
    private fun mantenerPantalla() {
        if (Lote.corriendo || Directa.corriendo) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun jornadas(rol: Rol): Int = if (rol == Rol.ENVIA) Estado.jornada(this) else Estado.jornadas(this)

    private fun compartir() {
        val rol = Estado.rol(this) ?: return
        val equipo = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}"
        val t = Resumen.texto(Estado.registro(this).leer(), rol, jornadas(rol), equipo)
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "Compartir el resumen"))
    }

    private fun confirmarBorrado() {
        AlertDialog.Builder(this).setTitle("¿Empezar de nuevo?")
            .setMessage("Se borran el código y todo lo anotado en este teléfono. Si querés guardar el resumen, compartilo antes. En el otro teléfono también hay que empezar de nuevo.")
            .setPositiveButton("Borrar todo") { _, _ ->
                Directa.cancelar()
                stopService(Intent(this, Jornada::class.java))
                val ap = applicationContext
                thread(name = "borrar") {
                    try { Escaneo.olvidar(ap); Tarea.cancelar(ap) } catch (e: RuntimeException) { }
                    Estado.borrarTodo(ap); Escaneo.estado = ""; Lote.estado = ""; Directa.estado = ""
                    h.post { mensaje = ""; hoja = ""; mostrar() }
                }
            }.setNegativeButton("No", null).show()
    }
}
