package com.fytcan.dooralert.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.Build
import java.io.Closeable
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/** Đường truyền văn bản tới bộ ELM327: Bluetooth thường (SPP) hoặc BLE. */
interface ElmLink : Closeable {
    fun write(s: String)
    /** Một byte, hoặc -1 nếu hết [timeoutMs]. */
    fun readByte(timeoutMs: Long): Int
}

class ClassicLink(private val socket: BluetoothSocket) : ElmLink {
    private val input = socket.inputStream
    private val out = socket.outputStream

    override fun write(s: String) { out.write(s.toByteArray()); out.flush() }

    override fun readByte(timeoutMs: Long): Int {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (input.available() > 0) return input.read().also { if (it < 0) error("Mất kết nối") }
            Thread.sleep(5)
        }
        return -1
    }

    override fun close() { runCatching { socket.close() } }

    companion object {
        val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

        @SuppressLint("MissingPermission")
        fun open(dev: BluetoothDevice): ClassicLink {
            val s = dev.createRfcommSocketToServiceRecord(SPP)
            try {
                s.connect()
            } catch (e: Exception) {
                runCatching { s.close() }
                // Nhiều bộ ELM giá rẻ chỉ nhận kênh RFCOMM 1 (cách dự phòng phổ biến).
                val alt = dev.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                    .invoke(dev, 1) as BluetoothSocket
                alt.connect()
                return ClassicLink(alt)
            }
            return ClassicLink(s)
        }
    }
}

/**
 * ELM327 bản BLE (Vgate iCar Pro BLE, Veepeak BLE…): tìm một đặc tính GHI và một đặc tính
 * BÁO (notify) trong dịch vụ của bộ chuyển (thường FFE0/FFE1 hoặc FFF0/FFF1/FFF2).
 */
@SuppressLint("MissingPermission")
class BleLink private constructor() : ElmLink {
    private val rx = LinkedBlockingQueue<Int>()
    private val connected = Semaphore(0)
    private val discovered = Semaphore(0)
    private val written = Semaphore(0)
    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    @Volatile private var lost = false

    private val cb = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) connected.release()
            else if (newState == BluetoothProfile.STATE_DISCONNECTED) { lost = true; connected.release() }
        }
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) { discovered.release() }
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) { written.release() }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) { written.release() }
        @Deprecated("API < 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION") c.value?.forEach { rx.put(it.toInt() and 0xFF) }
        }
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            value.forEach { rx.put(it.toInt() and 0xFF) }
        }
    }

    override fun write(s: String) {
        val g = gatt ?: error("Mất kết nối")
        val c = writeChar ?: error("Không có đặc tính ghi")
        for (chunk in s.toByteArray().toList().chunked(20)) {
            @Suppress("DEPRECATION")
            run { c.value = chunk.toByteArray(); g.writeCharacteristic(c) }
            written.tryAcquire(1, TimeUnit.SECONDS)
        }
    }

    override fun readByte(timeoutMs: Long): Int {
        if (lost) error("Mất kết nối BLE")
        return rx.poll(timeoutMs, TimeUnit.MILLISECONDS) ?: -1
    }

    override fun close() { runCatching { gatt?.disconnect(); gatt?.close() }; gatt = null }

    companion object {
        private val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        fun open(ctx: Context, dev: BluetoothDevice): BleLink {
            val l = BleLink()
            val g = if (Build.VERSION.SDK_INT >= 23) dev.connectGatt(ctx, false, l.cb, BluetoothDevice.TRANSPORT_LE)
            else dev.connectGatt(ctx, false, l.cb)
            l.gatt = g
            check(l.connected.tryAcquire(15, TimeUnit.SECONDS) && !l.lost) { "Không nối được BLE" }
            g.discoverServices()
            check(l.discovered.tryAcquire(15, TimeUnit.SECONDS)) { "Không đọc được dịch vụ BLE" }
            val chars = g.services.filter { !it.uuid.toString().startsWith("00001800") && !it.uuid.toString().startsWith("00001801") }
                .flatMap { it.characteristics }
            val notify = chars.firstOrNull { it.properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0 }
                ?: error("Bộ BLE không có đặc tính báo")
            val write = chars.firstOrNull { it.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0 }
                ?: error("Bộ BLE không có đặc tính ghi")
            l.writeChar = write
            g.setCharacteristicNotification(notify, true)
            notify.getDescriptor(CCCD)?.let { d ->
                @Suppress("DEPRECATION")
                run { d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE; g.writeDescriptor(d) }
                l.written.tryAcquire(2, TimeUnit.SECONDS)
            }
            return l
        }
    }
}
