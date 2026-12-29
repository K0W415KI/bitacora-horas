package bitacora.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import bitacora.nucleo.Directo
import bitacora.nucleo.Dirs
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
    fun hay(c: Context): Boolean = cm(c)?.let { m -> m.activeNetwork?.let { m.getNetworkCapabilities(it) }?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } ?: false

    /** La red WiFi, aunque el teléfono esté saliendo a internet por los datos o por una VPN: una VPN dice que también es WiFi, pero por ella no se llega al otro teléfono. */
    @Suppress("DEPRECATION")
    fun wifi(c: Context): Network? = cm(c)?.let { m -> m.allNetworks.firstOrNull { m.getNetworkCapabilities(it)?.let { x -> x.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && x.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) } == true } }

    private fun locales(): List<InetAddress> = try {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.flatMap { it.inetAddresses.toList() }.filter { Directo.publica(it) }
    } catch (e: IOException) { emptyList() }

    @Volatile private var ip4: String? = null
    @Volatile private var ip4t = 0L
    /** Le pregunta a un servidor público con qué dirección IPv4 sale este teléfono. El servidor ve esa dirección. */
    fun refrescar() {
        ip4 = try { DatagramSocket().use { s -> stun(s)?.let { Dirs.ip(it.address) } } } catch (e: IOException) { null }; ip4t = System.currentTimeMillis()
    }
    private fun stun(s: DatagramSocket): InetSocketAddress? {
        for ((nombre, puerto) in Directo.STUN) {
            val a = (try { InetAddress.getAllByName(nombre).firstOrNull { it is Inet4Address } } catch (e: IOException) { null }) ?: continue
            Directo.externa(s, InetSocketAddress(a, puerto))?.let { r -> return r.takeIf { Directo.publica(it.address) } }
        }
        return null
    }

    /** Las direcciones que se le pasan al otro teléfono en cada encuentro. */
    fun dirs(): List<String> = (listOfNotNull(ip4.takeIf { System.currentTimeMillis() - ip4t < 60 * 60_000 }) + locales().map { Dirs.ip(it) }).distinct().take(4)
}

/** Anuncio y búsqueda en la red de la casa (DNS-SD). */
object Nsd {
    private const val TIPO = "_bitacora._tcp"

    fun anunciar(c: Context, nombre: String, puerto: Int): NsdManager.RegistrationListener? {
        val nsd = c.getSystemService(NsdManager::class.java) ?: return null
        val l = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(s: NsdServiceInfo, error: Int) {}
            override fun onUnregistrationFailed(s: NsdServiceInfo, error: Int) {}
            override fun onServiceRegistered(s: NsdServiceInfo) {}
            override fun onServiceUnregistered(s: NsdServiceInfo) {}
        }
        return try { nsd.registerService(NsdServiceInfo().apply { serviceName = nombre; serviceType = TIPO; port = puerto }, NsdManager.PROTOCOL_DNS_SD, l); l } catch (e: RuntimeException) { null }
    }
    fun quitar(c: Context, l: NsdManager.RegistrationListener?) { if (l != null) try { c.getSystemService(NsdManager::class.java)?.unregisterService(l) } catch (e: RuntimeException) { } }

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
                        override fun onServiceResolved(s: NsdServiceInfo) { val h = s.host; if (h == null) resolviendo.set(false) else { r.set(InetSocketAddress(h, s.port)); listo.countDown() } }
                    })
                } catch (e: RuntimeException) { resolviendo.set(false) }
            }
        }
        // Con la pantalla apagada la WiFi descarta los mensajes de búsqueda, salvo que se le pida lo contrario.
        val oir = c.applicationContext.getSystemService(WifiManager::class.java)?.createMulticastLock("bitacora:busqueda")?.apply { setReferenceCounted(false); acquire() }
        try {
        try { nsd.discoverServices(TIPO, NsdManager.PROTOCOL_DNS_SD, l) } catch (e: RuntimeException) { return null }
        try { listo.await(esperaMs, TimeUnit.MILLISECONDS) } catch (e: InterruptedException) { }
        try { nsd.stopServiceDiscovery(l) } catch (e: RuntimeException) { }
        return r.get()
        } finally { if (oir?.isHeld == true) oir.release() }
    }
}
