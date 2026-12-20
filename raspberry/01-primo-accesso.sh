# Dal Mac
ping -c 4 doom.local
ssh NOMEUTENTE@doom.local
# Se doom.local non risponde, cerca l'IP del Raspberry:  arp -a   poi  ssh NOMEUTENTE@IP

# Sul Raspberry
sudo whoami          # deve rispondere: root
sudo apt update
bluetoothctl show    # controlla che esista il Controller Bluetooth
