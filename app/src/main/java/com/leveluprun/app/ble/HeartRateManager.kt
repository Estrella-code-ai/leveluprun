package com.leveluprun.app.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class FoundDevice(val name: String, val address: String, val rssi: Int)

enum class HrStatus(val label: String) {
    DISCONNECTED("Desconectado"),
    SCANNING("Buscando…"),
    CONNECTING("Conectando…"),
    CONNECTED("Conectado"),
    UNAVAILABLE("Bluetooth no disponible"),
}

/**
 * Pulsómetro genérico por Bluetooth Low Energy usando el servicio estándar
 * Heart Rate (0x180D). Funciona con bandas de pecho y con la mayoría de relojes
 * que tienen el modo "emitir/transmitir frecuencia cardiaca" activado
 * (Garmin, Polar, Coros, Suunto, Amazfit, Huawei, Xiaomi…).
 */
@SuppressLint("MissingPermission")
class HeartRateManager(private val context: Context) {
    companion object {
        val HR_SERVICE: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
        val HR_MEASUREMENT: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        val CCC_DESCRIPTOR: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        val BATTERY_SERVICE: UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
        val BATTERY_LEVEL: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
    }

    private val adapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    private val handler = Handler(Looper.getMainLooper())

    private val _status = MutableStateFlow(HrStatus.DISCONNECTED)
    val status: StateFlow<HrStatus> = _status.asStateFlow()

    private val _bpm = MutableStateFlow(0)
    val bpm: StateFlow<Int> = _bpm.asStateFlow()

    private val _found = MutableStateFlow<List<FoundDevice>>(emptyList())
    val found: StateFlow<List<FoundDevice>> = _found.asStateFlow()

    private val _deviceName = MutableStateFlow<String?>(null)
    val deviceName: StateFlow<String?> = _deviceName.asStateFlow()

    private var gatt: BluetoothGatt? = null
    private var targetAddress: String? = null
    private var userDisconnected = false
    private var lastBeat = 0L

    val isEnabled: Boolean get() = adapter?.isEnabled == true

    /** Último pulso válido (0 si hace más de 5 s que no llega dato). */
    fun currentBpm(): Int = if (System.currentTimeMillis() - lastBeat < 5000) _bpm.value else 0

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val d = result.device
            val name = result.scanRecord?.deviceName ?: d.name ?: "Dispositivo ${d.address.takeLast(5)}"
            val list = _found.value.filterNot { it.address == d.address } + FoundDevice(name, d.address, result.rssi)
            _found.value = list.sortedByDescending { it.rssi }
        }

        override fun onScanFailed(errorCode: Int) {
            _status.value = HrStatus.DISCONNECTED
        }
    }

    fun startScan() {
        val scanner = adapter?.bluetoothLeScanner
        if (adapter == null || !adapter.isEnabled || scanner == null) {
            _status.value = HrStatus.UNAVAILABLE; return
        }
        _found.value = emptyList()
        _status.value = HrStatus.SCANNING
        val filters = listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(HR_SERVICE)).build())
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        try {
            scanner.startScan(filters, settings, scanCallback)
        } catch (e: SecurityException) {
            _status.value = HrStatus.UNAVAILABLE; return
        }
        handler.postDelayed({ stopScan() }, 15_000)
    }

    fun stopScan() {
        try {
            adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (_: Exception) {
        }
        if (_status.value == HrStatus.SCANNING) _status.value = HrStatus.DISCONNECTED
    }

    fun connect(address: String) {
        stopScan()
        val a = adapter ?: run { _status.value = HrStatus.UNAVAILABLE; return }
        if (!a.isEnabled) { _status.value = HrStatus.UNAVAILABLE; return }
        if (_status.value == HrStatus.CONNECTED && targetAddress == address) return
        userDisconnected = false
        targetAddress = address
        gatt?.close()
        _status.value = HrStatus.CONNECTING
        try {
            val device: BluetoothDevice = a.getRemoteDevice(address)
            _deviceName.value = device.name
            gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.connectGatt(context, true, gattCallback, BluetoothDevice.TRANSPORT_LE)
            } else {
                device.connectGatt(context, true, gattCallback)
            }
        } catch (e: Exception) {
            _status.value = HrStatus.DISCONNECTED
        }
    }

    fun disconnect() {
        userDisconnected = true
        gatt?.disconnect()
        gatt?.close()
        gatt = null
        _status.value = HrStatus.DISCONNECTED
        _bpm.value = 0
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    _status.value = HrStatus.CONNECTING
                    g.discoverServices()
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    _status.value = HrStatus.DISCONNECTED
                    _bpm.value = 0
                    // Reconexión automática si se pierde la señal durante la actividad
                    if (!userDisconnected) {
                        val addr = targetAddress
                        handler.postDelayed({ if (!userDisconnected && addr != null) connect(addr) }, 3000)
                    }
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val ch = g.getService(HR_SERVICE)?.getCharacteristic(HR_MEASUREMENT)
            if (ch == null) {
                _status.value = HrStatus.DISCONNECTED; return
            }
            g.setCharacteristicNotification(ch, true)
            val desc = ch.getDescriptor(CCC_DESCRIPTOR) ?: return
            if (Build.VERSION.SDK_INT >= 33) {
                g.writeDescriptor(desc, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            } else {
                @Suppress("DEPRECATION")
                desc.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                g.writeDescriptor(desc)
            }
            _status.value = HrStatus.CONNECTED
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray) {
            if (ch.uuid == HR_MEASUREMENT) handleHr(value)
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33 && ch.uuid == HR_MEASUREMENT) {
                @Suppress("DEPRECATION")
                handleHr(ch.value ?: return)
            }
        }
    }

    /** Decodifica la característica Heart Rate Measurement (0x2A37). */
    private fun handleHr(data: ByteArray) {
        if (data.isEmpty()) return
        val flags = data[0].toInt()
        val is16bit = flags and 0x01 != 0
        val bpm = if (is16bit && data.size >= 3) {
            (data[1].toInt() and 0xFF) or ((data[2].toInt() and 0xFF) shl 8)
        } else if (data.size >= 2) {
            data[1].toInt() and 0xFF
        } else 0
        if (bpm in 25..250) {
            _bpm.value = bpm
            lastBeat = System.currentTimeMillis()
            if (_status.value != HrStatus.CONNECTED) _status.value = HrStatus.CONNECTED
        }
    }
}
