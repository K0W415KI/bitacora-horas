package bitacora.prueba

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
import bitacora.nucleo.Vinculo
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Dentro del servicio propio del vínculo hay dos valores: el paquete (se lee) y el acuse (se escribe). */
object Ble {
    fun paquete(v: Vinculo): UUID = UUID(v.servicioBt.mostSignificantBits, v.servicioBt.leastSignificantBits + 1)
    fun acuse(v: Vinculo): UUID = UUID(v.servicioBt.mostSignificantBits, v.servicioBt.leastSignificantBits + 2)
}

/** Lado del teléfono que envía: se anuncia y entrega el paquete cerrado a quien lo pida. */
@SuppressLint("MissingPermission")
class Periferico(private val c: Context, private val v: Vinculo, private val paquete: () -> ByteArray, private val acuse: (ByteArray) -> Unit) {
    private val gestor = c.getSystemService(BluetoothManager::class.java)
    private var servidor: BluetoothGattServer? = null
    private var anunciador: BluetoothLeAdvertiser? = null
    private var anuncio: AdvertiseCallback? = null
    private val valores = ConcurrentHashMap<String, ByteArray>()
    private val escrituras = ConcurrentHashMap<String, ByteArrayOutputStream>()

    /** Devuelve null si quedó anunciando, o el motivo en palabras simples. */
    fun iniciar(): String? {
        val ad = gestor?.adapter ?: return "este teléfono no tiene Bluetooth"
        try {
            if (!ad.isEnabled) return "el Bluetooth está apagado"
            val an = ad.bluetoothLeAdvertiser ?: return "este teléfono no puede anunciarse por Bluetooth"
            val s = gestor.openGattServer(c, cb) ?: return "no se pudo abrir el servicio de Bluetooth"
            servidor = s
            val servicio = BluetoothGattService(v.servicioBt, BluetoothGattService.SERVICE_TYPE_PRIMARY)
            servicio.addCharacteristic(BluetoothGattCharacteristic(Ble.paquete(v), BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ))
            servicio.addCharacteristic(BluetoothGattCharacteristic(Ble.acuse(v), BluetoothGattCharacteristic.PROPERTY_WRITE, BluetoothGattCharacteristic.PERMISSION_WRITE))
            s.addService(servicio)
            val a = object : AdvertiseCallback() {
                override fun onStartFailure(errorCode: Int) { Estado.avisar(c, "Bluetooth: no se pudo anunciar (código $errorCode)") }
            }
            an.startAdvertising(
                AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
                    .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM).setConnectable(true).setTimeout(0).build(),
                AdvertiseData.Builder().setIncludeDeviceName(false).addServiceUuid(ParcelUuid(v.servicioBt)).build(), a)
            anunciador = an; anuncio = a
            return null
        } catch (e: SecurityException) { parar(); return "falta el permiso de dispositivos cercanos" }
    }

    fun parar() {
        try { anuncio?.let { anunciador?.stopAdvertising(it) } } catch (e: RuntimeException) { }
        try { servidor?.close() } catch (e: RuntimeException) { }
        anuncio = null; anunciador = null; servidor = null; valores.clear(); escrituras.clear()
    }

    private val cb = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_DISCONNECTED) { valores.remove(device.address); escrituras.remove(device.address) }
        }

        override fun onCharacteristicReadRequest(device: BluetoothDevice, requestId: Int, offset: Int, characteristic: BluetoothGattCharacteristic) {
            val s = servidor ?: return
            if (characteristic.uuid != Ble.paquete(v)) { s.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, 0, null); return }
            // El paquete se arma al empezar la lectura; los pedidos siguientes traen el resto del mismo.
            val valor = if (offset == 0) v.cifrar("paquete", paquete()).also { valores[device.address] = it } else valores[device.address]
            if (valor == null || offset > valor.size) s.sendResponse(device, requestId, BluetoothGatt.GATT_INVALID_OFFSET, offset, null)
            else s.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, valor.copyOfRange(offset, valor.size))
        }

        override fun onCharacteristicWriteRequest(device: BluetoothDevice, requestId: Int, characteristic: BluetoothGattCharacteristic,
                                                  preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray?) {
            val s = servidor ?: return
            val dato = value ?: ByteArray(0)
            if (characteristic.uuid != Ble.acuse(v)) { if (responseNeeded) s.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, 0, null); return }
            if (preparedWrite) {
                val b = if (offset == 0) ByteArrayOutputStream().also { escrituras[device.address] = it } else escrituras[device.address]
                if (b != null && b.size() == offset && offset + dato.size <= 1024) b.write(dato) else escrituras.remove(device.address)
            } else recibir(dato)
            if (responseNeeded) s.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, dato)
        }

        override fun onExecuteWrite(device: BluetoothDevice, requestId: Int, execute: Boolean) {
            val b = escrituras.remove(device.address)
            if (execute && b != null) recibir(b.toByteArray())
            servidor?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
        }
    }

    private fun recibir(b: ByteArray) { v.abrir("acuse", b)?.let(acuse) }
}

/** Lado del teléfono que recibe: se conecta, lee el paquete y deja el acuse. */
@SuppressLint("MissingPermission")
object Central {
    class Resultado(val paquete: ByteArray?, val error: String)

    fun pedir(c: Context, v: Vinculo, d: BluetoothDevice, acuse: ByteArray, esperaMs: Long): Resultado {
        val fin = CountDownLatch(1)
        var paquete: ByteArray? = null
        var error = ""
        var paso = "conectar"

        val cb = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    paso = "acordar el tamaño"
                    if (!g.requestMtu(517)) { paso = "buscar el servicio"; g.discoverServices() }
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    if (error.isEmpty()) error = "se cortó al $paso (código $status)"
                    fin.countDown()
                }
            }

            override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) { paso = "buscar el servicio"; g.discoverServices() }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                val ch = g.getService(v.servicioBt)?.getCharacteristic(Ble.paquete(v))
                paso = "leer"
                if (ch == null) { error = "el otro teléfono no ofrecía el servicio"; fin.countDown() }
                else if (!g.readCharacteristic(ch)) { error = "no pudo empezar a leer"; fin.countDown() }
            }

            @Deprecated("Android 12 y anteriores")
            @Suppress("DEPRECATION")
            override fun onCharacteristicRead(g: BluetoothGatt, ch: BluetoothGattCharacteristic, status: Int) = leido(g, ch.value, status)

            override fun onCharacteristicRead(g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray, status: Int) = leido(g, value, status)

            private fun leido(g: BluetoothGatt, valor: ByteArray?, status: Int) {
                val claro = if (status == BluetoothGatt.GATT_SUCCESS && valor != null) v.abrir("paquete", valor) else null
                if (claro == null) {
                    error = if (status != BluetoothGatt.GATT_SUCCESS) "falló la lectura (código $status)" else "lo leído no era de este vínculo"
                    fin.countDown(); return
                }
                paquete = claro; paso = "dejar el acuse"
                val a = g.getService(v.servicioBt)?.getCharacteristic(Ble.acuse(v))
                if (a == null || !escribir(g, a, v.cifrar("acuse", acuse))) fin.countDown()
            }

            override fun onCharacteristicWrite(g: BluetoothGatt, ch: BluetoothGattCharacteristic, status: Int) { fin.countDown() }
        }

        val g = (try { d.connectGatt(c, false, cb, BluetoothDevice.TRANSPORT_LE) } catch (e: SecurityException) { null })
            ?: return Resultado(null, "falta el permiso de dispositivos cercanos")
        val aTiempo = try { fin.await(esperaMs, TimeUnit.MILLISECONDS) } catch (e: InterruptedException) { false }
        try { g.disconnect(); g.close() } catch (e: RuntimeException) { }
        return Resultado(paquete, if (paquete != null) "" else if (!aTiempo) "no terminó a tiempo: quedó en $paso" else error)
    }

    @Suppress("DEPRECATION")
    private fun escribir(g: BluetoothGatt, a: BluetoothGattCharacteristic, valor: ByteArray): Boolean =
        if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(a, valor, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS
        else { a.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT; a.value = valor; g.writeCharacteristic(a) }
}
