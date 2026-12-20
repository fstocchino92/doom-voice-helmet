import json
import socket
import secrets
import subprocess
import hmac
import os
import threading
import time

from pathlib import Path
from http.server import BaseHTTPRequestHandler, HTTPServer

HOME = Path.home()
BASE = HOME / "doom-voice"

PORT = 8765
TOKEN_FILE = BASE / "latveria.key"
SOCKET_FILE = BASE / "control.sock"

os.umask(0o077)

if not TOKEN_FILE.exists():
    TOKEN_FILE.write_text(
        secrets.token_hex(16)
    )

TOKEN_FILE.chmod(0o600)
TOKEN = TOKEN_FILE.read_text().strip()

MODES = {
    "normale", "spento", "riposo",
    "battaglia", "energia", "mistica",
    "minaccia", "fantasma", "cuore",
    "reattore", "attivazione"
}

def run(*args, timeout=5):

    result = subprocess.run(
        args,
        capture_output=True,
        text=True,
        timeout=timeout
    )

    return result.returncode, result.stdout.strip()

def doom_request(action, **kwargs):

    payload = {
        "action": action,
        **kwargs
    }

    with socket.socket(
        socket.AF_UNIX,
        socket.SOCK_STREAM
    ) as client:

        client.settimeout(3)
        client.connect(str(SOCKET_FILE))

        client.sendall(
            (json.dumps(payload) + "\n").encode()
        )

        with client.makefile("rb") as stream:
            return json.loads(
                stream.readline(8192)
            )

def temperature():

    try:
        raw = Path(
            "/sys/class/thermal/thermal_zone0/temp"
        ).read_text()

        return f"{int(raw) / 1000:.1f} C"

    except Exception:
        return "--"

def memory():

    try:
        values = {}

        for line in Path("/proc/meminfo").read_text().splitlines():

            name, value = line.split(":", 1)
            values[name] = int(value.split()[0])

        total = values["MemTotal"]
        available = values["MemAvailable"]

        percent = round(
            100 * (total - available) / total
        )

        return f"{percent}%"

    except Exception:
        return "--"

def power_status():

    try:
        code, output = run(
            "vcgencmd", "get_throttled"
        )

        if code != 0:
            return "--"

        value = int(
            output.split("=")[1], 16
        )

        if value & 1:
            return "LOW"

        if value & 0x10000:
            return "WARN"

        if value:
            return "CHECK"

        return "OK"

    except Exception:
        return "--"

def system_status():

    _, service = run(
        "systemctl", "--user",
        "is-active", "doom.service"
    )

    status = {
        "service": service.upper(),
        "temperature": temperature(),
        "ram": memory(),
        "power": power_status(),
        "led": None,
        "audio": None,
        "mode": "unknown"
    }

    try:
        doom = doom_request("status")

        status.update({
            "led": doom.get("led"),
            "audio": doom.get("audio"),
            "mode": doom.get("mode")
        })

        status["message"] = (
            "DOOM operativo - "
            + str(status["mode"])
        )

    except Exception:
        status["message"] = (
            "Victor non risponde"
        )

    return status

def power_action(action):

    time.sleep(1)

    try:
        doom_request("mode", mode="spento")
        time.sleep(0.5)
    except Exception:
        pass

    try:
        result = subprocess.run(
            [
                "sudo", "-n",
                "/usr/bin/systemctl",
                action
            ],
            timeout=10,
            capture_output=True,
            text=True
        )

        if result.returncode != 0:
            print(
                "Errore alimentazione:",
                result.stderr,
                flush=True
            )

    except Exception as e:
        print("Errore:", e, flush=True)

class Handler(BaseHTTPRequestHandler):

    def setup(self):
        super().setup()
        self.connection.settimeout(5)

    def send_json(self, data, status=200):

        body = json.dumps(
            data,
            ensure_ascii=False
        ).encode()

        self.send_response(status)

        self.send_header(
            "Content-Type",
            "application/json; charset=utf-8"
        )

        self.send_header(
            "Content-Length", str(len(body))
        )

        self.send_header(
            "Cache-Control", "no-store"
        )

        self.end_headers()
        self.wfile.write(body)

    def authorized(self):

        received = self.headers.get(
            "Authorization", ""
        )

        valid = hmac.compare_digest(
            received,
            "Bearer " + TOKEN
        )

        if not valid:
            self.send_json({
                "message": "Accesso negato"
            }, 401)

        return valid

    def do_GET(self):

        if not self.authorized():
            return

        try:

            if self.path == "/status":

                self.send_json(system_status())

            elif self.path == "/logs":

                _, logs = run(
                    "journalctl",
                    "--user",
                    "-u", "doom.service",
                    "-n", "60",
                    "--no-pager",
                    "-o", "cat"
                )

                self.send_json({
                    "logs": logs,
                    "message": "Registro ricevuto"
                })

            else:
                self.send_json({
                    "message": "Percorso sconosciuto"
                }, 404)

        except Exception as e:

            self.send_json({
                "message": str(e)
            }, 503)

    def do_POST(self):

        if not self.authorized():
            return

        try:

            if self.path.startswith("/mode/"):

                mode = self.path.split("/")[-1]

                if mode not in MODES:

                    self.send_json({
                        "message": "Modalita non valida"
                    }, 400)

                    return

                result = doom_request(
                    "mode",
                    mode=mode
                )

                self.send_json(
                    result,
                    200 if result.get("ok") else 400
                )

            elif self.path == "/restart":

                code, _ = run(
                    "systemctl",
                    "--user",
                    "--no-block",
                    "restart",
                    "doom.service"
                )

                self.send_json({
                    "message":
                        "Riavvio Victor richiesto"
                        if code == 0
                        else "Riavvio non riuscito"
                }, 202 if code == 0 else 503)

            elif self.path in (
                "/reboot", "/poweroff"
            ):

                action = self.path[1:]

                self.send_json({
                    "message":
                        "Operazione richiesta: " + action
                }, 202)

                threading.Thread(
                    target=power_action,
                    args=(action,),
                    daemon=True
                ).start()

            else:

                self.send_json({
                    "message": "Comando sconosciuto"
                }, 404)

        except Exception as e:

            self.send_json({
                "message": str(e)
            }, 503)

if __name__ == "__main__":

    server = HTTPServer(
        ("0.0.0.0", PORT),
        Handler
    )

    print("============================")
    print(" LATVERIA API 1.0")
    print(" PORTA:", PORT)
    print(" AUTHENTICATION ENABLED")
    print(" SYSTEM ONLINE")
    print("============================", flush=True)

    server.serve_forever()
