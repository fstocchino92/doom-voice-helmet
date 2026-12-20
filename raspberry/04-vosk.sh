cd ~/LotusLampX/cli && source .venv/bin/activate
pip install vosk
python -c "import vosk; print('Vosk OK')"

mkdir -p ~/doom-voice && cd ~/doom-voice
wget https://alphacephei.com/vosk/models/vosk-model-small-it-0.22.zip
unzip vosk-model-small-it-0.22.zip
python -c "from vosk import Model; Model('$HOME/doom-voice/vosk-model-small-it-0.22'); print('MODELLO CARICATO')"

# Test di ascolto: stampa ciò che sente (modifica MIC in ascolto_test.py)
python ~/doom-voice/ascolto_test.py
# Nota: "Doom" veniva capito come "donna" o "duma": per questo la parola
# di attivazione è diventata "Victor".
