package bitacora.prueba

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import bitacora.nucleo.Camino
import bitacora.nucleo.Intento
import bitacora.nucleo.Rol
import bitacora.nucleo.Vinculo
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Guarda las pantallas como imágenes en prueba/build/pantallas, tal como se ven en un teléfono chico (360 x 640 dp). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImagenesTest {
    private fun vistas(v: View): List<View> = if (v is ViewGroup) (0 until v.childCount).flatMap { vistas(v.getChildAt(it)) } + v else listOf(v)

    private fun foto(a: MainActivity, nombre: String) {
        val col = (a.findViewById<View>(android.R.id.content) as ViewGroup).getChildAt(0) // el marco, con el fondo de la pantalla
        val ancho = 720; val alto = 568 * 2
        repeat(2) { // la segunda pasada deja que los textos elásticos se corten a su alto
            col.measure(View.MeasureSpec.makeMeasureSpec(ancho, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(alto, View.MeasureSpec.EXACTLY))
            col.layout(0, 0, ancho, alto); shadowOf(a.mainLooper).idle()
        }
        val b = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { drawColor(android.graphics.Color.WHITE); col.draw(this) }
        val carpeta = File(carpetaDeImagenes).apply { mkdirs() }
        FileOutputStream(File(carpeta, "$nombre.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(carpeta, "$nombre.png").length() > 1000)
    }

    private fun abrir(rol: Rol): MainActivity {
        val c = RuntimeEnvironment.getApplication()
        Estado.borrarTodo(c); Estado.vincular(c, rol, Vinculo.nuevoCodigo()); Escaneo.estado = ""
        return Robolectric.buildActivity(MainActivity::class.java).setup().get()
    }
    private fun tocar(a: MainActivity, t: String) {
        var v: View = vistas(a.window.decorView).filterIsInstance<TextView>().first { t in it.text }
        while (!v.hasOnClickListeners()) v = v.parent as View
        v.performClick(); shadowOf(a.mainLooper).idle()
    }

    private var carpetaDeImagenes = "build/pantallas"

    @Test @Config(qualifiers = "w360dp-h640dp-night-xhdpi") fun `guarda las pantallas de noche`() { carpetaDeImagenes = "build/pantallas-noche"; `guarda las pantallas`() }

    @Test fun `guarda las pantallas`() {
        File(carpetaDeImagenes).deleteRecursively(); bitacora.ui.Kit.animaciones = false
        val c = RuntimeEnvironment.getApplication()
        var a = abrir(Rol.ENVIA); foto(a, "1-buzon")
        tocar(a, "Usar el buzón"); foto(a, "2-envia")
        tocar(a, "Otras pruebas"); foto(a, "3-envia-pruebas")
        a = abrir(Rol.RECIBE); tocar(a, "Usar el buzón")
        Estado.recibido(c, 1, "por Bluetooth. Jornada 1, sigue trabajando")
        Estado.anotar(c, Intento(System.currentTimeMillis(), Camino.BLUETOOTH, true, 2300, sola = true, apagada = true, jornada = 1, red = "búsqueda normal"))
        tocar(a, "Otras pruebas"); tocar(a, "Volver"); foto(a, "4-recibe")
        tocar(a, "Resumen"); foto(a, "5-resumen")
        tocar(a, "Bluetooth"); foto(a, "6-detalle")
    }
}
