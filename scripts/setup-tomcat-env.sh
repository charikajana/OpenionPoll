#!/usr/bin/env bash
# Dynamically configures Tomcat setenv.sh on GCE (dev1) using GCE Metadata, Internal DNS,
# and optionally OpenTofu state (TF_STATE_BUCKET) so IP and WAHA_API_KEY changes are automatic.
set -euo pipefail

TOMCAT_BIN="${TOMCAT_BIN:-/opt/tomcat/bin}"
WAHA_VM_NAME="${WAHA_VM_NAME:-nginx-nexus-vm}"
WAHA_API_KEY="${WAHA_API_KEY:-}"
TF_STATE_BUCKET="${TF_STATE_BUCKET:-}"
TF_STATE_PATH="${TF_STATE_PATH:-default.tfstate}"

META="http://metadata.google.internal/computeMetadata/v1"
HDR="Metadata-Flavor: Google"

PROJECT_ID=$(curl -sf -H "$HDR" "$META/project/project-id")
ZONE_PATH=$(curl -sf -H "$HDR" "$META/instance/zone")
ZONE="${ZONE_PATH##*/}"
EXTERNAL_IP=$(curl -sf -H "$HDR" "$META/instance/network-interfaces/0/access-configs/0/external-ip" || echo "localhost")

# If WAHA_API_KEY is not provided, try reading waha_api_key from OpenTofu GCS state
if [ -z "$WAHA_API_KEY" ] && [ -n "$TF_STATE_BUCKET" ]; then
  if command -v gcloud >/dev/null 2>&1 && command -v python3 >/dev/null 2>&1; then
    WAHA_API_KEY=$(gcloud storage cat "gs://${TF_STATE_BUCKET}/${TF_STATE_PATH}" 2>/dev/null \
      | python3 -c "import sys,json; d=json.load(sys.stdin); print(d.get('outputs',{}).get('waha_api_key',{}).get('value',''))" || true)
  fi
fi

WAHA_URL="http://${WAHA_VM_NAME}.${ZONE}.c.${PROJECT_ID}.internal:3000"
APP_URL="http://${EXTERNAL_IP}:8080"

mkdir -p "$TOMCAT_BIN"
cat <<EOF > "${TOMCAT_BIN}/setenv.sh"
export WAHA_BASE_URL="${WAHA_URL}"
export WAHA_API_KEY="${WAHA_API_KEY}"
export APP_BASE_URL="${APP_URL}"
EOF
chmod +x "${TOMCAT_BIN}/setenv.sh"

echo "Configured ${TOMCAT_BIN}/setenv.sh:"
echo "  WAHA_BASE_URL=${WAHA_URL}"
echo "  WAHA_API_KEY=$([ -n "$WAHA_API_KEY" ] && echo '***set***' || echo '<empty>')"
echo "  APP_BASE_URL=${APP_URL}"
