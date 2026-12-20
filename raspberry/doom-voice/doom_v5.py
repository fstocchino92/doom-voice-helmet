import asyncio
import json
import sys
import math
import time
import fcntl
import signal
import unicodedata
import os
from pathlib import Path

HOME = Path.home()

# =====================================
# CONFIGURAZIONE
# =====================================

# SOSTITUISCI con gli indirizzi dei tuoi dispositivi (vedi bluetoothctl devices)
LED = "AA:BB:CC:DD:EE:FF"  # centralina LED (es. ELK-...)
CUFFIE = "11:22:33:44:55:66"  # auricolari Bluetooth

MIC = "bluez_input.11:22:33:44:55:66"  # vedi: pactl list sources short
SPEAKER = "bluez_output.11_22_33_44_55_66.1"  # vedi: pactl list sinks short

INTERVALLO = 0.06
MAX_VERDE = 100
CONFIDENZA_MINIMA = 0.75
PROTETTO = "--protetto" in sys.argv
VOCE_ATTIVA = True

# =====================================
# PROTEZIONE DOPPIA ISTANZA
# =====================================

lock = open(HOME / "doom-voice/doom.lock", "a")

try:
    fcntl.flock(
        lock,
        fcntl.LOCK_EX | fcntl.LOCK_NB
    )
except BlockingIOError:
    print("DOOM E' GIA ATTIVO!")
    sys.exit(1)

sys.path.insert(
    0, str(HOME / "LotusLampX/cli")
)

from vosk import Model, KaldiRecognizer, SetLogLevel
from ble_client import LotusLampClient
from protocol import cmd_on_off, cmd_color

# =====================================
# MODELLO VOCALE
# =====================================

SetLogLevel(-1)

model = Model(str(
    HOME / "doom-voice/vosk-model-small-it-0.22"
))

COMANDI = {
    "accendi gli occhi": "normale",
    "spegni gli occhi": "spento",
    "modalita riposo": "riposo",
    "modalita battaglia": "battaglia",
    "carica energia": "energia",
    "modalita energia": "energia",
    "modalita mistica": "mistica",
    "modalita minaccia": "minaccia",
    "modalita fantasma": "fantasma",
    "modalita cinema": "spento",
    "modalita cuore": "cuore",
    "modalita reattore": "reattore",
    "attivazione": "attivazione",
    "arresta il sistema": "arresto",
    "riavvia il sistema": "riavvio",
    "conferma operazione": "conferma",
    "annulla operazione": "annulla",
    "stato del sistema": "stato"
}

RISPOSTE = {
    "normale": "Occhi attivati",
    "spento": "Illuminazione disattivata",
    "riposo": "Modalita riposo",
    "battaglia": "Modalita battaglia attivata",
    "energia": "Caricamento energia",
    "mistica": "Modalita mistica",
    "minaccia": "Modalita minaccia",
    "fantasma": "Modalita fantasma",
    "cuore": "Modalita cuore",
    "reattore": "Reattore attivato",
    "attivazione": "Sistema energetico attivato"
}

def normalizza(testo):
    return "".join(
        c for c in unicodedata.normalize(
            "NFD", testo.lower()
        )
        if not unicodedata.combining(c)
    ).strip()

def parola_modello(parola):
    candidati = [parola]

    accenti = {
        "modalita": "modalità",
        "attivazione": "attivazione"
    }

    if parola in accenti:
        candidati.insert(0, accenti[parola])

    for candidato in candidati:
        if model.vosk_model_find_word(candidato) >= 0:
            return candidato

    return None

FRASI = {}
frasi_grammatica = []
attivatori = []

for parola in ("victor", "latveria"):
    if parola_modello(parola):
        attivatori.append(parola)
    else:
        print(
            "Parola non presente nel modello:",
            parola,
            flush=True
        )

if not attivatori:
    for parola in ("vittorio", "comando"):
        if parola_modello(parola):
            attivatori.append(parola)

for frase, modo in COMANDI.items():

    parole = [
        parola_modello(p)
        for p in frase.split()
    ]

    if any(p is None for p in parole):
        print(
            "Comando non disponibile nel modello:",
            frase,
            flush=True
        )
        continue

    frase_modello = " ".join(parole)

    if not PROTETTO:
        frasi_grammatica.append(frase_modello)
        FRASI[normalizza(frase_modello)] = modo

    for parola in attivatori:
        completa = parola + " " + frase_modello
        frasi_grammatica.append(completa)
        FRASI[normalizza(completa)] = modo

if not FRASI:
    raise RuntimeError("Nessun comando disponibile")

GRAMMATICA = json.dumps(
    frasi_grammatica + ["[unk]"],
    ensure_ascii=False
)

print("Attivatori disponibili:", attivatori)

# =====================================
# STATO SISTEMA
# =====================================

stato = {
    "modo": "spento",
    "led": False,
    "audio": False,
    "richiesta": None,
    "scadenza": 0,
    "revisione": 0
}

cambio = asyncio.Event()
fine = asyncio.Event()
luci_spente = asyncio.Event()

def imposta_modo(modo):
    stato["modo"] = modo
    stato["revisione"] += 1
    luci_spente.clear()
    cambio.set()

# =====================================
# COMANDI DI SISTEMA
# =====================================

async def esegui(*comando, timeout=15):

    proc = await asyncio.create_subprocess_exec(
        *comando,
        stdout=asyncio.subprocess.PIPE,
        stderr=asyncio.subprocess.STDOUT
    )

    try:
        output, _ = await asyncio.wait_for(
            proc.communicate(),
            timeout=timeout
        )

        return (
            proc.returncode,
            output.decode(errors="replace")
        )

    finally:
        if proc.returncode is None:
            proc.kill()
            await proc.wait()

async def parla(testo):

    print("DOOM:", testo, flush=True)

    if not VOCE_ATTIVA:
        return

    file_audio = (
        HOME / "doom-voice/risposta.wav"
    )

    try:
        codice, _ = await esegui(
            "espeak-ng",
            "-v", "it",
            "-s", "145",
            "-p", "30",
            "-a", "70",
            "-w", str(file_audio),
            testo
        )

        if codice == 0:
            await esegui(
                "paplay",
                "--device=" + SPEAKER,
                str(file_audio),
                timeout=15
            )

    except Exception as e:
        print("Errore voce:", e, flush=True)

# =====================================
# CONTROLLO LED - SOLO VERDE
# =====================================

async def invia(client, frame):

    await asyncio.wait_for(
        client.write(frame),
        timeout=5
    )

async def verde(client, intensita):

    intensita = max(
        0, min(MAX_VERDE, int(intensita))
    )

    # Primo canale = verde reale
    # Secondo e terzo sempre a zero
    await invia(
        client,
        cmd_color(intensita, 0, 0)
    )

def pulsa(t, minimo, massimo, periodo):

    return minimo + (massimo - minimo) * (
        1 - math.cos(
            2 * math.pi * t / periodo
        )
    ) / 2

def intensita_modo(modo, t):

    if modo == "normale":
        return 75

    if modo == "riposo":
        return 20

    if modo == "battaglia":
        return pulsa(t, 30, 100, 0.8)

    if modo == "energia":
        return 15 + 85 * min(t / 0.9, 1)

    if modo == "mistica":
        return pulsa(t, 15, 85, 1.3)

    if modo == "minaccia":
        return pulsa(t, 25, 100, 1.0)

    if modo == "fantasma":
        return pulsa(t, 5, 65, 1.8)

    if modo == "cuore":
        fase = t % 1.4
        return 25 + 65 * math.exp(
            -((fase - 0.35) / 0.22) ** 2
        )

    if modo == "reattore":
        return pulsa(t, 45, 100, 1.6)

    if modo == "attivazione":
        return min(75, 5 + t * 100)

    if modo == "dissolvenza":
        return max(0, 75 * (1 - t / 1.5))

    return 0

async def animazioni(client):

    ultima_revisione = -1
    ultima_intensita = None
    inizio = time.monotonic()

    while not fine.is_set():

        cambio.clear()

        if not client.is_connected:
            raise ConnectionError(
                "Centralina disconnessa"
            )

        modo = stato["modo"]
        revisione = stato["revisione"]

        if revisione != ultima_revisione:

            ultima_revisione = revisione
            ultima_intensita = None
            inizio = time.monotonic()

            if modo == "spento":

                await invia(
                    client, cmd_on_off(False)
                )

                luci_spente.set()

            else:

                await invia(
                    client, cmd_on_off(True)
                )
                await asyncio.sleep(0.15)
                await verde(
                    client,
                    intensita_modo(modo, 0)
                )

        t = time.monotonic() - inizio

        if modo != "spento":

            valore = int(
                intensita_modo(modo, t)
            )

            if valore != ultima_intensita:

                await verde(client, valore)
                ultima_intensita = valore

            if (
                modo == "dissolvenza"
                and t >= 1.5
            ):
                imposta_modo("spento")

        try:
            await asyncio.wait_for(
                cambio.wait(),
                timeout=INTERVALLO
            )
        except asyncio.TimeoutError:
            pass

async def gestisci_led():

    while not fine.is_set():

        client = LotusLampClient(LED)

        try:
            print("Connessione LED...", flush=True)

            await asyncio.wait_for(
                client.connect(),
                timeout=45
            )

            stato["led"] = True

            print("LED CONNESSI", flush=True)

            await animazioni(client)

        except asyncio.CancelledError:
            raise

        except Exception as e:
            print("ERRORE LED:", e, flush=True)

        finally:

            stato["led"] = False

            try:
                if client.is_connected:
                    await invia(
                        client, cmd_on_off(False)
                    )
            except Exception:
                pass

            try:
                await asyncio.wait_for(
                    client.disconnect(),
                    timeout=5
                )
            except Exception:
                pass

        if not fine.is_set():
            print("Riconnessione LED tra 5 secondi")
            await asyncio.sleep(5)

# =====================================
# ARRESTO E RIAVVIO
# =====================================

async def operazione_sistema(operazione):

    await parla(
        "Arresto del sistema"
        if operazione == "arresto"
        else "Riavvio del sistema"
    )

    if stato["led"]:

        if stato["modo"] != "spento":
            imposta_modo("dissolvenza")
        else:
            imposta_modo("spento")

        try:
            await asyncio.wait_for(
                luci_spente.wait(),
                timeout=6
            )
        except asyncio.TimeoutError:
            print("Spegnimento LED non confermato")

    comando = (
        "poweroff"
        if operazione == "arresto"
        else "reboot"
    )

    codice, output = await esegui(
        "sudo", "-n",
        "/usr/bin/systemctl",
        comando
    )

    if codice != 0:
        print(output, flush=True)
        await parla("Operazione non riuscita")

# =====================================
# INTERPRETAZIONE COMANDI
# =====================================

async def comando_vocale(modo):

    if modo == "arresto" or modo == "riavvio":

        await parla(
            "Richiesta ricevuta. "
            "Pronuncia conferma operazione "
            "entro quindici secondi"
        )

        stato["richiesta"] = modo
        stato["scadenza"] = (
            time.monotonic() + 15
        )

        return

    if modo == "conferma":

        richiesta = stato["richiesta"]

        valida = (
            richiesta is not None
            and time.monotonic() < stato["scadenza"]
        )

        stato["richiesta"] = None

        if valida:
            await operazione_sistema(richiesta)
        else:
            await parla(
                "Nessuna operazione da confermare"
            )

        return

    stato["richiesta"] = None

    if modo == "annulla":
        await parla("Operazione annullata")
        return

    if modo == "stato":

        await parla(
            "Sistema operativo. "
            + (
                "Luci connesse."
                if stato["led"]
                else "Luci non disponibili."
            )
        )

        return

    imposta_modo(modo)

    print("MODALITA:", modo, flush=True)

    await parla(
        RISPOSTE.get(modo, "Comando ricevuto")
    )

# =====================================
# RICONNESSIONE AURICOLARI
# =====================================

async def microfono_disponibile():

    codice, risultato = await esegui(
        "pactl", "list", "sources", "short",
        timeout=5
    )

    return codice == 0 and any(
        len(riga.split()) > 1
        and riga.split()[1] == MIC
        for riga in risultato.splitlines()
    )

async def connetti_cuffie():

    if await microfono_disponibile():
        return True

    print("RICERCA AURICOLARI", flush=True)

    try:
        await esegui(
            "bluetoothctl",
            "--timeout", "15",
            "connect", CUFFIE,
            timeout=20
        )
    except asyncio.TimeoutError:
        pass

    for _ in range(10):

        if await microfono_disponibile():
            return True

        await asyncio.sleep(1)

    return False

# =====================================
# RICONOSCIMENTO VOCALE
# =====================================

async def avvia_audio():

    return await asyncio.create_subprocess_exec(
        "parec",
        "--device=" + MIC,
        "--format=s16le",
        "--rate=16000",
        "--channels=1",
        stdout=asyncio.subprocess.PIPE
    )

async def ferma_audio(audio):

    if audio is None:
        return

    if audio.returncode is None:

        try:
            audio.terminate()
        except ProcessLookupError:
            pass

        try:
            await asyncio.wait_for(
                audio.communicate(),
                timeout=3
            )
        except asyncio.TimeoutError:
            audio.kill()
            await audio.communicate()

async def gestisci_audio():

    while not fine.is_set():

        audio = None

        try:

            if not await connetti_cuffie():
                raise ConnectionError(
                    "Auricolari non disponibili"
                )

            rec = KaldiRecognizer(
                model, 16000, GRAMMATICA
            )

            rec.SetWords(True)

            audio = await avvia_audio()

            stato["audio"] = True

            print(
                "MICROFONO ATTIVO",
                flush=True
            )

            ultimo_controllo = time.monotonic()

            while not fine.is_set():

                data = await asyncio.wait_for(
                    audio.stdout.read(4000),
                    timeout=5
                )

                if not data:
                    raise ConnectionError(
                        "Microfono disconnesso"
                    )

                if (
                    time.monotonic()
                    - ultimo_controllo > 10
                ):

                    if not await microfono_disponibile():
                        raise ConnectionError(
                            "Auricolari disconnessi"
                        )

                    ultimo_controllo = (
                        time.monotonic()
                    )

                if not rec.AcceptWaveform(data):
                    continue

                risultato = json.loads(
                    rec.Result()
                )

                testo = risultato.get("text", "")
                parole = risultato.get("result", [])

                if not testo or not parole:
                    continue

                confidenza = sum(
                    p.get("conf", 0)
                    for p in parole
                ) / len(parole)

                print(
                    f"Sentito: {testo} "
                    f"({confidenza:.0%})",
                    flush=True
                )

                frase = normalizza(testo)
                elementi = frase.split()

                attivato = (
                    bool(elementi)
                    and elementi[0] in {
                        "victor", "latveria"
                    }
                    and parole[0].get("conf", 0) >= 0.75
                )

                modo = FRASI.get(frase)
                risposta = None

                if attivato and len(elementi) == 1:
                    risposta = "In attesa di ordini."

                elif (
                    "[unk]" in testo
                    or confidenza < CONFIDENZA_MINIMA
                    or modo is None
                ):
                    if not attivato:
                        continue

                    risposta = (
                        "Comando non riconosciuto. "
                        "Ripetere l'ordine."
                    )

                    print(
                        "VICTOR: comando non compreso",
                        flush=True
                    )

                await ferma_audio(audio)
                audio = None

                if risposta is not None:
                    await parla(risposta)
                else:
                    await comando_vocale(modo)

                if fine.is_set():
                    break

                rec.Reset()
                audio = await avvia_audio()

        except asyncio.CancelledError:
            raise

        except Exception as e:
            print(
                "ERRORE AUDIO:", e,
                flush=True
            )

        finally:
            stato["audio"] = False
            await ferma_audio(audio)

        if not fine.is_set():
            await asyncio.sleep(5)

# =====================================
# AVVIO PRINCIPALE
# =====================================


# =====================================
# LATVERIA LOCAL CONTROL
# =====================================

async def ricevi_comando_api(reader, writer):

    try:
        data = await asyncio.wait_for(
            reader.readline(), timeout=3
        )

        comando = json.loads(data)
        azione = comando.get("action")

        if azione == "status":

            risposta = {
                "ok": True,
                "mode": stato["modo"],
                "led": stato["led"],
                "audio": stato["audio"]
            }

        elif azione == "mode":

            modo = comando.get("mode")

            consentiti = {
                "normale", "spento", "riposo",
                "battaglia", "energia", "mistica",
                "minaccia", "fantasma", "cuore",
                "reattore", "attivazione"
            }

            if modo not in consentiti:
                risposta = {
                    "ok": False,
                    "message": "Modalita non valida"
                }

            else:
                imposta_modo(modo)

                print(
                    "APP ANDROID:", modo,
                    flush=True
                )

                risposta = {
                    "ok": True,
                    "mode": modo,
                    "message": "Modalita richiesta: " + modo
                }

        else:
            risposta = {
                "ok": False,
                "message": "Comando sconosciuto"
            }

        writer.write(
            (json.dumps(risposta) + "\n").encode()
        )

        await writer.drain()

    except Exception as e:
        print("Errore API locale:", e, flush=True)

    finally:
        writer.close()

        try:
            await writer.wait_closed()
        except Exception:
            pass

async def gestisci_api_locale():

    percorso = HOME / "doom-voice/control.sock"

    percorso.unlink(missing_ok=True)

    server = await asyncio.start_unix_server(
        ricevi_comando_api,
        path=str(percorso)
    )

    percorso.chmod(0o600)

    print("LATVERIA LOCAL API ONLINE", flush=True)

    try:
        async with server:
            await server.serve_forever()

    finally:
        server.close()
        await server.wait_closed()
        percorso.unlink(missing_ok=True)

async def main():

    loop = asyncio.get_running_loop()

    for sig in (signal.SIGTERM, signal.SIGINT):
        loop.add_signal_handler(sig, fine.set)

    print("============================")
    print(" DOOM V5 - LATVERIA SYSTEM")
    print(" GREEN ENERGY ONLINE")
    print(
        " MODALITA:",
        "PROTETTA" if PROTETTO else "LIBERA"
    )
    print("============================", flush=True)

    tasks = [
        asyncio.create_task(gestisci_led()),
        asyncio.create_task(gestisci_audio()),
        asyncio.create_task(gestisci_api_locale())
    ]

    try:
        await fine.wait()

    finally:

        for task in tasks:
            task.cancel()

        await asyncio.gather(
            *tasks,
            return_exceptions=True
        )

        print("DOOM OFFLINE", flush=True)

if __name__ == "__main__":
    asyncio.run(main())
