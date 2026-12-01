#!/usr/bin/env bash
# Restaura un respaldo cifrado.
#
#   bash restaurar.sh --prueba  ARCHIVO.dump.age   -> restaura en una base aparte (furgonapp_prueba),
#                                                   compara filas y la borra. No toca la app.
#   bash restaurar.sh --real    ARCHIVO.dump.age   -> REEMPLAZA la base de la app (detiene el backend).
#
# Pide la clave PRIVADA de age (AGE-SECRET-KEY-...) por teclado; no queda guardada en el servidor.
. "$(dirname "${BASH_SOURCE[0]}")/comun.sh"
MODO="${1:-}"; ARCHIVO="${2:-}"
[[ "$MODO" == --prueba || "$MODO" == --real ]] && [ -f "$ARCHIVO" ] ||
  { echo "Uso: bash restaurar.sh --prueba|--real ARCHIVO.dump.age" >&2; exit 1; }

if [ -f "$ARCHIVO.sha256" ]; then (cd "$(dirname "$ARCHIVO")" && sha256sum -c "$(basename "$ARCHIVO").sha256"); fi

CLAVE="$(mktemp)"; DUMP="$(mktemp)"
trap 'shred -u "$CLAVE" "$DUMP" 2>/dev/null || rm -f "$CLAVE" "$DUMP"' EXIT
chmod 600 "$CLAVE" "$DUMP"
read -r -s -p "Pega la clave privada (AGE-SECRET-KEY-...): " LINEA; echo
printf '%s\n' "$LINEA" > "$CLAVE"; unset LINEA
age -d -i "$CLAVE" -o "$DUMP" "$ARCHIVO"

restaurar_en() {
  docker compose --env-file "$ENV_FILE" -f "$CARPETA/docker-compose.yml" exec -T postgres \
    pg_restore -U furgonapp -d "$1" --no-owner --exit-on-error < "$DUMP"
}

if [ "$MODO" == --prueba ]; then
  psql_base postgres -c "DROP DATABASE IF EXISTS furgonapp_prueba" -c "CREATE DATABASE furgonapp_prueba OWNER furgonapp"
  restaurar_en furgonapp_prueba
  CONSULTA="SELECT 'app_user', count(*) FROM app_user UNION ALL SELECT 'driver_document', count(*) FROM driver_document
    UNION ALL SELECT 'media_asset', count(*) FROM media_asset UNION ALL SELECT 'quote', count(*) FROM quote
    UNION ALL SELECT 'transport_contract', count(*) FROM transport_contract
    UNION ALL SELECT 'payment', count(*) FROM payment ORDER BY 1"
  echo "== Filas en el respaldo ==";  psql_base furgonapp_prueba -At -F ' ' -c "$CONSULTA"
  echo "== Filas en la app hoy ==";   psql_base furgonapp       -At -F ' ' -c "$CONSULTA"
  psql_base postgres -c "DROP DATABASE furgonapp_prueba"
  echo "Prueba de restauración correcta. Anota la fecha y el resultado en el registro de pruebas."
  exit 0
fi

read -r -p "Esto REEMPLAZA todos los datos actuales. Escribe RESTAURAR para seguir: " OK
[ "$OK" == RESTAURAR ] || { echo "Cancelado."; exit 1; }
bash "$CARPETA/respaldo.sh" || echo "Aviso: no se pudo respaldar el estado actual antes de restaurar."
dc stop backend frontend
psql_base postgres -c "DROP DATABASE IF EXISTS furgonapp_anterior" \
  -c "ALTER DATABASE furgonapp RENAME TO furgonapp_anterior" \
  -c "CREATE DATABASE furgonapp OWNER furgonapp"
restaurar_en furgonapp
dc up -d
echo "Restaurado. La base previa quedó como furgonapp_anterior; bórrala cuando confirmes que todo está bien:"
echo "  docker exec furgonapp-postgres-1 psql -U furgonapp -d postgres -c 'DROP DATABASE furgonapp_anterior'"
