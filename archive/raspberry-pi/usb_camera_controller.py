# usb_camera_controller.py
import cv2
import threading
import time
from flask import Flask, Response

# --- 全局状态变量 ---
is_streaming = False
camera_object = None
capture_thread = None
latest_frame = None
frame_lock = threading.Lock()
USB_CAMERA_ID = 0

# --- Flask Web服务器相关的全局变量 ---
flask_app = Flask(__name__)
video_stream_thread = None

def _capture_loop():
    """【内部函数】后台持续捕获USB摄像头的视频帧。"""
    global latest_frame, is_streaming, camera_object
    
    print(f"[USB Camera] Capture thread started for camera ID: {USB_CAMERA_ID}")
    while is_streaming:
        ret, frame = camera_object.read()
        if not ret:
            print("[USB Camera] Error: Failed to read frame. Stopping thread.")
            is_streaming = False
            break
        with frame_lock:
            latest_frame = frame.copy()
        # 控制帧率，避免CPU占用过高
        time.sleep(1/30) 

    if camera_object:
        camera_object.release()
    print("[USB Camera] Capture thread stopped and camera released.")


def generate_frames():
    """一个生成器函数，用于从latest_frame读取并编码为JPEG流。"""
    while is_streaming:
        with frame_lock:
            if latest_frame is None:
                # 如果还没有帧，生成一个黑色背景的提示帧
                placeholder = cv2.imread('placeholder.jpg') # 确保你有一个名为placeholder.jpg的图片，或者动态生成一个
                if placeholder is None:
                    import numpy as np
                    placeholder = np.zeros((480, 640, 3), dtype=np.uint8)
                    cv2.putText(placeholder, "Waiting for camera...", (150, 240), cv2.FONT_HERSHEY_SIMPLEX, 1, (255, 255, 255), 2)
                
                (flag, encodedImage) = cv2.imencode(".jpg", placeholder)

            else:
                # 编码为JPEG格式
                (flag, encodedImage) = cv2.imencode(".jpg", latest_frame)

        if not flag:
            continue

        # 使用yield关键字将帧作为HTTP响应的一部分发送出去
        yield (b'--frame\r\n'
               b'Content-Type: image/jpeg\r\n\r\n' + bytearray(encodedImage) + b'\r\n')
        # 短暂休眠以匹配帧率，并允许其他线程运行
        time.sleep(1/30)


# ★★★ 修改: Flask的路由，匹配安卓端的URL请求 ★★★
@flask_app.route("/stream.mjpg")
def video_feed():
    """这个URL将返回MJPEG视频流。"""
    return Response(generate_frames(),
                    mimetype="multipart/x-mixed-replace; boundary=frame")


def start_stream():
    """启动USB摄像头、后台捕获线程，以及Flask视频流服务器。"""
    global is_streaming, camera_object, capture_thread, latest_frame, video_stream_thread

    if is_streaming:
        print("[USB Camera] Warning: Stream is already running.")
        return False

    print(f"[USB Camera] Attempting to start stream for camera ID: {USB_CAMERA_ID}...")
    camera_object = cv2.VideoCapture(USB_CAMERA_ID)
    if not camera_object.isOpened():
        print(f"[USB Camera] Fatal: Camera {USB_CAMERA_ID} failed to open.")
        return False
    
    camera_object.set(cv2.CAP_PROP_FRAME_WIDTH, 640)
    camera_object.set(cv2.CAP_PROP_FRAME_HEIGHT, 480)

    is_streaming = True
    latest_frame = None
    
    # 启动后台图像捕获线程
    capture_thread = threading.Thread(target=_capture_loop)
    capture_thread.daemon = True
    capture_thread.start()
    
    # ★★★ 修改: 启动Flask服务器在一个独立的线程中运行 ★★★
    # host='0.0.0.0' 让局域网内的任何设备都可以访问
    # port=8001 是我们为视频流指定的端口，以匹配安卓端
    video_stream_thread = threading.Thread(target=lambda: flask_app.run(host='0.0.0.0', port=8001, debug=False))
    video_stream_thread.daemon = True
    video_stream_thread.start()
    
    # ★★★ 修改: 更新提示信息中的URL ★★★
    print(f"[USB Camera] Stream started successfully. Video feed available at http://<Your_RPi_IP>:8001/stream.mjpg")
    return True


def stop_stream():
    """停止USB摄像头的视频流。"""
    # 注意: Flask服务器我们不直接关闭，当is_streaming变为False时，
    # generate_frames循环会结束，视频流自然就停止了。
    global is_streaming
    if not is_streaming:
        return
    
    print("[USB Camera] Stopping stream...")
    is_streaming = False
    if capture_thread:
        capture_thread.join(timeout=2)
    # Flask线程是守护线程，会随主程序退出，无需手动停止
    print("[USB Camera] Stream stopped.")


def get_latest_frame_jpeg():
    """获取最新帧并编码为JPEG字节流。"""
    with frame_lock:
        if latest_frame is None: return None
        ret, buffer = cv2.imencode('.jpg', latest_frame)
        if not ret: return None
    return buffer.tobytes()

def is_running():
    """检查USB摄像头是否正在运行。"""
    return is_streaming
