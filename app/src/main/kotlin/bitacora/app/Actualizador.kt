package bitacora.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import bitacora.calculo.Casa
import bitacora.calculo.Cuentas
import bitacora.calculo.Decision
import bitacora.calculo.Escala
import bitacora.calculo.Escalas
import bitacora.calculo.Feriado
import bitacora.calculo.Feriados
import bitacora.calculo.LectorEscala
import bitacora.calculo.Modo
import bitacora.calculo.Textos
import bitacora.nucleo.Rol
import org.json.JSONArray
import org.json.JSONObject
import kotlin.concurrent.thread

/**
 * Una vez por día busca la escala nueva y los feriados. Nada se aplica sin pasar los controles, todo
 * cambio avisa y se puede volver atrás, y el valor hora nunca baja solo.
 */
object Actualizador {
    /** Un aviso para mostrar en la pantalla de quien paga. [antes]: la configuración previa, si se puede volver. */
    class Novedad(val id: Long, val titulo: String, val texto: String, val aMano: Boolean, val antes: String?)

    /** De dónde salen los datos. Las pruebas la reemplazan. */
    interface Fuente { /** El mes que dice el documento y los valores. */ fun escala(mes: String): Pair<String, Escala>?; fun feriados(anio: Int): Map<String, Feriado>? }
    @Volatile var fuente: Fuente = FuenteOficial

    private fun lista(v: Vinculo) = JSONArray(v.p.getString("novedades", "[]"))
    fun novedad(v: Vinculo): Novedad? = lista(v).optJSONObject(0)?.let { Novedad(it.getLong("i"), it.getString("t"), it.getString("x"), it.optBoolean("m"), it.optString("a").ifEmpty { null }) }
    fun vista(v: Vinculo, n: Novedad) { val l = lista(v); v.p.edit().putString("novedades", JSONArray((0 until l.length()).map { l.getJSONObject(it) }.filter { it.getLong("i") != n.id }).toString()).apply() }
    private fun avisar(c: Context, v: Vinculo, titulo: String, texto: String, aMano: Boolean = false, antes: Casa? = null) {
        val l = lista(v); v.p.edit().putString("novedades", JSONArray((0 until l.length()).map { l.getJSONObject(it) }.filter { it.getString("t") != titulo }.takeLast(5) +
            JSONObject().put("i", System.nanoTime()).put("t", titulo).put("x", texto).put("m", aMano).put("a", antes?.json()?.toString() ?: "")).toString()).apply()
        Avisos.mostrar(c, v, "auto", titulo, texto)
    }
    /** Vuelve a lo que cambió la actualización: valores, escalas y feriados. Lo demás queda como está. */
    fun volverAtras(v: Vinculo, n: Novedad) {
        val a = n.antes?.let { Casa.de(JSONObject(it)) } ?: return
        v.configurar { c -> c.con("Se volvió al valor anterior.") { copy(valores = a.valores, feriados = a.feriados, confirmado = maxOf(a.confirmado, confirmado)) } }; vista(v, n)
    }

    private fun p(c: Context) = c.applicationContext.getSharedPreferences("actualizador", Context.MODE_PRIVATE)
    fun ultima(c: Context): String = p(c).getLong("t", 0).let { if (it == 0L) "Todavía no se buscó." else "Última búsqueda: ${java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).let { d -> "%d/%d, %02d:%02d".format(d.dayOfMonth, d.monthValue, d.hour, d.minute) }}." }

    /** La revisión diaria. No hace nada si ya se hizo hoy, si no hay internet o si acá no se paga a nadie. */
    fun revisar(c: Context) {
        if (Datos.de(c, Rol.RECIBE).none { it.casa != null } || p(c).getString("dia", "") == Reloj.hoy() || !Red.hay(c)) return
        correr(c)
    }
    fun buscar(c: Context, listo: (String) -> Unit) {
        val ap = c.applicationContext
        thread(name = "actualizador") { val r = try { if (!Red.hay(ap)) "No hay internet." else correr(ap) } catch (e: RuntimeException) { "No se pudo buscar." }; Handler(Looper.getMainLooper()).post { listo(r) } }
    }

    @Synchronized fun correr(c: Context): String {
        val mes = Reloj.mes(); val anio = mes.take(4).toInt(); val l = Datos.de(c, Rol.RECIBE).filter { it.casa != null }
        val faltaEscala = l.any { mes !in it.casa!!.escalas }
        val escala = if (faltaEscala) fuente.escala(mes) else null
        val feriados = (listOf(anio) + if (mes.endsWith("12")) listOf(anio + 1) else emptyList()).associateWith { fuente.feriados(it) }
        for (v in l) { if (escala != null && mes !in v.casa!!.escalas) aplicarEscala(c, v, escala.second, mes, escala.first); feriados.forEach { (_, f) -> if (f != null) aplicarFeriados(c, v, f) } }
        val respondio = escala != null || feriados.values.any { it != null }
        val e = p(c).edit().putLong("t", Reloj.ms()); if (respondio && (escala != null || !faltaEscala)) e.putString("dia", Reloj.hoy()); e.apply()
        Handler(Looper.getMainLooper()).post { Sincro.alCambiar?.invoke() }
        return when { escala != null -> "Llegó la escala de ${Textos.mes("$mes-01")}."; faltaEscala -> "Todavía no está la escala de ${Textos.mes("$mes-01")}. La app vuelve a buscar mañana."; respondio -> "No hay cambios."; else -> "Las fuentes no respondieron. La app vuelve a probar mañana." }
    }

    fun aplicarEscala(c: Context, v: Vinculo, nueva: Escala, mes: String, leido: String = mes) {
        val casa = v.casa!!; val nom = Textos.mes("$mes-01"); val vigente = casa.ultimaEscala; val anterior = casa.escalas[vigente]; val act = casa.valorEn("$mes-01"); val hoyVale = Textos.plata(act, 2)
        // Si pasaron varios meses sin leerla, el tope de aumento vale por cada uno.
        var meses = 1; var m = Cuentas.siguiente(vigente); while (m < mes) { meses++; m = Cuentas.siguiente(m) }
        val d = if (anterior == null) Decision.NoCierra(listOf("No hay una escala anterior para comparar.")) else Escalas.decidir(casa.acuerdo, act, nueva, anterior, leido, mes, casa.salto * meses, casa.autoValor)
        fun guardar(nota: String?, f: Casa.() -> Casa = { this }) = v.configurar { x -> x.con(nota) { copy(escalas = (escalas + (mes to nueva)).toSortedMap().entries.toList().takeLast(4).associate { it.key to it.value }).f() } }
        if (mes in casa.cierres) { if (d !is Decision.NoCierra) guardar(null); return }
        when (d) {
            is Decision.NoCierra -> avisar(c, v, "Llegó la escala de $nom, pero no cierra", "${d.fallas.joinToString(" ")} No se aplicó: sigue valiendo $hoyVale la hora.", true)
            is Decision.AMano -> { guardar(null); avisar(c, v, "Ya está la escala de $nom", "El mínimo es ${Textos.plata(d.minimo, 2)}. Tu valor se carga a mano: hoy es $hoyVale.", true) }
            is Decision.Apagada -> { guardar(null); avisar(c, v, "Ya está la escala de $nom", "Con tu ajuste, la hora pasaría a ${Textos.plata(d.sugerido, 2)}. La actualización automática está apagada.", true) }
            is Decision.Baja -> { guardar(null); avisar(c, v, "La escala da menos que el valor actual", "Daría ${Textos.plata(d.sugerido, 2)} y hoy vale $hoyVale. La app nunca baja el valor sola.", true) }
            is Decision.Aplicar -> if (d.valor == act) guardar(null) { copy(confirmado = mes) } else {
                guardar("Desde el 1/${mes.substring(5).toInt()}, la hora vale ${Textos.plata(d.valor, 2)}. Actualización automática con la escala de ARCA de $nom.") { copy(valores = valores.filter { it.desde < "$mes-01" } + bitacora.calculo.Valor("$mes-01", d.valor), confirmado = mes) }
                avisar(c, v, "La hora se actualizó sola: $hoyVale a ${Textos.plata(d.valor, 2)}", "Rige desde el 1/${mes.substring(5).toInt()}, según la escala de ARCA de $nom. Pasó todos los controles y ${v.otro} también recibe el aviso.", antes = casa)
            }
        }
    }

    fun aplicarFeriados(c: Context, v: Vinculo, f: Map<String, Feriado>) {
        val casa = v.casa!!; val hoy = Reloj.hoy().take(7); val quitados = casa.historial.filter { it.startsWith("Feriado quitado") || "recargo." in it }
        // Solo suma los que faltan de acá en adelante; no toca lo cargado a mano ni vuelve a poner uno que se quitó.
        val nuevos = f.filter { (d, x) -> d.take(7) >= hoy && d !in casa.feriados && quitados.none { d.split('-').let { p -> "${p[2]}/${p[1]}" } in it && x.nombre in it } }; if (nuevos.isEmpty()) return
        val cuales = nuevos.keys.sorted().take(4).joinToString(", ") { "${Textos.bajo(it)} de ${Textos.mes(it)}" } + if (nuevos.size > 4) " y ${nuevos.size - 4} más" else ""
        if (!casa.autoFeriados) { if (v.p.getString("ferAviso", "") != cuales) { v.p.edit().putString("ferAviso", cuales).apply(); avisar(c, v, "Hay feriados nacionales nuevos", "$cuales. Agregalos en Ajustes, Feriados. La carga automática está apagada.") }; return }
        v.configurar { x -> x.con("Feriados agregados solos: $cuales.") { copy(feriados = (feriados + nuevos).toSortedMap()) } }
        avisar(c, v, if (nuevos.size == 1) "Se agregó un feriado nacional" else "Se agregaron feriados nacionales", "${cuales.replaceFirstChar { it.uppercase() }}. Si ${v.otro} trabaja un feriado, se paga con recargo; los puentes no llevan.", antes = casa)
    }
}

/**
 * ARCA publica la escala en un PDF por mes, con un nombre que sigue un patrón; si no está ahí, se busca
 * el enlace en su página. Los feriados salen de ArgentinaDatos, que no es oficial. No se manda nada
 * de la persona: son páginas públicas.
 */
object FuenteOficial : Actualizador.Fuente {
    private const val ARCA = "https://www.arca.gob.ar"

    override fun escala(mes: String): Pair<String, Escala>? {
        val (a, m) = mes.split('-'); val directo = "$ARCA/casasparticulares/categorias-y-remuneraciones/documentos/$a/Casas-particulares-remuneraciones-$m-${a.drop(2)}.pdf"
        bajar(directo)?.let { LectorEscala.leer(it) }?.takeIf { it.first == mes }?.let { return it }
        val pagina = bajar("$ARCA/casasparticulares/")?.let { String(it) } ?: return null
        return Regex("""href="([^"]*remuneraciones[^"]*\.pdf)"""", RegexOption.IGNORE_CASE).findAll(pagina).map { it.groupValues[1] }.distinct().take(3)
            .map { if (it.startsWith("/")) ARCA + it else it }.filter { it.startsWith("$ARCA/") && it != directo }.mapNotNull { u -> bajar(u)?.let { LectorEscala.leer(it) } }.firstOrNull { it.first == mes }
    }
    override fun feriados(anio: Int): Map<String, Feriado>? = bajar("https://api.argentinadatos.com/v1/feriados/$anio")?.let { Feriados.leer(String(it), anio) }

    private fun bajar(url: String): ByteArray? = try {
        (java.net.URL(url).openConnection() as java.net.HttpURLConnection).run {
            connectTimeout = 15_000; readTimeout = 20_000; setRequestProperty("User-Agent", "Mozilla/5.0")
            try { if (responseCode != 200) null else inputStream.use { i -> val o = java.io.ByteArrayOutputStream(); val t = ByteArray(16384); while (true) { val n = i.read(t); if (n < 0) break; o.write(t, 0, n); if (o.size() > 3_000_000) return null }; o.toByteArray() } } finally { disconnect() }
        }
    } catch (e: java.io.IOException) { null }
}
