# shellcheck shell=bash
# Shared helpers for the start/stop scripts. PIDs and logs go to scripts/logs/.
set -euo pipefail
SCRIPTS="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC2034 # dùng ở các script nạp file này
ROOT="$(dirname "$SCRIPTS")"
LOG_DIR="$SCRIPTS/logs"
mkdir -p "$LOG_DIR"

# Process start time, so a reused PID is not mistaken for ours
started_at() { awk '{sub(/^.*\) /, ""); print $20}' "/proc/$1/stat" 2>/dev/null || true; }

port_open() { (exec 3<>"/dev/tcp/localhost/$1") 2>/dev/null; }

is_running() {
  local pid started
  [ -f "$LOG_DIR/$1.pid" ] || return 1
  read -r pid started <"$LOG_DIR/$1.pid"
  [ "$(started_at "$pid")" = "$started" ]
}

# start_process <name> <port> <directory> <command...>
start_process() {
  local name=$1 port=$2 dir=$3
  shift 3
  if is_running "$name"; then echo "$name is already running."; return; fi
  if port_open "$port"; then echo "Port $port is in use, $name not started."; exit 1; fi
  (
    cd "$dir"
    # setsid gives the process its own group, so stop can also end the children (JVM, node)
    setsid "$@" >"$LOG_DIR/$name.log" 2>&1 </dev/null &
    echo "$! $(started_at $!)" >"$LOG_DIR/$name.pid"
  )
  echo "Starting $name (log: $LOG_DIR/$name.log)"
}

# wait_port <name> <port> <seconds>
wait_port() {
  local i
  for ((i = 0; i < $3; i++)); do
    if port_open "$2"; then echo "$1 is up on port $2."; return; fi
    is_running "$1" || break
    sleep 1
  done
  echo "$1 did not come up. Last log lines:"
  tail -n 30 "$LOG_DIR/$1.log"
  exit 1
}

stop_process() {
  local name=$1 pid started i now
  if [ ! -f "$LOG_DIR/$name.pid" ]; then echo "$name is not running."; return; fi
  read -r pid started <"$LOG_DIR/$name.pid"
  now="$(started_at "$pid")"
  rm -f "$LOG_DIR/$name.pid"
  # A different start time means the PID now belongs to someone else
  if { [ -n "$now" ] && [ "$now" != "$started" ]; } || ! kill -0 -- "-$pid" 2>/dev/null; then
    echo "$name is not running."
    return
  fi
  kill -TERM -- "-$pid" 2>/dev/null || true
  for ((i = 0; i < 20; i++)); do
    kill -0 -- "-$pid" 2>/dev/null || break
    sleep 1
  done
  kill -KILL -- "-$pid" 2>/dev/null || true
  echo "Stopped $name."
}
