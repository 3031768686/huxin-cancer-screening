# coding=utf-8
import sys
import time
import threading
import numpy as np
import cv2

# --- 全局变量，用于管理相机状态和数据 ---
cam = None
is_grabbing = False
grabbing_thread = None
latest_frame = None # 存储BGR格式的图像
frame_lock = threading.Lock() # 锁，用于保护latest_frame的读写

# 确保MVS SDK路径已添加
try:
    sys.path.append("/opt/MVS/Samples/aarch64/Python/MvImport")
    from MvCameraControl_class import *
    MVS_SDK_LOADED = True
except ImportError:
    print("警告: 未能加载海康MVS SDK。工业相机功能将不可用。")
    print("请确保路径 '/opt/MVS/Samples/aarch64/Python/MvImport' 正确。")
    MVS_SDK_LOADED = False


def _grabbing_thread_func():
    """这是一个在后台运行的线程函数，用于持续从相机获取图像。"""
    global latest_frame, is_grabbing, cam

    stParam = MVCC_INTVALUE()
    memset(byref(stParam), 0, sizeof(MVCC_INTVALUE))
    ret = cam.MV_CC_GetIntValue("PayloadSize", stParam)
    if ret != 0:
        print(f"工业相机错误: 获取PayloadSize失败! ret[0x{ret:x}]")
        is_grabbing = False
        return
    nPayloadSize = stParam.nCurValue
    pData = (c_ubyte * nPayloadSize)()
    stFrameInfo = MV_FRAME_OUT_INFO_EX()
    memset(byref(stFrameInfo), 0, sizeof(stFrameInfo))

    print("[工业相机控制器] 后台采集线程已启动...")
    while is_grabbing:
        ret = cam.MV_CC_GetOneFrameTimeout(byref(pData), nPayloadSize, stFrameInfo, 1000)
        if ret == 0:
            image_as_array = np.frombuffer(pData, dtype=np.uint8)
            
            color_frame = None
            if stFrameInfo.enPixelType == 0x01080009:  # BayerRG8
                raw_frame = image_as_array.reshape((stFrameInfo.nHeight, stFrameInfo.nWidth))
                color_frame = cv2.cvtColor(raw_frame, cv2.COLOR_BAYER_RG2BGR)
            elif stFrameInfo.enPixelType == 0x0108000B: # BayerGB8
                raw_frame = image_as_array.reshape((stFrameInfo.nHeight, stFrameInfo.nWidth))
                color_frame = cv2.cvtColor(raw_frame, cv2.COLOR_BAYER_GB2BGR)
            else: # 尝试作为单色图像处理
                try:
                    color_frame = image_as_array.reshape((stFrameInfo.nHeight, stFrameInfo.nWidth))
                except Exception as e:
                    print(f"无法处理像素格式 {hex(stFrameInfo.enPixelType)}: {e}")
                    continue
            
            if color_frame is not None:
                with frame_lock:
                    latest_frame = color_frame.copy()
        else:
            time.sleep(0.01)
            
    print("[工业相机控制器] 后台采集线程已停止。")


def initialize_sdk():
    """在服务器启动时调用一次，检查设备是否存在。"""
    if not MVS_SDK_LOADED: return False
    
    deviceList = MV_CC_DEVICE_INFO_LIST()
    tlayerType = MV_GIGE_DEVICE | MV_USB_DEVICE
    ret = MvCamera.MV_CC_EnumDevices(tlayerType, deviceList)
    if ret != 0 or deviceList.nDeviceNum == 0:
        print("警告: 未找到工业相机设备或枚举失败。")
        return False
    
    print(f"找到 {deviceList.nDeviceNum} 个工业相机设备。将使用第一个设备。")
    return True


def start_stream():
    """启动工业相机数据流。"""
    global cam, is_grabbing, grabbing_thread
    
    if not MVS_SDK_LOADED: return False
    if is_grabbing: return True

    deviceList = MV_CC_DEVICE_INFO_LIST()
    tlayerType = MV_GIGE_DEVICE | MV_USB_DEVICE
    if MvCamera.MV_CC_EnumDevices(tlayerType, deviceList) != 0 or deviceList.nDeviceNum == 0:
        return False

    stDeviceList = cast(deviceList.pDeviceInfo[0], POINTER(MV_CC_DEVICE_INFO)).contents
    cam = MvCamera()
    if cam.MV_CC_CreateHandle(stDeviceList) != 0: return False
    if cam.MV_CC_OpenDevice(MV_ACCESS_Exclusive, 0) != 0:
        cam.MV_CC_DestroyHandle()
        cam = None
        return False
    if cam.MV_CC_StartGrabbing() != 0:
        cam.MV_CC_CloseDevice()
        cam.MV_CC_DestroyHandle()
        cam = None
        return False

    is_grabbing = True
    grabbing_thread = threading.Thread(target=_grabbing_thread_func)
    grabbing_thread.daemon = True
    grabbing_thread.start()
    
    print("[工业相机控制器] 视频流已成功启动。")
    return True


def stop_stream():
    """停止工业相机数据流。"""
    global is_grabbing, grabbing_thread, cam, latest_frame

    if not is_grabbing: return True

    is_grabbing = False
    if grabbing_thread is not None:
        grabbing_thread.join()
        grabbing_thread = None

    if cam is not None:
        cam.MV_CC_StopGrabbing()
        cam.MV_CC_CloseDevice()
        cam.MV_CC_DestroyHandle()
        cam = None
    
    with frame_lock:
        latest_frame = None

    print("[工业相机控制器] 视频流已停止。")
    return True

def get_latest_frame_jpeg(quality=75):
    """获取最新帧并编码为JPEG格式。"""
    frame_copy = None
    with frame_lock:
        if latest_frame is not None:
            frame_copy = latest_frame.copy()
    
    if frame_copy is None:
        return None

    encode_param = [int(cv2.IMWRITE_JPEG_QUALITY), quality]
    result, encimg = cv2.imencode('.jpg', frame_copy, encode_param)
    return encimg.tobytes() if result else None

def cleanup_sdk():
    """在程序退出时调用。"""
    stop_stream()
