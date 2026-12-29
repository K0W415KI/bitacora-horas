package bitacora.nucleo

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.math.BigInteger
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Evento de Nostr (NIP-01) armado y firmado. */
class Evento(privada: BigInteger, tipo: Int, etiquetas: List<List<String>>, contenido: String, val creado: Long = System.currentTimeMillis() / 1000) {
    private val publica = Bip340.publica(privada).hex()
    private val et = JSONArray(etiquetas.map { JSONArray(it) })
    private val hash = Bip340.sha256(
        // Las etiquetas y el contenido son solo hexadecimal, base64, números y direcciones: no necesitan escape.
        "[0,\"$publica\",$creado,$tipo,[${etiquetas.joinToString(",") { e -> e.joinToString(",", "[", "]") { "\"$it\"" } }}],\"$contenido\"]".toByteArray())
    val id = hash.hex()
    val json: JSONObject = JSONObject().put("id", id).put("pubkey", publica).put("created_at", creado).put("kind", tipo)
        .put("tags", et).put("content", contenido).put("sig", Bip340.firmar(privada, hash).hex())
}

/** Qué contestó cada servidor a un envío. */
class Respuesta(val servidor: String, val ok: Boolean, val detalle: String)

/** Mensaje ya descifrado que vino del buzón. */
class Mensaje(val servidor: String, val id: String, val creado: Long, val bytes: ByteArray) {
    val cuerpo: JSONObject by lazy { JSONObject(String(bytes).trim()) }
}

/**
 * Conexión con varios servidores públicos a la vez. Cada paquete va cerrado con la clave del
 * vínculo, firmado con una clave descartable y relleno hasta un tamaño fijo: el servidor ve una
 * clave de destino, la hora, el tamaño y la conexión.
 */
class Buzon(
    private val v: Llaves, private val yo: Rol, private val servidores: List<String> = SERVIDORES,
    private val alRecibir: (Mensaje) -> Unit = {},
) : AutoCloseable {
    private val conexiones = ConcurrentHashMap<String, Conexion>()

    fun conectar(espera: Long = 8000): Int {
        servidores.forEach { conexiones[it] = Conexion(it) }
        val fin = System.nanoTime() + espera * 1_000_000
        fun esperar() = conexiones.values.forEach { it.abierta.await(maxOf(1, fin - System.nanoTime()), TimeUnit.NANOSECONDS) }
        esperar()
        // Los servidores muy usados rechazan conexiones de a ratos: a los que fallaron se les insiste, si queda tiempo.
        for (pausa in listOf(700L, 1500L)) {
            val mal = conexiones.values.filter { !it.lista }; if (mal.isEmpty() || fin - System.nanoTime() < (pausa + 1000) * 1_000_000) break
            Thread.sleep(pausa); mal.forEach { conexiones[it.servidor] = Conexion(it.servidor) }; esperar()
        }
        return conexiones.values.count { it.lista }
    }

    val estado: Map<String, String> get() = servidores.associateWith { s -> conexiones[s]?.let { if (it.lista) "conectado" else it.error } ?: "sin abrir" }

    /** Deja el mensaje en todos los servidores y devuelve qué contestó cada uno. */
    fun publicar(cuerpo: JSONObject, espera: Long = 8000, venceEnDias: Int = 14): List<Respuesta> {
        val claro = cuerpo.toString().toByteArray()
        return publicar(claro.copyOf(maxOf(TAMANIO, claro.size)).also { it.fill(' '.code.toByte(), claro.size, it.size) }, espera, venceEnDias)
    }

    /** Deja [claro], cerrado con las claves del vínculo. El relleno hasta un tamaño fijo es de quien llama. */
    fun publicar(claro: ByteArray, espera: Long = 8000, venceEnDias: Int = 60): List<Respuesta> {
        val ahora = System.currentTimeMillis() / 1000
        val una = BigInteger(248, Vinculo.azar) + BigInteger.ONE
        val e = Evento(una, TIPO, listOf(listOf("p", v.publica(yo.otro)), listOf("expiration", (ahora + venceEnDias * 86400L).toString())),
            Base64.getEncoder().encodeToString(v.cifrar("buzon", claro)), ahora)
        val esperas = conexiones.values.map { it to it.enviar(e) }
        val fin = System.nanoTime() + espera * 1_000_000
        return esperas.map { (c, p) ->
            if (p == null) Respuesta(c.servidor, false, c.error)
            else if (!p.listo.await(maxOf(1, fin - System.nanoTime()), TimeUnit.NANOSECONDS)) Respuesta(c.servidor, false, "no contestó")
            else Respuesta(c.servidor, p.ok, p.detalle)
        }
    }

    /** Lee lo guardado desde esa fecha y espera a que cada servidor avise que terminó. */
    fun leer(desdeSeg: Long, espera: Long = 12000): Map<String, String> {
        conexiones.values.forEach { it.suscribir(desdeSeg) }
        val fin = System.nanoTime() + espera * 1_000_000
        return conexiones.values.associate { c ->
            c.servidor to if (!c.lista) c.error else if (c.leido.await(maxOf(1, fin - System.nanoTime()), TimeUnit.NANOSECONDS)) c.lectura else "no contestó"
        }
    }

    override fun close() { conexiones.values.forEach { it.ws.close(1000, null) } }

    private class Pendiente(val evento: Evento) { val listo = CountDownLatch(1); @Volatile var ok = false; @Volatile var detalle = "" ; @Volatile var reintento = false }

    private inner class Conexion(val servidor: String) : WebSocketListener() {
        val abierta = CountDownLatch(1); val leido = CountDownLatch(1)
        @Volatile var lista = false
        @Volatile var error = "no conectó"
        @Volatile var lectura = "sin leer"
        private val pendientes = ConcurrentHashMap<String, Pendiente>()
        private var pedido: String? = null
        private var desafio: String? = null
        private var idAuth: String? = null
        private var relecturas = 0
        val ws: WebSocket = cliente.newWebSocket(Request.Builder().url(servidor).build(), this)

        fun enviar(e: Evento): Pendiente? {
            if (!lista) return null
            val p = Pendiente(e); pendientes[e.id] = p
            return if (ws.send(JSONArray().put("EVENT").put(e.json).toString())) p else null
        }

        fun suscribir(desde: Long) {
            val f = JSONObject().put("kinds", JSONArray().put(TIPO)).put("#p", JSONArray().put(v.publica(yo))).put("since", desde).put("limit", 500)
            pedido = JSONArray().put("REQ").put("b").put(f).toString()
            if (lista) ws.send(pedido!!)
        }

        /** Algunos servidores solo entregan paquetes cerrados a quien demuestra tener la clave de destino (NIP-42). */
        private fun identificarse(): Boolean {
            val d = desafio ?: return false
            if (!d.all { it.isLetterOrDigit() || it in "-_:.+/=" }) return false
            val e = Evento(v.privada(yo), 22242, listOf(listOf("relay", servidor), listOf("challenge", d)), "")
            idAuth = e.id
            return ws.send(JSONArray().put("AUTH").put(e.json).toString())
        }

        override fun onOpen(webSocket: WebSocket, response: Response) { lista = true; error = ""; abierta.countDown() }

        override fun onMessage(webSocket: WebSocket, text: String) {
            try { atender(JSONArray(text)) } catch (e: JSONException) { /* mensaje que no entendemos: se ignora */ }
        }

        @Synchronized private fun atender(m: JSONArray) {
            when (m.optString(0)) {
                "AUTH" -> desafio = m.getString(1)
                "OK" -> {
                    val id = m.getString(1); val ok = m.getBoolean(2); val d = m.optString(3)
                    if (id == idAuth) {
                        if (ok) { pedido?.let { ws.send(it) }; pendientes.values.filter { it.reintento }.forEach { ws.send(JSONArray().put("EVENT").put(it.evento.json).toString()) } }
                        else { lectura = d; leido.countDown() }
                        return
                    }
                    val p = pendientes[id] ?: return
                    if (!ok && d.startsWith("auth-required") && !p.reintento && identificarse()) { p.reintento = true; return }
                    p.ok = ok; p.detalle = d; pendientes.remove(id); p.listo.countDown()
                }
                "EVENT" -> {
                    val e = m.getJSONObject(2)
                    val datos = try { Base64.getDecoder().decode(e.getString("content")) } catch (x: IllegalArgumentException) { return }
                    val claro = v.abrir("buzon", datos) ?: return
                    alRecibir(Mensaje(servidor, e.getString("id"), e.getLong("created_at"), claro))
                }
                "EOSE" -> { lectura = "ok"; leido.countDown() }
                "CLOSED" -> {
                    val d = m.optString(2)
                    if (d.startsWith("auth-required") && relecturas++ == 0 && identificarse()) return
                    lectura = d.ifEmpty { "cerró la lectura" }; leido.countDown()
                }
            }
        }

        private fun terminar(motivo: String) {
            lista = false; error = motivo; abierta.countDown(); if (lectura == "sin leer") lectura = motivo; leido.countDown()
            pendientes.values.forEach { it.detalle = motivo; it.listo.countDown() }; pendientes.clear()
        }
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) =
            terminar(response?.let { "respondió ${it.code}" } ?: (t.message ?: t.javaClass.simpleName))
        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null); terminar("cerró la conexión") }
    }

    companion object {
        const val TIPO = 1059
        const val TAMANIO = 640
        /** Los que aceptaron y devolvieron los paquetes el 29/12/2026: ver BuzonRealTest. En la app la lista se puede cambiar. */
        val SERVIDORES = listOf("wss://nos.lol", "wss://relay.primal.net", "wss://nostr.mom", "wss://offchain.pub", "wss://relay.snort.social")
        private val cliente: OkHttpClient by lazy {
            OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).pingInterval(20, TimeUnit.SECONDS).build()
        }
    }
}
