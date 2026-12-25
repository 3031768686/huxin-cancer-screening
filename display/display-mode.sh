#!/usr/bin/env bash
# 壁纸模式 / 正常模式切换
# 用法: display-mode.sh {fullscreen|wallpaper|normal|off}

WALLPAPER_PY=/home/a30317/show-wallpaper.py
PIDFILE=/tmp/show-wallpaper.pid

# 自动补全图形会话环境（SSH 登录时这些变量通常是空的）
export XDG_RUNTIME_DIR="${XDG_RUNTIME_DIR:-/run/user/$(id -u)}"
export WAYLAND_DISPLAY="${WAYLAND_DISPLAY:-wayland-0}"
export GDK_BACKEND="${GDK_BACKEND:-wayland}"

stop() {
    if [ -f "$PIDFILE" ]; then
        kill "$(cat "$PIDFILE")" 2>/dev/null
        rm -f "$PIDFILE"
    fi
    pkill -f "$WALLPAPER_PY" 2>/dev/null
}

case "${1:-fullscreen}" in
    fullscreen|wallpaper)
        stop
        nohup python3 "$WALLPAPER_PY" >/tmp/show-wallpaper.log 2>&1 &
        echo $! > "$PIDFILE"
        sleep 1
        if kill -0 "$(cat "$PIDFILE")" 2>/dev/null; then
            echo "已进入全屏纯图模式 (PID $(cat "$PIDFILE"))"
        else
            echo "启动失败，日志: /tmp/show-wallpaper.log"
            rm -f "$PIDFILE"
            exit 1
        fi
        ;;
    normal|off)
        stop
        echo "已恢复正常桌面"
        ;;
    *)
        echo "用法: $0 {fullscreen|wallpaper|normal|off}"
        exit 2
        ;;
esac
