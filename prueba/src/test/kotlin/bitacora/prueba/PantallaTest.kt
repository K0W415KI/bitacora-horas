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
@Config(sdk = [34])
class PantallaTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()

    @Before fun limpiar() { Estado.borrarTodo(c); Lote.estado = ""; Directa.estado = ""; Escaneo.estado = "" }

    private fun vistas(v: View): List<View> = if (v is ViewGroup) (0 until v.childCount).flatMap { vistas(v.getChildAt(it)) } + v else listOf(v)
    private fun textos(a: Activity): List<String> = vistas(a.window.decorView).filterIsInstance<TextView>().map { it.text.toString() }
    private fun tocar(a: Activity, parte: String) {
        val b = vistas(a.window.decorView).filterIsInstance<Button>().firstOrNull { parte in it.text } ?: error("No hay un botón con «$parte». Hay: ${textos(a)}")
        b.performClick(); shadowOf(a.mainLooper).idle()
    }
    private fun abrir(): MainActivity = Robolectric.buildActivity(MainActivity::class.java).setup().get()

    @Test fun `primer uso del telefono que envia`() {
        val a = abrir()
        tocar(a, "Este teléfono envía")
        assertEquals(Rol.ENVIA, Estado.rol(c)); assertTrue(Vinculo.valido(Estado.codigo(c)!!))
        assertTrue("explica el buzón antes de usarlo", textos(a).any { "servidores públicos, de terceros" in it })
        tocar(a, "Usar el buzón")
        assertEquals(true, Estado.buzon(c))
        val t = textos(a)
        assertTrue(t.contains("Llegué")); assertTrue(t.contains(Vinculo.legible(Estado.codigo(c)!!)))
        assertTrue("el resumen dice qué falta", t.any { it == "Falta" })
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
        tocar(a, "Probar internet directo")
        assertTrue("sin buzón no se puede coordinar", textos(a).any { "necesita el buzón" in it })
    }

    @Test fun `el resumen muestra lo anotado y se puede compartir`() {
        Estado.vincular(c, Rol.RECIBE, Vinculo.nuevoCodigo()); Estado.buzon(c, true)
        Estado.recibido(c, 1, "por Bluetooth. Jornada 1, sigue trabajando")
        Estado.anotar(c, Intento(System.currentTimeMillis(), Camino.BLUETOOTH, true, 2300, sola = true, apagada = true, jornada = 1, red = "búsqueda normal"))
        val a = abrir()
        val t = textos(a)
        assertTrue(t.toString(), t.any { "Llegó solo en 1 de 1 jornada, 1 con la pantalla apagada" in it })
        tocar(a, "Compartir el resumen")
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
