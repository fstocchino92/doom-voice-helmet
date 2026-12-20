# Sblocca e accendi il Bluetooth
sudo rfkill unblock bluetooth
sudo systemctl enable --now bluetooth
bluetoothctl power on

# Cerca la centralina (alimentata, con l'app LotusLamp X chiusa sul telefono)
bluetoothctl --timeout 30 scan le
bluetoothctl devices          # cerca un nome come ELK-... e annota l'indirizzo

# Libreria LotusLampX
sudo apt install -y git python3-pip python3-venv
cd ~ && git clone https://github.com/l0lsec/LotusLampX.git
cd ~/LotusLampX/cli
python3 -m venv .venv
source .venv/bin/activate
pip install -r ../requirements.txt     # il file è nella cartella principale, non in cli/

# Prove (senza -e: la centralina usa il protocollo non cifrato)
LED=AA:BB:CC:DD:EE:FF
python main.py -d $LED off
python main.py -d $LED on
python main.py -d $LED color 0 255 0
python main.py -d $LED brightness 30
python main.py -d $LED debug          # diagnostica se qualcosa non risponde
# Attenzione: sulla centralina usata l'ordine dei colori era diverso,
# "color 255 0 0" accendeva il verde. Prova i tre canali uno alla volta.
