# coding=utf-8
import http.server
import socketserver
import threading
import time
import cv2
import numpy as np
import industrial_camera_controller as cam_controller

# --- 配置 ---
HOST = '0.0.0.0'  # 监听所有网络接口，允许局域网内其他设备访问
PORT = 8000       # 安卓客户端请求视频流的端口
PLACEHOLDER_FRAME = None # 全局变量，用于存储预先生成好的占位符图像

def create_placeholder_frame():
    """
    创建一个黑色的、带有提示文字的JPEG图像字节流。
    这个函数只在服务器启动时运行一次，以提高效率。
    """
    global PLACEHOLDER_FRAME
    try:
        # 创建一个 640x480 分辨率的黑色背景图像
        frame = np.zeros((480, 640, 3), dtype=np.uint8)
        
        # 定义要在图像上显示的文字
        text = "Connecting to camera..."
        font_face = cv2.FONT_HERSHEY_SIMPLEX
        font_scale = 1
        thickness = 2
        
        # 计算文字尺寸，以便将其居中显示
        text_size = cv2.getTextSize(text, font_face, font_scale, thickness)[0]
        text_x = (frame.shape[1] - text_size[0]) // 2
        text_y = (frame.shape[0] + text_size[1]) // 2
        
        # 将文字绘制到黑色背景上
        cv2.putText(frame, text, (text_x, text_y), font_face, font_scale, (255, 255, 255), thickness)
        
        # 将处理好的图像帧编码为JPEG格式
        result, encoded_jpeg = cv2.imencode('.jpg', frame)
        
        if result:
            # 将编码后的JPEG数据转换为字节流并存储在全局变量中
            PLACEHOLDER_FRAME = encoded_jpeg.tobytes()
        else:
            print("警告：无法编码占位符图像。")
            
    except Exception as e:
        print(f"创建占位符图像时出错: {e}")


class StreamingHandler(http.server.BaseHTTPRequestHandler):
    """
    处理HTTP请求的Handler。
    专门为 /stream.mjpg 路径提供MJPEG视频流。
    """
    def do_GET(self):
        # 如果客户端请求根路径，重定向到视频流路径
        if self.path == '/':
            self.send_response(301)
            self.send_header('Location', '/stream.mjpg')
            self.end_headers()
            return
            
        # 如果客户端请求视频流路径
        if self.path == '/stream.mjpg':
            self.send_response(200)
            self.send_header('Age', 0)
            self.send_header('Cache-Control', 'no-cache, private')
            self.send_header('Pragma', 'no-cache')
            # 关键的Content-Type，告诉浏览器这是一个MJPEG流
            self.send_header('Content-Type', 'multipart/x-mixed-replace; boundary=FRAME')
            self.end_headers()
            
            try:
                while True:
                    # 首先尝试从工业相机控制器获取最新的实时图像帧
                    frame_bytes = cam_controller.get_latest_frame_jpeg(quality=70)
                    
                    # 如果获取不到实时图像（例如，相机正在初始化），则使用占位符图像
                    if frame_bytes is None:
                        frame_bytes = PLACEHOLDER_FRAME
                    
                    # 只要有图像数据（无论是实时的还是占位符），就发送给客户端
                    if frame_bytes:
                        self.wfile.write(b'--FRAME\r\n')
                        self.send_header('Content-Type', 'image/jpeg')
                        self.send_header('Content-Length', len(frame_bytes))
                        self.end_headers()
                        self.wfile.write(frame_bytes)
                        self.wfile.write(b'\r\n')
                    
                    # 控制发送帧率，大约为30 FPS，避免CPU占用过高
                    time.sleep(1 / 30)
                    
            except (ConnectionResetError, BrokenPipeError):
                # 当客户端（如安卓App的WebView）主动断开连接时，会触发这些异常。
                # 这是正常现象，例如用户切换了页面或关闭了相机。
                print("视频流客户端已正常断开连接。")
            except Exception as e:
                print(f"视频流服务器出现未预料的异常: {e}")
        
        else:
            # 如果请求其他路径，返回404 Not Found
            self.send_error(404)
            self.end_headers()


class StreamingServer(socketserver.ThreadingMixIn, http.server.HTTPServer):
    """
    一个支持多线程的HTTP服务器，可以同时处理多个客户端的连接请求。
    """
    allow_reuse_address = True
    daemon_threads = True


def start_video_server():
    """
    启动视频流服务器的主函数。
    """
    # 在服务器启动前，必须先创建好占位符图像
    create_placeholder_frame()
    if PLACEHOLDER_FRAME is None:
        print("★★★ 致命错误: 无法创建占位符图像，视频服务器无法启动。")
        return None

    try:
        # 创建并启动服务器
        server = StreamingServer((HOST, PORT), StreamingHandler)
        print(f"[视频流服务器] 已在 http://{HOST}:{PORT} 启动")
        
        # 将服务器的运行放在一个单独的守护线程中，使其不阻塞主程序
        server_thread = threading.Thread(target=server.serve_forever)
        server_thread.daemon = True
        server_thread.start()
        
        return server # 返回服务器实例，以便主程序可以控制它（例如关闭）
        
    except Exception as e:
        print(f"★★★ 致命错误: 无法在端口 {PORT} 启动视频流服务器。错误: {e}")
        return None

# 这部分代码用于独立测试该文件
if __name__ == '__main__':
    print("--- 视频流服务器独立测试模式 ---")
    
    # 为了测试，我们需要模拟相机控制器正在工作
    print("正在模拟启动相机...")
    if cam_controller.initialize_sdk() and cam_controller.start_stream():
        print("模拟相机已启动。现在启动视频服务器。")
        
        # 启动视频服务器
        video_server_instance = start_video_server()
        
        if video_server_instance:
            print(f"请在浏览器中打开 http://<你的树莓派IP>:{PORT} 进行测试。")
            try:
                # 让主线程保持运行，等待用户中断
                while True:
                    time.sleep(1)
            except KeyboardInterrupt:
                print("\n收到关闭信号，正在关闭服务器...")
                video_server_instance.shutdown()
                cam_controller.cleanup_sdk()
                print("服务器和相机已清理。")
    else:
        print("模拟相机启动失败，无法进行测试。")
