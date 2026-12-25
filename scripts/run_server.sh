#!/usr/bin/env bash
# 启动 RK3576 边端主控服务器
# 用法: bash scripts/run_server.sh
set -e
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT/detector"
exec python3 my_server.py
