package com.latveria.doomcontrol

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import java.net.Inet4Address

@Suppress("DEPRECATION")
class DoomDiscovery(
    context: Context,
    private val onFound: (String) -> Unit,
    private val onMessage: (String) -> Unit
) {

    private val manager =
        context.getSystemService(
            Context.NSD_SERVICE
        ) as NsdManager

    private val handler =
        Handler(Looper.getMainLooper())

    private var listener:
        NsdManager.DiscoveryListener? = null

    private var resolving = false
    private var generation = 0

    fun start() {

        stop()

        val current = generation

        onMessage("Ricerca di DOOM in corso...")

        val discovery =
            object : NsdManager.DiscoveryListener {

                override fun onDiscoveryStarted(
                    serviceType: String
                ) {}

                override fun onServiceFound(
                    service: NsdServiceInfo
                ) {
                    handler.post {

                        if (current != generation)
                            return@post

                        if (resolving)
                            return@post

                        if (!service.serviceName
                            .startsWith(
                                "Latveria Control",
                                ignoreCase = true
                            )
                        ) return@post

                        resolving = true

                        try {
                            manager.resolveService(
                                service,
                                object :
                                    NsdManager.ResolveListener {

                                    override fun onResolveFailed(
                                        info: NsdServiceInfo,
                                        errorCode: Int
                                    ) {
                                        handler.post {
                                            if (current == generation)
                                                resolving = false
                                        }
                                    }

                                    override fun onServiceResolved(
                                        info: NsdServiceInfo
                                    ) {
                                        handler.post {

                                            if (current != generation)
                                                return@post

                                            resolving = false

                                            val address = if (
                                                android.os.Build.VERSION.SDK_INT >= 34
                                            ) {
                                                info.hostAddresses
                                                    .filterIsInstance<Inet4Address>()
                                                    .firstOrNull()
                                            } else {
                                                info.host
                                            }

                                            if (
                                                address is Inet4Address
                                                && info.port == 8765
                                            ) {

                                                val ip =
                                                    address.hostAddress

                                                if (ip != null) {
                                                    stop()
                                                    onFound(ip)
                                                }
                                            }
                                        }
                                    }
                                }
                            )
                        } catch (e: Exception) {
                            resolving = false
                        }
                    }
                }

                override fun onServiceLost(
                    service: NsdServiceInfo
                ) {}

                override fun onDiscoveryStopped(
                    serviceType: String
                ) {}

                override fun onStartDiscoveryFailed(
                    serviceType: String,
                    errorCode: Int
                ) {
                    handler.post {
                        if (current == generation) {
                            stop()
                            onMessage(
                                "Errore ricerca: $errorCode"
                            )
                        }
                    }
                }

                override fun onStopDiscoveryFailed(
                    serviceType: String,
                    errorCode: Int
                ) {}
            }

        listener = discovery

        try {

            manager.discoverServices(
                "_latveria._tcp.",
                NsdManager.PROTOCOL_DNS_SD,
                discovery
            )

            handler.postDelayed({

                if (current == generation) {

                    stop()

                    onMessage(
                        "DOOM non trovato. Riprova."
                    )
                }

            }, 12000)

        } catch (e: Exception) {

            stop()

            onMessage(
                "Ricerca non disponibile: ${e.message}"
            )
        }
    }

    fun stop() {

        generation++

        handler.removeCallbacksAndMessages(null)

        listener?.let {
            try {
                manager.stopServiceDiscovery(it)
            } catch (_: Exception) {}
        }

        listener = null
        resolving = false
    }
}
