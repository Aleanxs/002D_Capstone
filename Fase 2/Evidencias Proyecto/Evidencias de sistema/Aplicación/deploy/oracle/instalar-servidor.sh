#!/usr/bin/env bash
# Prepara un servidor Ubuntu 24.04 nuevo (Oracle Cloud, ARM) para FurgonApp.
# Uso (una sola vez):  sudo bash instalar-servidor.sh
set -euo pipefail
[ "$(id -u)" -eq 0 ] || { echo "Ejecuta con sudo." >&2; exit 1; }
USUARIO="${SUDO_USER:-ubuntu}"

echo "== Actualizando el sistema =="
export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get -y upgrade
apt-get -y install docker.io docker-compose-v2 git unzip age rclone fail2ban unattended-upgrades \
  iptables-persistent ca-certificates curl

echo "== Actualizaciones de seguridad automáticas =="
dpkg-reconfigure -f noninteractive unattended-upgrades

echo "== Docker =="
systemctl enable --now docker
usermod -aG docker "$USUARIO"

echo "== Firewall del servidor: abrir 80 y 443 =="
# Las imágenes de Oracle traen reglas iptables que bloquean todo menos SSH.
for puerto in 80 443; do
  iptables -C INPUT -p tcp --dport "$puerto" -m state --state NEW -j ACCEPT 2>/dev/null ||
    iptables -I INPUT 5 -p tcp --dport "$puerto" -m state --state NEW -j ACCEPT
done
netfilter-persistent save

echo "== SSH solo con llave y protección contra fuerza bruta =="
cat > /etc/ssh/sshd_config.d/90-furgonapp.conf <<'CONF'
PasswordAuthentication no
PermitRootLogin no
KbdInteractiveAuthentication no
MaxAuthTries 3
CONF
systemctl reload ssh || systemctl reload sshd
systemctl enable --now fail2ban

echo "== Memoria de intercambio (2 GB) =="
if ! swapon --show | grep -q /swapfile; then
  fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

echo "== Zona horaria =="
timedatectl set-timezone America/Santiago

echo "== Carpetas =="
mkdir -p /opt/furgonapp/datos/postgres /opt/furgonapp/datos/caddy /opt/furgonapp/respaldos /opt/furgonapp/logs
chown -R "$USUARIO":"$USUARIO" /opt/furgonapp/respaldos /opt/furgonapp/logs
chmod 700 /opt/furgonapp/respaldos

echo
echo "Listo. Cierra la sesión SSH y vuelve a entrar para usar docker sin sudo."
