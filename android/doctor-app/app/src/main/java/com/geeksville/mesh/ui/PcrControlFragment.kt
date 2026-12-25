package com.geeksville.mesh.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.geeksville.mesh.R
import com.geeksville.mesh.databinding.FragmentPcrControlBinding
import com.geeksville.mesh.net.ConnectionState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale

class PcrControlFragment : Fragment() {

    private var _binding: FragmentPcrControlBinding? = null
    private val binding get() = _binding!!

    private val viewModel: PcrControlViewModel by viewModels()

    // ★★★ 在这里填入你树莓派的固定IP地址 ★★★
    private val raspberryPiIp = "10.55.235.210"
    // 构建视频流URL
    private val streamUrl by lazy { "http://${raspberryPiIp}:8001/stream.mjpg" }

    companion object {
        private const val TAG = "PcrControlFragment"
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPcrControlBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupClickListeners()
        // ★★★ START: 修改点1 - 将WebView的一次性设置移到这里 ★★★
        // 在视图创建完成后，对WebView进行一次性的基本配置。
        // 这确保了WebView的设置不会在每次状态更新时被重复执行，避免了潜在的冲突和错误。
        setupWebView()
        observeViewModel()

    }

    // ★★★ START: 修改点2 - 创建一个专门用于一次性设置的函数 ★★★
    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        Log.d(TAG, "WebView one-time setup is being performed.")
        val webView = binding.imgPcrLiveFeed
        // 使用软件渲染模式，可能有助于解决某些环境下的渲染问题
        webView.setLayerType(View.LAYER_TYPE_SOFTWARE, null)

        // 设置 WebViewClient 来处理页面加载事件和错误
        // 这个Client在WebView的生命周期内只需要设置一次
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                // 只有当加载的不是空白页时，才隐藏占位符
                    Log.i(TAG, "WebView page finished loading: $url")
                    binding.txtPcrLiveFeedPlaceholder.visibility = View.GONE
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                super.onReceivedError(view, request, error)
                val errorMessage = "加载视频流失败: ${error?.description}"
                Log.e(TAG, errorMessage)
                // 确保在UI线程上显示Toast
                activity?.runOnUiThread {
                    Toast.makeText(context, errorMessage, Toast.LENGTH_LONG).show()
                    binding.txtPcrLiveFeedPlaceholder.text = "加载失败"
                    binding.txtPcrLiveFeedPlaceholder.visibility = View.VISIBLE
                }
            }
        }

        // 配置WebView的settings，这也只需要做一次
        webView.settings.apply {
            javaScriptEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = false
            displayZoomControls = false
        }
    }

    private fun setupClickListeners() {
        // 这部分完全保持不变
        binding.btnToggleCamera.setOnClickListener { viewModel.toggleCamera() }
        binding.btnStartPcr.setOnClickListener { viewModel.startHeating() }
        binding.btnCapturePcr.setOnClickListener { viewModel.captureAndAnalyze() }
        binding.btnAddSerum.setOnClickListener { viewModel.toggleSerumPump() }
        binding.btnAddParaffinOil.setOnClickListener { viewModel.toggleParaffinOilPump() }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // 观察完整的UI状态
                viewModel.uiState.collect { state ->
                    updateUi(state)
                }
            }
        }

        // (可选但推荐) 单独观察错误消息，避免每次UI刷新都弹Toast
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState
                    .map { it.errorMessage } // 假设你在ViewModel中添加了errorMessage字段
                    .distinctUntilChanged()
                    .collect { errorMessage ->
                        errorMessage?.let {
                            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
                        }
                    }
            }
        }
    }

    private fun updateUi(state: PcrUiState) {
        val isConnected = state.connectionState is ConnectionState.Connected
        Log.d(TAG, "Updating UI with state: isConnected=$isConnected, isCameraOn=${state.isMyCameraOn}")

        // --- 蠕动泵1 ---
        binding.peristalticPumpStatusIndicator1.setImageResource(if (state.isSerumPumpOn) R.drawable.status_indicator_active else R.drawable.status_indicator_inactive)
        binding.peristalticPumpStatusText1.text = if (state.isSerumPumpOn) "蠕动泵（血清）: 工作中" else "蠕动泵（血清）: 待机"
        binding.btnAddSerum.text = if (state.isSerumPumpOn) "停止加入血清" else "加入血清"
        binding.btnAddSerum.isEnabled = isConnected

        // --- 蠕动泵2 ---
        binding.peristalticPumpStatusIndicator2.setImageResource(if (state.isParaffinOilPumpOn) R.drawable.status_indicator_active else R.drawable.status_indicator_inactive)
        binding.peristalticPumpStatusText2.text = if (state.isParaffinOilPumpOn) "蠕动泵（石蜡油）: 工作中" else "蠕动泵（石蜡油）: 待机"
        binding.btnAddParaffinOil.text = if (state.isParaffinOilPumpOn) "停止加入石蜡油" else "加入石蜡油"
        binding.btnAddParaffinOil.isEnabled = isConnected

        // --- 相机状态 ---
        binding.cameraStatusIndicator.setImageResource(if (state.isMyCameraOn) R.drawable.status_indicator_active else R.drawable.status_indicator_inactive)
        binding.cameraStatusText.text = if (state.isMyCameraOn) "相机: 运行中" else "相机: 待机"
        binding.btnToggleCamera.text = if (state.isMyCameraOn) "关闭相机" else "打开相机"

        // ★★★ 新增：同步更新LED灯的状态 ★★★
        // 使用与相机相同的状态 `state.isCameraOn`
        binding.ledLightIndicator.setImageResource(if (state.isMyCameraOn) R.drawable.status_indicator_active else R.drawable.status_indicator_inactive)
        binding.ledLightStatus.text = if (state.isMyCameraOn) "LED灯: 开启" else "LED灯: 待机"

        // --- 加热装置 ---
        if (state.isHeating) {
            // --- 正在加热时的UI状态 ---
            binding.heaterStatusIndicator.setImageResource(R.drawable.status_indicator_active)
            binding.heaterStatusText.text = "加热装置: 运行中"
            binding.btnStartPcr.isEnabled = false // 正在加热，禁用开始按钮

            // 显示并更新进度条
            binding.pcrProgressContainer.visibility = View.VISIBLE
            binding.pcrProgressBar.progress = state.heatingProgress
            val minutes = state.heatingRemainingSeconds / 60
            val seconds = state.heatingRemainingSeconds % 60
            binding.pcrTimeRemaining.text = String.format("%02d:%02d", minutes, seconds)
        } else {
            // --- 未在加热（待机或已结束）时的UI状态 ---
            binding.heaterStatusIndicator.setImageResource(R.drawable.status_indicator_inactive)
            binding.heaterStatusText.text = "加热装置: 待机"
            binding.btnStartPcr.isEnabled = isConnected // 不在加热，按钮可用性取决于连接状态

            // 隐藏进度条
            binding.pcrProgressContainer.visibility = View.GONE
        }


        // ★★★ 进度条UI的核心更新逻辑 ★★★
        val progressContainer = binding.pcrProgressContainer
        if (state.isHeating && state.heatingRemainingSeconds > 0) {
            // 如果正在加热，并且有剩余时间，则显示进度条
            progressContainer.visibility = View.VISIBLE

            // 更新进度条
            binding.pcrProgressBar.progress = state.heatingProgress

            // 更新剩余时间文本
            val minutes = state.heatingRemainingSeconds / 60
            val seconds = state.heatingRemainingSeconds % 60
            binding.pcrTimeRemaining.text = String.format("%02d:%02d", minutes, seconds)

        } else {
            // 如果没有在加热，或者加热刚开始/已结束，隐藏进度条
            progressContainer.visibility = View.GONE
        }

        binding.btnToggleCamera.isEnabled = isConnected
        binding.btnCapturePcr.isEnabled = isConnected && state.isMyCameraOn // 只有视频流开启时才能拍照

        // ★★★ START: 新增/修改的分析结果更新逻辑 ★★★
        // 此逻辑确保只有在 state.analysisResult 有值时才显示结果区域。
        // 假设 PcrUiState 中有 analysisResult: String? 字段。
        // 假设布局中有 id 为 label_analysis_result 和 text_analysis_result 的视图。
        if (state.analysisResult != null) {
            // 当ViewModel提供了分析结果时，显示标题和内容
            // binding.labelAnalysisResult.visibility = View.VISIBLE // 如果标题也需要动态显示/隐藏
            binding.pcrResultContainer.visibility = View.VISIBLE
            // 将分析结果字符串设置到对应的TextView中
            // 注意：这里只是一个简单的示例，将同一个结果字符串赋给了所有文本框。
            // 在实际应用中，您可能需要从ViewModel传递一个更复杂的数据对象，
            // 或者解析analysisResult字符串来分别填充不同的字段。
            binding.txtPcrResultTitle.text = state.analysisResult
            binding.txtPcrTestItem.text = state.analysisResult
            binding.txtPcrTestMethod.text = state.analysisResult
            binding.txtPcrResultValue.text = state.analysisResult
            binding.txtPcrResultCt.text = state.analysisResult
        } else {
            // 初始状态或没有分析结果时，隐藏整个分析区域
            // binding.labelAnalysisResult.visibility = View.GONE
            binding.pcrResultContainer.visibility = View.GONE
        }
        // ★★★ END: 新增/修改的分析结果更新逻辑 ★★★
        // ... 其他如进度条、分析结果的更新逻辑也保持不变 ...

        // ★★★ START: 修改点3 - 更新视频流UI的核心控制逻辑 ★★★
        // 这里的逻辑现在只负责控制WebView的可见性和加载内容，而不是重新设置它。
        val liveFeedWebView = binding.imgPcrLiveFeed
        if (state.isMyCameraOn) {
            // 当相机状态为“开”
            Log.i(TAG, "相机状态为 ON, 准备加载视频流...")
            // 1. 让WebView和占位符都可见
            liveFeedWebView.visibility = View.VISIBLE
            binding.txtPcrLiveFeedPlaceholder.visibility = View.VISIBLE
            binding.txtPcrLiveFeedPlaceholder.text = "正在加载视频..." // 重置占位符文本

            // 2. 加载视频流内容
            // 我们直接加载包含视频流<img>标签的HTML
            val htmlData = """
                <html>
                <body style="margin:0;padding:0;overflow:hidden;background-color:black;">
                    <img src="$streamUrl" width="100%" height="100%" style="display:block;object-fit:contain;"/>
                </body>
                </html>
            """.trimIndent()
            liveFeedWebView.loadDataWithBaseURL(null, htmlData, "text/html", "UTF-8", null)
        } else {
            // 当相机状态为“关”
            Log.i(TAG, "相机状态为 OFF, 正在停止并隐藏 WebView...")
            // 1. 停止任何正在进行的加载
            liveFeedWebView.stopLoading()
            // 2. 加载一个空白页面来释放资源
            liveFeedWebView.loadUrl("about:blank")
            // 3. 隐藏WebView和占位符
            liveFeedWebView.visibility = View.GONE
            binding.txtPcrLiveFeedPlaceholder.visibility = View.GONE
        }
        // ★★★ END: 修改点3 ★★★

        // 按钮使能状态和拍照图像显示逻辑保持不变
        binding.btnToggleCamera.isEnabled = isConnected
        binding.btnCapturePcr.isEnabled = isConnected && state.isMyCameraOn


        // 最终拍照图像的显示逻辑 (保持不变)
        if (state.capturedImageBitmap != null) {
            binding.imgPcrCaptured.setImageBitmap(state.capturedImageBitmap)
            binding.txtPcrCapturedPlaceholder.visibility = View.GONE
        } else {
            binding.imgPcrCaptured.setImageDrawable(null)
            binding.txtPcrCapturedPlaceholder.visibility = View.VISIBLE
        }
    }


    override fun onDestroyView() {
        // 确保 WebView 在视图销毁时被正确处理，防止内存泄漏
        val webView = _binding?.imgPcrLiveFeed
        webView?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            it.stopLoading()
            it.settings.javaScriptEnabled = false
            it.clearHistory()
            it.removeAllViews()
            it.destroy()
        }
        super.onDestroyView()
        _binding = null
        Log.d(TAG, "PcrControlFragment view destroyed.")
    }
}