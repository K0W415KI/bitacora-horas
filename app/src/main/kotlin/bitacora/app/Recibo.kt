package bitacora.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import bitacora.calculo.Calculo
import bitacora.calculo.Cuentas
import bitacora.calculo.Textos
import bitacora.nucleo.Rol
import org.json.JSONObject
import java.io.OutputStream
import java.time.LocalDate

/** Lo que el recibo pide y la app no usa para nada más. Queda cifrado en el teléfono de quien paga y no se envía. */
data class DatosRecibo(val empleador: String, val cuit: String, val domicilio: String, val trabaja: String, val cuil: String, val art: String = "") {
    fun json(): JSONObject = JSONObject().put("e", empleador).put("c", cuit).put("d", domicilio).put("t", trabaja).put("l", cuil).put("a", art)
    val completo: Boolean get() = listOf(empleador, cuit, domicilio, trabaja, cuil).all { it.isNotEmpty() }
    companion object {
        fun de(j: JSONObject) = DatosRecibo(j.optString("e"), j.optString("c"), j.optString("d"), j.optString("t"), j.optString("l"), j.optString("a"))
    }
}

/**
 * El recibo de sueldo de un mes cerrado: una hoja A4 con el original arriba y el duplicado abajo.
 * Desde mayo de 2026 el obligatorio es el electrónico de ARCA (RG 5850/2026): este lo acompaña, y lo dice.
 */
object Recibo {
    /** Los renglones de la remuneración, que suman justo el total. */
    fun conceptos(v: Vinculo, mes: String, aguinaldo: Boolean): List<Pair<String, Double>> {
        val q = v.cuentas!!; val cierre = q.casa.cierres.getValue(mes); val l = cierre.l
        if (aguinaldo) return listOf("Aguinaldo, ${cuota(mes)} cuota" to q.aguinaldo(mes, Reloj.hoy()))
        return listOf("Básico" to l.basico, "Feriados trabajados" to l.recargo, "Horas extra" to l.extra, "Antigüedad ${Textos.numero(l.pctAntiguedad)}%" to l.antiguedad, "Viáticos" to l.viaticos, "Suma por única vez" to l.unica)
            .filterIndexed { i, x -> i == 0 || x.second != 0.0 } + cierre.llevado.filterValues { it != 0.0 }.map { (m, x) -> "Ajuste de ${Textos.mes("$m-01")}" to x }
    }
    fun total(v: Vinculo, mes: String, aguinaldo: Boolean): Double = Calculo.r2(conceptos(v, mes, aguinaldo).sumOf { it.second })
    fun llevaAguinaldo(mes: String) = mes.substring(5).let { it == "06" || it == "12" }
    fun cuota(mes: String) = if (mes.substring(5) <= "06") "primera" else "segunda"

    /** El tramo de horas por semana que usa ARCA: por los días habituales o, si no hay, por el promedio del mes. */
    fun semanales(habituales: Map<Int, Double>, horasMes: Double, diasMes: Int): String =
        (if (habituales.isNotEmpty()) habituales.values.sum() else horasMes * 7 / diasMes).let { if (it < 12) "Menos de 12 horas" else if (it < 16) "De 12 a menos de 16 horas" else "16 horas o más" }

    fun escribir(o: OutputStream, v: Vinculo, mes: String, aguinaldo: Boolean) {
        require(v.rol == Rol.RECIBE); val d = v.recibo!!
        val doc = PdfDocument(); val hoja = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        copia(hoja.canvas, 0f, "Original", v, d, mes, aguinaldo)
        hoja.canvas.drawLine(24f, 421f, 571f, 421f, Paint().apply { color = Color.GRAY; strokeWidth = 0.6f; pathEffect = android.graphics.DashPathEffect(floatArrayOf(4f, 4f), 0f); style = Paint.Style.STROKE })
        copia(hoja.canvas, 421f, "Duplicado", v, d, mes, aguinaldo)
        doc.finishPage(hoja); doc.writeTo(o); doc.close()
    }

    private fun copia(c: Canvas, y0: Float, cual: String, v: Vinculo, d: DatosRecibo, mes: String, aguinaldo: Boolean) {
        val casa = v.casa!!; val l = casa.cierres.getValue(mes).l; val r = casa.reglasDe(mes); val fin = Cuentas.fin(mes)
        fun fecha(f: String) = f.split('-').reversed().joinToString("/")
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        /** Si no entra, se achica: un domicilio largo no puede pisar lo de al lado. */
        fun texto(t: String, x: Float, y: Float, sp: Float = 9f, fuerte: Boolean = false, ancho: Float = 520f, alinear: Paint.Align = Paint.Align.LEFT, color: Int = Color.BLACK) {
            p.typeface = if (fuerte) Typeface.DEFAULT_BOLD else Typeface.DEFAULT; p.color = color; p.textAlign = alinear; p.textSize = sp
            val w = p.measureText(t); if (w > ancho) p.textSize = sp * ancho / w
            c.drawText(t, x, y0 + y, p)
        }
        val izq = 36f; val der = 384f; val fdo = 559f
        texto("RECIBO DE SUELDO", 297f, 32f, 12f, true, alinear = Paint.Align.CENTER); texto(cual, fdo, 32f, 8f, ancho = 90f, alinear = Paint.Align.RIGHT, color = Color.DKGRAY)
        val periodo = "${Textos.mes("$mes-01").replaceFirstChar { it.uppercase() }} ${mes.take(4)}"
        texto("Liquidación correspondiente al período: " + if (aguinaldo) "aguinaldo, ${cuota(mes)} cuota de ${mes.take(4)}" else periodo, 297f, 47f, 10.5f, alinear = Paint.Align.CENTER)

        texto("Datos del empleador", izq, 68f, 10.5f, true)
        texto("Apellido y nombre: ${d.empleador}", izq, 82f, ancho = 335f); texto("CUIT/CUIL: ${d.cuit}", der, 82f, ancho = 175f)
        texto("Domicilio laboral: ${d.domicilio}", izq, 95f, ancho = 335f); if (d.art.isNotEmpty()) texto("ART contratada: ${d.art}", der, 95f, ancho = 175f)

        texto("Datos de quien trabaja", izq, 115f, 10.5f, true); texto("Fecha de ingreso: ${fecha(r.ingreso)}", der, 115f, fuerte = true, ancho = 175f)
        texto("Apellido y nombre: ${d.trabaja}", izq, 129f, ancho = 335f); texto("CUIL: ${d.cuil}", der, 129f, ancho = 175f)
        texto("Obra social: Personal Auxiliar de Casas Particulares", izq, 142f, ancho = 335f)

        texto("Detalle del período", izq, 162f, 10.5f, true)
        texto("Desde: ${fecha(maxOf("$mes-01", r.ingreso))}   Hasta: ${fecha(fin)}", der, 162f, fuerte = true, ancho = 175f)
        texto("Categoría profesional: ${casa.acuerdo.categoria.nombre}", izq, 176f, ancho = 335f); texto("Condición: Activo", der, 176f, ancho = 175f)
        texto("Modalidad de prestación: ${if (casa.acuerdo.conRetiro) "Con retiro" else "Sin retiro"}", izq, 189f, ancho = 335f); texto("Horas semanales: ${semanales(casa.habituales, l.horas, fin.takeLast(2).toInt())}", der, 189f, ancho = 175f)
        texto("Modalidad de liquidación: Mensual", izq, 202f, ancho = 335f); if (!aguinaldo) texto("Total de horas: ${Textos.horas(l.horas)}", der, 202f, ancho = 175f)
        texto("N.º de comprobante de pago de aportes y contribuciones: ..............................................", izq, 215f, ancho = 520f)

        texto("Detalle de la remuneración", izq, 235f, 10.5f, true)
        val borde = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.8f }
        c.drawRoundRect(izq, y0 + 242f, 320f, y0 + 336f, 5f, 5f, borde); c.drawRoundRect(332f, y0 + 242f, fdo, y0 + 336f, 5f, 5f, borde)
        val lista = conceptos(v, mes, aguinaldo); val paso = minOf(12.5f, 68f / lista.size); val chica = minOf(9f, paso * 0.85f)
        lista.forEachIndexed { i, (n, x) -> val y = 254f + i * paso; texto(n, 46f, y, chica, ancho = 150f); texto(Textos.plata(x, 2), 312f, y, chica, ancho = 100f, alinear = Paint.Align.RIGHT) }
        c.drawLine(izq, y0 + 318f, 320f, y0 + 318f, borde); val t = total(v, mes, aguinaldo)
        texto("Total", 46f, 330f, 10f, true); texto(Textos.plata(t, 2), 312f, 330f, 10f, true, 130f, Paint.Align.RIGHT)
        texto("Observaciones", 445f, 254f, 9f, true, alinear = Paint.Align.CENTER)
        if (!aguinaldo) texto("Valor hora al cierre: ${Textos.plata(casa.valorEn(fin), 2)}", 445f, 268f, 8f, ancho = 210f, alinear = Paint.Align.CENTER)

        texto("Son pesos ${Textos.enLetras(t)}.", izq, 350f, 9f, true)
        texto("Lugar y fecha: ........................................................", izq, 370f)
        val firma = Paint(borde).apply { strokeWidth = 0.6f }
        c.drawLine(izq, y0 + 393f, 200f, y0 + 393f, firma); c.drawLine(395f, y0 + 393f, fdo, y0 + 393f, firma)
        texto("Firma de quien paga", 118f, 402f, 7.5f, alinear = Paint.Align.CENTER, color = Color.DKGRAY); texto("Recibí conforme: firma de quien trabaja", 477f, 402f, 7.5f, alinear = Paint.Align.CENTER, color = Color.DKGRAY)
        texto("Comprobante interno. Desde mayo de 2026, el recibo obligatorio es el electrónico que se emite en ARCA, servicio «Personal de Casas Particulares».", 297f, 413f, 6.5f, alinear = Paint.Align.CENTER, color = Color.DKGRAY)
    }
}
