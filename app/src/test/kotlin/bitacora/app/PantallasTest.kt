package bitacora.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.Button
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

    private fun foto(a: MainActivity, nombre: String) {
        shadowOf(a.mainLooper).idle()
        val raiz = a.findViewById<View>(android.R.id.content)
        val ancho = 720
        raiz.measure(View.MeasureSpec.makeMeasureSpec(ancho, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val contenido = (raiz as ViewGroup).getChildAt(0).let { (it as ViewGroup).getChildAt(0) }
        contenido.measure(View.MeasureSpec.makeMeasureSpec(ancho, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        contenido.layout(0, 0, ancho, contenido.measuredHeight)
        val b = Bitmap.createBitmap(ancho, maxOf(1, contenido.measuredHeight), Bitmap.Config.ARGB_8888)
        Canvas(b).apply { drawColor(android.graphics.Color.WHITE); contenido.draw(this) }
        val carpeta = File("build/pantallas").apply { mkdirs() }
        FileOutputStream(File(carpeta, "$nombre.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(carpeta, "$nombre.png").length() > 1000)
    }

    @Test fun `guarda las pantallas`() {
        val ctx = RuntimeEnvironment.getApplication()
        Datos(ctx).borrarTodo()
        Reloj.ahora = { LocalDateTime.parse("2026-12-14T08:00:00") }
        Datos(ctx).apply { miNombre = "Ana"; suNombre = "Pablo"; cuaderno.llegar("2026-12-09", "08:00", 1); cuaderno.anotarDia("2026-12-11", "08:10", "12:40", "2026-12-14", "08:00", 2) }
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        fun tocar(t: String) { vistas(a.window.decorView).filterIsInstance<Button>().first { it.text.toString() == t }.performClick() }
        foto(a, "1-afuera")
        tocar("Llegué"); foto(a, "2-adentro")
        tocar("Llegué antes"); foto(a, "3-hora")
        tocar("Volver"); Reloj.ahora = { LocalDateTime.parse("2026-12-14T12:30:00") }; tocar("Me voy"); foto(a, "4-listo")
    }
}
