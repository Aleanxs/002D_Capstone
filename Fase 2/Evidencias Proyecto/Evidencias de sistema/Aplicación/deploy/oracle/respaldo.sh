#!/usr/bin/env bash
# Respaldo cifrado de la base (usuarios, documentos, contratos y pagos).
# 1) pg_dump  2) cifrado con la clave PÚBLICA de age  3) copia en el servidor
# 4) copia en Oracle Object Storage  5) borra copias locales antiguas  6) aviso opcional.
# Lo ejecuta cron cada noche (ver docs/HOSTING_ORACLE.md). Uso manual:  bash respaldo.sh
. "$(dirname "${BASH_SOURCE[0]}")/comun.sh"
DESTINO="$BASE/respaldos"
FECHA="$(date +%Y%m%d-%H%M%S)"
ARCHIVO="$DESTINO/furgonapp-$FECHA.dump.age"
LOG="$BASE/logs/respaldo.log"
exec >>"$LOG" 2>&1

aviso() { [ -n "${RESPALDO_PING_URL:-}" ] && curl -fsS -m 10 --retry 3 "$RESPALDO_PING_URL$1" >/dev/null || true; }
falla() { echo "$(date -Is) ERROR: $1"; aviso /fail; exit 1; }
trap 'falla "falló en la línea $LINENO"' ERR

echo "$(date -Is) Inicio del respaldo"
aviso /start
[ -n "${RESPALDO_CLAVE_PUBLICA:-}" ] || falla "falta RESPALDO_CLAVE_PUBLICA"

umask 077
dc exec -T postgres pg_dump -U furgonapp -d furgonapp -Fc |
  age -r "$RESPALDO_CLAVE_PUBLICA" -o "$ARCHIVO.tmp"
[ "$(stat -c %s "$ARCHIVO.tmp")" -gt 1000 ] || falla "el respaldo salió vacío"
mv "$ARCHIVO.tmp" "$ARCHIVO"
(cd "$DESTINO" && sha256sum "$(basename "$ARCHIVO")" > "$(basename "$ARCHIVO").sha256")
echo "$(date -Is) Creado $ARCHIVO ($(du -h "$ARCHIVO" | cut -f1))"

if [ -n "${OCI_S3_ENDPOINT:-}" ]; then
  configurar_rclone
  rclone copy --s3-no-check-bucket "$ARCHIVO" "oci:$OCI_BUCKET/diarios/"
  rclone copy --s3-no-check-bucket "$ARCHIVO.sha256" "oci:$OCI_BUCKET/diarios/"
  # El día 1 de cada mes se guarda además una copia mensual (se conserva 12 meses).
  if [ "$(date +%d)" == 01 ]; then
    rclone copy --s3-no-check-bucket "$ARCHIVO" "oci:$OCI_BUCKET/mensuales/"
    rclone copy --s3-no-check-bucket "$ARCHIVO.sha256" "oci:$OCI_BUCKET/mensuales/"
  fi
  # Limpieza en la nube. La regla de retención del bucket impide borrar antes de 30 días.
  rclone delete --min-age "${RESPALDO_DIAS_NUBE:-35}d" "oci:$OCI_BUCKET/diarios/" || true
  rclone delete --min-age 370d "oci:$OCI_BUCKET/mensuales/" || true
  echo "$(date -Is) Copiado a Object Storage ($OCI_BUCKET)"
else
  echo "$(date -Is) AVISO: sin OCI_S3_ENDPOINT, el respaldo quedó solo en el servidor"
fi

find "$DESTINO" -name 'furgonapp-*.dump.age*' -mtime +"${RESPALDO_DIAS_LOCAL:-7}" -delete
echo "$(date -Is) Respaldo terminado"
aviso ""
