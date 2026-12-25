# detector —— RK3576 边端主控程序

运行在 RK3576（DshanPi A1，Armbian 26.5.1 / Ubuntu 24.04 / Python 3.12）上的多模块检测控制服务器。

## 文件说明

| 文件 | 作用 |
|---|---|
| `my_server.py` | 总入口：8888 TCP 命令服务器 + 启动各子系统 |
| `arduino_controller.py` | Arduino 串口（`/dev/ttyUSB0` @ 9600）读写封装 |
| `device_controller.py` | 面向 4 大检测场景的 Arduino 指令函数 |
| `pump_controller.py` | 4 路蠕动泵状态机（toggle） |
| `usb_camera_controller.py` | USB 摄像头自动探测 + 8001 端口 MJPEG（Flask） |
| `industrial_camera_controller.py` | 海康工业相机（MVS SDK）采集与 JPEG 编码 |
| `video_stream_server.py` | 工业相机 8000 端口 MJPEG 服务器 |

## 运行

```bash
# 依赖（见 requirements.txt）
pip3 install -r requirements.txt
# 另需安装海康 MVS SDK 3.0.1 (aarch64) 到 /opt/MVS
# 用户需在 dialout / video 组：sudo usermod -aG dialout,video $USER

cd detector
python3 my_server.py
```

- 端口：8888（TCP 控制）、8000（工业相机流）、8001（USB 相机流）
- 必须在本目录下启动（录像文件 `./ctc_video_*.mp4` 为相对路径）
- 串口设备可用环境变量/改常量 `ARDUINO_SERIAL_PORT` 调整（默认 `/dev/ttyUSB0`）

## 协议摘要

- 命令：`PCR:` / `PROTEIN:` / `VAGINAL:` / `CTC:` 前缀，详见根目录 `docs/开发板技术文档.md` 第 3 节
- 注意：当前 `*:RESULT:` 返回为模拟占位数据，真实算法接入点在各 `CAPTURE_IMAGE` / `STOP_AND_ANALYZE` 分支
- 历史异步修复版（V2.7 子线程回调）保存在 `../archive/legacy-ztq/my_server.py`，可按文档第 6 节启用

## 安全提示

测试完成后请勿提交 `__pycache__/`、`ctc_video_*.mp4`、日志文件；第三方 SDK 安装包不入库。
