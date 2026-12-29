package bitacora.app

import android.content.Context
import bitacora.calculo.Calculo
import bitacora.calculo.Cuaderno
import bitacora.calculo.Libro
import bitacora.calculo.Redondeo
import bitacora.calculo.Tipo
import java.io.File
import java.time.LocalDateTime

/** La hora del teléfono. Las pruebas la reemplazan. */
object Reloj {
    var ahora: () -> LocalDateTime = { LocalDateTime.now() }
    fun hoy(): String = ahora().toLocalDate().toString()
    fun minutos(): Int = ahora().let { it.hour * 60 + it.minute }
    fun ms(): Long = ahora().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
}

/** Lo que la app guarda en este teléfono: los nombres y el libro. Nada sale de acá todavía. */
class Datos(c: Context) {
    private val ap = c.applicationContext
    private val p = ap.getSharedPreferences("bitacora", Context.MODE_PRIVATE)
    private val archivo = File(ap.filesDir, "libro.jsonl")

    /** Ningún nombre viene puesto: los escribe cada persona al empezar y los puede cambiar. */
    var miNombre: String
        get() = p.getString("yo", "") ?: ""
        set(v) = p.edit().putString("yo", v.trim()).apply()
    var suNombre: String
        get() = p.getString("otro", "") ?: ""
        set(v) = p.edit().putString("otro", v.trim()).apply()

    /** Lo va a fijar quien paga cuando los teléfonos se vinculen. Hasta entonces, la media hora más cercana. */
    val redondeo: Redondeo get() = Redondeo.valueOf(p.getString("redondeo", Redondeo.CERCANA.name)!!)

    /** Si el archivo está dañado no se pisa: queda guardado aparte y se empieza un libro nuevo. */
    val cuaderno: Cuaderno by lazy {
        val leido = if (archivo.exists()) Libro.deLineas(archivo.readText()) else Libro()
        if (leido == null) archivo.copyTo(File(ap.filesDir, "libro-con-error-${System.currentTimeMillis()}.jsonl"))
        Cuaderno(leido ?: Libro()) { l -> File(ap.filesDir, "libro.tmp").let { t -> t.writeText(l.lineas()); t.renameTo(archivo) } }
    }

    /** Cuánto suele durar una jornada, en minutos, según lo ya anotado. Sirve para sugerir horas de salida. */
    fun duracionHabitual(): Int {
        val l = cuaderno.libro.dias().filter { it.tipo == Tipo.TRABAJO && Calculo.completo(it) }.map { Calculo.minutos(it) }.sorted()
        return if (l.isEmpty()) 240 else l[l.size / 2]
    }

    fun borrarTodo() { p.edit().clear().commit(); archivo.delete() }
}
