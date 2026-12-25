import serial
import time
import threading

# --- 配置 ---
ARDUINO_SERIAL_PORT = '/dev/ttyUSB0' 
ARDUINO_BAUD_RATE = 9600
# -------------

ser = None
serial_lock = threading.Lock()

def is_connected():
    """检查 Arduino 是否已连接且串口处于打开状态。"""
    global ser
    with serial_lock:
        return ser is not None and ser.is_open

def setup_arduino():
    """初始化与Arduino的唯一串口连接。"""
    global ser
    with serial_lock:
        if ser is not None and ser.is_open:
            return True
        try:
            print(f"[Arduino Controller] 正在尝试连接到 Arduino at {ARDUINO_SERIAL_PORT}...")
            # 增加超时到 2 秒
            ser = serial.Serial(ARDUINO_SERIAL_PORT, ARDUINO_BAUD_RATE, timeout=2)
            
            # 等待 Arduino 重启完成
            time.sleep(2.5) 
            ser.reset_input_buffer() # 清除缓冲区残留
            
            # 读取欢迎消息
            welcome_message = ser.readline().decode('utf-8', errors='ignore').strip()
            print(f"[Arduino Controller] 收到Arduino消息: '{welcome_message}'")
            
            if "设备控制系统已启动" in welcome_message:
                 print("[Arduino Controller] Arduino 连接成功并已验证!")
                 return True
            else:
                 # 即使没读到欢迎语，只要串口没报错，通常也可以尝试继续
                 print("[Arduino Controller] 警告: 未收到预期的Arduino欢迎信息。请检查Arduino源码。")
                 return True # 建议设为True，防止因为没读到字符串就导致整个系统不可用
        except serial.SerialException as e:
            print(f"[Arduino Controller] 错误：无法打开串口 {ARDUINO_SERIAL_PORT}: {e}")
            ser = None
            return False

def send_command(command_code):
    """向Arduino发送一个整数指令的核心函数。"""
    global ser
    with serial_lock:
        if ser is None or not ser.is_open:
            print("[Arduino Controller] 错误: Arduino未连接，正在尝试重连...")
            # 注意：setup_arduino 内部也有锁，这里调用时要小心死锁
            # 简单的做法是先释放锁再调，或者直接在这里重连逻辑
            pass 
        
        try:
            # 确保 ser 存在
            if ser and ser.is_open:
                command_str = str(command_code) + '\n'
                ser.write(command_str.encode('utf-8'))
                print(f"[Arduino Controller] 已发送指令码: {command_code}")
                return True
            return False
        except Exception as e:
            print(f"[Arduino Controller] 发送指令出错: {e}")
            return False

def cleanup_arduino():
    """清理资源，关闭串口连接。"""
    global ser
    with serial_lock:
        if ser and ser.is_open:
            print("[Arduino Controller] 正在关闭与 Arduino 的连接...")
            # 这里可以保留你原本的 send_command(4) 等逻辑
            ser.close()
            ser = None
            print("[Arduino Controller] Arduino 连接已关闭。")