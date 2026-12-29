package bitacora.prueba

import android.content.Context
import bitacora.nucleo.Buzon
import bitacora.nucleo.Camino
import bitacora.nucleo.Directo
import bitacora.nucleo.Dirs
import bitacora.nucleo.Intento
import bitacora.nucleo.Rondas
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * Prueba de internet directo, con las dos apps abiertas. Los teléfonos se ponen de acuerdo por el
 * buzón en qué ronda empezar y después hacen 20 rondas guiadas por el reloj. En las rondas pares
 * usan la dirección guardada en el último encuentro; en las impares, la que se pasan en el momento.
 */
object Directa {
    @Volatile var estado = ""
    @Volatile var corriendo = false
    @Volatile private var cancelada = false
    private const val ESPERA_AL_OTRO = 5 * 60_000L

    fun empezar(c: Context) {
        if (corriendo) return
        corriendo = true; cancelada = false
        val ap = c.applicationContext
        thread(name = "directa") {
            try { correr(ap) } catch (e: RuntimeException) { estado = "La prueba se cortó: ${e.message}" } catch (e: InterruptedException) { } finally { corriendo = false }
        }
    }

    fun cancelar() { cancelada = true }

    private fun ahora() = System.currentTimeMillis()
    private fun dormirHasta(t: Long) { while (!cancelada && ahora() < t) Thread.sleep(minOf(200L, maxOf(1L, t - ahora()))) }

    private fun correr(c: Context) {
        val v = Estado.vinculo(c) ?: return
        val yo = Estado.rol(c) ?: return
        val miRed = Red.tipo(c)
        if (miRed == "sin red") { estado = "Este teléfono no tiene internet."; return }
        val inicio = ahora()
        val delOtro = AtomicLong(0); val otraRed = AtomicReference(""); val desfase = AtomicLong(Long.MIN_VALUE)
        val dirs = ConcurrentHashMap<Long, List<String>>()

        estado = "Conectando con el buzón para coordinar los dos teléfonos…"
        val b = Buzon(v, yo) { m ->
            val j = m.cuerpo
            when (j.optString("k")) {
                "listo" -> {
                    val r = j.optLong("r")
                    if (m.creado * 1000 > inicio - 90_000 && r > delOtro.get()) { delOtro.set(r); otraRed.set(j.optString("red")); desfase.set(ahora() - j.optLong("t")) }
                }
                "dir" -> {
                    val a = j.optJSONArray("d")
                    if (a != null) dirs[j.optLong("r")] = (0 until a.length()).map { a.optString(it) }
                }
                else -> { }
            }
        }
        try {
            if (b.conectar() == 0) { estado = "No se pudo conectar con el buzón. Sin él, los teléfonos no pueden coordinar esta prueba."; return }
            b.leer(inicio / 1000 - 90, 4_000) // deja abierta la escucha: lo que el otro mande llega en el momento
            fun avisarListo(r: Long) { b.publicar(JSONObject().put("k", "listo").put("r", r).put("red", miRed).put("t", ahora()), 3_000, 1) }

            // Cada uno propone una ronda de inicio; vale la más alta. Si la propia se vence, propone otra.
            var mia = Rondas.propuesta(ahora()); avisarListo(mia)
            var primera = 0L; var avisada = mia
            estado = "Esperando al otro teléfono. Abrí la app allá y tocá «Probar internet directo»."
            while (!cancelada && primera == 0L) {
                if (ahora() - inicio > ESPERA_AL_OTRO) { estado = "El otro teléfono no apareció en 5 minutos. Probá de nuevo con las dos apps abiertas."; return }
                val suya = delOtro.get()
                val acordada = maxOf(mia, suya)
                if (suya > 0 && Rondas.empieza(acordada) > ahora() + 1_500) {
                    if (avisada != acordada) avisarListo(acordada) // que el otro sepa que se usa esa
                    primera = acordada
                } else if (Rondas.empieza(mia) < ahora() + 5_000) { mia = Rondas.propuesta(ahora()); avisada = mia; avisarListo(mia) }
                else Thread.sleep(250)
            }
            if (cancelada) { estado = "Prueba cancelada."; return }
            val d = desfase.get()
            if (d != Long.MIN_VALUE && abs(d) > 5_000) Estado.avisar(c, "Los relojes de los dos teléfonos difieren unos ${abs(d) / 1000} s: la prueba de internet directo puede fallar por eso")
            val redes = Rondas.redes(miRed, otraRed.get())

            var bien = 0
            for (k in 1..Rondas.TOTAL) {
                val r = primera + k - 1
                val camino = Rondas.camino(r)
                dormirHasta(Rondas.empieza(r))
                if (cancelada) { estado = "Prueba cancelada. Quedaron anotados ${k - 1} intentos."; return }
                estado = "Intento $k de ${Rondas.TOTAL} ($redes). Conectaron $bien. No cierres la app."
                val x = try { ronda(c, b, yo, r, camino, dirs) } catch (e: IOException) { bitacora.nucleo.Conexion(false, 0, "", "no se pudo abrir el puerto de esta ronda") }
                if (x.ok) bien++
                Estado.anotar(c, Intento(ahora(), camino, x.ok, x.ms, detalle = if (x.ok) x.familia else x.detalle, red = redes, indice = k, total = Rondas.TOTAL))
            }
            estado = "Listo: conectaron $bien de ${Rondas.TOTAL} intentos ($redes). El detalle está en el resumen."
        } finally { b.close() }
    }

    private fun ronda(c: Context, b: Buzon, yo: bitacora.nucleo.Rol, r: Long, camino: Camino, dirs: Map<Long, List<String>>): bitacora.nucleo.Conexion {
        val v = Estado.vinculo(c)!!
        val puerto = Directo.puerto(r)
        return DatagramSocket(null as java.net.SocketAddress?).use { s ->
            s.reuseAddress = true; s.bind(InetSocketAddress(puerto))
            val destinos: List<InetSocketAddress>
            if (camino == Camino.DIRECTO_FRESCA) {
                // Se averigua con qué dirección y puerto sale este mismo socket, y se le pasa al otro por el buzón.
                val mias = listOfNotNull(Red.stun(s)?.let { Dirs.texto(it.address, it.port) }) + Red.locales().map { Dirs.texto(it, puerto) }
                b.publicar(JSONObject().put("k", "dir").put("r", r).put("d", JSONArray(mias.take(6))), 3_000, 1)
                while (!cancelada && dirs[r] == null && ahora() < Rondas.sondaDesde(r) + 2_000) Thread.sleep(100)
                destinos = dirs[r].orEmpty().mapNotNull { Dirs.socket(it) }
            } else destinos = Estado.guardadas(c).mapNotNull { Dirs.socket("$it/$puerto") }
            dormirHasta(Rondas.sondaDesde(r))
            Directo.sondear(v, yo, r, s, destinos, Rondas.termina(r) - 500)
        }
    }
}
