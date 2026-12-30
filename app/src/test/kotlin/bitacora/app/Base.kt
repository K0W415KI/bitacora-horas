package bitacora.app

import android.app.Application
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import bitacora.calculo.Casa
import bitacora.calculo.Categoria
import bitacora.calculo.Escalas
import bitacora.enlace.Firmante
import bitacora.enlace.P256
import bitacora.nucleo.Rol
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.time.LocalDate
import java.time.LocalDateTime

/** En la computadora no hay Android Keystore: las claves viven en memoria. */
object BovedaDePrueba : Boveda {
    private val claves = HashMap<String, Firmante>()
    override fun firmante(id: String): Firmante = claves.getOrPut(id) {
        val k = KeyPairGenerator.getInstance("EC").run { initialize(ECGenParameterSpec("secp256r1")); generateKeyPair() }
        object : Firmante { override val publica = P256.corta(k.public.encoded); override fun firmar(datos: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run { initSign(k.private); update(datos); sign() } }
    }
    override fun cerrar(b: ByteArray) = b.reversedArray()
    override fun abrir(b: ByteArray) = b.reversedArray()
    override fun olvidar(id: String) { claves.remove(id) }
}

/** Ninguna prueba sale a internet. */
object SinRed : Pases.Camino {
    override fun escuchar(c: Context, canal: bitacora.enlace.CanalDelPase, ms: Long, seguir: () -> Boolean, recibir: (ByteArray) -> Boolean) = false
    override fun mandar(c: Context, canal: bitacora.enlace.CanalDelPase, b: ByteArray) = false
    override fun dejar(c: Context, v: Vinculo) = false
    override fun leer(c: Context, v: Vinculo) = false
    override fun hay(c: Context) = false
}

/**
 * Maneja la app tocando la pantalla. Después de cada toque revisa la regla de diseño: ninguna pantalla
 * tiene scroll, tampoco en un teléfono chico. Nombres y horas inventados.
 */
abstract class Base {
    protected val ctx: Context get() = RuntimeEnvironment.getApplication()
    protected lateinit var a: MainActivity
    protected val hoy = "2026-12-14" // lunes

    protected fun son(hora: String, dia: Int = 14) { Reloj.ahora = { LocalDateTime.parse("2026-12-%02dT%s:00".format(dia, hora)) } }
    protected fun ms(f: String, h: Int = 13) = LocalDate.parse(f).atTime(h, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Before fun preparar() {
        bitacora.ui.Kit.animaciones = false; Boveda.actual = BovedaDePrueba; Datos.olvidarTodo(ctx); son("08:00"); Sincro.aLaVista = false; Jornada.activa = ""; Candado.olvidar(ctx); Candado.ahora = { android.os.SystemClock.elapsedRealtime() }
        Pases.camino = SinRed
        Version.fuente = object : Version.Fuente { override fun ultima(): String? = null; override fun bajar(version: String, destino: java.io.File, avance: (Int) -> Unit) = false }
        for (x in listOf("letra", "inicio")) ctx.getSharedPreferences(x, Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("version", Context.MODE_PRIVATE).edit().clear().commit()
        Actualizador.fuente = object : Actualizador.Fuente { override fun escala(mes: String): Pair<String, bitacora.calculo.Escala>? = null; override fun feriados(anio: Int) = null }
    }

    protected fun Vinculo.dia(f: String, e: String, s: String, cuando: String = f) = cuaderno.anotarDia(f, e, s, "2026-12-31", "23:00", ms(cuando))
    protected fun trabajadora() = Datos.nuevo(ctx, Rol.ENVIA, "Ana", "Pablo")
    protected fun casa() = Casa.nueva("Ana", "Pablo", Categoria.CUIDADO, true, "2023-06-01", "2026-12-01", Escalas.MES_INICIAL, Escalas.INICIAL).copy(habituales = mapOf(1 to 4.5, 3 to 4.5, 5 to 4.5))
    protected fun pagador(c: Casa? = casa()) = Datos.nuevo(ctx, Rol.RECIBE, "Pablo", "Ana", c)
    /** Los dos lados en el mismo Android simulado, vinculados con sus códigos. */
    protected fun par(): Pair<Vinculo, Vinculo> { val t = trabajadora(); val p = pagador(); check(p.nodo.vincular(t.nodo.invitacion("Ana").texto(), "Pablo") == null); check(t.nodo.vincular(p.nodo.invitacion("Pablo").texto(), "Ana") == null); return t to p }
    protected fun pasar(de: Vinculo, a: Vinculo) = Sincro.llego(ctx, a, a.nodo.llaves!!.abrir("paquete", de.nodo.llaves!!.cifrar("paquete", Sincro.mensaje(ctx, de)))!!, "la WiFi de la casa")

    protected fun abrir(v: Vinculo? = null) { v?.let { Datos.elegir(ctx, it) }; a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); sinScroll() }
    protected fun vistas(v: View): List<View> = if (v.visibility != View.VISIBLE) emptyList() else if (v is ViewGroup) (0 until v.childCount).flatMap { vistas(v.getChildAt(it)) } + v else listOf(v)
    protected fun textos(): List<String> = vistas(a.window.decorView).filterIsInstance<TextView>().map { it.text.toString() }.filter { it.isNotEmpty() }
    protected fun hay(vararg partes: String) = partes.forEach { p -> assertTrue("Falta «$p». Hay: ${textos()}", textos().any { p in it }) }
    protected fun noHay(parte: String) = assertFalse("Sobra «$parte». Hay: ${textos()}", textos().any { parte in it })
    protected fun tocar(vararg textos: String) = textos.forEach { tocarUno(it) }
    protected fun tocar(texto: String, veces: Int) = repeat(veces) { tocarUno(texto) }
    /** Busca el texto y toca lo primero que se pueda tocar: el botón mismo o el renglón que lo contiene. */
    private fun tocarUno(texto: String) {
        // Los íconos no tienen texto: se encuentran por lo que dice el lector de pantalla.
        vistas(a.window.decorView).firstOrNull { it is android.widget.ImageButton && it.contentDescription == texto }?.let { it.performClick(); shadowOf(a.mainLooper).idle(); sinScroll(); return }
        // Hoy, Mes y Ajustes no tienen «Volver»: se vuelve con el «atrás» del teléfono, o con la barra.
        if (texto == "Volver" && "Volver" !in textos()) { @Suppress("DEPRECATION") a.onBackPressed(); shadowOf(a.mainLooper).idle(); sinScroll(); return }
        // Los días del calendario se tocan por su nombre entero: «Viernes 11».
        casillero(texto)?.let { it.performClick(); shadowOf(a.mainLooper).idle(); sinScroll(); return }
        val t = vistas(a.window.decorView).filterIsInstance<TextView>().filter { it !is EditText }.let { l -> l.firstOrNull { it.text.toString() == texto && it.hasOnClickListeners() } ?: l.firstOrNull { it.text.toString() == texto } ?: l.firstOrNull { texto in it.text } } ?: error("No hay nada que diga «$texto». Hay: ${textos()}")
        var v: View = t; while (!v.hasOnClickListeners()) v = v.parent as? View ?: error("«$texto» no se puede tocar")
        v.performClick(); shadowOf(a.mainLooper).idle(); sinScroll()
    }
    /** La opción marcada en una lista. */
    protected fun elegida(t: String) = assertTrue("«$t» no está elegida", vistas(a.window.decorView).any { it is android.widget.Button && it.isSelected && it.text.startsWith(t) })
    private fun casillero(dia: String): View? = vistas(a.window.decorView).firstOrNull { it is TextView && it.hasOnClickListeners() && it.contentDescription?.startsWith("$dia: ") == true }
    /** Lo que el calendario dice de un día. */
    protected fun enCalendario(dia: String): String = vistas(a.window.decorView).mapNotNull { it.contentDescription?.toString() }.first { it.startsWith("$dia: ") }.substringAfter(": ")
    protected fun escribir(vararg t: String) = vistas(a.window.decorView).filterIsInstance<EditText>().forEachIndexed { i, e -> t.getOrNull(i)?.let { e.setText(it) } }
    protected fun conPermisos() = shadowOf(ctx as Application).grantPermissions(android.Manifest.permission.BLUETOOTH_CONNECT, android.Manifest.permission.BLUETOOTH_SCAN, android.Manifest.permission.BLUETOOTH_ADVERTISE, android.Manifest.permission.POST_NOTIFICATIONS, android.Manifest.permission.CAMERA)

    private val casillero = Regex("(Lunes|Martes|Miércoles|Jueves|Viernes|Sábado|Domingo) \\d+: .*")
    /**
     * Nada pegado: entre lo que se toca y cualquier otra cosa tiene que haber 8 dp o más, en el teléfono
     * chico. Quedan afuera los días del calendario y los botones de la barra, que son una grilla.
     */
    private fun sinPegar(col: ViewGroup) {
        val l = col.left; val t = col.top; val r = col.right; val b = col.bottom
        col.measure(View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(568 * 2, View.MeasureSpec.EXACTLY)); col.layout(0, 0, 720, 568 * 2)
        fun caja(v: View) = android.graphics.Rect().also { v.getDrawingRect(it); col.offsetDescendantRectToMyCoords(v, it) }
        fun adentro(v: View, de: View): Boolean { var x: Any? = v; while (x is View) { if (x === de) return true; x = x.parent }; return false }
        fun nombre(v: View) = (v as? TextView)?.text?.toString()?.replace("\n", " ")?.take(40)?.ifEmpty { null } ?: v.contentDescription ?: v.javaClass.simpleName
        val todas = vistas(col).filter { it !== col && it.width > 0 && it.height > 0 && it.contentDescription?.matches(casillero) != true }
        val toca = todas.filter { it.hasOnClickListeners() }; val otras = todas.filter { it !in toca && it is TextView && it.text.isNotBlank() }
        val mal = mutableListOf<String>()
        toca.forEachIndexed { i, x -> (toca.drop(i + 1) + otras).forEach { y ->
            if (adentro(x, y) || adentro(y, x) || x.tag == "barra" && y.tag == "barra") return@forEach
            val p = caja(x); val q = caja(y); val dx = maxOf(p.left, q.left) - minOf(p.right, q.right); val dy = maxOf(p.top, q.top) - minOf(p.bottom, q.bottom)
            if ((dx < 0 || dy < 0) && maxOf(dx, dy) < 15) mal += "«${nombre(x)}» y «${nombre(y)}» a ${maxOf(dx, dy) / 2} dp"
        } }
        assertTrue("Hay cosas pegadas: $mal", mal.isEmpty())
        if (b > 0) { col.measure(View.MeasureSpec.makeMeasureSpec(r - l, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(b - t, View.MeasureSpec.EXACTLY)); col.layout(l, t, r, b) }
    }

    /** Lo que se muestra tiene que entrar en 360 x 568 dp: una pantalla de 640 de alto menos las barras del sistema. */
    protected fun sinScroll() {
        val todas = vistas(a.window.decorView)
        assertTrue("Hay una vista con scroll", todas.none { it is android.widget.ScrollView || it is android.widget.HorizontalScrollView || it is android.widget.ListView })
        val col = ((a.findViewById<View>(android.R.id.content) as ViewGroup).getChildAt(0) as ViewGroup).getChildAt(0)
        // Primero al tamaño del teléfono chico, como se vería: con la letra agrandada, ahí se achica lo justo.
        col.measure(View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(568 * 2, View.MeasureSpec.EXACTLY))
        col.measure(View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        // Lo que se estira necesita un mínimo: 100 dp la puerta, 240 un código o la cámara.
        val reserva = if (todas.any { it is bitacora.ui.PuertaView }) 100 else if (todas.any { it is Escaner || it.contentDescription == "Código para escanear" }) 240 else 0
        val tope = (568 - reserva) * 2
        assertTrue("No entra sin scroll: necesita ${col.measuredHeight / 2} dp y hay ${tope / 2}. Se ve: ${textos()}", col.measuredHeight <= tope)
        sinPegar(col as ViewGroup)
        // Y de vuelta al tamaño de este teléfono.
        if (col.height > 0) col.measure(View.MeasureSpec.makeMeasureSpec(col.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(col.height, View.MeasureSpec.EXACTLY))
    }
}
