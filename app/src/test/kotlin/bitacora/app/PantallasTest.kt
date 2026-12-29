package bitacora.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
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
import java.time.LocalDateTime

/** Dibuja las pantallas principales y las guarda como imágenes en app/build/pantallas, para mirarlas sin un teléfono. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h760dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PantallasTest {
    private fun vistas(v: View): List<View> = if (v is ViewGroup) (0 until v.childCount).flatMap { vistas(v.getChildAt(it)) } + v else listOf(v)

    /** La pantalla tal como se ve en un teléfono de 360 x 760 dp, sin las barras del sistema. */
    private fun foto(a: MainActivity, nombre: String) {
        shadowOf(a.mainLooper).idle()
        val col = (a.findViewById<View>(android.R.id.content) as ViewGroup).getChildAt(0) // el marco, con el fondo de la pantalla
        val ancho = 720; val alto = (760 - 72) * 2
        col.measure(View.MeasureSpec.makeMeasureSpec(ancho, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(alto, View.MeasureSpec.EXACTLY))
        col.layout(0, 0, ancho, alto)
        val b = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { drawColor(android.graphics.Color.WHITE); col.draw(this) }
        val carpeta = File(carpetaDeImagenes).apply { mkdirs() }
        FileOutputStream(File(carpeta, "$nombre.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(carpeta, "$nombre.png").length() > 1000)
    }

    private var carpetaDeImagenes = "build/pantallas"

    @Test @Config(qualifiers = "w360dp-h760dp-night-xhdpi") fun `guarda las pantallas de noche`() { carpetaDeImagenes = "build/pantallas-noche"; `guarda las pantallas`() }

    @Test fun `guarda las pantallas`() {
        val ctx = RuntimeEnvironment.getApplication()
        Datos(ctx).borrarTodo()
        Reloj.ahora = { LocalDateTime.parse("2026-12-14T08:00:00") }
        Datos(ctx).apply { miNombre = "Ana"; suNombre = "Pablo"; cuaderno.llegar("2026-12-09", "08:00", 1); cuaderno.anotarDia("2026-12-11", "08:10", "12:40", "2026-12-14", "08:00", 2) }
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        fun tocar(t: String) {
            var v: View = vistas(a.window.decorView).filterIsInstance<TextView>().let { l -> l.firstOrNull { it.text.toString() == t } ?: l.first { t in it.text } }
            while (!v.hasOnClickListeners()) v = v.parent as View
            v.performClick(); shadowOf(a.mainLooper).idle()
        }
        bitacora.ui.Kit.animaciones = false
        File(carpetaDeImagenes).deleteRecursively()
        foto(a, "1-afuera")
        tocar("Contestar"); foto(a, "2-pregunta")
        tocar("Otra hora"); foto(a, "3-hora")
        tocar("Volver"); tocar("Llegué"); foto(a, "4-adentro")
        Reloj.ahora = { LocalDateTime.parse("2026-12-14T12:30:00") }; tocar("Me voy"); foto(a, "5-listo")
        tocar("Mi diciembre"); tocar("←"); foto(a, "6-mi-mes")
        tocar("Viernes 11"); foto(a, "7-corregir")
    }
}
