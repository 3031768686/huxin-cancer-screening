#!/usr/bin/env python3
"""护馨项目 —— 检测算法参考实现统一入口。

示例：
    # CTC 单张图像（传统视觉基线）
    python infer.py --module ctc --input sample_data/ctc_raw_frame.jpg --protocol

    # CTC 视频抽帧计数
    python infer.py --module ctc --input raw.avi --stride 30 --max-frames 60

    # 核酸检测（荧光芯片 ROI 网格 1x4）
    python infer.py --module pcr --input chip.png --roi-grid 1x4 --threshold 12 --protocol

    # 阴道分泌物（本地 CV 基线；配置 DASHSCOPE_API_KEY 后可加 --backend qwen）
    python infer.py --module vaginal --input sample_data/vaginal_microscopy_01.png --protocol

说明：本入口是补充的工程复现基线，不代表原参赛项目提交的算法与权重；
所有输出仅用于演示，不构成医疗诊断依据。
"""

from __future__ import annotations

import argparse
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from huxin_algo import ctc, fluorescence, protocol, vaginal  # noqa: E402
from huxin_algo.io_utils import imread  # noqa: E402

VIDEO_EXTS = {".avi", ".mp4", ".mov", ".mkv", ".m4v"}


def parse_args() -> argparse.Namespace:
    p = argparse.ArgumentParser(description="护馨检测算法参考实现（工程复现基线）")
    p.add_argument("--module", required=True, choices=["ctc", "pcr", "protein", "vaginal", "fluorescence"])
    p.add_argument("--input", required=True, help="输入图像或视频路径")
    p.add_argument("--protocol", action="store_true", help="同时输出板端文本协议行")
    p.add_argument("--debug-image", default=None, help="保存带标注的调试图")

    # CTC
    p.add_argument("--threshold", type=float, default=None, help="对比度/荧光阈值")
    p.add_argument("--yolo-weights", default=None, help="可选 YOLOv8 权重（*.pt/*.onnx）")
    p.add_argument("--conf", type=float, default=0.25, help="YOLO 置信度阈值")
    p.add_argument("--stride", type=int, default=15, help="视频抽帧步长")
    p.add_argument("--max-frames", type=int, default=120, help="最多分析帧数")

    # 荧光芯片
    p.add_argument("--roi-grid", default="1x4", help="ROI 网格，形如 1x4、2x3")

    # 阴道分泌物
    p.add_argument("--backend", default="auto", choices=["auto", "local", "qwen"], help="阴道分泌物后端")
    p.add_argument("--qwen-api-key", default=None, help="DashScope API Key（默认读 DASHSCOPE_API_KEY）")
    p.add_argument("--qwen-model", default="qwen-vl-max")
    return p.parse_args()


def parse_grid(text: str) -> tuple[int, int]:
    rows, cols = text.lower().replace("×", "x").split("x")
    rows, cols = int(rows), int(cols)
    if rows < 1 or cols < 1:
        raise ValueError("--roi-grid 行列数必须 >= 1")
    return rows, cols


def main() -> int:
    args = parse_args()
    module = args.module
    path = args.input
    result: dict

    if module == "ctc":
        ext = os.path.splitext(path)[1].lower()
        if ext in VIDEO_EXTS:
            result = ctc.analyze_video(
                path,
                stride=args.stride,
                max_frames=args.max_frames,
                yolo_weights=args.yolo_weights,
                conf=args.conf,
                debug_image=args.debug_image,
                **({"threshold": args.threshold} if args.threshold is not None else {}),
            )
        else:
            result = ctc.analyze_image(
                path,
                yolo_weights=args.yolo_weights,
                conf=args.conf,
                debug_image=args.debug_image,
                **({"threshold": args.threshold} if args.threshold is not None else {}),
            )
        protocol_line = protocol.format_ctc(result)

    elif module in ("pcr", "protein", "fluorescence"):
        rows, cols = parse_grid(args.roi_grid)
        result = fluorescence.analyze_fluorescence(
            path,
            rows=rows,
            cols=cols,
            threshold=10.0 if args.threshold is None else args.threshold,
            debug_image=args.debug_image,
        )
        protocol_line = protocol.format_fluorescence(result, "pcr" if module == "pcr" else "protein")

    else:  # vaginal
        imread(path)  # 校验文件可读
        backend = args.backend
        if backend == "auto":
            backend = "qwen" if (args.qwen_api_key or os.environ.get("DASHSCOPE_API_KEY")) else "local"
        if backend == "qwen":
            result = vaginal.analyze_vaginal_qwen(path, api_key=args.qwen_api_key, model=args.qwen_model)
        else:
            result = vaginal.analyze_vaginal_local(path, debug_image=args.debug_image)
        protocol_line = protocol.format_vaginal(result)

    print(json.dumps(result, ensure_ascii=False, indent=2))
    if args.protocol:
        print("\n" + protocol_line)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
