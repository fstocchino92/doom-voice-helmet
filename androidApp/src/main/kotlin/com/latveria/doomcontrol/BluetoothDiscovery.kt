package com.latveria.doomcontrol

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.Handler
import android.os.Looper

data class NearbyDevice(
    val device: BluetoothDevice,
    val name: String,
    val address: String,
    val rssi: Int
)

@SuppressLint("MissingPermission")
class BluetoothDiscovery(
    context: Context,
    private val onDevices: (List<NearbyDevice>) -> Unit,
    private val onStatus: (String) -> Unit
) {

    private val manager =
        context.getSystemService(
            Context.BLUETOOTH_SERVICE
        ) as BluetoothManager

    private val adapter = manager.adapter

    private val handler =
        Handler(Looper.getMainLooper())

    private val devices =
        linkedMapOf<String, NearbyDevice>()

    private var scanning = false

    private val callback =
        object : ScanCallback() {

            override fun onScanResult(
                callbackType: Int,
                result: ScanResult
            ) {

                handler.post {

                    if (!scanning)
                        return@post

                    val device = result.device

                    val name =
                        result.scanRecord?.deviceName
                        ?: device.name
                        ?: "Dispositivo sconosciuto"

                    devices[device.address] =
                        NearbyDevice(
                            device,
                            name,
                            device.address,
                            result.rssi
                        )

                    onDevices(
                        devices.values.sortedByDescending {
                            it.rssi
                        }
                    )
                }
            }

            override fun onScanFailed(errorCode: Int) {

                handler.post {

                    stop()

                    onStatus(
                        "Errore ricerca: $errorCode"
                    )
                }
            }
        }

    fun start() {

        stop()

        devices.clear()
        onDevices(emptyList())

        if (adapter?.isEnabled != true) {

            onStatus("Attiva il Bluetooth")
            return
        }

        try {

            val scanner = adapter.bluetoothLeScanner

            if (scanner == null) {
                onStatus("Scanner non disponibile")
                return
            }

            scanning = true

            val settings =
                ScanSettings.Builder()
                    .setScanMode(
                        ScanSettings.SCAN_MODE_LOW_LATENCY
                    )
                    .build()

            scanner.startScan(
                emptyList<ScanFilter>(),
                settings,
                callback
            )

            onStatus("Ricerca dispositivi BLE...")

            handler.postDelayed({

                stop()

                onStatus(
                    "${devices.size} dispositivi trovati"
                )

            }, 10000)

        } catch (e: Exception) {

            stop()
            onStatus("Errore: ${e.message}")
        }
    }

    fun stop() {

        handler.removeCallbacksAndMessages(null)

        if (scanning) {

            try {

                adapter?.bluetoothLeScanner
                    ?.stopScan(callback)

            } catch (_: Exception) {}
        }

        scanning = false
    }
}
