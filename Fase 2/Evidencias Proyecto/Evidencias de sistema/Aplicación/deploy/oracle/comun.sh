#!/usr/bin/env bash
# Funciones compartidas por los scripts de esta carpeta.
set -euo pipefail
CARPETA="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BASE=/opt/furgonapp
ENV_FILE="${FURGONAPP_ENV:-$BASE/furgonapp.env}"

[ -f "$ENV_FILE" ] || { echo "No existe $ENV_FILE. Copia furgonapp.env.ejemplo y complétalo." >&2; exit 1; }
set -a; . "$ENV_FILE"; set +a

dc() { docker compose --env-file "$ENV_FILE" -f "$CARPETA/docker-compose.yml" "$@"; }
psql_base() { dc exec -T postgres psql -v ON_ERROR_STOP=1 -U furgonapp -d "${1:-furgonapp}" "${@:2}"; }
# Deja listo el destino "oci:" de rclone (Object Storage) con las claves de furgonapp.env.
configurar_rclone() {
  export RCLONE_CONFIG_OCI_TYPE=s3 RCLONE_CONFIG_OCI_PROVIDER=Other \
    RCLONE_CONFIG_OCI_ENDPOINT="$OCI_S3_ENDPOINT" RCLONE_CONFIG_OCI_REGION="${OCI_REGION:-sa-santiago-1}" \
    RCLONE_CONFIG_OCI_ACCESS_KEY_ID="$OCI_ACCESS_KEY" RCLONE_CONFIG_OCI_SECRET_ACCESS_KEY="$OCI_SECRET_KEY" \
    RCLONE_CONFIG_OCI_FORCE_PATH_STYLE=true
}
