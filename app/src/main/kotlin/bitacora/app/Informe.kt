package bitacora.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import bitacora.calculo.Textos
import java.io.OutputStream

/** El mes en un PDF de una o más hojas A4: los días, el cálculo y la constancia del registro. */
object Informe {
    /** Corta un texto en renglones que entran en [ancho], sin partir palabras. */
    internal fun partir(t: String, ancho: Float, medir: (String) -> Float): List<String> {
        val r = ArrayList<String>(); var x = ""
        for (w in t.split(' ')) { val y = if (x.isEmpty()) w else "$x $w"; if (x.isBlank() || medir(y) <= ancho) x = y else { r += x; x = w } }
        return r + x
    }

    fun escribir(o: OutputStream, v: Vinculo, mes: String) {
        val casa = v.casa!!; val q = v.cuentas!!; val cierre = casa.cierres[mes]; val l = cierre?.l ?: q.liquidar(mes); val aj = cierre?.llevado ?: q.ajustesPendientes(mes)
        val doc = PdfDocument(); var n = 0; lateinit var hoja: PdfDocument.Page; lateinit var c: Canvas; var y = 0f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 11f }; val f = Paint(p).apply { typeface = Typeface.DEFAULT_BOLD }
        fun nueva() { if (n > 0) doc.finishPage(hoja); n++; hoja = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, n).create()); c = hoja.canvas; y = 56f }
        fun linea(izq: String, der: String = "", q0: Paint = p, alto: Float = 17f) {
            val t = partir(izq, 499f - 12f - if (der.isEmpty()) 0f else q0.measureText(der) + 12f, q0::measureText); val paso = q0.textSize * 1.35f
            if (y + paso * (t.size - 1) > 790) nueva()
            if (der.isNotEmpty()) c.drawText(der, 547f - q0.measureText(der), y, q0)
            t.forEachIndexed { i, x -> c.drawText(x, if (i == 0) 48f else 60f, y, q0); if (i < t.size - 1) y += paso }; y += alto
        }
        nueva(); linea("Horas de ${casa.trabaja} en ${casa.nombre}", q0 = Paint(f).apply { textSize = 17f }, alto = 24f)
        linea("${Textos.mes("$mes-01").replaceFirstChar { it.uppercase() }} de ${mes.take(4)}, ${if (cierre != null) "cerrado el ${cierre.fecha.split('-').reversed().joinToString("/")}" else "estimado al ${Reloj.hoy().split('-').reversed().joinToString("/")}"}", alto = 28f)
        val red = v.redondeo(mes)
        q.dias(mes).forEach { d -> linea("${Textos.largo(d.fecha)}   ${Textos.detalleOtro(d)}" + if (v.nodo.libro.corregido(d.fecha) && v.nodo.libro.correccion(d.fecha) > 0) "  (corregido)" else "", Textos.cuenta(d, red).removePrefix("cuenta como ")) }
        y += 12f; linea("Horas", Textos.horas(l.horas), f)
        fun m(t: String, x: Double) { if (x != 0.0) linea(t, Textos.plata(x, 2)) }
        m("Horas por valor hora", l.basico); m("Recargo por feriado trabajado", l.recargo); m("Recargo por horas extra", l.extra); m("Antigüedad ${Textos.numero(l.pctAntiguedad)}%", l.antiguedad); m("Viáticos", l.viaticos); m("Suma por única vez", l.unica)
        aj.forEach { (x, t) -> m("Ajuste de ${Textos.mes("$x-01")}", t) }
        linea("Total", Textos.plata(q.total(mes), 2), Paint(f).apply { textSize = 13f }, 26f)
        val chica = Paint(p).apply { textSize = 8.5f; color = Color.DKGRAY }
        linea("Cálculo orientativo con la escala que publica ARCA. No es un recibo de sueldo. Esta app no pertenece a ARCA ni al Estado.", q0 = chica, alto = 12f)
        v.nodo.estado.sello.split('|').takeIf { it.size == 3 }?.let { linea("Registro firmado por el teléfono de ${casa.trabaja}: asiento ${it[0]}, huella ${it[1]}", q0 = chica, alto = 12f) }
        doc.finishPage(hoja); doc.writeTo(o); doc.close()
    }
}
