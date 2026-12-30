package bitacora.enlace

import bitacora.calculo.Asiento
import bitacora.calculo.Casa
import bitacora.calculo.Cuentas
import bitacora.calculo.Libro
import bitacora.nucleo.Dirs
import bitacora.nucleo.Rol
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Base64

/** Lo que un vínculo recuerda sobre el otro teléfono y sobre lo que ya le entregó. */
data class Estado(
    /** El código del otro teléfono. Vacío mientras no se vincularon. */
    val otro: String = "",
    val salida: Long = 0, val entrada: Long = 0,
    /** Hasta qué asiento, qué versión de la configuración y qué respuestas confirmó tener el otro. */
    val otroTiene: Int = 0, val otroVersion: Int = 0, val otroRespuestas: Int = 0,
    /** Respuestas de quien trabaja: por día, el asiento que confirmó. [respuestasV] sube con cada una. */
    val respuestas: Map<String, Int> = emptyMap(), val respuestasV: Int = 0,
    /** Este teléfono es nuevo y espera que el otro le devuelva la copia. */
    val pide: Boolean = false, val otroPide: Boolean = false,
    /** El buzón, según cada uno: con que uno lo apague no se usa. */
    val buzonMio: Boolean = true, val buzonOtro: Boolean = true,
    val dirs: List<String> = emptyList(),
    val recibido: Long = 0, val recibidoPor: String = "",
    /** Constancia firmada del libro recibido: asiento, huella y firma. */
    val sello: String = "", val conflicto: Boolean = false,
    /** En qué servidores deja los paquetes el otro teléfono, según él. */
    val servidores: List<String> = emptyList(),
    /** Último evento leído del buzón, en segundos. */
    val buzonLeido: Long = 0,
) {
    fun json(): JSONObject = JSONObject().put("o", otro).put("sa", salida).put("en", entrada).put("ot", otroTiene).put("ov", otroVersion).put("or", otroRespuestas)
        .put("re", JSONObject().also { j -> respuestas.forEach { (k, v) -> j.put(k, v) } }).put("rv", respuestasV).put("pi", pide).put("op", otroPide)
        .put("bm", buzonMio).put("bo", buzonOtro).put("di", JSONArray(dirs)).put("rt", recibido).put("rp", recibidoPor).put("se", sello).put("co", conflicto).put("sv", JSONArray(servidores)).put("bl", buzonLeido)

    companion object {
        fun de(j: JSONObject) = Estado(j.optString("o"), j.optLong("sa"), j.optLong("en"), j.optInt("ot"), j.optInt("ov"), j.optInt("or"),
            j.optJSONObject("re").enteros(), j.optInt("rv"), j.optBoolean("pi"), j.optBoolean("op"), j.optBoolean("bm", true), j.optBoolean("bo", true),
            j.optJSONArray("di").textos(), j.optLong("rt"), j.optString("rp"), j.optString("se"), j.optBoolean("co"), j.optJSONArray("sv").textos(), j.optLong("bl"))
    }
}

internal fun JSONObject?.enteros(): Map<String, Int> = this?.let { j -> j.keys().asSequence().associateWith { j.getInt(it) } } ?: emptyMap()
internal fun JSONArray?.textos(): List<String> = this?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()

/** Qué trajo un mensaje, para avisar en pantalla. */
class Novedades(
    val fechas: List<String> = emptyList(), val casaAntes: Casa? = null, val casa: Casa? = null,
    val respuestas: List<String> = emptyList(), val recuperado: Boolean = false, val conflicto: Boolean = false,
) { val hay: Boolean get() = fechas.isNotEmpty() || casa != null || respuestas.isNotEmpty() || recuperado || conflicto }

/**
 * Un lado de un vínculo: arma lo que se le manda al otro teléfono y entiende lo que llega. No sabe
 * por qué camino viaja. Cada mensaje es completo por sí mismo: si uno se pierde, el siguiente lo cubre.
 *
 * Quien trabaja manda su libro: siempre el mes en curso y el anterior, y además todo lo que el otro no
 * confirmó. Quien paga manda la configuración. Ninguno cambia lo del otro.
 */
class Nodo(val rol: Rol, var estado: Estado, var libro: Libro, var casa: Casa?, private val firmante: Firmante, private val secretos: Secretos,
    /** Compartir con la familia: quien ENVIA entrega copias del libro y de la configuración; quien RECIBE solo mira, y nada de lo que mande cambia algo. */
    val familia: Boolean = false, private val guardar: (Nodo) -> Unit = {}) {
    private var llavero: Llavero? = null
    /** Las claves del vínculo, o null si todavía no se vincularon. */
    @get:Synchronized val llaves: Llavero? get() = llavero ?: Invitacion.de(estado.otro)?.let { Llavero(rol, firmante, secretos, it) }?.also { llavero = it }
    val vinculado: Boolean get() = estado.otro.isNotEmpty()

    /** El código que muestra este teléfono. */
    fun invitacion(nombre: String): Invitacion = Invitacion(rol, firmante.publica, secretos.abrirPublica, bitacora.nucleo.Bip340.publica(secretos.buzon), secretos.azar, nombre.take(24).ifBlank { "?" },
        familia = familia, copia = if (familia) false else if (rol == Rol.ENVIA) casa != null else libro.asientos.isNotEmpty(), responde = if (rol == Rol.RECIBE) Invitacion.de(estado.otro)?.huella else null)

    /** Guarda el código del otro teléfono. Devuelve el motivo si no sirve, listo para mostrar, o null si quedó vinculado. */
    @Synchronized fun vincular(texto: String, miNombre: String): String? {
        val i = Invitacion.de(texto) ?: return "Ese código no es de esta app."
        if (i.familia != familia) return if (familia) "Ese código no es para compartir con la familia." else "Ese código es para que un familiar mire. Acá hace falta el de la otra persona."
        if (i.rol == rol && familia) return "Los dos teléfonos eligieron lo mismo: uno comparte y el otro mira."
        if (i.rol == rol) return if (rol == Rol.ENVIA) "Ese código es de otro teléfono que anota horas." else "Ese código es de otro teléfono que paga."
        if (i.firma.contentEquals(firmante.publica)) return "Ese código es de este mismo teléfono."
        if (rol == Rol.ENVIA && (i.responde == null || !i.responde.contentEquals(invitacion(miNombre).huella))) return "Ese código no responde al de este teléfono. Primero tienen que escanear el tuyo desde el otro."
        llavero = null
        // Con claves nuevas se empieza de cero a contar lo entregado: el otro dirá qué tiene.
        estado = Estado(otro = texto, salida = estado.salida, buzonMio = estado.buzonMio, respuestas = estado.respuestas, respuestasV = estado.respuestasV,
            pide = if (rol == Rol.ENVIA) i.copia else i.copia && casa == null)
        // Quien mira empieza con una copia limpia: la anterior pudo venir de otro teléfono.
        if (familia && rol == Rol.RECIBE) { libro = Libro(); casa = null }
        guardar(this); return null
    }

    /** Si el otro teléfono todavía no confirmó tener todo lo de este. */
    val pendiente: Boolean get() = vinculado && if (familia) rol == Rol.ENVIA && (estado.otroTiene < libro.asientos.size || estado.otroVersion < (casa?.v ?: 0)) else if (rol == Rol.ENVIA) estado.otroTiene < libro.asientos.size || estado.otroRespuestas < estado.respuestasV || estado.pide
        else (casa?.let { estado.otroVersion < it.v } ?: false) || estado.otroPide || estado.pide

    val usaBuzon: Boolean get() = estado.buzonMio && estado.buzonOtro && (casa?.buzon ?: true)

    /** Responder «está bien» a una pregunta de quien paga. */
    @Synchronized fun responder(fecha: String) {
        val n = casa?.preguntas?.get(fecha) ?: return
        estado = estado.copy(respuestas = estado.respuestas + (fecha to n), respuestasV = estado.respuestasV + 1); guardar(this)
    }
    @Synchronized fun buzonMio(usar: Boolean) { estado = estado.copy(buzonMio = usar); guardar(this) }
    @Synchronized fun cambiar(f: (Estado) -> Estado) { estado = f(estado); guardar(this) }

    /** Arma el mensaje para el otro teléfono, sin cerrar: lo cierra el camino con [llaves]. */
    @Synchronized fun armar(hoy: String, dirs: List<String> = emptyList(), servidores: List<String> = emptyList(), segundos: Long = System.currentTimeMillis() / 1000): ByteArray {
        // El número sigue al reloj: así, después de volver a vincularse, lo nuevo siempre supera a lo que quedó en el buzón.
        val k = checkNotNull(llaves) { "Todavía no está vinculado" }; estado = estado.copy(salida = maxOf(estado.salida + 1, segundos)); guardar(this)
        val j = JSONObject().put("s", estado.salida).put("sv", JSONArray(servidores.take(6))).put("b", estado.buzonMio).put("d", JSONArray(dirs.take(4))).put("n", libro.asientos.size).put("cv", casa?.v ?: 0).put("pi", estado.pide)
        if (rol == Rol.ENVIA) {
            val desde = Cuentas.anterior(hoy.take(7)) + "-01"
            val primero = libro.asientos.firstOrNull { it.fecha >= desde }?.n ?: (libro.asientos.size + 1)
            val tramo = libro.asientos.drop(minOf(primero, estado.otroTiene + 1) - 1)
            // El primero lleva la huella anterior; las demás se calculan al recibir.
            j.put("l", JSONArray(tramo.mapIndexed { i, a -> JSONObject(a.json()).also { if (i > 0) it.remove("a") } }))
            if (libro.asientos.isNotEmpty()) j.put("se", Base64.getEncoder().encodeToString(k.sellar(libro.asientos.size, libro.ultima)))
            j.put("re", JSONObject().also { r -> estado.respuestas.forEach { (f, n) -> r.put(f, n) } }).put("rv", estado.respuestasV)
            if (estado.otroPide || familia) casa?.let { j.put("c", it.json()) }
        } else if (!familia) {
            j.put("rv", estado.otroRespuestas)
            casa?.let { j.put("c", it.json()) }
            if (estado.otroPide) j.put("l", JSONArray(libro.asientos.map { JSONObject(it.json()) }))
        }
        return Compacto.comprimir(j.toString())
    }

    /**
     * Entiende un mensaje ya abierto, que vino por [por]. Devuelve null si está dañado o es más viejo
     * que otro ya recibido.
     */
    @Synchronized fun recibir(claro: ByteArray, por: String, ahora: Long): Novedades? {
        val k = llaves ?: return null
        val n = try { leer(JSONObject(Compacto.abrir(claro) ?: return null), k) } catch (e: JSONException) { null } catch (e: IllegalArgumentException) { null } ?: return null
        estado = estado.copy(recibido = ahora, recibidoPor = por); guardar(this)
        return n
    }

    private fun leer(j: JSONObject, k: Llavero): Novedades? {
        val s = j.getLong("s"); if (s <= estado.entrada) return null
        var e = estado.copy(entrada = s, buzonOtro = j.getBoolean("b"), otroPide = j.getBoolean("pi"), dirs = j.optJSONArray("d").textos().filter { Dirs.socket("$it/1") != null }.take(4).ifEmpty { estado.dirs },
            servidores = j.optJSONArray("sv").textos().filter { it.startsWith("wss://") && it.length < 100 }.take(6).ifEmpty { estado.servidores })
        val n = j.getInt("n"); val cv = j.getInt("cv"); val r = if (rol == Rol.ENVIA) leerDeQuienPaga(j, e, n, cv) else leerDeQuienTrabaja(j, e, k, n, cv)
        e = r.first; estado = e
        return r.second
    }

    private fun leerDeQuienTrabaja(j: JSONObject, e0: Estado, k: Llavero, n: Int, cv: Int): Pair<Estado, Novedades> {
        var e = e0.copy(otroVersion = if (casa == null) 0 else cv); val fechas = ArrayList<String>(); var choque = false
        val l = j.optJSONArray("l"); val sello = j.optString("se")
        if (n > 0 && !e.otroPide) {
            // Primero se arma aparte y se comprueba la firma sobre el final; recién entonces se guarda.
            val copia = Libro(libro.asientos); var ant: String? = null; val antes = copia.asientos.size
            for (i in 0 until (l?.length() ?: 0)) {
                val o = l!!.getJSONObject(i); if (i > 0) o.put("a", ant)
                val a = Asiento.de(o.toString()); if (a == null || !copia.aceptar(a)) { choque = true; break }
                ant = a.huella
            }
            val firma = try { Base64.getDecoder().decode(sello) } catch (x: IllegalArgumentException) { ByteArray(0) }
            if (!choque && copia.asientos.size == n && k.selloValido(n, copia.ultima, firma)) {
                libro = copia; fechas += copia.asientos.drop(antes).map { it.fecha }.distinct()
                e = e.copy(sello = "$n|${copia.ultima}|$sello", conflicto = false)
            } else { choque = true; e = e.copy(conflicto = true) }
        }
        if (familia) {
            val c = j.optJSONObject("c")?.let { Casa.de(it) }; val cambia = c != null && c != casa && (estado.entrada == 0L || c.v >= (casa?.v ?: 0)); if (cambia) casa = c
            return e to Novedades(fechas, casa = if (cambia) c else null, conflicto = choque)
        }
        val nuevas = j.optJSONObject("re").enteros().filter { (f, x) -> (e.respuestas[f] ?: 0) < x }
        e = e.copy(respuestas = e.respuestas + nuevas, otroRespuestas = j.optInt("rv"))
        var recuperado = false
        if (casa == null) j.optJSONObject("c")?.let { Casa.de(it) }?.let { casa = it; e = e.copy(pide = false, otroVersion = it.v); recuperado = true }
        return e to Novedades(fechas, respuestas = nuevas.keys.sorted(), recuperado = recuperado, conflicto = choque)
    }

    private fun leerDeQuienPaga(j: JSONObject, e0: Estado, n: Int, cv: Int): Pair<Estado, Novedades> {
        // Un familiar solo confirma qué tiene. Si mandara otra cosa, no se mira.
        if (familia) return e0.copy(otroTiene = minOf(n, libro.asientos.size), otroVersion = cv, otroPide = false) to Novedades()
        var e = e0.copy(otroRespuestas = j.optInt("rv")); var recuperado = false
        if (e.pide && j.has("l")) {
            // Teléfono nuevo: la copia del otro es la base, y lo que ya se anotó acá se vuelve a anotar encima.
            val l = j.getJSONArray("l"); val base = Libro((0 until l.length()).map { requireNotNull(Asiento.de(l.getJSONObject(it).toString())) })
            var comun = 0; while (comun < minOf(base.asientos.size, libro.asientos.size) && base.asientos[comun] == libro.asientos[comun]) comun++
            // Si es el mismo teléfono que se volvió a vincular, su libro ya tiene todo lo de la copia: queda como está.
            val completo = comun == base.asientos.size
            if (!completo) for (a in libro.asientos.drop(comun)) a.dia?.let { d -> base.anotar(d, a.creado, a.dudosa) } ?: run { if (base.vigente(a.fecha) != null) base.borrar(a.fecha, a.creado, a.dudosa) }
            if (!completo) libro = base; e = e.copy(pide = false); recuperado = true
        }
        e = e.copy(otroTiene = if (e.pide) 0 else minOf(n, libro.asientos.size))
        val c = j.optJSONObject("c")?.let { Casa.de(it) }; val antes = casa
        val nueva = c != null && (antes == null || c.v > antes.v || estado.entrada == 0L) && c != antes
        if (nueva) casa = c
        return e to Novedades(casaAntes = if (nueva) antes else null, casa = if (nueva) c else null, recuperado = recuperado)
    }
}
