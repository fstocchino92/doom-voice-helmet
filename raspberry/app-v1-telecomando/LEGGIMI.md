# LATVERIA CONTROL V1.1 - con Raspberry

L'app fa da telecomando: invia i comandi al server API del Raspberry
(latveria_api.py, porta 8765), che li passa a DOOM V5. Le luci e la voce
restano gestite dal Raspberry.

Pacchetto: com.latveria.doomcontrol (progetto Kotlin Multiplatform, modulo androidApp)

## File
- MainActivity.kt   interfaccia, stato del sistema, pulsanti delle modalità,
                    ricerca automatica (V1.1) e pulsante CERCA DOOM
- DoomDiscovery.kt  trova il Raspberry in rete tramite mDNS (_latveria._tcp)

Le parti della V1.1 (ricerca automatica e indirizzi IPv4 su Android 14+) sono state
inserite in MainActivity.kt e DoomDiscovery.kt seguendo le istruzioni della conversazione.

## androidApp/build.gradle.kts - blocco dependencies
dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
}

## AndroidManifest.xml
Prima di <application>:
  <uses-permission android:name="android.permission.INTERNET" />
  <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
  <uses-permission android:name="android.permission.ACCESS_LOCAL_NETWORK" />
Negli attributi di <application>:
  android:usesCleartextTraffic="true"

## Uso
1. Sul Raspberry: raspberry/09-api-app.sh (Avahi + servizio latveria).
2. Nell'app: inserisci il codice di ~/doom-voice/latveria.key, poi CERCA DOOM
   oppure l'IP a mano come riserva.
Limiti noti: la ricerca mDNS non sempre trovava il Raspberry; l'IP salvato funzionava.
