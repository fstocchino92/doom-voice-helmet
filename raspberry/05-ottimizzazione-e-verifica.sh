# Niente desktop: più RAM per Vosk (il Pi 3 A+ ha 512 MB)
sudo systemctl set-default multi-user.target
sudo reboot

# Dopo il riavvio: memoria e alimentazione
free -h
vcgencmd get_throttled        # ideale: throttled=0x0

# Log persistenti, per capire la causa di eventuali riavvii improvvisi
sudo mkdir -p /var/log/journal
sudo systemd-tmpfiles --create --prefix /var/log/journal
sudo mkdir -p /etc/systemd/journald.conf.d
printf '[Journal]\nStorage=persistent\nSystemMaxUse=50M\n' | sudo tee /etc/systemd/journald.conf.d/persistent.conf
sudo systemctl restart systemd-journald

# Dopo un riavvio anomalo: errori del boot precedente
sudo journalctl -b -1 -p err --no-pager
sudo journalctl -b -1 -k --no-pager | grep -Ei 'oom|out of memory|killed process|voltage|watchdog|panic'
