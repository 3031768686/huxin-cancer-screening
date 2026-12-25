# sample_data —— 最小示例数据

仅用于演示推理入口的输入格式，**不是完整数据集，也不可用于模型训练/准确率评测**。

| 文件 | 来源 | 说明 |
|---|---|---|
| `ctc_raw_frame.jpg` | `护馨/微流控数据集/Video_20250410162812811.avi` 第 0 帧 | 原始 CTC 微流控显微视频帧（1440×1080），推荐用于 `infer.py --module ctc` 演示 |
| `ctc_microfluidic_01.jpg`、`ctc_microfluidic_02.jpg` | `护馨/微流控数据集/Image_20250410*.bmp`（PIL 转码，质量 88） | 微流控通道静态显微图，1440×1080 |
| `vaginal_microscopy_01.png`、`vaginal_microscopy_02.png` | `新一代/阴道分泌物1.png`、`阴道分泌物2.png` | 阴道分泌物显微图像示例 |

完整数据集（原始 BMP + AVI 视频，约 1.3 GB）保留在 E 盘，如需公开请上传网盘/Releases 并在 `algorithm/README.md` 贴链接。

## 快速试用

```bash
cd algorithm
python infer.py --module ctc --input sample_data/ctc_raw_frame.jpg --protocol
python infer.py --module vaginal --input sample_data/vaginal_microscopy_01.png --protocol
```
