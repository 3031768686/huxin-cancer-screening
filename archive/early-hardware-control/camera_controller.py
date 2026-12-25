# camera_controller.py

import threading
import time
import os
import logging
from http import server
import socketserver
import io
import ctypes

try:
    import cv2
    import numpy as np
    OPENCV_AVAILABLE = True
except ImportError:
    OPENCV_AVAILABLE = False
    print("警告: opencv-python 或 numpy 库未找到，相机功能将受限。")

# --- 摄像头类型定义 ---
class CameraType:
    PICAMERA = "picamera"      # 仅为占位，本方案不实现
    HIKVISION = "hikvision"    # 海康威视工业相机

# --- 摄像头硬件配置 ---
# ★★★ 修改这里为你自己的海康相机序列号 ★★★
CAMERA_CONFIG = {
    0: {"type": CameraType.PICAMERA, "identifier": 0},
    1: {"type": CameraType.HIKVISION, "identifier": "DA3458123"} 
}

# --- 导入依赖 ---
try:
    # 假设你的MVS SDK Python库文件在系统路径或当前目录下
    from MvCameraControl_class import *
    from CameraParams_header import *
    HIKVISION_AVAILABLE = True
except ImportError:
    HIKVISION_AVAILABLE = False
#    print("警告: 海康MVS SDK Python模块(MvCameraControl_class.py等)未找到。工业相机功能不可用。")

# --- 全局状态 ---
camera_lock = threading.Lock()
is_any_camera_active = False
active_camera_id = -1

# --- 直播流相关全局变量 ---
_stream_output = None
_stream_server = None
_is_streaming = False
_stream_generator_thread = None
_http_thread = None
hik_cams = {} # 用于存放已打开的海康相机实例

class _StreamingOutput(io.BufferedIOBase):
    def __init__(self): self.frame = None; self.condition = threading.Condition()
    def write(self, buf):
        with self.condition: self.frame = buf; self.condition.notify_all()

class _StreamingHandler(server.BaseHTTPRequestHandler):
    def do_GET(self):
        global _stream_output
        if self.path == '/' or self.path == '/index.html':
            content = b'<html><head><title>Camera Stream</title></head><body><img src="stream.mjpg" /></body></html>'
            self.send_response(200); self.send_header('Content-Type', 'text/html'); self.send_header('Content-Length', len(content)); self.end_headers(); self.wfile.write(content)
        elif self.path == '/stream.mjpg':
            self.send_response(200); self.send_header('Age', 0); self.send_header('Cache-Control', 'no-cache, private'); self.send_header('Pragma', 'no-cache'); self.send_header('Content-Type', 'multipart/x-mixed-replace; boundary=FRAME'); self.end_headers()
            try:
                while True:
                    with _stream_output.condition:
                        _stream_output.condition.wait()
                        frame = _stream_output.frame
                    self.wfile.write(b'--FRAME\r\n')
                    self.send_header('Content-Type', 'image/jpeg')
                    self.send_header('Content-Length', len(frame))
                    self.end_headers()
                    self.wfile.write(frame)
                    self.wfile.write(b'\r\n')
            except Exception as e:
                logging.warning(f'Removed streaming client {self.client_address}: {str(e)}')
        else:
            self.send_error(404); self.end_headers()

class _StreamingServer(socketserver.ThreadingMixIn, server.HTTPServer):
    allow_reuse_address = True

# ===================================================================
#  SDK 初始化与反初始化
# ===================================================================
def initialize_sdks():
    if HIKVISION_AVAILABLE:
        MvCamera.MV_CC_Initialize()
        print("[Hikvision] MVS SDK 初始化成功。")

def cleanup_sdks():
    if HIKVISION_AVAILABLE:
        MvCamera.MV_CC_Finalize()
        print("[Hikvision] MVS SDK 已成功反初始化。")

# ===================================================================
#  海康威视 (Hikvision) 底层函数
# ===================================================================
def _decode_hik_serial_number(mvcc_dev_info):
    if mvcc_dev_info.nTLayerType == MV_GIGE_DEVICE:
        serial_bytes = mvcc_dev_info.SpecialInfo.stGigEInfo.chSerialNumber
    elif mvcc_dev_info.nTLayerType == MV_USB_DEVICE:
        serial_bytes = mvcc_dev_info.SpecialInfo.stUsb3VInfo.chSerialNumber
    else: return ""
    serial_str = "";
    for char_code in serial_bytes:
        if char_code == 0: break
        serial_str += chr(char_code)
    return serial_str

def _hik_generate_frames(cam_instance):
    global _stream_output
    print("[Hikvision] 实时流帧生成线程已启动。")
    stFrameInfo = MV_FRAME_OUT()
    memset(byref(stFrameInfo), 0, sizeof(stFrameInfo))
    
    while _is_streaming:
        ret = cam_instance.MV_CC_GetImageBuffer(stFrameInfo, 1000)
        if ret == 0:
            p_data = (ctypes.c_ubyte * stFrameInfo.stFrameInfo.nFrameLen).from_address(stFrameInfo.pBufAddr)
            pixel_format = stFrameInfo.stFrameInfo.enPixelType
            numpy_image = None

            if not OPENCV_AVAILABLE:
                print("OpenCV不可用，无法处理图像帧。")
                continue

            if pixel_format == PixelType_Gvsp_Mono8:
                numpy_image = np.ndarray(buffer=p_data, dtype=np.uint8, shape=(stFrameInfo.stFrameInfo.nHeight, stFrameInfo.stFrameInfo.nWidth))
                numpy_image = cv2.cvtColor(numpy_image, cv2.COLOR_GRAY2BGR)
            elif pixel_format in [PixelType_Gvsp_BayerRG8, PixelType_Gvsp_BayerGB8, PixelType_Gvsp_BayerBG8, PixelType_Gvsp_BayerGR8]:
                raw_image = np.ndarray(buffer=p_data, dtype=np.uint8, shape=(stFrameInfo.stFrameInfo.nHeight, stFrameInfo.stFrameInfo.nWidth))
                if pixel_format == PixelType_Gvsp_BayerRG8: code = cv2.COLOR_BAYER_RG2BGR
                elif pixel_format == PixelType_Gvsp_BayerGB8: code = cv2.COLOR_BAYER_GB2BGR
                elif pixel_format == PixelType_Gvsp_BayerBG8: code = cv2.COLOR_BAYER_BG2BGR
                else: code = cv2.COLOR_BAYER_GR2BGR
                numpy_image = cv2.cvtColor(raw_image, code)
            
            cam_instance.MV_CC_FreeImageBuffer(stFrameInfo)

            if numpy_image is not None:
                ret, buffer = cv2.imencode('.jpg', numpy_image, [cv2.IMWRITE_JPEG_QUALITY, 85])
                if ret: _stream_output.write(buffer.tobytes())
        else:
            time.sleep(0.01)
            
    print("[Hikvision] 实时流帧生成线程已停止。")

def _hik_start_stream(device_serial):
    if not HIKVISION_AVAILABLE: return False
    
    deviceList = MV_CC_DEVICE_INFO_LIST()
    ret = MvCamera.MV_CC_EnumDevices(MV_GIGE_DEVICE | MV_USB_DEVICE, deviceList)
    if ret != 0 or deviceList.nDeviceNum == 0: return False
    
    n_device_index = -1
    for i in range(deviceList.nDeviceNum):
        mvcc_dev_info = cast(deviceList.pDeviceInfo[i], POINTER(MV_CC_DEVICE_INFO)).contents
        if _decode_hik_serial_number(mvcc_dev_info) == device_serial:
            n_device_index = i; break
    
    if n_device_index == -1: return False
    
    cam = MvCamera()
    stDeviceList = cast(deviceList.pDeviceInfo[n_device_index], POINTER(MV_CC_DEVICE_INFO)).contents
    if cam.MV_CC_CreateHandle(stDeviceList) != 0: return False
    if cam.MV_CC_OpenDevice(MV_ACCESS_Exclusive, 0) != 0: return False
    
    try:
        cam.MV_CC_SetEnumValue("TriggerMode", MV_TRIGGER_MODE_OFF)
        if cam.MV_CC_StartGrabbing() != 0: raise RuntimeError("StartGrabbing failed")
        hik_cams[device_serial] = cam
        return True
    except Exception as e:
        print(f"[Hikvision] 启动流失败: {e}")
        cam.MV_CC_CloseDevice(); cam.MV_CC_DestroyHandle()
        return False

def _hik_stop_stream(device_serial):
    if device_serial in hik_cams:
        cam = hik_cams.pop(device_serial)
        cam.MV_CC_StopGrabbing(); cam.MV_CC_CloseDevice(); cam.MV_CC_DestroyHandle()
        print(f"[Hikvision] 序列号 {device_serial} 的相机已停止并关闭。")

# ===================================================================
#  统一的控制函数 (调度中心)
# ===================================================================
def is_camera_available():
    with camera_lock: return not is_any_camera_active

def get_active_camera_id():
    with camera_lock: return active_camera_id

def start_stream_server(camera_id=0):
    global _stream_server, _is_streaming, _stream_output, _stream_generator_thread, _http_thread
    config = CAMERA_CONFIG.get(camera_id)
    if not config: return False
    
    with camera_lock:
        if is_any_camera_active: return False
        is_any_camera_active = True; active_camera_id = camera_id
    
    try:
        _is_streaming = True
        _stream_output = _StreamingOutput()
        address = ('', 8000)
        _stream_server = _StreamingServer(address, _StreamingHandler)
        _http_thread = threading.Thread(target=_stream_server.serve_forever); _http_thread.daemon = True; _http_thread.start()
        print("视频流HTTP服务器已在端口 8000 上运行。")
    except Exception as e:
        with camera_lock: is_any_camera_active = False; active_camera_id = -1
        _is_streaming = False; print(f"启动HTTP服务器失败: {e}"); return False

    success = False
    if config["type"] == CameraType.HIKVISION:
        if _hik_start_stream(config["identifier"]):
            cam_instance = hik_cams.get(config["identifier"])
            _stream_generator_thread = threading.Thread(target=_hik_generate_frames, args=(cam_instance,))
            _stream_generator_thread.daemon = True; _stream_generator_thread.start(); success = True
    
    if not success: stop_stream_server()
    return success

def stop_stream_server():
    global _is_streaming, _stream_server, _stream_generator_thread, _http_thread
    global is_any_camera_active, active_camera_id
    
    if not _is_streaming: return
    _is_streaming = False

    if _stream_generator_thread and _stream_generator_thread.is_alive():
        _stream_generator_thread.join(timeout=1.0)
    if _http_thread and _http_thread.is_alive():
        _stream_server.shutdown(); _http_thread.join(timeout=1.0)
    
    _stream_server = None
    
    if active_camera_id != -1:
        config = CAMERA_CONFIG.get(active_camera_id)
        if config and config["type"] == CameraType.HIKVISION:
            _hik_stop_stream(config["identifier"])

    with camera_lock:
        is_any_camera_active = False; active_camera_id = -1
        print("摄像头直播已完全关闭，锁已释放。")

def get_latest_stream_frame():
    if _is_streaming and _stream_output and _stream_output.frame:
        return _stream_output.frame
    return None
