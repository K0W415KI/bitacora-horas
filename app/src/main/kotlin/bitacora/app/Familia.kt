package bitacora.app

import android.widget.LinearLayout
import bitacora.nucleo.Rol
import bitacora.ui.Estilo
import bitacora.ui.Paleta

/**
 * Compartir con la familia. Quien paga administra; su familiar mira desde su propio teléfono y no puede cambiar nada.
 * De un lado están las pantallas de quien comparte (Ajustes, «Quién puede ver») y del otro, los ajustes de quien mira.
 */
class Familia(private val a: MainActivity) {
    private val k get() = a.k
    private val v get() = a.v

    // Quien comparte

    fun quienes() {
        val casa = v.casa!!; val l = Datos.compartidos(a, v); val col = a.hoja("Quién puede ver", "Solo vos cambiás los valores y cerrás el mes.") { a.ajustes.menu() }
        col.addView(k.ajuste("Qué ve ${v.otro}", if (casa.veMonto) "horas y monto" else "solo horas") {
            v.configurar { c -> c.con(if (c.veMonto) "${c.trabaja} ve solo las horas." else "${c.trabaja} ve las horas y el monto.") { copy(veMonto = !veMonto) } }; quienes()
        }.apply { layoutParams = k.ancho(24) })
        l.forEach { s -> col.addView(k.ajuste(s.otro, if (s.nodo.vinculado) "ve todo, sin cambiar" else "falta vincular") { uno(s) }) }
        // Se compartió desde otro teléfono: el código hay que mostrarlo de nuevo desde este.
        casa.familia.filter { n -> l.none { it.otro == n } }.forEach { n -> col.addView(k.ajuste(n, "vincular otra vez") { uno(compartir(n)) }) }
        a.pie(col, *listOfNotNull(if ((l.map { it.otro } + casa.familia).distinct().size < MAXIMO) k.boton("Sumar a alguien de mi familia", Estilo.TONAL) { sumar() } else null).toTypedArray())
    }

    private fun sumar() {
        a.alta.pedirTextos("¿Con quién querés compartir?", listOf("Su nombre" to ""), ::quienes, revisar = { t -> if (t[0].equals(v.otro, true) || (Datos.compartidos(a, v).map { it.otro } + v.casa!!.familia).any { it.equals(t[0], true) }) "Ya compartís con ${t[0]}." else null }) { t ->
            uno(compartir(t[0]))
        }
    }
    private fun compartir(nombre: String): Vinculo = Datos.nuevo(a, Rol.ENVIA, v.yo, nombre, papel = COMPARTE, de = v).also { it.alDia() }

    private fun uno(s: Vinculo) {
        val listo = s.nodo.vinculado
        val col = a.hoja(if (listo) "${s.otro} puede ver" else "Compartir con ${s.otro}", "Los días y las horas de ${v.otro}, y lo que se paga. No puede cambiar nada.", ::quienes)
        if (!listo) col.addView(k.tarjeta().apply {
            layoutParams = k.ancho(24); addView(k.texto("En el teléfono de ${s.otro}", 17f, 600, arriba = 0))
            addView(k.texto("Que instale la app, elija «Para ver lo que paga mi familia» y toque «Vincular ahora».", 16f, color = Paleta.suave))
        })
        col.addView(k.texto(if (v.nodo.usaBuzon) "Le llega solo, por el buzón cifrado. ${v.otro} se entera de que compartís con ${s.otro}." else "Para esto hace falta el buzón, y está apagado. Lo pueden prender vos, en Ajustes, «Más», «Cómo pasan los datos», y ${v.otro}, en sus ajustes.", 16f, color = if (v.nodo.usaBuzon) Paleta.suave else Paleta.tinta, arriba = 12))
        a.pie(col, *listOfNotNull(if (listo) null else k.boton("Mostrar mi código") { a.alta.vincular(s) { uno(s) } }, if (listo) null else k.boton("Instalarle la app", Estilo.TONAL) { a.pasos.instalar(s) { uno(s) } },
            if (listo) k.boton("Vincular de nuevo", Estilo.TONAL) { a.alta.vincular(s) { uno(s) } } else null, k.boton("Dejar de compartir", Estilo.PELIGRO) {
                a.confirmar("¿Dejar de compartir con ${s.otro}?", "No le llega nada más. Lo que ya recibió queda en su teléfono.", "Dejar de compartir", { uno(s) }) {
                    val nombre = s.otro; Datos.quitar(a, s); v.configurar { c -> if (nombre in c.familia) c.con("Se dejó de compartir con $nombre.") { copy(familia = familia - nombre) } else c }; quienes()
                }
            }).toTypedArray())
    }

    /** Se terminó de vincular el teléfono de [s]: queda anotado y quien trabaja se entera. */
    fun anotar(s: Vinculo) { val nombre = s.otro; v.configurar { c -> if (nombre in c.familia) c else c.con("Se comparte con $nombre, que puede ver todo sin cambiar nada.") { copy(familia = familia + nombre) } } }

    // Quien mira

    fun menu() {
        val col = a.hojaDe(Lugar.AJUSTES)
        a.repartir(col, listOf(
            k.ajuste("Lo lleva", v.socio) { info() },
            k.ajuste("Mes a mes", "cómo fue cada mes") { a.historia.lista { menu() } },
            k.ajuste("Casas y personas", "ver otra o agregar") { a.elegir(volver = ::menu) },
            a.app.fila(null),
        ))
    }

    private fun info() {
        val col = a.hoja("Lo lleva ${v.socio}", "Vos ves los días, las horas y lo que se paga. Los valores, las preguntas y el cierre del mes los maneja ${v.socio} desde su teléfono.") { menu() }
        a.pie(col, k.boton("Vincular de nuevo", Estilo.TONAL) { a.alta.vincular { info() } }, k.boton("Dejar de ver", Estilo.PELIGRO) { dejar { info() } })
    }
    fun dejar(volver: () -> Unit) = a.confirmar("¿Dejar de ver ${if (v.casa == null) "lo que lleva ${v.socio}" else "lo de ${v.otro}"}?", "Se borra de este teléfono. ${v.socio} sigue como siempre.", "Borrar de este teléfono", volver) { Datos.quitar(a, v); a.paga.mesVisto = ""; a.aviso = ""; a.inicio() }

    /** Todavía no llegó nada: es la principal de quien mira hasta que lleguen los datos. */
    fun esperando() {
        val si = v.nodo.vinculado
        val col = a.hoja(if (si) "Esperando los datos de ${v.socio}" else "Falta vincular el teléfono de ${v.socio}", if (si) "Llegan solos en un par de minutos. Los dos teléfonos tienen que tener internet." else "Júntense con los dos teléfonos y escaneá su código.")
        a.atras = null // cuando lleguen se vuelve a pintar sola
        a.pie(col, *listOfNotNull(if (si) k.boton("Buscar ahora") { Sincro.ahora(a); a.inicio() } else null, k.boton(if (v.aMedias) "Terminar de vincular" else if (si) "Vincular de nuevo" else "Vincular", if (si) Estilo.TONAL else Estilo.PRINCIPAL) { if (si && !v.aMedias) a.alta.vincular { a.inicio() } else a.pasos.abrir() },
            k.boton("Dejar de ver", Estilo.TONAL) { dejar { a.inicio() } }, if (Datos.vinculos(a).size > 1) k.boton("Ver otra casa o persona", Estilo.TONAL) { a.elegir() } else null).toTypedArray(), volver = false)
    }

    companion object {
        const val MAXIMO = 3
        /** Quiénes ven los datos, dicho para quien usa este teléfono. */
        fun quienesVen(v: Vinculo): String {
            val f = v.casa?.familia ?: emptyList(); if (f.isEmpty()) return "Los datos solo los ven vos y ${v.otro}"
            return "Los datos los ven vos, ${(listOf(v.otro) + f).let { l -> l.dropLast(1).joinToString(", ") + " y " + l.last() }}"
        }
    }
}
