package bitacora.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** Avisos del sistema: lo que cambió mientras la app estaba cerrada. */
object Avisos {
    const val JORNADA = "jornada"
    private const val NOVEDADES = "novedades"
    /** Se usa la pantalla que ya está abierta, aunque tenga otra encima: dos a la vez podrían mostrar a dos personas distintas. */
    private const val ENCIMA = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP

    fun canales(c: Context) {
        c.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(
            NotificationChannel(JORNADA, "Mientras trabajás", NotificationManager.IMPORTANCE_LOW),
            NotificationChannel(NOVEDADES, "Novedades", NotificationManager.IMPORTANCE_DEFAULT)))
    }
    fun abrir(c: Context, v: Vinculo?): PendingIntent = PendingIntent.getActivity(c, (v?.id ?: "").hashCode(), Intent(c, MainActivity::class.java).putExtra("v", v?.id).addFlags(ENCIMA),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Sobre la app misma. Con [ir], al tocarlo se abre la pantalla para actualizar. */
    fun version(c: Context, titulo: String, texto: String, ir: Boolean) {
        canales(c); val abrir = PendingIntent.getActivity(c, 4, Intent(c, MainActivity::class.java).putExtra("version", ir).addFlags(ENCIMA), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        c.getSystemService(NotificationManager::class.java).notify("version", 5, Notification.Builder(c, NOVEDADES).setSmallIcon(R.drawable.ic_aviso).setContentTitle(titulo).setContentText(texto).setContentIntent(abrir).setAutoCancel(true).build())
    }
    fun quitarVersion(c: Context) = c.getSystemService(NotificationManager::class.java).cancel("version", 5)

    /** [clave] identifica el aviso: uno nuevo con la misma clave reemplaza al anterior. Con la app a la vista no hace falta. */
    fun mostrar(c: Context, v: Vinculo, clave: String, titulo: String, texto: String) {
        if (Sincro.aLaVista) return
        canales(c)
        c.getSystemService(NotificationManager::class.java).notify("${v.id}-$clave", 2, Notification.Builder(c, NOVEDADES).setSmallIcon(R.drawable.ic_aviso).setContentTitle(titulo).setContentText(texto)
            .setStyle(Notification.BigTextStyle().bigText(texto)).setContentIntent(abrir(c, v)).setAutoCancel(true).build())
    }
}
