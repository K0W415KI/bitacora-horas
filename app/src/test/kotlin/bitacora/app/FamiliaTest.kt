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

    /** Un buzón de mentira: lo que un teléfono deja, el otro lo encuentra. */
    private inner class BuzonDePrueba : Pases.Camino {
        val dejados = java.util.concurrent.CopyOnWriteArrayList<ByteArray>(); @Volatile var internet = true
        override fun escuchar(c: android.content.Context, canal: bitacora.enlace.CanalDelPase, ms: Long, seguir: () -> Boolean, recibir: (ByteArray) -> Boolean): Boolean {
            val fin = System.currentTimeMillis() + minOf(ms, 300)
            do { dejados.forEach { x -> canal.abrir("buzon", x)?.let { if (recibir(it)) return true } }; Thread.sleep(20) } while (seguir() && System.currentTimeMillis() < fin); return true
        }
        override fun mandar(c: android.content.Context, canal: bitacora.enlace.CanalDelPase, b: ByteArray) = internet.also { if (it) dejados += canal.cifrar("buzon", b.copyOf(640).also { x -> x.fill(32, b.size, 640) }) }
        override fun dejar(c: android.content.Context, v: Vinculo): Boolean { v.alDia(); Datos.vinculos(c).find { it.mira }?.let { pasar(v, it); pasar(it, v) }; return true }
        override fun leer(c: android.content.Context, v: Vinculo) = true
        override fun hay(c: android.content.Context) = internet
    }
    private fun hasta(que: String, f: () -> Boolean) { for (i in 1..300) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); if (f()) return; Thread.sleep(20) }; throw AssertionError("No pasó: $que. Hay: ${textos()}") }

    @Test fun `con un solo escaneo quedan vinculados los dos y llegan los datos`() {
        conPermisos(); val b = BuzonDePrueba(); Pases.camino = b; val (t, p) = par(); t.dia("2026-12-02", "08:00", "12:30"); pasar(t, p); abrir(p)
        tocar("Ajustes"); hay("Quién puede ver", "compartir con mi familia"); tocar("Quién puede ver", "Sumar a alguien de mi familia"); escribir("Ana"); tocar("Seguir"); hay("Ya compartís con Ana"); escribir("Eva"); tocar("Seguir"); hay("Que Eva escanee esto", "Para ver lo que paga mi familia", "Esperando a Eva")
        val s = Datos.compartidos(ctx, p).single(); assertEquals(setOf(t.id, p.id), Datos.vinculos(ctx).map { it.id }.toSet())
        // Lo que se ve en la pantalla se lee con la cámara: es una dirección para bajar la app, y adentro va el pase.
        val im = Codigos.imagen(Pases.texto(s)); val px = IntArray(im.width * im.height).also { im.getPixels(it, 0, im.width, 0, 0, im.width, im.height) }; val g = 4; val w = im.width * g
        val leido = Codigos.leer(com.google.zxing.RGBLuminanceSource(w, w, IntArray(w * w) { px[it / w / g * im.width + it % w / g] }))!!; assertEquals(Pases.texto(s), leido); assertTrue(leido.startsWith("https://github.com/")); assertTrue(im.width < 90)
        // El otro teléfono: sin escribir nada.
        val pantalla = a; val otra = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup().get(); otra.alta.leidoFamilia(leido)
        val m = Datos.vinculos(ctx).single { it.mira }; assertEquals("Pablo", m.socio)
        hasta("quien paga se entera") { textos().any { "Listo, Eva ya puede ver" in it } }; assertTrue(pantalla === a); assertTrue(s.nodo.vinculado); assertEquals(listOf("Eva"), p.casa!!.familia)
        hasta("llegan los datos") { m.casa != null && !s.debe }; assertEquals(p.nodo.libro.asientos, m.nodo.libro.asientos); assertTrue(m.casa!!.historial.isEmpty())
        Datos.elegir(ctx, p); tocar("Seguir"); hay("ve todo, sin cambiar"); abrir(m); hay("A pagar, estimado", "Lo lleva Pablo", "4 h 30 min")
        // Volver a leer el mismo código no agrega otra persona, y el pase ya no sirve para nadie más.
        a.alta.leidoFamilia(leido); assertEquals(1, Datos.vinculos(ctx).count { it.mira })
        val intruso = Datos.nuevo(ctx, Rol.RECIBE, "Otro", "Pablo", papel = MIRA); assertNull(intruso.nodo.vincular(s.nodo.invitacion("Pablo").texto(), "Otro")); val antes = s.nodo.estado.otro
        assertFalse(Pases.contestaron(ctx, s, intruso.nodo.invitacion("Otro").texto().toByteArray())); assertEquals(antes, s.nodo.estado.otro)
    }

    @Test fun `un telefono recien instalado solo tiene que escanear`() {
        conPermisos(); val (_, p) = par(); val s = Datos.nuevo(ctx, Rol.ENVIA, "Pablo", "Eva", papel = COMPARTE, de = p); val texto = Pases.texto(s); Datos.olvidarTodo(ctx)
        abrir(); tocar("Para ver lo que paga mi familia"); a.alta.leidoFamilia(texto); hay("Esperando los datos de Pablo"); val m = Datos.vinculos(ctx).single(); assertTrue(m.mira && m.nodo.vinculado); assertEquals("Eva", m.yo)
    }

    @Test fun `el codigo vence, y sin internet espera y termina solo`() {
        conPermisos(); val b = BuzonDePrueba(); b.internet = false; Pases.camino = b; val (_, p) = par(); val s = Datos.nuevo(ctx, Rol.ENVIA, "Pablo", "Eva", papel = COMPARTE, de = p); val texto = Pases.texto(s); assertEquals("mientras no venza es el mismo", texto, Pases.texto(s))
        val m = Datos.nuevo(ctx, Rol.RECIBE, "Eva", "Pablo", papel = MIRA); val x = bitacora.enlace.Pase.de(texto)!!; assertNull(Pases.leido(ctx, m, x)); abrir(m); hay("Esperando los datos de Pablo"); Thread.sleep(100); assertTrue(b.dejados.isEmpty())
        b.internet = true; Pases.revisar(ctx); hasta("contesta al volver internet") { b.dejados.isNotEmpty() }; Pases.revisar(ctx); assertTrue(s.nodo.vinculado); hasta("datos") { m.casa != null }
        // Una respuesta que llega con el código vencido no entra.
        val s2 = Datos.nuevo(ctx, Rol.ENVIA, "Pablo", "Luis", papel = COMPARTE, de = p); Pases.codigo(s2); val m2 = Datos.nuevo(ctx, Rol.RECIBE, "Luis", "Pablo", papel = MIRA); assertNull(m2.nodo.vincular(s2.nodo.invitacion("Pablo").texto(), "Luis"))
        s2.p.edit().putLong("paseT", System.currentTimeMillis() - Pases.VIDA - 1000).commit(); assertFalse(Pases.contestaron(ctx, s2, m2.nodo.invitacion("Luis").texto().toByteArray())); assertFalse(s2.nodo.vinculado)
        b.internet = false; val m3 = Datos.nuevo(ctx, Rol.RECIBE, "Luis", "Pablo", papel = MIRA); assertNull(Pases.leido(ctx, m3, bitacora.enlace.Pase(s2.nodo.invitacion("Pablo"), bitacora.enlace.Pase.clave(), "Luis"))); m3.p.edit().putLong("paseT", 1).commit(); abrir(m3); hay("Falta vincular el teléfono de Pablo", "Escanear su código")
    }

    @Test fun `un codigo equivocado se explica y no vincula nada`() {
        conPermisos(); val (t, p) = par(); val s = Datos.nuevo(ctx, Rol.ENVIA, "Pablo", "Eva", papel = COMPARTE, de = p); val n = Datos.todos(ctx).size; abrir(t)
        a.alta.leidoFamilia("https://example.com"); hay("Ese código no es de esta app."); a.alta.leidoFamilia(t.nodo.invitacion("Ana").texto()); hay("Hace falta el de «Quién puede ver»"); a.alta.leidoFamilia(s.nodo.invitacion("Pablo").texto()); hay("versión anterior"); assertEquals(n, Datos.todos(ctx).size)
        a.alta.vincular(); a.alta.leido(Pases.texto(s)); hay("para que un familiar mire")
        val bueno = Pases.codigo(s).texto(); for (mal in listOf(bueno.dropLast(3) + "%%%", bueno.substringBeforeLast('.'), "BH3.a.b.c", "BH3.", bueno.replace("BH3.", "BH3.AA"))) assertNull(mal, bitacora.enlace.Pase.de(mal))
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
        val no = setOf("Dejar de ver", "Borrar de este teléfono", "Escanear su código otra vez", "Buscar una versión nueva", "Agregar otra", "Agregar", "Ana", "Casa de Pablo", "Crear un PIN", "Tamaño de la letra", "Pantalla", "Sí, borrar todo", "Restablecer")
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
        conPermisos(); abrir(); hay("Para anotar mis horas", "Para saber cuánto pagar"); tocar("Para ver lo que paga mi familia"); hay("Escaneá el código de quien lleva las cuentas", "Quién puede ver"); tocar("Volver"); hay("¿Para qué vas a usar la app?")
        val k = Datos.nuevo(ctx, Rol.RECIBE, "Eva", "Pablo", papel = MIRA); abrir(k); hay("Falta vincular el teléfono de Pablo"); tocar("Escanear su código"); hay("Escaneá el código de Pablo"); tocar("Volver")
        val m = Datos.vinculos(ctx).single(); assertTrue(m.mira); assertTrue(Datos.de(ctx, Rol.RECIBE).isEmpty()); tocar("Dejar de ver", "Borrar de este teléfono"); hay("¿Para qué vas a usar la app?")
    }

    @Test fun `quien trabaja y ademas mira ve las dos cosas separadas`() {
        val x = tres(); val otra = trabajadora(); otra.apodo = "Casa de Luz"; abrir(x.m); tocar("Ana"); hay("¿Cuál querés ver?", "lo lleva Pablo", "Casa de Luz", "trabajo"); noHay("Compartir")
    }

    @Test fun `administrador con telefono nuevo ve a quien habia sumado y lo vincula otra vez`() {
        val (_, p) = par(); p.configurar { it.con { copy(familia = listOf("Eva")) } }; abrir(p); tocar("Ajustes", "Quién puede ver"); hay("Eva", "vincular otra vez"); tocar("Eva"); hay("Que Eva escanee esto"); assertEquals(1, Datos.compartidos(ctx, p).size)
    }

    @Test fun `se guarda y se lee igual despues de cerrar la app`() {
        val x = tres(); Datos.soltar(); val l = Datos.todos(ctx); assertEquals(4, l.size); val s = l.single { it.comparte }; val m = l.single { it.mira }; assertEquals("Eva", s.otro); assertEquals("Pablo", m.socio); assertEquals("Ana", m.otro); assertEquals(2, m.nodo.libro.dias().size); assertEquals(x.p.id, s.p.getString("de", "")); assertTrue(m.nodo.vinculado && s.nodo.vinculado)
    }
}
