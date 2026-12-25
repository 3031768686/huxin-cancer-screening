#!/usr/bin/env bash
# 项目依赖安装脚本（RK3576 / Armbian Ubuntu 24.04 aarch64）
# 用法: bash scripts/install_deps.sh
set -e

echo "[1/3] 安装系统依赖..."
sudo apt update
sudo apt install -y python3-pip python3-opencv python3-serial python3-numpy python3-flask

echo "[2/3] 安装 Python 依赖..."
# 若已通过 apt 安装，可跳过 pip；如 pip 报系统托管环境限制，请加 --break-system-packages 或使用 venv
pip3 install --break-system-packages -r "$(dirname "$0")/../detector/requirements.txt" || \
  pip3 install -r "$(dirname "$0")/../detector/requirements.txt"

echo "[3/3] 检查海康 MVS SDK..."
if [ -d /opt/MVS/Samples/aarch64/Python/MvImport ]; then
    echo "MVS SDK 已安装: $(ls /opt/MVS/Samples/aarch64/Python/MvImport | head -3 | tr '\n' ' ')"
else
    echo "未检测到 MVS SDK（/opt/MVS）。请从海康官网下载 Linux aarch64 版 MVS（3.0.1）并安装："
    echo "  sudo dpkg -i MVS-3.0.1_aarch64_20241128.deb"
fi

echo "[4/4] 检查串口权限..."
if id -nG "$USER" | grep -qw dialout; then
    echo "用户已在 dialout 组"
else
    echo "请执行: sudo usermod -aG dialout,video $USER  （重新登录后生效）"
fi
echo "完成。"
