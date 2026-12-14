#!/usr/bin/env bash
# 停止 sample-run.sh 启动的 IdP / identity-hub / SP。
# 只按 sample/run/*.pid 停止本次脚本记录的进程，不做端口扫描。

set -euo pipefail

# shellcheck source=lib/common.sh
. "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/lib/common.sh"

load_config

stop_pid_file "sp" || true
stop_pid_file "hub" || true
stop_pid_file "idp" || true

log "sample 进程已停止"
