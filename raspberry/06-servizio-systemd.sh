# 0. Prima prova manuale
sudo apt install -y espeak-ng
source ~/LotusLampX/cli/.venv/bin/activate
python3 -m py_compile ~/doom-voice/doom_v5.py
python ~/doom-voice/doom_v5.py --protetto      # CTRL+C per fermarlo

# 1. Arresto e riavvio vocali: autorizza SOLO questi due comandi
printf '%s\n' "$USER ALL=(root) NOPASSWD: /usr/bin/systemctl poweroff, /usr/bin/systemctl reboot" | sudo tee /etc/sudoers.d/doom-power
sudo chmod 440 /etc/sudoers.d/doom-power
sudo visudo -cf /etc/sudoers.d/doom-power

# 2. Servizio utente con avvio automatico
sudo loginctl enable-linger $USER
mkdir -p ~/.config/systemd/user/doom.service.d
cp config/doom.service ~/.config/systemd/user/doom.service
cp config/recovery.conf ~/.config/systemd/user/doom.service.d/recovery.conf
systemctl --user daemon-reload
systemctl --user enable --now doom.service
