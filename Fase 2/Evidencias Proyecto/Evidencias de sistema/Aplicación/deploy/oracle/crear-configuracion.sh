#!/usr/bin/env bash
# Crea /opt/furgonapp/furgonapp.env con secretos aleatorios y la clave de respaldos.
# Uso (una sola vez, después de instalar-servidor.sh):  bash crear-configuracion.sh [DOMINIO]
#   Sin DOMINIO usa la IP pública con sslip.io (p. ej. 140-84-10-20.sslip.io).
set -euo pipefail
CARPETA="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DESTINO=/opt/furgonapp/furgonapp.env
[ -f "$DESTINO" ] && { echo "Ya existe $DESTINO. No lo sobrescribo." >&2; exit 1; }

DOMINIO="${1:-}"
if [ -z "$DOMINIO" ]; then
  IP="$(curl -fsS -4 -m 10 https://ifconfig.me || true)"
  [ -n "$IP" ] || read -r -p "Escribe la IP pública del servidor: " IP
  DOMINIO="${IP//./-}.sslip.io"
fi
DOMINIO="${DOMINIO#https://}"; DOMINIO="${DOMINIO%/}"
CLAVE_AGE="$(mktemp)"; trap 'shred -u "$CLAVE_AGE" 2>/dev/null || true' EXIT
rm -f "$CLAVE_AGE"; age-keygen -o "$CLAVE_AGE" 2>/dev/null
PUBLICA="$(age-keygen -y "$CLAVE_AGE")"

umask 077
sed -e "s|^DOMINIO=.*|DOMINIO=$DOMINIO|" \
    -e "s|^DATABASE_PASSWORD=.*|DATABASE_PASSWORD=$(openssl rand -hex 24)|" \
    -e "s|^JWT_SECRET=.*|JWT_SECRET=$(openssl rand -base64 48 | tr -d '\n')|" \
    -e "s|^RESPALDO_CLAVE_PUBLICA=.*|RESPALDO_CLAVE_PUBLICA=$PUBLICA|" \
    "$CARPETA/furgonapp.env.ejemplo" > "$DESTINO"
chmod 600 "$DESTINO"

cat <<MSG

Configuración creada en $DESTINO
Dirección de la página: https://$DOMINIO

=====================================================================
 GUARDA ESTA CLAVE FUERA DEL SERVIDOR (gestor de contraseñas o
 pendrive). No se vuelve a mostrar.
=====================================================================
Clave privada de respaldos (sin ella NO se pueden abrir los respaldos):
$(grep AGE-SECRET-KEY "$CLAVE_AGE")
=====================================================================

Cuentas de prueba (contraseña 123): admin@test.com, apoderado@test.com,
furgonista@test.com y colegio@test.com

Siguiente paso:  bash actualizar.sh
MSG
