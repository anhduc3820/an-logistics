#!/usr/bin/env bash
# Starts the admin web (5173) and the driver app (5174, /driver/) in the background. Run `pnpm i` in frontend/ once first.
# shellcheck source=scripts/_common.sh
. "$(dirname "$0")/_common.sh"
start_process admin 5173 "$ROOT/frontend" pnpm dev:admin
start_process driver 5174 "$ROOT/frontend" pnpm dev:driver
wait_port admin 5173 60
wait_port driver 5174 60
echo "Admin:  http://localhost:5173/"
echo "Driver: http://localhost:5174/driver/"
