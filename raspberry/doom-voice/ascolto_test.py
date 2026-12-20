import subprocess
import json
from vosk import Model, KaldiRecognizer, SetLogLevel

SetLogLevel(-1)

model = Model("/home/NOMEUTENTE/doom-voice/vosk-model-small-it-0.22")
rec = KaldiRecognizer(model, 16000)

audio = subprocess.Popen([
    "parec",
    "--device=bluez_input.11:22:33:44:55:66",
    "--format=s16le",
    "--rate=16000",
    "--channels=1"
], stdout=subprocess.PIPE)

print("DOOM ONLINE - Ti ascolto...", flush=True)

try:
    while True:
        data = audio.stdout.read(4000)
        if not data:
            break

        if rec.AcceptWaveform(data):
            testo = json.loads(rec.Result()).get("text", "")
            if testo:
                print("Ho sentito:", testo, flush=True)

except KeyboardInterrupt:
    print("\nAscolto terminato.")

finally:
    audio.terminate()
    audio.wait()
