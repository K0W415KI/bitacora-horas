package bitacora.calculo

import java.io.ByteArrayOutputStream
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/**
 * Lee la escala de salarios del PDF mensual de ARCA. No es un lector de PDF general: entiende las dos
 * formas en que se publicó en 2026 (hecha con Word y con LibreOffice). Ante cualquier duda devuelve
 * null; además, lo leído tiene que pasar los controles de [Escalas.controlar] antes de aplicarse.
 */
object LectorEscala {
    private class Trozo(val x: Double, val y: Double, val texto: String)
    private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
    private val MONTO = Regex("""\$\s*(-|\d{1,3}(?:\.\d{3})*,\d{2})""")

    /** El mes que dice el título, como «aaaa-mm», y los valores por hora. */
    fun leer(pdf: ByteArray): Pair<String, Escala>? = try { interpretar(trozos(pdf)) } catch (e: RuntimeException) { null }

    private fun interpretar(l: List<Trozo>): Pair<String, Escala>? {
        // Renglones: lo que está casi a la misma altura, de izquierda a derecha.
        val renglones = ArrayList<MutableList<Trozo>>()
        for (t in l.sortedByDescending { it.y }) { val r = renglones.lastOrNull(); if (r != null && r[0].y - t.y < 4) r += t else renglones += mutableListOf(t) }
        fun MutableList<Trozo>.texto() = sortedBy { it.x }.joinToString("") { it.texto }
        val m = Regex("""escala de salarios\s+(?:de\s+)?(\p{L}+)\s+(?:de\s+)?(20\d\d)""").find(renglones.joinToString("\n") { it.texto() }.lowercase().replace(Regex("[ \u00a0]+"), " ")) ?: return null
        val mes = MESES.indexOf(m.groupValues[1].replace("setiembre", "septiembre")); if (mes < 0) return null
        // Los títulos de las columnas dicen cuál es cuál: si vinieran al revés, se leen al revés.
        val titulo = renglones.map { it.texto().lowercase() }.firstOrNull { "con retiro" in it && "sin retiro" in it && "personal" !in it } ?: return null
        val alReves = titulo.indexOf("sin retiro") < titulo.indexOf("con retiro")

        val filas = renglones.filter { MONTO.findAll(it.texto()).count() >= 2 }; if (filas.size != 5) return null
        val bordeIzq = filas.minOf { f -> f.filter { '$' in it.texto }.minOf { it.x } } - 5
        // El nombre de cada categoría puede ocupar dos renglones: cada uno va con la fila de montos más cercana.
        val alto = filas.first()[0].y + 25; val bajo = filas.last()[0].y - 25; val nombres = Array(filas.size) { StringBuilder() }
        for (r in renglones) { val izq = r.filter { it.x < bordeIzq }.toMutableList(); if (izq.isNotEmpty() && r[0].y in bajo..alto) nombres[filas.indices.minByOrNull { Math.abs(filas[it][0].y - r[0].y) }!!].append(izq.texto()).append(' ') }
        val e = HashMap<Categoria, Par>()
        filas.forEachIndexed { i, f ->
            val n = nombres[i].toString().lowercase()
            val c = listOf("supervis" to Categoria.SUPERVISION, "espec" to Categoria.ESPECIFICAS, "caseros" to Categoria.CASEROS, "cuidado" to Categoria.CUIDADO, "generales" to Categoria.GENERALES).filter { it.first in n }.map { it.second }.singleOrNull() ?: return null
            val v = MONTO.findAll(f.texto()).map { it.groupValues[1].let { x -> if (x == "-") null else x.replace(".", "").replace(',', '.').toDouble() } }.take(2).toList()
            if (e.put(c, if (alReves) Par(v[1], v[0]) else Par(v[0], v[1])) != null) return null
        }
        return "%s-%02d".format(m.groupValues[2], mes + 1) to e
    }

    // Lo justo de PDF: objetos, fuentes con su tabla de letras, y los textos con su posición.

    private fun trozos(pdf: ByteArray): List<Trozo> {
        val s = String(pdf, Charsets.ISO_8859_1); require(s.startsWith("%PDF"))
        fun objeto(n: String): String { val i = Regex("""(?:^|[\r\n ])$n 0 obj""").find(s)?.range?.last ?: return ""; return s.substring(i + 1, s.indexOf("endobj", i).let { if (it < 0) s.length else it }) }
        fun flujo(desde: Int): ByteArray? { val i = s.indexOf("stream", desde).takeIf { it >= 0 } ?: return null; var p = i + 6; if (s[p] == '\r') p++; if (s[p] == '\n') p++; return inflar(pdf, p) }
        val fuentes = HashMap<String, Map<Int, String>?>()
        for (f in Regex("""/(F\d+) (\d+) 0 R""").findAll(s)) fuentes.getOrPut(f.groupValues[1]) {
            Regex("""/ToUnicode (\d+) 0 R""").find(objeto(f.groupValues[2]))?.let { t -> val n = t.groupValues[1]; Regex("""(?:^|[\r\n ])$n 0 obj""").find(s)?.let { flujo(it.range.last) }?.let { tabla(String(it, Charsets.ISO_8859_1)) } }
        }
        val r = ArrayList<Trozo>()
        for (m in Regex("""stream\r?\n""").findAll(s)) {
            if (m.range.first >= 3 && s.startsWith("end", m.range.first - 3)) continue
            val c = inflar(pdf, m.range.last + 1)?.let { String(it, Charsets.ISO_8859_1) } ?: continue
            // Solo las instrucciones de la página: una imagen o una letra también pueden traer «BT» de casualidad.
            if (c.take(400).all { it in ' '..'~' || it.isWhitespace() } && "BT" in c && "Tf" in c) textos(c, fuentes, r)
        }
        return r
    }

    private fun inflar(b: ByteArray, desde: Int): ByteArray? {
        val i = Inflater(); return try {
            i.setInput(b, desde, b.size - desde); val o = ByteArrayOutputStream(); val t = ByteArray(16384)
            while (!i.finished()) { val n = i.inflate(t); if (n == 0) break; o.write(t, 0, n); if (o.size() > 5_000_000) return null }; o.toByteArray()
        } catch (e: DataFormatException) { null } finally { i.end() }
    }

    private fun tabla(c: String): Map<Int, String> {
        fun letras(h: String) = h.chunked(4).map { it.toInt(16).toChar() }.joinToString("")
        val m = HashMap<Int, String>()
        for (b in Regex("""beginbfchar(.*?)endbfchar""", RegexOption.DOT_MATCHES_ALL).findAll(c)) for (x in Regex("""<(\w+)>\s*<(\w+)>""").findAll(b.groupValues[1])) m[x.groupValues[1].toInt(16)] = letras(x.groupValues[2])
        for (b in Regex("""beginbfrange(.*?)endbfrange""", RegexOption.DOT_MATCHES_ALL).findAll(c)) for (x in Regex("""<(\w+)>\s*<(\w+)>\s*<(\w{4})>""").findAll(b.groupValues[1])) {
            val (d, h, u) = x.destructured; for (k in d.toInt(16)..h.toInt(16)) m[k] = (u.toInt(16) + k - d.toInt(16)).toChar().toString()
        }
        return m
    }

    private val FICHAS = Regex("""\((?:[^\\()]++|\\.){0,400}+\)|<[0-9A-Fa-f\s]*>|/[^\s/<>\[\]()]+|-?\d*\.?\d+|[A-Za-z'"*]+""", RegexOption.DOT_MATCHES_ALL)
    private fun textos(c: String, fuentes: Map<String, Map<Int, String>?>, salida: MutableList<Trozo>) {
        val pila = ArrayList<String>(); var x = 0.0; var y = 0.0; var fuente: Map<Int, String>? = null; var dentro = false; val t = StringBuilder()
        fun soltar() { if (t.isNotEmpty()) salida += Trozo(x, y, t.toString()); t.setLength(0) }
        fun letras(f: String): String {
            val b = if (f[0] == '<') f.filter { it.isLetterOrDigit() }.chunked(2).map { it.padEnd(2, '0').toInt(16) } else buildList {
                var i = 1; while (i < f.length - 1) { if (f[i] != '\\') add(f[i].code) else { i++; if (f[i] in '0'..'7') { var n = 0; var k = 0; while (k < 3 && i < f.length - 1 && f[i] in '0'..'7') { n = n * 8 + (f[i] - '0'); i++; k++ }; i--; add(n) } else add(f[i].code) }; i++ }
            }
            return fuente?.let { m -> b.joinToString("") { m[it] ?: "" } } ?: String(ByteArray(b.size) { b[it].toByte() }, java.nio.charset.Charset.forName("windows-1252"))
        }
        for (m in FICHAS.findAll(c)) {
            val f = m.value; val ch = f[0]
            if (ch == '(' || ch == '<' || ch == '/' || ch == '-' || ch == '.' || ch.isDigit()) { pila += f; continue }
            when (f) {
                "BT" -> { dentro = true; x = 0.0; y = 0.0 }
                "ET" -> { soltar(); dentro = false }
                "Tf" -> pila.lastOrNull { it[0] == '/' }?.let { fuente = fuentes[it.drop(1)] }
                "Td", "TD" -> if (pila.size >= 2) { soltar(); x += pila[pila.size - 2].toDouble(); y += pila.last().toDouble() }
                "Tm" -> if (pila.size >= 6) { soltar(); x = pila[pila.size - 2].toDouble(); y = pila.last().toDouble() }
                "Tj", "TJ" -> if (dentro) pila.filter { it[0] == '(' || it[0] == '<' }.forEach { t.append(letras(it)) }
            }
            pila.clear()
        }
        soltar()
    }
}
