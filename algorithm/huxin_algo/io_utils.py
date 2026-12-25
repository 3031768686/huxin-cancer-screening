"""图像 / 视频读取工具（兼容 Windows 中文路径）。"""

from __future__ import annotations

import os
import shutil
import tempfile

import cv2
import numpy as np


def imread(path: str) -> np.ndarray:
    """读取图片，支持中文路径；读取失败抛出 FileNotFoundError。"""
    if not os.path.isfile(path):
        raise FileNotFoundError(f"文件不存在: {path}")
    data = np.fromfile(path, dtype=np.uint8)
    img = cv2.imdecode(data, cv2.IMREAD_COLOR)
    if img is None:
        raise ValueError(f"无法解码图片: {path}")
    return img


def imwrite(path: str, img: np.ndarray) -> None:
    """写入图片，支持中文路径。"""
    os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    ext = os.path.splitext(path)[1] or ".jpg"
    ok, buf = cv2.imencode(ext, img)
    if not ok:
        raise ValueError(f"无法编码图片: {path}")
    buf.tofile(path)


def iter_video_frames(path: str, stride: int = 15, max_frames: int | None = 120):
    """按步长抽帧迭代视频，产出 (frame_index, frame)。

    Windows 下 VideoCapture 对中文路径支持不佳，必要时复制到临时英文路径再打开。
    """
    if not os.path.isfile(path):
        raise FileNotFoundError(f"文件不存在: {path}")

    tmp_path = None
    src = path
    if any(ord(ch) > 127 for ch in path):
        fd, tmp_path = tempfile.mkstemp(suffix=os.path.splitext(path)[1] or ".mp4")
        os.close(fd)
        shutil.copy2(path, tmp_path)
        src = tmp_path

    cap = cv2.VideoCapture(src)
    if not cap.isOpened():
        if tmp_path:
            os.remove(tmp_path)
        raise ValueError(f"无法打开视频: {path}")

    try:
        idx = 0
        yielded = 0
        while True:
            ok, frame = cap.read()
            if not ok:
                break
            if idx % max(1, stride) == 0:
                yield idx, frame
                yielded += 1
                if max_frames is not None and yielded >= max_frames:
                    break
            idx += 1
    finally:
        cap.release()
        if tmp_path and os.path.exists(tmp_path):
            os.remove(tmp_path)
