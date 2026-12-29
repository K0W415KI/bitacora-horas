package bitacora.app

import android.content.ClipboardManager
import android.view.View
import android.widget.EditText
import bitacora.calculo.Libro
import bitacora.calculo.Textos
import bitacora.nucleo.Rol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Las siete tareas de quien trabaja, hechas tocando la pantalla en un Android simulado.
 * No reemplaza la prueba con una persona: confirma que cada camino existe, funciona y dice lo esperado.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi") // un teléfono chico
class TareasTest : Base() {
    private lateinit var v: Vinculo
    @Before fun empezar() { v = trabajadora() }
    private fun guardado(): Libro = Libro.deLineas(File(ctx.filesDir, "v/${v.id}/libro.jsonl").readText())!!

    @Test fun `la primera version pasa a ser la primera casa`() {
        val lineas = v.cuaderno.run { llegar(hoy, "08:00", 1); libro.lineas() }; Datos.olvidarTodo(ctx)
        File(ctx.filesDir, "libro.jsonl").writeText(lineas); ctx.getSharedPreferences("bitacora", 0).edit().putString("yo", "Ana").putString("otro", "Pablo").commit(); Datos.soltar()
        val m = Datos.vinculos(ctx).single(); assertEquals("Ana", m.yo); assertEquals(Rol.ENVIA, m.rol); assertTrue(m.trabajando); Datos.soltar()
        assertEquals(1, Datos.vinculos(ctx).size); abrir(); hay("Llegaste a las 08:00", "Vincular con el teléfono de Pablo")
    }

    @Test fun `tareas 1 y 2 - marcar la llegada y la salida`() {
        abrir(); tocar("Llegué")
        hay("Llegaste a las 08:00"); hay("Anotamos tu llegada: 08:00."); hay("Me voy")
        son("12:25"); tocar("Me voy")
        hay("Listo por hoy"); hay("08:00 a 12:25"); hay("cuenta como 4 h 30 min"); hay("Diciembre, hasta hoy", "4 h 30 min"); noHay("Me voy")
        assertEquals("12:25", guardado().vigente(hoy)!!.tramos.single().sale)
        abrir(); hay("08:00 a 12:25"); hay("Listo por hoy"); hay("Vincular con el teléfono de Pablo") // al volver a abrir la app sigue todo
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
        v.cuaderno.apply { llegar("2026-12-09", "08:00", 1); llegar("2026-12-11", "08:10", 2) }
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
        abrir(); tocar("Mes"); assertEquals("sin anotar", enCalendario("Viernes 11")); assertEquals("todavía no llegó", enCalendario("Martes 15")); tocar("Viernes 11"); hay("Viernes 11: ¿qué anotamos?"); tocar("Trabajé")
        hay("El viernes 11, ¿a qué hora llegaste?"); hay("08:00"); tocar("Guardar")
        hay("Llegaste a las 08:00. ¿A qué hora te fuiste?"); tocar("12:30"); tocar("Guardar")
        hay("Anotado: viernes 11, 08:00 a 12:30."); hay("Diciembre, hasta hoy", "4 h 30 min")
        tocar("Mes"); hay("4,5 h"); assertEquals("08:00 a 12:30. 4 h 30 min", enCalendario("Viernes 11")); tocar("Viernes 11"); hay("Llegada\n08:00"); tocar("Volver"); hay("Mi diciembre")
        tocar("Jueves 10"); tocar("Falté por enfermedad")
        hay("Anotado: jueves 10, falté por enfermedad.")
    }

    @Test fun `tarea 6 - volver a entrar el mismo dia`() {
        abrir(); tocar("Llegué"); son("12:00"); tocar("Me voy")
        son("14:00"); tocar("Volví a entrar")
        hay("Llegaste a las 14:00"); hay("Anotamos que volviste: 14:00.")
        son("15:30"); tocar("Me voy"); hay("08:00 a 12:00\n14:00 a 15:30"); hay("5 h 30 min")
        tocar("Mes"); tocar("Lunes 14"); hay("Llegada\n08:00"); hay("Salida\n12:00"); hay("Llegada\n14:00"); hay("Salida\n15:30")
    }

    @Test fun `tarea 7 - deshacer, corregir y borrar`() {
        abrir(); tocar("Llegué"); tocar("Borrar esta llegada")
        hay("Listo, quedó como antes."); hay("Llegué"); assertNull(guardado().vigente(hoy))
        tocar("Llegué"); son("12:00"); tocar("Me voy")
        son("13:00"); tocar("Mes"); tocar("Lunes 14"); tocar("Salida\n12:00"); tocar("+ 5 min", 6); tocar("Guardar")
        hay("08:00 a 12:30"); hay("Listo por hoy")
        tocar("Mes"); tocar("Lunes 14"); tocar("Borrar este día"); hay("Borramos el lunes 14."); tocar("Recuperar ese día"); hay("08:00 a 12:30")
        val l = guardado()
        assertTrue(l.integro()); assertEquals(7, l.asientos.size) // nada se pierde: cada paso quedó anotado
    }

    @Test fun `si paso mucho mas que una jornada, pregunta a que hora se fue`() {
        abrir(); tocar("Llegué"); son("20:00"); tocar("Me voy")
        hay("Son las 20:00. ¿A qué hora te fuiste?"); hay("Llegaste a las 08:00.")
        tocar("Me fui antes"); tocar("11:30"); tocar("Guardar")
        hay("Listo por hoy"); hay("08:00 a 11:30")
    }

    @Test fun `una semana llena y un dia con tres entradas entran sin scroll`() {
        v.cuaderno.apply {
            for (d in 7..13) anotarDia("2026-12-%02d".format(d), "08:05", "12:35", hoy, "08:00", d.toLong())
            llegar("2026-12-12", "14:00", 20); cambiarHora("2026-12-12", 1, true, "15:00", hoy, "08:00", 21)
            llegar("2026-12-12", "16:00", 22); cambiarHora("2026-12-12", 2, true, "17:10", hoy, "08:00", 23)
        }
        abrir(); tocar("Mes")
        enCalendario("Lunes 7"); enCalendario("Domingo 13"); assertEquals("08:05 a 12:35 y 14:00 a 15:00 y 16:00 a 17:10. cuenta como 6 h 30 min", enCalendario("Sábado 12")); hay("6,5 h")
        tocar("Sábado 12"); hay("Llegada\n16:00"); hay("Salida\n17:10"); hay("Borrar este día")
        tocar("No trabajé ese día"); hay("Sábado 12: ¿qué anotamos?")
        tocar("Volver", "Volver", "Volver"); tocar("Ajustes", "Mis datos"); hay("No usa tu ubicación"); tocar("Volver", "Nombres"); hay("Nombre de quien te paga")
    }

    @Test fun `copiar mis horas y cambio de dia`() {
        abrir(); tocar("Llegué"); son("12:00"); tocar("Me voy"); tocar("Ajustes", "Más"); tocar("Copiar")
        val copiado = ctx.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        assertEquals("Diciembre 2026\nLunes 14: 08:00 a 12:00, 4 h\nTotal: 4 h", copiado)
        son("08:05", dia = 15); abrir()
        hay("Martes 15", "Casa de Pablo", "Llegué", "Diciembre, hasta hoy", "4 h"); assertEquals("Lunes 14", Textos.largo(hoy))
    }

    @Test fun `los colores se leen de dia y de noche`() {
        for (oscuro in listOf(false, true)) {
            bitacora.ui.Paleta.oscuro = oscuro
            val p = bitacora.ui.Paleta; val modo = if (oscuro) "de noche" else "de día"
            fun pide(nombre: String, letra: Int, fondo: Int, minimo: Double) = assertTrue("$nombre, $modo: contraste %.1f, hace falta $minimo".format(p.contraste(letra, fondo)), p.contraste(letra, fondo) >= minimo)
            pide("texto", p.tinta, p.fondo, 7.0); pide("texto suave", p.suave, p.fondo, 4.5); pide("texto suave en tarjeta", p.suave, p.panel, 4.5); pide("texto en tarjeta", p.tinta, p.panel, 7.0)
            pide("botón principal", p.sobrePrimario, p.petroleo, 4.5); pide("botón secundario", p.petroleo, p.tonal, 4.5); pide("enlace", p.petroleo, p.fondo, 4.5)
            pide("borrar", p.rojo, p.rojoSuave, 4.5); pide("error", p.rojo, p.fondo, 4.5); pide("etiqueta verde", p.verde, p.verdeSuave, 4.5); pide("etiqueta gris", p.suave, p.tonal, 4.5)
            pide("pregunta", p.sobreAmarillo, p.amarillo, 7.0); pide("afuera", p.sobreSalmon, p.salmon, 7.0); pide("adentro", android.graphics.Color.WHITE, p.profundo, 7.0); pide("Llegué sobre la pared", p.petroleo, p.salmon, 3.0); pide("barra", p.suave, p.fondo, 4.5)
        }
        bitacora.ui.Paleta.oscuro = false
    }

    @Test @Config(qualifiers = "w360dp-h640dp-night-xhdpi") fun `de noche la pantalla usa los colores oscuros y todo sigue entrando`() {
        bitacora.ui.Paleta.oscuro = false // como arranca la app: ya la primera pantalla tiene que salir de noche
        abrir(); assertTrue(bitacora.ui.Paleta.oscuro); hay("Lunes 14")
        fun fondos(v: android.view.View): List<Int> = listOfNotNull((v.background as? android.graphics.drawable.ColorDrawable)?.color) + ((v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).flatMap { fondos(g.getChildAt(it)) } } ?: emptyList())
        assertTrue("La primera pantalla salió con la pared de día", bitacora.ui.Paleta.salmon in fondos(a.window.decorView))
        tocar("Llegué"); tocar("Llegué antes"); tocar("Guardar"); son("12:00"); tocar("Me voy"); tocar("Mes"); tocar("Lunes 14"); tocar("Volver", "Volver"); tocar("Ajustes")
        hay("Mis datos")
    }
}
