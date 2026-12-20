# Audio Bluetooth con PipeWire
sudo apt install -y pipewire pipewire-pulse wireplumber libspa-0.2-bluetooth pulseaudio-utils

# Associa gli auricolari (in modalità associazione, Bluetooth del telefono spento)
bluetoothctl
#   agent on
#   default-agent
#   scan on        ... aspetta il nome degli auricolari ...
#   scan off
#   pair XX:XX:XX:XX:XX:XX
#   trust XX:XX:XX:XX:XX:XX
#   connect XX:XX:XX:XX:XX:XX
#   exit

# Verifica: deve comparire una riga bluez_input.XX:XX:...
pactl list cards short
pactl list sources short

# Registrazione di prova (CTRL+C per fermare) e riascolto
MIC='bluez_input.XX:XX:XX:XX:XX:XX'
parecord --device="$MIC" --file-format=wav --rate=16000 --channels=1 ~/test_voce.wav
paplay --device=bluez_output.XX_XX_XX_XX_XX_XX.1 ~/test_voce.wav

# Audio attivo anche senza sessione grafica (necessario per il servizio)
sudo loginctl enable-linger $USER
systemctl --user start pipewire pipewire-pulse wireplumber
