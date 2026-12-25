#  device_controller.py
# ----------------------------------------------------

# 这个模块负责与 Arduino 进行串口通信
import arduino_controller 

# =================================================================
# --- 1. 核酸检测 (Nucleic Acid Detection) ---
# =================================================================

def turn_on_nucleic_acid_camera():
    """开启用于核酸检测的灯源1 (LED1)"""
    command = "核酸检测: 打开相机"
    print(f"[Device Controller] 发送指令: '{command}'")
    return arduino_controller.send_command(command)

def turn_off_nucleic_acid_camera():
    """关闭用于核酸检测的灯源1 (LED1)"""
    command = "核酸检测: 关闭相机"
    print(f"[Device Controller] 发送指令: '{command}'")
    return arduino_controller.send_command(command)

def start_nucleic_acid_serum_pump():
    """启动核酸检测的血清泵 (蠕动泵1)"""
    command = "核酸检测: 加入血清"
    print(f"[Device Controller] 发送指令: '{command}'")
    return arduino_controller.send_command(command)

def stop_nucleic_acid_serum_pump():
    """停止核酸检测的血清泵 (蠕动泵1)"""
    command = "核酸检测: 停止加入血清"
    print(f"[Device Controller] 发送指令: '{command}'")
    return arduino_controller.send_command(command)

def start_nucleic_acid_paraffin_pump():
    """启动核酸检测的石蜡油泵 (蠕动泵2)"""
    command = "核酸检测: 加入石蜡油"
    print(f"[Device Controller] 发送指令: '{command}'")
    return arduino_controller.send_command(command)

def stop_nucleic_acid_paraffin_pump():
    """停止核酸检测的石蜡油泵 (蠕动泵2)"""
    command = "核酸检测: 停止加入石蜡油"
    print(f"[Device Controller] 发送指令: '{command}'")
    return arduino_controller.send_command(command)

def start_heating():
    """开始加热 (继电器)"""
    command = "核酸检测: 开始加热"
    print(f"[Device Controller] 发送指令: '{command}'")
    return arduino_controller.send_command(command)


# =================================================================
# --- 2. 蛋白质检测 (Protein Detection) ---
# =================================================================

def turn_on_protein_camera():
    """开启用于蛋白质检测的灯源1 (LED1)"""
    command = "蛋白质检测: 打开相机"
    print(f"[Device Controller] 发送指令: '{command}'")
    return arduino_controller.send_command(command)

def turn_off_protein_camera():
    """关闭用于蛋白质检测的灯源1 (LED1)"""
    command = "蛋白质检测: 关闭相机"
    print(f"[Device Controller] 发送指令: '{command}'")
    return arduino_controller.send_command(command)

def start_protein_serum_pump():
    """启动蛋白质检测的血清泵 (蠕动泵3)"""
    command = "蛋白质检测: 加入血清"
    print(f"[Device Controller] 发送指令: '{command}'")
    return arduino_controller.send_command(command)

def stop_protein_serum_pump():
    """停止蛋白质检测的血清泵 (蠕动泵3)"""
    command = "蛋白质检测: 停止加入血清"
    print(f"[Device Controller] 发送指令: '{command}'")
    return arduino_controller.send_command(command)

def start_protein_buffer_pump():
    """启动蛋白质检测的缓冲液泵 (蠕动泵4)"""
    command = "蛋白质检测: 加入缓冲液"
    print(f"[Device Controller] 发送指令: '{command}'")
    return arduino_controller.send_command(command)

def stop_protein_buffer_pump():
    """停止蛋白质检测的缓冲液泵 (蠕动泵4)"""
    command = "蛋白质检测: 停止加入缓冲液"
    print(f"[Device Controller] 发送指令: '{command}'")
    return arduino_controller.send_command(command)


# =================================================================
# --- 3. 阴道分泌物检测 (Vaginal Secretions Detection) ---
# =================================================================

def start_vaginal_secretion_detection():
    """开始阴道分泌物检测 (开启灯源2)"""
    command = "阴道分泌物: 开始检测"
    print(f"[Device Controller] 发送指令: '{command}'")
    return arduino_controller.send_command(command)

def stop_vaginal_secretion_detection():
    """停止阴道分泌物检测 (关闭灯源2)"""
    command = "阴道分泌物: 停止检测"
    print(f"[Device Controller] 发送指令: '{command}'")
    return arduino_controller.send_command(command)


# =================================================================
# --- 4. 液体活检 (Liquid Biopsy / CTC) ---
# =================================================================

def start_liquid_biopsy():
    """开始液体活检 (启动步进电机和灯源2)"""
    command = "液体活检: 开始检测"
    print(f"[Device Controller] 发送指令: '{command}'")
    return arduino_controller.send_command(command)

def stop_liquid_biopsy():
    """停止液体活检 (停止步进电机和灯源2)"""
    command = "液体活检: 停止检测"
    print(f"[Device Controller] 发送指令: '{command}'")
    return arduino_controller.send_command(command)
