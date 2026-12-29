package bitacora.app

import android.view.View
import android.widget.EditText
import android.widget.TextView
import bitacora.nucleo.Rol
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import kotlin.random.Random

/**
 * Alguien que toca cualquier cosa, miles de veces y en los dos papeles. En cada pantalla mira que no se cierre,
 * que entre sin scroll, que no haya textos rotos y que siempre se pueda volver al principio.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class RecorridoTest : Base() {
    private val roto = Regex("null|NaN|Infinity|kotlin\\.|bitacora\\.|\\$\\{|\\{|\\}|@[0-9a-f]{5,}")

    private fun recorrer(semilla: Int, pasos: Int, armar: () -> Unit) {
        val azar = Random(semilla); var ya = LocalDateTime.parse("2026-12-14T08:00:00"); Reloj.ahora = { ya }; val camino = ArrayList<String>(); conPermisos(); armar(); abrir()
        fun nombre(v: View): String = (v.contentDescription ?: (v as? TextView)?.text?.ifEmpty { null } ?: vistas(v).filterIsInstance<TextView>().joinToString(" ") { it.text }).toString().replace("\n", " ").take(50)
        fun mirar() {
            sinScroll(); textos().forEach { t -> assertTrue("Texto roto: «$t»", !roto.containsMatchIn(t)) }
            Datos.elegido(ctx)?.let { v -> if (a.atras == null) { if (v.rol == Rol.ENVIA) noHay("A pagar") else { noHay("Llegué"); noHay("Me voy") } } }
        }
        try {
            repeat(pasos) { n ->
                if (azar.nextInt(12) == 0) { ya = ya.plusMinutes(azar.nextLong(1, 300)); camino += "(${ya.toString().drop(5).take(11)})" }
                if (azar.nextInt(20) == 0) Datos.de(ctx, Rol.ENVIA).filter { it.nodo.vinculado }.forEach { t -> Datos.de(ctx, Rol.RECIBE).filter { it.nodo.vinculado }.forEach { p ->
                    p.nodo.llaves!!.abrir("paquete", t.nodo.llaves!!.cifrar("paquete", Sincro.mensaje(ctx, t)))?.let { Sincro.llego(ctx, p, it, "prueba") }
                    t.nodo.llaves!!.abrir("paquete", p.nodo.llaves!!.cifrar("paquete", Sincro.mensaje(ctx, p)))?.let { Sincro.llego(ctx, t, it, "prueba") }
                } }
                vistas(a.window.decorView).filterIsInstance<EditText>().forEach { e -> if (azar.nextInt(3) > 0) e.setText(listOf("Luz", "Eva", "Ana", "María de los Ángeles Fern", "9", " ").random(azar)) }
                val l = vistas(a.window.decorView).filter { it.hasOnClickListeners() && it !is EditText }
                assertTrue("Pantalla sin salida: ${textos()}", l.isNotEmpty())
                val x = l.random(azar); camino += nombre(x); x.performClick(); shadowOf(a.mainLooper).idle(); mirar()
                if (n % 30 == 29) { var i = 0; while (a.atras != null) { assertTrue("No se puede volver al principio desde ${textos()}", i++ < 12); a.atras!!(); mirar() }; camino += "|| inicio" }
            }
        } catch (e: Throwable) { throw AssertionError("Semilla $semilla. ${e.message}\nCamino: ${camino.takeLast(25).joinToString(" > ")}", e) }
    }

    @Test fun `desde cero`() = (1..6).forEach { s -> preparar(); recorrer(s, 400) {} }
    @Test fun `quien trabaja`() = (11..16).forEach { s -> preparar(); recorrer(s, 500) { val (t, p) = par(); pasar(p, t); Datos.elegir(ctx, t) } }
    @Test fun `quien paga`() = (21..26).forEach { s -> preparar(); recorrer(s, 500) { val (t, p) = par(); pasar(p, t); t.cuaderno.let { }; pasar(t, p); Datos.elegir(ctx, p) } }
    @Test fun `con varios de cada lado`() = (31..36).forEach { s -> preparar(); recorrer(s, 500) { val (t, p) = par(); pasar(p, t); Datos.nuevo(ctx, Rol.ENVIA, "Ana", "Eva"); Datos.nuevo(ctx, Rol.RECIBE, "Pablo", "Luz", casa().copy(trabaja = "Luz")); Datos.elegir(ctx, t) } }
}
