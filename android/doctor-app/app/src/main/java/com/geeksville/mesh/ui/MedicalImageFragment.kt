package com.geeksville.mesh.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.geeksville.mesh.databinding.FragmentMedicalImageBinding
import com.geeksville.mesh.network.* // 导入新的数据模型
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

class MedicalImageFragment : Fragment() {

    private var _binding: FragmentMedicalImageBinding? = null
    private val binding get() = _binding!!

    // API Key - 请填入自己的 DashScope API Key（正式产品中请勿硬编码，应改由服务端下发短期 Token）
    private val apiKey = "YOUR_DASHSCOPE_API_KEY"

    private var selectedImageUri: Uri? = null

    private val imagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                selectedImageUri = uri
                binding.uploadPreview.setImageURI(uri)
                binding.uploadPreview.isVisible = true
                binding.uploadHintLayout.isVisible = false
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMedicalImageBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupClickListeners()
    }

    private fun setupClickListeners() {
        binding.uploadArea.setOnClickListener {
            val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            imagePickerLauncher.launch(intent)
        }

        binding.btnAnalyze.setOnClickListener {
            selectedImageUri?.let { uri ->
                analyzeImage(uri)
            } ?: Toast.makeText(context, "请先选择一张图片", Toast.LENGTH_SHORT).show()
        }
    }

    private fun analyzeImage(imageUri: Uri) {
        viewLifecycleOwner.lifecycleScope.launch {
            setLoadingState(true)
            binding.tvAnalysisResult.text = "正在准备图片并发送请求..."

            try {
                // 1. 将图片 URI 转换为 Base64 编码的 Data URL
                val dataUrl = withContext(Dispatchers.IO) {
                    uriToDataUrl(requireContext(), imageUri)
                }

                if (dataUrl == null) {
                    Toast.makeText(context, "图片转换失败", Toast.LENGTH_SHORT).show()
                    setLoadingState(false)
                    return@launch
                }

                // 2. 构建符合百炼 API 要求的请求体
                val request = createQwenVLRequest(dataUrl)

                // 3. 发起网络请求 (注意添加 "Bearer " 前缀)
                val response = ApiClient.qwenApiService.getMultiModalAnalysis("Bearer $apiKey", request)

                // 4. 处理响应
                if (response.isSuccessful && response.body() != null) {
                    // 正确地从响应结构中提取文本结果
                    val analysisResult = response.body()?.output?.choices?.firstOrNull()?.message?.content?.firstOrNull()?.get("text")
                    binding.tvAnalysisResult.text = analysisResult ?: "未能获取到分析结果。"
                } else {
                    val errorBody = response.errorBody()?.string()
                    binding.tvAnalysisResult.text = "分析失败: ${response.code()} \n${errorBody}"
                }

            } catch (e: Exception) {
                e.printStackTrace()
                binding.tvAnalysisResult.text = "分析时发生错误: ${e.message}"
            } finally {
                setLoadingState(false)
            }
        }
    }

    /**
     * 创建符合百炼 qwen-vl-max 模型要求的请求对象
     */
    private fun createQwenVLRequest(imageUrl: String): QwenVLRequest {
        val userPrompt = "分析这张医学影像中反映的异常和可能患有的症状。\n" +
                "输出格式如下：\n" +
                "初步诊断:具体症状（如钙化/肿块），可能患有哪种癌症（如浸润性导管癌）\n" +
                "影像表现:影像中的具体表现（如右乳右上方有肿块）举例：右乳外上象限可见肿块，大小约1.2×0.8cm，边缘模糊。\n" +
                "诊断建议:建议做的下一步检查（如建议进一步做的阴道镜检查）。"

        val contentList = listOf(
            mapOf("image" to imageUrl),
            mapOf("text" to userPrompt)
        )

        // *** 关键修改：这里使用 ChatMessage 而不是 Message ***
        val messages = listOf(
            ChatMessage(role = "user", content = contentList)
        )

        return QwenVLRequest(
            model = "qwen-vl-max",
            input = Input(messages = messages)
        )
    }

    /**
     * 将 Uri 转换为 Base64 编码的 Data URL (例如: "data:image/jpeg;base64,xxxxxxxx")
     * 这是多模态模型通用的一种格式
     */
    private fun uriToDataUrl(context: Context, uri: Uri): String? {
        return try {
            val bitmap = if (Build.VERSION.SDK_INT < 28) {
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            } else {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source)
            }

            val byteArrayOutputStream = ByteArrayOutputStream()
            // 建议压缩图片，API对图片大小有限制，通常是10MB以内
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, byteArrayOutputStream)
            val byteArray = byteArrayOutputStream.toByteArray()
            val base64Image = Base64.encodeToString(byteArray, Base64.DEFAULT)

            // 从URI获取MIME类型，如果获取不到，默认为 "image/jpeg"
            val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"

            "data:$mimeType;base64,$base64Image"

        } catch (e: IOException) {
            e.printStackTrace()
            null
        }
    }

    private fun setLoadingState(isLoading: Boolean) {
        binding.loadingOverlay.isVisible = isLoading
        binding.btnAnalyze.isEnabled = !isLoading
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}