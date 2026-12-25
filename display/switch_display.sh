#!/bin/bash
# 切换壁纸模式 / 桌面模式
# 用法: switch_display.sh {wallpaper|desktop|toggle}

# SSH 登录时图形会话环境变量通常是空的，这里自动补全
export XDG_RUNTIME_DIR="${XDG_RUNTIME_DIR:-/run/user/$(id -u)}"
export WAYLAND_DISPLAY="${WAYLAND_DISPLAY:-wayland-0}"

stop() {
    pkill -f 'mpv --fs' 2>/dev/null
    pkill -x unclutter 2>/dev/null
}

start() {
    stop
    nohup /home/a30317/show_bg.sh >/tmp/show_bg.log 2>&1 &
    # show_bg.sh 内先 sleep 3 才启动 mpv，这里轮询最多 6 秒
    for _ in 1 2 3 4 5 6; do
        sleep 1
        if pgrep -f 'mpv --fs' >/dev/null 2>&1; then
            echo "已切换到壁纸模式"
            return 0
        fi
    done
    echo "启动失败，查看日志: /tmp/show_bg.log"
    return 1
}

case "${1:-toggle}" in
    wallpaper|on|bg)
        start
        ;;
    desktop|off|normal)
        stop
        echo "已切换到桌面"
        ;;
    toggle)
        if pgrep -f 'mpv --fs' >/dev/null 2>&1; then
            stop
            echo "已切换到桌面"
        else
            start
        fi
        ;;
    *)
        echo "用法: $0 {wallpaper|desktop|toggle}"
        exit 2
        ;;
esac
