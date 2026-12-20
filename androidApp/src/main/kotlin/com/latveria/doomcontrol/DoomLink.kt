package com.latveria.doomcontrol

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateOf
import kotlin.math.*

/**
 * Collegamento con le luci che vive quanto l'app, non quanto la schermata.
 *
 * Prima il driver e il ciclo delle animazioni stavano dentro MainActivity:
 * se Android ricreava la schermata, o la chiudeva in secondo piano,
 * la connessione Bluetooth veniva chiusa. Qui restano attivi, e il servizio
 * DoomLinkService tiene vivo il processo anche a schermo spento.
 */
@SuppressLint("MissingPermission", "StaticFieldLeak")
object DoomLink {

    val status = mutableStateOf("Sistema in attesa")
    val connected = mutableStateOf(false)
    val mode = mutableStateOf("SPENTO")
    val brightness = mutableStateOf(40f)

    private lateinit var appContext: Context
    private lateinit var driver: LotusLampDriver
    private val handler = Handler(Looper.getMainLooper())

    private var appliedMode: String? = null
    private var elapsed = 0.0
    private var started = false

    fun init(context: Context) {
        if (started) return
        started = true
        appContext = context.applicationContext

        driver = LotusLampDriver(
            context = appContext,
            onStatus = { status.value = it },
            onReady = { ready ->
                connected.value = ready
                // Alla riconnessione la modalità attiva viene riapplicata da capo.
                appliedMode = null
            }
        )

        handler.post(tick)
    }

    fun connect(device: BluetoothDevice) {
        driver.connect(device)
        DoomLinkService.start(appContext)
    }

    fun connectSaved(address: String): Boolean {
        return try {
            val manager = appContext.getSystemService(
                Context.BLUETOOTH_SERVICE
            ) as BluetoothManager
            connect(manager.adapter.getRemoteDevice(address))
            true
        } catch (e: Exception) {
            status.value = "Errore: ${e.message}"
            false
        }
    }

    /** Chiamato quando l'app torna in primo piano. */
    fun onAppVisible() {
        if (::driver.isInitialized) driver.reconnectNow()
    }

    fun disconnect() {
        mode.value = "SPENTO"
        driver.turnOff()
        // Lascia il tempo al comando di spegnimento di partire.
        handler.postDelayed({
            driver.disconnect()
            DoomLinkService.stop(appContext)
            status.value = "LED disconnessi"
        }, 250)
    }

    val wantsConnection: Boolean
        get() = ::driver.isInitialized && driver.hasTarget

    // ---------------------------------------------------------------- animazioni

    private val tick = object : Runnable {
        override fun run() {
            var next = 140L

            if (connected.value) {
                val current = mode.value

                if (current != appliedMode) {
                    appliedMode = current
                    elapsed = 0.0
                    if (current == "SPENTO") {
                        driver.turnOff()
                    } else {
                        driver.turnOn()
                        next = 350L
                    }
                } else if (current != "SPENTO") {
                    val intensity = (brightness.value * animation(current, elapsed))
                        .roundToInt()
                        .coerceIn(0, 100)
                    driver.green(intensity)
                    elapsed += 0.14
                }
            }

            handler.postDelayed(this, next)
        }
    }

    private fun pulse(time: Double, period: Double): Double =
        (sin(2.0 * PI * time / period) + 1.0) / 2.0

    private fun animation(mode: String, t: Double): Double = when (mode) {
        "NORMALE" -> 0.75
        "RIPOSO" -> 0.20
        "BATTAGLIA" -> 0.30 + 0.70 * pulse(t, 0.8)
        "ENERGIA" -> 0.15 + 0.85 * ((t % 0.9) / 0.9)
        "MISTICA" -> 0.15 + 0.70 * pulse(t, 1.3)
        "MINACCIA" -> 0.25 + 0.75 * pulse(t, 1.0)
        "FANTASMA" -> 0.05 + 0.60 * pulse(t, 1.8)
        "CUORE" -> {
            val p = t % 1.4
            val a = exp(-((p - 0.15) / 0.11).pow(2))
            val b = exp(-((p - 0.42) / 0.12).pow(2))
            (0.25 + 0.65 * a + 0.45 * b).coerceAtMost(1.0)
        }
        "REATTORE" -> 0.45 + 0.55 * pulse(t, 1.6)
        "ATTIVAZIONE" -> (0.05 + t).coerceAtMost(0.75)
        else -> 0.0
    }
}
