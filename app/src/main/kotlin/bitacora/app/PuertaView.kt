package bitacora.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/**
 * El dibujo de la puerta. Afuera: pared salmón y puerta cerrada. Adentro: pared petróleo, puerta
 * abierta y luz prendida. Mismas formas que el prototipo, sobre una grilla de 360 por 214.
 */
class PuertaView(c: Context) : View(c) {
    var abierta = false
        set(v) { field = v; invalidate() }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val camino = Path()
    private val r = RectF()

    override fun onMeasure(ancho: Int, alto: Int) {
        val w = MeasureSpec.getSize(ancho)
        setMeasuredDimension(w, minOf(w * 214 / 360, (260 * resources.displayMetrics.density).toInt()))
    }

    private fun rect(c: Canvas, x: Float, y: Float, w: Float, h: Float, color: Int, radio: Float = 0f) {
        p.color = color; r.set(x, y, x + w, y + h); c.drawRoundRect(r, radio, radio, p)
    }

    private fun poligono(c: Canvas, color: Int, vararg xy: Float) {
        camino.reset(); camino.moveTo(xy[0], xy[1]); for (i in 2 until xy.size step 2) camino.lineTo(xy[i], xy[i + 1]); camino.close()
        p.color = color; c.drawPath(camino, p)
    }

    private fun hex(s: String) = Color.parseColor(s)

    override fun onDraw(c: Canvas) {
        val e = minOf(width / 360f, height / 214f)
        c.save(); c.translate((width - 360 * e) / 2, height - 214 * e); c.scale(e, e)
        // Piso
        rect(c, -400f, 196f, 1200f, 18f, hex(if (abierta) "#07292D" else "#E2967E"))
        // Ventana
        rect(c, 22f, 56f, 76f, 84f, Color.WHITE, 4f)
        rect(c, 29f, 63f, 62f, 70f, hex(if (abierta) "#FFF3CF" else "#9CCFD3"))
        rect(c, 57f, 63f, 6f, 70f, Color.WHITE); rect(c, 29f, 95f, 62f, 6f, Color.WHITE)
        rect(c, 16f, 140f, 88f, 9f, Color.WHITE, 2f)
        // Marco y hueco de la puerta
        rect(c, 124f, 8f, 112f, 190f, Color.WHITE, 5f)
        rect(c, 133f, 17f, 94f, 181f, hex(if (abierta) "#FFF3CF" else "#0B4F56"))
        if (abierta) {
            poligono(c, hex("#FFF3CF"), 133f, 198f, 227f, 198f, 247f, 214f, 113f, 214f) // luz en el piso
            rect(c, 179f, 17f, 2f, 26f, hex("#3B2A00")); p.color = hex("#F2C14E"); c.drawCircle(180f, 54f, 13f, p) // lámpara
            rect(c, 157f, 149f, 6f, 49f, hex("#8A5514")); rect(c, 197f, 149f, 6f, 49f, hex("#8A5514")); rect(c, 154f, 149f, 52f, 6f, hex("#8A5514")) // mesa
            poligono(c, hex("#57AAB2"), 227f, 17f, 265f, 33f, 265f, 205f, 227f, 198f) // hoja abierta
            poligono(c, hex("#3B8B93"), 235f, 38f, 257f, 47f, 257f, 103f, 235f, 97f); poligono(c, hex("#3B8B93"), 235f, 112f, 257f, 118f, 257f, 186f, 235f, 181f)
            p.color = Color.WHITE; c.drawCircle(258f, 111f, 4f, p)
        } else {
            rect(c, 145f, 32f, 70f, 62f, hex("#083C42"), 3f); rect(c, 145f, 108f, 70f, 74f, hex("#083C42"), 3f)
            p.color = Color.WHITE; c.drawCircle(217f, 101f, 5.5f, p)
            rect(c, 138f, 198f, 84f, 9f, hex("#7A4A21"), 2f) // felpudo
        }
        // Maceta
        poligono(c, Color.WHITE, 285f, 200f, 278f, 160f, 328f, 160f, 321f, 200f)
        p.color = hex(if (abierta) "#6FBF85" else "#2F7D46")
        for ((x, y, giro) in listOf(Triple(286f, 138f, -35f), Triple(304f, 124f, 0f), Triple(322f, 140f, 35f))) {
            c.save(); c.rotate(giro, x, y); r.set(x - 9f, y - 26f, x + 9f, y + 26f); c.drawOval(r, p); c.restore()
        }
        c.restore()
    }
}
