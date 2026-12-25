"""核酸 / 蛋白质荧光芯片分析参考实现。

流程：按芯片反应区网格切分 ROI → 取 ROI 中心区域平均灰度作为荧光强度 →
以最暗 ROI 作为本底基线 → 做差值与阈值判定 → 输出阳性/阴性与各反应区强度。

限制：荧光成像法属于定性/半定量分析，不能直接得到 qPCR 的 CT 值；
蛋白浓度需要标准曲线标定。当前为工程复现基线，阈值需在真实芯片图上重新标定。
"""

from __future__ import annotations

import cv2
import numpy as np

from .io_utils import imread, imwrite


def analyze_fluorescence(
    path: str,
    rows: int = 1,
    cols: int = 4,
    threshold: float = 10.0,
    margin_ratio: float = 0.2,
    debug_image: str | None = None,
) -> dict:
    """分析荧光芯片图像，返回各反应区强度与阴阳性结果。"""
    image = imread(path)
    gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY) if image.ndim == 3 else image
    h, w = gray.shape[:2]

    if rows < 1 or cols < 1:
        raise ValueError("ROI 网格行列数必须 >= 1")

    rows_edges = np.linspace(0, h, rows + 1).astype(int)
    cols_edges = np.linspace(0, w, cols + 1).astype(int)

    rois: list[dict] = []
    for r in range(rows):
        for c in range(cols):
            y1, y2 = rows_edges[r], rows_edges[r + 1]
            x1, x2 = cols_edges[c], cols_edges[c + 1]
            # 取反应区中心区域，避开芯片边框与反应槽边缘
            my = int((y2 - y1) * margin_ratio)
            mx = int((x2 - x1) * margin_ratio)
            cy1, cy2 = y1 + my, y2 - my
            cx1, cx2 = x1 + mx, x2 - mx
            if cy2 <= cy1 or cx2 <= cx1:
                cy1, cy2, cx1, cx2 = y1, y2, x1, x2
            roi = gray[cy1:cy2, cx1:cx2]
            mean_intensity = float(roi.mean())
            rois.append(
                {
                    "row": r,
                    "col": c,
                    "index": r * cols + c + 1,
                    "bbox": [int(cx1), int(cy1), int(cx2 - cx1), int(cy2 - cy1)],
                    "mean_intensity": round(mean_intensity, 2),
                }
            )

    baseline = min(x["mean_intensity"] for x in rois)
    for x in rois:
        delta = x["mean_intensity"] - baseline
        x["delta"] = round(delta, 2)
        x["positive"] = bool(delta >= threshold)

    positive_rois = [x["index"] for x in rois if x["positive"]]
    result = "阳性" if positive_rois else "阴性"

    if debug_image:
        out = cv2.cvtColor(gray, cv2.COLOR_GRAY2BGR)
        for x in rois:
            bx, by, bw, bh = x["bbox"]
            color = (0, 0, 255) if x["positive"] else (0, 200, 0)
            cv2.rectangle(out, (bx, by), (bx + bw, by + bh), color, 2)
            cv2.putText(
                out,
                f"#{x['index']} {x['mean_intensity']:.0f}",
                (bx + 4, by + 22),
                cv2.FONT_HERSHEY_SIMPLEX,
                0.6,
                color,
                2,
                cv2.LINE_AA,
            )
        imwrite(debug_image, out)

    return {
        "module": "FLUORESCENCE",
        "backend": "classical-cv-baseline",
        "input": path,
        "image_size": [int(w), int(h)],
        "roi_grid": [rows, cols],
        "threshold": threshold,
        "baseline": round(baseline, 2),
        "rois": rois,
        "positive_rois": positive_rois,
        "result": result,
        "note": (
            "基于反应区荧光强度的定性/半定量基线；CT 值与绝对浓度需对应仪器的 "
            "qPCR 曲线或标准曲线，当前输出 N/A。阈值需在真实芯片图上重新标定。"
        ),
    }
