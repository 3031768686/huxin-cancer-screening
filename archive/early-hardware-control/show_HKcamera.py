# -*- coding: utf-8 -*-
# 导入所有需要的库
import cv2
import numpy as np
import sys
import os
from ctypes import *

# ====================================================================
# 1. 设置SDK库路径
#    请根据您的树莓派系统架构，确保下面只有一行是有效的
# ====================================================================

# 如果您是64位系统 (aarch64), 使用这一行
sys.path.append("/opt/MVS/Samples/aarch64/Python/MvImport")

# 如果您是32位系统 (armhf), 请注释掉上面那行, 并取消下面这行的注释
# sys.path.append("/opt/MVS/Samples/armhf/Python/MvImport")

# 从SDK中导入相机控制类
from MvCameraControl_class import *


def main():
    """
    主函数：连接相机、设置参数、取流并显示
    """
    
    # ====================================================================
    # 2. 查找并连接相机
    # ====================================================================
    
    # 枚举所有连接的设备
    deviceList = MV_CC_DEVICE_INFO_LIST()
    tlayerType = MV_GIGE_DEVICE | MV_USB_DEVICE
    ret = MvCamera.MV_CC_EnumDevices(tlayerType, deviceList)
    if ret != 0:
        print(f"错误：枚举设备失败！错误码 [0x{ret:x}]")
        return

    if deviceList.nDeviceNum == 0:
        print("提示：未找到任何设备！请检查相机是否已连接，或尝试重新插拔。")
        return

    print(f"成功找到 {deviceList.nDeviceNum} 个设备")

    # 使用找到的第一个设备创建相机实例
    cam = MvCamera()
    stDeviceList = cast(deviceList.pDeviceInfo[0], POINTER(MV_CC_DEVICE_INFO)).contents
    ret = cam.MV_CC_CreateHandle(stDeviceList)
    if ret != 0:
        print(f"错误：创建相机句柄失败！错误码 [0x{ret:x}]")
        return

    # 打开设备
    ret = cam.MV_CC_OpenDevice(MV_ACCESS_Exclusive, 0)
    if ret != 0:
        print(f"错误：打开设备失败！错误码 [0x{ret:x}]")
        return
    print("提示：相机已成功打开。")

    # ====================================================================
    # 3. 设置相机参数 (连续采集模式)
    # ====================================================================
    
    # 将触发模式设置为 "Off"，即连续采集模式
    cam.MV_CC_SetEnumValue("TriggerMode", MV_TRIGGER_MODE_OFF)

    # 开始取流
    ret = cam.MV_CC_StartGrabbing()
    if ret != 0:
        print(f"错误：开始取流失败！错误码 [0x{ret:x}]")
        return
    print("提示：开始取流... 按键盘上的 'q' 键可退出预览。")

    # 为图像数据创建一个缓冲区
    stOutFrame = MV_FRAME_OUT() 
    memset(byref(stOutFrame), 0, sizeof(stOutFrame))

    # ====================================================================
    # 4. 循环取图并显示 (已包含防闪退逻辑)
    # ====================================================================
    
    try:
        while True:
            # 从相机获取一帧图像 (超时时间设置为1秒)
            ret = cam.MV_CC_GetImageBuffer(stOutFrame, 1000)
            if 0 == ret:
                # --- 图像格式转换 ---
                pixel_format = stOutFrame.stFrameInfo.enPixelType
                
                # 准备一个指针来访问图像数据
                p_data = (c_ubyte * stOutFrame.stFrameInfo.nFrameLen)()
                memmove(p_data, stOutFrame.pBufAddr, stOutFrame.stFrameInfo.nFrameLen)

                # 根据不同的像素格式进行解码
                # 黑白 Mono8
                if pixel_format == 0x01080001:
                    data_numpy = np.frombuffer(p_data, dtype=np.uint8)
                    image = data_numpy.reshape((stOutFrame.stFrameInfo.nHeight, stOutFrame.stFrameInfo.nWidth))
                # 彩色 BayerRG8
                elif pixel_format == 0x01100006:
                    data_numpy = np.frombuffer(p_data, dtype=np.uint8)
                    raw_image = data_numpy.reshape((stOutFrame.stFrameInfo.nHeight, stOutFrame.stFrameInfo.nWidth))
                    image = cv2.cvtColor(raw_image, cv2.COLOR_BAYER_RG2BGR)
                # 彩色 BayerBG8 (您的相机格式)
                elif pixel_format == 0x01080009:
                    data_numpy = np.frombuffer(p_data, dtype=np.uint8)
                    raw_image = data_numpy.reshape((stOutFrame.stFrameInfo.nHeight, stOutFrame.stFrameInfo.nWidth))
                    image = cv2.cvtColor(raw_image, cv2.COLOR_BAYER_BG2BGR)
                else:
                    # 如果遇到其他未支持的格式，则跳过
                    print(f"警告：暂不支持的像素格式: {hex(pixel_format)}，已跳过此帧。")
                    cam.MV_CC_FreeImageBuffer(stOutFrame)
                    continue

                # --- 使用OpenCV显示图像 ---
                cv2.imshow('Hikvision Camera Feed (Press "q" to quit)', image)
                
                # --- 退出逻辑 ---
                if cv2.waitKey(1) & 0xFF == ord('q'):
                    print("提示：检测到退出指令。")
                    break
                
                # 释放图像缓冲区，准备接收下一帧
                cam.MV_CC_FreeImageBuffer(stOutFrame)

            else:
                # 如果取图失败 (例如超时)，打印警告并继续尝试，而不是退出
                print(f"警告：获取图像失败，错误码[0x{ret:x}]，正在尝试恢复...")
                continue

    finally:
        # ====================================================================
        # 5. 程序退出前的清理工作
        # ====================================================================
        print("提示：正在停止取流并安全关闭相机...")
        cam.MV_CC_StopGrabbing()
        cam.MV_CC_CloseDevice()
        cam.MV_CC_DestroyHandle()
        cv2.destroyAllWindows()
        print("提示：程序已安全退出。")

# 程序主入口
if __name__ == "__main__":
    main()
