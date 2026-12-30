package bitacora.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Dibuja las pantallas y las guarda como imágenes en app/build/pantallas, para mirarlas sin un teléfono. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h760dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PantallasTest : Base() {
    private var carpeta = "build/pantallas"; private var grande = false

    /** La pantalla tal como se ve en un teléfono de 360 x 760 dp, sin las barras del sistema. */
    private fun foto(nombre: String) {
        shadowOf(a.mainLooper).idle(); val col = (a.findViewById<View>(android.R.id.content) as ViewGroup).getChildAt(0); val ancho = 720; val alto = (760 - 72) * 2
        col.measure(View.MeasureSpec.makeMeasureSpec(ancho, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(alto, View.MeasureSpec.EXACTLY)); col.layout(0, 0, ancho, alto)
        val b = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888); Canvas(b).apply { drawColor(android.graphics.Color.WHITE); col.draw(this) }
        val f = File(File(carpeta).apply { mkdirs() }, "$nombre.png"); FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; assertTrue(f.length() > 1000)
    }

    @Test @Config(qualifiers = "w360dp-h760dp-night-xhdpi") fun `guarda las pantallas de noche`() { carpeta = "build/pantallas-noche"; `guarda las pantallas`() }

    /** Con la letra del teléfono bien grande, el mismo recorrido entra igual en un teléfono chico. */
    @Test fun `con letra grande todo sigue entrando`() { carpeta = "build/pantallas-grande"; org.robolectric.RuntimeEnvironment.setFontScale(1.5f); grande = true; try { `guarda las pantallas`() } finally { org.robolectric.RuntimeEnvironment.setFontScale(1f) } }

    @Test fun `guarda las pantallas`() {
        File(carpeta).deleteRecursively(); conPermisos(); if (grande) Letra.elegir(ctx, Letra.GRANDE)
        abrir(); foto("a1-inicio"); tocar("Para saber cuánto pagar"); foto("a2-nombres"); escribir("Pablo", "Ana"); tocar("Seguir"); foto("a3-antes"); tocar("No, es la primera vez"); foto("a4-trabajo")
        val (t, p) = par()
        t.cuaderno.apply { llegar("2026-12-09", "08:00", ms("2026-12-09", 8)); anotarDia("2026-12-02", "08:00", "12:30", hoy, "08:00", ms("2026-12-02")); anotarDia("2026-12-04", "08:10", "12:40", hoy, "08:00", ms("2026-12-04")); anotarDia("2026-12-07", "08:00", "12:30", hoy, "08:00", ms("2026-12-07")); anotarDia("2026-12-11", "08:10", "12:40", hoy, "08:00", ms("2026-12-12")) }
        pasar(p, t); pasar(t, p); pasar(p, t)
        abrir(t); foto("t1-afuera"); tocar("Contestar"); foto("t2-pregunta"); tocar("Otra hora"); foto("t3-hora"); tocar("Volver", "Llegué"); foto("t4-adentro"); son("12:30"); tocar("Me voy"); foto("t5-listo")
        tocar("Mes"); foto("t6-mi-mes"); tocar("Volver", "Ajustes"); foto("t7-ajustes"); tocar("La app"); foto("t9-la-app"); tocar("Volver", "Cómo se calcula"); foto("t8-calculo")
        pasar(t, p); pasar(p, t); abrir(p); foto("p1-principal"); tocar("Revisar"); foto("p2-revisar"); tocar("Volver", "De dónde sale"); foto("p3-detalle"); tocar("Volver", "Mes"); foto("p4-dias")
        tocar("Volver", "Ajustes"); foto("p5-ajustes"); tocar("Más"); foto("p12-mas"); tocar("Volver"); tocar("Valor hora"); foto("p6-valor"); tocar("Cargar un valor a mano", "Escribir el valor nuevo"); foto("p7-numero"); tocar("Volver", "Volver", "Volver", "Días habituales"); foto("p8-habituales")
        abrir(t); tocar("Ajustes", "Pantalla"); foto("t10-pantalla"); tocar("En el centro", "Volver", "Volver"); foto("t11-calendario"); abrir(p); tocar("Ajustes", "Pantalla", "En el centro", "Volver", "Volver"); foto("p9-calendario")
        // Con el buzón apagado, las dos pantallas dicen que los datos esperan.
        t.nodo.buzonMio(false); t.cuaderno.anotarDia("2026-12-10", "08:00", "12:30", hoy, "12:30", ms(hoy, 13)); abrir(t); foto("t12-sin-buzon"); tocar("Ajustes", "Buzón"); foto("t13-buzon"); t.nodo.buzonMio(true); abrir(p); tocar("Ajustes", "Más", "Cómo pasan"); tocar("3. Buzón cifrado"); foto("p16-caminos"); tocar("3. Buzón cifrado"); t.cuaderno.deshacer(ms(hoy, 13)); pasar(p, t)
        // Una historia de seis meses, para ver la evolución.
        val normal = p.casa!!; (7..11).forEach { m -> (1..(m + 2)).forEach { d -> t.dia("2026-%02d-%02d".format(m, d), "08:00", "12:00") } }; pasar(t, p); p.configurar { it.conReglas("2027-01", "x") { r -> r.copy(viaTipo = bitacora.calculo.Viatico.POR_JORNADA, viaMonto = 2500.0, ext = 75.0) } }
        abrir(p); tocar("Mes", "Mes a mes"); foto("p13-mes-a-mes"); tocar("Octubre"); foto("p14-un-mes"); tocar("Hoy".takeIf { it in textos() } ?: "Volver", "Volver", "Volver", "Ajustes", "Cómo se calcula", "Cambia en enero"); foto("p15-programado"); p.configurar { it.copy(reglas = normal.reglas) }
        p.recibo = DatosRecibo("Pérez Pablo", "20-12345678-6", "Calle Inventada 123, Buenos Aires", "Gómez Ana", "27-12345678-0"); val antes = p.casa!!; p.configurar { bitacora.calculo.Cuentas(it, p.nodo.libro).cerrar("2026-12", hoy) }
        abrir(p); tocar("Mes", "Recibo de sueldo"); foto("p10-recibo"); tocar("Cambiar"); foto("p11-datos"); p.configurar { antes.copy(v = it.v + 1) }
        // La familia de quien paga: uno administra y el otro mira.
        abrir(p); tocar("Ajustes", "Quién puede ver", "Sumar a alguien de mi familia"); escribir("Eva"); tocar("Seguir"); foto("f1-compartir"); val s = Datos.compartidos(ctx, p).single(); val m = Datos.nuevo(ctx, bitacora.nucleo.Rol.RECIBE, "Eva", "Pablo", papel = MIRA)
        abrir(m); foto("f2-falta"); check(m.nodo.vincular(s.nodo.invitacion("Pablo").texto(), "Eva") == null); check(s.nodo.vincular(m.nodo.invitacion("Eva").texto(), "Pablo") == null); abrir(m); foto("f3-esperando")
        p.configurar { it.con { copy(familia = listOf("Eva", "Luis", "Marta")) } }; s.alDia(); pasar(s, m); pasar(p, t); abrir(p); tocar("Ajustes", "Quién puede ver"); foto("f4-quien-ve"); tocar("Eva"); foto("f5-uno"); abrir(m); foto("f6-mira-hoy"); tocar("Mes"); foto("f7-mira-mes"); tocar("Viernes 11"); foto("f8-mira-dia"); tocar("Volver", "Ajustes"); foto("f9-mira-ajustes"); tocar("Lo lleva"); foto("f10-info")
        p.configurar { it.con { copy(familia = emptyList()) } }; Datos.quitar(ctx, m); pasar(p, t)
        val n = Datos.nuevo(ctx, bitacora.nucleo.Rol.ENVIA, "Ana", "Eva"); abrir(n); tocar("Vincular con el teléfono de Eva"); foto("v4-pasos"); tocar("Instalar en el de Eva"); foto("v5-instalar"); tocar("Ya la tiene", "Vincular ahora"); foto("v1-buzon"); tocar("Usar el buzón"); foto("v2-codigo")
        tocar("Volver", "Seguir después"); tocar("Casa de Eva"); foto("v3-elegir"); tocar("Volver", "Ajustes", "La app", "Huella y PIN", "Crear un PIN"); tocar("2"); tocar("5"); foto("s1-pin"); tocar("8"); tocar("0"); for (x in "2580") tocar(x.toString()); foto("s2-seguridad"); tocar("Volver"); foto("s3-la-app"); tocar("o borrar"); foto("s4-restablecer"); tocar("Borrar todo"); foto("s5-borrar")
    }
}
