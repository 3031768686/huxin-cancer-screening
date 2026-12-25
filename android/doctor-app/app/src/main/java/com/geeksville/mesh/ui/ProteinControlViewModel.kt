package com.geeksville.mesh.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.geeksville.mesh.net.CameraOwner
import com.geeksville.mesh.net.ConnectionState
import com.geeksville.mesh.net.WifiConnectionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 蛋白质界面的UI状态数据类。
 */
data class ProteinUiState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val isMyCameraOn: Boolean = false,      // 相机是否为蛋白质模块开启
    val isCameraAvailable: Boolean = true,  // 相机是否空闲
    val isSerumPumpOn: Boolean = false,     // 血清泵状态
    val isBufferPumpOn: Boolean = false,    // 缓冲液泵状态
    val isAnalyzing: Boolean = false,
    val rinseRemainingSeconds: Int = 0,
    val rinseTotalSeconds: Int = 120,
    val capturedImageBitmap: Bitmap? = null,
    val analysisResult: AnalysisResult? = null,
    val errorMessage: String? = null
) {
    data class AnalysisResult(
        val item: String,
        val method: String,
        val result: String,
        val concentration: String
    )
}

/**
 * ProteinControlFragment的ViewModel。
 */
class ProteinControlViewModel : ViewModel() {

    companion object {
        private const val TAG = "ProteinControlVM"
    }

    private val wifiManager = WifiConnectionManager
    private val _uiState = MutableStateFlow(ProteinUiState())
    val uiState = _uiState.asStateFlow()

    init {
        // 1. 监听连接状态
        wifiManager.connectionState.onEach { state ->
            val currentState = _uiState.value
            val newState = if (state !is ConnectionState.Connected) {
                ProteinUiState(connectionState = state)
            } else {
                currentState.copy(connectionState = state)
            }
            _uiState.value = newState
        }.launchIn(viewModelScope)

        // 2. 监听共享的相机状态
        wifiManager.cameraState.onEach { cameraState ->
            val isMyCameraOn = cameraState.isCommonCameraOn && cameraState.commonCameraOwner == CameraOwner.PROTEIN
            val isCameraAvailable = cameraState.commonCameraOwner == CameraOwner.NONE

            _uiState.update {
                it.copy(
                    isMyCameraOn = isMyCameraOn,
                    isCameraAvailable = isCameraAvailable
                )
            }
        }.launchIn(viewModelScope)

        // 3. 监听设备消息
        wifiManager.messages.onEach { message ->
            handleDeviceMessage(message)
        }.launchIn(viewModelScope)
    }

    // --- 用户操作 ---
    fun toggleProteinCamera() = wifiManager.toggleCameraFor(CameraOwner.PROTEIN)

    fun captureAndAnalyzeProtein() {
        if (!_uiState.value.isMyCameraOn || _uiState.value.isAnalyzing) return
        _uiState.update { it.copy(isAnalyzing = true, capturedImageBitmap = null, analysisResult = null, errorMessage = null) }
        sendCommand("PROTEIN:CAPTURE_IMAGE")
    }

    // 对应 pump_controller.py: id 1 -> 血清, id 2 -> 缓冲液
    fun toggleSerumPump() = sendCommand("PROTEIN:TOGGLE_PUMP:1")
    fun toggleBufferPump() = sendCommand("PROTEIN:TOGGLE_PUMP:2")

    private fun sendCommand(command: String) {
        viewModelScope.launch {
            wifiManager.sendCommand(command)
        }
    }

    // ★★★ 核心修复逻辑 ★★★
    private fun handleDeviceMessage(message: String) {
        val cleanMessage = message.trim()
        Log.d(TAG, "处理消息 (Cleaned): $cleanMessage")

        _uiState.update { currentState ->
            // 1. 创建一个可变变量，它将累积本次消息带来的所有状态变化
            var newState = currentState

            // 2. 根据消息类型，逐步修改 newState
            when {
                cleanMessage.startsWith("ERROR:") -> {
                    val errorText = cleanMessage.substringAfter("ERROR:").trim()
                    newState = newState.copy(errorMessage = errorText, isAnalyzing = false)
                }

                cleanMessage.startsWith("PROTEIN:IMAGE_DATA:") -> {
                    val base64String = cleanMessage.substringAfter("PROTEIN:IMAGE_DATA:")
                    try {
                        val decodedBytes = Base64.decode(base64String, Base64.DEFAULT)
                        val bitmap = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
                        newState = newState.copy(capturedImageBitmap = bitmap)
                    } catch (e: Exception) {
                        Log.e(TAG, "图片解码失败", e)
                        newState = newState.copy(errorMessage = "图片解码失败")
                    }
                }

                cleanMessage.startsWith("PROTEIN:") -> {
                    val parts = cleanMessage.split(":")
                    if (parts.size >= 2) {
                        when (parts[1]) {
                            "STATUS" -> {
                                if (parts.getOrNull(2) == "PUMP") {
                                    val pumpId = parts.getOrNull(3)
                                    val value = parts.getOrNull(4).toRobustBoolean()
                                    newState = when (pumpId) {
                                        "1" -> newState.copy(isSerumPumpOn = value)
                                        "2" -> newState.copy(isBufferPumpOn = value)
                                        else -> newState // 如果 pumpId 无效，状态不变
                                    }
                                }
                            }
                            "RESULT" -> {
                                val resultData = cleanMessage.substringAfter("PROTEIN:RESULT:")
                                val resultMap = resultData.split(";")
                                    .mapNotNull { part ->
                                        val keyValue = part.split(":", limit = 2)
                                        if (keyValue.size == 2) keyValue[0].trim() to keyValue[1].trim() else null
                                    }.toMap()

                                newState = newState.copy(
                                    isAnalyzing = false,
                                    analysisResult = ProteinUiState.AnalysisResult(
                                        item = resultMap["检测项目"] ?: "N/A",
                                        method = resultMap["检测方法"] ?: "N/A",
                                        result = resultMap["结果"] ?: "N/A",
                                        concentration = resultMap["浓度"] ?: "N/A"
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // 3. 返回经过所有修改后最终的、完整的新状态
            newState
        }
    }
    private fun String?.toRobustBoolean(): Boolean {
        if (this == null) return false
        val normalized = this.trim().lowercase()
        return normalized == "true" || normalized == "1" || normalized == "on"
    }
}