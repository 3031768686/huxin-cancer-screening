# display —— 展台壁纸 / 展示屏脚本

把开发板外接屏幕变成项目海报展示屏的一组脚本（来自开发板 `/home/a30317`）。

| 文件 | 说明 |
|---|---|
| `show_bg.sh` | 用 `mpv --fs` 全屏循环播放 `Pictures/Screenshots/...png`（开机自启用此方案） |
| `switch_display.sh` | `wallpaper / desktop / toggle` 切换壁纸与桌面模式 |
| `show-wallpaper.py` | GTK3 全屏显示 `picture.jpg`（Esc / 点击退出） |
| `display_wallpaper.py` | 另一个 GTK3 全屏壁纸实现（始终置顶） |
| `display-mode.sh` | `fullscreen / wallpaper / normal / off` 启动/停止 GTK 壁纸 |
| `picture.jpg` | 海报原图 |
| `autostart/*.desktop` | 开机自启配置样例（`show-bg.desktop` 为启用状态） |

## 使用注意

- 脚本里的绝对路径为 `/home/a30317/...`，部署到其他设备/用户时请替换为自己的路径与用户名。
- `show_bg.sh` 内部引用的是 `Pictures/Screenshots/` 下的 PNG，可改为本目录 `picture.jpg`。
- 安装自启：把 `autostart/show-bg.desktop` 复制到 `~/.config/autostart/`（注意修改 `Exec=` 路径）。
