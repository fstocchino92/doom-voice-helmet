# Roadmap LatveriaControl

Stato basato sul codice presente nel progetto, non su prove hardware.

## 1. Collaudare e completare VICTOR su Android

- [x] Richiedere `RECORD_AUDIO` a runtime prima dell'ascolto.
- [x] Collegare `VictorEngine` a `MainActivity`: avvio/arresto, stato e testo riconosciuto, `onCommand` verso la modalità LED.
- [x] Arrestare l’ascolto quando l’app va in background e chiudere il motore con la schermata.
- [ ] Collaudare su dispositivo la disponibilità del modello e della voce italiana offline.
- [x] Esporre la selezione del dispositivo audio già prevista dal motore su Android 12+.
- [ ] Provare i comandi vocali con LED connessi, LED scollegati, auricolari e TTS.
- [ ] Aggiungere, in una fase successiva, un servizio in primo piano per ascolto a schermo spento con notifica permanente.

## 2. Rendere affidabile il controllo LED

- Verificare sul dispositivo reale UUID, frame Lotus Lamp e comportamento della caratteristica `WRITE_NO_RESPONSE`.
- Provare scansione, riconnessione, timeout, perdita di collegamento e sequenza delle scritture.
- Valutare test per codifica dei frame e fattori delle animazioni dopo le prime verifiche hardware.

## 3. Chiarire il ruolo di DOOM in rete

- Decidere se la ricerca NSD di `DoomDiscovery.kt` serve ancora all'architettura standalone.
- Se serve, definire e documentare il protocollo sulla porta 8765, integrare il client e testare la scoperta sulla rete locale.

## 4. Portare le funzionalità verso iOS

- Spostare in `shared` la logica riutilizzabile delle modalità e dei comandi.
- Sostituire il template `shared/App.kt` con la UI reale.
- Definire controparti iOS per BLE, riconoscimento e sintesi vocale; verificare i permessi iOS.

## Verifiche di riferimento

- Build Android: `./gradlew :androidApp:assembleDebug`.
- Test modulo condiviso: `./gradlew :shared:testAndroidHostTest`.
- Le verifiche su LED e microfono richiedono un dispositivo reale.
