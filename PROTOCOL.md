# Protocollo LED osservato nel codice

Questa descrizione documenta l'implementazione attuale di `LotusProtocol.kt` e `LotusLampDriver.kt`; non è una specifica confermata dal produttore.

## BLE / GATT

| Ruolo | UUID |
| --- | --- |
| Servizio | `0000fff0-0000-1000-8000-00805f9b34fb` |
| Scrittura | `0000fff3-0000-1000-8000-00805f9b34fb` |
| Lettura dichiarata, non usata | `0000fff4-0000-1000-8000-00805f9b34fb` |

La ricerca BLE non applica filtri. Dopo la selezione, il driver apre una connessione GATT LE, scopre il servizio e richiede la proprietà `WRITE_NO_RESPONSE`. Le scritture sono distanziate di 80 ms tramite una coda; la connessione scade dopo 15 secondi se non diventa pronta.

## Frame usati

Ogni frame è lungo 9 byte: `7E 07 <comando> <p1> <p2> <p3> <p4> <p5> EF`. I parametri predefiniti sono `FF`; il byte prima di `EF` rimane `00`.

| Operazione | Frame esadecimale |
| --- | --- |
| Accensione | `7E 07 04 FF 01 01 02 01 EF` |
| Spegnimento | `7E 07 04 00 01 00 02 01 EF` |
| Verde a intensità 20 | `7E 07 05 03 14 00 00 10 EF` |

`green(intensity)` limita il valore a 0–100 e invia `7E 07 05 03 <intensity> 00 00 10 EF`. `turnOn()` accoda verde 20, accensione, verde 20; `turnOff()` svuota la coda e accoda lo spegnimento. Le animazioni in `MainActivity.kt` inviano poi aggiornamenti di intensità verde circa ogni 140 ms.

## Limiti attuali

- Il codice verifica l'esito immediato di `writeCharacteristic`, ma non una conferma applicativa del LED.
- La caratteristica di lettura non viene sottoscritta o interrogata.
- La compatibilità del profilo e il comportamento dei frame vanno confermati su hardware reale.
