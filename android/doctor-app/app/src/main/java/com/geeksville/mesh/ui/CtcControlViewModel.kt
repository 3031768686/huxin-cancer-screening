package com.geeksville.mesh.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.geeksville.mesh.net.CameraOwner
import com.geeksville.mesh.net.ConnectionState
import com.geeksville.mesh.net.WifiConnectionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * CTC界面的UI状态数据类。
 * 包含了驱动UI所需的所有状态。
 */
data class CtcUiState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val areDevicesOn: Boolean = false,
    val isRecording: Boolean = false, // 新增状态：追踪是否正在录像
    val isAnalyzing: Boolean = false,
    val analysisResult: AnalysisResult? = null
) {
    /**
     * 分析结果的数据结构。
     */
    data class AnalysisResult(
        val item: String,
        val method: String,
        val count: String,
        val time: String
    )
}

/**
 * CTC控制界面的ViewModel。
 * 负责状态管理和业务逻辑，与UI（Fragment）完全分离。
 */
class CtcControlViewModel : ViewModel() {

    private val wifiManager = WifiConnectionManager
    private val _uiState = MutableStateFlow(CtcUiState())
    val uiState = _uiState.asStateFlow()

    init {
        // 监听连接状态
        wifiManager.connectionState.onEach { state ->
            if (state !is ConnectionState.Connected) {
                // 连接断开时，重置所有状态
                _uiState.value = CtcUiState(connectionState = state)
            } else {
                _uiState.update { it.copy(connectionState = state) }
            }
        }.launchIn(viewModelScope)

        // 监听全局相机状态
        wifiManager.cameraState.onEach { cameraState ->
            val areMyDevicesOn = cameraState.isIndustrialCameraOn && cameraState.industrialCameraOwner == CameraOwner.CTC
            _uiState.update { it.copy(areDevicesOn = areMyDevicesOn) }
        }.launchIn(viewModelScope)

        // 监听从设备接收的消息
        wifiManager.messages.onEach { message ->
            handleDeviceMessage(message)
        }.launchIn(viewModelScope)
    }

    /**
     * 用户操作：开启或关闭CTC相关设备（LED、相机、泵）。
     */
    fun toggleCtcDevices() {
        wifiManager.toggleCameraFor(CameraOwner.CTC)
    }

    /**
     * ★★★★★ 核心业务逻辑 ★★★★★
     * 用户操作：切换录像和分析状态。
     * - 如果当前未录像 -> 发送开始录像指令。
     * - 如果当前正在录像 -> 发送停止录像并分析的指令。
     */
    fun toggleRecordingAndAnalysis() {
        val currentState = _uiState.value
        // 安全检查：如果设备未开启或正在分析中，则不执行任何操作。
        if (!currentState.areDevicesOn || currentState.isAnalyzing) return

        if (currentState.isRecording) {
            // 场景：当前正在录像，用户点击了“停止并分析”。
            _uiState.update { it.copy(isRecording = false, isAnalyzing = true) }
            sendCommand("CTC:STOP_AND_ANALYZE")
        } else {
            // 场景：当前未录像，用户点击了“开始录像”。
            // 开始新的录像时，清除上一次的分析结果。
            _uiState.update { it.copy(isRecording = true, analysisResult = null) }
            sendCommand("CTC:START_RECORDING")
        }
    }

    /**
     * 向设备发送指令的私有方法。
     */
    private fun sendCommand(command: String) {
        viewModelScope.launch {
            wifiManager.sendCommand(command)
        }
    }

    /**
     * 处理从设备接收到的消息。
     */
    private fun handleDeviceMessage(message: String) {
        if (!message.startsWith("CTC:")) return
        val parts = message.trim().split(":", limit = 3)
        if (parts.size < 2) return

        when (parts[1]) {
            // 例如: "CTC:RESULT:循环肿瘤细胞;微流控芯片;12 cells/7.5mL;15:32"
            "RESULT" -> {
                val resultData = parts.getOrNull(2) ?: ""
                val resultParts = resultData.split(";")

                _uiState.update {
                    it.copy(
                        isAnalyzing = false, // 分析流程结束
                        analysisResult = CtcUiState.AnalysisResult(
                            item = resultParts.getOrElse(0) { "检测项目: N/A" }.substringAfter(":").trim(),
                            method = resultParts.getOrElse(1) { "检测方法: N/A" }.substringAfter(":").trim(),
                            count = resultParts.getOrElse(2) { "CTC数量: N/A" }.substringAfter(":").trim(),
                            time = resultParts.getOrElse(3) { "检测时间: N/A" }.substringAfter(":").trim()
                        )
                    )
                }
            }
            // 例如: "CTC:ERROR:分析失败"
            "ERROR" -> {
                val errorMessage = parts.getOrNull(2) ?: "未知错误"
                // 收到错误时，重置录像和分析状态
                _uiState.update { it.copy(isRecording = false, isAnalyzing = false) }
                Log.e("CtcViewModel", "收到来自服务器的错误: $errorMessage")
                // 可以在这里通过一个SharedFlow/Channel将错误信息发送给Fragment来显示Toast
            }
        }
    }
}