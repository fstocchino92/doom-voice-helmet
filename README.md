# LATVERIA CONTROL — Victor, the Doctor Doom helmet that obeys your voice

<p align="center">
  <img src="docs/victor.jpg" alt="Victor: the Marvel Legends Doctor Doom helmet with green hood and glowing LED eyes" width="420">
</p>

I took the **Marvel Legends Doctor Doom Premium Roleplay Helmet** and gave it glowing green LED eyes that light up, pulse and switch animations on a voice command: *"Victor, attacco"* (attack), *"Victor, cinema"*, *"Victor, spegni"* (turn off).

Everything runs **offline**: speech recognition happens on the phone, with no cloud and no internet connection.

📖 **The full step-by-step article (in Italian):** _(link coming soon)_

<p align="center">
  <img src="docs/interfaccia.png" alt="The LATVERIA Doom Control app: animated eyes, brightness, 12 modes and Victor listening" width="300">
</p>

---

## How the project is built

The project had two lives, and this repository contains both.

| | Part 1 · with a Raspberry Pi | Part 2 · phone only |
|---|---|---|
| Brain | Raspberry Pi 3 A+ hidden inside the helmet | Android app |
| Voice | Vosk (Python) + Bluetooth earbuds | Vosk Android + Bluetooth earbuds |
| Lights | BLE LED strip via [LotusLampX](https://github.com/l0lsec/LotusLampX) | BLE LED strip, protocol written in Kotlin |
| Folder | [`raspberry/`](raspberry) | [`androidApp/`](androidApp) |

```
.
├── androidApp/          Android app (current version, no Raspberry Pi)
├── shared/  iosApp/     Kotlin Multiplatform scaffolding (iOS not used yet)
├── raspberry/           Part 1: setup scripts, systemd service,
│   │                    Python code and the first "remote control" app
│   ├── 00…09-*.sh       setup steps, in order
│   ├── doom-voice/      doom_v5.py (voice assistant), local API
│   ├── config/          systemd and Avahi services
│   └── app-v1-telecomando/
├── scripts/             Utilities (voice model download)
├── docs/                Images for this README (helmet photo, app UI)
├── PROTOCOL.md          The LED strip's Bluetooth protocol
└── ROADMAP.md           What's missing and future ideas
```

File names, comments and the voice commands are in Italian: the assistant understands Italian only.

## Android app (Part 2)

**What it does**
- connects to the LED strip over Bluetooth Low Energy and reconnects automatically if the link drops;
- stays connected with the screen off, thanks to a foreground service;
- 12 eye animations with adjustable brightness;
- **Victor**, the voice assistant: wake word "Victor" and spoken replies.

**Building it**

You need Android Studio (or JDK 17 + the Android SDK).

```bash
./scripts/scarica-modello-vosk.sh        # downloads the Italian voice model (~50 MB)
./gradlew :androidApp:assembleDebug
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
```

The voice model is not in the repository because it is too large: the script puts it in `androidApp/src/main/assets/`.

**Light compatibility**

The protocol is the one used by strips controlled with the *Lotus Lamp X* app: service `FFF0`, characteristic `FFF3`, 9-byte packets `7E … EF`. Other models may use different commands: see [`PROTOCOL.md`](PROTOCOL.md).

## Raspberry Pi (Part 1)

Run the scripts in [`raspberry/`](raspberry) in order, from `00` to `09`.

Before using them, replace the placeholders with your own devices:
- `AA:BB:CC:DD:EE:FF` → LED controller
- `11:22:33:44:55:66` → earbuds

## Credits

- [Vosk](https://alphacephei.com/vosk/): offline speech recognition, model `vosk-model-small-it-0.22`
- [LotusLampX](https://github.com/l0lsec/LotusLampX): the starting point for understanding the lights' protocol
- Code written with help from ChatGPT, Codex and Claude

## License and notes

Code released under the [MIT](LICENSE) license.

Hobby project, **not affiliated** with Marvel, Hasbro or Disney. Doctor Doom and Marvel Legends are trademarks of their respective owners.
