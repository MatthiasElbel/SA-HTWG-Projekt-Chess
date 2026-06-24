#!/bin/bash
# Deploy Chess Game auf den HTWG Virtual Server via k3d (kein sudo nötig)
# Ausführen von deinem lokalen Rechner: ./deploy-server.sh

SERVER="chess@141.37.123.127"
set -e

echo "═══════════════════════════════════════"
echo "  Step 1/5 — Projekt auf Server kopieren"
echo "═══════════════════════════════════════"
rsync -av --exclude='.git' --exclude='target' --exclude='node_modules' \
  "$(dirname "$0")/" "$SERVER:~/chess-game/"

echo ""
echo "═══════════════════════════════════════"
echo "  Step 2/5 — k3d + kubectl installieren"
echo "═══════════════════════════════════════"
ssh "$SERVER" '
  mkdir -p ~/.local/bin
  export PATH="$HOME/.local/bin:$PATH"

  # k3d installieren (kein sudo nötig)
  if ! command -v k3d &>/dev/null; then
    echo "Installiere k3d..."
    curl -s https://raw.githubusercontent.com/k3d-io/k3d/main/install.sh | \
      K3D_INSTALL_DIR=$HOME/.local/bin USE_SUDO=false bash
  fi

  # kubectl installieren (kein sudo nötig)
  if ! command -v kubectl &>/dev/null; then
    echo "Installiere kubectl..."
    curl -LO "https://dl.k8s.io/release/$(curl -L -s https://dl.k8s.io/release/stable.txt)/bin/linux/amd64/kubectl"
    chmod +x kubectl
    mv kubectl ~/.local/bin/
  fi

  echo "✓ k3d:     $(k3d version | head -1)"
  echo "✓ kubectl: $(kubectl version --client --short 2>/dev/null || kubectl version --client)"
'

echo ""
echo "═══════════════════════════════════════"
echo "  Step 3/5 — k3d Cluster erstellen"
echo "═══════════════════════════════════════"
ssh "$SERVER" '
  export PATH="$HOME/.local/bin:$PATH"

  # Alten Cluster löschen falls vorhanden
  k3d cluster delete chess 2>/dev/null || true

  k3d cluster create chess \
    --port "30080:30080@server:0" \
    --port "30088:30088@server:0" \
    --k3s-arg "--disable=traefik@server:0"

  echo "✓ Cluster läuft"
  kubectl get nodes
'

echo ""
echo "═══════════════════════════════════════"
echo "  Step 4/5 — Images bauen + laden"
echo "═══════════════════════════════════════"
ssh "$SERVER" '
  export PATH="$HOME/.local/bin:$PATH"
  set -e
  cd ~/chess-game

  docker build -t chess-app:latest .
  docker build -t chess-web:latest ./web
  docker build -t chess-bot-service:latest ./bot-service
  docker build -t chess-puzzle-service:latest ./puzzle-service
  docker build -t chess-openings-service:latest ./openings-service
  docker build -t chess-dashboard-service:latest -f dashboard-service/Dockerfile .

  k3d image import \
    chess-app:latest \
    chess-web:latest \
    chess-bot-service:latest \
    chess-puzzle-service:latest \
    chess-openings-service:latest \
    chess-dashboard-service:latest \
    -c chess

  echo "✓ Alle Images importiert"
'

echo ""
echo "═══════════════════════════════════════"
echo "  Step 5/5 — Kubernetes Manifests deployen"
echo "═══════════════════════════════════════"
ssh "$SERVER" '
  export PATH="$HOME/.local/bin:$PATH"
  cd ~/chess-game
  kubectl apply -k k8s/

  echo ""
  echo "Warte auf Pods..."
  sleep 10
  kubectl get pods -n chess
'

echo ""
echo "═══════════════════════════════════════"
echo "  ✓ Fertig!"
echo "  Web-UI  → http://141.37.123.127:30080"
echo "  Status  → ssh $SERVER 'export PATH=\$HOME/.local/bin:\$PATH && kubectl get pods -n chess'"
echo "═══════════════════════════════════════"
