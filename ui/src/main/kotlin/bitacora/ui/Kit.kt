package bitacora.ui

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Los colores del prototipo, en sus dos juegos: claro y oscuro. [oscuro] lo fija [Kit] según cómo
 * esté el teléfono. La puerta y el amarillo son los mismos en los dos.
 */
object Paleta {
    @JvmStatic var oscuro = false
    private fun c(claro: String, noche: String): Int = Color.parseColor(if (oscuro) noche else claro)

    /** El fondo de las pantallas y de la base. */
    val fondo: Int get() = c("#FFFFFF", "#12201F")
    val tinta: Int get() = c("#10302F", "#EAF3F1")
    val suave: Int get() = c("#4A6462", "#A9C2BF")
    /** El color de marca: botones principales y textos que se tocan. De noche se aclara para que se lea. */
    val petroleo: Int get() = c("#0B4F56", "#7FD4DB")
    /** Lo que se escribe encima de un botón principal. */
    val sobrePrimario: Int get() = c("#FFFFFF", "#06282B")
    val linea: Int get() = c("#CFDEDC", "#2C4543")
    val panel: Int get() = c("#EEF5F4", "#1A2D2B")
    val tonal: Int get() = c("#DCEBE9", "#24403D")
    val rojo: Int get() = c("#A3210B", "#FFB4A3")
    val rojoSuave: Int get() = c("#FBE9E5", "#4A1F17")
    val verde: Int get() = c("#1B6B35", "#8FD9A4")
    val verdeSuave: Int get() = c("#E1F2E6", "#1C3A26")

    /** La pared de afuera. De noche es la misma, a oscuras: un salmón pleno encandila. */
    val salmon: Int get() = c("#F7BDA9", "#3A211A")
    val sobreSalmon: Int get() = c("#3A150B", "#FFE0D4")

    // Iguales de día y de noche.
    val profundo = Color.parseColor("#0B3F45")
    val amarillo = Color.parseColor("#FFD76A")
    val sobreAmarillo = Color.parseColor("#3B2A00")

    /** Contraste entre dos colores según WCAG: 4,5 alcanza para texto normal y 3 para texto grande. */
    fun contraste(a: Int, b: Int): Double {
        fun luz(x: Int): Double { fun k(v: Int): Double { val f = v / 255.0; return if (f <= 0.03928) f / 12.92 else Math.pow((f + 0.055) / 1.055, 2.4) }; return 0.2126 * k(Color.red(x)) + 0.7152 * k(Color.green(x)) + 0.0722 * k(Color.blue(x)) }
        val l1 = luz(a); val l2 = luz(b); return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }
}

enum class Estilo { PRINCIPAL, TONAL, PELIGRO, SOBRE_AMARILLO, BORDE_AMARILLO }

/**
 * Las piezas con las que se arman todas las pantallas: misma letra, mismos bordes y misma
 * respuesta al toque en las dos apps. Regla de diseño: ninguna pantalla tiene scroll.
 *
 * Los espacios salen de una sola escala: 4 dp entre un texto y su aclaración, 8 entre renglones de una
 * lista, 12 entre botones, 16 entre grupos y 24 debajo del título. Entre lo que se toca nunca hay menos
 * de 8. Si la pantalla es chica, [Columna] los aprieta hasta ese mínimo antes de sacar o achicar algo.
 */
class Kit(private val a: Activity) {
    init { Paleta.oscuro = (a.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES }

    companion object {
        /** Las pruebas las apagan para que nada quede a medio mover. */
        @JvmStatic var animaciones = true
        private val letras = HashMap<Int, Typeface>()
        /** La marca de lo que necesita lugar para servir: un código o la cámara. */
        const val GRANDE = "grande"
        /** La marca de lo que se puede no mostrar si la pantalla es chica. */
        const val OPCIONAL = "opcional"
        /** La marca de un renglón que se puede apretar un poco: hasta 20 dp, o hasta 40 si se toca (los que se estiran). */
        const val RENGLON = "renglon"
    }

    fun dp(n: Int): Int = (n * a.resources.displayMetrics.density).toInt()
    fun dpf(n: Float): Float = n * a.resources.displayMetrics.density

    /** Rubik, la letra del prototipo. Si el teléfono no la puede cargar, queda la del sistema. */
    fun letra(peso: Int): Typeface = letras.getOrPut(peso) {
        try { Typeface.Builder(a.assets, "rubik.ttf").setFontVariationSettings("'wght' $peso").build() ?: Typeface.DEFAULT }
        catch (e: RuntimeException) { if (peso >= 600) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
    }

    fun ancho(arriba: Int = 12): LinearLayout.LayoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(arriba) }
    fun elastico(arriba: Int = 0): LinearLayout.LayoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(arriba) }
    fun parte(izquierda: Int = 0, peso: Float = 1f): LinearLayout.LayoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, peso).apply { leftMargin = dp(izquierda) }

    fun texto(s: CharSequence, sp: Float = 17f, peso: Int = 400, color: Int = Paleta.tinta, arriba: Int = 8): TextView = TextView(a).apply {
        text = s; textSize = sp; setTextColor(color); typeface = letra(peso); setLineSpacing(0f, 1.12f); includeFontPadding = false
        layoutParams = ancho(arriba)
    }

    fun titulo(s: CharSequence, color: Int = Paleta.tinta): TextView = texto(s, 24f, 600, color, 0).apply { letterSpacing = -0.01f }

    /** Un texto que ocupa el lugar que quede y se corta con puntos suspensivos si no entra. */
    fun textoElastico(sp: Float = 16f): TextView = texto("", sp).apply { layoutParams = elastico(8); ellipsize = TextUtils.TruncateAt.END }
    fun ajustar(t: TextView, s: CharSequence) { t.text = s; t.post { if (t.lineHeight > 0 && t.height > 0) t.maxLines = maxOf(1, t.height / t.lineHeight) } }

    private fun forma(color: Int, radio: Int, borde: Int? = null): GradientDrawable = GradientDrawable().apply { cornerRadius = dpf(radio.toFloat()); setColor(color); if (borde != null) setStroke(dp(2), borde) }

    /** Fondo redondeado que responde al toque con una onda. */
    fun fondo(color: Int, radio: Int = 16, borde: Int? = null, onda: Int = 0x33000000): Drawable =
        RippleDrawable(ColorStateList.valueOf(onda), forma(color, radio, borde), forma(Color.WHITE, radio))

    /** El fondo de un renglón que además es una barra: se llena hasta [parte], de 0 a 1. */
    fun barraDeFondo(parte: Float): Drawable {
        val lleno = android.graphics.drawable.ClipDrawable(forma(Paleta.tonal, 14), Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL).apply { level = (parte * 10000).toInt() }
        return RippleDrawable(ColorStateList.valueOf(if (Paleta.oscuro) 0x33FFFFFF else 0x33000000), android.graphics.drawable.LayerDrawable(arrayOf(forma(Paleta.panel, 14), lleno)), forma(Color.WHITE, 14))
    }

    fun boton(s: CharSequence, estilo: Estilo = Estilo.PRINCIPAL, alTocar: () -> Unit): Button = Button(a).apply {
        text = s; textSize = 17f; isAllCaps = false; typeface = letra(500); minHeight = dp(56); minimumHeight = dp(56); setPadding(dp(12), dp(4), dp(12), dp(4)); stateListAnimator = null; includeFontPadding = false
        when (estilo) {
            Estilo.PRINCIPAL -> { setTextColor(Paleta.sobrePrimario); background = fondo(Paleta.petroleo, onda = if (Paleta.oscuro) 0x33000000 else 0x55FFFFFF) }
            Estilo.TONAL -> { setTextColor(Paleta.petroleo); background = fondo(Paleta.tonal, onda = if (Paleta.oscuro) 0x33FFFFFF else 0x33000000) }
            Estilo.PELIGRO -> { setTextColor(Paleta.rojo); background = fondo(Paleta.rojoSuave) }
            Estilo.SOBRE_AMARILLO -> { setTextColor(Paleta.amarillo); background = fondo(Paleta.sobreAmarillo, onda = 0x55FFFFFF) }
            Estilo.BORDE_AMARILLO -> { setTextColor(Paleta.sobreAmarillo); background = fondo(Paleta.amarillo, borde = Paleta.sobreAmarillo) }
        }
        layoutParams = ancho()
        setOnClickListener { alTocar() }
    }

    /** Un texto subrayado que se toca: para lo secundario. */
    fun enlace(s: CharSequence, color: Int = Paleta.petroleo, alTocar: () -> Unit): Button = Button(a).apply {
        text = s; textSize = 17f; isAllCaps = false; typeface = letra(500); minHeight = dp(48); minimumHeight = dp(48); stateListAnimator = null
        setTextColor(color); paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
        background = fondo(Color.TRANSPARENT, 12, onda = 0x22000000 or (color and 0xFFFFFF))
        layoutParams = ancho(8)
        setOnClickListener { alTocar() }
    }

    /** Varias piezas repartidas en un renglón. */
    fun fila(vararg piezas: View, arriba: Int = 12): LinearLayout = LinearLayout(a).apply {
        layoutParams = ancho(arriba); gravity = Gravity.CENTER_VERTICAL
        piezas.forEachIndexed { i, b -> addView(b, parte(if (i == 0) 0 else 12, (b.layoutParams as? LinearLayout.LayoutParams)?.weight?.takeIf { it > 0 } ?: 1f)) }
    }

    /** Una caja redondeada para agrupar. */
    fun tarjeta(color: Int = Paleta.panel, radio: Int = 18, relleno: Int = 16): LinearLayout = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(relleno), dp(relleno), dp(relleno), dp(relleno)); background = forma(color, radio)
        layoutParams = ancho()
    }

    /** Una etiqueta corta con fondo de color: «Bien», «Falta». */
    fun etiqueta(s: CharSequence, letra: Int, fondo: Int): TextView = texto(s, 13f, 600, letra, 0).apply {
        background = forma(fondo, 99); setPadding(dp(10), dp(5), dp(10), dp(5)); setSingleLine()
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    }

    /** Un renglón que se toca entero: algo a la izquierda, un texto que se corta en el medio y algo a la derecha. */
    fun renglon(izquierda: View?, medio: CharSequence, derecha: CharSequence, alTocar: () -> Unit): LinearLayout = LinearLayout(a).apply {
        gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(48); setPadding(dp(16), 0, dp(16), 0); background = fondo(Paleta.panel, 14, onda = if (Paleta.oscuro) 0x33FFFFFF else 0x33000000)
        layoutParams = ancho(8); isClickable = true; isFocusable = true
        if (izquierda != null) addView(izquierda)
        addView(texto(medio, 15f, 400, Paleta.suave, 0).apply { setSingleLine(); ellipsize = TextUtils.TruncateAt.END; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(12); rightMargin = dp(8) } })
        if (derecha.isNotEmpty()) addView(texto(derecha, 16f, 600, Paleta.tinta, 0).apply { setSingleLine(); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT) })
        setOnClickListener { alTocar() }
    }

    /** Un ajuste: el nombre, cómo está ahora y una flecha. Uno por renglón, para leerlos de corrido. */
    fun ajuste(nombre: String, valor: CharSequence, alTocar: () -> Unit): LinearLayout = renglon(texto(nombre, 16f, 600, arriba = 0).apply { setSingleLine(); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT) }, valor, "›", alTocar).apply {
        minimumHeight = dp(52); layoutParams = ancho(8); (getChildAt(1) as TextView).gravity = Gravity.END; contentDescription = "$nombre: $valor"
    }

    /** Un dato con su valor a la derecha. [fuerte] para el total. [color] cuando va sobre una pared. */
    fun dato(nombre: CharSequence, valor: CharSequence, fuerte: Boolean = false, color: Int? = null): LinearLayout = LinearLayout(a).apply {
        gravity = Gravity.CENTER_VERTICAL; layoutParams = ancho(if (fuerte) 12 else 8)
        addView(texto(nombre, if (fuerte) 17f else 15f, if (fuerte) 600 else 400, color ?: if (fuerte) Paleta.tinta else Paleta.suave, 0).apply { layoutParams = parte(); maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
        addView(texto(valor, if (fuerte) 18f else 15f, if (fuerte) 700 else 500, color ?: Paleta.tinta, 0).apply { setSingleLine(); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(12) } })
    }

    /** Dos renglones en un botón: arriba chico, abajo grande. */
    fun dosRenglones(arriba: String, abajo: String): CharSequence = android.text.SpannableString("$arriba\n$abajo").apply {
        setSpan(android.text.style.RelativeSizeSpan(0.8f), 0, arriba.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(android.text.style.StyleSpan(Typeface.BOLD), arriba.length + 1, length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    /** Al revés: arriba lo que se elige, abajo qué quiere decir. */
    fun conDetalle(nombre: String, detalle: String): CharSequence = android.text.SpannableString("$nombre\n$detalle").apply {
        setSpan(android.text.style.RelativeSizeSpan(0.8f), nombre.length + 1, length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    /** Un botón de menú: qué es y cómo está. Se corta si no entra; al tocarlo se ve completo. */
    fun opcion(nombre: String, valor: String, alTocar: () -> Unit): Button = boton(if (valor.isEmpty()) nombre else dosRenglones(nombre, valor), Estilo.TONAL, alTocar).apply {
        textSize = 15f; minHeight = dp(52); minimumHeight = dp(52); maxLines = 2; ellipsize = TextUtils.TruncateAt.END; contentDescription = if (valor.isEmpty()) nombre else "$nombre: $valor"
    }

    /** Un grupo de renglones que se reparten el alto que haya, sin pasar de [max] dp entre todos: más altos ya se ven deformes. */
    fun grupo(max: Int, arriba: Int): LinearLayout = object : LinearLayout(a) {
        override fun onMeasure(ancho: Int, alto: Int) = super.onMeasure(ancho, if (MeasureSpec.getMode(alto) == MeasureSpec.EXACTLY) MeasureSpec.makeMeasureSpec(minOf(MeasureSpec.getSize(alto), dp(max)), MeasureSpec.EXACTLY) else alto)
    }.apply { orientation = LinearLayout.VERTICAL; layoutParams = elastico(arriba) }

    /** Un hueco que empuja lo que sigue hacia abajo. */
    fun resorte(): View = View(a).apply { layoutParams = elastico() }

    /**
     * Arma la pantalla: una columna del alto disponible, sin scroll. [arriba] y [abajo] pintan lo
     * que queda detrás de la barra de estado y de la de navegación, para que no se vean cortes.
     * [barra] es la de Hoy, Mes y Ajustes: queda fija abajo y la columna usa el resto.
     */
    fun pantalla(arriba: Int = Paleta.fondo, abajo: Int = Paleta.fondo, relleno: Boolean = true, animar: Boolean = true, barra: View? = null): LinearLayout {
        val todo = Columna(a).apply { orientation = LinearLayout.VERTICAL }
        val col = if (barra == null) todo else LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; todo.addView(this, elastico()); todo.addView(barra) }
        if (relleno) { col.setPadding(dp(20), dp(16), dp(20), dp(16)); col.clipToPadding = false } // un dibujo puede salirse del relleno, hasta el borde
        val marco = FrameLayout(a).apply { background = DosMitades(arriba, abajo) { if (barra == null) height / 2 else height - paddingBottom }; addView(todo, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) }
        // El fondo llega hasta los bordes de la pantalla; el contenido se corre para no quedar detrás de la
        // barra de estado, la de navegación, el recorte de la cámara ni el teclado. Se hace a mano porque
        // dejarlo en manos del sistema no dio el mismo resultado en todas las versiones de Android.
        marco.setOnApplyWindowInsetsListener { v, i -> margenes(i).let { m -> v.setPadding(m[0], m[1], m[2], m[3]) }; i }
        a.setContentView(marco)
        marco.requestApplyInsets()
        barras(claroArriba = esClaro(arriba), claroAbajo = esClaro(abajo))
        if (animaciones && animar) { col.alpha = 0f; col.translationY = dpf(6f); col.animate().alpha(1f).translationY(0f).setDuration(160).start() }
        return col
    }

    /**
     * Una hoja: el contenido va abajo, junto a sus botones y al alcance del pulgar. Lo que sobra arriba
     * es la pared, con su dibujo. Un código o la cámara usan todo el lugar: ahí no hay pared.
     */
    fun hoja(pared: View, color: Int): LinearLayout {
        val todo = pantalla(arriba = color, relleno = false); todo.setBackgroundColor(color); todo.addView(pared, elastico())
        return LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(24), dp(20), dp(16)); layoutParams = ancho(0)
            background = GradientDrawable().apply { setColor(Paleta.fondo); val r = dpf(26f); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
            setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
                override fun onChildViewAdded(p: View, x: View) { if (x.tag == GRANDE) { pared.visibility = View.GONE; layoutParams = elastico() } }
                override fun onChildViewRemoved(p: View, x: View) {}
            })
            todo.addView(this)
        }
    }

    private fun esClaro(c: Int) = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000 > 150

    /** Izquierda, arriba, derecha y abajo que ocupan las barras del sistema, el recorte y el teclado. */
    @Suppress("DEPRECATION")
    private fun margenes(i: android.view.WindowInsets): IntArray =
        if (Build.VERSION.SDK_INT >= 30) i.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout() or android.view.WindowInsets.Type.ime()).let { intArrayOf(it.left, it.top, it.right, it.bottom) }
        else intArrayOf(i.systemWindowInsetLeft, i.systemWindowInsetTop, i.systemWindowInsetRight, i.systemWindowInsetBottom)

    /** Íconos oscuros sobre fondo claro y claros sobre fondo oscuro. */
    @Suppress("DEPRECATION")
    private fun barras(claroArriba: Boolean, claroAbajo: Boolean) {
        val v = a.window.decorView
        if (Build.VERSION.SDK_INT >= 30) {
            val c = a.window.insetsController ?: return
            val s = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS; val n = android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            c.setSystemBarsAppearance((if (claroArriba) s else 0) or (if (claroAbajo) n else 0), s or n)
        } else {
            var f = v.systemUiVisibility and (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR).inv()
            if (claroArriba) f = f or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            if (claroAbajo) f = f or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            v.systemUiVisibility = f
        }
        if (Build.VERSION.SDK_INT >= 29) a.window.isNavigationBarContrastEnforced = false // sin la franja gris del sistema: el fondo ya contrasta
        if (Build.VERSION.SDK_INT < 35) { a.window.statusBarColor = Color.TRANSPARENT; a.window.navigationBarColor = Color.TRANSPARENT; a.window.setDecorFitsSystemWindowsCompat() }
    }

    @Suppress("DEPRECATION")
    private fun android.view.Window.setDecorFitsSystemWindowsCompat() {
        if (Build.VERSION.SDK_INT >= 30) setDecorFitsSystemWindows(false)
        else decorView.systemUiVisibility = decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    /** Un toque corto de vibración para confirmar lo importante. */
    fun vibrar(v: View) { v.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY) }

    private class DosMitades(private val arriba: Int, private val abajo: Int, private val corte: () -> Int) : Drawable() {
        private val p = Paint()
        override fun draw(c: Canvas) {
            val b = bounds; val y = corte().toFloat()
            p.color = arriba; c.drawRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), y, p)
            p.color = abajo; c.drawRect(b.left.toFloat(), y, b.right.toFloat(), b.bottom.toFloat(), p)
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Lo pide la clase base") override fun getOpacity(): Int = PixelFormat.OPAQUE
    }
}

/**
 * La columna de una pantalla. Como no hay scroll, con la letra del teléfono agrandada lo de abajo podría
 * quedar afuera: si no entra, primero se aprietan los espacios (nunca a menos de 8 dp), después se saca lo
 * opcional y al final la letra se achica de a poco, lo justo, y nunca menos que el tamaño normal.
 */
private class Columna(private val a: Activity) : LinearLayout(a) {
    private var escala = 1f
    private val sacadas = mutableListOf<View>(); private var antes = 0
    /** Los espacios de arriba y los altos como estaban, para devolverlos si cambia el lugar. */
    private val margenes = LinkedHashMap<View, Int>(); private val altos = LinkedHashMap<View, Int>(); private val minimos = LinkedHashMap<View, Int>()
    override fun onMeasure(ancho: Int, alto: Int) {
        val minima = 1f / a.resources.configuration.fontScale
        // Si cambió el lugar (pantalla partida, por ejemplo), lo opcional vuelve a tener su oportunidad.
        if (MeasureSpec.getMode(alto) == MeasureSpec.EXACTLY && MeasureSpec.getSize(alto) != antes) { antes = MeasureSpec.getSize(alto); sacadas.forEach { it.visibility = VISIBLE }; sacadas.clear(); airear(); altos.forEach { (v, h) -> v.layoutParams.height = h; v.requestLayout() }; altos.clear(); minimos.forEach { (v, h) -> v.minimumHeight = h }; minimos.clear() }
        if (MeasureSpec.getMode(alto) == MeasureSpec.EXACTLY) while (true) {
            super.onMeasure(ancho, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            if (measuredHeight + reserva(this) <= MeasureSpec.getSize(alto)) break
            if (acercar(this)) continue
            val sobra = opcionales(this).lastOrNull(); if (sobra != null) { sobra.visibility = GONE; sacadas += sobra; airear(); continue }
            if (apretar(this)) continue
            if (escala <= minima) break
            val nueva = maxOf(minima, escala * 0.95f); achicar(this, nueva / escala); escala = nueva
        }
        super.onMeasure(ancho, alto)
    }
    private fun opcionales(v: View): List<View> = if (v.visibility != VISIBLE) emptyList() else if (v.tag == Kit.OPCIONAL) listOf(v) else if (v is ViewGroup) (0 until v.childCount).flatMap { opcionales(v.getChildAt(it)) } else emptyList()
    private fun airear() { margenes.forEach { (v, m) -> (v.layoutParams as MarginLayoutParams).topMargin = m; v.requestLayout() }; margenes.clear() }
    private fun acercar(v: View): Boolean {
        if (v.visibility != VISIBLE) return false
        val p = v.resources.displayMetrics.density; val lp = v.layoutParams as? MarginLayoutParams; val minimo = (8 * p).toInt(); var algo = false
        if (lp != null && lp.topMargin > minimo) { margenes.putIfAbsent(v, lp.topMargin); lp.topMargin = maxOf(minimo, lp.topMargin - (2 * p).toInt()); v.requestLayout(); algo = true }
        return if (v is ViewGroup) (0 until v.childCount).map { acercar(v.getChildAt(it)) }.any { it } || algo else algo
    }
    private fun apretar(v: View): Boolean {
        val p = v.resources.displayMetrics.density; val lp = v.layoutParams
        if (v.tag == Kit.RENGLON && lp.height == 0) return if (v.minimumHeight > 40 * p) { minimos.putIfAbsent(v, v.minimumHeight); v.minimumHeight = maxOf(40 * p, v.minimumHeight - 2 * p).toInt(); true } else false
        if (v.tag == Kit.RENGLON) return if (lp.height > 20 * p) { altos.putIfAbsent(v, lp.height); lp.height = maxOf(20 * p, lp.height - 2 * p).toInt(); v.requestLayout(); true } else false
        return v is ViewGroup && (0 until v.childCount).map { apretar(v.getChildAt(it)) }.any { it }
    }
    private fun achicar(v: View, por: Float) { if (v is TextView) v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, v.textSize * por) else if (v is ViewGroup) for (i in 0 until v.childCount) achicar(v.getChildAt(i), por) }
    /** Lo que se estira no se mide solo: el dibujo y los códigos necesitan un mínimo. */
    private fun reserva(v: View): Int = when {
        v is PuertaView -> a.resources.displayMetrics.density.times(100).toInt()
        v.tag == Kit.GRANDE -> a.resources.displayMetrics.density.times(240).toInt()
        v is ViewGroup -> (0 until v.childCount).maxOfOrNull { reserva(v.getChildAt(it)) } ?: 0
        else -> 0
    }
}
