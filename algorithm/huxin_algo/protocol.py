"""将算法输出格式化为板端 / 医生端 App 约定的文本协议。

字段格式参考 docs/开发板技术文档.md 第 3.1 节与 detector/my_server.py 的模拟结果分支。
"""

from __future__ import annotations

from datetime import datetime


def _clean(value) -> str:
    return str(value).replace(";", ",").replace("\n", " ").strip()


def format_ctc(result: dict) -> str:
    if "cell_count" in result:
        count = int(result["cell_count"])
    else:
        count = int(round(float(result.get("median_count", 0))))
    now = datetime.now().strftime("%H:%M")
    return (
        "CTC:RESULT:"
        "检测项目: 循环肿瘤细胞;"
        "检测方法: 微流控显微成像;"
        f"CTC数量: {count} cells/视野;"
        f"检测时间: {now}"
    )


def format_fluorescence(result: dict, module: str) -> str:
    module = module.lower()
    positive = result.get("positive_rois", [])
    state = "阳性" if positive else "阴性"
    detail = f"{result.get('roi_grid', [1, 4])[0]}x{result.get('roi_grid', [1, 4])[1]} ROI, 阳性区: {positive or '无'}"
    if module == "pcr":
        return (
            "PCR:RESULT:"
            f"检测项目: 核酸检测（{_clean(detail)}）;"
            "检测方法: LAMP+荧光成像;"
            f"结果: {state};"
            "CT值: N/A"
        )
    return (
        "PROTEIN:RESULT:"
        f"检测项目: 蛋白质检测（{_clean(detail)}）;"
        "检测方法: 双抗体夹心+荧光成像;"
        f"结果: {state};"
        "浓度: N/A"
    )


def format_vaginal(result: dict) -> str:
    fields = result.get("fields", {})
    keys = ["清洁度", "白细胞", "上皮细胞", "线索细胞", "真菌", "滴虫", "诊断"]
    parts = [f"{k}: {_clean(fields.get(k, '无法判断'))}" for k in keys]
    return "VAGINAL:RESULT:" + ";".join(parts)
