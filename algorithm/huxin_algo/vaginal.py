"""阴道分泌物显微图像分析参考实现。

两种后端：
1. `qwen`：调用阿里云 DashScope Qwen-VL-Max 图文多模态接口，返回结构化字段
   （与医生端 App 的 MedicalImageFragment 调用方式一致）。
2. `local`：无 API Key 时的离线 CV 基线，仅输出客观形态统计（高亮颗粒数、覆盖率），
   不给出临床分级/诊断，相关字段标注“待复核”。

注意：本项目为竞赛演示作品，任何输出均需医生复核，不构成医疗诊断依据。
"""

from __future__ import annotations

import base64
import json
import os
import re

import cv2
import numpy as np

from .io_utils import imread, imwrite

QWEN_ENDPOINT = "https://dashscope.aliyuncs.com/api/v1/services/aigc/multimodal-generation/generation"
FIELDS = ["清洁度", "白细胞", "上皮细胞", "线索细胞", "真菌", "滴虫", "诊断"]

PROMPT = (
    "你是一名妇科检验辅助分析助手。请分析这张阴道分泌物显微镜图像，判断清洁度、白细胞、"
    "上皮细胞、线索细胞、真菌、滴虫以及可能的诊断。\n"
    "只返回一个 JSON 对象，不要输出 markdown 代码块或额外解释，字段必须为：\n"
    '{"清洁度": "...", "白细胞": "...", "上皮细胞": "...", "线索细胞": "...", '
    '"真菌": "...", "滴虫": "...", "诊断": "..."}\n'
    "若某项无法判断，请填写“无法判断”。"
)


def _image_to_data_url(path: str) -> str:
    img = imread(path)
    ok, buf = cv2.imencode(".jpg", img, [cv2.IMWRITE_JPEG_QUALITY, 85])
    if not ok:
        raise ValueError(f"图片编码失败: {path}")
    mime = "image/png" if path.lower().endswith(".png") else "image/jpeg"
    return f"data:{mime};base64,{base64.b64encode(buf.tobytes()).decode('ascii')}"


def _parse_json_fields(text: str) -> dict:
    cleaned = text.strip()
    cleaned = re.sub(r"^```(?:json)?\s*", "", cleaned)
    cleaned = re.sub(r"\s*```$", "", cleaned)
    start, end = cleaned.find("{"), cleaned.rfind("}")
    if start != -1 and end != -1 and end > start:
        try:
            data = json.loads(cleaned[start : end + 1])
            if isinstance(data, dict):
                return {k: str(data.get(k, "无法判断")) for k in FIELDS}
        except json.JSONDecodeError:
            pass
    return {
        "清洁度": "无法判断",
        "白细胞": "无法判断",
        "上皮细胞": "无法判断",
        "线索细胞": "无法判断",
        "真菌": "无法判断",
        "滴虫": "无法判断",
        "诊断": cleaned[:500] if cleaned else "无法判断",
    }


def analyze_vaginal_qwen(
    path: str,
    api_key: str | None = None,
    model: str = "qwen-vl-max",
    timeout: int = 90,
) -> dict:
    """调用 DashScope Qwen-VL-Max 进行多模态辅助判读。"""
    api_key = api_key or os.environ.get("DASHSCOPE_API_KEY")
    if not api_key:
        raise ValueError("未提供 DashScope API Key（--qwen-api-key 或环境变量 DASHSCOPE_API_KEY）")

    try:
        import requests
    except Exception as exc:  # pragma: no cover
        raise RuntimeError("调用 Qwen 需要 requests: pip install requests") from exc

    payload = {
        "model": model,
        "input": {
            "messages": [
                {
                    "role": "user",
                    "content": [{"image": _image_to_data_url(path)}, {"text": PROMPT}],
                }
            ]
        },
    }
    resp = requests.post(
        QWEN_ENDPOINT,
        headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"},
        json=payload,
        timeout=timeout,
    )
    if resp.status_code != 200:
        raise RuntimeError(f"Qwen 接口返回 {resp.status_code}: {resp.text[:500]}")

    body = resp.json()
    choices = body.get("output", {}).get("choices", [])
    text = ""
    if choices:
        content = choices[0].get("message", {}).get("content", [])
        if isinstance(content, list):
            for item in content:
                if isinstance(item, dict) and "text" in item:
                    text += str(item["text"])
        elif isinstance(content, str):
            text = content

    fields = _parse_json_fields(text)
    return {
        "module": "VAGINAL",
        "backend": "qwen-vl-max",
        "model": model,
        "input": path,
        "fields": fields,
        "raw_text": text,
        "note": "大模型辅助分析结果，仅供辅助参考，必须由执业医师复核，不构成诊断依据。",
    }


def analyze_vaginal_local(path: str, debug_image: str | None = None) -> dict:
    """离线 CV 基线：仅统计显微图像中的高亮颗粒与覆盖比例，不做临床诊断。"""
    image = imread(path)
    gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY) if image.ndim == 3 else image
    h, w = gray.shape[:2]

    background = cv2.GaussianBlur(gray, (0, 0), 25)
    diff = cv2.subtract(gray, background)
    _, mask = cv2.threshold(diff, 10, 255, cv2.THRESH_BINARY)
    kernel = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (3, 3))
    mask = cv2.morphologyEx(mask, cv2.MORPH_OPEN, kernel)

    contours, _ = cv2.findContours(mask, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
    objects = []
    for c in contours:
        area = cv2.contourArea(c)
        if 15 <= area <= 5000:
            x, y, bw, bh = cv2.boundingRect(c)
            objects.append({"bbox": [int(x), int(y), int(bw), int(bh)], "area": round(float(area), 1)})

    bright_ratio = float(np.count_nonzero(mask)) / float(h * w)
    count = len(objects)

    if debug_image:
        out = image.copy()
        for obj in objects:
            x, y, bw, bh = obj["bbox"]
            cv2.rectangle(out, (x, y), (x + bw, y + bh), (0, 0, 255), 1)
        imwrite(debug_image, out)

    return {
        "module": "VAGINAL",
        "backend": "local-cv-baseline",
        "input": path,
        "image_size": [int(w), int(h)],
        "metrics": {
            "bright_object_count": count,
            "bright_area_ratio": round(bright_ratio, 4),
        },
        "objects": objects[:200],
        "fields": {
            "清洁度": "待复核（本地 CV 基线不提供临床分级）",
            "白细胞": f"高亮颗粒 {count} 个（需按视野面积折算）",
            "上皮细胞": f"高亮区域占比 {bright_ratio:.2%}",
            "线索细胞": "待复核",
            "真菌": "待复核",
            "滴虫": "待复核",
            "诊断": "需医师或 Qwen-VL-Max 复核",
        },
        "note": (
            "本地 CV 基线只做客观形态统计，不具备临床诊断能力；"
            "配置 DASHSCOPE_API_KEY 后可使用 --backend qwen 获得大模型辅助判读。"
        ),
    }
