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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.lang.IllegalArgumentException

// 阴道分泌物界面的UI状态数据类
data class VaginalUiState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val isLiveStreamActive: Boolean = false, // 单一状态控制相机和LED
    val isAnalyzing: Boolean = false,
    val capturedImage: Bitmap? = null,
    val analysisResult: String? = null
)

class VaginalControlViewModel : ViewModel() {

    private val wifiManager = WifiConnectionManager
    private val _uiState = MutableStateFlow(VaginalUiState())
    val uiState = _uiState.asStateFlow()

    init {
        wifiManager.connectionState.onEach { state ->
            val currentState = _uiState.value
            val newState = if (state !is ConnectionState.Connected) {
                VaginalUiState(connectionState = state)
            } else {
                currentState.copy(connectionState = state)
            }
            _uiState.value = newState
        }.launchIn(viewModelScope)

        wifiManager.cameraState.onEach { cameraState ->
            // 当工业相机开启，并且所有者是 VAGINAL 时，我们的UI就更新
            val areMyDevicesOn = cameraState.isIndustrialCameraOn && cameraState.industrialCameraOwner == CameraOwner.VAGINAL
            _uiState.update { it.copy(isLiveStreamActive = areMyDevicesOn) }
        }.launchIn(viewModelScope)

        wifiManager.messages.onEach { message ->
            Log.d("WIFI_MESSAGE_TRACKER", "ViewModel收到原始消息: '$message'")
            handleDeviceMessage(message)
        }.launchIn(viewModelScope)
    }

    // 用户操作只发送指令
    fun toggleVaginalDevices() = sendCommand("VAGINAL:TOGGLE_DEVICES")

    // "拍照分析" 按钮现在会调用这个
    fun captureImageAndAnalyze() {
        if (!_uiState.value.isLiveStreamActive || _uiState.value.isAnalyzing) return

        // 进入分析中状态，并清除旧的图像和结果
        _uiState.value = _uiState.value.copy(
            isAnalyzing = true,
            capturedImage = null,
            analysisResult = null
        )
        sendCommand("VAGINAL:CAPTURE_IMAGE")
    }

    private fun sendCommand(command: String) {
        viewModelScope.launch {
            wifiManager.sendCommand(command)
        }
    }

    private fun handleDeviceMessage(message: String) {
        // 1. 关键：必须去除服务器发来的换行符，否则字符串匹配全错
        val cleanMessage = message.trim()

        if (!cleanMessage.startsWith("VAGINAL:")) return
        val parts = cleanMessage.split(":")

        when (parts.getOrNull(1)) {
            "STATUS" -> {
                Log.d("WIFI_MESSAGE_TRACKER", "消息被识别为STATUS，准备解析...")
                // 格式: VAGINAL:STATUS:CAMERA:true
                if (parts.size >= 4 && parts[2] == "DEVICES") {
                    val rawValue = parts[3].lowercase()
                    // 2. 关键：宽容的布尔值判断
                    val value = rawValue == "true" || rawValue == "1"
                    Log.d("WIFI_MESSAGE_TRACKER", "解析出的相机状态为: $value。准备更新UI State。")
                    _uiState.update { it.copy(isLiveStreamActive = value) }
                }
            }
            "IMAGE_DATA" -> {
                // 图片解析逻辑 (保持不变，略)
                if (parts.size < 3) return
                try {
                    val bytes = Base64.decode(parts[2], Base64.DEFAULT)
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    _uiState.update { it.copy(capturedImage = bmp) }
                } catch (e: Exception) { }
            }
            "RESULT" -> {
                val resultData = cleanMessage.substringAfter("VAGINAL:RESULT:")
                _uiState.update { it.copy(isAnalyzing = false, analysisResult = resultData.replace(";", "\n")) }
            }
        }
    }
}