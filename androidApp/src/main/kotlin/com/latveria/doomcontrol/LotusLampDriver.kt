package com.latveria.doomcontrol

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Driver Bluetooth LE per le centraline LotusLamp.
 *
 * Rispetto alla versione precedente:
 * - si ricollega da solo se il collegamento cade (attese crescenti: 1, 2, 4, 8, 15, 30 s);
 * - ritenta anche dopo l'errore 133 e dopo un timeout di connessione;
 * - aspetta la conferma di ogni scrittura prima di mandare la successiva;
 * - se il telefono risponde "occupato" riprova invece di svuotare la coda;
 * - non rimanda lo stesso valore di verde, salvo un segnale di mantenimento ogni 2 s.
 */
@SuppressLint("MissingPermission")
class LotusLampDriver(
    private val context: Context,
    private val onStatus: (String) -> Unit,
    private val onReady: (Boolean) -> Unit
) {

    private val handler = Handler(Looper.getMainLooper())

    private var gatt: BluetoothGatt? = null
    private var characteristic: BluetoothGattCharacteristic? = null
    private var target: BluetoothDevice? = null

    private var ready = false
    private var userStopped = true
    private var attempt = 0
    private var writeFailures = 0

    private val queue = java.util.ArrayDeque<ByteArray>()
    private var writing = false

    private var lastGreen = -1
    private var lastGreenAt = 0L

    val isReady: Boolean get() = ready
    val hasTarget: Boolean get() = target != null && !userStopped

    private fun status(message: String) = onStatus(message)

    private val writeDone = Runnable {
        writing = false
        processQueue()
    }

    private val connectTimeout = Runnable {
        if (!ready) linkLost("Connessione scaduta")
    }

    private val reconnect = Runnable { openGatt() }

    private val callback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(
            connection: BluetoothGatt,
            status: Int,
            newState: Int
        ) {
            handler.post {
                if (connection !== gatt) return@post

                if (
                    status == BluetoothGatt.GATT_SUCCESS &&
                    newState == BluetoothProfile.STATE_CONNECTED
                ) {
                    status("Bluetooth collegato, cerco il profilo LED...")
                    if (!connection.discoverServices()) {
                        linkLost("Ricerca servizi fallita")
                    }
                } else {
                    linkLost("Collegamento perso (codice $status)")
                }
            }
        }

        override fun onServicesDiscovered(
            connection: BluetoothGatt,
            status: Int
        ) {
            handler.post {
                if (connection !== gatt) return@post

                if (status != BluetoothGatt.GATT_SUCCESS) {
                    linkLost("Errore servizi GATT ($status)")
                    return@post
                }

                val found = connection
                    .getService(LotusProtocol.SERVICE_UUID)
                    ?.getCharacteristic(LotusProtocol.WRITE_UUID)

                if (
                    found == null ||
                    found.properties and
                    BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE == 0
                ) {
                    // Non è un problema passeggero: non ritentiamo.
                    userStopped = true
                    closeGatt()
                    onReady(false)
                    status("Profilo LED non compatibile")
                    return@post
                }

                characteristic = found

                try {
                    connection.requestConnectionPriority(
                        BluetoothGatt.CONNECTION_PRIORITY_HIGH
                    )
                } catch (_: Exception) {}

                handler.postDelayed({
                    if (connection === gatt) {
                        handler.removeCallbacks(connectTimeout)
                        ready = true
                        attempt = 0
                        writeFailures = 0
                        lastGreen = -1
                        onReady(true)
                        status("LOTUSLAMP X CONNESSO")
                    }
                }, 300)
            }
        }

        override fun onCharacteristicWrite(
            connection: BluetoothGatt,
            written: BluetoothGattCharacteristic,
            status: Int
        ) {
            handler.post {
                if (connection !== gatt) return@post
                handler.removeCallbacks(writeDone)
                writing = false
                processQueue()
            }
        }
    }

    // ---------------------------------------------------------------- connessione

    fun connect(device: BluetoothDevice) {
        target = device
        userStopped = false
        attempt = 0
        handler.removeCallbacks(reconnect)
        openGatt()
    }

    /** Ritenta subito, per esempio quando l'app torna in primo piano. */
    fun reconnectNow() {
        if (userStopped || ready || target == null) return
        handler.removeCallbacks(reconnect)
        attempt = 0
        openGatt()
    }

    private fun openGatt() {
        val device = target ?: return
        if (userStopped) return

        closeGatt()
        status("Connessione a ${device.name ?: device.address}...")

        try {
            gatt = device.connectGatt(
                context,
                false,
                callback,
                BluetoothDevice.TRANSPORT_LE
            )
            if (gatt == null) {
                linkLost("Bluetooth non disponibile")
                return
            }
            handler.postDelayed(connectTimeout, 15_000)
        } catch (e: Exception) {
            linkLost("Errore: ${e.message}")
        }
    }

    private fun linkLost(reason: String) {
        val wasReady = ready
        closeGatt()
        if (wasReady || attempt == 0) onReady(false)

        if (userStopped || target == null) {
            status(reason)
            return
        }

        attempt++
        val waitMs = when (attempt) {
            1 -> 1_000L
            2 -> 2_000L
            3 -> 4_000L
            4 -> 8_000L
            5 -> 15_000L
            else -> 30_000L
        }
        status("$reason. Nuovo tentativo tra ${waitMs / 1000} s")
        handler.removeCallbacks(reconnect)
        handler.postDelayed(reconnect, waitMs)
    }

    private fun closeGatt() {
        handler.removeCallbacks(connectTimeout)
        handler.removeCallbacks(writeDone)
        queue.clear()
        ready = false
        writing = false
        characteristic = null

        val old = gatt
        gatt = null
        try {
            old?.disconnect()
            old?.close()
        } catch (_: Exception) {}
    }

    /** Disconnessione voluta: niente più tentativi automatici. */
    fun disconnect() {
        userStopped = true
        handler.removeCallbacks(reconnect)
        closeGatt()
        onReady(false)
    }

    // ---------------------------------------------------------------- scritture

    private fun enqueue(data: ByteArray) {
        if (!ready) return
        // Non accumulare ritardo: se la coda si allunga, teniamo solo gli ultimi comandi.
        while (queue.size > 6) queue.pollFirst()
        queue.addLast(data)
        processQueue()
    }

    @Suppress("DEPRECATION")
    private fun processQueue() {
        if (writing || !ready) return

        val connection = gatt ?: return
        val write = characteristic ?: return
        val data = queue.pollFirst() ?: return

        writing = true

        val ok: Boolean = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val result = connection.writeCharacteristic(
                    write,
                    data,
                    BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                )
                if (result == BluetoothStatusCodes.ERROR_GATT_WRITE_REQUEST_BUSY) {
                    // Il telefono è occupato: rimettiamo il comando in testa e riproviamo.
                    queue.addFirst(data)
                    writing = false
                    handler.postDelayed({ processQueue() }, 40)
                    return
                }
                result == BluetoothStatusCodes.SUCCESS
            } else {
                write.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                write.value = data
                connection.writeCharacteristic(write)
            }
        } catch (e: Exception) {
            false
        }

        if (!ok) {
            writing = false
            writeFailures++
            if (writeFailures >= 5) {
                linkLost("Scritture non riuscite")
            } else {
                handler.postDelayed({ processQueue() }, 80)
            }
            return
        }

        writeFailures = 0
        // Se la conferma non arriva, sblocchiamo comunque la coda dopo 120 ms.
        handler.postDelayed(writeDone, 120)
    }

    // ---------------------------------------------------------------- comandi

    fun green(intensity: Int) {
        val value = intensity.coerceIn(0, 100)
        val now = SystemClock.elapsedRealtime()

        if (value == lastGreen && now - lastGreenAt < 2_000) return

        // Sostituisce un verde ancora in coda invece di accodarne un altro.
        queue.removeIf { it.size > 2 && it[2] == 5.toByte() }

        lastGreen = value
        lastGreenAt = now
        enqueue(LotusProtocol.green(value))
    }

    fun turnOn() {
        lastGreen = -1
        enqueue(LotusProtocol.green(20))
        enqueue(LotusProtocol.power(true))
        enqueue(LotusProtocol.green(20))
    }

    fun turnOff() {
        queue.clear()
        lastGreen = -1
        enqueue(LotusProtocol.power(false))
    }
}
