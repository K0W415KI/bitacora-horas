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

/** Los tres lugares de la barra de abajo. */
enum class Lugar(val nombre: String, val icono: Int) { HOY("Hoy", R.drawable.ic_hoy), MES("Mes", R.drawable.ic_mes), AJUSTES("Ajustes", R.drawable.ic_ajustes) }

/**
 * La única actividad: lleva de una pantalla a otra. Cada grupo de pantallas está en su archivo:
 * [Alta] (primer uso y vinculación), [Trabaja] (quien anota sus horas), [Paga] y [Ajustes].
 * Regla de diseño: ninguna pantalla tiene scroll. Lo que no entra va a una hoja aparte, que ocupa
 * toda la pantalla y siempre tiene «Volver» abajo, al alcance del pulgar. Hoy, Mes y Ajustes no lo
 * necesitan: tienen la [barra], y con «atrás» se vuelve a Hoy.
 */
class MainActivity : Activity() {
    val k by lazy { Kit(this) }
    val alta by lazy { Alta(this) }
    val trabaja by lazy { Trabaja(this) }
    val paga by lazy { Paga(this) }
    val ajustes by lazy { Ajustes(this) }
    val app by lazy { LaApp(this) }
    val inicio by lazy { Inicio(this) }
    val historia by lazy { Historia(this) }
    val familia by lazy { Familia(this) }
    val pasos by lazy { Pasos(this) }

    /** Lo último que se hizo. Dura dos minutos y es de una casa sola: después vuelve a verse cómo está todo. */
    var aviso = ""; set(x) { field = x; avisoDesde = Reloj.ms(); avisoDe = Datos.elegido(this)?.id }
    private var avisoDesde = 0L; private var avisoDe: String? = null
    var deshacer = ""
    /** Las pruebas la reemplazan: el Android simulado no sabe hacer PDF. */
    var recibo: (java.io.OutputStream, Vinculo, String, Boolean) -> Unit = Recibo::escribir
    var informe: (java.io.OutputStream, Vinculo, String) -> Unit = Informe::escribir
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

    override fun attachBaseContext(c: android.content.Context) { super.attachBaseContext(c); applyOverrideConfiguration(Configuration().apply { fontScale = Letra.escala(c) }) }
    private var enLetra = false
    /** Vuelve a armar la pantalla con el tamaño elegido y queda en el mismo lugar. */
    fun conLetraNueva() { enLetra = true; recreate() }
    /** Igual, pero cambió más que la letra: queda en Hoy y lo dice. */
    fun restablecida() { restablecio = true; recreate() }
    private var restablecio = false

    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); k /* fija los colores de día o de noche antes de dibujar nada */; if (savedInstanceState == null) abrir(intent); if (savedInstanceState == null) Version.recienActualizada(this)?.let { aviso = "Listo: ya tenés la versión $it." }; if (savedInstanceState?.getBoolean("restablecio") == true) aviso = LaApp.RESTABLECIDA; inicio(); if (savedInstanceState == null) irAVersion(intent); savedInstanceState?.getString("pdf")?.let { pdfDe = it }; if (savedInstanceState?.getBoolean("letra") == true && Datos.elegido(this) != null) app.letra() }
    override fun onSaveInstanceState(s: Bundle) { super.onSaveInstanceState(s); s.putString("pdf", pdfDe); s.putBoolean("letra", enLetra); s.putBoolean("restablecio", restablecio) }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); abrir(i); inicio(); irAVersion(i) }
    /** Al tocar el aviso «Hay una versión nueva». */
    private fun irAVersion(i: Intent?) { if (i?.getBooleanExtra("version", false) == true && Datos.elegido(this) != null && Version.disponible(this) != null) versionNueva() }
    private fun abrir(i: Intent?) { Datos.conId(this, i?.getStringExtra("v"))?.let { ver(it) } }
    fun ver(x: Vinculo) = Datos.elegir(this, x)
    /** De quién es lo que está dibujado. Si mientras tanto se eligió a otra persona, una hoja vieja no puede actuar sobre ella. */
    private var dibujado: String? = null

    override fun onResume() {
        super.onResume(); if (dibujado != Datos.elegido(this)?.id) inicio(); cuidar(); Sincro.aLaVista = true; Sincro.alCambiar = { refrescar() }
        h.removeCallbacks(tic); vueltas = 0; h.post(tic); Sincro.ahora(this)
        // Algunas marcas cierran el aviso de la jornada para ahorrar batería: al abrir la app, vuelve.
        if (Jornada.activa.isEmpty()) Datos.vinculos(this).find { it.adentro }?.let { Jornada.actualizar(this, it) }
    }
    /** Con el bloqueo puesto, no se ve nada hasta que la persona entre. Lo que estaba haciendo queda como estaba. */
    private fun cuidar() {
        val cerrada = Candado.pide(this); Candado.tapar(this); findViewById<View>(android.R.id.content).visibility = if (cerrada) View.INVISIBLE else View.VISIBLE
        if (cerrada) { Candado.cerrar(); startActivity(Intent(this, Bloqueo::class.java)) } else Candado.volver()
    }
    override fun onStop() { super.onStop(); Candado.salir() }
    override fun onPause() { super.onPause(); Sincro.aLaVista = false; Sincro.alCambiar = null; h.removeCallbacks(tic) }
    override fun onDestroy() { dejar(); super.onDestroy() }

    @Deprecated("Sigue siendo la forma simple de atender «atrás» sin bibliotecas")
    override fun onBackPressed() { atras?.invoke() ?: @Suppress("DEPRECATION") super.onBackPressed() }

    // Ir de una pantalla a otra

    fun dejar() { alSalir?.let { alSalir = null; it() } }
    /** Llegó algo o pasó un minuto: solo se vuelve a pintar la principal, para no interrumpir una hoja a medio usar. */
    private fun refrescar() { if (atras == null && Datos.elegido(this) != null) inicio(animar = false) }

    fun inicio(animar: Boolean = true) {
        dejar(); atras = null; mesDeVuelta = ""; minuto = Reloj.minutos()
        val x = Datos.elegido(this); dibujado = x?.id
        if (aviso.isNotEmpty() && (avisoDe != x?.id || Reloj.ms() - avisoDesde !in 0..DURA)) { aviso = ""; deshacer = "" }
        // Hoy es siempre el mes actual: los anteriores se miran en Mes.
        paga.mesVisto = ""
        if (x == null) alta.rol() else if (x.rol == Rol.ENVIA) trabaja.principal(animar) else paga.principal(animar)
    }

    /** Una hoja con un título, que ocupa toda la pantalla. [volver] es a dónde se vuelve. */
    fun hoja(titulo: String, detalle: String = "", volver: () -> Unit = { inicio() }): LinearLayout {
        dejar(); atras = volver; dibujado = Datos.elegido(this)?.id
        val adentro = Datos.elegido(this)?.rol == Rol.RECIBE; val col = k.hoja(bitacora.ui.ParedView(this, adentro), if (adentro) Paleta.profundo else Paleta.salmon); col.addView(k.titulo(titulo))
        if (detalle.isNotEmpty()) col.addView(k.texto(detalle, 16f, color = Paleta.suave))
        return col
    }

    /** La hoja de uno de los lugares de la barra. */
    fun hojaDe(l: Lugar): LinearLayout { dejar(); atras = { inicio() }; mesDeVuelta = ""; dibujado = Datos.elegido(this)?.id; return k.pantalla(barra = barra(l)).apply { addView(k.titulo(l.nombre)) } }

    /** Las acciones de una hoja van abajo, al alcance del pulgar. «Volver» es siempre la última. */
    fun pie(col: LinearLayout, vararg antes: View, volver: Boolean = true) {
        val todas = antes.toMutableList<View>()
        if (volver) todas.add(k.boton("Volver", Estilo.TONAL) { atras?.invoke() ?: inicio() })
        todas.forEachIndexed { i, x -> if (i == 0) (x.layoutParams as LinearLayout.LayoutParams).topMargin = k.dp(24); col.addView(x) }
    }
    /** Los renglones de un lugar de la barra se reparten el alto: más grandes para tocar si hay lugar. */
    fun repartir(col: LinearLayout, filas: List<View>) = col.addView(k.grupo(filas.size * 96, 24).apply { filas.forEachIndexed { i, x ->
        x.layoutParams = k.elastico(if (i == 0) 0 else 8); if (x is LinearLayout && !x.hasOnClickListeners()) for (j in 0 until x.childCount) x.getChildAt(j).layoutParams.height = LinearLayout.LayoutParams.MATCH_PARENT; addView(x)
    } })

    /** La barra de abajo: dónde estoy y a dónde puedo ir. Siempre en el mismo lugar, en los dos papeles. */
    fun barra(aca: Lugar): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setBackgroundColor(Paleta.fondo); layoutParams = k.ancho(0)
        addView(View(context).apply { setBackgroundColor(Paleta.linea) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, k.dp(1)))
        addView(LinearLayout(context).apply {
            Lugar.values().forEach { l -> val color = if (l == aca) Paleta.petroleo else Paleta.suave
                addView(k.texto(l.nombre, 14f, if (l == aca) 700 else 500, color, 0).apply {
                    // La barra no crece con la letra: les sacaría lugar a todas las pantallas.
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, textSize.coerceIn(k.dpf(12f), k.dpf(15f)))
                    tag = "barra"; isSelected = l == aca; gravity = android.view.Gravity.CENTER; setSingleLine(); minHeight = k.dp(56); setPadding(0, k.dp(8), 0, k.dp(6))
                    compoundDrawablePadding = k.dp(4); setCompoundDrawables(null, icono(l.icono, color), null, null); background = k.fondo(android.graphics.Color.TRANSPARENT, 16, onda = 0x22000000 or (color and 0xFFFFFF)); layoutParams = k.parte()
                    setOnClickListener { ir(l) }
                })
            }
        })
    }
    fun ir(l: Lugar) { val yo = v.rol == Rol.ENVIA; when (l) { Lugar.HOY -> inicio(); Lugar.MES -> if (yo) trabaja.miMes(Reloj.mes()) else paga.dias(Reloj.mes()); Lugar.AJUSTES -> if (yo) trabaja.ajustes() else ajustes.menu() } }

    fun icono(cual: Int, color: Int, dp: Int = 24): android.graphics.drawable.Drawable = getDrawable(cual)!!.mutate().apply { setTint(color); setBounds(0, 0, k.dp(dp), k.dp(dp)) }
    /** Una flecha para pasar de mes. */
    fun flecha(cual: Int, que: String, si: Boolean, tocar: () -> Unit): View = android.widget.ImageButton(this).apply {
        setImageDrawable(icono(cual, Paleta.petroleo)); scaleType = android.widget.ImageView.ScaleType.CENTER; setPadding(0, 0, 0, 0); contentDescription = que; background = k.fondo(Paleta.tonal, onda = if (Paleta.oscuro) 0x33FFFFFF else 0x33000000)
        layoutParams = LinearLayout.LayoutParams(k.dp(48), k.dp(48)); if (!si) visibility = View.INVISIBLE; setOnClickListener { tocar() }
    }
    /** La opción que está elegida: se nota por la marca y el borde. No se pinta entera: ese es el aspecto de lo que hay que tocar. */
    fun elegida(b: android.widget.Button) = b.apply { isSelected = true; setTextColor(Paleta.petroleo); background = k.fondo(Paleta.tonal, borde = Paleta.petroleo); setCompoundDrawables(icono(R.drawable.ic_marca, Paleta.petroleo, 20), null, null, null) }

    /** Lo de arriba en Hoy: un renglón grande y otro abajo. Se toca para pasar a otra casa o persona, o para agregarla. */
    fun encabezado(grande: String, chico: String, color: Int): View = LinearLayout(this).apply {
        val varias = Datos.vinculos(this@MainActivity).size > 1; val paga = v.rol == Rol.RECIBE; orientation = LinearLayout.VERTICAL; layoutParams = k.ancho(0)
        fun renglon(s: String, sp: Float, peso: Int, arriba: Int, nombre: Boolean) = k.texto(s, sp, peso, color, arriba).apply {
            setSingleLine(); ellipsize = android.text.TextUtils.TruncateAt.END
            if (nombre) { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = k.dp(arriba) }; compoundDrawablePadding = k.dp(4); setCompoundDrawables(null, null, icono(R.drawable.ic_abajo, color), null) }
        }
        addView(renglon(grande, 30f, 700, 0, paga)); addView(renglon(chico, 17f, 500, 4, !paga))
        run { contentDescription = "$grande. $chico. Tocá para " + if (varias) "cambiar" else "agregar otra"; background = k.fondo(android.graphics.Color.TRANSPARENT, 12, onda = 0x22888888); setOnClickListener { elegir() } }
    }

    /** Un menú de opciones, de a dos por renglón. */
    fun grilla(col: LinearLayout, opciones: List<View>, arriba: Int = 24) = opciones.chunked(2).forEachIndexed { i, par -> col.addView(k.fila(*par.toTypedArray(), arriba = if (i == 0) arriba else 12)) }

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

    /** Con varias casas se ve una por vez: acá se avisa si en otra quedó algo por contestar o revisar. */
    fun faltaEnOtra(): Falta? = Datos.vinculos(this).firstOrNull { x -> x !== v && !x.mira && if (x.rol == Rol.ENVIA) x.cuaderno.abiertos(Reloj.hoy()).isNotEmpty() || x.cuentas?.sinContestar(x.nodo.estado.respuestas)?.isNotEmpty() == true else x.nodo.estado.conflicto || Actualizador.novedad(x) != null || x.cuentas?.let { it.porRevisar().isNotEmpty() || it.sinCerrar(Reloj.mes()) != null } == true }
        ?.let { x -> Falta(if (x.rol == Rol.ENVIA) "Falta algo en ${x.titulo}" else "Falta revisar algo de ${x.titulo}", "Ver") { ver(x); inicio() } }

    /** El mes que se estaba mirando en el calendario. Si era uno anterior, al terminar se vuelve ahí y no a Hoy. */
    var mesDeVuelta = ""
    /** El calendario tiene que mostrar el aviso de lo que se acaba de hacer. */
    var avisarEnMes = false
    fun listo(texto: String, comoDeshacer: String = "") {
        aviso = texto; deshacer = comoDeshacer; val m = mesDeVuelta; if (m.isEmpty() || m >= Reloj.mes()) { inicio(); return }
        avisarEnMes = true; if (v.rol == Rol.ENVIA) trabaja.miMes(m) else paga.dias(m)
    }
    /** Hace algo en el cuaderno y vuelve a la principal con el resultado, o con el motivo por el que no se pudo. */
    fun hacer(f: () -> Hecho) { try { f().let { listo(it.aviso, it.deshacer) }; Jornada.actualizar(this, v) } catch (e: NoSePuede) { listo(e.message ?: "") } }

    /** Pregunta antes de algo que no tiene vuelta atrás. */
    fun confirmar(titulo: String, detalle: String, accion: String, volver: () -> Unit, estilo: Estilo = Estilo.PELIGRO, hacer: () -> Unit) {
        val col = hoja(titulo, detalle, volver); pie(col, k.boton(accion, estilo) { hacer() })
    }

    /** La lista de casas y personas, para pasar de una a otra. Con [rol], solo las de ese papel, y se agrega de ese mismo. */
    fun elegir(desde: Int = 0, rol: Rol? = null, volver: () -> Unit = { inicio() }) {
        val l = if (rol == null) Datos.vinculos(this) else Datos.de(this, rol); val miro = l.any { it.mira }; val solo = rol ?: if (miro) null else l.map { it.rol }.distinct().singleOrNull()
        val col = hoja(if (rol == Rol.ENVIA) "Mis casas" else if (rol == Rol.RECIBE) "A quiénes les pago" else if (l.size > 1) "¿Cuál querés ver?" else if (miro) "Lo que ves" else if (solo == Rol.ENVIA) "Tu casa" else "A quién le pagás", volver = volver); val mes = Reloj.mes()
        l.drop(desde).take(5).forEachIndexed { i, x ->
            val valor = if (x.rol == Rol.RECIBE) x.cuentas?.let { Textos.plata(it.total(mes)) } ?: "" else Textos.horas(x.horasDelMes(mes))
            col.addView(k.renglon(k.texto(x.titulo, 17f, 600, arriba = 0).apply { setSingleLine(); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT) },
                if (solo != null) "" else if (x.mira) "lo lleva ${x.socio}" else if (x.rol == Rol.RECIBE) "le pago" else "trabajo", valor) { ver(x); aviso = ""; inicio() }.apply { minimumHeight = k.dp(56); if (i == 0) layoutParams = k.ancho(24) })
        }
        val pago = l.filter { it.rol == Rol.RECIBE && !it.mira }
        if (pago.size > 1) col.addView(k.dato("Entre todas las personas", Textos.plata(pago.sumOf { it.cuentas?.total(mes) ?: 0.0 }), true))
        val mas = l.size > 5
        val agregar = k.boton(if (mas) "Agregar" else if (solo == Rol.ENVIA) "Agregar otra casa" else if (solo == Rol.RECIBE) "Agregar otra persona" else "Agregar otra", if (l.size == 1) Estilo.PRINCIPAL else Estilo.TONAL) { val aca = { elegir(desde, rol, volver) }; if (solo == null) alta.agregar(aca) else alta.nombres(solo, atras = aca) }
        // Con muchas, de a cinco y dando la vuelta: así entra en un teléfono chico.
        pie(col, if (mas) k.fila(agregar, k.boton("Ver más", Estilo.TONAL) { elegir(if (desde + 5 < l.size) desde + 5 else 0, rol, volver) }) else agregar)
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
    /** Pide los permisos y, si Android ya no los pregunta, lleva a los ajustes del teléfono. */
    fun darPermisos(luego: () -> Unit) = permisos { luego(); if (Permisos.faltan(this).isNotEmpty() || Permisos.faltaFondo(this)) ajustesDelTelefono() }
    /** Sin las notificaciones los datos pasan igual: se avisa último y con su nombre. */
    fun faltanAvisos(): Falta? = if (Permisos.bluetooth(this) && Permisos.faltan(this).isNotEmpty()) Falta("Los avisos del teléfono están apagados", "Prender") { darPermisos { inicio() } } else null
    fun conCamara(si: () -> Unit, no: () -> Unit) {
        val ok = { checkSelfPermission(Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (ok()) si() else { tras = { if (ok()) si() else no() }; requestPermissions(arrayOf(Manifest.permission.CAMERA), 2) }
    }
    fun ajustesDelTelefono() = startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        tras?.let { tras = null; it() }; Sincro.ahora(this); Datos.vinculos(this).find { it.adentro }?.let { Jornada.actualizar(this, it) }
    }

    /** El código se muestra con la pantalla al máximo de brillo y sin apagarse. */
    fun brillo(si: Boolean) {
        window.attributes = window.attributes.apply { screenBrightness = if (si) 1f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        if (si) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    // Guardar un archivo donde la persona elija

    /** De quién, de qué mes y qué PDF es: las horas, el recibo o el del aguinaldo. Se recuerda aparte: Android puede cerrar la app mientras se elige la carpeta. */
    private var pdfDe: String? = null
    fun guardarPdf(nombre: String, mes: String, que: String = "horas") {
        pdfDe = "${v.id} $mes $que"
        try { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf").putExtra(Intent.EXTRA_TITLE, nombre), 3) } catch (e: RuntimeException) { listo("Este teléfono no tiene dónde guardar archivos.") }
    }
    @Deprecated("Alcanza para un solo uso, sin bibliotecas")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PIN_NUEVO) { if (resultCode == RESULT_OK) app.seguridad("Listo: cambiaste el PIN."); return }
        val u = data?.data; val de = pdfDe?.split(' '); pdfDe = null; val x = de?.let { Datos.conId(this, it[0]) }
        if (requestCode == 3 && resultCode == RESULT_OK && u != null) listo(if (x?.casa == null) "No se pudo guardar el archivo." else try { contentResolver.openOutputStream(u)!!.use { if (de[2] == "horas") informe(it, x, de[1]) else recibo(it, x, de[1], de[2] == "aguinaldo") }; "Guardado." } catch (e: java.io.IOException) { "No se pudo guardar el archivo." })
    }

    internal companion object { private const val DURA = 2 * 60_000L; const val PIN_NUEVO = 4 }
}
