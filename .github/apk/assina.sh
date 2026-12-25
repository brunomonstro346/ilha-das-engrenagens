#!/bin/bash
# assina a lista com a mesma chave do APK: assina.sh <lista> <saída> <keystore> <arquivo da senha>
set -euo pipefail
umask 077; K=$(mktemp); trap 'rm -f "$K"' EXIT
openssl pkcs12 -in "$3" -nocerts -nodes -passin "file:$4" -out "$K" 2>/dev/null
S=$(openssl dgst -sha256 -sign "$K" "$1" | od -An -v -tx1 | tr -d ' \n')
{ echo "assina $S"; cat "$1"; } > "$2"
