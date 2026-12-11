#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PID_DIR="$ROOT_DIR/.dev-pids"
LOG_DIR="$ROOT_DIR/logs"

if [[ -z "${JAVA_HOME:-}" ]] && [[ -d "/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home" ]]; then
  export JAVA_HOME="/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home"
fi

start_service() {
  local name="$1"
  local cmd="$2"
  mkdir -p "$PID_DIR" "$LOG_DIR"
  if [[ -f "$PID_DIR/$name.pid" ]] && kill -0 "$(cat "$PID_DIR/$name.pid")" 2>/dev/null; then
    echo "[$name] already running (pid $(cat "$PID_DIR/$name.pid"))"
    return
  fi
  echo "[$name] starting..."
  nohup bash -c "cd '$ROOT_DIR' && $cmd" > "$LOG_DIR/$name.log" 2>&1 &
  echo $! > "$PID_DIR/$name.pid"
}

stop_all() {
  if [[ ! -d "$PID_DIR" ]]; then
    echo "No PID directory found."
    return
  fi
  for pidfile in "$PID_DIR"/*.pid; do
    [[ -e "$pidfile" ]] || continue
    local name
    name="$(basename "$pidfile" .pid)"
    local pid
    pid="$(cat "$pidfile")"
    if kill -0 "$pid" 2>/dev/null; then
      echo "[$name] stopping pid $pid..."
      kill "$pid" 2>/dev/null || true
    fi
    rm -f "$pidfile"
  done
}

case "${1:-start}" in
  start)
    if [[ ! -f "$ROOT_DIR/.env" ]]; then
      echo "Missing .env file. Copy .env.example to .env first."
      exit 1
    fi
    start_service "discovery" "mvn -f backend/DiscoveryServer/pom.xml spring-boot:run"
    echo "Waiting for DiscoveryServer (:8761)..."
    for _ in $(seq 1 30); do
      if curl -sf http://localhost:8761/eureka/apps >/dev/null 2>&1; then
        break
      fi
      sleep 1
    done
    start_service "gateway" "mvn -f backend/APIGateway/pom.xml spring-boot:run"
    start_service "auth" "mvn -f backend/Authentication/pom.xml spring-boot:run"
    start_service "menu" "mvn -f backend/MenuService/pom.xml spring-boot:run"
    start_service "order" "mvn -f backend/OrderService/pom.xml spring-boot:run"
    start_service "billing" "dotnet run --project backend/BillingService/BillingService.csproj --launch-profile http"
    start_service "frontend" "npm --prefix frontend run dev"
    echo "All services launched. Logs: $LOG_DIR"
    ;;
  stop)
    stop_all
    ;;
  status)
    for pidfile in "$PID_DIR"/*.pid; do
      [[ -e "$pidfile" ]] || continue
      name="$(basename "$pidfile" .pid)"
      pid="$(cat "$pidfile")"
      if kill -0 "$pid" 2>/dev/null; then
        echo "[$name] RUNNING (pid $pid)"
      else
        echo "[$name] STOPPED"
      fi
    done
    ;;
  *)
    echo "Usage: $0 {start|stop|status}"
    exit 1
    ;;
esac
