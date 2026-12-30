package bitacora.app

import android.app.Activity
import android.app.Instrumentation
import android.os.Bundle
import android.os.SystemClock
import bitacora.calculo.Casa
import bitacora.calculo.Categoria
import bitacora.calculo.Escalas
import bitacora.calculo.Feriados
import bitacora.calculo.LectorEscala
import bitacora.nucleo.Bip340
import bitacora.nucleo.Directo
import bitacora.nucleo.Rol
import java.io.ByteArrayOutputStream
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.concurrent.thread

/**
 * Lo que solo se puede comprobar dentro de un Android: Keystore, Tink, libsecp256k1, la red local, el
 * PDF. Hace de los dos teléfonos en uno, con datos inventados. BORRA los datos de la app: usarla solo
 * en un emulador o en un teléfono de prueba.
 *
 *   sh gradlew :app:assembleDebug :app:assembleDebugAndroidTest
 *   adb install -r <los dos apk>
 *   adb shell am instrument -w -e borrar si bitacora.horas.test/bitacora.app.EnTelefono
 *
 * Con «-e dejar si» los dos vínculos quedan en la app, para seguir a mano.
 */
class EnTelefono : Instrumentation() {
    private var args = Bundle(); private var mal = 0
    override fun onCreate(a: Bundle?) { super.onCreate(a); args = a ?: Bundle(); start() }

    private fun decir(s: String) = sendStatus(0, Bundle().apply { putString(REPORT_KEY_STREAMRESULT, s + "\n") })
    private fun ver(que: String, f: () -> Any?) {
        val t = SystemClock.elapsedRealtime(); val r = try { f() } catch (e: Throwable) { "${e.javaClass.simpleName}: ${e.message}" to false }; val ms = SystemClock.elapsedRealtime() - t
        val bien = r != false && r != null && !(r is Pair<*, *> && r.second == false); if (!bien) mal++
        decir("${if (bien) "BIEN" else "MAL "} $que ($ms ms)${if (r is Boolean || r == null || r is Unit) "" else ": ${if (r is Pair<*, *>) r.first else r}"}")
    }

    override fun onStart() {
        super.onStart(); val c = targetContext
        if (args.getString("borrar") != "si") { decir("Borra los datos de la app. Agregar: -e borrar si"); finish(Activity.RESULT_CANCELED, Bundle()); return }
        Datos.vinculos(c).toList().forEach { Datos.quitar(c, it) }
        lateinit var t: Vinculo; lateinit var p: Vinculo; val hoy = Reloj.hoy()
        ver("crear los dos vínculos con claves en el Keystore") {
            t = Datos.nuevo(c, Rol.ENVIA, "Ana", "Pablo"); p = Datos.nuevo(c, Rol.RECIBE, "Pablo", "Ana", Casa.nueva("Ana", "Pablo", Categoria.CUIDADO, true, "2023-06-01", hoy, Escalas.MES_INICIAL, Escalas.INICIAL)); true
        }
        ver("la firma del buzón usa la biblioteca auditada") { Bip340.auditada }
        ver("vincular") { p.nodo.vincular(t.nodo.invitacion("Ana").texto(), "Pablo") ?: t.nodo.vincular(p.nodo.invitacion("Pablo").texto(), "Ana") ?: true }
        ver("leer un código dibujado por la app") { val x = t.nodo.invitacion("Ana").texto(); val b = Codigos.imagen(x); val w = b.width * 5; Codigos.leer(com.google.zxing.RGBLuminanceSource(w, w, IntArray(w * w) { b.getPixel(it % w / 5, it / w / 5) })) == x }
        ver("llegada anotada") { t.cuaderno.llegar(hoy, "00:01", Reloj.ms()).aviso }
        ver("cerrar un sobre") { t.nodo.llaves!!.cifrar("paquete", Sincro.mensaje(c, t)).size }
        ver("sobre de ida") { Sincro.llego(c, p, p.nodo.llaves!!.abrir("paquete", t.nodo.llaves!!.cifrar("paquete", Sincro.mensaje(c, t)))!!, "prueba")!!.fechas == listOf(hoy) }
        ver("volver a leer todo desde el disco") { Datos.soltar(); t = Datos.de(c, Rol.ENVIA).single(); p = Datos.de(c, Rol.RECIBE).single(); t.trabajando && p.nodo.vinculado && p.nodo.libro.asientos.size == 1 && p.casa != null }
        ver("aviso de la jornada") { Jornada.actualizar(c, t); esperar(15_000) { Jornada.activa == t.id } }
        ver("encontrarse por la WiFi, con el anuncio de Android") {
            if (Red.wifi(c) == null) "sin WiFi: no se prueba" to true
            else { var ok = false; for (i in 1..4) { if (Encuentro.porWifi(c, p)) { ok = true; break }; Thread.sleep(3000) }; // La respuesta la procesa otro hilo: puede tardar un momento.
                ok && p.nodo.estado.recibidoPor == "la WiFi de la casa" && esperar(8_000) { t.casa != null && !t.nodo.pendiente } }
        }
        ver("internet directo, de este teléfono a sí mismo") {
            val lo = InetAddress.getLoopbackAddress(); val a = DatagramSocket(0, lo); val b = DatagramSocket(0, lo); val fin = System.currentTimeMillis() + 15_000; var llego = 0
            val h = thread { Directo.intercambiar(t.nodo.llaves!!, Rol.ENVIA, 1, a, listOf(InetSocketAddress(lo, b.localPort)), fin, ByteArray(9000)) { llego += it.size } }
            val r = Directo.intercambiar(p.nodo.llaves!!, Rol.RECIBE, 1, b, listOf(InetSocketAddress(lo, a.localPort)), fin, ByteArray(500)) { llego += it.size }; h.join(); a.close(); b.close(); r.ok && llego == 9500
        }
        ver("leer la escala de ARCA") { LectorEscala.leer(context.assets.open("esc-12.pdf").readBytes()) == Escalas.MES_INICIAL to Escalas.INICIAL && LectorEscala.leer(context.assets.open("esc-11.pdf").readBytes())?.first == "2026-11" }
        ver("feriados") { Feriados.nacionales(2027).size == 16 }
        ver("PDF del mes") { ByteArrayOutputStream().also { Informe.escribir(it, p, hoy.take(7)) }.toByteArray().let { b -> if (String(b.copyOf(5)) == "%PDF-") "${b.size} bytes" else false } }
        ver("recibo de sueldo") {
            val m = bitacora.calculo.Cuentas.anterior(hoy.take(7)); for ((d, a, b) in listOf(Triple("02", "08:00", "12:30"), Triple("04", "08:00", "12:30"), Triple("09", "08:00", "17:30"))) t.cuaderno.anotarDia("$m-$d", a, b, hoy, "08:00", Reloj.ms())
            Sincro.llego(c, p, p.nodo.llaves!!.abrir("paquete", t.nodo.llaves!!.cifrar("paquete", Sincro.mensaje(c, t)))!!, "prueba"); p.configurar { bitacora.calculo.Cuentas(it, p.nodo.libro).cerrar(m, hoy) }
            p.recibo = DatosRecibo("Pérez Pablo", "20-12345678-6", "Calle Inventada 123, Buenos Aires", "Gómez Ana", "27-12345678-0", "Aseguradora de prueba"); Datos.soltar(); p = Datos.de(c, Rol.RECIBE).single()
            java.io.File(c.filesDir, "recibo.pdf").also { f -> f.outputStream().use { Recibo.escribir(it, p, m, false) } }.length().let { "$it bytes, ${bitacora.calculo.Textos.plata(Recibo.total(p, m, false), 2)}" to (Recibo.total(p, m, false) > 0) }
        }
        if (Red.hay(c) && args.getString("internet") == "si") {
            ver("escala, desde ARCA") { FuenteOficial.escala(Escalas.MES_INICIAL)?.second == Escalas.INICIAL }; ver("feriados, desde ArgentinaDatos") { FuenteOficial.feriados(2027)?.size }
            ver("buzón, ida y vuelta") { t.cuaderno.salir(hoy, "00:30", Reloj.ms()); Buzones.dejar(c, t, true) && Buzones.leer(c, p) && p.nodo.libro.vigente(hoy)!!.tramos.last().sale == "00:30" }
            ver("familia, por el buzón: llega la copia, se confirma y sigue los cambios") {
                val s = Datos.nuevo(c, Rol.ENVIA, "Pablo", "Eva", papel = COMPARTE, de = p); val m = Datos.nuevo(c, Rol.RECIBE, "Eva", "Pablo", papel = MIRA)
                check(m.nodo.vincular(s.nodo.invitacion("Pablo").texto(), "Eva") == null && s.nodo.vincular(m.nodo.invitacion("Eva").texto(), "Pablo") == null)
                val ida = s.debe && Buzones.dejar(c, s) && Buzones.leer(c, m) && m.nodo.libro.asientos == p.nodo.libro.asientos && m.casa!!.v == p.casa!!.v
                Buzones.leer(c, s); val confirmo = !s.debe
                Thread.sleep(1500); p.configurar { it.conValor(hoy, 9000.0, "x") }; val cambio = s.debe && Buzones.dejar(c, s) && Buzones.leer(c, m) && m.casa!!.valorEn(hoy) == 9000.0
                m.configurar { it.copy(nombre = "otra") }; val quieta = m.casa!!.nombre == p.casa!!.nombre
                "ida $ida, confirmó $confirmo, cambio $cambio, no la puede tocar $quieta" to (ida && confirmo && cambio && quieta)
            }
            ver("familia, con un solo escaneo") {
                val s = Datos.nuevo(c, Rol.ENVIA, "Pablo", "Luis", papel = COMPARTE, de = p); val m = Datos.nuevo(c, Rol.RECIBE, "Luis", "Pablo", papel = MIRA); val x = bitacora.enlace.Pase.de(Pases.texto(s))!!
                Sincro.aLaVista = true; var ya = 0L; val t0 = SystemClock.elapsedRealtime(); var sigue = true; Pases.esperar(c, s, { sigue }, { }) { ya = SystemClock.elapsedRealtime() - t0 }
                Thread.sleep(3000); val t1 = SystemClock.elapsedRealtime(); check(Pases.leido(c, m, x) == null)
                val ok = esperar(60_000) { m.casa != null }; val fin = SystemClock.elapsedRealtime() - t1; sigue = false; Sincro.aLaVista = false
                "vinculado a los ${ya - (t1 - t0)} ms, datos a los $fin ms" to (ok && s.nodo.vinculado && m.nodo.libro.asientos == p.nodo.libro.asientos)
            }
        }
        if (args.getString("dejar") != "si") Datos.vinculos(c).toList().forEach { Datos.quitar(c, it) }
        decir(if (mal == 0) "TODO BIEN" else "FALLARON $mal"); finish(if (mal == 0) Activity.RESULT_OK else Activity.RESULT_CANCELED, Bundle())
    }
    private fun esperar(ms: Long, f: () -> Boolean): Boolean { val fin = SystemClock.elapsedRealtime() + ms; while (SystemClock.elapsedRealtime() < fin) { if (f()) return true; Thread.sleep(100) }; return false }
}
