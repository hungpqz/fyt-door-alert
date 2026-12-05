package com.fytcan.dooralert.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import kotlinx.coroutines.delay

/** Thiết bị tìm thấy: classic (SPP) hay BLE, đã ghép đôi chưa, tên có giống bộ OBD không. */
data class ObdDevice(val name: String, val address: String, val ble: Boolean, val bonded: Boolean) {
    val looksLikeObd: Boolean get() = OBD_NAME.containsMatchIn(name)

    companion object {
        val OBD_NAME = Regex("OBD|ELM|V-?LINK|VGATE|ICAR|KONNWEI|VEEPEAK|CARISTA|KIWI|SCAN|CAN", RegexOption.IGNORE_CASE)
    }
}

/**
 * Tìm bộ ELM327: thiết bị đã ghép đôi + quét Bluetooth thường + quét BLE (~12 giây).
 * Ghép đôi bộ classic tự điền PIN 1234 (nếu máy cho phép), không được thì Android hỏi PIN:
 * nhập 1234 hoặc 0000.
 */
@SuppressLint("MissingPermission")
object ObdScanner {
    private const val TAG = "DoorAlert"

    suspend fun scan(ctx: Context, seconds: Int = 12, onUpdate: (List<ObdDevice>) -> Unit): List<ObdDevice> {
        val ad = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: error("Máy không có Bluetooth")
        check(ad.isEnabled) { "Bluetooth đang tắt" }
        val found = LinkedHashMap<String, ObdDevice>()
        fun add(d: ObdDevice) {
            val old = found[d.address]
            if (old == null || (old.name.isBlank() && d.name.isNotBlank())) {
                found[d.address] = d
                onUpdate(sorted(found.values))
            }
        }
        ad.bondedDevices.orEmpty().forEach {
            add(ObdDevice(it.name ?: it.address, it.address, it.type == BluetoothDevice.DEVICE_TYPE_LE, true))
        }
        val rcv = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                @Suppress("DEPRECATION")
                val d = i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return
                add(ObdDevice(d.name ?: i.getStringExtra(BluetoothDevice.EXTRA_NAME) ?: "", d.address, false,
                    d.bondState == BluetoothDevice.BOND_BONDED))
            }
        }
        val le = ad.bluetoothLeScanner
        val leCb = object : ScanCallback() {
            override fun onScanResult(type: Int, r: ScanResult) {
                val name = r.scanRecord?.deviceName ?: r.device.name ?: return
                add(ObdDevice(name, r.device.address, true, false))
            }
        }
        ctx.registerReceiver(rcv, IntentFilter(BluetoothDevice.ACTION_FOUND))
        try {
            runCatching { ad.startDiscovery() }.onFailure { Log.w(TAG, "startDiscovery", it) }
            runCatching { le?.startScan(leCb) }.onFailure { Log.w(TAG, "BLE scan", it) }
            delay(seconds * 1000L)
        } finally {
            runCatching { ad.cancelDiscovery() }
            runCatching { le?.stopScan(leCb) }
            runCatching { ctx.unregisterReceiver(rcv) }
        }
        return sorted(found.values)
    }

    private fun sorted(c: Collection<ObdDevice>) =
        c.filter { it.name.isNotBlank() }.sortedWith(compareByDescending<ObdDevice> { it.looksLikeObd }.thenByDescending { it.bonded })

    /** Ghép đôi bộ classic, tự điền PIN 1234. Trả về true nếu đã ghép (hoặc đã ghép từ trước). */
    suspend fun pair(ctx: Context, address: String, pin: String = "1234"): Boolean {
        val ad = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: return false
        val dev = ad.getRemoteDevice(address)
        if (dev.bondState == BluetoothDevice.BOND_BONDED) return true
        val rcv = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                @Suppress("DEPRECATION")
                val d = i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return
                if (d.address == address) runCatching { d.setPin(pin.toByteArray()) }
            }
        }
        ctx.registerReceiver(rcv, IntentFilter(BluetoothDevice.ACTION_PAIRING_REQUEST).apply { priority = 999 })
        try {
            runCatching { ad.cancelDiscovery() }
            dev.createBond()
            repeat(60) { // tối đa 30 s (người dùng có thể phải nhập PIN)
                delay(500)
                if (dev.bondState == BluetoothDevice.BOND_BONDED) return true
            }
            return dev.bondState == BluetoothDevice.BOND_BONDED
        } finally {
            runCatching { ctx.unregisterReceiver(rcv) }
        }
    }
}
