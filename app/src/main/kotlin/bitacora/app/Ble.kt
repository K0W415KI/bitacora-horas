package bitacora.app

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import bitacora.nucleo.Llaves
import bitacora.nucleo.Trozos
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Dentro del servicio propio del vínculo hay dos valores. El de salida se lee trozo a trozo: cada
 * lectura trae el siguiente. El de entrada se escribe trozo a trozo. Los trozos son de [Trozos].
 */
private fun salida(v: Llaves): UUID = UUID(v.servicioBt.mostSignificantBits, v.servicioBt.leastSignificantBits + 1)
private fun entrada(v: Llaves): UUID = UUID(v.servicioBt.mostSignificantBits, v.servicioBt.leastSignificantBits + 2)

/**
 * Con qué se anuncia quien trabaja. Si tiene algo sin entregar usa un identificador, y si no, otro: así
 * quien paga puede esperar siempre lo nuevo sin despertarse a cada rato por un teléfono que no tiene nada que darle.
 */
fun anuncioBt(v: Llaves, nuevo: Boolean): UUID = if (nuevo) v.servicioBt else UUID(v.servicioBt.mostSignificantBits, v.servicioBt.leastSignificantBits + 3)

/** Lado de quien trabaja: se anuncia durante la jornada y entrega su paquete cerrado a quien lo pida. */
@SuppressLint("MissingPermission")
class Periferico(private val c: Context, private val v: Llaves, private val nuevo: () -> Boolean, private val paquete: () -> ByteArray, private val alRecibir: (ByteArray) -> Unit) {
    private val gestor = c.getSystemService(BluetoothManager::class.java)
    private var servidor: BluetoothGattServer? = null
    private var anunciador: BluetoothLeAdvertiser? = null
    private var anuncio: AdvertiseCallback? = null
    private var anunciaNuevo = false

    private class Sesion(val trozos: List<ByteArray>) { var i = 0; val junta = Trozos.Junta(); val larga = ByteArrayOutputStream() }
    private val sesiones = ConcurrentHashMap<String, Sesion>()

    /** Devuelve si quedó anunciando. */
    fun iniciar(): Boolean {
        val ad = gestor?.adapter ?: return false
        try {
            if (!ad.isEnabled) return false
            val an = ad.bluetoothLeAdvertiser ?: return false; val s = gestor.openGattServer(c, cb) ?: return false; servidor = s
            s.addService(BluetoothGattService(v.servicioBt, BluetoothGattService.SERVICE_TYPE_PRIMARY).apply {
                addCharacteristic(BluetoothGattCharacteristic(salida(v), BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ))
                addCharacteristic(BluetoothGattCharacteristic(entrada(v), BluetoothGattCharacteristic.PROPERTY_WRITE, BluetoothGattCharacteristic.PERMISSION_WRITE))
            })
            anunciador = an; anunciar(); return true
        } catch (e: SecurityException) { parar(); return false }
    }

    private fun anunciar() {
        val an = anunciador ?: return; val a = object : AdvertiseCallback() {}; anunciaNuevo = nuevo()
        an.startAdvertising(AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED).setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM).setConnectable(true).setTimeout(0).build(),
                AdvertiseData.Builder().setIncludeDeviceName(false).addServiceUuid(ParcelUuid(anuncioBt(v, anunciaNuevo))).build(), a)
        anuncio = a
    }
    /** Cambia el anuncio si dejó de haber algo nuevo, o si empezó a haberlo. Las conexiones en curso siguen. */
    fun revisar() {
        if (anunciador == null || nuevo() == anunciaNuevo) return
        try { anuncio?.let { anunciador?.stopAdvertising(it) }; anunciar() } catch (e: RuntimeException) { }
    }

    fun parar() {
        try { anuncio?.let { anunciador?.stopAdvertising(it) } } catch (e: RuntimeException) { }
        try { servidor?.close() } catch (e: RuntimeException) { }
        anuncio = null; anunciador = null; servidor = null; sesiones.clear()
    }

    private val cb = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) { if (newState == BluetoothProfile.STATE_DISCONNECTED) sesiones.remove(device.address) }

        override fun onCharacteristicReadRequest(device: BluetoothDevice, requestId: Int, offset: Int, characteristic: BluetoothGattCharacteristic) {
            val s = servidor ?: return
            if (characteristic.uuid != salida(v)) { s.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, 0, null); return }
            // El paquete se arma con la primera lectura. Un pedido desde 0 trae el trozo siguiente; con desplazamiento, el resto del mismo.
            val x = sesiones.getOrPut(device.address) { Sesion(Trozos.partir(v.cifrar("paquete", paquete()))) }
            if (offset == 0) x.i++
            val t = x.trozos.getOrNull(x.i - 1)
            if (t == null || offset > t.size) s.sendResponse(device, requestId, BluetoothGatt.GATT_INVALID_OFFSET, offset, null)
            else s.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, t.copyOfRange(offset, t.size))
        }

        override fun onCharacteristicWriteRequest(device: BluetoothDevice, requestId: Int, characteristic: BluetoothGattCharacteristic, preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray?) {
            val s = servidor ?: return; val x = sesiones[device.address]; val d = value ?: ByteArray(0)
            if (characteristic.uuid != entrada(v) || x == null) { if (responseNeeded) s.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, 0, null); return }
            if (preparedWrite) { if (offset == 0) x.larga.reset(); if (x.larga.size() == offset && offset + d.size <= 512) x.larga.write(d) } else sumar(x, d)
            if (responseNeeded) s.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, d)
        }

        override fun onExecuteWrite(device: BluetoothDevice, requestId: Int, execute: Boolean) {
            sesiones[device.address]?.let { x -> if (execute) sumar(x, x.larga.toByteArray()); x.larga.reset() }
            servidor?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
        }
    }
    private fun sumar(x: Sesion, d: ByteArray) { x.junta.sumar(d)?.let { v.abrir("acuse", it) }?.let(alRecibir) }
}

/** Lado de quien paga: se conecta, lee el paquete del otro y le deja el propio, armado después de leer. */
@SuppressLint("MissingPermission")
object Central {
    /** Devuelve si leyó el paquete. [alEntregar] se llama si además el otro teléfono confirmó cada trozo de la respuesta. */
    fun pedir(c: Context, v: Llaves, d: BluetoothDevice, esperaMs: Long, alEntregar: () -> Unit = {}, respuesta: (ByteArray) -> ByteArray): Boolean {
        val fin = CountDownLatch(1); var leido = false; var entregado = false; val junta = Trozos.Junta(); var mios: List<ByteArray> = emptyList(); var i = 0

        val cb = object : BluetoothGattCallback() {
            private fun ch(g: BluetoothGatt, u: UUID) = g.getService(v.servicioBt)?.getCharacteristic(u)
            private fun leer(g: BluetoothGatt) { val x = ch(g, salida(v)); if (x == null || !g.readCharacteristic(x)) fin.countDown() }
            private fun dejar(g: BluetoothGatt) { val x = ch(g, entrada(v)); val t = mios.getOrNull(i++); if (t == null) entregado = true; if (t == null || x == null || !escribir(g, x, t)) fin.countDown() }

            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) { g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH); if (!g.requestMtu(517)) g.discoverServices() }
                else if (newState == BluetoothProfile.STATE_DISCONNECTED) fin.countDown()
            }
            override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) { g.discoverServices() }
            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = leer(g)

            @Deprecated("Android 12 y anteriores")
            @Suppress("DEPRECATION")
            override fun onCharacteristicRead(g: BluetoothGatt, x: BluetoothGattCharacteristic, status: Int) { if (Build.VERSION.SDK_INT < 33) llego(g, x.value, status) }
            override fun onCharacteristicRead(g: BluetoothGatt, x: BluetoothGattCharacteristic, value: ByteArray, status: Int) = llego(g, value, status)

            private fun llego(g: BluetoothGatt, t: ByteArray?, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS || t == null) { fin.countDown(); return }
                val antes = junta.siguiente; val todo = junta.sumar(t)
                if (todo == null) { if (junta.siguiente > antes || antes == 0 && junta.siguiente == 1) leer(g) else fin.countDown(); return }
                val claro = v.abrir("paquete", todo); if (claro == null) { fin.countDown(); return }
                leido = true; mios = Trozos.partir(v.cifrar("acuse", respuesta(claro))); dejar(g)
            }
            override fun onCharacteristicWrite(g: BluetoothGatt, x: BluetoothGattCharacteristic, status: Int) { if (status == BluetoothGatt.GATT_SUCCESS) dejar(g) else fin.countDown() }
        }
        val g = (try { d.connectGatt(c, false, cb, BluetoothDevice.TRANSPORT_LE) } catch (e: SecurityException) { null }) ?: return false
        try { fin.await(esperaMs, TimeUnit.MILLISECONDS) } catch (e: InterruptedException) { }
        try { g.disconnect(); g.close() } catch (e: RuntimeException) { }
        if (entregado) alEntregar()
        return leido
    }

    @Suppress("DEPRECATION")
    private fun escribir(g: BluetoothGatt, a: BluetoothGattCharacteristic, valor: ByteArray): Boolean =
        if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(a, valor, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS
        else { a.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT; a.value = valor; g.writeCharacteristic(a) }
}
