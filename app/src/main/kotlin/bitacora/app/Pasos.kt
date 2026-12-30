package bitacora.app

import android.content.Intent
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import bitacora.nucleo.Rol
import bitacora.ui.Estilo
import bitacora.ui.Paleta

/**
 * Los primeros pasos con cada casa o persona, de a uno: la app lleva al que sigue, lo hace con la persona y vuelve
 * acá. Se puede dejar y retomar; lo que ya está hecho se nota solo, no se guarda por dónde iba.
 */
class Pasos(private val a: MainActivity) {
    private val k get() = a.k
    private val v get() = a.v

    private class Paso(val nombre: String, val hecho: Boolean, val detalle: String, val boton: String, val saltear: String? = null, val ir: () -> Unit)

    private fun lista(): List<Paso> {
        val v = v; val n = v.nodo; val trabaja = v.rol == Rol.ENVIA; val faltan = Permisos.faltan(a).isNotEmpty() || Permisos.faltaFondo(a)
        if (v.mira) return listOf(
            Paso("La app en los dos teléfonos", n.vinculado || v.p.getBoolean("instalada", false), "${v.socio} también necesita la app en su teléfono, con las horas ya cargadas.", "Instalar en el de ${v.socio}") { instalar() },
            Paso("Vincular los dos", n.vinculado && !v.aMedias, if (v.aMedias) "Falta que ${v.socio} escanee tu código." else "Júntense con los dos teléfonos. En el suyo, ${v.socio} entra en Ajustes, «Quién puede ver», te suma y muestra su código.", if (v.aMedias) "Mostrar mi código" else "Vincular ahora") { vincular() },
            Paso("Huella o PIN", Candado.activo(a) || Datos.marca(a, "sinCandado"), "Para que nadie más vea las horas si usa tu teléfono.", "Crear un PIN", "candado") { a.app.crearPin({ abrir() }) { abrir() } },
        )
        return listOfNotNull(
            Paso("La app en los dos teléfonos", n.vinculado || v.p.getBoolean("instalada", false), "${v.otro} también necesita la app en su teléfono.", "Instalar en el de ${v.otro}") { instalar() },
            Paso("Vincular los dos", n.vinculado && !v.aMedias, if (v.aMedias) "Falta que ${v.otro} escanee tu código." else if (!trabaja && v.casa == null) "En su teléfono, ${v.otro} entra en Ajustes, «Más», «Cambio de teléfono»."
                else "Júntense con los dos teléfonos. En el suyo, ${v.otro} elige «${if (trabaja) "Para saber cuánto pagar" else "Para anotar mis horas"}» y llega hasta este paso. Si ya se habían vinculado: Ajustes, «Más», «Cambio de teléfono».", if (v.aMedias) "Mostrar mi código" else "Vincular ahora") { vincular() },
            Paso("Dar los permisos", n.vinculado && !faltan, "Con eso las horas pasan solas de un teléfono al otro.", "Dar los permisos") { a.darPermisos { abrir() } },
            if (!trabaja && v.casa != null) Paso("Los días que viene", v.casa!!.habituales.isNotEmpty() || saltado("dias"), "Con sus días habituales, la app avisa si falta anotar alguno.", "Elegir los días", "dias") { a.ajustes.habituales { abrir() } } else null,
            Paso("Huella o PIN", Candado.activo(a) || Datos.marca(a, "sinCandado"), "Para que nadie más vea las horas si usa tu teléfono.", "Crear un PIN", "candado") { a.app.crearPin({ abrir() }) { abrir() } },
        )
    }
    private fun saltado(x: String) = v.p.getBoolean("salteo-$x", false)

    /** [recien]: se acaba de crear, así que se saluda. */
    fun abrir(recien: Boolean = false) {
        val l = lista(); val sigue = l.firstOrNull { !it.hecho } ?: run { listo(); return }
        val col = a.hoja(if (recien) "Hola, ${v.yo}. Vamos de a un paso" else "Primeros pasos con ${v.socio}")
        l.forEachIndexed { i, x -> col.addView(renglon(i + 1, x, x === sigue).apply { layoutParams = k.ancho(if (i == 0) 16 else 8) }) }
        col.addView(k.texto(sigue.detalle, 16f, color = Paleta.suave, arriba = 16))
        a.pie(col, k.boton(sigue.boton) { sigue.ir() }, k.boton(if (sigue.saltear == null) "Seguir después" else "Ahora no", Estilo.TONAL) {
            when (sigue.saltear) { null -> { a.aviso = ""; a.inicio() }; "candado" -> { Datos.marca(a, "sinCandado", true); abrir() }; else -> { v.p.edit().putBoolean("salteo-${sigue.saltear}", true).apply(); abrir() } }
        }, volver = false)
        (col.getChildAt(col.childCount - 2).layoutParams as LinearLayout.LayoutParams).topMargin = k.dp(16)
    }

    private fun renglon(n: Int, x: Paso, sigue: Boolean): View = LinearLayout(a).apply {
        gravity = Gravity.CENTER_VERTICAL; contentDescription = "Paso $n, ${x.nombre}: ${if (x.hecho) "hecho" else if (sigue) "es el que sigue" else "falta"}"
        addView(k.texto(if (x.hecho) "✓" else "$n", 15f, 700, if (x.hecho || !sigue) Paleta.petroleo else Paleta.sobrePrimario, 0).apply {
            gravity = Gravity.CENTER; background = k.fondo(if (sigue) Paleta.petroleo else Paleta.tonal, 99); layoutParams = LinearLayout.LayoutParams(k.dp(28), k.dp(28)); setPadding(0, 0, 0, 0)
        })
        addView(k.texto(x.nombre, 17f, if (sigue) 700 else 400, if (sigue) Paleta.tinta else Paleta.suave, 0).apply { layoutParams = k.parte(12) })
    }

    private fun vincular() { if (v.aMedias) a.alta.terminar() else if (v.mira || v.p.getBoolean("buzonVisto", false)) a.alta.vincular() else a.alta.buzon { v.p.edit().putBoolean("buzonVisto", true).apply(); a.alta.vincular() } }

    fun instalar(v: Vinculo = this.v, volver: () -> Unit = { abrir() }) {
        val col = a.hoja("La app en el teléfono de ${v.socio}", "Si están juntos, que apunte su cámara a este código.") { volver() }
        col.addView(Codigos.vista(a, listOf(Version.DESCARGA)), k.elastico(12)); a.brillo(true); a.alSalir = { a.brillo(false) }
        col.addView(k.boton("Ya la tiene") { v.p.edit().putBoolean("instalada", true).apply(); volver() })
        col.addView(k.fila(k.boton("Volver", Estilo.TONAL) { volver() }, k.boton("Mandar el enlace", Estilo.TONAL) {
            // La persona elige por dónde y a quién: la app solo prepara el texto.
            a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Instalá «Bitácora de horas» en tu teléfono Android, así llevamos las horas juntos: ${Version.DESCARGA}"), null))
        }))
    }

    private fun listo() {
        if (v.p.getBoolean("pasosListos", false)) { a.aviso = ""; a.inicio(); return }
        v.p.edit().putBoolean("pasosListos", true).apply(); if (v.mira) { a.aviso = ""; a.inicio(); return }; val trabaja = v.rol == Rol.ENVIA; val col = a.hoja("Ya está todo listo")
        col.addView(k.tarjeta().apply {
            layoutParams = k.ancho(24)
            addView(k.texto(if (trabaja) "Cuando llegues, tocá la puerta. Cuando te vayas, también." else "${v.otro} anota sus horas y te llegan solas. A fin de mes ves cuánto pagar.", 18f, 500, arriba = 0))
            addView(k.texto(if (trabaja) "Si te equivocás, todo se puede corregir." else "Si algo no coincide, le podés preguntar desde acá."))
        })
        col.addView(k.texto("${Familia.quienesVen(v)}. La app no usa tu ubicación, tus contactos ni tus fotos.", 16f, color = Paleta.suave, arriba = 16))
        col.addView(k.texto(if (trabaja) "¿Trabajás en otra casa? Tocá el nombre de esta, arriba, y agregala." else "¿Le pagás a alguien más? Tocá el nombre, arriba, y sumá a esa persona.", 16f, color = Paleta.suave, arriba = 12))
        a.pie(col, k.boton("Empezar") { a.aviso = ""; a.inicio() }, volver = false)
    }
}
