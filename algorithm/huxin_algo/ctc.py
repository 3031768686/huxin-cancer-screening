"""CTC（液体活检）检测参考实现。

后端：
1. 默认 `classical`：OpenCV 传统视觉（背景差分 + 形态学 + 轮廓几何筛选），
   在微流控显微图像/视频中检测小尺寸细胞候选目标，给出每视野计数。
2. 可选 `yolo`：当安装 ultralytics 并提供 YOLOv8 权重时，用模型推理替换。

注意：这是工程复现基线，不是原参赛项目的 YOLOv8 训练/推理代码；
输出为每视野细胞候选数，不等价于临床 `cells/7.5mL` 定量（需结合实际进样体积换算）。
"""

from __future__ import annotations

import statistics

import cv2
import numpy as np

from .io_utils import imread, iter_video_frames


DEFAULT_PARAMS = {
    "threshold": 8,        # 局部对比度阈值（0-255 灰度差）
    "min_area": 8,         # 细胞候选最小面积（px²）
    "max_area": 800,       # 细胞候选最大面积（px²）
    "min_circularity": 0.30,
    "min_aspect": 0.35,
    "max_aspect": 2.80,
    "border_margin": 5,    # 忽略贴近画面边缘的候选（通道壁干扰）
}


def detect_cells(image: np.ndarray, **kwargs) -> list[dict]:
    """传统视觉检测小尺寸细胞候选目标，返回检测框列表。"""
    p = {**DEFAULT_PARAMS, **kwargs}
    gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY) if image.ndim == 3 else image

    # 大尺度高斯估计局部背景，做差分突出小尺寸亮目标（细胞）
    background = cv2.GaussianBlur(gray, (0, 0), 15)
    diff = cv2.subtract(gray, background)

    _, mask = cv2.threshold(diff, int(p["threshold"]), 255, cv2.THRESH_BINARY)
    kernel = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (3, 3))
    mask = cv2.morphologyEx(mask, cv2.MORPH_OPEN, kernel)

    contours, _ = cv2.findContours(mask, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
    h, w = gray.shape[:2]
    margin = int(p["border_margin"])
    detections: list[dict] = []

    for contour in contours:
        area = cv2.contourArea(contour)
        if not (p["min_area"] <= area <= p["max_area"]):
            continue
        perimeter = cv2.arcLength(contour, True)
        circularity = 4 * np.pi * area / (perimeter * perimeter) if perimeter > 0 else 0.0
        if circularity < p["min_circularity"]:
            continue
        x, y, bw, bh = cv2.boundingRect(contour)
        aspect = bw / float(bh) if bh else 0.0
        if not (p["min_aspect"] <= aspect <= p["max_aspect"]):
            continue
        if x < margin or y < margin or x + bw > w - margin or y + bh > h - margin:
            continue

        cmask = np.zeros(gray.shape, np.uint8)
        cv2.drawContours(cmask, [contour], -1, 255, -1)
        contrast = float(cv2.mean(diff, mask=cmask)[0])
        detections.append(
            {
                "bbox": [int(x), int(y), int(bw), int(bh)],
                "area": round(float(area), 1),
                "circularity": round(float(circularity), 3),
                "contrast": round(contrast, 2),
                "centroid": [int(x + bw / 2), int(y + bh / 2)],
            }
        )

    # 按面积从大到小排序，便于复核
    detections.sort(key=lambda d: -d["area"])
    return detections


def annotate_detections(image: np.ndarray, detections: list[dict]) -> np.ndarray:
    """在图像上绘制检测结果，用于调试/演示。"""
    out = image.copy()
    for d in detections:
        x, y, w, h = d["bbox"]
        cv2.rectangle(out, (x, y), (x + w, y + h), (0, 200, 0), 1)
        cx, cy = d["centroid"]
        cv2.circle(out, (cx, cy), max(w, h) // 2 + 3, (0, 0, 255), 1)
    cv2.putText(
        out,
        f"cells: {len(detections)}",
        (12, 28),
        cv2.FONT_HERSHEY_SIMPLEX,
        0.8,
        (0, 0, 255),
        2,
        cv2.LINE_AA,
    )
    return out


def _detect_yolo(image: np.ndarray, weights: str, conf: float = 0.25) -> tuple[list[dict], dict]:
    """可选 YOLOv8 后端（需安装 ultralytics 并提供权重）。"""
    try:
        from ultralytics import YOLO  # type: ignore
    except Exception as exc:  # pragma: no cover - 依赖缺失分支
        raise RuntimeError(
            "使用 YOLO 后端需要先安装 ultralytics 并准备权重（*.pt/*.onnx）: pip install ultralytics"
        ) from exc

    model = YOLO(weights)
    result = model.predict(image, conf=conf, verbose=False)[0]
    names = getattr(result, "names", {}) or {}
    detections: list[dict] = []
    class_counts: dict[str, int] = {}
    boxes = getattr(result, "boxes", None)
    if boxes is not None:
        for box, cls_id, score in zip(boxes.xyxy.cpu().numpy(), boxes.cls.cpu().numpy(), boxes.conf.cpu().numpy()):
            x1, y1, x2, y2 = [int(v) for v in box]
            name = str(names.get(int(cls_id), int(cls_id)))
            class_counts[name] = class_counts.get(name, 0) + 1
            detections.append(
                {
                    "bbox": [x1, y1, x2 - x1, y2 - y1],
                    "class": name,
                    "confidence": round(float(score), 3),
                    "centroid": [int((x1 + x2) / 2), int((y1 + y2) / 2)],
                }
            )
    return detections, class_counts


def analyze_image(
    path: str,
    yolo_weights: str | None = None,
    conf: float = 0.25,
    debug_image: str | None = None,
    **params,
) -> dict:
    """分析单张显微图像。"""
    image = imread(path)
    h, w = image.shape[:2]

    if yolo_weights:
        detections, class_counts = _detect_yolo(image, yolo_weights, conf=conf)
        backend = "yolo"
        extra = {"class_counts": class_counts}
    else:
        detections = detect_cells(image, **params)
        backend = "classical-cv-baseline"
        extra = {}

    if debug_image:
        from .io_utils import imwrite

        imwrite(debug_image, annotate_detections(image, detections))

    return {
        "module": "CTC",
        "backend": backend,
        "input": path,
        "image_size": [w, h],
        "cell_count": len(detections),
        "detections": detections[:200],
        "note": (
            "CV 基线输出为单视野细胞候选数，不等价于临床 cells/7.5mL；"
            "若使用 YOLO 后端则按检测框计数。结果仅供工程演示，需医生复核。"
        ),
        **extra,
    }


def analyze_video(
    path: str,
    stride: int = 15,
    max_frames: int = 120,
    yolo_weights: str | None = None,
    conf: float = 0.25,
    debug_image: str | None = None,
    **params,
) -> dict:
    """抽帧分析显微视频，汇总每帧细胞候选计数。"""
    per_frame: list[dict] = []
    debug_frame = None
    for idx, frame in iter_video_frames(path, stride=stride, max_frames=max_frames):
        if yolo_weights:
            detections, _ = _detect_yolo(frame, yolo_weights, conf=conf)
        else:
            detections = detect_cells(frame, **params)
        per_frame.append({"frame": idx, "cell_count": len(detections)})
        if debug_image and debug_frame is None:
            from .io_utils import imwrite

            debug_frame = annotate_detections(frame, detections)
            imwrite(debug_image, debug_frame)

    counts = [x["cell_count"] for x in per_frame]
    if not counts:
        raise ValueError(f"视频未读取到任何帧: {path}")

    return {
        "module": "CTC",
        "backend": "yolo" if yolo_weights else "classical-cv-baseline",
        "input": path,
        "frames_analyzed": len(counts),
        "stride": stride,
        "per_frame": per_frame,
        "mean_count": round(float(statistics.mean(counts)), 2),
        "median_count": round(float(statistics.median(counts)), 2),
        "max_count": int(max(counts)),
        "min_count": int(min(counts)),
        "note": (
            "视频分析为抽帧统计（默认 stride=15），计数单位是每视野候选细胞数，"
            "不是 cells/7.5mL；结果仅供工程演示，需医生复核。"
        ),
    }
