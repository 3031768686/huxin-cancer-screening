# 护馨 —— 基层女性“两癌”筛查诊断智能系统

> **以科技之力 · 守护每一位女性的健康**
> 便携检测 · 智能分析 · 安全传输 · 健康管理

**2026 年中国大学生计算机设计大赛 · 人工智能实践赛** 参赛作品（作品编号：2026050387）；同时参加 2026 年全国大学生物联网设计竞赛，并依托 2025 年郑州大学大学生创新创业训练计划项目（项目编号：2025cxcy432，已结题）。

**主要奖项**：2026 年全国大学生物联网设计竞赛 **全国总决赛一等奖**；中国高校计算机大赛·第十一届网络技术挑战赛 **全国总决赛三等奖**；第七届“明石杯”微纳传感技术与智能应用赛 **河南省赛一等奖**。详见 [docs/获奖证书/](docs/获奖证书/README.md)。

---

## 1. 项目简介

“护馨”是一套面向基层医疗场景的便携式多联检智能检测终端。系统以 **RK3576（DshanPi A1）** 开发板作为边缘主控与网络/视频/人机交互中心，以 **Arduino Mega 2560** 作为下位机执行机构控制器，配合 USB 摄像头与海康工业相机，实现四大检测模块的现场检测、实时预览与结果回传：

| 检测模块 | 协议前缀 | 采集设备 | 执行机构 |
|---|---|---|---|
| 核酸检测（PCR） | `PCR` | USB 摄像头 | 蠕动泵 1/2（血清、石蜡油）、加热片继电器、灯源 1 |
| 蛋白质检测 | `PROTEIN` | USB 摄像头 | 蠕动泵 3/4（血清、缓冲液）、灯源 1 |
| 阴道分泌物检测 | `VAGINAL` | 海康工业相机 | 灯源 2 |
| 液体活检（CTC） | `CTC` | 海康工业相机 | 步进电机 + 灯源 2 |

> ⚠️ **声明**：当前板端代码中的检测结果为演示用模拟数据（写死的占位字符串 + 延时模拟），真实算法模型与推理流程见 [`algorithm/`](algorithm/README.md)。本项目仅用于竞赛展示与教学，**不构成任何医疗诊断依据**。

---

## 2. 系统架构

```text
 Android App（android/）
      │  TCP 8888：控制命令 / 结果回传
      │  HTTP 8000：工业相机 MJPEG 预览（/stream.mjpg）
      │  HTTP 8001：USB 摄像头 MJPEG 预览（/stream.mjpg）
      ▼
 RK3576 开发板（DshanPi A1，Armbian / Ubuntu 24.04）
      ├── detector/my_server.py           主控命令服务器（8888）
      ├── usb_camera_controller.py        USB 相机采集 + Flask MJPEG（8001）
      ├── industrial_camera_controller.py 海康 MVS SDK 工业相机采集
      ├── video_stream_server.py          工业相机 MJPEG 服务器（8000）
      ├── device_controller.py / pump_controller.py / arduino_controller.py
      ▼  USB 串口 /dev/ttyUSB0 @ 9600 8N1（中文“场景: 动作”文本行协议）
 Arduino Mega 2560（firmware/）
      ├── 4×蠕动泵（D26–D33）
      ├── 2×PWM 灯源（D3、D5）
      ├── 加热继电器（D4，低电平触发）
      └── 步进电机 PUL/DIR（D2、D22）
```

完整架构、引脚表、通信协议、部署步骤与已知问题见 **[docs/开发板技术文档.md](docs/开发板技术文档.md)**。

### 系统其他模块

| 模块 | 目录 | 技术栈 / 说明 |
|---|---|---|
| 医生端 App | [`android/doctor-app/`](android/README.md) | Kotlin、MVVM、Socket、WebView MJPEG、DashScope Qwen-VL-Max；基于 Meshtastic-Android 二次开发（GPL-3.0） |
| 用户端 App | [`android/user-app/`](android/README.md) | Kotlin、Retrofit/OkHttp、AES-128 加密、MPAndroidChart |
| 业务后端 | [`backend/`](backend/README.md) | Kotlin + Spring Boot 3.5 + Spring Data JPA + MySQL 8，AES 加密接口 |
| 数据终端 | [`web/`](web/README.md) | Bootstrap 5 单页可视化原型 |
| 算法与模型 | [`algorithm/`](algorithm/README.md) | 参考实现 `infer.py`（CTC 显微检测 / 荧光芯片 ROI 定量 / 阴道分泌物 CV 基线或 Qwen-VL-Max 调用，输出板端协议）、示例显微数据、指标说明（原参赛自研代码与权重待补充） |

---

## 3. 仓库目录结构

```text
.
├── README.md                 本文件
├── docs/
│   ├── 开发板技术文档.md       RK3576 + Arduino 端技术全文档（架构/引脚/协议/部署/问题）
│   ├── 待补充清单.md           资料补充进度与仍缺内容
│   ├── images/                海报、设备实物、3D 渲染、App 截图、Logo
│   ├── 获奖证书/              3 项竞赛获奖证书原图与获奖信息
│   ├── 硬件设计/              硬件线路图、BOM、实物照片、STEP 模型/工程图、检测指标
│   ├── 测试与指标/            整机指标、算法口径指标、7 份临床参考指标文档
│   └── 作品材料/              作品报告、信息概要表、项目计划书、需求分析、答辩说明
├── detector/                  RK3576 边端主程序（Python）
├── firmware/                  Arduino Mega 2560 固件（.ino）
├── display/                   展台展示屏 / 开机壁纸脚本
├── android/
│   ├── doctor-app/            医生端 Android 工程（Kotlin，Meshtastic 二次开发）
│   └── user-app/              用户端 Android 工程（Kotlin）
├── backend/                   Spring Boot 业务后端（Kotlin + JPA + MySQL）
├── web/                       Web 数据可视化终端（Bootstrap 5 单页原型）
├── algorithm/                 算法说明、对接格式与 sample_data 示例显微图像
├── scripts/                   依赖安装与启动脚本
└── archive/                   历史归档（旧 ztq 快照、树莓派移植版、早期硬件控制）
```

---

## 4. 硬件清单

| 类别 | 型号 / 规格 | 数量 |
|---|---|---:|
| 主控板 | RK3576 DshanPi A1（8 GB RAM / 64 GB eMMC / Armbian 26.5.1） | 1 |
| 下位机 | Arduino Mega 2560（ATmega2560） | 1 |
| 工业相机 | 海康机器视觉 MV-C 系列（GigE / USB3，MVS SDK 3.0.1 aarch64） | 1 |
| USB 摄像头 | UVC 640×480 | 1 |
| 蠕动泵 | 4 路（核酸：血清/石蜡油；蛋白：血清/缓冲液） | 4 |
| 光源 | 2 路 PWM LED（灯源 1 核酸/蛋白，灯源 2 阴道分泌物/CTC） | 2 |
| 加热 | 继电器 + 加热片（低电平触发，15 s 定时 / 旧版 MAX6675 60 ℃ 恒温） | 1 |
| 运动 | 步进电机 + 驱动器（PUL/DIR，液体活检） | 1 |
| 显示 | 外接显示屏（展台壁纸模式） | 1 |

详细引脚表见 [docs/开发板技术文档.md](docs/开发板技术文档.md) 第 1.4 节。

---

## 5. 快速开始（RK3576 端）

```bash
# 1) 安装依赖
bash scripts/install_deps.sh        # 或手动执行：
# sudo apt update && sudo apt install -y python3-pip python3-opencv python3-serial python3-flask
# pip3 install -r detector/requirements.txt
# 海康 MVS SDK（aarch64，约 65MB，不入库）：按 README 说明下载 MVS-3.0.1_aarch64_20241128.deb 后
# sudo dpkg -i MVS-3.0.1_aarch64_20241128.deb

# 2) 烧录下位机固件（arduino-cli）
arduino-cli compile --fqbn arduino:avr:mega firmware/peristaltic_pump_thermostat
arduino-cli upload  -p /dev/ttyUSB0 --fqbn arduino:avr:mega firmware/peristaltic_pump_thermostat

# 3) 启动边端服务器
bash scripts/run_server.sh          # 等价于：cd detector && python3 my_server.py
```

启动成功后：

| 端口 | 地址示例 | 用途 |
|---:|---|---|
| TCP 8888 | `<板IP>:8888` | 控制命令（文本行协议，见文档第 3.1 节） |
| HTTP 8000 | `http://<板IP>:8000/stream.mjpg` | 工业相机实时预览（占位图兜底） |
| HTTP 8001 | `http://<板IP>:8001/stream.mjpg` | USB 摄像头实时预览（首次开启相机后启动） |

---

## 6. 功能演示

| 项目海报 | 设备实物（实验室样机） |
|---|---|
| ![项目海报](docs/images/poster.png) | ![设备实物 1](docs/images/device-photo-1.jpg) |

| 设备实物（侧面） | 外观 3D 渲染 |
|---|---|
| ![设备实物 2](docs/images/device-photo-2.jpg) | ![3D 渲染](docs/images/device-3d-render.png) |

| 用户端 App 首页 | 硬件连接示意图 |
|---|---|
| ![用户端首页](docs/images/app-user-home.png) | ![硬件线路图](docs/硬件设计/硬件线路图.png) |

> 演示视频（如 `新一代/成品.mp4`、`代码/2026050387.../作品演示视频.mp4`）体积较大未入库，建议上传到视频平台或 GitHub Releases 后在此补充链接。
> 医生端 App 各控制页面截图、Web 终端运行截图目前 E 盘中暂无现成图片，可从真机/浏览器补充到 `docs/images/`。

---

## 7. 获奖情况

| 时间 | 竞赛 | 奖项 | 证书 |
|---|---|---|---|
| 2026.08 | 2026 年全国大学生物联网设计竞赛 · 全国总决赛 | **全国一等奖** | [查看证书](docs/获奖证书/2026全国大学生物联网设计竞赛-全国总决赛一等奖.png) |
| 2026.08 | 中国高校计算机大赛 · 第十一届网络技术挑战赛总决赛 | **全国三等奖** | [查看证书](docs/获奖证书/2026网络技术挑战赛-全国总决赛三等奖.jpg) |
| 2026.08 | 2026 中国大学生机械工程创新创意大赛：第七届“明石杯”微纳传感技术与智能应用赛（河南赛区初赛） | **河南省赛一等奖** | [查看证书](docs/获奖证书/2026明石杯微纳传感赛-河南省赛一等奖.jpg) |

参赛队员与指导教师名单等详细信息见 **[docs/获奖证书/README.md](docs/获奖证书/README.md)**。

---

## 8. 文档索引

- [开发板技术文档](docs/开发板技术文档.md) —— 硬件环境、软件架构、TCP/串口/MJPEG 协议、部署运行、已知问题与改进建议、完整文件清单
- [待补充清单](docs/待补充清单.md) —— 资料补充进度与仍缺内容
- [detector/README.md](detector/README.md) —— 边端程序运行说明
- [android/README.md](android/README.md) —— 医生端 / 用户端 Android 工程说明与连接配置位置
- [backend/README.md](backend/README.md) —— 业务后端接口、数据模型与运行说明
- [web/README.md](web/README.md) —— Web 数据终端原型说明
- [algorithm/README.md](algorithm/README.md) —— 算法现状、指标口径、结果对接格式与待补充项
- [docs/硬件设计/](docs/硬件设计/README.md) —— 线路图、[BOM](docs/硬件设计/BOM.md)、实物照片、STEP 模型与工程图、[硬件检测指标](docs/硬件设计/检测指标.md)
- [docs/测试与指标/](docs/测试与指标/README.md) —— 整机测试结论、模块算法指标与 7 份临床参考指标文档
- [docs/获奖证书/](docs/获奖证书/README.md) —— 3 项竞赛获奖证书原图与获奖信息
- [docs/作品材料/](docs/作品材料/README.md) —— 作品报告、项目计划书、需求分析、答辩说明等
- [archive/README.md](archive/README.md) —— 树莓派移植版、旧 ztq 快照与早期硬件控制归档

---

## 9. 团队与致谢

- **所属单位**：郑州大学 网络空间安全学院（依托汉威物联网研究院实验室）
- **项目负责人 / 技术负责人**：

| 成员 | 专业 | 主要职责 |
|---|---|---|
| **朱添强（队长 / 技术负责人）** | 物联网工程 | 项目统筹与整体技术方案；嵌入式端（RK3576 + Arduino 固件 + Python 边缘服务）；医生端与用户端 Android App；Spring Boot 后端与 MySQL 数据库；AI 多模态接入（Qwen-VL-Max）与算法集成；微流控检测流程、硬件选型、结构联调与测试；Web 终端、技术文档与答辩材料 |

- **团队协作成员**：刘春丽、王博、方润雨、范宇航、白晰、李宣辰（参与实验、测试、资料整理与答辩支持）
- **指导教师**：田辉（讲师，网络空间安全学院）、孙圆圆（副研究员，郑州大学第一附属医院）
- **致谢**：海康机器视觉 MVS SDK、OpenCV、Flask、Arduino 社区、Meshtastic-Android 等开源项目

## 10. License

- `android/doctor-app/` 基于 [Meshtastic-Android](https://github.com/meshtastic/Meshtastic-Android) 二次开发，**沿用其 GPL-3.0 许可证**（见 `android/doctor-app/LICENSE`）。
- 其余代码与文档的许可证**尚未确定**：开源前请与团队成员、指导教师及学校确认，选择许可证（如 MIT / Apache-2.0）或在根目录添加“版权所有”声明及 `LICENSE` 文件。

## 11. 免责声明

本项目为大学生竞赛作品，所有检测数据为演示用途，不可替代专业医疗设备与医生诊断。
