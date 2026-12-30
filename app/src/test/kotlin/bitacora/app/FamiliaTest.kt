package bitacora.app

import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import bitacora.nucleo.Rol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Quien paga comparte con su familia: administra uno solo y el resto mira. Nombres inventados. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h568dp-xhdpi")
class FamiliaTest : Base() {
    /** Ana trabaja, Pablo paga y Eva, de la familia de Pablo, mira. */
    private class Tres(val t: Vinculo, val p: Vinculo, val s: Vinculo, val m: Vinculo)
    private fun tres(): Tres {
        val (t, p) = par(); t.dia("2026-12-02", "08:00", "12:30"); t.dia("2026-11-04", "08:00", "12:00"); pasar(t, p); pasar(p, t)
        val s = Datos.nuevo(ctx, Rol.ENVIA, "Pablo", "Eva", papel = COMPARTE, de = p); val m = Datos.nuevo(ctx, Rol.RECIBE, "Eva", "Pablo", papel = MIRA)
        assertNull(m.nodo.vincular(s.nodo.invitacion("Pablo").texto(), "Eva")); assertNull(s.nodo.vincular(m.nodo.invitacion("Eva").texto(), "Pablo")); s.alDia(); pasar(s, m); pasar(m, s)
        return Tres(t, p, s, m)
    }

    @Test fun `quien paga suma a un familiar y los dos quedan vinculados con sus codigos`() {
        conPermisos(); val (t, p) = par(); t.dia("2026-12-02", "08:00", "12:30"); pasar(t, p); abrir(p)
        tocar("Ajustes"); hay("Quién puede ver", "compartir con mi familia"); tocar("Quién puede ver", "Sumar a alguien de mi familia"); escribir("Ana"); tocar("Seguir"); hay("Ya compartís con Ana"); escribir("Eva"); tocar("Seguir"); hay("Compartir con Eva", "Para ver lo que paga mi familia")
        val s = Datos.compartidos(ctx, p).single(); assertEquals(listOf(t.id, p.id).toSet(), Datos.vinculos(ctx).map { it.id }.toSet())
        // En el otro teléfono.
        val m = Datos.nuevo(ctx, Rol.RECIBE, "Eva", "Pablo", papel = MIRA); Datos.elegir(ctx, m); a.alta.vincular(); a.alta.leido(s.nodo.invitacion("Pablo").texto()); hay("Ahora mostrale este a Pablo"); assertTrue(m.nodo.vinculado); tocar("Ya lo escaneó"); hay("Listo, ya están vinculados", "Pablo")
        // Y la vuelta.
        abrir(p); tocar("Ajustes", "Quién puede ver", "Eva", "Mostrar mi código"); hay("Mostrale este código a Eva"); a.alta.leido(m.nodo.invitacion("Eva").texto()); hay("Listo, ya están vinculados", "Eva ya puede ver"); assertEquals(listOf("Eva"), p.casa!!.familia)
        tocar("Seguir"); hay("ve todo, sin cambiar"); tocar("Volver"); hay("Ana y Eva")
        assertTrue(s.debe); pasar(s, m); assertEquals(p.casa!!.v, m.casa!!.v); assertEquals(p.nodo.libro.asientos, m.nodo.libro.asientos); assertTrue(m.casa!!.historial.isEmpty()); pasar(m, s); assertFalse(s.debe)
        abrir(m); hay("A pagar, estimado", "Lo lleva Pablo", "4 h 30 min")
    }

    @Test fun `lo que cambia despues tambien le llega, y se deja de compartir`() {
        val x = tres(); assertFalse(x.s.debe); x.t.dia("2026-12-04", "08:00", "12:30"); pasar(x.t, x.p); assertTrue(x.s.debe); pasar(x.s, x.m); assertEquals(3, x.m.nodo.libro.dias().size); pasar(x.m, x.s); assertFalse(x.s.debe)
        x.p.configurar { it.conValor("2026-12-01", 9000.0, "x") }; assertTrue(x.s.debe); pasar(x.s, x.m); assertEquals(9000.0, x.m.casa!!.valorEn(hoy), 0.0); assertEquals(x.p.cuentas!!.total("2026-12"), x.m.cuentas!!.total("2026-12"), 0.0)
        x.p.configurar { it.con { copy(familia = listOf("Eva")) } }
        abrir(x.p); tocar("Ajustes", "Quién puede ver", "Eva", "Dejar de compartir", "Dejar de compartir"); hay("Quién puede ver"); noHay("Eva"); assertTrue(x.s.borrado); assertTrue(x.p.casa!!.familia.isEmpty()); assertTrue(Datos.compartidos(ctx, x.p).isEmpty())
    }

    @Test fun `quien trabaja se entera de con quien se comparte`() {
        val (t, p) = par(); pasar(p, t); abrir(t); tocar("Ajustes", "La app"); p.configurar { it.con { copy(familia = listOf("Eva")) } }; pasar(p, t); assertEquals("Los datos los ven vos, Pablo y Eva", Familia.quienesVen(t))
        val avisos = org.robolectric.Shadows.shadowOf(ctx.getSystemService(android.app.NotificationManager::class.java)).allNotifications.map { it.extras.getString(android.app.Notification.EXTRA_TITLE) }
        if (avisos.isNotEmpty()) assertTrue("$avisos", avisos.any { it == "Pablo comparte con Eva" })
    }

    @Test fun `si uno de los dos apago el buzon, no se usa para la familia`() {
        val x = tres(); x.t.nodo.buzonMio(false); pasar(x.t, x.p); assertFalse(x.p.nodo.usaBuzon); x.s.alDia(); assertFalse(x.s.nodo.usaBuzon); abrir(x.p); tocar("Ajustes", "Quién puede ver", "Eva"); hay("hace falta el buzón")
        x.t.nodo.buzonMio(true); pasar(x.t, x.p); x.s.alDia(); assertTrue(x.s.nodo.usaBuzon)
    }

    @Test fun `el codigo de la familia no sirve para trabajar ni para pagar, ni al reves`() {
        val (t, p) = par(); val s = Datos.nuevo(ctx, Rol.ENVIA, "Pablo", "Eva", papel = COMPARTE, de = p); val paga = pagador(); val m = Datos.nuevo(ctx, Rol.RECIBE, "Eva", "Pablo", papel = MIRA)
        assertTrue("familiar mire" in paga.nodo.vincular(s.nodo.invitacion("Pablo").texto(), "Pablo")!!); assertTrue("no es para compartir" in m.nodo.vincular(t.nodo.invitacion("Ana").texto(), "Eva")!!); assertFalse(m.nodo.vinculado); assertFalse(paga.nodo.vinculado)
    }

    @Test fun `quien mira no puede cambiar nada, toque lo que toque`() = recorrer()
    @Test fun `quien mira, con letra grande`() { RuntimeEnvironment.setFontScale(1.5f); Letra.elegir(ctx, Letra.GRANDE); try { recorrer() } finally { RuntimeEnvironment.setFontScale(1f) } }

    /** Entra en todo lo que se puede tocar, pantalla por pantalla. Cada toque revisa además que la pantalla entre entera. */
    private fun recorrer() {
        conPermisos(); val x = tres(); x.p.configurar { bitacora.calculo.Cuentas(it, x.p.nodo.libro).cerrar("2026-11", hoy) }; x.s.alDia(); pasar(x.s, x.m); val casa = x.m.casa!!.json().toString(); val libro = x.m.nodo.libro.lineas()
        val no = setOf("Dejar de ver", "Borrar de este teléfono", "Vincular de nuevo", "Vincular ahora", "Buscar una versión nueva", "Agregar otra", "Agregar", "Ana", "Casa de Pablo", "Crear un PIN", "Tamaño de la letra", "Pantalla", "Sí, borrar todo", "Restablecer")
        val prohibido = listOf("Cerrar ", "Preguntarle", "Ya lo hablamos", "Cambiar algo", "Recibo de sueldo", "Guardar el recibo")
        val vistas = HashSet<String>(); val cola = ArrayDeque(listOf(emptyList<String>())); var n = 0
        while (cola.isNotEmpty() && n < 120) {
            val camino = cola.removeFirst(); abrir(x.m); try { camino.forEach { tocar(it) } } catch (e: IllegalStateException) { throw AssertionError("$camino: ${e.message}") }
            if (!vistas.add(textos().joinToString("|"))) continue; n++
            prohibido.forEach { p -> assertFalse("$camino muestra «$p»: ${textos()}", textos().any { it.startsWith(p) }) }
            if (camino.size < 4) vistas(a.window.decorView).filter { it.hasOnClickListeners() }.mapNotNull { nombre(it) }.distinct().filter { x -> no.none { x == it || x.startsWith("$it\n") } }.forEach { cola += camino + it }
        }
        assertTrue("solo $n pantallas", n > 15); assertEquals(casa, x.m.casa!!.json().toString()); assertEquals(libro, x.m.nodo.libro.lineas())
        x.m.configurar { it.con { copy(nombre = "otra") } }; assertEquals(casa, x.m.casa!!.json().toString())
    }
    private fun nombre(v: View): String? = if (v is ImageButton) v.contentDescription?.toString() else v.contentDescription?.toString()?.takeIf { Regex("^(Lunes|Martes|Miércoles|Jueves|Viernes|Sábado|Domingo) \\d+: ").containsMatchIn(it) }?.substringBefore(":")
        ?: vistas(v).filterIsInstance<TextView>().firstOrNull { it.text.isNotBlank() }?.text?.toString()

    @Test fun `entrar por primera vez para mirar`() {
        conPermisos(); abrir(); hay("Para anotar mis horas", "Para saber cuánto pagar"); tocar("Para ver lo que paga mi familia"); escribir("Eva", "Pablo"); tocar("Seguir"); hay("Hola, Eva", "Instalar en el de Pablo"); tocar("Seguir después"); hay("Falta vincular el teléfono de Pablo")
        val m = Datos.vinculos(ctx).single(); assertTrue(m.mira); assertTrue(Datos.de(ctx, Rol.RECIBE).isEmpty()); tocar("Dejar de ver", "Borrar de este teléfono"); hay("¿Para qué vas a usar la app?")
    }

    @Test fun `quien trabaja y ademas mira ve las dos cosas separadas`() {
        val x = tres(); val otra = trabajadora(); otra.apodo = "Casa de Luz"; abrir(x.m); tocar("Ana"); hay("¿Cuál querés ver?", "lo lleva Pablo", "Casa de Luz", "trabajo"); noHay("Compartir")
    }

    @Test fun `administrador con telefono nuevo ve a quien habia sumado y lo vincula otra vez`() {
        val (_, p) = par(); p.configurar { it.con { copy(familia = listOf("Eva")) } }; abrir(p); tocar("Ajustes", "Quién puede ver"); hay("Eva", "vincular otra vez"); tocar("Eva"); hay("Compartir con Eva", "Mostrar mi código"); assertEquals(1, Datos.compartidos(ctx, p).size)
    }

    @Test fun `se guarda y se lee igual despues de cerrar la app`() {
        val x = tres(); Datos.soltar(); val l = Datos.todos(ctx); assertEquals(4, l.size); val s = l.single { it.comparte }; val m = l.single { it.mira }; assertEquals("Eva", s.otro); assertEquals("Pablo", m.socio); assertEquals("Ana", m.otro); assertEquals(2, m.nodo.libro.dias().size); assertEquals(x.p.id, s.p.getString("de", "")); assertTrue(m.nodo.vinculado && s.nodo.vinculado)
    }
}
