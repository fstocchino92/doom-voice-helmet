# Configura PRIMA la rete di riserva, altrimenti rischi di perdere l'accesso SSH.
# Hotspot del telefono: "Estendi compatibilità" attivo, WPA2, rete non nascosta.
sudo nmcli device wifi rescan
nmcli -f SSID,CHAN,FREQ,SIGNAL,SECURITY device wifi list
sudo nmcli --ask device wifi connect "NOME_HOTSPOT" ifname wlan0

# Priorità: casa 100, hotspot 50
nmcli -f NAME,AUTOCONNECT,AUTOCONNECT-PRIORITY connection show
sudo nmcli connection modify "NOME_RETE_CASA" connection.autoconnect yes connection.autoconnect-priority 100
sudo nmcli connection modify "NOME_HOTSPOT" connection.autoconnect yes connection.autoconnect-priority 50

# Se doom.local non risponde: dal Mac  arp -a  e  dns-sd -B _ssh._tcp local.
