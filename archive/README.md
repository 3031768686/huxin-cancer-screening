# archive —— 历史版本与过程归档

本目录保留开发过程中的历史版本，便于追溯演进，不是当前运行版本。

| 路径 | 内容 | 说明 |
|---|---|---|
| `legacy-ztq/` | 开发板上的 `~/ztq/` 早期快照（7 个 Python 文件） | 2026-08-11 版本；与 `detector/` 差异：USB 相机固定 ID=0、`my_server.py` 启用 V2.7 后台线程模拟分析版 |
| `arduino-code-backup.txt` | 开发板 `~/ztq/1.txt`（Arduino 固件文字备份） | 2026-08-10 整理，来源树莓派 `/home/pi/Desktop/temp/` |
| `raspberry-pi/` | 树莓派时期硬件控制代码与资料 | 含 `my_server.py` 等 7 个 Python 文件、`ds18b20_test.ino`（DS18B20 温度传感器测试）、`代码备份整理.txt`、`答辩/项目功能分析.pdf`（2026-08）；**不含** 163 MB 的 `终版.pptx` 与 65 MB 的 MVS `.deb` 安装包 |
| `early-hardware-control/` | 更早期 `代码/硬件控制/` 版本 | 5 个文件：`my_server.py`、`arduino_controller.py`、`pump_controller.py`、`camera_controller.py`、`show_HKcamera.py`（早期相机/泵控制原型） |

## 迁移脉络

```text
树莓派时期（archive/raspberry-pi、archive/early-hardware-control）
  → 开发板早期快照（archive/legacy-ztq，2026-08-11）
  → RK3576 最终版（detector/ + firmware/，2026-08-23 定稿）
```

各版本引脚、继电器电平、USB 相机 ID 等存在差异，**切勿混用**；差异详见 [`../docs/开发板技术文档.md`](../docs/开发板技术文档.md) 第 1.4、2.1.2、2.1.3 节。
