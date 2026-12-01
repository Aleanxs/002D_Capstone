#!/usr/bin/env bash
# Programa las tareas automáticas del servidor (cron del usuario actual).
#   03:30 todos los días  -> respaldo cifrado
#   domingo 04:30         -> limpieza de imágenes Docker antiguas
# Uso:  bash programar-tareas.sh   (se puede repetir; no duplica las líneas)
set -euo pipefail
CARPETA="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TAREAS="30 3 * * * bash \"$CARPETA/respaldo.sh\"
30 4 * * 0 docker image prune -af --filter until=168h >/dev/null 2>&1"
( crontab -l 2>/dev/null | grep -v -F "$CARPETA/respaldo.sh" | grep -v "docker image prune" || true
  echo "$TAREAS" ) | crontab -
echo "Tareas programadas:"; crontab -l
