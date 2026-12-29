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
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import bitacora.nucleo.Resumen
import bitacora.nucleo.Rol
import bitacora.nucleo.Vinculo
import kotlin.concurrent.thread

/** Única pantalla de la prueba. Sin diseño terminado: letras grandes, botones grandes y el resumen. */
class MainActivity : Activity() {
    private val h = Handler(Looper.getMainLooper())
    private var refrescar: (() -> Unit)? = null
    private var mensaje = ""
    private val tic = object : Runnable { override fun run() { refrescar?.invoke(); h.postDelayed(this, 4_000) } }

    private val petroleo = Color.parseColor("#0B4F56")
    private val profundo = Color.parseColor("#0B3F45")
    private val salmon = Color.parseColor("#F7BDA9")
    private val tinta = Color.parseColor("#10302F")
    private val suave = Color.parseColor("#3F5856")
    private val panel = Color.parseColor("#EEF5F4")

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
            rol == Rol.ENVIA -> principalEnvia()
            else -> principalRecibe()
        }
    }

    // Piezas de pantalla

    private fun dp(n: Int): Int = (n * resources.displayMetrics.density).toInt()

    private fun columna(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(18), dp(18), dp(32)) }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; setBackgroundColor(Color.WHITE); addView(col) })
        return col
    }

    private fun texto(s: String, sp: Float = 18f, negrita: Boolean = false, color: Int = tinta): TextView = TextView(this).apply {
        text = s; textSize = sp; setTextColor(color); setLineSpacing(0f, 1.15f)
        if (negrita) setTypeface(typeface, Typeface.BOLD)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
    }

    private fun titulo(s: String): TextView = texto(s, 26f, true)
    private fun subtitulo(s: String): TextView = texto(s, 21f, true).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(28) }

    private fun pintar(b: Button, fondo: Int, letra: Int, borde: Boolean = false) {
        b.setTextColor(letra)
        b.background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(fondo); if (borde) setStroke(dp(2), petroleo) }
    }

    private fun boton(s: String, principal: Boolean = true, alTocar: () -> Unit): Button = Button(this).apply {
        text = s; textSize = 18f; isAllCaps = false; minHeight = dp(56); setPadding(dp(14), dp(10), dp(14), dp(10)); stateListAnimator = null
        pintar(this, if (principal) petroleo else Color.WHITE, if (principal) Color.WHITE else petroleo, !principal)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) }
        setOnClickListener { alTocar() }
    }

    private fun caja(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(6), dp(14), dp(14))
        background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(panel) }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) }
    }

    // Primer uso

    private fun elegirPapel() {
        val col = columna()
        col.addView(titulo("Prueba de conexión"))
        col.addView(texto("Esta app sirve solo para probar si dos teléfonos se pueden pasar datos solos. Usa datos inventados: no guarda horas, nombres ni montos de nadie."))
        col.addView(subtitulo("¿Qué hace este teléfono?"))
        col.addView(boton("Este teléfono envía\n(el de quien trabaja)") {
            Estado.vincular(this, Rol.ENVIA, Vinculo.nuevoCodigo()); mostrar()
        })
        col.addView(boton("Este teléfono recibe\n(el de quien paga)") { pedirCodigo() })
    }

    private fun pedirCodigo() {
        val col = columna()
        col.addView(titulo("Escribí el código"))
        col.addView(texto("Son los 16 números que muestra el otro teléfono, el que envía. Los espacios no importan."))
        val campo = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_PHONE; textSize = 26f; hint = "0000 0000 0000 0000"
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) }
        }
        val error = texto("", 18f, true, Color.parseColor("#A3210B"))
        col.addView(campo); col.addView(error)
        col.addView(boton("Seguir") {
            if (Vinculo.valido(campo.text.toString())) { Estado.vincular(this, Rol.RECIBE, campo.text.toString()); mostrar() }
            else error.text = "Ese código no es. Revisá los 16 números y probá de nuevo."
        })
        col.addView(boton("Volver", false) { mostrar() })
    }

    private fun preguntarBuzon() {
        val col = columna()
        col.addView(titulo("Cuando los teléfonos no están juntos"))
        col.addView(texto("Los datos viajan por internet, cerrados con una clave que solo tienen estos dos teléfonos. Si no se pueden conectar directo, la app los deja en un buzón."))
        col.addView(texto(QUE_ES_EL_BUZON))
        col.addView(texto("En esta prueba, lo que viaja son datos inventados."))
        col.addView(boton("Usar el buzón") { Estado.buzon(this, true); mostrar(); prepararRecepcion() })
        col.addView(boton("Seguir sin buzón", false) { Estado.buzon(this, false); mostrar(); prepararRecepcion() })
        col.addView(texto("Lo podés cambiar después. Cada uno elige en su teléfono.", 16f, false, suave))
    }

    // Teléfono que envía

    private fun principalEnvia() {
        val col = columna()
        col.addView(titulo("Teléfono que envía"))
        col.addView(texto("Código para escribir en el otro teléfono:", 16f, false, suave))
        col.addView(texto(Vinculo.legible(Estado.codigo(this) ?: ""), 26f, true))

        val puerta = boton("") { tocarPuerta() }.apply { textSize = 32f; minHeight = dp(130); setTypeface(typeface, Typeface.BOLD) }
        val estado = texto("")
        val permisos = boton("Dar los permisos que faltan") { pedirPermisos(Rol.ENVIA) }
        col.addView(puerta); col.addView(estado); col.addView(permisos)

        col.addView(subtitulo("Otras pruebas"))
        val pruebas = texto("", 17f, true)
        val lote = boton("Probar el buzón: dejar 20 envíos", false) { probarBuzon() }
        val directa = boton("", false) { probarDirecto() }
        val bateria = boton("", false) { medirSinAviso() }
        val buzon = boton("", false) { cambiarBuzon() }
        col.addView(pruebas); col.addView(lote); col.addView(directa); col.addView(bateria); col.addView(buzon)

        val resumen = caja()
        col.addView(subtitulo("Resumen")); col.addView(resumen)
        col.addView(boton("Compartir el resumen", false) { compartir() })
        col.addView(boton("Empezar de nuevo", false) { confirmarBorrado() })

        refrescar = {
            val trabajando = Estado.trabajando(this)
            puerta.text = if (trabajando) "Me voy" else "Llegué"
            pintar(puerta, if (trabajando) profundo else salmon, if (trabajando) Color.WHITE else Color.parseColor("#3A150B"))
            val faltan = Permisos.faltan(this, Rol.ENVIA)
            permisos.visibility = if (faltan.isEmpty()) View.GONE else View.VISIBLE
            estado.text = listOfNotNull(
                if (trabajando) "Llegaste a las ${Estado.hora(Estado.llegada(this))}. Es la jornada ${Estado.jornada(this)}. Podés cerrar la app y apagar la pantalla: el aviso «Estás trabajando» sigue."
                else if (Estado.jornada(this) == 0) "Tocá «Llegué» cuando empiece la jornada de prueba." else "Jornadas hechas: ${Estado.jornada(this)}.",
                Estado.ultimoAcuse(this).takeIf { it > 0 }?.let { "El otro teléfono confirmó por última vez el ${Estado.diaHora(it)}." },
                if (!bluetoothPrendido()) "El Bluetooth está apagado. Prendelo para la prueba." else null,
                if (faltan.isNotEmpty()) "Faltan permisos: sin ellos el otro teléfono no puede encontrar a este." else null,
                mensaje.ifEmpty { null },
            ).joinToString("\n\n")
            pruebas.text = listOf(Lote.estado, Directa.estado).filter { it.isNotEmpty() }.joinToString("\n\n")
            pruebas.visibility = if (pruebas.text.isEmpty()) View.GONE else View.VISIBLE
            directa.text = if (Directa.corriendo) "Cancelar la prueba de internet directo" else "Probar internet directo"
            bateria.text = if (Estado.midiendoSin(this)) "Terminar la medición de batería sin el aviso" else "Medir la batería sin el aviso"
            buzon.text = if (Estado.buzon(this) == true) "Apagar el buzón en este teléfono" else "Encender el buzón en este teléfono"
            mantenerPantalla()
            pintarResumen(resumen, Rol.ENVIA)
        }
        refrescar?.invoke()
    }

    private fun tocarPuerta() {
        mensaje = ""
        if (Estado.trabajando(this)) { Jornada.mandar(this, Jornada.ME_VOY); mensaje = "Anotamos tu salida. El aviso sigue unos 5 minutos más, mientras se terminan de pasar los datos." }
        else if (!Permisos.bluetooth(this, Rol.ENVIA)) { pedirPermisos(Rol.ENVIA); mensaje = "Primero hay que dar el permiso de «Dispositivos cercanos». Después tocá «Llegué» otra vez." }
        else if (Estado.midiendoSin(this)) mensaje = "Primero terminá la medición de batería sin el aviso."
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
        val estado = texto("")
        val permisos = boton("Dar los permisos que faltan") { pedirPermisos(Rol.RECIBE) }
        col.addView(estado); col.addView(permisos)
        col.addView(texto("No hace falta dejar la app abierta. Cerrala y apagá la pantalla: de eso se trata la prueba.", 16f, false, suave))

        col.addView(subtitulo("Otras pruebas"))
        val pruebas = texto("", 17f, true)
        val directa = boton("", false) { probarDirecto() }
        val leer = boton("Leer el buzón ahora", false) { leerBuzon() }
        val variante = boton("", false) { cambiarVariante() }
        val buzon = boton("", false) { cambiarBuzon() }
        col.addView(pruebas); col.addView(directa); col.addView(leer); col.addView(variante); col.addView(buzon)

        val resumen = caja()
        col.addView(subtitulo("Resumen")); col.addView(resumen)
        col.addView(boton("Compartir el resumen", false) { compartir() })
        col.addView(boton("Empezar de nuevo", false) { confirmarBorrado() })

        refrescar = {
            val faltan = Permisos.faltan(this, Rol.RECIBE); val fondo = Permisos.faltaFondo(this, Rol.RECIBE)
            permisos.visibility = if (faltan.isEmpty() && !fondo) View.GONE else View.VISIBLE
            estado.text = listOfNotNull(
                Escaneo.estado.ifEmpty { null },
                if (Estado.ultimo(this) > 0) "Último dato recibido: ${Estado.diaHora(Estado.ultimo(this))}, ${Estado.ultimoTexto(this)}." else "Todavía no llegó ningún dato del otro teléfono.",
                if (faltan.isEmpty() && fondo) "Falta un paso: en el permiso de ubicación elegí «Permitir todo el tiempo». En este Android, sin eso no se puede buscar con la app cerrada. La app no usa la ubicación." else null,
                if (Build.VERSION.SDK_INT <= 30) "En este Android también tiene que estar prendida la ubicación del teléfono." else null,
                mensaje.ifEmpty { null },
            ).joinToString("\n\n")
            pruebas.text = Directa.estado
            pruebas.visibility = if (pruebas.text.isEmpty()) View.GONE else View.VISIBLE
            directa.text = if (Directa.corriendo) "Cancelar la prueba de internet directo" else "Probar internet directo"
            variante.text = if (Estado.variante(this) == 1) "Búsqueda por Bluetooth: por tandas de 10 s. Tocá para volver a la normal" else "Búsqueda por Bluetooth: normal. Tocá para probar por tandas de 10 s"
            buzon.text = if (Estado.buzon(this) == true) "Apagar el buzón en este teléfono" else "Encender el buzón en este teléfono"
            mantenerPantalla()
            pintarResumen(resumen, Rol.RECIBE)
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

    // Común a los dos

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
            .setMessage("Hace falta que los dos teléfonos tengan la app abierta. Tocá «Empezar» acá y, antes de un minuto, lo mismo en el otro. Son 20 intentos y tarda unos 10 minutos. Hacela una vez con los dos teléfonos usando datos móviles, y otra con uno en datos y el otro en WiFi.")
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

    private fun pintarResumen(cont: LinearLayout, rol: Rol) {
        val l = Estado.registro(this).leer()
        cont.removeAllViews()
        for (r in Resumen.hacer(l, rol, jornadas(rol))) {
            val (marca, color) = when (r.bien) { true -> "Bien" to Color.parseColor("#1B6B35"); false -> "No alcanza" to Color.parseColor("#A3210B"); null -> "Falta" to suave }
            cont.addView(texto(r.titulo, 18f, true).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(14) })
            cont.addView(texto(marca, 15f, true, color).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = 0 })
            cont.addView(texto(r.texto, 16f).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(2) })
        }
        if (l.isNotEmpty()) {
            cont.addView(texto("Lo último que pasó", 18f, true).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(18) })
            l.takeLast(6).reversed().forEach { cont.addView(texto(Resumen.renglon(it), 14f, false, suave)) }
        }
    }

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
                    h.post { mensaje = ""; mostrar() }
                }
            }.setNegativeButton("No", null).show()
    }
}
