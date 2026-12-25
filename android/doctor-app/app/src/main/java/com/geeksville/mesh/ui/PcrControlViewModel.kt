package com.geeksville.mesh.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


/**
 * 用于PCR控制界面的UI状态的数据类。
 */
data class PcrUiState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    //val isCameraOn: Boolean = false,
    val isMyCameraOn: Boolean = false,     // 新状态：相机是否为此模块打开
    val isCameraAvailable: Boolean = true, // 新状态：相机按钮是否可用
    val isSerumPumpOn: Boolean = false,
    val isParaffinOilPumpOn: Boolean = false,
    val progress: Int = 0,
    val remainingSeconds: Int = 0,
    val result: String? = null,
    val ctValue: String? = null,
    val errorMessage: String? = null,
    val analysisResult: String? = null,
    val isHeating: Boolean = false,
    val heatingProgress: Int = 0,        // 新增：加热进度 (0-100)
    val heatingRemainingSeconds: Int = 0, // 新增：加热剩余秒数
    val capturedImageBitmap: Bitmap? = null,// 修改为 Bitmap? 类型
    val savedImageUri: Uri? = null
)

/**
 * PcrControlFragment的ViewModel。
 * 它作为UI和全局WifiConnectionManager之间的桥梁。
 */
class PcrControlViewModel : ViewModel() {
    // 添加 companion object 来定义 TAG
    companion object {
        private const val TAG = "PcrControlViewModel"
    }
    private val wifiManager = WifiConnectionManager
    private val _uiState = MutableStateFlow(PcrUiState())
    val uiState = _uiState.asStateFlow()

    init {
        wifiManager.connectionState.onEach { state ->
            val currentState = _uiState.value
            val newState = if (state !is ConnectionState.Connected) {
                // 如果断开连接，重置所有状态
                PcrUiState(connectionState = state)
            } else {
                currentState.copy(connectionState = state)
            }
            _uiState.value = newState
        }.launchIn(viewModelScope)

        // 【新】监听共享的相机状态
        wifiManager.cameraState.onEach { cameraState ->
            // isMyCameraOn: 只有当普通相机开启，且使用者是我(PCR)时，才为true。
            val isMyCameraOn = cameraState.isCommonCameraOn && cameraState.commonCameraOwner == CameraOwner.PCR

            // isCameraAvailable: 只有当普通相机空闲时，才为true。
            // 这意味着“开启相机”这个动作只有在相机空闲时才可进行。
            val isCameraAvailable = cameraState.commonCameraOwner == CameraOwner.NONE

            _uiState.update {
                it.copy(
                    isMyCameraOn = isMyCameraOn,
                    isCameraAvailable = isCameraAvailable
                )
            }
        }.launchIn(viewModelScope)

        // 监听特定于模块的消息 (现在不包含相机状态消息)
        wifiManager.messages.onEach { message ->
            handleDeviceMessage(message)
        }.launchIn(viewModelScope)
    }
    // --- 用户操作意图 ---
    fun toggleCamera() = wifiManager.toggleCameraFor(CameraOwner.PCR)
    fun startHeating() = sendCommand("PCR:START_HEATING")
    fun captureAndAnalyze() = sendCommand("PCR:CAPTURE_IMAGE") // 确保命令是这个
    fun toggleSerumPump() = sendCommand("PCR:TOGGLE_PUMP:1")
    fun toggleParaffinOilPump() = sendCommand("PCR:TOGGLE_PUMP:2")

    // ★★★ START: 新增保存图片的核心方法 ★★★
    /**
     * 将给定的 Bitmap 保存到设备的公共图库中。
     * @param context Context对象，用于访问ContentResolver。必须从UI层（Fragment/Activity）传入。
     * @param bitmap 要保存的图片。
     */
    fun saveCapturedImageToGallery(context: Context, bitmap: Bitmap?) {
        if (bitmap == null) {
            _uiState.update { it.copy(errorMessage = "没有图像可保存") }
            return
        }

        // 使用 IO 调度器执行文件操作，避免阻塞主线程
        viewModelScope.launch(Dispatchers.IO) {
            val resolver = context.contentResolver

            // 1. 定义图片元数据
            val imageDetails = ContentValues().apply {
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                put(MediaStore.Images.Media.DISPLAY_NAME, "PCR_Result_$timestamp.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    // 在 "Pictures" 目录下创建一个名为 "PCR_Results" 的子目录
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PCR_Results")
                    put(MediaStore.Images.Media.IS_PENDING, 1) // 开始写入前，标记为待定
                }
            }

            // 2. 获取图片的URI
            val imageCollection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val imageUri: Uri? = resolver.insert(imageCollection, imageDetails)

            if (imageUri == null) {
                _uiState.update { it.copy(errorMessage = "创建图片文件失败") }
                return@launch
            }

            // 3. 将Bitmap数据写入URI
            try {
                resolver.openOutputStream(imageUri)?.use { outputStream ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, outputStream)) {
                        throw Exception("Bitmap.compress() 返回 false")
                    }
                }

                // 4. (仅限Android Q+) 标记为写入完成
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    imageDetails.clear()
                    imageDetails.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(imageUri, imageDetails, null, null)
                }

                // 5. 更新UI状态，提供保存后的URI
                Log.i(TAG, "图片成功保存至: $imageUri")
                _uiState.update { it.copy(savedImageUri = imageUri, errorMessage = null) }

            } catch (e: Exception) {
                Log.e(TAG, "保存图片时发生错误", e)
                // 如果发生异常，删除不完整的媒体条目
                resolver.delete(imageUri, null, null)
                _uiState.update { it.copy(errorMessage = "保存图片失败: ${e.message}") }
            }
        }
    }

    // ★★★ 新增：用于清除已保存URI的方法，以便UI可以重置 ★★★
    fun clearSavedImageUri() {
        _uiState.update { it.copy(savedImageUri = null) }
    }

    private fun sendCommand(command: String) {
        viewModelScope.launch {
            wifiManager.sendCommand(command)
        }
    }

    private fun handleDeviceMessage(message: String) {
        Log.d(TAG, "Received message: $message")
        // 优先处理图片数据，因为它可能很长
        if (message.startsWith("PCR:IMAGE_DATA:")) {
            try {
                val base64String = message.substringAfter("PCR:IMAGE_DATA:")
                val decodedBytes = Base64.decode(base64String, Base64.DEFAULT)
                val bitmap = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
                if (bitmap != null) {
                    _uiState.update {
                        it.copy(
                            capturedImageBitmap = bitmap,
                            savedImageUri = null, // 新图片来了，清除旧的保存URI
                            errorMessage = null
                        )
                    }
                    Log.i(TAG, "成功解码图片，已更新到UI State。")
                } else {
                    Log.e(TAG, "解码后的字节数组无法转换为Bitmap。")
                    _uiState.update { it.copy(errorMessage = "图片数据损坏") }
                }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to decode Base64 image", e)
                    _uiState.update { it.copy(errorMessage = "图片解码失败") }
            }
            return
        }

        // 接着处理错误消息
        if (message.startsWith("ERROR:")) {
            // 可以在这里处理来自服务器的错误文本消息，比如用 Toast 显示
            val errorText = message.substringAfter("ERROR:").trim()
            Log.e(TAG, "Received error from server: $errorText")
            // 收到错误时，清除旧的图片，并显示错误信息
            _uiState.value = _uiState.value.copy(errorMessage = errorText, capturedImageBitmap = null)
            return
        }

        // 最后处理普通的状态消息
        if (!message.startsWith("PCR:")) return
        val parts = message.split(":")
        if (parts.size < 2) return
        // ★ 2. 修改 when 表达式，使用 update 函数以避免竞态条件
        _uiState.update { currentState ->
            when (parts[1]) {
                "STATUS" -> handleStatusMessage(currentState, parts)
                "PROGRESS" -> handleProgressMessage(currentState, parts) // ★ 新增 case
                "RESULT" -> handleResultMessage(currentState, message)
                else -> currentState
            }
        }
    }

    // 将状态处理逻辑拆分到更小的函数中，使代码更清晰
    private fun handleStatusMessage(currentState: PcrUiState, parts: List<String>): PcrUiState {
        return when (parts.getOrNull(2)) {
            "HEATER" -> {
                val isHeatingNow = parts.getOrNull(3).toBoolean()
                // 如果加热从 true 变为 false，说明加热结束，重置进度条
                if (currentState.isHeating && !isHeatingNow) {
                    currentState.copy(
                        isHeating = false,
                        heatingProgress = 0,
                        heatingRemainingSeconds = 0
                    )
                } else {
                    currentState.copy(isHeating = isHeatingNow)
                }
            }
            "PUMP" -> {
                val pumpId = parts.getOrNull(3)
                val value = parts.getOrNull(4).toBoolean()
                when (pumpId) {
                    "1" -> currentState.copy(isSerumPumpOn = value)
                    "2" -> currentState.copy(isParaffinOilPumpOn = value)
                    else -> currentState
                }
            }
            else -> currentState
        }
    }

    private fun handleProgressMessage(currentState: PcrUiState, parts: List<String>): PcrUiState {
        val elapsedSeconds = parts.getOrNull(2)?.toIntOrNull() ?: 0
        val totalSeconds = parts.getOrNull(3)?.toIntOrNull() ?: 30

        return currentState.copy(
            heatingProgress = if (totalSeconds > 0) (elapsedSeconds * 100 / totalSeconds) else 0,
            heatingRemainingSeconds = totalSeconds - elapsedSeconds
        )
    }

    private fun handleResultMessage(currentState: PcrUiState, message: String): PcrUiState {
        val resultData = message.substringAfter("PCR:RESULT:")
        // ★★★ 优化点 3: 使用更健壮的解析方式 ★★★
        // 这种方式不怕字段顺序改变，也不怕缺少某个字段
        val resultMap = resultData.split(";")
            .mapNotNull { part ->
                val keyValue = part.split(":", limit = 2) // limit=2确保值中的冒号不会被分割
                if (keyValue.size == 2) {
                    keyValue[0].trim() to keyValue[1].trim()
                } else {
                    null
                }
            }.toMap()

        // 从Map中安全地获取值
        val resultValue = resultMap["结果"] ?: resultMap["Result"] // 兼容英文key
        val ctValue = resultMap["CT值"] ?: resultMap["CT Value"]

        return currentState.copy(
            analysisResult = resultData, // 保留完整的原始字符串给UI
            result = resultValue,
            ctValue = ctValue
        )
    }

    private fun String?.toBoolean(): Boolean = this == "true"
}
