package bitacora.prueba

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import bitacora.nucleo.Camino
import bitacora.nucleo.Intento
import bitacora.nucleo.Rol
import bitacora.nucleo.Vinculo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Abre la app en un Android simulado. No prueba Bluetooth ni red: solo que las pantallas y el servicio no se caen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi") // un teléfono chico
class PantallaTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()

    @Before fun limpiar() { bitacora.ui.Kit.animaciones = false; Estado.borrarTodo(c); Lote.estado = ""; Directa.estado = ""; Escaneo.estado = "" }

    private fun vistas(v: View): List<View> = if (v is ViewGroup) (0 until v.childCount).flatMap { vistas(v.getChildAt(it)) } + v else listOf(v)
    private fun textos(a: Activity): List<String> = vistas(a.window.decorView).filterIsInstance<TextView>().map { it.text.toString() }
    private fun tocar(a: Activity, parte: String) {
        var v: View = vistas(a.window.decorView).filterIsInstance<TextView>().filter { it !is EditText }.let { l -> l.firstOrNull { it.text.toString() == parte } ?: l.firstOrNull { parte in it.text } }
            ?: error("No hay nada que diga «$parte». Hay: ${textos(a)}")
        while (!v.hasOnClickListeners()) v = v.parent as? View ?: error("«$parte» no se puede tocar")
        v.performClick(); shadowOf(a.mainLooper).idle(); sinScroll(a)
    }
    private fun abrir(): MainActivity = Robolectric.buildActivity(MainActivity::class.java).setup().get().also { sinScroll(it) }

    /** Regla de diseño: nada tiene scroll, y todo entra en 360 x 568 dp (una pantalla de 640 de alto menos las barras). */
    private fun sinScroll(a: Activity) {
        assertTrue("Hay una vista con scroll", vistas(a.window.decorView).none { it is android.widget.ScrollView || it is android.widget.ListView })
        val col = ((a.findViewById<View>(android.R.id.content) as ViewGroup).getChildAt(0) as ViewGroup).getChildAt(0)
        col.measure(View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        // Los textos elásticos se cortan solos; se les reservan 3 renglones, y 110 dp al botón grande.
        val reserva = vistas(col).sumOf { v -> val p = v.layoutParams; if (p is android.widget.LinearLayout.LayoutParams && p.weight > 0 && p.height == 0) (if (v is bitacora.ui.PuertaView) 110 else if (v is TextView) 66 else 0) - v.measuredHeight / 2 else 0 }
        assertTrue("No entra sin scroll: necesita ${col.measuredHeight / 2 + reserva} dp y hay 568. Se ve: ${textos(a)}", col.measuredHeight / 2 + reserva <= 568)
    }

    @Test fun `primer uso del telefono que envia`() {
        val a = abrir()
        tocar(a, "Este teléfono envía")
        assertEquals(Rol.ENVIA, Estado.rol(c)); assertTrue(Vinculo.valido(Estado.codigo(c)!!))
        assertTrue("explica el buzón antes de usarlo", textos(a).any { "servidores públicos, de terceros" in it })
        tocar(a, "Usar el buzón")
        assertEquals(true, Estado.buzon(c))
        val t = textos(a)
        assertTrue(t.contains("Llegué")); assertTrue(t.any { Vinculo.legible(Estado.codigo(c)!!) in it })
        tocar(a, "Resumen"); assertTrue("el resumen dice qué falta", textos(a).containsAll(listOf("Buzón cifrado", "Falta")))
        tocar(a, "Lo último"); tocar(a, "Volver"); tocar(a, "Volver"); tocar(a, "Otras pruebas")
        assertTrue(textos(a).containsAll(listOf("Probar el buzón: dejar 20 envíos", "Probar internet directo", "Medir la batería sin el aviso", "Empezar de nuevo")))
        tocar(a, "Medir la batería"); assertTrue(textos(a).any { "Medición empezada" in it }); tocar(a, "Terminar la medición")
        tocar(a, "Volver"); assertTrue(textos(a).contains("Llegué"))
    }

    @Test fun `el telefono que recibe rechaza un codigo mal escrito y acepta el bueno`() {
        val codigo = Vinculo.nuevoCodigo()
        val a = abrir()
        tocar(a, "Este teléfono recibe")
        val campo = vistas(a.window.decorView).filterIsInstance<EditText>().single()
        campo.setText("1234 5678 9012 3456".replace('6', if (Vinculo.valido("1234567890123456")) '7' else '6')); tocar(a, "Seguir")
        assertEquals(null, Estado.rol(c)); assertTrue(textos(a).any { "Ese código no es" in it })
        campo.setText(Vinculo.legible(codigo)); tocar(a, "Seguir")
        assertEquals(Rol.RECIBE, Estado.rol(c)); assertEquals(codigo, Estado.codigo(c))
        tocar(a, "Seguir sin buzón")
        assertEquals(false, Estado.buzon(c))
        assertTrue(textos(a).contains("Teléfono que recibe"))
        tocar(a, "Otras pruebas"); assertTrue(textos(a).any { "Búsqueda Bluetooth: normal" in it })
        tocar(a, "Probar internet directo")
        assertTrue("sin buzón no se puede coordinar", textos(a).any { "necesita el buzón" in it })
    }

    @Test fun `el resumen muestra lo anotado y se puede compartir`() {
        Estado.vincular(c, Rol.RECIBE, Vinculo.nuevoCodigo()); Estado.buzon(c, true)
        Estado.recibido(c, 1, "por Bluetooth. Jornada 1, sigue trabajando")
        Estado.anotar(c, Intento(System.currentTimeMillis(), Camino.BLUETOOTH, true, 2300, sola = true, apagada = true, jornada = 1, red = "búsqueda normal"))
        val a = abrir()
        assertTrue(textos(a).any { "por Bluetooth. Jornada 1" in it })
        tocar(a, "Resumen"); tocar(a, "Bluetooth")
        val t = textos(a)
        assertTrue(t.toString(), t.any { "Llegó solo en 1 de 1 jornada, 1 con la pantalla apagada" in it })
        tocar(a, "Volver"); tocar(a, "Compartir")
        val enviado = shadowOf(a).nextStartedActivity.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!.getStringExtra(Intent.EXTRA_TEXT)!!
        assertTrue(enviado, "Teléfono que recibe" in enviado && "Bluetooth" in enviado)
        assertFalse("el resumen no lleva direcciones", Regex("""\d+\.\d+\.\d+\.\d+""").containsMatchIn(enviado))
    }

    @Test fun `la jornada muestra el aviso fijo y Me voy la termina`() {
        Estado.vincular(c, Rol.ENVIA, Vinculo.nuevoCodigo()); Estado.buzon(c, false)
        val s = Robolectric.buildService(Jornada::class.java, Intent(c, Jornada::class.java).setAction(Jornada.LLEGUE)).create().startCommand(0, 1)
        assertTrue(Estado.trabajando(c)); assertEquals(1, Estado.jornada(c))
        val aviso = shadowOf(s.get()).lastForegroundNotification
        assertNotNull(aviso)
        assertEquals("Estás trabajando", aviso.extras.getString("android.title")); assertEquals("Me voy", aviso.actions.single().title)
        assertNotNull(c.getSystemService(NotificationManager::class.java).getNotificationChannel("jornada"))

        Robolectric.buildService(Jornada::class.java, Intent(c, Jornada::class.java).setAction(Jornada.ME_VOY)).create().startCommand(0, 2)
        assertFalse(Estado.trabajando(c))
        Thread.sleep(1500) // deja terminar los hilos que abren la WiFi y el Bluetooth simulados
        val l = Estado.registro(c).leer()
        assertTrue(l.toString(), l.any { it.camino == Camino.BATERIA && it.detalle == "con empieza" })
        s.destroy()
    }
}
