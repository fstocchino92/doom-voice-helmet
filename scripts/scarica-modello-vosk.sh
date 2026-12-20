#!/usr/bin/env bash
# Scarica il modello vocale italiano di Vosk dentro gli asset dell'app.
# Si può lanciare da qualunque cartella.
set -euo pipefail

cd "$(dirname "$0")/.."
MODEL=vosk-model-small-it-0.22
DEST=androidApp/src/main/assets

if [ -d "$DEST/$MODEL" ]; then
  echo "Il modello è già presente in $DEST/$MODEL"
  exit 0
fi

mkdir -p "$DEST"
TMP=$(mktemp -d)
curl -fL "https://alphacephei.com/vosk/models/$MODEL.zip" -o "$TMP/model.zip"
unzip -q "$TMP/model.zip" -d "$DEST/"
uuidgen > "$DEST/$MODEL/uuid"
rm -rf "$TMP"
echo "Modello pronto in $DEST/$MODEL"
