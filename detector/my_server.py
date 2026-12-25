# my_server.py
import socket
import threading
import time
import logging
import base64
import os
import cv2
from datetime import datetime

# --- 导入自定义的硬件控制器模块 ---
import arduino_controller
import device_controller as controller
import pump_controller # 导入统一的泵控制器

# --- 导入特定的相机控制器 ---
import usb_camera_controller 
import industrial_camera_controller as ind_cam
import video_stream_server

# --- 全局配置：定义模块与摄像头ID的映射关系 ---
PCR_CAM_ID = 0
PROTEIN_CAM_ID = 0
CTC_CAM_ID = 1
VAGINAL_SECRETION_CAM_ID = 1

# --- 全局状态变量 ---
are_ctc_devices_on = False
ctc_devices_lock = threading.Lock()

# --- 全局相机占用状态锁 ---
camera_lock = threading.Lock()
is_any_camera_active = False
active_camera_type = None # "USB" or "INDUSTRIAL"

# --- CTC录像相关全局变量 ---
is_ctc_recording = False
ctc_video_writer = None
ctc_video_path = None
ctc_recording_lock = threading.Lock()


def handle_client(conn, addr):
    """处理单个客户端连接的所有请求。"""
    global are_ctc_devices_on, is_any_camera_active, active_camera_type
    global is_ctc_recording, ctc_video_writer, ctc_video_path
    
    print(f"[命令服务器] 新连接: {addr}")

    try:
        while True:
            data = conn.recv(1024)
            if not data: break
            
            command = data.decode('utf-8').strip()
            if not command: continue
            
            print(f"[{addr}] 收到命令: '{command}'")

            parts = command.split(':')
            module_prefix = parts[0] if parts else ""

            # --- 命令分发逻辑 ---

            # ======================================================================
            # 1. 核酸(PCR)/蛋白质模块 - 调用【USB摄像头】控制器
            # ======================================================================
            if command == "PCR:TOGGLE_CAMERA" or command == "PROTEIN:TOGGLE_CAMERA":
                print(f"[USB摄像头] 收到来自 {module_prefix} 的直播切换请求")
                
                with camera_lock:
                    # --- 分支1: 关闭USB摄像头 ---
                    if is_any_camera_active and active_camera_type == "USB":
                        usb_camera_controller.stop_stream()
                        # 发送指令关闭LED1
                        if module_prefix == "PCR": arduino_controller.send_command("核酸检测: 关闭相机")
                        elif module_prefix == "PROTEIN": arduino_controller.send_command("蛋白质检测: 关闭相机")
                        is_any_camera_active = False
                        active_camera_type = None
                        response_state = "false"
                    # --- 分支2: 开启USB摄像头 ---
                    elif not is_any_camera_active:
                        success = usb_camera_controller.start_stream()
                        if success:
                            # 发送指令开启LED1
                            if module_prefix == "PCR": arduino_controller.send_command("核酸检测: 打开相机")
                            elif module_prefix == "PROTEIN": arduino_controller.send_command("蛋白质检测: 打开相机")
                            is_any_camera_active = True
                            active_camera_type = "USB"
                        response_state = "true" if success else "false"
                    # --- 分支3: 相机被占用 ---
                    else:
                        conn.sendall("ERROR:相机已被占用\n".encode('utf-8'))
                        continue
                response = f"{module_prefix}:STATUS:CAMERA:{response_state}\n"
                conn.sendall(response.encode('utf-8'))

            elif command == "PCR:CAPTURE_IMAGE" or command == "PROTEIN:CAPTURE_IMAGE":
                print(f"[USB摄像头] 收到来自 {module_prefix} 的拍照请求...")
                if not (is_any_camera_active and active_camera_type == "USB"):
                    conn.sendall(f"ERROR:USB摄像头未开启\n".encode('utf-8'))
                    continue
                image_bytes = usb_camera_controller.get_latest_frame_jpeg()
                if image_bytes:
                    base64_image_str = base64.b64encode(image_bytes).decode('utf-8')
                    response = f"{module_prefix}:IMAGE_DATA:{base64_image_str}\n"
                    conn.sendall(response.encode('utf-8'))
                    time.sleep(0.1) 
                    print(f"[分析模块] 正在为 {module_prefix} 模拟分析...")
                    time.sleep(2)
                    if module_prefix == "PCR": analysis_result = "检测项目: ;检测方法: RT-PCR;结果: 阳性;CT值: 28.5"
                    else: analysis_result = "检测项目: C反应蛋白;检测方法: 免疫比浊法;结果: 升高;浓度: 15.2 mg/L"
                    result_response = f"{module_prefix}:RESULT:{analysis_result}\n"
                    conn.sendall(result_response.encode('utf-8'))
                else:
                    response = "ERROR:无法获取当前帧\n"
                    conn.sendall(response.encode('utf-8'))

            elif command == "PCR:START_HEATING":
                print("[加热模块] 收到开始加热指令...")
                success = controller.start_heating()
                response = "PCR:STATUS:HEATING:true\n" if success else "ERROR:未能启动加热任务\n"
                conn.sendall(response.encode('utf-8'))
            
            # --- 核酸检测蠕动泵控制 (使用 泵1 和 泵2) - 已修正 ---
            elif command.startswith("PCR:TOGGLE_PUMP:"):
                try:
                    pump_id_str = parts[-1]
                    client_pump_id = int(pump_id_str)
                    
                    pump_index = -1
                    
                    # 明确地将客户端ID映射到硬件泵的索引
                    if client_pump_id == 1: # ID 1 对应血清泵
                        pump_index = 0   # 控制硬件泵1 (索引0)
                    elif client_pump_id == 2: # ID 2 对应石蜡油泵
                        pump_index = 1   # 控制硬件泵2 (索引1)
                    
                    if pump_index == -1:
                        raise ValueError(f"PCR Pump ID '{client_pump_id}' is not valid.")

                    success, new_state_str = pump_controller.toggle_peristaltic_pump(pump_index)
                    
                    if success:
                        response = f"PCR:STATUS:PUMP:{pump_id_str}:{new_state_str}\n"
                    else:
                        response = f"ERROR: Failed to toggle PCR pump {pump_id_str}.\n"
                except (IndexError, ValueError) as e:
                    print(f"[ERROR] Invalid PCR pump command: {command}. Details: {e}")
                    response = "ERROR: Invalid PCR pump command format.\n"
                conn.sendall(response.encode('utf-8'))
            
            # --- 蛋白质检测蠕动泵控制 (使用 泵3 和 泵4) ---
            elif command.startswith("PROTEIN:TOGGLE_PUMP:"):
                try:
                    pump_id_str = parts[-1]
                    client_pump_id = int(pump_id_str)
                    
                    # 客户端ID 1 -> 硬件索引 2 (泵3)
                    # 客户端ID 2 -> 硬件索引 3 (泵4)
                    if client_pump_id == 1:
                        pump_index = 2
                    elif client_pump_id == 2:
                        pump_index = 3
                    else:
                        raise ValueError("Protein Pump ID out of range")

                    success, new_state_str = pump_controller.toggle_peristaltic_pump(pump_index)
                    
                    if success:
                        response = f"PROTEIN:STATUS:PUMP:{pump_id_str}:{new_state_str}\n"
                    else:
                        response = f"ERROR: Failed to toggle Protein pump {pump_id_str}.\n"
                except (IndexError, ValueError):
                    response = "ERROR: Invalid Protein pump command format.\n"
                conn.sendall(response.encode('utf-8'))
            
            # ======================================================================
            # 2. 阴道分泌物/CTC模块 - 调用【工业相机】控制器 (保持不变)
            # ======================================================================
            elif command == "VAGINAL:TOGGLE_DEVICES" or command == "CTC:TOGGLE_DEVICES":
                is_ctc_command = (module_prefix == "CTC")
                print(f"[工业相机] 收到来自 {module_prefix} 的切换请求")
                with camera_lock:
                    if is_any_camera_active and active_camera_type == "INDUSTRIAL":
                        print("[工业相机] 正在关闭...")
                        ind_cam.stop_stream()
                        if is_ctc_command: controller.stop_liquid_biopsy()
                        else: controller.stop_vaginal_secretion_detection()
                        is_any_camera_active = False
                        active_camera_type = None
                        if is_ctc_command: are_ctc_devices_on = False
                        response_state = "false"
                    elif not is_any_camera_active:
                        print("[工业相机] 正在启动...")
                        if is_ctc_command: success = controller.start_liquid_biopsy()
                        else: success = controller.start_vaginal_secretion_detection()
                        if success: success = ind_cam.start_stream()
                        if success:
                            is_any_camera_active = True
                            active_camera_type = "INDUSTRIAL"
                            if is_ctc_command: are_ctc_devices_on = True
                        else:
                             ind_cam.stop_stream()
                             if is_ctc_command: controller.stop_liquid_biopsy()
                             else: controller.stop_vaginal_secretion_detection()
                        response_state = "true" if success else "false"
                    else:
                        conn.sendall("ERROR:相机已被占用\n".encode('utf-8'))
                        continue
                if is_ctc_command:
                    response = f"CTC:STATUS:DEVICES:{response_state}\n"
                else:
                    response = f"VAGINAL:STATUS:DEVICES:{response_state}\n"
                conn.sendall(response.encode('utf-8'))

            elif command == "VAGINAL:CAPTURE_IMAGE":
                print("[工业相机] 正在捕获一帧...")
                image_bytes = ind_cam.get_latest_frame_jpeg()
                if image_bytes:
                    base64_image_str = base64.b64encode(image_bytes).decode('utf-8')
                    conn.sendall(f"VAGINAL:IMAGE_DATA:{base64_image_str}\n".encode('utf-8'))
                    print("[分析模块] 模拟分析中...")
                    time.sleep(2)
                    analysis_result = "清洁度: III度;白细胞: +++;上皮细胞: ++;线索细胞: 阳性;真菌: 未见;滴虫: 未见;诊断: 细菌性阴道病"
                    conn.sendall(f"VAGINAL:RESULT:{analysis_result}\n".encode('utf-8'))
                else:
                    conn.sendall("ERROR:无法获取当前帧\n".encode('utf-8'))
            
            elif command == "CTC:START_RECORDING":
                with ctc_recording_lock:
                    if not is_ctc_recording and is_any_camera_active and active_camera_type == "INDUSTRIAL":
                        time.sleep(0.5)
                        frame = ind_cam.latest_frame
                        if frame is not None:
                            h, w, _ = frame.shape
                            timestamp = datetime.now().strftime("%Y%m%d_%H%M%S")
                            ctc_video_path = f"./ctc_video_{timestamp}.mp4"
                            fourcc = cv2.VideoWriter_fourcc(*'mp4v')
                            ctc_video_writer = cv2.VideoWriter(ctc_video_path, fourcc, 20.0, (w, h))
                            is_ctc_recording = True
                            print(f"[CTC] 开始录像: {ctc_video_path}")
                        else:
                             conn.sendall("CTC:ERROR:无法获取相机帧尺寸\n".encode('utf-8'))
                    else:
                        print(f"[CTC] 无法开始录像 (is_recording: {is_ctc_recording}, cam_active: {is_any_camera_active})")
            
            elif command == "CTC:STOP_AND_ANALYZE":
                video_to_analyze = None
                with ctc_recording_lock:
                    if is_ctc_recording:
                        is_ctc_recording = False
                        if ctc_video_writer is not None:
                            ctc_video_writer.release()
                            ctc_video_writer = None
                        video_to_analyze = ctc_video_path
                        print(f"[CTC] 录像停止: {video_to_analyze}")
                if video_to_analyze:
                    print(f"[CTC] 正在分析视频: {video_to_analyze} ...")
                    time.sleep(3)
                    result_str = "检测项目: 循环肿瘤细胞;检测方法: 微流控芯片;CTC数量: 12 cells/7.5mL;检测时间: " + datetime.now().strftime("%H:%M")
                    response = f"CTC:RESULT:{result_str}\n"
                    conn.sendall(response.encode('utf-8'))
            
            else:
                conn.sendall(f"Unknown command: '{command}'\n".encode('utf-8'))

    except ConnectionResetError:
        print(f"[连接重置] {addr} 连接已由对方关闭。")
    except Exception as e:
        logging.exception(f"处理客户端 {addr} 时发生未捕获的错误")
    finally:
        with ctc_recording_lock:
            if is_ctc_recording and ctc_video_writer is not None:
                ctc_video_writer.release()
                is_ctc_recording = False
        print(f"[命令服务器] 连接关闭: {addr}")
        conn.close()


def start_command_server():
    server_socket = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    server_socket.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    try:
        server_socket.bind(('', 8888))
        server_socket.listen()
        print(f"[命令服务器] 已在端口 8888 启动并监听...")
        while True:
            conn, addr = server_socket.accept()
            thread = threading.Thread(target=handle_client, args=(conn, addr))
            thread.daemon = True
            thread.start()
    except OSError as e:
        print(f"★★★ 致命错误: 无法绑定到端口 8888。错误: {e}")
    except KeyboardInterrupt:
        print("\n命令服务器正在关闭...")
    finally:
        server_socket.close()

def video_writer_thread_func():
    while True:
        if is_ctc_recording and ctc_video_writer is not None:
            frame = ind_cam.latest_frame
            if frame is not None:
                with ctc_recording_lock:
                    if ctc_video_writer is not None:
                        ctc_video_writer.write(frame)
        time.sleep(1 / 25)

if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO, format='%(asctime)s - %(levelname)s - %(message)s')
    print("--- 智能检测设备控制服务器 (V2.6 - 最终整合版) ---")
    
    if arduino_controller.setup_arduino():
        print("Arduino 控制器初始化成功。")
    else:
        print("★★★ 警告: Arduino 初始化失败。")
    
    if ind_cam.initialize_sdk():
        print("工业相机 SDK 初始化成功。")
    else:
        print("★★★ 警告: 工业相机初始化失败或未找到设备。")

    writer_thread = threading.Thread(target=video_writer_thread_func)
    writer_thread.daemon = True
    writer_thread.start()
    
    video_server = video_stream_server.start_video_server()
    if video_server is None:
        import sys
        sys.exit(1)

    try:
        start_command_server()
    finally:
        print("\n服务器已停止，正在执行最终清理...")
        if video_server:
            video_server.shutdown()
        usb_camera_controller.stop_stream()
        ind_cam.cleanup_sdk()
        if arduino_controller.is_connected():
            arduino_controller.cleanup_arduino()
        print("所有服务和硬件资源已成功清理。")
    
    print("\n程序退出。")


# # my_server.py
# import socket
# import threading
# import time
# import logging
# import base64
# import os
# import cv2
# from datetime import datetime


# # --- 导入自定义的硬件控制器模块 ---
# import arduino_controller
# import device_controller as controller
# import pump_controller # 导入统一的泵控制器


# # --- 导入特定的相机控制器 ---
# import usb_camera_controller 
# import industrial_camera_controller as ind_cam
# import video_stream_server


# # --- 全局配置：定义模块与摄像头ID的映射关系 ---
# PCR_CAM_ID = 0
# PROTEIN_CAM_ID = 0
# CTC_CAM_ID = 1
# VAGINAL_SECRETION_CAM_ID = 1


# # --- 全局状态变量 ---
# are_ctc_devices_on = False
# ctc_devices_lock = threading.Lock()


# # --- 全局相机占用状态锁 ---
# camera_lock = threading.Lock()
# is_any_camera_active = False
# active_camera_type = None # "USB" or "INDUSTRIAL"


# # --- CTC录像相关全局变量 ---
# is_ctc_recording = False
# ctc_video_writer = None
# ctc_video_path = None
# ctc_recording_lock = threading.Lock()


# def mock_pcr_protein_analysis(conn, module_prefix):
#     """后台子线程：PCR/蛋白质模拟分析，不阻塞socket主线程"""
#     try:
#         print(f"[分析模块] 正在为 {module_prefix} 模拟分析...")
#         time.sleep(2)
#         if module_prefix == "PCR":
#             analysis_result = "检测项目:新冠病毒(COVID‑19);检测方法: RT‑PCR;结果: 阳性;CT值: 28.5"
#         else:
#             analysis_result = "检测项目: C反应蛋白;检测方法: 免疫比浊法;结果: 升高;浓度: 15.2 mg/L"
#         result_response = f"{module_prefix}:RESULT:{analysis_result}\n"
#         conn.sendall(result_response.encode('utf-8'))
#     except Exception as e:
#         print(f"[PCR/蛋白分析线程异常] {e}")


# def mock_vaginal_analysis(conn):
#     """后台子线程：阴道分泌物模拟分析"""
#     try:
#         time.sleep(2)
#         analysis_result = "清洁度: III度;白细胞: +++;上皮细胞: ++;线索细胞: 阳性;真菌: 未见;滴虫: 未见;诊断: 细菌性阴道病"
#         conn.sendall(f"VAGINAL:RESULT:{analysis_result}\n".encode('utf-8'))
#     except Exception as e:
#         print(f"[阴道分泌物分析线程异常] {e}")


# def mock_ctc_analysis(conn, video_path):
#     """后台子线程：CTC视频分析"""
#     try:
#         print(f"[CTC] 正在分析视频: {video_path} ...")
#         time.sleep(3)
#         result_str = "检测项目: 循环肿瘤细胞;检测方法: 微流控芯片;CTC数量: 12 cells/7.5mL;检测时间: " + datetime.now().strftime("%H:%M")
#         response = f"CTC:RESULT:{result_str}\n"
#         conn.sendall(response.encode('utf-8'))
#     except Exception as e:
#         print(f"[CTC分析线程异常] {e}")


# def handle_client(conn, addr):
#     """处理单个客户端连接的所有请求。"""
#     global are_ctc_devices_on, is_any_camera_active, active_camera_type
#     global is_ctc_recording, ctc_video_writer, ctc_video_path
    
#     print(f"[命令服务器] 新连接: {addr}")

#     try:
#         while True:
#             data = conn.recv(1024)
#             if not data: break
            
#             command = data.decode('utf-8').strip()
#             if not command: continue
            
#             print(f"[{addr}] 收到命令: '{command}'")

#             parts = command.split(':')
#             module_prefix = parts[0] if parts else ""

#             # --- 命令分发逻辑 ---

#             # ======================================================================
#             # 1. 核酸(PCR)/蛋白质模块 - 调用【USB摄像头】控制器
#             # ======================================================================
#             if command == "PCR:TOGGLE_CAMERA" or command == "PROTEIN:TOGGLE_CAMERA":
#                 print(f"[USB摄像头] 收到来自 {module_prefix} 的直播切换请求")
                
#                 with camera_lock:
#                     # --- 分支1: 关闭USB摄像头 ---
#                     if is_any_camera_active and active_camera_type == "USB":
#                         usb_camera_controller.stop_stream()
#                         # 发送指令关闭LED1
#                         if module_prefix == "PCR": arduino_controller.send_command("核酸检测: 关闭相机")
#                         elif module_prefix == "PROTEIN": arduino_controller.send_command("蛋白质检测: 关闭相机")
#                         is_any_camera_active = False
#                         active_camera_type = None
#                         response_state = "false"
#                     # --- 分支2: 开启USB摄像头 ---
#                     elif not is_any_camera_active:
#                         success = usb_camera_controller.start_stream()
#                         if success:
#                             # 发送指令开启LED1
#                             if module_prefix == "PCR": arduino_controller.send_command("核酸检测: 打开相机")
#                             elif module_prefix == "PROTEIN": arduino_controller.send_command("蛋白质检测: 打开相机")
#                             is_any_camera_active = True
#                             active_camera_type = "USB"
#                         response_state = "true" if success else "false"
#                     # --- 分支3: 相机被占用 ---
#                     else:
#                         conn.sendall("ERROR:相机已被占用\n".encode('utf-8'))
#                         continue
#                 response = f"{module_prefix}:STATUS:CAMERA:{response_state}\n"
#                 conn.sendall(response.encode('utf-8'))


#             elif command == "PCR:CAPTURE_IMAGE" or command == "PROTEIN:CAPTURE_IMAGE":
#                 print(f"[USB摄像头] 收到来自 {module_prefix} 的拍照请求...")
#                 if not (is_any_camera_active and active_camera_type == "USB"):
#                     conn.sendall(f"ERROR:USB摄像头未开启\n".encode('utf-8'))
#                     continue
#                 image_bytes = usb_camera_controller.get_latest_frame_jpeg()
#                 if image_bytes:
#                     base64_image_str = base64.b64encode(image_bytes).decode('utf-8')
#                     response = f"{module_prefix}:IMAGE_DATA:{base64_image_str}\n"
#                     conn.sendall(response.encode('utf-8'))
#                     # 后台线程执行模拟分析，主线程不阻塞
#                     t = threading.Thread(target=mock_pcr_protein_analysis, args=(conn, module_prefix))
#                     t.daemon = True
#                     t.start()
#                 else:
#                     response = "ERROR:无法获取当前帧\n"
#                     conn.sendall(response.encode('utf-8'))


#             elif command == "PCR:START_HEATING":
#                 print("[加热模块] 收到开始加热指令...")
#                 success = controller.start_heating()
#                 response = "PCR:STATUS:HEATING:true\n" if success else "ERROR:未能启动加热任务\n"
#                 conn.sendall(response.encode('utf-8'))
            
#             # --- 核酸检测蠕动泵控制 (使用 泵1 和 泵2) - 已修正 ---
#             elif command.startswith("PCR:TOGGLE_PUMP:"):
#                 try:
#                     pump_id_str = parts[-1]
#                     client_pump_id = int(pump_id_str)
                    
#                     pump_index = -1
                    
#                     # 明确地将客户端ID映射到硬件泵的索引
#                     if client_pump_id == 1: # ID 1 对应血清泵
#                         pump_index = 0   # 控制硬件泵1 (索引0)
#                     elif client_pump_id == 2: # ID 2 对应石蜡油泵
#                         pump_index = 1   # 控制硬件泵2 (索引1)
                    
#                     if pump_index == -1:
#                         raise ValueError(f"PCR Pump ID '{client_pump_id}' is not valid.")

#                     success, new_state_str = pump_controller.toggle_peristaltic_pump(pump_index)
                    
#                     if success:
#                         response = f"PCR:STATUS:PUMP:{pump_id_str}:{new_state_str}\n"
#                     else:
#                         response = f"ERROR: Failed to toggle PCR pump {pump_id_str}.\n"
#                 except (IndexError, ValueError) as e:
#                     print(f"[ERROR] Invalid PCR pump command: {command}. Details: {e}")
#                     response = "ERROR: Invalid PCR pump command format.\n"
#                 conn.sendall(response.encode('utf-8'))
            
#             # --- 蛋白质检测蠕动泵控制 (使用 泵3 和 泵4) ---
#             elif command.startswith("PROTEIN:TOGGLE_PUMP:"):
#                 try:
#                     pump_id_str = parts[-1]
#                     client_pump_id = int(pump_id_str)
                    
#                     # 客户端ID 1 -> 硬件索引 2 (泵3)
#                     # 客户端ID 2 -> 硬件索引 3 (泵4)
#                     if client_pump_id == 1:
#                         pump_index = 2
#                     elif client_pump_id == 2:
#                         pump_index = 3
#                     else:
#                         raise ValueError("Protein Pump ID out of range")

#                     success, new_state_str = pump_controller.toggle_peristaltic_pump(pump_index)
                    
#                     if success:
#                         response = f"PROTEIN:STATUS:PUMP:{pump_id_str}:{new_state_str}\n"
#                     else:
#                         response = f"ERROR: Failed to toggle Protein pump {pump_id_str}.\n"
#                 except (IndexError, ValueError):
#                     response = "ERROR: Invalid Protein pump command format.\n"
#                 conn.sendall(response.encode('utf-8'))
            
#             # ======================================================================
#             # 2. 阴道分泌物/CTC模块 - 调用【工业相机】控制器
#             # ======================================================================
#             elif command == "VAGINAL:TOGGLE_DEVICES" or command == "CTC:TOGGLE_DEVICES":
#                 is_ctc_command = (module_prefix == "CTC")
#                 print(f"[工业相机] 收到来自 {module_prefix} 的切换请求")
#                 with camera_lock:
#                     if is_any_camera_active and active_camera_type == "INDUSTRIAL":
#                         print("[工业相机] 正在关闭...")
#                         ind_cam.stop_stream()
#                         if is_ctc_command: controller.stop_liquid_biopsy()
#                         else: controller.stop_vaginal_secretion_detection()
#                         is_any_camera_active = False
#                         active_camera_type = None
#                         if is_ctc_command: are_ctc_devices_on = False
#                         response_state = "false"
#                     elif not is_any_camera_active:
#                         print("[工业相机] 正在启动...")
#                         if is_ctc_command: success = controller.start_liquid_biopsy()
#                         else: success = controller.start_vaginal_secretion_detection()
#                         if success: success = ind_cam.start_stream()
#                         if not success:
#                             ind_cam.stop_stream()
#                             if is_ctc_command: controller.stop_liquid_biopsy()
#                             else: controller.stop_vaginal_secretion_detection()
#                         if success:
#                             is_any_camera_active = True
#                             active_camera_type = "INDUSTRIAL"
#                             if is_ctc_command: are_ctc_devices_on = True
#                         response_state = "true" if success else "false"
#                     else:
#                         conn.sendall("ERROR:相机已被占用\n".encode('utf-8'))
#                         continue
#                 if is_ctc_command:
#                     response = f"CTC:STATUS:DEVICES:{response_state}\n"
#                 else:
#                     response = f"VAGINAL:STATUS:DEVICES:{response_state}\n"
#                 conn.sendall(response.encode('utf-8'))


#             elif command == "VAGINAL:CAPTURE_IMAGE":
#                 print("[工业相机] 正在捕获一帧...")
#                 image_bytes = ind_cam.get_latest_frame_jpeg()
#                 if image_bytes:
#                     base64_image_str = base64.b64encode(image_bytes).decode('utf-8')
#                     conn.sendall(f"VAGINAL:IMAGE_DATA:{base64_image_str}\n".encode('utf-8'))
#                     # 后台线程分析
#                     t = threading.Thread(target=mock_vaginal_analysis, args=(conn,))
#                     t.daemon = True
#                     t.start()
#                 else:
#                     conn.sendall("ERROR:无法获取当前帧\n".encode('utf-8'))
            
#             elif command == "CTC:START_RECORDING":
#                 with ctc_recording_lock:
#                     if not is_ctc_recording and is_any_camera_active and active_camera_type == "INDUSTRIAL":
#                         time.sleep(0.5)
#                         frame = ind_cam.latest_frame
#                         if frame is not None:
#                             h, w, _ = frame.shape
#                             timestamp = datetime.now().strftime("%Y%m%d_%H%M%S")
#                             ctc_video_path = f"./ctc_video_{timestamp}.mp4"
#                             fourcc = cv2.VideoWriter_fourcc(*'mp4v')
#                             ctc_video_writer = cv2.VideoWriter(ctc_video_path, fourcc, 20.0, (w, h))
#                             is_ctc_recording = True
#                             print(f"[CTC] 开始录像: {ctc_video_path}")
#                         else:
#                             conn.sendall("CTC:ERROR:无法获取相机帧尺寸\n".encode('utf-8'))
#                     else:
#                         print(f"[CTC] 无法开始录像 (is_recording: {is_ctc_recording}, cam_active: {is_any_camera_active})")
            
#             elif command == "CTC:STOP_AND_ANALYZE":
#                 video_to_analyze = None
#                 with ctc_recording_lock:
#                     if is_ctc_recording:
#                         is_ctc_recording = False
#                         if ctc_video_writer is not None:
#                             ctc_video_writer.release()
#                             ctc_video_writer = None
#                         video_to_analyze = ctc_video_path
#                         print(f"[CTC] 录像停止: {video_to_analyze}")
#                 if video_to_analyze:
#                     # 后台线程做CTC分析，不阻塞主线程
#                     t = threading.Thread(target=mock_ctc_analysis, args=(conn, video_to_analyze))
#                     t.daemon = True
#                     t.start()
            
#             else:
#                 conn.sendall(f"Unknown command: '{command}'\n".encode('utf-8'))


#     except ConnectionResetError:
#         print(f"[连接重置] {addr} 连接已由对方关闭。")
#     except Exception as e:
#         logging.exception(f"处理客户端 {addr} 时发生未捕获的错误")
#     finally:
#         with ctc_recording_lock:
#             if is_ctc_recording and ctc_video_writer is not None:
#                 ctc_video_writer.release()
#                 is_ctc_recording = False
#         print(f"[命令服务器] 连接关闭: {addr}")
#         conn.close()



# def start_command_server():
#     server_socket = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
#     server_socket.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
#     try:
#         server_socket.bind(('', 8888))
#         server_socket.listen()
#         print(f"[命令服务器] 已在端口 8888 启动并监听...")
#         while True:
#             conn, addr = server_socket.accept()
#             thread = threading.Thread(target=handle_client, args=(conn, addr))
#             thread.daemon = True
#             thread.start()
#     except OSError as e:
#         print(f"★★★ 致命错误: 无法绑定到端口 8888。错误: {e}")
#     except KeyboardInterrupt:
#         print("\n命令服务器正在关闭...")
#     finally:
#         server_socket.close()


# def video_writer_thread_func():
#     while True:
#         if is_ctc_recording and ctc_video_writer is not None:
#             frame = ind_cam.latest_frame
#             if frame is not None:
#                 with ctc_recording_lock:
#                     if ctc_video_writer is not None:
#                         ctc_video_writer.write(frame)
#         time.sleep(1 / 25)


# if __name__ == "__main__":
#     logging.basicConfig(level=logging.INFO, format='%(asctime)s - %(levelname)s - %(message)s')
#     print("--- 智能检测设备控制服务器 (V2.7 修复阻塞版) ---")
    
#     if arduino_controller.setup_arduino():
#         print("Arduino 控制器初始化成功。")
#     else:
#         print("★★★ 警告: Arduino 初始化失败。")
    
#     if ind_cam.initialize_sdk():
#         print("工业相机 SDK 初始化成功。")
#     else:
#         print("★★★ 警告: 工业相机初始化失败或未找到设备。")


#     writer_thread = threading.Thread(target=video_writer_thread_func)
#     writer_thread.daemon = True
#     writer_thread.start()
    
#     video_server = video_stream_server.start_video_server()
#     if video_server is None:
#         import sys
#         sys.exit(1)


#     try:
#         start_command_server()
#     finally:
#         print("\n服务器已停止，正在执行最终清理...")
#         if video_server:
#             video_server.shutdown()
#         usb_camera_controller.stop_stream()
#         ind_cam.cleanup_sdk()
#         if arduino_controller.is_connected():
#             arduino_controller.cleanup_arduino()
#         print("所有服务和硬件资源已成功清理。")
    
#     print("\n程序退出。")
