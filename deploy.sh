#!/bin/bash
# Deploy Chess Game auf den HTWG Virtual Server via k3s
# Ausführen von deinem lokalen Rechner: ./deploy-server.sh

SERVER="chess@141.37.123.127"
PASS="chessPassWd#2026"
set -e

echo "═══════════════════════════════════════"
echo "  Step 1/4 — Projekt auf Server kopieren"
echo "═══════════════════════════════════════"
rsync -av --exclude='.git' --exclude='target' --exclude='node_modules' \
  "$(dirname "$0")/" "$SERVER:~/chess-game/"

echo ""
echo "═══════════════════════════════════════"
echo "  Step 2/4 — k3s + Docker installieren"
echo "═══════════════════════════════════════"
ssh "$SERVER" "
  PASS='$PASS'
  # Docker installieren (für Image-Build)
  if ! command -v docker &> /dev/null; then
    curl -fsSL https://get.docker.com | echo \$PASS | sudo -S sh
    echo \$PASS | sudo -S usermod -aG docker chess
  fi

  # k3s installieren
  if ! command -v k3s &> /dev/null; then
    curl -sfL https://get.k3s.io | echo \$PASS | sudo -S sh
    echo \$PASS | sudo -S chmod 644 /etc/rancher/k3s/k3s.yaml
  fi

  echo '✓ k3s Version: '\$(k3s --version | head -1)
  echo '✓ Docker Version: '\$(docker --version)
"

echo ""
echo "═══════════════════════════════════════"
echo "  Step 3/4 — Images bauen + in k3s laden"
echo "═══════════════════════════════════════"
ssh "$SERVER" '
  set -e
  cd ~/chess-game

  # Mit newgrp docker damit docker ohne sudo läuft
  # Images bauen
  docker build -t chess-app:latest .
  docker build -t chess-web:latest ./web
  docker build -t chess-bot-service:latest ./bot-service
  docker build -t chess-puzzle-service:latest ./puzzle-service
  docker build -t chess-openings-service:latest ./openings-service
  docker build -t chess-dashboard-service:latest -f dashboard-service/Dockerfile .

  PASS='$PASS'
  # Images in k3s containerd importieren
  for img in chess-app chess-web chess-bot-service chess-puzzle-service chess-openings-service chess-dashboard-service; do
    echo "Importing \$img:latest → k3s containerd..."
    docker save \$img:latest | echo \$PASS | sudo -S k3s ctr images import -
  done

  echo "✓ Alle Images in k3s geladen"
  echo \$PASS | sudo -S k3s ctr images list | grep chess
'

echo ""
echo "═══════════════════════════════════════"
echo "  Step 4/4 — Kubernetes Manifests deployen"
echo "═══════════════════════════════════════"
ssh "$SERVER" "
  PASS='$PASS'
  cd ~/chess-game
  echo \$PASS | sudo -S k3s kubectl apply -k k8s/

  echo ''
  echo '✓ Deployment gestartet. Status:'
  sleep 5
  echo \$PASS | sudo -S k3s kubectl get pods -n chess
"

echo ""
echo "═══════════════════════════════════════"
echo "  ✓ Fertig!"
echo "  Web-UI → http://141.37.123.127"
echo "  Status: ssh $SERVER \"sudo k3s kubectl get pods -n chess\""
echo "═══════════════════════════════════════"
