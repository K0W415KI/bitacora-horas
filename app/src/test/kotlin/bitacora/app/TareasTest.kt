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
 * Nombres y horas inventados.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TareasTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var a: MainActivity

    private fun son(hora: String, dia: Int = 14) { Reloj.ahora = { LocalDateTime.parse("2026-12-%02dT%s:00".format(dia, hora)) } }

    @Before fun empezar() {
        Datos(ctx).borrarTodo(); son("08:00")
        Datos(ctx).apply { miNombre = "Ana"; suNombre = "Pablo" }
    }

    private fun abrir() { a = Robolectric.buildActivity(MainActivity::class.java).setup().get() }
    private fun vistas(v: View): List<View> = if (v is ViewGroup) (0 until v.childCount).flatMap { vistas(v.getChildAt(it)) } + v else listOf(v)
    private fun textos(): List<String> = vistas(a.window.decorView).filterIsInstance<TextView>().map { it.text.toString() }.filter { it.isNotEmpty() }
    private fun hay(parte: String) = assertTrue("Falta «$parte». Hay: ${textos()}", textos().any { parte in it })
    private fun noHay(parte: String) = assertFalse("Sobra «$parte»", textos().any { parte in it })
    private fun tocar(texto: String) {
        val b = vistas(a.window.decorView).filterIsInstance<Button>().let { l -> l.firstOrNull { it.text.toString() == texto } ?: l.firstOrNull { texto in it.text } }
            ?: error("No hay un botón «$texto». Hay: ${textos()}")
        b.performClick(); shadowOf(a.mainLooper).idle()
    }
    private fun escribir(hora: String) { vistas(a.window.decorView).filterIsInstance<EditText>().single().setText(hora) }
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
        hay("Llegaste a las 08:00"); hay("Anotamos tu llegada: 08:00."); hay("Me voy"); hay("a Pablo le va a llegar solo")
        son("12:25"); tocar("Me voy")
        hay("✓ Hoy: 08:00 a 12:25"); hay("cuenta como 4 h 30 min"); hay("Mi diciembre"); hay("4 h 30 min"); noHay("Me voy")
        assertEquals("12:25", guardado().vigente(hoy)!!.tramos.single().sale)
        abrir(); hay("✓ Hoy: 08:00 a 12:25") // al volver a abrir la app sigue todo
    }

    @Test fun `tarea 3 - llegue antes de lo que marque`() {
        son("08:20"); abrir(); tocar("Llegué"); tocar("Llegué antes")
        hay("¿A qué hora llegaste?")
        escribir("9"); tocar("Guardar"); hay("Esa hora todavía no pasó.")
        escribir("ocho"); tocar("Guardar"); hay("Escribí la hora así: 8:30.")
        escribir("8"); tocar("Guardar")
        hay("Llegaste a las 08:00"); hay("Listo: llegaste a las 08:00.")
        tocar("Llegué antes"); tocar("− 5 min"); tocar("Guardar"); hay("Llegaste a las 07:55")
    }

    @Test fun `tarea 4 - completar una salida olvidada, de a una pregunta por vez`() {
        Datos(ctx).cuaderno.apply { llegar("2026-12-09", "08:00", 1); llegar("2026-12-11", "08:10", 2) }
        abrir()
        hay("El miércoles 9 llegaste a las 08:00. ¿A qué hora te fuiste?"); hay("Después queda 1 más."); noHay("El viernes 11 llegaste")
        tocar("12:00")
        hay("Listo: el miércoles 9 saliste a las 12:00."); hay("El viernes 11 llegaste a las 08:10. ¿A qué hora te fuiste?")
        tocar("Otra hora"); escribir("7"); tocar("Guardar"); hay("Tiene que ser después de las 08:10, cuando llegaste.")
        tocar("Volver"); tocar("No me acuerdo")
        hay("No pasa nada. Queda pendiente para hablarlo."); hay("Queda para hablarlo con Pablo"); noHay("¿A qué hora te fuiste?")
        assertTrue(guardado().vigente("2026-12-11")!!.noRecuerda)
    }

    @Test fun `tarea 5 - anotar un dia olvidado`() {
        abrir(); tocar("Me olvidé de anotar un día")
        hay("¿Qué día fue?"); tocar("Viernes 11"); hay("Viernes 11: ¿qué anotamos?"); tocar("Trabajé")
        hay("El viernes 11, ¿a qué hora llegaste?"); escribir("8"); tocar("Guardar")
        hay("Llegaste a las 08:00. ¿A qué hora te fuiste?"); tocar("12:30"); tocar("Guardar")
        hay("Anotado: viernes 11, 08:00 a 12:30."); hay("Viernes 11"); hay("4 h 30 min")
        tocar("Me olvidé de anotar un día"); noHay("Viernes 11"); tocar("Jueves 10"); tocar("Falté por enfermedad")
        hay("Anotado: jueves 10, falté por enfermedad.")
    }

    @Test fun `tarea 6 - volver a entrar el mismo dia`() {
        abrir(); tocar("Llegué"); son("12:00"); tocar("Me voy")
        son("14:00"); tocar("Volví a entrar")
        hay("Llegaste a las 14:00"); hay("Anotamos que volviste: 14:00.")
        son("15:30"); tocar("Me voy"); hay("✓ Hoy: 08:00 a 12:00 y 14:00 a 15:30"); hay("5 h 30 min")
    }

    @Test fun `tarea 7 - deshacer, corregir y borrar`() {
        abrir(); tocar("Llegué"); tocar("Borrar esta llegada")
        hay("Listo, quedó como antes."); hay("Son las 08:00"); assertNull(guardado().vigente(hoy))
        tocar("Llegué"); son("12:00"); tocar("Me voy")
        son("13:00"); tocar("Corregir"); hay("Lunes 14"); tocar("Cambiar la salida: 12:00"); escribir("12.30"); tocar("Guardar")
        hay("✓ Hoy: 08:00 a 12:30")
        tocar("Corregir"); tocar("Borrar este día"); hay("Borramos el lunes 14."); tocar("Recuperar ese día"); hay("✓ Hoy: 08:00 a 12:30")
        val l = guardado()
        assertTrue(l.integro()); assertEquals(7, l.asientos.size) // nada se pierde: cada paso quedó anotado
    }

    @Test fun `si paso mucho mas que una jornada, pregunta a que hora se fue`() {
        abrir(); tocar("Llegué"); son("20:00"); tocar("Me voy")
        hay("Son las 20:00. ¿A qué hora te fuiste?"); hay("Llegaste a las 08:00.")
        tocar("Me fui antes"); tocar("12:00"); tocar("Guardar")
        hay("✓ Hoy: 08:00 a 12:00")
    }

    @Test fun `copiar mis horas y cambio de dia`() {
        abrir(); tocar("Llegué"); son("12:00"); tocar("Me voy"); tocar("Ayuda y ajustes"); tocar("Copiar mis horas")
        val copiado = ctx.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        assertEquals("Diciembre 2026\nLunes 14: 08:00 a 12:00. 4 h\nTotal: 4 h", copiado)
        son("08:05", dia = 15); abrir()
        hay("Martes 15 de diciembre"); hay("Son las 08:05"); hay("Llegué"); hay("Lunes 14"); assertEquals("Lunes 14", Textos.largo(hoy))
    }
}
