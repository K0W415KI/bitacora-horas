package bitacora.prueba

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import bitacora.nucleo.Directo
import bitacora.nucleo.Dirs
import bitacora.nucleo.Paquete
import java.io.IOException
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

object Red {
    private fun cm(c: Context) = c.getSystemService(ConnectivityManager::class.java)

    /** «WiFi», «datos», «otra red» o «sin red». */
    fun tipo(c: Context): String {
        val m = cm(c) ?: return "sin red"
        val k = m.activeNetwork?.let { m.getNetworkCapabilities(it) } ?: return "sin red"
        return when {
            k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WiFi"
            k.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "datos"
            else -> "otra red"
        }
    }

    /** La red WiFi, aunque el teléfono esté saliendo a internet por los datos. */
    @Suppress("DEPRECATION")
    fun wifi(c: Context): Network? {
        val m = cm(c) ?: return null
        return m.allNetworks.firstOrNull { m.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
    }

    /** Direcciones propias a las que se puede intentar llegar desde afuera (en la práctica, IPv6). */
    fun locales(): List<InetAddress> = try {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }.filter { Directo.publica(it) }
    } catch (e: IOException) { emptyList() }

    /** Le pregunta a un servidor público con qué dirección IPv4 sale este teléfono. El servidor ve esa dirección. */
    fun stun(s: DatagramSocket): InetSocketAddress? {
        for ((nombre, puerto) in Directo.STUN) {
            val a = (try { InetAddress.getAllByName(nombre).firstOrNull { it is Inet4Address } } catch (e: IOException) { null }) ?: continue
            val r = Directo.externa(s, InetSocketAddress(a, puerto))
            if (r != null) return r.takeIf { Directo.publica(it.address) }
        }
        return null
    }

    fun refrescarIp4(c: Context) {
        val ip = try { DatagramSocket().use { s -> stun(s)?.let { Dirs.ip(it.address) } } } catch (e: IOException) { null }
        Estado.miIp4(c, ip)
    }

    /** Lo que se le pasa al otro teléfono en un encuentro. No consulta nada: usa lo último averiguado. */
    fun paraGuardar(c: Context): List<String> =
        (listOfNotNull(Estado.miIp4(c)) + locales().map { Dirs.ip(it) }).distinct().take(Paquete.MAX_DIRS)
}

/** Anuncio y búsqueda en la red de la casa (DNS-SD). */
object Nsd {
    private const val TIPO = "_bitacora._tcp"

    fun anunciar(c: Context, nombre: String, puerto: Int): NsdManager.RegistrationListener? {
        val nsd = c.getSystemService(NsdManager::class.java) ?: return null
        val l = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(s: NsdServiceInfo, error: Int) { Estado.avisar(c, "No se pudo anunciar en la WiFi (código $error)") }
            override fun onUnregistrationFailed(s: NsdServiceInfo, error: Int) {}
            override fun onServiceRegistered(s: NsdServiceInfo) {}
            override fun onServiceUnregistered(s: NsdServiceInfo) {}
        }
        return try {
            nsd.registerService(NsdServiceInfo().apply { serviceName = nombre; serviceType = TIPO; port = puerto }, NsdManager.PROTOCOL_DNS_SD, l); l
        } catch (e: RuntimeException) { null }
    }

    fun quitar(c: Context, l: NsdManager.RegistrationListener?) {
        if (l == null) return
        try { c.getSystemService(NsdManager::class.java)?.unregisterService(l) } catch (e: RuntimeException) { }
    }

    /** Busca al otro teléfono en la red local. Devuelve null si no aparece en [esperaMs]. */
    fun buscar(c: Context, nombre: String, esperaMs: Long): InetSocketAddress? {
        val nsd = c.getSystemService(NsdManager::class.java) ?: return null
        val listo = CountDownLatch(1); val r = AtomicReference<InetSocketAddress?>(); val resolviendo = AtomicBoolean(false)
        val l = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(tipo: String, error: Int) { listo.countDown() }
            override fun onStopDiscoveryFailed(tipo: String, error: Int) {}
            override fun onDiscoveryStarted(tipo: String) {}
            override fun onDiscoveryStopped(tipo: String) {}
            override fun onServiceLost(s: NsdServiceInfo) {}
            override fun onServiceFound(s: NsdServiceInfo) {
                if (!s.serviceName.startsWith(nombre) || !resolviendo.compareAndSet(false, true)) return
                try {
                    @Suppress("DEPRECATION")
                    nsd.resolveService(s, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(s: NsdServiceInfo, error: Int) { resolviendo.set(false) }
                        @Suppress("DEPRECATION")
                        override fun onServiceResolved(s: NsdServiceInfo) {
                            val h = s.host
                            if (h == null) resolviendo.set(false) else { r.set(InetSocketAddress(h, s.port)); listo.countDown() }
                        }
                    })
                } catch (e: RuntimeException) { resolviendo.set(false) }
            }
        }
        try { nsd.discoverServices(TIPO, NsdManager.PROTOCOL_DNS_SD, l) } catch (e: RuntimeException) { return null }
        try { listo.await(esperaMs, TimeUnit.MILLISECONDS) } catch (e: InterruptedException) { }
        try { nsd.stopServiceDiscovery(l) } catch (e: RuntimeException) { }
        return r.get()
    }
}
