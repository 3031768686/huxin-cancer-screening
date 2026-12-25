package com.geeksville.mesh.net

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.Socket

// 新增：定义相机的使用者 (从之前的方案中保留)
enum class CameraOwner {
    NONE, // 无人使用
    PCR,        // 核酸模块 (使用普通相机)
    PROTEIN,    // 蛋白质模块 (使用普通相机)
    CTC,        // CTC模块 (使用工业相机)
    VAGINAL     // 阴道分泌物模块 (使用工业相机)
}

/**
 * ★ 修改: 相机共享状态现在需要区分两组相机
 */
data class SharedCameraState(
    // 普通相机 (ID 0) 的状态
    val commonCameraOwner: CameraOwner = CameraOwner.NONE,
    val isCommonCameraOn: Boolean = false,
    // 工业相机 (ID 1) 的状态
    val industrialCameraOwner: CameraOwner = CameraOwner.NONE,
    val isIndustrialCameraOn: Boolean = false
)


/**
 * 定义网络连接状态的密封类。
 */
sealed class ConnectionState {
    object Disconnected : ConnectionState()
    object Connecting : ConnectionState()
    object Connected : ConnectionState()
    data class Failed(val message: String) : ConnectionState()
}

/**
 * 一个单例的网络连接管理器，负责在整个应用生命周期内维护一个Socket连接。
 * 【重大修改】: 此管理器现在是相机状态的“单一事实来源”。
 * 它跟踪哪个模块（PCR或蛋白质）正在使用相机，并向整个应用广播此状态。
 */
object WifiConnectionManager {

    private const val TAG = "WifiConnectionManager"

    private var socket: Socket? = null
    private var writer: PrintWriter? = null
    private var reader: BufferedReader? = null

    // 使用 StateFlow 暴露当前的连接状态
    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState = _connectionState.asStateFlow()

    // 使用 Channel 来作为消息队列，防止关键消息（如结果、图片）丢失。
    private val _messages = Channel<String>(Channel.UNLIMITED)
    val messages = _messages.receiveAsFlow()

    // ★ 修改: 增强的相机状态，现在可以管理两种相机
    private val _cameraState = MutableStateFlow(SharedCameraState())
    val cameraState = _cameraState.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    /**
     * 连接到指定的设备。 (代码来自您的版本，未修改)
     */
    fun connect(ip: String, port: Int) {
        if (_connectionState.value is ConnectionState.Connected || _connectionState.value is ConnectionState.Connecting) {
            return
        }

        scope.launch {
            _connectionState.value = ConnectionState.Connecting
            try {
                val newSocket = Socket(ip, port)
                socket = newSocket
                writer = PrintWriter(OutputStreamWriter(newSocket.getOutputStream()), true)
                reader = BufferedReader(InputStreamReader(newSocket.getInputStream()))

                _connectionState.value = ConnectionState.Connected
                Log.i(TAG, "成功连接到 $ip:$port")

                listenForMessages()

            } catch (e: Exception) {
                Log.e(TAG, "连接失败: ${e.message}", e)
                _connectionState.value = ConnectionState.Failed(e.message ?: "未知错误")
                disconnect()
            }
        }
    }

    /**
     * 【增强函数】: 用于模块请求切换相机状态。
     * 这是实现两组相机互斥锁的关键。
     */
    fun toggleCameraFor(requester: CameraOwner) {
        scope.launch {
            val currentState = _cameraState.value
            var canProceed = false
            var command = ""

            when (requester) {
                // 普通相机组的逻辑
                CameraOwner.PCR, CameraOwner.PROTEIN -> {
                    if (currentState.commonCameraOwner == CameraOwner.NONE || currentState.commonCameraOwner == requester) {
                        canProceed = true
                        // ★ 命令是 PCR:TOGGLE_CAMERA 或 PROTEIN:TOGGLE_CAMERA
                        command = if (requester == CameraOwner.PCR) "PCR:TOGGLE_CAMERA" else "PROTEIN:TOGGLE_CAMERA"
                    } else {
                        _messages.trySend("ERROR: 普通相机正被 ${currentState.commonCameraOwner} 模块使用")
                    }
                }
                // 工业相机组的逻辑
                CameraOwner.CTC -> {
                    if (currentState.industrialCameraOwner == CameraOwner.NONE || currentState.industrialCameraOwner == requester) {
                        canProceed = true
                        // ★ 命令是您指定的 CTC:TOGGLE_DEVICES
                        command = "CTC:TOGGLE_DEVICES"
                    } else {
                        _messages.trySend("ERROR: 工业相机正被 ${currentState.industrialCameraOwner} 模块使用")
                    }
                }
                CameraOwner.VAGINAL -> {
                    if (currentState.industrialCameraOwner == CameraOwner.NONE || currentState.industrialCameraOwner == requester) {
                        canProceed = true
                        // ★ 命令是您指定的 VAGINAL:TOGGLE_DEVICES
                        command = "VAGINAL:TOGGLE_DEVICES"
                    } else {
                        _messages.trySend("ERROR: 工业相机正被 ${currentState.industrialCameraOwner} 模块使用")
                    }
                }
                CameraOwner.NONE -> return@launch
            }

            if (canProceed) {
                sendCommand(command) // 使用 sendCommand 发送
            } else {
                Log.w(TAG, "相机使用冲突。来自 $requester 的请求被拒绝。")
            }
        }
    }

    /**
     * 发送简单命令，如分析或设备控制（不包括相机切换）。
     */
    fun sendCommand(command: String) {
        if (_connectionState.value !is ConnectionState.Connected) {
            Log.w(TAG, "尝试发送指令，但未连接: $command")
            return
        }
        scope.launch {
            writer?.println(command)
            Log.d(TAG, "已发送指令: $command")
        }
    }
    fun sendCommandToDevice(command: String) {
        sendCommand(command)
    }
    /**
     * 【新函数】: 专门处理相机状态消息，并更新共享状态。
     * @return 如果消息是相机状态消息并已处理，则返回true。
     */
    // ★★★★★ 增强的消息处理函数 ★★★★★
    private fun handleCameraStatusMessage(message: String): Boolean {
        val parts = message.split(":")

        // 检查是否是相机状态消息 (来自PCR/PROTEIN)
        if (parts.size == 4 && parts[1] == "STATUS" && parts[2] == "CAMERA") {
            val moduleStr = parts[0]
            val isOn = parts[3].toBooleanStrictOrNull() ?: false
            val owner = when (moduleStr) {
                "PCR" -> CameraOwner.PCR
                "PROTEIN" -> CameraOwner.PROTEIN
                else -> return false
            }

            val currentState = _cameraState.value
            val newState = if (isOn) {
                currentState.copy(commonCameraOwner = owner, isCommonCameraOn = true)
            } else {
                currentState.copy(commonCameraOwner = CameraOwner.NONE, isCommonCameraOn = false)
            }
            _cameraState.value = newState
            Log.d(TAG, "已更新普通相机状态: $newState")
            return true
        }

        // ★ 检查是否是设备状态消息 (来自CTC/VAGINAL)
        if (parts.size == 4 && parts[1] == "STATUS" && parts[2] == "DEVICES") {
            val moduleStr = parts[0]
            val isOn = parts[3].toBooleanStrictOrNull() ?: false
            val owner = when (moduleStr) {
                "CTC" -> CameraOwner.CTC
                "VAGINAL" -> CameraOwner.VAGINAL
                else -> return false
            }

            val currentState = _cameraState.value
            val newState = if (isOn) {
                currentState.copy(industrialCameraOwner = owner, isIndustrialCameraOn = true)
            } else {
                currentState.copy(industrialCameraOwner = CameraOwner.NONE, isIndustrialCameraOn = false)
            }
            _cameraState.value = newState
            Log.d(TAG, "已更新工业相机状态: $newState")
            return true
        }

        return false // 不是任何我们关心的状态消息
    }

    /**
     * 在一个循环中监听来自Socket的消息。
     * 【修改】: 增加了对相机状态消息的特殊处理。
     */
    private suspend fun listenForMessages() {
        val currentReader = reader ?: return

        while (scope.isActive && _connectionState.value is ConnectionState.Connected) {
            try {
                val firstLine = currentReader.readLine()
                if (firstLine == null) {
                    Log.w(TAG, "连接已由对方关闭 (readLine returned null)")
                    disconnect()
                    break
                }
                Log.d(TAG, "收到原始消息，长度: ${firstLine.length}")

                // 1. 优先检查是否是相机状态消息
                handleCameraStatusMessage(firstLine)
                // 【新增】首先检查是否是相机状态消息
                    _messages.send(firstLine)
                 } catch (e: Exception) {
                if (scope.isActive) {
                    Log.e(TAG, "读取消息时出错", e)
                    _connectionState.value = ConnectionState.Failed("读取数据时出错: ${e.message}")
                    disconnect()
                }
                break
            }
        }
    }

    /**
     * 断开当前连接并清理所有资源。(代码来自您的版本，未修改)
     */
    fun disconnect() {
        if (_connectionState.value is ConnectionState.Disconnected) return

        // ★ 修改: 重置增强的相机状态
        _cameraState.value = SharedCameraState()
        _connectionState.value = ConnectionState.Disconnected

        try {
            socket?.close()
        } catch (e: Exception) {
            Log.e(TAG, "关闭socket时出错", e)
        } finally {
            socket = null
            writer = null
            reader = null
            Log.i(TAG, "连接已断开，资源已清理")
        }
    }
}
