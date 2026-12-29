package bitacora.app

import android.content.Intent
import android.provider.Settings
import android.widget.Button
import bitacora.nucleo.Rol
import bitacora.ui.Estilo
import bitacora.ui.Paleta

/** Ajustes → «La app»: la versión, los permisos, los avisos y la privacidad. Es la misma para los dos papeles. */
class LaApp(private val a: MainActivity) {
    private val k get() = a.k
    private val v get() = a.v
    private val paga get() = v.rol == Rol.RECIBE

    private fun estado() = if (Version.disponible(a) != null) "hay una versión nueva" else "versión ${Version.actual(a)}"
    fun renglon() = k.ajuste("La app", estado()) { abrir() }
    fun boton() = k.opcion("La app", if (Version.disponible(a) != null) "hay una nueva" else estado()) { abrir() }

    fun abrir(resultado: String = "") {
        val col = a.hoja("La app") { if (paga) a.ajustes.menu() else a.trabaja.ajustes() }
        val nueva = Version.disponible(a); val faltan = Permisos.faltan(a).isNotEmpty() || Permisos.faltaFondo(a)
        col.addView(k.tarjeta().apply {
            layoutParams = k.ancho(16)
            addView(k.texto("Bitácora de horas ${Version.actual(a)}", 18f, 600, arriba = 0))
            addView(k.texto(resultado.ifEmpty { if (nueva != null) "Ya salió la versión $nueva." else "La app busca sola las versiones nuevas y te avisa." }, 16f, color = Paleta.suave, arriba = 4))
        })
        listOfNotNull(
            k.ajuste("Permisos", if (faltan) "falta alguno" else "están todos") { if (faltan) a.permisos { abrir(); if (Permisos.faltan(a).isNotEmpty()) a.ajustesDelTelefono() } else a.ajustesDelTelefono() },
            k.ajuste("Avisos", if (a.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()) "encendidos" else "apagados") { a.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, a.packageName)) },
            k.ajuste("Privacidad", "qué se guarda") { privacidad() },
        ).forEachIndexed { i, x -> if (i == 0) x.layoutParams = k.ancho(14); col.addView(x) }
        col.addView(k.texto("Los valores salen de las escalas que publica ARCA. La app no pertenece a ARCA ni al Estado, y el cálculo es orientativo.", 15f, color = Paleta.suave, arriba = 16))
        lateinit var b: Button
        b = if (nueva != null) k.boton("Actualizar") { a.versionNueva { abrir() } } else k.boton("Buscar una versión nueva", Estilo.TONAL) { buscar(b) }
        a.pie(col, b)
    }

    private fun buscar(b: Button) {
        b.text = "Buscando…"; b.isEnabled = false
        // Si mientras tanto la persona pasó a otra pantalla, no se la saca de ahí.
        Version.buscar(a) { ok -> if (b.isAttachedToWindow) abrir(if (!ok) "No se pudo buscar. Fijate si hay internet." else if (Version.disponible(a) == null) "Es la última versión." else "") }
    }

    private fun privacidad() {
        val col = a.hoja("Privacidad") { abrir() }
        col.addView(k.tarjeta().apply {
            layoutParams = k.ancho(16); addView(k.texto("Solo los ven vos y ${v.otro}", 17f, 600, arriba = 0))
            addView(k.texto("Los días, las horas y los montos quedan en los dos teléfonos. No hay cuentas ni publicidad, y quien hace la app no recibe nada.", 16f, color = Paleta.suave, arriba = 6))
        })
        col.addView(k.texto("Entre los dos teléfonos viajan cerrados con una clave que no tiene nadie más.", 16f, color = Paleta.suave, arriba = 12))
        col.addView(k.texto("La app no usa tu ubicación, tus contactos ni tus fotos.", 16f, color = Paleta.suave, arriba = 10))
        col.addView(k.texto("Para buscar versiones nuevas consulta GitHub, que ve la dirección de internet del teléfono y nada más.", 16f, color = Paleta.suave, arriba = 10)); a.pie(col)
    }
}
