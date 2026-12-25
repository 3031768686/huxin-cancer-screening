#!/usr/bin/env python3
"""参考实现冒烟测试：直接运行 `python tests/smoke_test.py`。"""

from __future__ import annotations

import os
import sys
import tempfile

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
ALGO_ROOT = os.path.dirname(HERE)
sys.path.insert(0, ALGO_ROOT)

from huxin_algo import ctc, fluorescence, protocol, vaginal  # noqa: E402
from huxin_algo.io_utils import imwrite  # noqa: E402

SAMPLE = os.path.join(ALGO_ROOT, "sample_data")


def test_ctc() -> None:
    img = os.path.join(SAMPLE, "ctc_raw_frame.jpg")
    res = ctc.analyze_image(img)
    assert res["module"] == "CTC"
    assert 20 <= res["cell_count"] <= 300, res["cell_count"]
    line = protocol.format_ctc(res)
    assert line.startswith("CTC:RESULT:") and "cells/视野" in line
    print(f"[PASS] CTC 单帧检测: cell_count={res['cell_count']}")


def test_fluorescence() -> None:
    # 构造 1x4 合成芯片图：前 3 个反应区为低信号，第 4 个为强信号
    canvas = np.full((200, 800), 40, dtype=np.uint8)
    canvas[40:160, 620:780] = 130
    with tempfile.TemporaryDirectory() as td:
        path = os.path.join(td, "synthetic_chip.png")
        imwrite(path, canvas)
        res = fluorescence.analyze_fluorescence(path, rows=1, cols=4, threshold=10.0)
    assert res["positive_rois"] == [4], res["positive_rois"]
    assert res["result"] == "阳性"
    pcr_line = protocol.format_fluorescence(res, "pcr")
    protein_line = protocol.format_fluorescence(res, "protein")
    assert pcr_line.startswith("PCR:RESULT:") and "结果: 阳性" in pcr_line
    assert protein_line.startswith("PROTEIN:RESULT:") and "结果: 阳性" in protein_line
    print(f"[PASS] 荧光芯片合成测试: positive_rois={res['positive_rois']}, result={res['result']}")


def test_vaginal_local() -> None:
    img = os.path.join(SAMPLE, "vaginal_microscopy_01.png")
    res = vaginal.analyze_vaginal_local(img)
    assert res["backend"] == "local-cv-baseline"
    assert "bright_object_count" in res["metrics"]
    line = protocol.format_vaginal(res)
    assert line.startswith("VAGINAL:RESULT:") and "清洁度" in line and "诊断" in line
    print(f"[PASS] 阴道分泌物本地基线: objects={res['metrics']['bright_object_count']}")


if __name__ == "__main__":
    test_ctc()
    test_fluorescence()
    test_vaginal_local()
    print("All smoke tests passed.")
