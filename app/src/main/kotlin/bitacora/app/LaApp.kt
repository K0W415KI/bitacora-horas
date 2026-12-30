package bitacora.app

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Button
import bitacora.ui.Estilo
import bitacora.ui.Paleta

/** El tamaño de la letra de la app. Se suma al que cada uno tenga elegido en su teléfono. */
enum class Letra(val nombre: String, val por: Float) {
    CHICA("chica", 0.8f), NORMAL("normal", 0.9f), GRANDE("grande", 1.1f);
    companion object {
        private fun p(c: Context) = c.getSharedPreferences("letra", Context.MODE_PRIVATE)
        fun de(c: Context): Letra = values().find { it.name == p(c).getString("letra", "") } ?: NORMAL
        fun elegir(c: Context, x: Letra) = p(c).edit().putString("letra", x.name).apply()
        /** Con la letra del teléfono ya achicada no se baja más de lo que se puede leer. */
        fun escala(c: Context): Float = maxOf(0.7f, c.resources.configuration.fontScale * de(c).por)
    }
}

/** Ajustes → «La app»: la versión, los permisos, los avisos y la privacidad. Es la misma para los dos papeles. */
class LaApp(private val a: MainActivity) {
    private val k get() = a.k
    private val v get() = a.v

    /** El último renglón de los ajustes, igual en los dos papeles. */
    fun fila(mas: (() -> Unit)?) = k.fila(*listOfNotNull(k.opcion("Pantalla", "y letra") { a.inicio.elegir() }, mas?.let { k.opcion("Más", "opciones") { it() } }, k.opcion("La app", if (Version.disponible(a) != null) "hay nueva" else Version.actual(a)) { abrir() }).toTypedArray())
    private fun volver() = a.ir(Lugar.AJUSTES)

    /** El cambio se ve en el momento, en esta misma pantalla. */
    fun letra() {
        val ahora = Letra.de(a); val col = a.hoja("Tamaño de la letra", "Es solo para esta app.") { a.inicio.elegir() }
        Letra.values().forEachIndexed { i, x -> col.addView(k.boton(x.nombre.replaceFirstChar { it.uppercase() }, if (x == ahora) Estilo.PRINCIPAL else Estilo.TONAL) { if (x != Letra.de(a)) { Letra.elegir(a, x); a.conLetraNueva() } }.apply { if (x == ahora) a.elegida(this); if (i == 0) layoutParams = k.ancho(24) }) }
        col.addView(k.tarjeta().apply { layoutParams = k.ancho(24); addView(k.texto("Así se ve", 15f, color = Paleta.suave, arriba = 0)); addView(k.texto("Lunes 14, 08:00 a 12:30", 18f, 600, arriba = 4)); addView(k.texto("4 h 30 min", 16f, color = Paleta.suave, arriba = 4)) })
        a.pie(col)
    }

    fun abrir(resultado: String = "") {
        val col = a.hoja("La app") { volver() }
        val nueva = Version.disponible(a); val faltan = Permisos.faltan(a).isNotEmpty() || Permisos.faltaFondo(a)
        col.addView(k.tarjeta().apply {
            layoutParams = k.ancho(24)
            addView(k.texto("Bitácora de horas ${Version.actual(a)}", 18f, 600, arriba = 0))
            addView(k.texto(resultado.ifEmpty { if (nueva != null) "Ya salió la versión $nueva." else "La app busca sola las versiones nuevas y te avisa." }, 16f, color = Paleta.suave, arriba = 4))
        })
        listOfNotNull(
            k.ajuste("Permisos", if (faltan) "falta alguno" else "están todos") { if (faltan) a.permisos { abrir(); if (Permisos.faltan(a).isNotEmpty()) a.ajustesDelTelefono() } else a.ajustesDelTelefono() },
            k.ajuste("Avisos", if (a.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()) "encendidos" else "apagados") { a.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, a.packageName)) },
            k.ajuste("Huella y PIN", if (!Candado.activo(a)) "sin activar" else if (Candado.conHuella(a)) "huella y PIN" else "solo PIN") { seguridad() },
            // Juntos en un renglón: cinco no entran en un teléfono chico.
            k.fila(k.opcion("Privacidad", "y fuentes") { privacidad() }, k.opcion("Restablecer", "o borrar") { restablecer() }),
        ).forEachIndexed { i, x -> if (i == 0) x.layoutParams = k.ancho(24); col.addView(x) }
        lateinit var b: Button
        b = if (nueva != null) k.boton("Actualizar") { a.versionNueva { abrir() } } else k.boton("Buscar una versión nueva", Estilo.TONAL) { buscar(b) }
        a.pie(col, b)
    }

    /** Entrar con huella o PIN. Es para toda la app: no cambia de una casa a otra. */
    fun seguridad(nota: String = "") {
        val activo = Candado.activo(a); val col = a.hoja("Entrar con huella o PIN", if (activo) "Se pide al abrir la app y cuando pasa más de un minuto sin usarla." else "Para que nadie más vea las horas si usa tu teléfono. Se pide solo para entrar a esta app.") { abrir() }
        if (nota.isNotEmpty()) col.addView(k.texto(nota, 16f, 600, arriba = 12))
        if (!activo) { a.pie(col, k.boton("Crear un PIN") { crearPin({ seguridad() }) { seguridad("Listo: ya hay que entrar con el PIN.") } }); return }
        val filas = listOfNotNull(
            if (Candado.tieneLector(a)) k.ajuste("Usar la huella", if (Candado.conHuella(a)) "sí" else "no") { huella() } else null,
            k.ajuste("Cambiar el PIN", "") { conPin { crearPin({ seguridad() }, false) { seguridad("Listo: cambiaste el PIN.") } } },
            k.ajuste("Dejar de pedirlo", "") { conPin { Candado.sacar(a); Candado.tapar(a); seguridad("Ya no se pide para entrar.") } })
        filas.forEachIndexed { i, x -> if (i == 0) x.layoutParams = k.ancho(24); col.addView(x) }; a.pie(col)
    }
    private fun huella() {
        if (Candado.conHuella(a)) { Candado.conHuella(a, false); seguridad() }
        else if (!Candado.hayHuella(a)) seguridad("Este teléfono no tiene ninguna huella cargada. Cargala en los ajustes del teléfono y volvé.")
        else Candado.pedirHuella(a, "Cancelar") { Candado.conHuella(a, true); seguridad("Listo: podés entrar con la huella.") }
    }
    /** Para cambiar o sacar el bloqueo hay que saber el PIN, aunque la app ya esté abierta. */
    private fun conPin(volver: () -> Unit = { seguridad() }, si: () -> Unit) {
        val col = a.hoja("Escribí tu PIN actual") { volver() }
        fun espera() = Candado.espera(a).let { if (it > 0) "Muchos intentos. Esperá ${if (it > 90) "${(it + 59) / 60} minutos" else "$it segundos"}." else "" }
        Candado.teclado(k, col, null) { x -> espera().ifEmpty { if (Candado.probar(a, x)) { si(); "" } else espera().ifEmpty { "No es ese. Probá otra vez." } } }.text = espera()
        @Suppress("DEPRECATION") col.addView(k.enlace("Olvidé mi PIN") { a.startActivityForResult(Intent(a, Bloqueo::class.java).putExtra(Bloqueo.OLVIDE, true), MainActivity.PIN_NUEVO) }); a.pie(col)
    }
    /** Dos veces el PIN y, si el teléfono tiene una huella cargada, ofrece usarla. */
    fun crearPin(volver: () -> Unit, ofrecer: Boolean = true, luego: () -> Unit) = Candado.nuevo(k, { t, d -> a.hoja(t, d, volver) }, { a.pie(it) }) {
        Candado.tapar(a)
        if (!ofrecer || !Candado.hayHuella(a)) luego() else {
            val col = a.hoja("¿Entrar también con la huella?", "Es más rápido. El PIN queda por si la huella no anda.", luego)
            a.pie(col, k.boton("Usar la huella") { Candado.pedirHuella(a, "Cancelar") { Candado.conHuella(a, true); luego() } }, k.boton("Solo con el PIN", Estilo.TONAL) { luego() }, volver = false)
        }
    }

    private fun buscar(b: Button) {
        b.text = "Buscando…"; b.isEnabled = false
        // Si mientras tanto la persona pasó a otra pantalla, no se la saca de ahí.
        Version.buscar(a) { ok -> if (b.isAttachedToWindow) abrir(if (!ok) "No se pudo buscar. Fijate si hay internet." else if (Version.disponible(a) == null) "Es la última versión." else "") }
    }

    // Restablecer y borrar

    private fun restablecer() {
        val col = a.hoja("Restablecer o borrar", "Son dos cosas distintas.") { abrir() }
        col.addView(k.texto("Restablecer vuelve la pantalla y la letra a como vinieron. Tus horas, vínculos y PIN quedan.", 16f, color = Paleta.suave, arriba = 16))
        col.addView(k.texto("Borrar todo deja este teléfono como recién instalado.", 16f, color = Paleta.suave, arriba = 12))
        a.pie(col, k.boton("Restablecer los ajustes", Estilo.TONAL) {
            a.confirmar("¿Restablecer los ajustes?", "Vuelven a como vinieron la pantalla principal, el tamaño de la letra y la lista de servidores del buzón. No se borra ninguna hora.", "Restablecer", { restablecer() }, Estilo.PRINCIPAL) {
                val letra = Letra.de(a); a.inicio.restablecer(); Servidores.restaurar(a); Letra.elegir(a, Letra.NORMAL)
                if (letra == Letra.NORMAL) a.listo(RESTABLECIDA) else a.restablecida()
            }
        }, k.boton("Borrar todo", Estilo.PELIGRO) { borrarTodo() })
    }

    /** Qué se pierde de verdad: lo que ningún otro teléfono tiene. */
    private fun sinCopia(): List<String> = Datos.vinculos(a).filter { !it.mira && (!it.nodo.vinculado || it.nodo.pendiente) }.map { if (it.rol == bitacora.nucleo.Rol.ENVIA) it.titulo else it.otro }

    private fun borrarTodo() {
        val sin = sinCopia(); val col = a.hoja("¿Borrar todo de este teléfono?", "Se borran las horas, los cierres, los valores, los datos del recibo, los vínculos y el PIN. No se puede deshacer.") { restablecer() }
        if (sin.isNotEmpty()) col.addView(k.tarjeta().apply {
            layoutParams = k.ancho(16); addView(k.texto("Hay cosas sin copia", 17f, 600, Paleta.rojo, 0))
            addView(k.texto("${sin.take(2).joinToString(" y ")}${if (sin.size > 2) " y ${sin.size - 2} más" else ""}: hay algo que todavía no está en el otro teléfono. Si borrás ahora, se pierde.", 16f, arriba = 4).apply { maxLines = 5 })
        })
        col.addView(k.texto("La otra persona conserva su copia. Lo que ella ya tiene vuelve si se vinculan otra vez.", 16f, color = Paleta.suave, arriba = 12))
        a.pie(col, k.boton("Seguir", Estilo.PELIGRO) { if (Candado.activo(a)) conPin({ restablecer() }) { ultima() } else ultima() })
    }
    private fun ultima() = a.confirmar("Última pregunta", "Al borrar, la app se cierra. Cuando la abras de nuevo, empieza de cero.", "Sí, borrar todo", { restablecer() }) {
        // Lo hace Android: borra todo lo de la app, también claves, permisos y tareas, y la cierra.
        if (!borrar(a)) a.listo(NO_BORRO)
    }

    companion object {
        const val RESTABLECIDA = "Listo: los ajustes quedaron como vinieron."
        const val NO_BORRO = "Android no dejó borrar. Se puede hacer desde los ajustes del teléfono, en Aplicaciones."
        internal val DE_ANDROID: (android.content.Context) -> Boolean = { it.getSystemService(android.app.ActivityManager::class.java).clearApplicationUserData() }
        /** Se cambia en las pruebas. */
        internal var borrar = DE_ANDROID
    }

    private fun privacidad() {
        val col = a.hoja("Privacidad") { abrir() }
        col.addView(k.tarjeta().apply {
            layoutParams = k.ancho(24); addView(k.texto("Solo los ven vos, la persona con la que te vinculaste y la familia con la que quien paga comparta", 17f, 600, arriba = 0))
            addView(k.texto("Los días, las horas y los montos quedan en los dos teléfonos. No hay cuentas ni publicidad, y quien hace la app no recibe nada.", 16f, color = Paleta.suave, arriba = 8))
        })
        col.addView(k.texto("Entre los dos teléfonos viajan cerrados con una clave que no tiene nadie más.", 16f, color = Paleta.suave, arriba = 12))
        col.addView(k.texto("La app no usa tu ubicación, tus contactos ni tus fotos.", 16f, color = Paleta.suave, arriba = 12))
        col.addView(k.texto("Para buscar versiones nuevas consulta GitHub, que ve la dirección de internet del teléfono y nada más.", 16f, color = Paleta.suave, arriba = 12))
        col.addView(k.texto("Los valores salen de las escalas que publica ARCA. La app no pertenece a ARCA ni al Estado, y el cálculo es orientativo.", 16f, color = Paleta.suave, arriba = 12))
        a.pie(col)
    }
}
