#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT
kotlinc \
  "$ROOT/app/src/main/java/ir/nexa/messenger/security/PeerSessionCrypto.kt" \
  "$ROOT/app/src/main/java/ir/nexa/messenger/transport/protocol/FrameCodec.kt" \
  "$ROOT/tools/backend_smoke.kt" \
  -include-runtime -d "$TMP_DIR/nexa-backend-smoke.jar"
java -jar "$TMP_DIR/nexa-backend-smoke.jar"
