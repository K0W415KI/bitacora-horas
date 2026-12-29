package bitacora.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import bitacora.calculo.Hecho
import bitacora.calculo.NoSePuede
import bitacora.calculo.Textos
import bitacora.nucleo.Rol
import bitacora.ui.Estilo
import bitacora.ui.Kit
import bitacora.ui.Paleta

/**
 * La única actividad: lleva de una pantalla a otra. Cada grupo de pantallas está en su archivo:
 * [Alta] (primer uso y vinculación), [Trabaja] (quien anota sus horas), [Paga] y [Ajustes].
 * Regla de diseño: ninguna pantalla tiene scroll. Lo que no entra va a una hoja aparte, que ocupa
 * toda la pantalla y siempre tiene «Volver» abajo, al alcance del pulgar.
 */
class MainActivity : Activity() {
    val k by lazy { Kit(this) }
    val alta by lazy { Alta(this) }
    val trabaja by lazy { Trabaja(this) }
    val paga by lazy { Paga(this) }
    val ajustes by lazy { Ajustes(this) }
    val app by lazy { LaApp(this) }

    var aviso = ""; var deshacer = ""
    /** Qué hacer con «atrás». null en la pantalla principal. */
    var atras: (() -> Unit)? = null
    /** Se corre al dejar una pantalla que usa algo: la cámara, el brillo, un reloj. */
    var alSalir: (() -> Unit)? = null
    private var tras: (() -> Unit)? = null
    private val h = Handler(Looper.getMainLooper())
    private var minuto = -1; private var vueltas = 0
    private val tic = object : Runnable { override fun run() { if (atras == null && Reloj.minutos() != minuto) refrescar(); if (++vueltas % 4 == 0) Sincro.seguir(this@MainActivity); h.postDelayed(this, 15_000) } }

    /** El vínculo que se está mirando. */
    val v: Vinculo get() = Datos.elegido(this)!!

    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); abrir(intent); if (savedInstanceState == null) Version.recienActualizada(this)?.let { aviso = "Listo: ya tenés la versión $it." }; inicio(); irAVersion(intent) }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); abrir(i); inicio(); irAVersion(i) }
    /** Al tocar el aviso «Hay una versión nueva». */
    private fun irAVersion(i: Intent?) { if (i?.getBooleanExtra("version", false) == true && Datos.elegido(this) != null && Version.disponible(this) != null) versionNueva() }
    private fun abrir(i: Intent?) { Datos.conId(this, i?.getStringExtra("v"))?.let { Datos.elegir(this, it) } }

    override fun onResume() {
        super.onResume(); Sincro.aLaVista = true; Sincro.alCambiar = { refrescar() }
        h.removeCallbacks(tic); vueltas = 0; h.post(tic); Sincro.ahora(this)
        // Algunas marcas cierran el aviso de la jornada para ahorrar batería: al abrir la app, vuelve.
        if (Jornada.activa.isEmpty()) Datos.vinculos(this).find { it.trabajando }?.let { Jornada.actualizar(this, it) }
    }
    override fun onPause() { super.onPause(); Sincro.aLaVista = false; Sincro.alCambiar = null; h.removeCallbacks(tic) }
    override fun onDestroy() { dejar(); super.onDestroy() }

    @Deprecated("Sigue siendo la forma simple de atender «atrás» sin bibliotecas")
    override fun onBackPressed() { atras?.invoke() ?: @Suppress("DEPRECATION") super.onBackPressed() }

    // Ir de una pantalla a otra

    fun dejar() { alSalir?.let { alSalir = null; it() } }
    /** Llegó algo o pasó un minuto: solo se vuelve a pintar la principal, para no interrumpir una hoja a medio usar. */
    private fun refrescar() { if (atras == null && Datos.elegido(this) != null) inicio(animar = false) }

    fun inicio(animar: Boolean = true) {
        dejar(); atras = null; minuto = Reloj.minutos()
        val x = Datos.elegido(this)
        if (x == null) alta.rol() else if (x.rol == Rol.ENVIA) trabaja.principal(animar) else paga.principal(animar)
    }

    /** Una hoja con un título, que ocupa toda la pantalla. [volver] es a dónde se vuelve. */
    fun hoja(titulo: String, detalle: String = "", volver: () -> Unit = { inicio() }): LinearLayout {
        dejar(); atras = volver
        val col = k.pantalla(); col.addView(k.titulo(titulo))
        if (detalle.isNotEmpty()) col.addView(k.texto(detalle, 16f, color = Paleta.suave, arriba = 6))
        return col
    }

    /** Las acciones de una hoja van abajo, al alcance del pulgar. «Volver» es siempre la última. */
    fun pie(col: LinearLayout, vararg antes: View, volver: Boolean = true) {
        col.addView(k.resorte()); antes.forEach { col.addView(it) }
        if (volver) col.addView(k.boton("Volver", Estilo.TONAL) { atras?.invoke() ?: inicio() })
    }

    /** El engranaje, arriba a la derecha en las dos pantallas principales. */
    fun engranaje(color: Int, abrir: () -> Unit): View = android.widget.ImageButton(this).apply {
        setImageResource(R.drawable.ic_ajustes); setColorFilter(color); scaleType = android.widget.ImageView.ScaleType.CENTER; setPadding(0, 0, 0, 0); contentDescription = "Ajustes"
        background = k.fondo(android.graphics.Color.TRANSPARENT, 26, onda = if (color == android.graphics.Color.WHITE) 0x55FFFFFF else 0x33000000); layoutParams = LinearLayout.LayoutParams(k.dp(52), k.dp(52)); setOnClickListener { abrir() }
    }

    /** Un menú de opciones, de a dos por renglón. */
    fun grilla(col: LinearLayout, opciones: List<View>, arriba: Int = 14) = opciones.chunked(2).forEachIndexed { i, par -> col.addView(k.fila(*par.toTypedArray(), arriba = if (i == 0) arriba else 8)) }

    /** Hay una versión nueva. Una sola pantalla: si falta el permiso, el mismo botón lleva a darlo. */
    fun versionNueva(volver: () -> Unit = { inicio() }) {
        val col = hoja("Hay una versión nueva", "Tus horas y tus ajustes quedan como están.", volver); val nota = k.texto("", 16f, 500, arriba = 16); var bajando = false
        fun permitida() = packageManager.canRequestPackageInstalls()
        if (!permitida()) nota.text = "La primera vez, Android pide un permiso: prendé «Permitir», volvé acá y tocá «Actualizar» otra vez."
        else nota.text = "Android te va a preguntar si querés actualizarla: aceptá. Si Google Play Protect pide analizarla, también.\n\nAl final, tocá «Abrir»."
        col.addView(nota)
        pie(col, k.boton("Actualizar") {
            if (bajando) return@boton
            if (!permitida()) try { startActivity(Version.permiso(this)) } catch (e: android.content.ActivityNotFoundException) { ajustesDelTelefono() }
            else {
                bajando = true; nota.text = "Bajando…"
                // Si la persona se fue a otra pantalla mientras bajaba, el instalador no se le abre encima.
                Version.actualizar(this, { x -> nota.text = "Bajando… $x%" }, { bajando = false; nota.text = "Ya se bajó. Si no se instaló, tocá «Actualizar» otra vez."; if (nota.isAttachedToWindow && Sincro.aLaVista) try { startActivity(Version.instalador(this)) } catch (e: android.content.ActivityNotFoundException) { nota.text = "Este teléfono no deja instalarla." } }) { x -> bajando = false; nota.text = x }
            }
        })
    }
    fun faltaVersion(): Falta? = Version.disponible(this)?.let { Falta("Hay una versión nueva", "Ver") { versionNueva() } }

    fun listo(texto: String, comoDeshacer: String = "") { aviso = texto; deshacer = comoDeshacer; inicio() }
    /** Hace algo en el cuaderno y vuelve a la principal con el resultado, o con el motivo por el que no se pudo. */
    fun hacer(f: () -> Hecho) { try { f().let { listo(it.aviso, it.deshacer) }; Jornada.actualizar(this, v) } catch (e: NoSePuede) { listo(e.message ?: "") } }

    /** Pregunta antes de algo que no tiene vuelta atrás. */
    fun confirmar(titulo: String, detalle: String, accion: String, volver: () -> Unit, hacer: () -> Unit) {
        val col = hoja(titulo, detalle, volver); pie(col, k.boton(accion, Estilo.PELIGRO) { hacer() })
    }

    /** La lista de casas y personas, para pasar de una a otra. */
    fun elegir(desde: Int = 0) {
        val l = Datos.vinculos(this); val col = hoja("¿Cuál querés ver?"); val mes = Reloj.mes()
        l.drop(desde).take(6).forEachIndexed { i, x ->
            val valor = if (x.rol == Rol.RECIBE) x.cuentas?.let { Textos.plata(it.total(mes)) } ?: "" else Textos.horas(x.horasDelMes(mes))
            col.addView(k.renglon(k.texto(x.titulo, 17f, 600, arriba = 0).apply { setSingleLine(); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT) },
                if (x.rol == Rol.RECIBE) "le pago" else "trabajo", valor) { Datos.elegir(this, x); aviso = ""; inicio() }.apply { minimumHeight = k.dp(56); if (i == 0) layoutParams = k.ancho(14) })
        }
        val pago = l.filter { it.rol == Rol.RECIBE }
        if (pago.size > 1) col.addView(k.dato("Entre todas las personas", Textos.plata(pago.sumOf { it.cuentas?.total(mes) ?: 0.0 }), true))
        pie(col, *listOfNotNull(if (l.size > desde + 6) k.boton("Ver más", Estilo.TONAL) { elegir(desde + 6) } else null).toTypedArray(), k.boton("Agregar otra", Estilo.TONAL) { alta.agregar() })
    }

    // Permisos

    /** Pide lo que falte para que los datos pasen solos y después sigue con [luego], se acepten o no. */
    fun permisos(luego: () -> Unit) {
        val f = Permisos.faltan(this)
        when {
            f.isNotEmpty() -> { tras = { if (Permisos.faltaFondo(this) && Permisos.faltan(this).isEmpty()) permisos(luego) else luego() }; requestPermissions(f.toTypedArray(), 1) }
            Permisos.faltaFondo(this) -> { tras = luego; requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), 1) }
            else -> luego()
        }
    }
    fun conCamara(si: () -> Unit, no: () -> Unit) {
        val ok = { checkSelfPermission(Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (ok()) si() else { tras = { if (ok()) si() else no() }; requestPermissions(arrayOf(Manifest.permission.CAMERA), 2) }
    }
    fun ajustesDelTelefono() = startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        tras?.let { tras = null; it() }; Sincro.ahora(this); Datos.vinculos(this).find { it.trabajando }?.let { Jornada.actualizar(this, it) }
    }

    /** El código se muestra con la pantalla al máximo de brillo y sin apagarse. */
    fun brillo(si: Boolean) {
        window.attributes = window.attributes.apply { screenBrightness = if (si) 1f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        if (si) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    // Guardar un archivo donde la persona elija

    var paraGuardar: ((java.io.OutputStream) -> Unit)? = null
    fun guardarComo(nombre: String, tipo: String, escribir: (java.io.OutputStream) -> Unit) {
        paraGuardar = escribir
        try { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(tipo).putExtra(Intent.EXTRA_TITLE, nombre), 3) } catch (e: RuntimeException) { listo("Este teléfono no tiene dónde guardar archivos.") }
    }
    @Deprecated("Alcanza para un solo uso, sin bibliotecas")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        val u = data?.data; val f = paraGuardar; paraGuardar = null
        if (requestCode == 3 && resultCode == RESULT_OK && u != null && f != null) listo(try { contentResolver.openOutputStream(u)!!.use(f); "Guardado." } catch (e: java.io.IOException) { "No se pudo guardar el archivo." })
    }
}
