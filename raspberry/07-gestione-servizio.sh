# Stato e log in tempo reale (CTRL+C esce dai log, non ferma DOOM)
systemctl --user status doom.service --no-pager
journalctl --user -u doom.service -f -o cat

# Riavviare / fermare / disattivare
systemctl --user restart doom.service
systemctl --user stop doom.service
systemctl --user disable --now doom.service

# "DOOM E' GIA ATTIVO!": un'altra istanza tiene il blocco.
# Non lanciare lo script a mano mentre il servizio è attivo.
systemctl --user stop doom.service
systemctl --user reset-failed doom.service
pkill -TERM -f 'python.*doom_v[0-9].*\.py'
sleep 5
pgrep -af 'doom.*\.py|parec'                    # non deve restituire nulla
flock -n ~/doom-voice/doom.lock -c 'echo libero'
systemctl --user start doom.service

# Controlli auricolari e audio
bluetoothctl info XX:XX:XX:XX:XX:XX
pactl list sources short
systemctl --user status pipewire pipewire-pulse wireplumber --no-pager
