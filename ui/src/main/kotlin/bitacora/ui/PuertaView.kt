package bitacora.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import android.view.animation.DecelerateInterpolator

/**
 * El dibujo de la puerta. Afuera: pared salmón y puerta cerrada. Adentro: pared petróleo, puerta
 * abierta y luz prendida. Mismas formas que el prototipo, sobre una grilla de 360 por 214.
 * Ocupa el lugar que le quede en la pantalla: el dibujo se achica para entrar, apoyado en el piso.
 * [apertura] va de 0 (cerrada) a 1 (abierta); [abrir] la lleva de a poco.
 */
class PuertaView(c: Context) : View(c) {
    var apertura = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val camino = Path()
    private val r = RectF()
    private var animacion: ValueAnimator? = null

    /** Deja la puerta abierta o cerrada. Con [animar], se ve cómo se mueve. */
    fun abrir(abierta: Boolean, animar: Boolean) {
        val destino = if (abierta) 1f else 0f
        animacion?.cancel()
        if (!animar || apertura == destino) { apertura = destino; return }
        animacion = ValueAnimator.ofFloat(apertura, destino).apply {
            duration = 420; interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { apertura = it.animatedValue as Float }
            start()
        }
    }

    override fun onDetachedFromWindow() { animacion?.cancel(); super.onDetachedFromWindow() }

    private fun rect(c: Canvas, x: Float, y: Float, w: Float, h: Float, color: Int, radio: Float = 0f) {
        p.color = color; r.set(x, y, x + w, y + h); c.drawRoundRect(r, radio, radio, p)
    }

    private fun poligono(c: Canvas, color: Int, vararg xy: Float) {
        camino.reset(); camino.moveTo(xy[0], xy[1]); for (i in 2 until xy.size step 2) camino.lineTo(xy[i], xy[i + 1]); camino.close()
        p.color = color; c.drawPath(camino, p)
    }

    private fun hex(s: String) = Color.parseColor(s)
    private fun mezcla(a: Int, b: Int, t: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt())

    override fun onDraw(c: Canvas) {
        val t = apertura; val adentro = t > 0.5f
        val e = minOf(width / 360f, height / 214f)
        c.save(); c.translate((width - 360 * e) / 2, height - 214 * e); c.scale(e, e)
        val luz = hex("#FFF3CF")
        // Piso
        rect(c, -400f, 196f, 1200f, 18f, mezcla(hex("#E2967E"), hex("#07292D"), t))
        // Ventana: se prende la luz
        rect(c, 22f, 56f, 76f, 84f, Color.WHITE, 4f)
        rect(c, 29f, 63f, 62f, 70f, mezcla(hex("#9CCFD3"), luz, t))
        rect(c, 57f, 63f, 6f, 70f, Color.WHITE); rect(c, 29f, 95f, 62f, 6f, Color.WHITE)
        rect(c, 16f, 140f, 88f, 9f, Color.WHITE, 2f)
        // Marco y lo que se ve adentro
        rect(c, 124f, 8f, 112f, 190f, Color.WHITE, 5f)
        rect(c, 133f, 17f, 94f, 181f, luz)
        rect(c, 179f, 17f, 2f, 26f, hex("#3B2A00")); p.color = hex("#F2C14E"); c.drawCircle(180f, 54f, 13f, p) // lámpara
        rect(c, 157f, 149f, 6f, 49f, hex("#8A5514")); rect(c, 197f, 149f, 6f, 49f, hex("#8A5514")); rect(c, 154f, 149f, 52f, 6f, hex("#8A5514")) // mesa
        if (t > 0f) { p.color = luz; p.alpha = (255 * t).toInt(); camino.reset(); camino.moveTo(133f, 198f); camino.lineTo(227f, 198f); camino.lineTo(247f, 214f); camino.lineTo(113f, 214f); camino.close(); c.drawPath(camino, p); p.alpha = 255 }
        // La hoja gira sobre su borde derecho: cerrada tapa el hueco; abierta queda de canto, hacia afuera.
        val izq = 133f + (227f - 133f) * t; val der = 227f + (265f - 227f) * t
        val caida = 16f * t // el borde que se aleja se ve más abajo
        val hoja = mezcla(hex("#0B4F56"), hex("#57AAB2"), t); val panel = mezcla(hex("#083C42"), hex("#3B8B93"), t)
        if (t < 1f) poligono(c, hoja, izq, 17f, 227f, 17f, 227f, 198f, izq, 198f) // la parte que todavía tapa el hueco
        if (t > 0f) poligono(c, hoja, 227f, 17f, der, 17f + caida, der, 198f + caida * 0.45f, 227f, 198f)
        if (t < 0.05f) {
            rect(c, 145f, 32f, 70f, 62f, panel, 3f); rect(c, 145f, 108f, 70f, 74f, panel, 3f)
            p.color = Color.WHITE; c.drawCircle(217f, 101f, 5.5f, p)
        } else if (t >= 1f) {
            poligono(c, panel, 235f, 38f, 257f, 47f, 257f, 103f, 235f, 97f); poligono(c, panel, 235f, 112f, 257f, 118f, 257f, 186f, 235f, 181f)
            p.color = Color.WHITE; c.drawCircle(258f, 111f, 4f, p)
        }
        if (!adentro) { p.color = hex("#7A4A21"); p.alpha = (255 * (1 - 2 * t)).toInt(); r.set(138f, 198f, 222f, 207f); c.drawRoundRect(r, 2f, 2f, p); p.alpha = 255 } // felpudo
        // Maceta
        poligono(c, Color.WHITE, 285f, 200f, 278f, 160f, 328f, 160f, 321f, 200f)
        p.color = mezcla(hex("#2F7D46"), hex("#6FBF85"), t)
        for ((x, y, giro) in listOf(Triple(286f, 138f, -35f), Triple(304f, 124f, 0f), Triple(322f, 140f, 35f))) {
            c.save(); c.rotate(giro, x, y); r.set(x - 9f, y - 26f, x + 9f, y + 26f); c.drawOval(r, p); c.restore()
        }
        c.restore()
    }
}
