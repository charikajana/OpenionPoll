#!/usr/bin/env bash
# Dynamically configures Tomcat setenv.sh on GCE (dev1) using GCE Metadata & Internal DNS
# so IP changes after VM recreate do not break WAHA_BASE_URL or APP_BASE_URL.
set -euo pipefail

TOMCAT_BIN="${TOMCAT_BIN:-/opt/tomcat/bin}"
WAHA_VM_NAME="${WAHA_VM_NAME:-nginx-nexus-vm}"
WAHA_API_KEY="${WAHA_API_KEY:-}"

META="http://metadata.google.internal/computeMetadata/v1"
HDR="Metadata-Flavor: Google"

PROJECT_ID=$(curl -sf -H "$HDR" "$META/project/project-id")
ZONE_PATH=$(curl -sf -H "$HDR" "$META/instance/zone")
ZONE="${ZONE_PATH##*/}"
EXTERNAL_IP=$(curl -sf -H "$HDR" "$META/instance/network-interfaces/0/access-configs/0/external-ip" || echo "localhost")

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
echo "  APP_BASE_URL=${APP_URL}"
