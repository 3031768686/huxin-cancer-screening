# firmware —— Arduino Mega 2560 下位机固件

串口协议：`/dev/ttyUSB0`，9600 8N1，UTF-8 文本行，格式 `场景: 作用`（如 `核酸检测: 打开相机`）。

## 两个版本

| 目录 | 说明 |
|---|---|
| `peristaltic_pump_thermostat/` | **板上实际烧录版本**。文件前 286 行为注释掉的旧恒温版（MAX6675 + 60 ℃ 反馈），第 287 行起为生效的定时版逻辑 |
| `peristaltic_pump/` | 精简定时版（291 行），生效逻辑与上面完全一致，仅去掉注释旧代码 |

生效固件功能：
- 4 路蠕动泵（D26–D33）
- 2 路 PWM 灯源（D3=220/255，D5=255）
- 加热继电器（D4，**低电平触发**），15 秒定时自动关闭
- 步进电机（D2 脉冲 500 µs 半周期 + D22 方向），用于液体活检

## 编译与烧录

```bash
arduino-cli compile --fqbn arduino:avr:mega peristaltic_pump_thermostat
arduino-cli upload  -p /dev/ttyUSB0 --fqbn arduino:avr:mega peristaltic_pump_thermostat
```

依赖：`arduino:avr` core（ATmega2560）。当前生效代码不依赖第三方库（旧恒温版需 `MAX6675` 库）。

## 指令集

| 场景 | 指令 |
|---|---|
| 核酸检测 | 打开相机 / 关闭相机 / 加入血清 / 停止加入血清 / 加入石蜡油 / 停止加入石蜡油 / 开始加热 |
| 蛋白质检测 | 打开相机 / 关闭相机 / 加入血清 / 停止加入血清 / 加入缓冲液 / 停止加入缓冲液 |
| 阴道分泌物 | 开始检测 / 停止检测 |
| 液体活检 | 开始检测 / 停止检测 |

> 详细引脚表与串口协议见 `../docs/开发板技术文档.md` 第 1.4 节与第 3.3 节。
> `../archive/arduino-code-backup.txt` 保留了从树莓派时代迁移前的三份 Arduino 草图（含 LED PWM 测试）。
