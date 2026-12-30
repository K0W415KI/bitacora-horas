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
        casa.familia.filter { n -> l.none { it.otro == n } }.forEach { n -> col.addView(k.ajuste(n, "vincular otra vez") { codigo(compartir(n)) }) }
        a.pie(col, *listOfNotNull(if ((l.map { it.otro } + casa.familia).distinct().size < MAXIMO) k.boton("Sumar a alguien de mi familia", Estilo.TONAL) { sumar() } else null).toTypedArray())
    }

    private fun sumar() {
        a.alta.pedirTextos("¿Con quién querés compartir?", listOf("Su nombre" to ""), ::quienes, revisar = { t -> if (t[0].equals(v.otro, true) || (Datos.compartidos(a, v).map { it.otro } + v.casa!!.familia).any { it.equals(t[0], true) }) "Ya compartís con ${t[0]}." else null }) { t ->
            codigo(compartir(t[0]))
        }
    }
    private fun compartir(nombre: String): Vinculo = Datos.nuevo(a, Rol.ENVIA, v.yo, nombre, papel = COMPARTE, de = v).also { it.alDia() }

    private fun uno(s: Vinculo) {
        val listo = s.nodo.vinculado; val si = v.nodo.usaBuzon
        val col = a.hoja(if (listo) "${s.otro} puede ver" else "Compartir con ${s.otro}", "Los días y las horas de ${v.otro}, y lo que se paga. No puede cambiar nada.", ::quienes)
        col.addView(k.texto(if (si) "Le llega solo, por el buzón cifrado. ${v.otro} se entera de que compartís con ${s.otro}." else "Para esto hace falta el buzón, y está apagado. Lo pueden prender vos, en Ajustes, «Más», «Cómo pasan los datos», y ${v.otro}, en sus ajustes.", 16f, color = if (si) Paleta.suave else Paleta.tinta, arriba = 12))
        a.pie(col, *listOfNotNull(if (!si) null else if (listo) k.boton("Cambió de teléfono", Estilo.TONAL) { codigo(s) } else k.boton("Mostrar el código") { codigo(s) }, k.boton("Dejar de compartir", Estilo.PELIGRO) {
                a.confirmar("¿Dejar de compartir con ${s.otro}?", "No le llega nada más. Lo que ya recibió queda en su teléfono.", "Dejar de compartir", { uno(s) }) {
                    val nombre = s.otro; Datos.quitar(a, s); v.configurar { c -> if (nombre in c.familia) c.con("Se dejó de compartir con $nombre.") { copy(familia = familia - nombre) } else c }; quienes()
                }
            }).toTypedArray())
    }

    /** Un solo código para todo: con la cámara del teléfono baja la app, y desde la app deja los dos vinculados. */
    private fun codigo(s: Vinculo) {
        if (!v.nodo.usaBuzon) { uno(s); return }; val trabaja = v.otro
        val col = a.hoja("Que ${s.otro} escanee esto", "¿No tiene la app? La baja apuntando la cámara de su teléfono. Después la abre, toca «Para ver lo que paga mi familia» y apunta acá.") { uno(s) }
        col.addView(Codigos.vista(a, listOf(Pases.texto(s))), k.elastico(12))
        val nota = k.texto("Esperando a ${s.otro}…", 16f, 500, arriba = 8).apply { gravity = android.view.Gravity.CENTER; accessibilityLiveRegion = android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE }; col.addView(nota)
        col.addView(k.boton("Volver", Estilo.TONAL) { uno(s) })
        val sigue = java.util.concurrent.atomic.AtomicBoolean(true); a.brillo(true); a.alSalir = { sigue.set(false); a.brillo(false) }
        Pases.esperar(a, s, { sigue.get() }, { bien -> a.runOnUiThread { if (sigue.get()) nota.text = if (bien) "Esperando a ${s.otro}…" else "No hay conexión. Los dos teléfonos necesitan internet." } }) { a.runOnUiThread { if (sigue.get()) unidos(s, trabaja) } }
    }
    private fun unidos(s: Vinculo, trabaja: String) = a.pie(a.hoja("Listo, ${s.otro} ya puede ver", "Los días, las horas y lo que se paga le llegan solos, en un par de minutos. $trabaja recibe un aviso.", ::quienes), k.boton("Seguir") { quienes() }, volver = false)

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
        a.pie(col, k.boton("Escanear su código otra vez", Estilo.TONAL) { a.alta.mirar(v) { info() } }, k.boton("Dejar de ver", Estilo.PELIGRO) { dejar { info() } })
    }
    fun dejar(volver: () -> Unit) = a.confirmar("¿Dejar de ver ${if (v.casa == null) "lo que lleva ${v.socio}" else "lo de ${v.otro}"}?", "Se borra de este teléfono. ${v.socio} sigue como siempre.", "Borrar de este teléfono", volver) { Datos.quitar(a, v); a.paga.mesVisto = ""; a.aviso = ""; a.inicio() }

    /** Todavía no llegó nada: es la principal de quien mira hasta que lleguen los datos. */
    fun esperando() {
        val si = v.nodo.vinculado && !Pases.vencio(v)
        val col = a.hoja(if (si) "Esperando los datos de ${v.socio}" else "Falta vincular el teléfono de ${v.socio}", if (si) "Llegan solos, en un par de minutos. Los dos teléfonos tienen que tener internet." else "En su teléfono, ${v.socio} entra en Ajustes, «Quién puede ver», toca tu nombre y te muestra el código.")
        a.atras = null // cuando lleguen se vuelve a pintar sola
        a.pie(col, *listOfNotNull(if (si) k.boton("Buscar ahora") { Pases.contestar(a, v); Sincro.ahora(a); a.inicio() } else null, k.boton(if (si) "Escanear otra vez" else "Escanear su código", if (si) Estilo.TONAL else Estilo.PRINCIPAL) { a.alta.mirar(v) { a.inicio() } },
            k.boton("Dejar de ver", Estilo.TONAL) { dejar { a.inicio() } }, if (Datos.vinculos(a).size > 1) k.boton("Ver otra casa o persona", Estilo.TONAL) { a.elegir() } else null).toTypedArray(), volver = false)
    }

    companion object {
        const val MAXIMO = 3
        /** Se vinculó el teléfono de [s]: queda anotado y quien trabaja se entera. */
        fun anotar(c: android.content.Context, s: Vinculo) { val nombre = s.otro; Datos.conId(c, s.p.getString("de", ""))?.configurar { x -> if (nombre in x.familia) x else x.con("Se comparte con $nombre, que puede ver todo sin cambiar nada.") { copy(familia = familia + nombre) } } }
        /** Quiénes ven los datos, dicho para quien usa este teléfono. */
        fun quienesVen(v: Vinculo): String {
            val f = v.casa?.familia ?: emptyList(); if (f.isEmpty()) return "Los datos solo los ven vos y ${v.otro}"
            return "Los datos los ven vos, ${(listOf(v.otro) + f).let { l -> l.dropLast(1).joinToString(", ") + " y " + l.last() }}"
        }
    }
}
