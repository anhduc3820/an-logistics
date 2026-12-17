#!/usr/bin/env bash
# shellcheck source=scripts/_common.sh
. "$(dirname "$0")/_common.sh"
stop_process admin
stop_process driver
