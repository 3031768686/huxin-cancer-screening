#include <Arduino.h>

// =================================================================
// --- 1. 全局硬件引脚定义 (Final Pinout) ---
// =================================================================
// -- 步进电机 (液体活检)
const int MOTOR_PUL_PIN = 2;
const int MOTOR_DIR_PIN = 22;

// -- 灯源 (LEDs)
const int LED1_PIN = 3; // 灯源1: 用于 核酸检测 / 蛋白质检测
const int LED2_PIN = 5; // 灯源2: 用于 阴道分泌物 / 液体活检

// -- 加热片 (核酸检测, LOW 触发继电器)
const int HEATER_RELAY_PIN = 4;
#define RELAY_ON  LOW
#define RELAY_OFF HIGH

// -- 蠕动泵
const int PUMP1_IN1 = 26;  // 1号: 核酸 - 血清
const int PUMP1_IN2 = 27;
const int PUMP2_IN1 = 28;  // 2号: 核酸 - 石蜡油
const int PUMP2_IN2 = 29;
const int PUMP3_IN1 = 30; // 3号: 蛋白 - 血清
const int PUMP3_IN2 = 31;
const int PUMP4_IN1 = 32; // 4号: 蛋白 - 缓冲液
const int PUMP4_IN2 = 33;


// =================================================================
// --- 2. 全局功能参数定义 ---
// =================================================================
// -- 灯源亮度 (0-255)
const int LED1_BRIGHTNESS = 220;
const int LED2_BRIGHTNESS = 255;

// -- 步进电机速度 (微秒延时, 值越小速度越快)
const int MOTOR_PULSE_DELAY = 500;

// -- 加热任务时长 (毫秒)
const unsigned long HEATING_DURATION = 15000; // 15秒


// =================================================================
// --- 3. 全局状态管理变量 ---
// =================================================================
// -- 液体活检任务状态
bool isLiquidBiopsyRunning = false;

// -- 加热任务状态
bool isHeating = false;
unsigned long heatingStartTime = 0;
unsigned long lastPrintTime = 0;


// =================================================================
// --- 4. SETUP: 初始化 ---
// =================================================================
void setup() {
  Serial.begin(9600);

  // 初始化所有引脚为输出
  pinMode(MOTOR_PUL_PIN, OUTPUT);
  pinMode(MOTOR_DIR_PIN, OUTPUT);
  pinMode(LED1_PIN, OUTPUT);
  pinMode(LED2_PIN, OUTPUT);
  pinMode(HEATER_RELAY_PIN, OUTPUT);
  pinMode(PUMP1_IN1, OUTPUT);
  pinMode(PUMP1_IN2, OUTPUT);
  pinMode(PUMP2_IN1, OUTPUT);
  pinMode(PUMP2_IN2, OUTPUT);
  pinMode(PUMP3_IN1, OUTPUT);
  pinMode(PUMP3_IN2, OUTPUT);
  pinMode(PUMP4_IN1, OUTPUT);
  pinMode(PUMP4_IN2, OUTPUT);

  // 确保所有设备在启动时都处于关闭/停止状态
  analogWrite(LED1_PIN, 0);
  analogWrite(LED2_PIN, 0);
  digitalWrite(HEATER_RELAY_PIN, RELAY_OFF);
  digitalWrite(PUMP1_IN1, LOW); digitalWrite(PUMP1_IN2, LOW);
  digitalWrite(PUMP2_IN1, LOW); digitalWrite(PUMP2_IN2, LOW);
  digitalWrite(PUMP3_IN1, LOW); digitalWrite(PUMP3_IN2, LOW);
  digitalWrite(PUMP4_IN1, LOW); digitalWrite(PUMP4_IN2, LOW);
  
  printInstructions();
}


// =================================================================
// --- 5. LOOP: 主循环 ---
// =================================================================
void loop() {
  // 模块1: 监听并处理串口指令
  handleSerialCommands();

  // 模块2: 处理需要持续运行的后台任务
  handleBackgroundTasks();
}


// =================================================================
// --- 6. 核心功能函数 ---
// =================================================================

/**
 * @brief 打印操作指南
 */
void printInstructions() {
  Serial.println("\n--- 全功能生物检测控制系统 ---");
  Serial.println("系统待机中，请输入 '场景: 指令' (例如: 核酸检测: 打开相机)");
  Serial.println("\n--- 指令列表 ---");
  Serial.println(" [核酸检测]: 打开/关闭相机, 加入/停止加入血清, 加入/停止加入石蜡油, 开始加热");
  Serial.println(" [蛋白质检测]: 打开/关闭相机, 加入/停止加入血清, 加入/停止加入缓冲液");
  Serial.println(" [阴道分泌物]: 开始检测 / 停止检测");
  Serial.println(" [液体活检]: 开始检测 / 停止检测");
  Serial.println("------------------------------------");
}

/**
 * @brief 处理所有后台任务 (加热计时和电机脉冲)
 */
void handleBackgroundTasks() {
  // --- 加热任务处理器 ---
  if (isHeating) {
    unsigned long currentTime = millis();
    if (currentTime - heatingStartTime >= HEATING_DURATION) {
      isHeating = false;
      digitalWrite(HEATER_RELAY_PIN, RELAY_OFF);
      Serial.println("---------------------------");
      Serial.print("任务完成: 已自动加热 ");
      Serial.print(HEATING_DURATION / 1000);
      Serial.println(" 秒。");
      printInstructions();
    } else if (currentTime - lastPrintTime >= 1000) {
      lastPrintTime = currentTime;
      unsigned long elapsedTime = (currentTime - heatingStartTime) / 1000;
      Serial.print("当前已加热: ");
      Serial.print(elapsedTime);
      Serial.println(" 秒");
    }
  }

  // --- 液体活检任务处理器 (步进电机) ---
  if (isLiquidBiopsyRunning) {
    digitalWrite(MOTOR_PUL_PIN, HIGH);
    delayMicroseconds(MOTOR_PULSE_DELAY);
    digitalWrite(MOTOR_PUL_PIN, LOW);
    delayMicroseconds(MOTOR_PULSE_DELAY);
  }
}

/**
 * @brief 解析并执行串口指令
 */
void handleSerialCommands() {
  if (Serial.available() > 0) {
    String fullCommand = Serial.readStringUntil('\n');
    fullCommand.trim();

    if (fullCommand.length() == 0) return;

    Serial.print("\n>>> 指令收到: [");
    Serial.print(fullCommand);
    Serial.println("]");

    // --- 指令解析 ---
    int colonIndex = fullCommand.indexOf(':');
    String context = "";
    String action = "";

    if (colonIndex != -1) { // 找到了冒号，是 "场景: 指令" 格式
      context = fullCommand.substring(0, colonIndex);
      action = fullCommand.substring(colonIndex + 1);
      action.trim();
    } else { // 没找到冒号，可能是单指令
      action = fullCommand;
    }

    // --- 根据场景(context)和动作(action)执行 ---
    if (context.equals("核酸检测")) {
      handleNucleicAcidCommands(action);
    } else if (context.equals("蛋白质检测")) {
      handleProteinCommands(action);
    } else if (context.equals("阴道分泌物")) {
      handleVaginalSecretionsCommands(action);
    } else if (context.equals("液体活检")) {
      handleLiquidBiopsyCommands(action);
    } else {
      Serial.println("错误: 未知的场景或指令格式。");
    }
  }
}

// --- 7. 各场景的具体指令处理函数 ---

void handleNucleicAcidCommands(String action) {
  if (action.equals("打开相机")) {
    analogWrite(LED1_PIN, LED1_BRIGHTNESS);
    Serial.println("状态: [核酸检测] 灯源1已打开。");
  } else if (action.equals("关闭相机")) {
    analogWrite(LED1_PIN, 0);
    Serial.println("状态: [核酸检测] 灯源1已关闭。");
  } else if (action.equals("加入血清")) {
    digitalWrite(PUMP1_IN1, HIGH); digitalWrite(PUMP1_IN2, LOW);
    Serial.println("状态: [核酸检测] 蠕动泵1(血清)已启动。");
  } else if (action.equals("停止加入血清")) {
    digitalWrite(PUMP1_IN1, LOW); digitalWrite(PUMP1_IN2, LOW);
    Serial.println("状态: [核酸检测] 蠕动泵1(血清)已停止。");
  } else if (action.equals("加入石蜡油")) {
    digitalWrite(PUMP2_IN1, HIGH); digitalWrite(PUMP2_IN2, LOW);
    Serial.println("状态: [核酸检测] 蠕动泵2(石蜡油)已启动。");
  } else if (action.equals("停止加入石蜡油")) {
    digitalWrite(PUMP2_IN1, LOW); digitalWrite(PUMP2_IN2, LOW);
    Serial.println("状态: [核酸检测] 蠕动泵2(石蜡油)已停止。");
  } else if (action.equals("开始加热")) {
    if (!isHeating) {
      isHeating = true;
      heatingStartTime = millis();
      lastPrintTime = heatingStartTime;
      digitalWrite(HEATER_RELAY_PIN, RELAY_ON);
      Serial.print("状态: [核酸检测] 加热任务启动，将自动运行 ");
      Serial.print(HEATING_DURATION / 1000);
      Serial.println(" 秒。");
      Serial.println("当前已加热: 0 秒");
    } else {
      Serial.println("提示: 当前有加热任务正在进行中。");
    }
  } else {
    Serial.println("错误: [核酸检测] 场景下无此指令。");
  }
}

void handleProteinCommands(String action) {
  if (action.equals("打开相机")) {
    analogWrite(LED1_PIN, LED1_BRIGHTNESS);
    Serial.println("状态: [蛋白质检测] 灯源1已打开。");
  } else if (action.equals("关闭相机")) {
    analogWrite(LED1_PIN, 0);
    Serial.println("状态: [蛋白质检测] 灯源1已关闭。");
  } else if (action.equals("加入血清")) {
    digitalWrite(PUMP3_IN1, HIGH); digitalWrite(PUMP3_IN2, LOW);
    Serial.println("状态: [蛋白质检测] 蠕动泵3(血清)已启动。");
  } else if (action.equals("停止加入血清")) {
    digitalWrite(PUMP3_IN1, LOW); digitalWrite(PUMP3_IN2, LOW);
    Serial.println("状态: [蛋白质检测] 蠕动泵3(血清)已停止。");
  } else if (action.equals("加入缓冲液")) {
    digitalWrite(PUMP4_IN1, HIGH); digitalWrite(PUMP4_IN2, LOW);
    Serial.println("状态: [蛋白质检测] 蠕动泵4(缓冲液)已启动。");
  } else if (action.equals("停止加入缓冲液")) {
    digitalWrite(PUMP4_IN1, LOW); digitalWrite(PUMP4_IN2, LOW);
    Serial.println("状态: [蛋白质检测] 蠕动泵4(缓冲液)已停止。");
  } else {
    Serial.println("错误: [蛋白质检测] 场景下无此指令。");
  }
}

void handleVaginalSecretionsCommands(String action) {
  if (action.equals("开始检测")) {
    analogWrite(LED2_PIN, LED2_BRIGHTNESS);
    Serial.println("状态: [阴道分泌物] 灯源2已打开。");
  } else if (action.equals("停止检测")) {
    analogWrite(LED2_PIN, 0);
    Serial.println("状态: [阴道分泌物] 灯源2已关闭。");
  } else {
    Serial.println("错误: [阴道分泌物] 场景下无此指令。");
  }
}

void handleLiquidBiopsyCommands(String action) {
  if (action.equals("开始检测")) {
    if (!isLiquidBiopsyRunning) {
      isLiquidBiopsyRunning = true;
      digitalWrite(MOTOR_DIR_PIN, HIGH);
      analogWrite(LED2_PIN, LED2_BRIGHTNESS);
      Serial.println("状态: [液体活检] 步进电机和灯源2已启动。");
    } else {
      Serial.println("提示: [液体活检] 任务已在运行中。");
    }
  } else if (action.equals("停止检测")) {
    if (isLiquidBiopsyRunning) {
      isLiquidBiopsyRunning = false;
      analogWrite(LED2_PIN, 0);
      Serial.println("状态: [液体活检] 步进电机和灯源2已停止。");
    } else {
      Serial.println("提示: [液体活检] 任务已经停止。");
    }
  } else {
    Serial.println("错误: [液体活检] 场景下无此指令。");
  }
}
