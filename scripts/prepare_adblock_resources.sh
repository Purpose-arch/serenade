#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT_DIR="${ROOT_DIR}/core-adblock/src/main/assets/adblock"
OUT_RESOURCES="${OUT_DIR}/resources.json"
SHIP_MSG="add resources.json, document-start cosmetic injection, and websocket/webrtc hardening"
DO_SHIP=0
INPUT_PATH=""

usage() {
  cat <<'EOF'
Usage:
  ./scripts/prepare_adblock_resources.sh <path-to-resources.json-or-adblock-resources-dir> [--ship]

Examples:
  # Use an already-built resources.json file:
  ./scripts/prepare_adblock_resources.sh ~/Downloads/resources.json --ship

  # Assemble resources.json from a local clone of adblock-resources (metadata.json + resources/):
  ./scripts/prepare_adblock_resources.sh ~/Downloads/adblock-resources --ship

Without --ship, the script validates and installs resources.json without pushing a release.
EOF
}

for arg in "$@"; do
  case "$arg" in
    --ship)
      DO_SHIP=1
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      if [[ -z "$INPUT_PATH" ]]; then
        INPUT_PATH="$arg"
      else
        echo "ERROR: unexpected argument: $arg" >&2
        usage
        exit 1
      fi
      ;;
  esac
done

if [[ -z "$INPUT_PATH" ]]; then
  usage
  exit 1
fi

if [[ ! -e "$INPUT_PATH" ]]; then
  echo "ERROR: input path does not exist: $INPUT_PATH" >&2
  exit 1
fi

mkdir -p "$OUT_DIR"

python3 - "$INPUT_PATH" "$OUT_RESOURCES" <<'PY'
import base64
import json
import sys
from pathlib import Path

src = Path(sys.argv[1]).expanduser().resolve()
dst = Path(sys.argv[2]).resolve()
min_bytes = 10 * 1024

if src.is_dir():
    meta_path = src / "metadata.json"
    res_root = src / "resources"
    if not meta_path.is_file() or not res_root.is_dir():
        print(f"ERROR: {src} must contain metadata.json and resources/", file=sys.stderr)
        sys.exit(1)

    metadata = json.loads(meta_path.read_text(encoding="utf-8"))
    if not isinstance(metadata, list) or not metadata:
        print("ERROR: metadata.json must be a non-empty JSON array", file=sys.stderr)
        sys.exit(1)

    assembled = []
    for entry in metadata:
        item = dict(entry)
        rel_path = str(item.pop("resourcePath", "")).lstrip("/")
        if rel_path:
            asset_file = res_root / rel_path
            if not asset_file.is_file():
                print(f"ERROR: missing resource file: {asset_file}", file=sys.stderr)
                sys.exit(1)
            item["content"] = base64.b64encode(asset_file.read_bytes()).decode("ascii")
        assembled.append(item)

    encoded = json.dumps(assembled, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
else:
    encoded = src.read_bytes()
    assembled = json.loads(encoded.decode("utf-8"))
    if not isinstance(assembled, list) or not assembled:
        print(f"ERROR: {src} must be a non-empty JSON array", file=sys.stderr)
        sys.exit(1)

if len(encoded) < min_bytes:
    print(f"ERROR: resources.json too small ({len(encoded)} bytes < {min_bytes})", file=sys.stderr)
    sys.exit(1)

missing_content = [i for i, e in enumerate(assembled) if not isinstance(e, dict) or not e.get("name") or not e.get("content")]
if missing_content:
    print(f"ERROR: {len(missing_content)} entries are missing 'name' or 'content'", file=sys.stderr)
    sys.exit(1)

tmp = dst.with_suffix(".json.tmp")
tmp.write_bytes(encoded)
tmp.replace(dst)
print(f"OK: installed {dst} ({len(encoded):,} bytes, {len(assembled)} entries)")
PY

echo "Checking Python helper scripts..."
python3 -m py_compile "${ROOT_DIR}/scripts/bundle_adblock_filters.py" "${ROOT_DIR}/scripts/verify_apk_adblock.py"

echo "Checking Kotlin 800-line file limit..."
BAD="$(find "$ROOT_DIR" -name '*.kt' -not -path '*/build/*' -not -path "${ROOT_DIR}/.ref/*" -exec wc -l {} + | awk '$1 >= 800 && $2 != "total" {print}')"
if [[ -n "$BAD" ]]; then
  echo "ERROR: Kotlin files >= 800 lines found:" >&2
  echo "$BAD" >&2
  exit 1
fi
echo "OK: all Kotlin files are under 800 lines."

if [[ "$DO_SHIP" -eq 1 ]]; then
  echo "Launching ./ship.sh beta..."
  cd "$ROOT_DIR"
  ./ship.sh beta "$SHIP_MSG"
else
  echo
  echo "Done. Next step to build & release beta:"
  echo "  ./ship.sh beta \"${SHIP_MSG}\""
fi
