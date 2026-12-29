package bitacora.app

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import bitacora.calculo.Calculo
import bitacora.calculo.Cuentas
import bitacora.calculo.Textos
import bitacora.calculo.Tipo
import bitacora.nucleo.Rol
import bitacora.ui.Kit
import bitacora.ui.Paleta
import java.time.LocalDate

/** Un dato que se puede poner en la pantalla principal. */
enum class Dato(val nombre: String, val que: String, val plata: Boolean = false, val soloPaga: Boolean = false) {
    SEMANA("Esta semana", "horas"), DIAS("Días", "trabajados"), PASADO("Mes pasado", "el total"),
    HORA("Valor hora", "el de hoy", plata = true), AGUINALDO("Aguinaldo", "estimado", plata = true), ESTIMADO("Fin de mes", "estimado", plata = true, soloPaga = true),
}

/**
 * Qué se ve en la pantalla principal. Cada uno lo elige en su teléfono, por papel: qué va en el centro
 * y hasta tres datos. En un teléfono chico, lo que no entra no se muestra: nunca hay scroll.
 */
class Inicio(private val a: MainActivity) {
    private val k get() = a.k
    private val v get() = a.v
    private val paga get() = v.rol == Rol.RECIBE
    private val p get() = a.getSharedPreferences("inicio", Context.MODE_PRIVATE)
    private fun clave(x: String) = "$x-${v.rol.name}"

    var calendario: Boolean
        get() = p.getBoolean(clave("calendario"), false)
        set(x) = p.edit().putBoolean(clave("calendario"), x).apply()
    /** Los elegidos. De entrada, a quien paga le sirve saber cómo va a terminar el mes; a quien trabaja, cuánto lleva. */
    var datos: List<Dato>
        get() = (p.getString(clave("datos"), null) ?: if (paga) "ESTIMADO SEMANA DIAS" else "SEMANA DIAS").split(' ').mapNotNull { n -> Dato.values().find { it.name == n } }.filter { it in posibles() }
        set(x) = p.edit().putString(clave("datos"), x.joinToString(" ") { it.name }).apply()
    private fun posibles() = Dato.values().filter { (paga || !it.soloPaga) && (paga || !it.plata || v.casa?.veMonto == true) }

    fun elegir(nota: String = "") {
        val col = a.hoja("Pantalla") { if (paga) a.ajustes.menu() else a.trabaja.ajustes() }; val van = datos
        col.addView(k.ajuste("En el centro", if (calendario) "el calendario" else if (paga) "el total" else "la puerta") { calendario = !calendario; elegir() }.apply { layoutParams = k.ancho(14) })
        col.addView(k.ajuste("Tamaño de la letra", Letra.de(a).nombre) { a.app.letra() })
        col.addView(k.texto("Datos en la pantalla principal", 17f, 600, arriba = 18))
        col.addView(k.texto(nota.ifEmpty { "Elegí hasta tres. En un teléfono chico se ven los que entren." }, 15f, if (nota.isEmpty()) 400 else 600, if (nota.isEmpty()) Paleta.suave else Paleta.rojo, 4))
        a.grilla(col, posibles().map { d -> val si = d in van
            k.opcion((if (si) "✓ " else "") + d.nombre, d.que) { if (si) { datos = van - d; elegir() } else if (van.size == 3) elegir("Ya hay tres. Sacá uno para poner otro.") else { datos = van + d; elegir() } }.apply {
                if (si) { setTextColor(Paleta.sobrePrimario); background = k.fondo(Paleta.petroleo) }; contentDescription = "${d.nombre}, ${d.que}: ${if (si) "se ve" else "no se ve"}"
            }
        }, 10)
        a.pie(col)
    }

    private fun valor(d: Dato, m: String): Pair<String, String>? {
        val hoy = Reloj.hoy(); val actual = m == hoy.take(7); val ant = Cuentas.anterior(m); val q = v.cuentas; val monto = q != null && (paga || v.casa?.veMonto == true)
        return when (d) {
            Dato.SEMANA -> if (!actual) null else LocalDate.parse(hoy).let { it.minusDays(it.dayOfWeek.value - 1L).toString() }.let { lunes -> d.nombre to Textos.horas(v.nodo.libro.dias().filter { it.fecha in lunes..hoy }.sumOf { Calculo.horasDia(it, v.redondeo(it.fecha.take(7))) }) }
            Dato.DIAS -> v.nodo.libro.dias().count { it.fecha.startsWith(m) && it.tipo == Tipo.TRABAJO }.let { n -> (if (paga) "Trabajó" else "Trabajé") to if (n == 1) "1 día" else "$n días" }
            Dato.PASADO -> Textos.mes("$ant-01").replaceFirstChar { it.uppercase() } to if (monto) Textos.plata(q!!.total(ant)) else Textos.horas(v.horasDelMes(ant))
            Dato.HORA -> if (monto) d.nombre to Textos.plata(v.casa!!.valorEn(hoy)) else null
            Dato.AGUINALDO -> if (monto) d.nombre to Textos.plata(q!!.aguinaldo(m, hoy)) else null
            Dato.ESTIMADO -> null // lleva una barra: lo dibuja la pantalla de quien paga
        }
    }

    /** Los datos elegidos, en un renglón. null si no hay ninguno para mostrar. */
    fun renglon(m: String, tocar: (Dato) -> Unit): View? {
        val l = datos.mapNotNull { d -> valor(d, m)?.let { d to it } }; if (l.isEmpty()) return null
        return k.fila(*l.map { (d, x) -> k.opcion(x.first, x.second) { tocar(d) }.apply { setPadding(k.dp(4), k.dp(4), k.dp(4), k.dp(4)); if (paga) { setTextColor(Color.WHITE); background = k.fondo(Color.parseColor("#1F565D"), 14, onda = 0x55FFFFFF) } } }.toTypedArray(), arriba = 10).apply { tag = Kit.OPCIONAL }
    }

    /** El mes en chico, para mirar: al tocarlo se abre el calendario entero. */
    fun mes(m: String, falta: Set<String>, abrir: () -> Unit): View = k.tarjeta(Paleta.fondo, 18, 8).apply {
        val hoy = Reloj.hoy(); val dias = v.nodo.libro.dias().filter { it.fecha.startsWith(m) }.associateBy { it.fecha }; val uno = LocalDate.parse("$m-01"); val huecos = uno.dayOfWeek.value - 1
        layoutParams = k.ancho(8); isClickable = true; isFocusable = true; setOnClickListener { abrir() }
        contentDescription = "Calendario de ${Textos.mes("$m-01")}: ${dias.values.count { it.tipo == Tipo.TRABAJO }} días trabajados. Tocá para abrirlo"
        fun celda(s: String, letra: Int, fondo: Int? = null, borde: Boolean = false): TextView = k.texto(s, 14f, 600, letra, 0).apply {
            gravity = Gravity.CENTER; setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, minOf(textSize, k.dpf(15f))); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            if (fondo != null || borde) background = k.fondo(fondo ?: Color.TRANSPARENT, 8, borde = if (borde) Paleta.suave else null)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { val x = k.dp(1); setMargins(x * 3, x, x * 3, x) }
        }
        fun renglon(alto: Int, f: LinearLayout.() -> Unit) = addView(LinearLayout(a).apply { tag = Kit.RENGLON; f() }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, k.dp(alto)))
        renglon(20) { "LMMJVSD".forEach { addView(celda(it.toString(), Paleta.suave)) } }
        for (s in 0 until (huecos + uno.lengthOfMonth() + 6) / 7) renglon(28) {
            for (i in 0..6) {
                val n = s * 7 + i - huecos; if (n !in 0 until uno.lengthOfMonth()) { addView(celda("", Paleta.suave)); continue }
                val f = uno.plusDays(n.toLong()).toString(); val d = dias[f]
                addView(when {
                    f in falta || d != null && !Calculo.completo(d) && f < hoy -> celda("${n + 1}", Paleta.sobreAmarillo, Paleta.amarillo, f == hoy)
                    d == null -> celda("${n + 1}", if (f > hoy) Paleta.suave else Paleta.tinta, borde = f == hoy)
                    d.tipo == Tipo.TRABAJO -> celda("${n + 1}", Paleta.sobrePrimario, Paleta.petroleo, f == hoy)
                    else -> celda("${n + 1}", Paleta.petroleo, Paleta.tonal, f == hoy)
                })
            }
        }
    }
}
