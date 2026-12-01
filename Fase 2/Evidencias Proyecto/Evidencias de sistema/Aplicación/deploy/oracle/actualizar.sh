#!/usr/bin/env bash
# Aplica cambios: baja el código nuevo (si la carpeta viene de GitHub) y vuelve a construir la app.
# También sirve después de editar /opt/furgonapp/furgonapp.env.
# Uso:  bash actualizar.sh
. "$(dirname "${BASH_SOURCE[0]}")/comun.sh"
cd "$CARPETA"
if git rev-parse --is-inside-work-tree >/dev/null 2>&1; then git pull --ff-only; fi
dc up -d --build --remove-orphans
docker image prune -f >/dev/null
dc ps
echo "Página: https://$DOMINIO"
