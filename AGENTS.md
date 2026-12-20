# LatveriaControl — contesto per gli agenti

## Stato verificato

- Progetto Kotlin Multiplatform con `androidApp` (app Android), `shared` (Compose Multiplatform) e `iosApp` (contenitore SwiftUI del modulo condiviso).
- L'app Android attiva e la schermata principale sono in `androidApp/src/main/kotlin/com/latveria/doomcontrol/MainActivity.kt`. La schermata `shared/src/commonMain/.../App.kt` è ancora il template Compose; su iOS viene mostrato quel template.
- Il controllo LED Android è implementato: ricerca BLE, connessione GATT Lotus Lamp, accensione/spegnimento, intensità verde e animazioni di modalità. L'app salva nome e indirizzo dell'ultimo LED nelle `SharedPreferences` e offre la riconnessione manuale.
- `VictorEngine.kt` implementa un motore vocale Android con Vosk italiano offline, parola di attivazione “victor”, grammatica di comandi per le modalità LED, soglia di confidenza, TextToSpeech italiano offline e scelta del dispositivo audio. Il motore è collegato a `MainActivity`: la UI chiede `RECORD_AUDIO` a runtime, mostra stato e testo riconosciuto, offre test voce e microfono e inoltra i comandi alle modalità LED. La scelta degli auricolari richiede Android 12 o successivo. Il funzionamento su auricolari reali resta da collaudare.
- `DoomDiscovery.kt` implementa ricerca NSD di un servizio `_latveria._tcp.` chiamato `Latveria Control` sulla porta 8765, ma non è collegato alla schermata corrente. Non è presente qui un client operativo per quel servizio.
- Il modello Vosk `vosk-model-small-it-0.22` è incluso negli asset Android (circa 87 MB). Le dipendenze Vosk e JNA sono in `androidApp/build.gradle.kts`.
- Non è presente una repository Git nella cartella del progetto al momento dell'analisi. Non presumere che le modifiche siano già versionate.
- Build Android verificata il 14 dicembre 2026 con `./gradlew :androidApp:assembleDebug --no-daemon --no-configuration-cache`: **BUILD SUCCESSFUL**. Il duplicato `RECORD_AUDIO` è stato rimosso durante l’integrazione V2.1. Restano alcuni avvisi di deprecazione che non impediscono la build.

## File chiave

- `MainActivity.kt`: stato Compose, permessi Bluetooth, UI, modalità e animazioni LED.
- `BluetoothDiscovery.kt`: scansione BLE di 10 secondi, elenco ordinato per RSSI.
- `LotusLampDriver.kt`: connessione GATT, verifica della caratteristica, coda delle scritture.
- `LotusProtocol.kt`: UUID e frame di comando. Vedi `PROTOCOL.md`.
- `VictorEngine.kt`: riconoscimento, grammatica, TTS e gestione audio.
- `DoomDiscovery.kt`: ricerca NSD separata dal flusso BLE.
- `shared/src/commonMain/kotlin/com/latveria/doomcontrol/App.kt`: UI condivisa dimostrativa.
- `gradle/libs.versions.toml`: versioni; `settings.gradle.kts` e i due `build.gradle.kts`: moduli e build.

## Convenzioni di lavoro

- Comunicare in italiano. Preservare le funzionalità esistenti; modificare il progetto in modo incrementale.
- Distinguere il codice presente dalle funzioni effettivamente collegate e provate su dispositivo.
- Prima di cambiare Bluetooth o audio, controllare i permessi Android nel Manifest e la richiesta runtime, la gestione del ciclo di vita e la disconnessione.
- Per la build Android: `./gradlew :androidApp:assembleDebug`. Per i test condivisi: `./gradlew :shared:testAndroidHostTest`. La build non prova da sola la compatibilità con il dispositivo LED né l'audio.
- La logica Bluetooth e Vosk è oggi specifica di Android; per iOS servono implementazioni di piattaforma e una UI condivisa reale.

## Prossimo lavoro consigliato

Vedi `ROADMAP.md`. L’integrazione UI di `VictorEngine` è presente. Verificare su dispositivo fisico il riconoscimento, gli auricolari, la voce italiana offline e i LED. L’ascolto a schermo spento richiede ancora un servizio Android in primo piano.
