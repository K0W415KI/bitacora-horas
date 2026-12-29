package bitacora.prueba

import android.content.Context
import android.content.SharedPreferences
import android.os.BatteryManager
import bitacora.nucleo.Camino
import bitacora.nucleo.Intento
import bitacora.nucleo.Registro
import bitacora.nucleo.Rol
import bitacora.nucleo.Vinculo
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Lo que este teléfono recuerda entre un arranque y otro. Nada sale de acá salvo por los caminos de la prueba. */
object Estado {
    /** La app está abierta y a la vista: sirve para saber si un dato «llegó solo». */
    @Volatile var enPantalla = false

    private var reg: Registro? = null
    private var vinc: Pair<String, Vinculo>? = null

    private fun p(c: Context): SharedPreferences = c.applicationContext.getSharedPreferences("prueba", Context.MODE_PRIVATE)
    private fun poner(c: Context, f: (SharedPreferences.Editor) -> Unit) { val e = p(c).edit(); f(e); e.apply() }

    fun rol(c: Context): Rol? = p(c).getString("rol", null)?.let { Rol.valueOf(it) }
    fun codigo(c: Context): String? = p(c).getString("codigo", null)
    fun vincular(c: Context, rol: Rol, codigo: String) = poner(c) { it.putString("rol", rol.name).putString("codigo", Vinculo.limpiar(codigo)) }

    /** Derivar las claves tarda unas décimas de segundo: nunca llamar desde el hilo de la pantalla. */
    @Synchronized fun vinculo(c: Context): Vinculo? {
        val cod = codigo(c) ?: return null
        vinc?.let { if (it.first == cod) return it.second }
        return Vinculo(cod).also { vinc = cod to it }
    }

    @Synchronized fun registro(c: Context): Registro = reg ?: Registro(File(c.applicationContext.filesDir, "registro.jsonl")).also { reg = it }
    fun anotar(c: Context, i: Intento) = registro(c).anotar(i)
    fun avisar(c: Context, texto: String) = anotar(c, Intento(System.currentTimeMillis(), Camino.AVISO, true, detalle = texto))

    /** null: todavía no contestó. */
    fun buzon(c: Context): Boolean? = p(c).getInt("buzon", -1).let { if (it < 0) null else it == 1 }
    fun buzon(c: Context, usar: Boolean) = poner(c) { it.putInt("buzon", if (usar) 1 else 0) }

    // Teléfono que envía
    fun jornada(c: Context): Int = p(c).getInt("jornada", 0)
    fun trabajando(c: Context): Boolean = p(c).getBoolean("trabajando", false)
    fun llegada(c: Context): Long = p(c).getLong("llegada", 0)
    fun llegue(c: Context): Int = (jornada(c) + 1).also { j -> poner(c) { it.putInt("jornada", j).putBoolean("trabajando", true).putLong("llegada", System.currentTimeMillis()) } }
    fun meFui(c: Context) = poner(c) { it.putBoolean("trabajando", false) }
    fun midiendoSin(c: Context): Boolean = p(c).getBoolean("sin", false)
    fun midiendoSin(c: Context, v: Boolean) = poner(c) { it.putBoolean("sin", v) }
    fun ultimoAcuse(c: Context): Long = p(c).getLong("acuse", 0)
    fun acuse(c: Context) = poner(c) { it.putLong("acuse", System.currentTimeMillis()) }

    // Teléfono que recibe
    /** Cuántas jornadas empezó el otro teléfono, según lo último que se supo por cualquier camino. */
    fun jornadas(c: Context): Int = p(c).getInt("jornadas", 0)
    fun ultimo(c: Context): Long = p(c).getLong("ultimo", 0)
    fun ultimoTexto(c: Context): String = p(c).getString("ultimoTexto", "") ?: ""
    fun recibido(c: Context, jornada: Int, texto: String) = poner(c) {
        it.putInt("jornadas", maxOf(jornadas(c), jornada)).putLong("ultimo", System.currentTimeMillis()).putString("ultimoTexto", texto)
    }
    /** 0: búsqueda normal. 1: por tandas de 10 segundos. */
    fun variante(c: Context): Int = p(c).getInt("variante", 0)
    fun variante(c: Context, v: Int) = poner(c) { it.putInt("variante", v) }
    fun varianteNombre(c: Context): String = if (variante(c) == 1) "búsqueda por tandas" else "búsqueda normal"
    fun pausaHasta(c: Context): Long = p(c).getLong("pausa", 0)
    fun pausaHasta(c: Context, t: Long) = poner(c) { it.putLong("pausa", t) }
    fun vistos(c: Context): List<String> = (p(c).getString("vistos", "") ?: "").split(' ').filter { it.isNotEmpty() }
    fun vistos(c: Context, l: List<String>) = poner(c) { it.putString("vistos", l.takeLast(600).joinToString(" ")) }

    // Los dos
    /** Direcciones del otro teléfono, pasadas en el último encuentro. Se guardan acá y no en el registro. */
    fun guardadas(c: Context): List<String> = (p(c).getString("guardadas", "") ?: "").split(' ').filter { it.isNotEmpty() }
    fun guardadas(c: Context, l: List<String>) { if (l.isNotEmpty()) poner(c) { it.putString("guardadas", l.joinToString(" ")) } }
    fun miIp4(c: Context): String? = p(c).getString("ip4", null).takeIf { System.currentTimeMillis() - p(c).getLong("ip4t", 0) < 30 * 60_000 }
    fun miIp4(c: Context, ip: String?) = poner(c) { it.putString("ip4", ip).putLong("ip4t", System.currentTimeMillis()) }

    fun borrarTodo(c: Context) { p(c).edit().clear().commit(); registro(c).borrar(); synchronized(this) { vinc = null } }

    /** [modo] es «con» o «sin» (el aviso fijo); [momento], «empieza» o «termina». Cargando no cuenta. */
    fun medirBateria(c: Context, modo: String, momento: String) {
        val b = c.getSystemService(BatteryManager::class.java)
        val nivel = b?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        anotar(c, Intento(System.currentTimeMillis(), Camino.BATERIA, nivel >= 0 && b?.isCharging == false, detalle = "$modo $momento", indice = nivel))
    }

    fun hora(t: Long): String = SimpleDateFormat("HH:mm", Locale("es", "AR")).format(Date(t))
    fun diaHora(t: Long): String = SimpleDateFormat("dd/MM HH:mm", Locale("es", "AR")).format(Date(t))
}
