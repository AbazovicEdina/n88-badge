package dev.n88badge.badge

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import dev.n88badge.protocol.Bytes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.util.UUID

/**
 * One GATT connection to the badge. Serialises GATT operations (Android allows one at a time)
 * and turns callbacks into suspending calls. Notifications arrive in [ctrlIn] and [rcspIn].
 */
@SuppressLint("MissingPermission")  // the activity checks BLUETOOTH_CONNECT before creating a link
class BleLink(private val context: Context, private val log: (String) -> Unit) {
    companion object {
        val RCSP_SERVICE: UUID = UUID.fromString("0000ae00-0000-1000-8000-00805f9b34fb")
        val RCSP_WRITE: UUID = UUID.fromString("0000ae01-0000-1000-8000-00805f9b34fb")
        val RCSP_NOTIFY: UUID = UUID.fromString("0000ae02-0000-1000-8000-00805f9b34fb")
        val CTRL_SERVICE: UUID = UUID.fromString("c2e6fd00-e966-1000-8000-bef9c223df6a")
        val CTRL_IN: UUID = UUID.fromString("c2e6fd01-e966-1000-8000-bef9c223df6a")
        val CTRL_OUT: UUID = UUID.fromString("c2e6fd02-e966-1000-8000-bef9c223df6a")
        val CTRL_CFG: UUID = UUID.fromString("c2e6fd03-e966-1000-8000-bef9c223df6a")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        /** Standard Bluetooth Battery Service and its level characteristic (percent). */
        val BATTERY_SERVICE: UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
        val BATTERY_LEVEL: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
    }

    val ctrlIn = Channel<ByteArray>(Channel.UNLIMITED)
    val rcspIn = Channel<ByteArray>(Channel.UNLIMITED)
    val lost = CompletableDeferred<Int>()
    var mtu = 23
        private set
    @Volatile var connected = false
        private set
    private var connectedAt = 0L

    private var gatt: BluetoothGatt? = null
    private val opLock = Mutex()
    private val writeLock = Mutex()
    @Volatile private var pending: CompletableDeferred<Int>? = null
    @Volatile private var readValue: ByteArray? = null
    private val connectResult = CompletableDeferred<Int>()

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                connected = true
                connectedAt = System.currentTimeMillis()
                connectResult.complete(status)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                val was = connected
                connected = false
                if (was) log("EVENT link lost after ${(System.currentTimeMillis() - connectedAt) / 1000.0} s (status $status)")
                connectResult.complete(-status - 1000)
                pending?.complete(-1)
                lost.complete(status)
                g.close()
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) { pending?.complete(status) }
        override fun onMtuChanged(g: BluetoothGatt, newMtu: Int, status: Int) { mtu = newMtu; pending?.complete(status) }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) { pending?.complete(status) }
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) { pending?.complete(status) }
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            readValue = value
            pending?.complete(status)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            when (c.uuid) {
                CTRL_IN, CTRL_CFG -> ctrlIn.trySend(value)
                RCSP_NOTIFY -> rcspIn.trySend(value)
            }
        }
    }

    /** autoConnect = true lets Android wait in the background until the badge accepts the connection. */
    suspend fun connect(device: BluetoothDevice, autoConnect: Boolean, timeoutMs: Long) {
        log("connecting (autoConnect=$autoConnect, bond state ${device.bondState}) ...")
        val t0 = System.currentTimeMillis()
        gatt = device.connectGatt(context, autoConnect, callback, BluetoothDevice.TRANSPORT_LE)
        val status = try {
            withTimeout(timeoutMs) { connectResult.await() }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            gatt?.disconnect(); gatt?.close(); gatt = null
            throw IllegalStateException("no connection within ${timeoutMs / 1000} s")
        }
        if (!connected) throw IllegalStateException("connection failed (status ${-status - 1000})")
        log("connected after ${(System.currentTimeMillis() - t0) / 1000.0} s (status $status)")
        op("request MTU") { it.requestMtu(517) }
        log("ATT MTU $mtu")
        // shorter connection interval: uploads are paced by it (standard Android request, no badge command)
        if (gatt?.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH) == true) log("connection priority high requested")
        op("discover services") { it.discoverServices() }
        for (uuid in listOf(CTRL_IN, CTRL_CFG, RCSP_NOTIFY)) enableNotifications(uuid)
        log("notifications enabled (fd01, fd03, AE02)")
    }

    private fun characteristic(uuid: UUID): BluetoothGattCharacteristic {
        val g = gatt ?: throw IllegalStateException("not connected")
        val service = if (uuid == RCSP_WRITE || uuid == RCSP_NOTIFY) RCSP_SERVICE else CTRL_SERVICE
        return g.getService(service)?.getCharacteristic(uuid) ?: throw IllegalStateException("characteristic $uuid missing")
    }

    private suspend fun enableNotifications(uuid: UUID) {
        val c = characteristic(uuid)
        gatt!!.setCharacteristicNotification(c, true)
        val d = c.getDescriptor(CCCD) ?: throw IllegalStateException("CCCD missing on $uuid")
        val value = if (c.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0)
            BluetoothGattDescriptor.ENABLE_INDICATION_VALUE else BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        op("enable notifications on $uuid") { it.writeDescriptor(d, value) == BluetoothStatusCodes.SUCCESS }
    }

    /** Runs one GATT operation and waits for its callback. */
    private suspend fun op(name: String, timeoutMs: Long = 10_000, start: (BluetoothGatt) -> Boolean) {
        opLock.withLock {
            val g = gatt ?: throw IllegalStateException("not connected")
            if (!connected) throw IllegalStateException("link lost")
            val d = CompletableDeferred<Int>()
            pending = d
            try {
                var started = start(g)
                var tries = 0
                while (!started && tries++ < 20) {  // the stack may still be busy with the previous packet
                    kotlinx.coroutines.delay(10)
                    started = start(g)
                }
                if (!started) throw IllegalStateException("$name could not be started")
                val status = withTimeout(timeoutMs) { d.await() }
                if (status != BluetoothGatt.GATT_SUCCESS) throw IllegalStateException("$name failed (status $status)")
            } finally {
                pending = null
            }
        }
    }

    /**
     * Battery level in percent from the standard Battery Service: a plain read, nothing is written.
     * Null when the badge does not offer it or sends no valid value.
     */
    suspend fun batteryLevel(): Int? {
        val c = gatt?.getService(BATTERY_SERVICE)?.getCharacteristic(BATTERY_LEVEL) ?: return null
        if (c.properties and BluetoothGattCharacteristic.PROPERTY_READ == 0) return null
        return try {
            readValue = null
            op("read battery level", timeoutMs = 3_000) { it.readCharacteristic(c) }
            readValue?.firstOrNull()?.toInt()?.and(0xFF)?.takeIf { it in 0..100 }
        } catch (e: IllegalStateException) {
            log("battery level not readable: ${e.message}")
            null
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            log("battery level: no answer")
            null
        }
    }

    /** Writes a whole frame without response, split by (MTU - 3) like the vendor app's sender. */
    suspend fun write(uuid: UUID, data: ByteArray) {
        writeLock.withLock {
            val c = characteristic(uuid)
            val step = maxOf(20, mtu - 3)
            var i = 0
            while (i < data.size) {
                val part = data.copyOfRange(i, minOf(i + step, data.size))
                op("write") {
                    it.writeCharacteristic(c, part, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) == BluetoothStatusCodes.SUCCESS
                }
                i += step
            }
        }
    }

    fun disconnect() {
        val g = gatt ?: return
        if (connected) {
            connected = false
            g.disconnect()
            log("disconnected by us")
        }
        g.close()
        gatt = null
    }

    fun describe(data: ByteArray) = Bytes.hex(data, 64)
}
