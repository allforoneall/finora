#!/usr/bin/env bash
# One-time setup of a fresh Ubuntu 22.04/24.04 VM (AWS Lightsail / EC2, OVH, Hetzner, Oracle):
# creates a 2 GB swapfile (if none exists), installs Docker, and opens firewall ports 80 and 443.
set -euo pipefail

if ! sudo swapon --show | grep -q '/'; then
  sudo fallocate -l 2G /swapfile
  sudo chmod 600 /swapfile
  sudo mkswap /swapfile >/dev/null
  sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab >/dev/null
fi

if ! command -v docker >/dev/null; then
  curl -fsSL https://get.docker.com | sudo sh
  sudo usermod -aG docker "$USER"
fi

# Oracle's Ubuntu images reject every inbound port except 22 in iptables, on top of the VCN security list.
for port in 80 443; do
  if ! sudo iptables -C INPUT -p tcp --dport "$port" -j ACCEPT 2>/dev/null; then
    sudo iptables -I INPUT 1 -p tcp --dport "$port" -j ACCEPT
  fi
done
sudo iptables -C INPUT -p udp --dport 443 -j ACCEPT 2>/dev/null || sudo iptables -I INPUT 1 -p udp --dport 443 -j ACCEPT
sudo DEBIAN_FRONTEND=noninteractive apt-get install -y iptables-persistent >/dev/null
sudo netfilter-persistent save

echo "Done. Log out and back in so the docker group applies, then run: cd ~/finora/deploy && ./init-env.sh <your-domain>"
