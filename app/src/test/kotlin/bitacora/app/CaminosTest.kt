package bitacora.app

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import bitacora.nucleo.Rol
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.util.concurrent.CopyOnWriteArrayList

/** «Me voy» sin el otro teléfono cerca: con el servicio de verdad y un buzón de mentira en esta computadora. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class CaminosTest : Base() {
    private val guardados = CopyOnWriteArrayList<JSONObject>()
    private val servidor = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null) }
                override fun onMessage(webSocket: WebSocket, text: String) {
                    val m = JSONArray(text)
                    when (m.getString(0)) {
                        "EVENT" -> m.getJSONObject(1).let { guardados += it; webSocket.send(JSONArray().put("OK").put(it["id"]).put(true).put("").toString()) }
                        "REQ" -> { val p = m.getJSONObject(2).getJSONArray("#p").getString(0); guardados.filter { it.getJSONArray("tags").getJSONArray(0).getString(1) == p }.forEach { webSocket.send(JSONArray().put("EVENT").put(m[1]).put(it).toString()) }; webSocket.send(JSONArray().put("EOSE").put(m[1]).toString()) }
                    }
                }
            })
        }
        start()
    }
    private var s: ServiceController<Jornada>? = null
    @After fun cerrar() { s?.destroy(); Jornada.vuelta = 30_000L; try { servidor.shutdown() } catch (e: java.io.IOException) { } } // la conexión puede tardar en cerrarse

    private fun internet(si: Boolean) {
        val cm = ctx.getSystemService(ConnectivityManager::class.java); val k = ShadowNetworkCapabilities.newInstance(); if (si) shadowOf(k).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET); shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, k)
    }
    /** Los dos vinculados y al día, y quien trabaja adentro, con el aviso puesto. */
    private fun trabajando(): Pair<Vinculo, Vinculo> {
        conPermisos(); Jornada.vuelta = 200L; ctx.getSharedPreferences("servidores", Context.MODE_PRIVATE).edit().putString("lista", "ws://localhost:${servidor.port}/").commit()
        val (t, p) = par(); t.cuaderno.llegar(hoy, "08:00", ms(hoy, 8)); pasar(t, p); pasar(p, t); pasar(t, p); assertFalse(t.nodo.pendiente)
        s = Robolectric.buildService(Jornada::class.java, Intent().putExtra("v", t.id)).create().startCommand(0, 1); return t to p
    }
    private fun meVoy(t: Vinculo) { son("12:30"); s!!.withIntent(Intent("bitacora.app.ME_VOY").putExtra("v", t.id)).startCommand(0, 2); assertFalse(t.adentro) }
    private fun espera(ms: Long, f: () -> Boolean): Boolean { val fin = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < fin) { if (f()) return true; Thread.sleep(20) }; return f() }
    private fun texto() = shadowOf(s!!.get()).lastForegroundNotification.extras.getString("android.text")!!

    @Test fun `me voy sin el otro cerca queda en el buzon y llega`() {
        val (t, p) = trabajando(); internet(true); Thread.sleep(700); assertTrue("mientras trabaja no usa el buzón", guardados.isEmpty())
        meVoy(t); assertTrue("tiene que quedar en el buzón sin que nadie abra la app", espera(10_000) { guardados.isNotEmpty() }); assertTrue("terminando" in texto())
        Thread.sleep(700); assertEquals("no lo repite en cada vuelta", 1, guardados.size)
        assertTrue(Buzones.leer(ctx, p)); assertEquals("12:30", p.nodo.libro.vigente(hoy)!!.tramos.single().sale); assertEquals("el buzón cifrado", p.nodo.estado.recibidoPor)
        // Quien paga confirma por el mismo camino, y quien trabaja se entera.
        assertTrue(Buzones.leer(ctx, t)); assertFalse(t.nodo.pendiente); abrir(t); hay("Pablo ya tiene todo lo que anotaste.")
    }

    @Test fun `me voy sin internet insiste y sale apenas vuelve`() {
        val (t, _) = trabajando(); internet(false); meVoy(t); Thread.sleep(800); assertTrue(guardados.isEmpty() && t.nodo.pendiente)
        abrir(t); hay("A Pablo le llega solo apenas los dos teléfonos se conecten."); internet(true); assertTrue(espera(10_000) { guardados.isNotEmpty() })
    }

    @Test fun `con el buzon apagado los datos esperan y la pantalla lo dice`() {
        val (t, p) = trabajando(); internet(true); t.nodo.buzonMio(false); meVoy(t); Thread.sleep(900); assertTrue("nada sale por el buzón", guardados.isEmpty()); assertTrue(t.nodo.pendiente)
        assertEquals("Tus horas quedaron guardadas. Pasan solas cuando los dos teléfonos estén cerca.", texto())
        abrir(t); hay("A Pablo le llega cuando estén cerca."); noHay("se conecten"); tocar("Ajustes", "Buzón"); hay(SIN_BUZON)
        // Cuando se encuentran, llega todo.
        pasar(t, p); assertEquals("12:30", p.nodo.libro.vigente(hoy)!!.tramos.single().sale); pasar(p, t); assertFalse(t.nodo.pendiente); abrir(t); hay("Pablo ya tiene todo")
        abrir(p); tocar("Ajustes", "Más", "Cómo pasan"); hay("Ana tiene el buzón apagado", SIN_BUZON, "1. WiFi", "2. Bluetooth", "3. Buzón cifrado"); noHay("directo")
        t.nodo.buzonMio(true); pasar(t, p); abrir(p); tocar("Ajustes", "Más", "Cómo pasan"); noHay(SIN_BUZON); tocar("3. Buzón cifrado"); hay(SIN_BUZON); assertFalse(p.nodo.usaBuzon)
    }

    /** El encuentro sin novedades no era solo para las direcciones: es la única forma de saber que el otro apagó el buzón. */
    @Test fun `cada hora se buscan aunque no haya nada nuevo`() {
        val (t, p) = par(); pasar(t, p); pasar(p, t); pasar(t, p); assertFalse(p.nodo.pendiente); val quieto = anuncioBt(p.nodo.llaves!!, false); fun hace(min: Long) = p.nodo.cambiar { it.copy(recibido = System.currentTimeMillis() - min * 60_000) }
        hace(5); assertFalse(quieto in Escaneo.buscados(ctx)); hace(61); assertTrue(quieto in Escaneo.buscados(ctx)); t.nodo.buzonMio(false); assertFalse("no cuenta como pendiente", t.nodo.pendiente); pasar(t, p); assertFalse(p.nodo.usaBuzon)
    }
}
