# AI 算法与推理架构（AI Infra 视角）

> 本文档从 **AI Infra / 算法工程** 视角梳理项目的推理链路、模型接入、边缘部署与评测体系，便于面试交流与技术复核。
>
> **口径说明**：文中区分「已实现（本仓库代码可运行）」与「文档口径 / 规划（尚未提交代码或权重）」，不将规划内容冒充已落地能力。

---

## 1. 总体 AI 架构

项目采用「**边缘轻量化算法 + 云端多模态大模型**」的混合推理架构：

```mermaid
flowchart LR
  subgraph Edge["RK3576 边缘端（Armbian / Python 3.12）"]
    Cam["USB 相机 / 海康工业相机<br/>图像 · 视频采集"]
    Pre["预处理<br/>抽帧 · ROI 切分 · JPEG 压缩"]
    CV["轻量化推理<br/>OpenCV 基线 / YOLOv8（可插拔）"]
    NPU["RKNN / NPU 推理<br/>（规划）"]
    Proto["协议适配层<br/>protocol.py → *:RESULT:"]
  end
  subgraph Cloud["云端大模型"]
    Qwen["DashScope Qwen-VL-Max<br/>图文多模态推理"]
  end
  App["医生端 Android App<br/>MVVM · Retrofit · 90s 超时"]
  Data["微流控显微数据集<br/>8 BMP + 32 AVI（约 1.3 GB）"]

  Cam --> Pre
  Pre --> CV
  Pre --> NPU
  App -- "Base64 Data URL + 结构化 Prompt" --> Qwen
  Qwen -- "结构化文本 / JSON → 诊断字段" --> App
  Pre -- "图像帧 / ROI" --> App
  CV --> Proto
  Data -. "训练 / 评测（规划）" .-> CV
  Data -. "YOLOv8 / RKNN（规划）" .-> NPU
```

**设计取舍**：

- **数据不出域 vs 大模型能力**：阴道分泌物与医学影像判读走云端 Qwen-VL-Max（能力上限高）；CTC 细胞检测、荧光 ROI 定量、离线场景走本地 OpenCV 基线（可离线、低延迟、零调用成本）。
- **可插拔后端**：`algorithm/infer.py` 通过 `--yolo-weights`、`--backend qwen|local` 切换后端，统一输出 JSON + 板端 `*:RESULT:` 文本行，便于后续替换为 RKNN/ONNX 模型而不改上层协议。
- **边缘优先**：RK3576 负责采集、预处理、轻量视觉推理与设备控制；大模型调用放在医生端/云端，避免边缘板内存与算力被大模型占满。

---

## 2. 已实现能力（本仓库可运行）

| 能力 | 代码位置 | 实现要点 |
|---|---|---|
| Qwen-VL-Max 多模态影像分析 | `android/doctor-app/.../network/QwenApiService.kt`、`QwenApiClient`、`ui/MedicalImageFragment.kt` | DashScope `multimodal-generation` 接口；模型 `qwen-vl-max`；图片本地压缩为 JPEG(85) → Base64 Data URL；Prompt 约束输出“初步诊断 / 影像表现 / 诊断建议”；OkHttp 连接/读写超时统一 90 s；解析 `output.choices[0].message.content[].text` |
| Qwen-VL-Max 阴道分泌物结构化判读 | `algorithm/huxin_algo/vaginal.py` | Prompt 强制返回固定 7 字段 JSON（清洁度/白细胞/上皮细胞/线索细胞/真菌/滴虫/诊断）；带 JSON 容错解析（去掉 markdown 代码块、截取 `{}` 区间） |
| 统一推理 CLI | `algorithm/infer.py` | `--module ctc\|pcr\|protein\|vaginal\|fluorescence`；JSON 输出 + `--protocol` 生成板端协议行；`--debug-image` 输出可视化调试图 |
| CTC 显微检测基线 | `algorithm/huxin_algo/ctc.py` | 高斯背景估计 → 差分 → 阈值 + 形态学开运算 → 轮廓面积/圆度/长宽比/边缘过滤；支持视频抽帧统计（`stride`、`max-frames`）与 `--yolo-weights` 切换 YOLOv8 |
| 荧光芯片定量基线 | `algorithm/huxin_algo/fluorescence.py` | 芯片反应区网格 ROI（行列可配）→ ROI 中心平均灰度 → 最暗 ROI 作本底 → 差值阈值判定阳性区；输出各 ROI 强度与阳性编号 |
| 阴道分泌物离线 CV 基线 | `algorithm/huxin_algo/vaginal.py` | 高斯背景差分统计高亮颗粒数/占比，不做临床诊断；无 API Key 时自动回退该后端 |
| 结果协议适配层 | `algorithm/huxin_algo/protocol.py` | 输出 `PCR/PROTEIN/VAGINAL/CTC:RESULT:` 文本行，字段与 `detector/my_server.py` 模拟分支一致，可直接替换 |
| 冒烟测试 | `algorithm/tests/smoke_test.py` | CTC 单帧检测、荧光合成 1×4 芯片阳性区判定、阴道分泌物本地基线三条用例，全部通过 |

**本地实测输出（示例数据，不代表临床准确率）**：

- CTC 单帧：`cell_count=88`（`sample_data/ctc_raw_frame.jpg`，1440×1080）
- CTC 视频（原始 AVI，`--stride 100 --max-frames 3`）：每视野候选细胞数 90–118
- 荧光合成测试：`positive_rois=[4], result=阳性`
- 阴道分泌物本地基线：`bright_object_count=74`

---

## 3. 文档口径的方案与指标

> 来自 `docs/作品材料/05-3 作品报告.docx`、`docs/作品材料/答辩问题与技术说明.docx`；对应原始训练/推理代码与权重未在 E 盘资料中找到，指标尚未在仓库内复现。

| 模块 | 文档方案 | 文档口径指标 | 当前仓库状态 |
|---|---|---|---|
| 核酸检测 | LAMP + 荧光成像，反应区强度定量 | 荧光分析约 91.4% | ROI 定量基线已实现；真实荧光芯片图与标定参数待补 |
| 蛋白质检测 | 九反应槽蛋白芯片 + 双抗体夹心 FITC 荧光 | 同上 | 复用荧光基线 |
| 阴道分泌物 | 显微图像 + 多模态大模型判读 | 约 75% | 本地 CV 基线 + Qwen-VL-Max 双后端已实现 |
| 液体活检 CTC | 微流控显微视频 + YOLOv8 检测计数 | 约 85% | OpenCV 基线已实现；YOLOv8 权重与训练代码待补 |
| 医学影像辅助诊断 | 钼靶/超声/MRI/阴道镜影像 → Qwen-VL-Max | 与病理金标准一致率 ≥92% | 医生端大模型调用链已实现 |
| 多模态融合 | 生化定量 + 影像特征 + 大模型联合风险评估 | 综合识别正确率约 85% | 架构与字段已预留；融合逻辑待补 |

---

## 4. AI Infra 关注点

### 4.1 推理服务与接口工程

- **多模态请求封装**：Android 端统一在 `ApiClient` 中配置 90 s 超时、日志拦截器与 Retrofit 实例；请求体为 `{model, input: {messages: [{role, content: [{image}, {text}]}]}}`，与 DashScope 原生协议对齐。
- **提示词工程与输出约束**：将诊断输出拆为固定字段；对阴道分泌物要求返回 JSON 并用正则容错解析，降低大模型自由文本导致的下游解析失败。
- **双后端与回退**：`--backend auto` 根据是否存在 `DASHSCOPE_API_KEY` 自动选择 Qwen 或本地 CV 基线，避免离线/无 Key 环境不可用。
- **模型可替换**：`--yolo-weights` 切换 YOLOv8；`--qwen-model` 可切换 DashScope 模型名；权重与 API Key 通过参数/环境变量注入，不写入代码。

### 4.2 边缘部署与模型优化（规划项）

| 方向 | 计划 |
|---|---|
| 模型转换 | YOLOv8 → ONNX → RKNN（`rknn-toolkit2`），INT8 量化与校准集准备 |
| 边缘运行时 | RK3576 NPU 通过 `rknnlite` 加载 `.rknn`，与 OpenCV 预处理串联；保留 CPU 回退 |
| 性能观测 | 增加单帧耗时、内存占用、NPU 利用率打点；对视频抽帧做异步队列/丢帧策略 |
| 服务化 | 将 `infer.py` 封装为本地推理服务（HTTP/gRPC），支持并发请求与结果缓存 |
| 批处理 | 对离线视频/多帧图像做 batch 推理（ONNX Runtime / RKNN 兼容） |
| 评测体系 | 引入标注数据后输出 Precision/Recall/mAP、混淆矩阵、单帧延迟与吞吐 |

### 4.3 数据与评测

- **数据资产**：E 盘 `护馨/微流控数据集` 含 8 张 BMP（1440×1080）+ 32 个 AVI（约 1.3 GB），为海康工业相机原始采集；仓库保留 5 张轻量示例图用于冒烟与演示。
- **数据管线**：`sample_data/README.md` 记录来源与转换方式；`infer.py --debug-image` 可快速生成可视化复核图。
- **评测现状**：仓库只有冒烟测试（验证链路与字段），尚无标注数据上的精度评测；文档中的准确率口径已单独列在 `docs/测试与指标/README.md`，明确标注来源与未复现状态。

---

## 5. 面试可能追问的技术细节（速查）

| 问题 | 回答要点（基于当前真实代码） |
|---|---|
| 为什么不用本地大模型？ | RK3576 内存/算力有限，部署多模态大模型效果与延迟不可控；采用边缘轻量 CV + 云端 Qwen-VL-Max 的混合架构，离线时回退本地 CV 基线 |
| CTC 基线怎么做的？ | 灰度图减去大尺度高斯背景突出小尺寸亮目标 → Otsu 风格固定阈值 + 3×3 椭形开运算 → 面积 8–800 px²、圆度 ≥0.3、长宽比 0.35–2.8、边缘 5 px 过滤 → 每视野计数 |
| 为什么输出是每视野而不是 cells/7.5mL？ | 没有进样体积标定；将细胞计数换算为临床单位需要结合流速/体积，因此协议字段如实写 `cells/视野` |
| 荧光分析为什么 CT 值写 N/A？ | 成像法测的是终点荧光强度，不是 qPCR 扩增曲线，无法得到 CT；蛋白浓度也需要标准曲线，因此在协议中如实标注 N/A |
| 大模型输出不稳定怎么办？ | 固定 JSON 字段 Prompt + 容错解析 + 字段级默认值“无法判断”；后续可在服务端加 JSON Schema 校验与重试 |
| 如何替换成 YOLOv8/RKNN 模型？ | `ctc.py` 已预留 `--yolo-weights` 后端；RKNN 路线为导出 ONNX → rknn-toolkit2 转换量化 → rknnlite 运行，输入输出与 `detect_cells` 对齐即可复用 `protocol.py` |
| 采样与视频处理？ | 视频按 `stride` 抽帧、`max_frames` 限制帧数；单帧/抽帧结果聚合为均值/中位数/最大最小值 |
| 模型权重怎么管理？ | 不入 Git，放 GitHub Releases 或 Git LFS；`.gitignore` 已排除 `.pt/.onnx/.rknn/.bin` 等 |
| 敏感信息如何保护？ | 代码中 API Key 已脱敏为 `YOUR_DASHSCOPE_API_KEY`；数据库口令改占位符；模型与密钥通过环境变量/参数注入 |

---

## 6. 相关文件

- 推理入口：[`algorithm/infer.py`](../algorithm/infer.py)
- 算法模块：[`algorithm/huxin_algo/`](../algorithm/huxin_algo/)
- 冒烟测试：[`algorithm/tests/smoke_test.py`](../algorithm/tests/smoke_test.py)
- 算法说明：[`algorithm/README.md`](../algorithm/README.md)
- 指标文档：[`docs/测试与指标/README.md`](测试与指标/README.md)
- 医生端大模型调用：[`android/doctor-app/app/src/main/java/com/geeksville/mesh/network/`](../android/doctor-app/app/src/main/java/com/geeksville/mesh/network/)
