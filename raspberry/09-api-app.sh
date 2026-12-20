# Annuncio automatico sulla rete (l'app trova il Raspberry senza IP)
sudo apt install -y avahi-daemon avahi-utils
sudo systemctl enable --now avahi-daemon
sudo cp config/avahi-latveria.service /etc/avahi/services/latveria.service
sudo systemctl restart avahi-daemon
avahi-browse -rt _latveria._tcp

# Server API per l'app (porta 8765), servizio separato da DOOM
cp config/latveria.service ~/.config/systemd/user/latveria.service
systemctl --user daemon-reload
systemctl --user enable --now latveria.service
systemctl --user status latveria.service --no-pager
ss -ltn | grep ':8765'

# Codice di accesso per l'app (non condividerlo)
cat ~/doom-voice/latveria.key

# Prove
curl -s -H "Authorization: Bearer $(cat ~/doom-voice/latveria.key)" http://127.0.0.1:8765/status | python3 -m json.tool
curl -s -X POST -H "Authorization: Bearer $(cat ~/doom-voice/latveria.key)" http://127.0.0.1:8765/mode/normale
curl -s -X POST -H "Authorization: Bearer $(cat ~/doom-voice/latveria.key)" http://127.0.0.1:8765/mode/spento
# Solo su reti private: HTTP con autenticazione ma senza cifratura.
