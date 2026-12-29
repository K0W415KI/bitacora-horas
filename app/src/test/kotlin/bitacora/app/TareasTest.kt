package bitacora.app

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import bitacora.calculo.Libro
import bitacora.calculo.Textos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDateTime

/**
 * Las siete tareas de quien trabaja, hechas tocando la pantalla en un Android simulado.
 * No reemplaza la prueba con una persona: confirma que cada camino existe, funciona y dice lo esperado.
 * Después de cada toque revisa la regla de diseño: ninguna pantalla tiene scroll, tampoco en un teléfono chico.
 * Nombres y horas inventados.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi") // un teléfono chico
class TareasTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var a: MainActivity

    private fun son(hora: String, dia: Int = 14) { Reloj.ahora = { LocalDateTime.parse("2026-12-%02dT%s:00".format(dia, hora)) } }

    @Before fun empezar() {
        bitacora.ui.Kit.animaciones = false
        Datos(ctx).borrarTodo(); son("08:00")
        Datos(ctx).apply { miNombre = "Ana"; suNombre = "Pablo" }
    }

    private fun abrir() { a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); sinScroll() }

    /** Lo que se muestra tiene que entrar en 360 x 568 dp: una pantalla de 640 de alto menos las barras del sistema. */
    private fun sinScroll() {
        val todas = vistas(a.window.decorView)
        assertTrue("Hay una vista con scroll", todas.none { it is android.widget.ScrollView || it is android.widget.HorizontalScrollView || it is android.widget.ListView })
        val col = ((a.findViewById<View>(android.R.id.content) as ViewGroup).getChildAt(0) as ViewGroup).getChildAt(0)
        col.measure(View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val puerta = todas.any { it is bitacora.ui.PuertaView }
        val tope = (568 - if (puerta) 130 else 0) * 2 // la puerta se estira: se le reservan al menos 130 dp
        assertTrue("No entra sin scroll: necesita ${col.measuredHeight / 2} dp y hay ${tope / 2}. Se ve: ${textos()}", col.measuredHeight <= tope)
    }
    private fun vistas(v: View): List<View> = if (v is ViewGroup) (0 until v.childCount).flatMap { vistas(v.getChildAt(it)) } + v else listOf(v)
    private fun textos(): List<String> = vistas(a.window.decorView).filterIsInstance<TextView>().map { it.text.toString() }.filter { it.isNotEmpty() }
    private fun hay(parte: String) = assertTrue("Falta «$parte». Hay: ${textos()}", textos().any { parte in it })
    private fun noHay(parte: String) = assertFalse("Sobra «$parte»", textos().any { parte in it })
    private fun tocar(texto: String) {
        // Busca el texto y toca lo primero que se pueda tocar: el botón mismo o el renglón que lo contiene.
        val t = vistas(a.window.decorView).filterIsInstance<TextView>().filter { it !is EditText }.let { l -> l.firstOrNull { it.text.toString() == texto } ?: l.firstOrNull { texto in it.text } }
            ?: error("No hay nada que diga «$texto». Hay: ${textos()}")
        var v: View = t
        while (!v.hasOnClickListeners()) v = v.parent as? View ?: error("«$texto» no se puede tocar")
        v.performClick(); shadowOf(a.mainLooper).idle(); sinScroll()
    }
    private fun tocar(texto: String, veces: Int) = repeat(veces) { tocar(texto) }
    private fun guardado() = Libro.deLineas(File(ctx.filesDir, "libro.jsonl").readText())!!
    private val hoy = "2026-12-14"

    @Test fun `primer uso - pide los dos nombres y no trae ninguno puesto`() {
        Datos(ctx).borrarTodo(); abrir()
        hay("¿Cómo te llamás?")
        assertTrue(vistas(a.window.decorView).filterIsInstance<EditText>().all { it.text.isEmpty() })
        tocar("Seguir"); hay("Completá los dos nombres.")
        vistas(a.window.decorView).filterIsInstance<EditText>().let { it[0].setText("Ana"); it[1].setText("Pablo") }
        tocar("Seguir"); hay("Listo, Ana"); hay("No usa tu ubicación")
        tocar("Empezar"); hay("Lunes 14 de diciembre"); hay("Son las 08:00"); hay("Tocá la puerta cuando llegues.")
    }

    @Test fun `tareas 1 y 2 - marcar la llegada y la salida`() {
        abrir(); tocar("Llegué")
        hay("Llegaste a las 08:00"); hay("Anotamos tu llegada: 08:00."); hay("Me voy")
        son("12:25"); tocar("Me voy")
        hay("✓ Hoy"); hay("08:00 a 12:25"); hay("cuenta como 4 h 30 min"); hay("Mi diciembre\n4 h 30 min"); noHay("Me voy")
        assertEquals("12:25", guardado().vigente(hoy)!!.tramos.single().sale)
        abrir(); hay("08:00 a 12:25"); hay("Listo por hoy"); hay("Guardado en tu teléfono.") // al volver a abrir la app sigue todo
    }

    @Test fun `tarea 3 - llegue antes de lo que marque`() {
        son("08:20"); abrir(); tocar("Llegué"); tocar("Llegué antes")
        hay("¿A qué hora llegaste?"); hay("08:20")
        tocar("+ 1 h"); tocar("Guardar"); hay("Esa hora todavía no pasó.")
        tocar("− 1 h"); noHay("Esa hora todavía no pasó."); tocar("− 5 min", 4); tocar("Guardar")
        hay("Llegaste a las 08:00"); hay("Listo: llegaste a las 08:00.")
        assertTrue("la hora se elige sin teclado", vistas(a.window.decorView).none { it is EditText })
    }

    @Test fun `tarea 4 - completar una salida olvidada, de a una pregunta por vez`() {
        Datos(ctx).cuaderno.apply { llegar("2026-12-09", "08:00", 1); llegar("2026-12-11", "08:10", 2) }
        abrir()
        hay("Falta la salida del miércoles 9"); noHay("viernes 11")
        tocar("Contestar"); hay("El miércoles 9 llegaste a las 08:00. ¿A qué hora te fuiste?"); hay("Después queda 1 más.")
        tocar("12:00")
        hay("Listo: el miércoles 9 saliste a las 12:00."); hay("Falta la salida del viernes 11")
        tocar("Contestar"); tocar("Otra hora"); hay("El viernes 11, ¿a qué hora te fuiste?"); hay("12:10")
        tocar("− 1 h", 5); tocar("Guardar"); hay("Tiene que ser después de las 08:10, cuando llegaste.")
        tocar("Volver"); tocar("Contestar"); tocar("No me acuerdo")
        hay("No pasa nada. Queda pendiente para hablarlo."); noHay("Falta la salida")
        assertTrue(guardado().vigente("2026-12-11")!!.noRecuerda)
    }

    @Test fun `tarea 5 - anotar un dia olvidado`() {
        abrir(); tocar("Mi diciembre"); hay("Esta semana no hay nada anotado."); tocar("Me olvidé de un día")
        hay("¿Qué día fue?"); tocar("Viernes 11"); hay("Viernes 11: ¿qué anotamos?"); tocar("Trabajé")
        hay("El viernes 11, ¿a qué hora llegaste?"); hay("08:00"); tocar("Guardar")
        hay("Llegaste a las 08:00. ¿A qué hora te fuiste?"); tocar("12:30"); tocar("Guardar")
        hay("Anotado: viernes 11, 08:00 a 12:30."); hay("Mi diciembre\n4 h 30 min")
        tocar("Mi diciembre"); hay("Semana del 14 al 20"); tocar("←"); hay("Semana del 7 al 13"); hay("Viernes 11"); hay("08:00 a 12:30"); hay("4 h 30 min")
        tocar("Me olvidé de un día"); noHay("Viernes 11"); tocar("Jueves 10"); tocar("Falté por enfermedad")
        hay("Anotado: jueves 10, falté por enfermedad.")
    }

    @Test fun `tarea 6 - volver a entrar el mismo dia`() {
        abrir(); tocar("Llegué"); son("12:00"); tocar("Me voy")
        son("14:00"); tocar("Volví a entrar")
        hay("Llegaste a las 14:00"); hay("Anotamos que volviste: 14:00.")
        son("15:30"); tocar("Me voy"); hay("08:00 a 12:00 y 14:00 a 15:30"); hay("5 h 30 min")
        tocar("Mi diciembre"); tocar("Lunes 14"); hay("Llegada\n08:00"); hay("Salida\n12:00"); hay("Llegada\n14:00"); hay("Salida\n15:30")
    }

    @Test fun `tarea 7 - deshacer, corregir y borrar`() {
        abrir(); tocar("Llegué"); tocar("Borrar esta llegada")
        hay("Listo, quedó como antes."); hay("Son las 08:00"); assertNull(guardado().vigente(hoy))
        tocar("Llegué"); son("12:00"); tocar("Me voy")
        son("13:00"); tocar("Mi diciembre"); tocar("Lunes 14"); tocar("Salida\n12:00"); tocar("+ 5 min", 6); tocar("Guardar")
        hay("08:00 a 12:30"); hay("Listo por hoy")
        tocar("Mi diciembre"); tocar("Lunes 14"); tocar("Borrar este día"); hay("Borramos el lunes 14."); tocar("Recuperar ese día"); hay("08:00 a 12:30")
        val l = guardado()
        assertTrue(l.integro()); assertEquals(7, l.asientos.size) // nada se pierde: cada paso quedó anotado
    }

    @Test fun `si paso mucho mas que una jornada, pregunta a que hora se fue`() {
        abrir(); tocar("Llegué"); son("20:00"); tocar("Me voy")
        hay("Son las 20:00. ¿A qué hora te fuiste?"); hay("Llegaste a las 08:00.")
        tocar("Me fui antes"); tocar("11:30"); tocar("Guardar")
        hay("✓ Hoy"); hay("08:00 a 11:30")
    }

    @Test fun `una semana llena y un dia con tres entradas entran sin scroll`() {
        Datos(ctx).cuaderno.apply {
            for (d in 7..13) anotarDia("2026-12-%02d".format(d), "08:05", "12:35", hoy, "08:00", d.toLong())
            llegar("2026-12-12", "14:00", 20); cambiarHora("2026-12-12", 1, true, "15:00", hoy, "08:00", 21)
            llegar("2026-12-12", "16:00", 22); cambiarHora("2026-12-12", 2, true, "17:10", hoy, "08:00", 23)
        }
        abrir(); tocar("Mi diciembre"); tocar("←")
        hay("Lunes 7"); hay("Domingo 13"); hay("08:05 a 12:35 y 14:00 a 15:00 y 16:00 a 17:10"); hay("6 h 30 min")
        tocar("Sábado 12"); hay("Llegada\n16:00"); hay("Salida\n17:10"); hay("Borrar este día")
        tocar("No trabajé ese día"); hay("Sábado 12: ¿qué anotamos?")
        tocar("Volver"); tocar("Ayuda"); hay("no usa tu ubicación"); tocar("Cambiar los nombres"); hay("Los nombres")
    }

    @Test fun `copiar mis horas y cambio de dia`() {
        abrir(); tocar("Llegué"); son("12:00"); tocar("Me voy"); tocar("Ayuda"); tocar("Copiar mis horas")
        val copiado = ctx.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        assertEquals("Diciembre 2026\nLunes 14: 08:00 a 12:00. 4 h\nTotal: 4 h", copiado)
        son("08:05", dia = 15); abrir()
        hay("Martes 15 de diciembre"); hay("Son las 08:05"); hay("Llegué"); hay("Mi diciembre\n4 h"); assertEquals("Lunes 14", Textos.largo(hoy))
    }

    @Test fun `los colores se leen de dia y de noche`() {
        for (oscuro in listOf(false, true)) {
            bitacora.ui.Paleta.oscuro = oscuro
            val p = bitacora.ui.Paleta; val modo = if (oscuro) "de noche" else "de día"
            fun pide(nombre: String, letra: Int, fondo: Int, minimo: Double) = assertTrue("$nombre, $modo: contraste %.1f, hace falta $minimo".format(p.contraste(letra, fondo)), p.contraste(letra, fondo) >= minimo)
            pide("texto", p.tinta, p.fondo, 7.0); pide("texto suave", p.suave, p.fondo, 4.5); pide("texto suave en tarjeta", p.suave, p.panel, 4.5); pide("texto en tarjeta", p.tinta, p.panel, 7.0)
            pide("botón principal", p.sobrePrimario, p.petroleo, 4.5); pide("botón secundario", p.petroleo, p.tonal, 4.5); pide("enlace", p.petroleo, p.fondo, 4.5)
            pide("borrar", p.rojo, p.rojoSuave, 4.5); pide("error", p.rojo, p.fondo, 4.5); pide("etiqueta verde", p.verde, p.verdeSuave, 4.5); pide("etiqueta gris", p.suave, p.tonal, 4.5)
            pide("pregunta", p.sobreAmarillo, p.amarillo, 7.0); pide("afuera", p.sobreSalmon, p.salmon, 7.0); pide("adentro", android.graphics.Color.WHITE, p.profundo, 7.0); pide("Llegué", android.graphics.Color.WHITE, p.petroleoFijo, 4.5)
        }
        bitacora.ui.Paleta.oscuro = false
    }

    @Test @Config(qualifiers = "w360dp-h640dp-night-xhdpi") fun `de noche la pantalla usa los colores oscuros y todo sigue entrando`() {
        abrir(); assertTrue(bitacora.ui.Paleta.oscuro)
        tocar("Llegué"); tocar("Llegué antes"); tocar("Guardar"); son("12:00"); tocar("Me voy"); tocar("Mi diciembre"); tocar("Lunes 14"); tocar("Volver"); tocar("Ayuda")
        hay("Tus datos quedan en este teléfono")
    }
}
