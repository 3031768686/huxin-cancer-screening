# pump_controller.py

import arduino_controller
import threading

# --- 状态管理 ---
# 使用一个字典来追踪每个泵的当前状态 (True: ON, False: OFF)
# 索引 0: PCR 血清泵 (硬件泵1)
# 索引 1: PCR 石蜡油泵 (硬件泵2)
# 索引 2: 蛋白质 血清泵 (硬件泵3)
# 索引 3: 蛋白质 缓冲液泵 (硬件泵4)
pump_states = {
    0: False,
    1: False,
    2: False,
    3: False
}
state_lock = threading.Lock() # 确保线程安全

def toggle_peristaltic_pump(pump_index):
    """
    切换指定索引的蠕动泵的状态，并返回操作结果和新状态。

    Args:
        pump_index (int): 硬件泵的索引 (0, 1, 2, 3)。

    Returns:
        tuple: (bool, str) -> (操作是否成功, 新状态的字符串 'true' 或 'false')
    """
    with state_lock:
        # 1. 检查索引是否有效
        if pump_index not in pump_states:
            print(f"[Pump Logic] 错误: 无效的泵索引 {pump_index}")
            return False, "false"

        # 2. 获取当前状态并决定目标状态
        current_state_is_on = pump_states.get(pump_index, False)
        target_state_is_on = not current_state_is_on

        # 3. ★★★ 核心逻辑：根据泵索引和目标状态，构建正确的Arduino命令 ★★★
        arduino_command = ""
        if pump_index == 0: # PCR - 血清泵
            context = "核酸检测"
            action = "加入血清" if target_state_is_on else "停止加入血清"
            arduino_command = f"{context}:{action}"
        elif pump_index == 1: # PCR - 石蜡油泵
            context = "核酸检测"
            action = "加入石蜡油" if target_state_is_on else "停止加入石蜡油"
            arduino_command = f"{context}:{action}"
        elif pump_index == 2: # 蛋白质 - 血清泵
            context = "蛋白质检测"
            action = "加入血清" if target_state_is_on else "停止加入血清"
            arduino_command = f"{context}:{action}"
        elif pump_index == 3: # 蛋白质 - 缓冲液泵
            context = "蛋白质检测"
            action = "加入缓冲液" if target_state_is_on else "停止加入缓冲液"
            arduino_command = f"{context}:{action}"
        else:
            # 理论上不会执行到这里，但作为安全措施
            print(f"[Pump Logic] 错误: 无法为索引 {pump_index} 构建命令")
            return False, "false"

        print(f"[Pump Logic] 切换蠕动泵 {pump_index + 1}。目标状态: {'ON' if target_state_is_on else 'OFF'}。发送指令: '{arduino_command}'")

        # 4. 发送命令到Arduino
        success = arduino_controller.send_command(arduino_command)

        # 5. 如果发送成功，更新内部状态并准备返回值
        if success:
            pump_states[pump_index] = target_state_is_on
            new_state_str = "true" if target_state_is_on else "false"
            print(f"[Pump Logic] 泵 {pump_index + 1} 指令发送成功。新状态为 {new_state_str.upper()}。")
            return True, new_state_str
        else:
            print(f"[Pump Logic] 错误: 泵 {pump_index + 1} 指令发送失败。")
            # 保持旧状态不变
            old_state_str = "true" if current_state_is_on else "false"
            return False, old_state_str