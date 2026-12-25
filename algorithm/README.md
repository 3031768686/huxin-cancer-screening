# algorithm —— 检测算法与模型说明

> 本目录用于存放算法模型、推理代码、示例数据与指标说明。**E 盘资料中未找到原参赛项目自研的推理/训练脚本与模型权重**（见下方“现状盘点”）。
>
> 为让仓库具备可运行的算法链路，本目录已补充一套**工程复现基线**（`infer.py` + `huxin_algo/`）：使用 OpenCV 传统视觉与 DashScope Qwen-VL-Max 调用，可跑通 CTC / 荧光芯片 / 阴道分泌物三类检测并输出板端协议格式。**它是补充的参考实现，不是原参赛算法与权重**，详见第二节。
>
> AI Infra 视角的完整梳理（混合推理架构、大模型调用链、RKNN 边缘部署路线、面试速查）见 [`../docs/AI算法与推理架构.md`](../docs/AI算法与推理架构.md)。

## 一、现状盘点（对 E 盘全部资料的核查结果）

| 资料 | 实际情况 | 处理方式 |
|---|---|---|
| `模型/Janus-main`、`模型/Janus-main.zip` | 第三方开源多模态模型 DeepSeek Janus 的原始工程（未发现项目内改动或调用代码） | **未复制**，仅作技术调研参考；如需保留请走 Releases 或子模块 |
| `护馨/微流控数据集`、`CTC数据` | 海康工业相机采集的 CTC 微流控显微数据：**8 张 BMP（1440×1080，约 4.5 MB/张）+ 32 个 AVI 视频**，合计约 1.3 GB；两处内容重复 | 原始数据不入库；已挑 2 张转为 JPG 放入 `sample_data/` |
| `检测指标/` | 7 份临床参考指标文档（乳腺钼靶、乳腺 MRI、乳腺/宫颈组织活检、细胞学、阴道镜、阴道分泌物） | 已复制到 [`../docs/测试与指标/临床参考指标/`](../docs/测试与指标/临床参考指标/) |
| `代码/` | 仅含用户端/医生端 App、Spring Boot 后端、硬件控制脚本；**无自研 YOLOv8/荧光分析/RKNN 推理代码** | 已在仓库对应目录收录；算法侧已补工程复现基线（`infer.py` + `huxin_algo/`），原参赛算法代码仍缺 |
| 大模型调用 | 医生端 `MedicalImageFragment.kt` 已接入阿里云 DashScope **Qwen-VL-Max** 图文多模态接口 | 代码在 `../android/doctor-app/` |
| 权重文件 | `*.rknn / *.onnx / *.pt / *.pth` 均未在 E 盘发现 | **待补充** |

## 二、参考实现（工程复现基线）

> **定位声明**：以下代码是为仓库补充的可运行工程基线，用于演示算法输入输出、结果协议对接与后续模型替换；**不是原参赛项目提交的自研算法、训练代码或权重**。示例数据上的计数/阳性结果仅为基线输出，不代表临床准确率。

### 目录结构

```text
algorithm/
├── infer.py                  # 统一 CLI 入口：--module ctc|pcr|protein|vaginal|fluorescence
├── requirements.txt          # numpy / opencv-python / requests（可选 ultralytics）
├── huxin_algo/
│   ├── io_utils.py           # 中文路径图像读取、视频抽帧（Windows 中文路径兼容）
│   ├── ctc.py                # CTC 细胞候选检测（传统视觉；可选 YOLOv8 后端）
│   ├── fluorescence.py       # 荧光芯片 ROI 网格强度定量与阴阳性判定
│   ├── vaginal.py            # 阴道分泌物：本地 CV 统计 / Qwen-VL-Max 结构化判读
│   └── protocol.py           # 输出板端 *:RESULT: 文本协议
├── tests/smoke_test.py       # 冒烟测试（直接 python tests/smoke_test.py）
└── sample_data/              # 示例图像
```

### 本地运行

要求 Python 3.10+，依赖 `numpy`、`opencv-python`、`requests`（调用 Qwen 时需要，纯本地基线可不用）。

```bash
cd algorithm
python -m pip install -r requirements.txt

# 冒烟测试
python tests/smoke_test.py

# CTC 单张显微图检测（输出 JSON + 板端协议行）
python infer.py --module ctc --input sample_data/ctc_raw_frame.jpg --protocol

# CTC 视频抽帧计数（支持 avi/mp4，自动兼容中文路径）
python infer.py --module ctc --input <你的原始.avi> --stride 30 --max-frames 60 --protocol

# 核酸 / 蛋白荧光芯片（按芯片反应区网格切 ROI，例如 1x4、2x3）
python infer.py --module pcr --input <荧光芯片图.png> --roi-grid 1x4 --threshold 10 --protocol
python infer.py --module protein --input <荧光芯片图.png> --roi-grid 2x3 --threshold 10 --protocol

# 阴道分泌物：无 API Key 时走本地 CV 统计基线
python infer.py --module vaginal --input sample_data/vaginal_microscopy_01.png --protocol

# 阴道分泌物：配置 DashScope Key 后走 Qwen-VL-Max 多模态判读
export DASHSCOPE_API_KEY=你的Key          # Windows PowerShell: $env:DASHSCOPE_API_KEY="你的Key"
python infer.py --module vaginal --input sample_data/vaginal_microscopy_01.png --backend qwen --protocol
```

### 各模块实现与能力边界

| 模块 | 实现 | 能力边界 |
|---|---|---|
| **CTC**（`ctc.py`） | 灰度图减去大尺度高斯背景 → 阈值 + 形态学开运算 → 轮廓面积/圆度/长宽比/边界过滤 → 计数；`--debug-image` 可保存标注图；有 `--yolo-weights` 时切换 YOLOv8 推理 | 输出为**每视野细胞候选数**，不等于临床 `cells/7.5mL`（需结合进样体积换算）；阈值为经验值，需按真实数据重新标定 |
| **荧光芯片**（`fluorescence.py`） | 按 `--roi-grid` 切分反应区 → 取中心区域平均灰度 → 以最暗 ROI 为本底做差值 → 超过阈值判为阳性，输出阳性 ROI 编号与各 ROI 强度 | 属于定性/半定量分析；**CT 值不适用、浓度需标准曲线**（协议中输出 `N/A`）；E 盘暂无真实荧光芯片图，目前仅用合成图验证流程 |
| **阴道分泌物**（`vaginal.py`） | `local`：背景差分统计高亮颗粒数、占比，字段标注“待复核”；`qwen`：以 Base64 图像调用 DashScope `qwen-vl-max`，要求返回固定 JSON 字段并解析 | 本地基线**不做临床诊断**；Qwen 后端需 API Key 与外网，且输出必须由医生复核 |
| **协议输出**（`protocol.py`） | 生成 `PCR:RESULT:` / `PROTEIN:RESULT:` / `VAGINAL:RESULT:` / `CTC:RESULT:` 文本行，字段与 `detector/my_server.py` 模拟分支一致 | 可直接替换 `detector/my_server.py` 中模拟分支；字段中 `N/A`/“待复核”为如实标注 |

### 已在本地验证的结果（示例数据）

```text
$ python tests/smoke_test.py
[PASS] CTC 单帧检测: cell_count=88
[PASS] 荧光芯片合成测试: positive_rois=[4], result=阳性
[PASS] 阴道分泌物本地基线: objects=74
All smoke tests passed.
```

- 视频测试（`护馨/微流控数据集/Video_20250410162812811.avi`，`--stride 100 --max-frames 3`）：每视野候选细胞计数 90–118。
- 以上数字只是基线在示例数据上的输出，**不是准确率/灵敏度**；正式指标需有标注数据后跑评测脚本。

### 可选后端依赖

- **YOLOv8**：`pip install ultralytics`，提供权重后 `--yolo-weights path/to/best.pt` 即可切换（当前仓库未包含权重与训练代码）。
- **Qwen-VL-Max**：`pip install requests`，设置 `DASHSCOPE_API_KEY`；接口与医生端 `MedicalImageFragment.kt` 保持一致。
- RK3576 板端：`python3-opencv`、`python3-numpy` 已预装即可运行传统视觉基线；如需 NPU 加速，可将后续模型导出为 `.rknn` 走 `rknnlite`。

---

## 三、项目文档中描述的算法方案

> 以下信息来自 `docs/作品材料/答辩问题与技术说明.docx`、`05-3 作品报告.docx` 等参赛材料，属于团队文档口径，尚未在本仓库中提供可复现的推理代码与评测脚本。

| 模块 | 方案 | 文档口径指标 |
|---|---|---|
| 核酸检测（PCR） | LAMP 等温扩增 + 荧光成像，对芯片各反应区做荧光强度定量 | 荧光分析准确率约 **91.4%** |
| 蛋白质检测（PROTEIN） | 九反应槽蛋白芯片，双抗体夹心 + FITC 荧光定量 | 同上（与核酸共用荧光分析流程） |
| 阴道分泌物（VAGINAL） | 显微图像送多模态大模型辅助判读（清洁度、白细胞、线索细胞、真菌、滴虫等） | 准确率约 **75%** |
| 液体活检（CTC） | 微流控芯片显微视频，YOLOv8 检测计数（上皮型/间充质型/混合型/肿瘤干细胞样） | 准确率约 **85%** |
| 医学影像辅助诊断 | 医生端上传钼靶/超声/MRI/阴道镜等影像 → Qwen-VL-Max 多模态输出“初步诊断 / 影像表现 / 诊断建议” | 与病理金标准一致率 ≥92%（作品报告测试结论） |
| 多模态融合 | 底层生化定量 + 中层影像特征 + 顶层大模型联合风险评估，结合本地两癌知识库 | 综合病灶识别正确率约 85%（答辩材料） |

> 说明：项目不同文档中出现过 `XrayGLM` 与 `Qwen-VL-Max` 两种大模型表述；**当前代码实际调用的是 DashScope `qwen-vl-max`**（见 `android/doctor-app/app/src/main/java/com/geeksville/mesh/network/QwenApiService.kt` 与 `MedicalImageFragment.kt`）。正式对外表述建议统一。

## 四、与板端结果的对接格式

接入真实模型时，替换 `detector/my_server.py` 中对应分支的模拟输出，**保持字段格式一致**，医生端 App 即可直接解析：

| 模块 | 命令分支 | 结果文本格式 |
|---|---|---|
| PCR | `PCR:CAPTURE_IMAGE` | `PCR:RESULT:检测项目: ...;检测方法: RT-PCR;结果: ...;CT值: ...` |
| PROTEIN | `PROTEIN:CAPTURE_IMAGE` | `PROTEIN:RESULT:检测项目: C反应蛋白;检测方法: 免疫比浊法;结果: ...;浓度: ... mg/L` |
| VAGINAL | `VAGINAL:CAPTURE_IMAGE` | `VAGINAL:RESULT:清洁度: ...;白细胞: ...;上皮细胞: ...;线索细胞: ...;真菌: ...;滴虫: ...;诊断: ...` |
| CTC | `CTC:STOP_AND_ANALYZE` | `CTC:RESULT:检测项目: 循环肿瘤细胞;检测方法: 微流控芯片;CTC数量: ... cells/7.5mL;检测时间: HH:MM` |

- CTC 输入为板端录制的 `ctc_video_*.mp4`（20 fps，`mp4v`）；其余模块输入为最新 JPEG 帧（Base64）。
- 板端运行环境：RK3576（Armbian，aarch64，Python 3.12，OpenCV 5.0）；如需 NPU 加速，建议导出 `.rknn` 并用 `rknn-toolkit2` / `rknnlite` 推理。

## 五、示例数据（`sample_data/`）

| 文件 | 来源 | 说明 |
|---|---|---|
| `ctc_raw_frame.jpg` | `护馨/微流控数据集/Video_20250410162812811.avi` 第 0 帧转码 | 海康工业相机原始 CTC 微流控显微视频帧（1440×1080），**推荐用于 CTC 基线演示** |
| `ctc_microfluidic_01.jpg`、`ctc_microfluidic_02.jpg` | `护馨/微流控数据集/*.bmp` 转码 | 微流控通道静态显微图（1440×1080） |
| `vaginal_microscopy_01.png`、`vaginal_microscopy_02.png` | `新一代/阴道分泌物1.png`、`2.png` | 阴道分泌物显微图像示例 |

详细说明见 [`sample_data/README.md`](sample_data/README.md)。

## 六、仍需补充（拿到后放入本目录）

- [x] ~~推理入口脚本~~ → 已补工程复现基线 [`infer.py`](infer.py)（**非原参赛算法**）
- [ ] **模型权重**（`*.rknn` / `*.onnx` / `*.pt`）——放 GitHub Releases 或 Git LFS，不要直接 commit
- [ ] **RKNN 转换与 NPU 部署说明**（rknn-toolkit2 版本、量化参数、输入输出、耗时）
- [ ] **评测脚本与实测指标**（准确率、召回率、单帧耗时、模型体积、NPU/CPU/内存占用）
- [ ] 荧光分析、YOLOv8 训练/推理代码与标注数据说明（若在队员个人电脑上，需向对应成员收集）

## 大文件策略

模型权重不要直接 commit：

1. 上传到 GitHub Releases，在本 README 写下载链接与校验值；或
2. 使用 Git LFS（在仓库根 `.gitattributes` 中取消对应规则注释）。
