package bitacora.app

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import bitacora.calculo.Calculo
import bitacora.calculo.Casa
import bitacora.calculo.Cuaderno
import bitacora.calculo.Cuentas
import bitacora.calculo.Libro
import bitacora.calculo.Redondeo
import bitacora.calculo.Tipo
import bitacora.enlace.Estado
import bitacora.enlace.Nodo
import bitacora.enlace.Secretos
import bitacora.nucleo.Rol
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDateTime
import kotlin.math.abs

/** La hora del teléfono. Las pruebas la reemplazan. */
object Reloj {
    var ahora: () -> LocalDateTime = { LocalDateTime.now() }
    fun hoy(): String = ahora().toLocalDate().toString()
    fun mes(): String = hoy().take(7)
    fun minutos(): Int = ahora().let { it.hour * 60 + it.minute }
    fun hora(): String = bitacora.calculo.Textos.hora(minutos())
    fun ms(): Long = ahora().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    /**
     * Si alguien cambió la hora del teléfono a mano desde la última vez. Compara el reloj con el tiempo
     * que lleva encendido. Con la hora automática no hay nada que sospechar. Tras un reinicio no se puede saber.
     */
    fun cambiado(c: Context): Boolean {
        val p = c.getSharedPreferences("reloj", Context.MODE_PRIVATE); val r = c.contentResolver
        val auto = Settings.Global.getInt(r, Settings.Global.AUTO_TIME, 1) == 1; val arranque = Settings.Global.getInt(r, Settings.Global.BOOT_COUNT, 0)
        val pared = System.currentTimeMillis(); val encendido = SystemClock.elapsedRealtime()
        val mal = !auto && p.contains("pared") && p.getInt("arranque", -1) == arranque && abs((pared - p.getLong("pared", 0)) - (encendido - p.getLong("encendido", 0))) > 5 * 60_000
        // La referencia no se mueve mientras la hora siga cambiada: se corrige sola al volver a la automática.
        if (!mal) p.edit().putLong("pared", pared).putLong("encendido", encendido).putInt("arranque", arranque).apply()
        return mal
    }
}

/** «lunes 2», o «lunes 2 de noviembre» si no es de este mes: sin eso parece otro día. */
fun dicho(f: String, titulo: Boolean = false): String = (if (titulo) bitacora.calculo.Textos.largo(f) else bitacora.calculo.Textos.bajo(f)) + if (f.take(7) == Reloj.mes()) "" else " de ${bitacora.calculo.Textos.mes(f)}"

/** Una casa (si acá se anotan horas) o una persona (si acá se paga): su libro, su configuración y sus claves. */
class Vinculo(private val c: Context, val id: String, val rol: Rol, private val dir: File) {
    val p: SharedPreferences = c.getSharedPreferences("v-$id", Context.MODE_PRIVATE)
    private fun archivo(n: String) = File(dir, n)
    /** Se dejó de usar: un camino que estaba a medio recibir ya no tiene dónde guardar. */
    @Volatile var borrado = false; private set
    private fun escribir(n: String, b: ByteArray) {
        if (borrado) return
        try { val t = File(dir, "$n.tmp"); t.writeBytes(b); Files.move(t.toPath(), archivo(n).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE) } catch (e: java.io.IOException) { if (!borrado) throw e }
    }

    /** Los nombres que se escribieron en este teléfono. Cuando llega la configuración de quien paga, valen los de ella. */
    var yo: String
        get() = p.getString("yo", "") ?: ""
        set(v) = p.edit().putString("yo", v.trim()).apply()
    var otro: String
        get() = nodo.casa?.let { if (rol == Rol.ENVIA) it.paga else it.trabaja } ?: p.getString("otro", "") ?: ""
        set(v) = p.edit().putString("otro", v.trim()).apply()
    /** Cómo le dice a esta casa quien trabaja. No viaja al otro teléfono. */
    var apodo: String
        get() = p.getString("apodo", "") ?: ""
        set(v) = p.edit().putString("apodo", v.trim()).apply()
    val titulo: String get() = if (rol == Rol.ENVIA) apodo.ifEmpty { nodo.casa?.nombre ?: "Casa de $otro" } else otro
    /** Quien paga escaneó el código, pero no se sabe si el otro teléfono llegó a leer el suyo. */
    val aMedias: Boolean get() = nodo.vinculado && p.getBoolean("aMedias", false) && nodo.estado.recibido == 0L
    /** No hay de dónde recuperar los valores: se cargan de nuevo en este mismo vínculo. */
    fun empezar(casa: Casa) = synchronized(nodo) { nodo.casa = casa; nodo.cambiar { it.copy(pide = false) } }

    val nodo: Nodo by lazy {
        fun texto(n: String) = archivo(n).takeIf { it.exists() }?.readText()
        val libro = texto("libro.jsonl")?.let { t -> Libro.deLineas(t) ?: run { archivo("libro.jsonl").copyTo(archivo("libro-con-error-${System.currentTimeMillis()}.jsonl")); null } } ?: Libro()
        fun json(n: String): JSONObject? = try { texto(n)?.let { JSONObject(it) } } catch (e: JSONException) { null }
        // Un teléfono nuevo puede traer los archivos del viejo, pero nunca sus claves. Las horas quedan; hay que vincularlos otra vez.
        var perdidas = false
        val secretos = archivo("claves.bin").takeIf { it.exists() }?.let { try { Secretos.de(String(Boveda.actual.abrir(it.readBytes()))) } catch (e: javax.crypto.BadPaddingException) { perdidas = true; null } } ?: Secretos.nuevos().also { escribir("claves.bin", Boveda.actual.cerrar(it.json().toByteArray())) }
        Nodo(rol, json("estado.json")?.let { Estado.de(it) }?.let { if (perdidas) Estado(salida = it.salida, buzonMio = it.buzonMio, respuestas = it.respuestas, respuestasV = it.respuestasV) else it } ?: Estado(), libro, json("casa.json")?.let { Casa.de(it) }, Boveda.actual.firmante(id), secretos) { guardar(it) }.also { if (perdidas) guardar(it) }
    }

    /** Los datos para el recibo: solo en el teléfono de quien paga, cifrados y fuera de lo que se envía. */
    var recibo: DatosRecibo?
        get() = archivo("recibo.bin").takeIf { it.exists() }?.let { f -> try { DatosRecibo.de(JSONObject(String(Boveda.actual.abrir(f.readBytes())))) } catch (e: java.security.GeneralSecurityException) { null } catch (e: JSONException) { null } }
        set(x) { if (x != null) escribir("recibo.bin", Boveda.actual.cerrar(x.json().toString().toByteArray())) }

    private var escrito = -1; private var casaEscrita: Casa? = null
    private fun guardar(n: Nodo) {
        if (n.libro.asientos.size != escrito || cuadernoDe?.libro !== n.libro) { escribir("libro.jsonl", n.libro.lineas().toByteArray()); escrito = n.libro.asientos.size }
        n.casa?.let { if (it !== casaEscrita) { escribir("casa.json", it.json().toString().toByteArray()); casaEscrita = it } }
        escribir("estado.json", n.estado.json().toString().toByteArray())
    }

    private var cuadernoDe: Cuaderno? = null
    /** El cuaderno de quien trabaja. Se rehace si el libro cambió entero (al recuperar la copia en un teléfono nuevo). */
    val cuaderno: Cuaderno get() = synchronized(nodo) {
        cuadernoDe?.takeIf { it.libro === nodo.libro } ?: Cuaderno(nodo.libro, { Reloj.cambiado(c) }) { guardar(nodo); Sincro.cambio(c, this) }.also { cuadernoDe = it }
    }

    /** Quien paga cambia la configuración. */
    fun configurar(f: (Casa) -> Casa) { synchronized(nodo) { nodo.casa = nodo.casa?.let(f); guardar(nodo) }; Sincro.cambio(c, this) }

    val casa: Casa? get() = nodo.casa
    val cuentas: Cuentas? get() = nodo.casa?.let { Cuentas(it, nodo.libro) }
    fun redondeo(mes: String): Redondeo = nodo.casa?.reglasDe(mes)?.redondeo ?: Redondeo.CERCANA
    fun horasDelMes(mes: String): Double = nodo.libro.dias().filter { it.fecha.startsWith(mes) }.let { l -> val r = redondeo(mes); l.sumOf { Calculo.horasDia(it, r) } }
    val trabajando: Boolean get() = rol == Rol.ENVIA && Calculo.run { nodo.libro.vigente(Reloj.hoy())?.let { !completo(it) } ?: false }

    /** Está adentro ahora: llegó hoy, o anoche y todavía no se fue. */
    val adentro: Boolean get() = trabajando || rol == Rol.ENVIA && cuaderno.deAnoche(Reloj.hoy(), Reloj.hora()) != null
    /** Si pasó mucho más que una jornada desde que llegó: puede que se haya olvidado de marcar la salida. */
    fun demasiado(entra: String): Boolean = (Reloj.minutos() - Calculo.minutos(entra)).let { if (trabajando) it else it + 1440 } > duracionHabitual() + 120

    /** Cuánto suele durar una jornada, en minutos. Sirve para sugerir horas de salida. */
    fun duracionHabitual(fecha: String = Reloj.hoy()): Int {
        nodo.casa?.habituales?.get(java.time.LocalDate.parse(fecha).dayOfWeek.value)?.let { return (it * 60).toInt() }
        val l = nodo.libro.dias().filter { it.tipo == Tipo.TRABAJO && Calculo.completo(it) }.map { Calculo.minutos(it) }.sorted()
        return if (l.isEmpty()) 240 else l[l.size / 2]
    }
    fun borrar() { borrado = true; p.edit().clear().apply(); Boveda.actual.olvidar(id); dir.deleteRecursively() }
}

/** Todo lo que la app guarda en este teléfono. */
object Datos {
    private var lista: MutableList<Vinculo>? = null
    /** Solo en las pruebas: un hilo que quedó de la prueba anterior no puede traer sus vínculos a esta. */
    private var soloDe: Context? = null
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("bitacora", Context.MODE_PRIVATE)
    private fun raiz(c: Context) = File(c.applicationContext.filesDir, "v")

    @Synchronized fun vinculos(c: Context): List<Vinculo> = if (soloDe != null && soloDe !== c.applicationContext) emptyList() else lista ?: run {
        val ap = c.applicationContext; val l = ArrayList<Vinculo>()
        (p(ap).getString("ids", "") ?: "").split(' ').filter { it.isNotEmpty() }.forEach { x -> val (id, r) = x.split(':'); l += Vinculo(ap, id, Rol.valueOf(r), File(raiz(ap), id)) }
        lista = l; migrar(ap); l
    }
    fun de(c: Context, r: Rol): List<Vinculo> = vinculos(c).filter { it.rol == r }
    fun conId(c: Context, id: String?): Vinculo? = vinculos(c).find { it.id == id }

    @Synchronized fun nuevo(c: Context, r: Rol, yo: String, otro: String, casa: Casa? = null): Vinculo {
        vinculos(c); val ap = c.applicationContext; val id = java.util.UUID.randomUUID().toString().take(8)
        val v = Vinculo(ap, id, r, File(raiz(ap), id).apply { mkdirs() }); v.yo = yo; v.otro = otro
        if (casa != null) v.nodo.casa = casa
        v.nodo.cambiar { it }
        lista!! += v; anotar(ap); elegir(c, v); return v
    }
    private fun anotar(c: Context) = p(c).edit().putString("ids", lista!!.joinToString(" ") { "${it.id}:${it.rol.name}" }).apply()
    @Synchronized fun quitar(c: Context, v: Vinculo) { vinculos(c); lista!!.remove(v); anotar(c); Jornada.soltar(v); v.borrar() }

    /** El vínculo que se está mirando. */
    fun elegido(c: Context): Vinculo? = conId(c, p(c).getString("elegido", null)) ?: vinculos(c).firstOrNull()
    fun elegir(c: Context, v: Vinculo) = p(c).edit().putString("elegido", v.id).apply()

    fun marca(c: Context, k: String): Boolean = p(c).getBoolean(k, false)
    fun marca(c: Context, k: String, v: Boolean) = p(c).edit().putBoolean(k, v).apply()

    /** La primera versión guardaba un solo libro, sin vínculos: pasa a ser la primera casa. */
    private fun migrar(c: Context) {
        val viejo = File(c.filesDir, "libro.jsonl"); val yo = p(c).getString("yo", "") ?: ""
        if (yo.isEmpty() || lista!!.isNotEmpty()) return
        val v = nuevo(c, Rol.ENVIA, yo, p(c).getString("otro", "") ?: "")
        if (viejo.exists()) { Libro.deLineas(viejo.readText())?.let { l -> v.nodo.libro = l; v.nodo.cambiar { it } }; viejo.renameTo(File(c.filesDir, "libro-anterior.jsonl")) }
        p(c).edit().remove("yo").remove("otro").apply()
    }

    /** Para las pruebas. */
    @Synchronized fun olvidarTodo(c: Context) { lista?.toList()?.forEach { it.p.edit().clear().commit() }; lista = null; soloDe = c.applicationContext; raiz(c).deleteRecursively(); c.filesDir.listFiles()?.forEach { it.deleteRecursively() }; p(c).edit().clear().commit() }
    @Synchronized fun soltar() { lista = null }
}
