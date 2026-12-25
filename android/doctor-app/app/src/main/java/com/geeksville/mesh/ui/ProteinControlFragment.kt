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
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.geeksville.mesh.R
import com.geeksville.mesh.databinding.FragmentProteinControlBinding
import com.geeksville.mesh.net.ConnectionState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 蛋白质检测控制Fragment。
 */
class ProteinControlFragment : Fragment() {

    private var _binding: FragmentProteinControlBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ProteinControlViewModel by viewModels()
    // 请确保此IP与树莓派一致
    private val raspberryPiIp = "10.55.235.210"
    private val streamUrl by lazy { "http://${raspberryPiIp}:8001/stream.mjpg" }

    companion object {
        private const val TAG = "ProteinControlFragment"
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProteinControlBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupClickListeners()
        // ★ 像PCR代码一样，WebView只初始化一次
        setupWebView()
        observeViewModel()
    }

    // ★ 一次性配置 WebView
    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        Log.d(TAG, "WebView one-time setup is being performed.")
        val webView = binding.imgProteinLiveFeed
        webView.setLayerType(View.LAYER_TYPE_SOFTWARE, null)

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                Log.i(TAG, "WebView page finished loading: $url")
                binding.txtProteinLiveFeedPlaceholder.visibility = View.GONE
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                super.onReceivedError(view, request, error)
                val errorMessage = "加载视频流失败: ${error?.description}"
                Log.e(TAG, errorMessage)
                activity?.runOnUiThread {
                    Toast.makeText(context, errorMessage, Toast.LENGTH_LONG).show()
                    binding.txtProteinLiveFeedPlaceholder.text = "加载失败"
                    binding.txtProteinLiveFeedPlaceholder.visibility = View.VISIBLE
                }
            }
        }

        webView.settings.apply {
            javaScriptEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = false
            displayZoomControls = false
        }
    }

    private fun setupClickListeners() {
        binding.openProteinCameraButton.setOnClickListener { viewModel.toggleProteinCamera() }
        binding.captureProteinButton.setOnClickListener { viewModel.captureAndAnalyzeProtein() }
        binding.btnAddSerum.setOnClickListener { viewModel.toggleSerumPump() }
        binding.btnAddBuffer.setOnClickListener { viewModel.toggleBufferPump() }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    updateUi(state)
                }
            }
        }

        // 监听错误消息
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState
                    .map { it.errorMessage }
                    .distinctUntilChanged()
                    .collect { errorMessage ->
                        errorMessage?.let {
                            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                        }
                    }
            }
        }
    }

    private fun updateUi(state: ProteinUiState) {
        val isConnected = state.connectionState is ConnectionState.Connected
        Log.d(TAG, "Updating UI with state: isConnected=$isConnected, SerumPump=${state.isSerumPumpOn}, BufferPump=${state.isBufferPumpOn}")

        // --- 蠕动泵UI (血清) ---
        binding.serumPumpStatusIndicator.setImageResource(if (state.isSerumPumpOn) R.drawable.status_indicator_active else R.drawable.status_indicator_inactive)
        binding.serumPumpStatusText.text = if (state.isSerumPumpOn) "蠕动泵（血清）: 工作中" else "蠕动泵（血清）: 待机"
        binding.btnAddSerum.text = if (state.isSerumPumpOn) "停止加入血清" else "加入血清"
        binding.btnAddSerum.isEnabled = isConnected

        // --- 蠕动泵UI (缓冲液) ---
        binding.bufferPumpStatusIndicator.setImageResource(if (state.isBufferPumpOn) R.drawable.status_indicator_active else R.drawable.status_indicator_inactive)
        binding.bufferPumpStatusText.text = if (state.isBufferPumpOn) "蠕动泵（缓冲液）: 工作中" else "蠕动泵（缓冲液）: 待机"
        binding.btnAddBuffer.text = if (state.isBufferPumpOn) "停止加入缓冲液" else "加入缓冲液"
        binding.btnAddBuffer.isEnabled = isConnected

        // --- 相机状态 & LED ---
        binding.proteinCameraStatusIndicator.setImageResource(if (state.isMyCameraOn) R.drawable.status_indicator_active else R.drawable.status_indicator_inactive)
        binding.proteinCameraStatusText.text = if (state.isMyCameraOn) "相机: 运行中" else "相机: 待机"
        binding.openProteinCameraButton.text = if (state.isMyCameraOn) "关闭相机" else "打开相机"
        binding.openProteinCameraButton.isEnabled = isConnected

        binding.ledStatusIndicator.setImageResource(if (state.isMyCameraOn) R.drawable.status_indicator_active else R.drawable.status_indicator_inactive)
        binding.ledStatusText.text = if (state.isMyCameraOn) "LED灯: 开启" else "LED灯: 待机"

        binding.captureProteinButton.isEnabled = isConnected && state.isMyCameraOn && !state.isAnalyzing
        binding.captureProteinButton.text = if (state.isAnalyzing) "分析中..." else "拍照分析"

        // --- 视频流控制 (与PCR逻辑一致：只控制可见性和加载) ---
        val liveFeedWebView = binding.imgProteinLiveFeed
        if (state.isMyCameraOn) {
            Log.i(TAG, "相机状态为 ON, 准备加载视频流...")
            liveFeedWebView.visibility = View.VISIBLE
            binding.txtProteinLiveFeedPlaceholder.visibility = View.VISIBLE
            binding.txtProteinLiveFeedPlaceholder.text = "正在加载视频..."

            val htmlData = """
                <html>
                <body style="margin:0;padding:0;overflow:hidden;background-color:black;">
                    <img src="$streamUrl" width="100%" height="100%" style="display:block;object-fit:contain;"/>
                </body>
                </html>
            """.trimIndent()
            liveFeedWebView.loadDataWithBaseURL(null, htmlData, "text/html", "UTF-8", null)
        } else {
            Log.i(TAG, "相机状态为 OFF, 正在停止并隐藏 WebView...")
            liveFeedWebView.stopLoading()
            liveFeedWebView.loadUrl("about:blank")
            liveFeedWebView.visibility = View.GONE
            binding.txtProteinLiveFeedPlaceholder.text = "相机待机中"
            binding.txtProteinLiveFeedPlaceholder.visibility = View.VISIBLE
        }

        // --- 图像显示 ---
        if (state.capturedImageBitmap != null) {
            binding.imgProteinCaptured.setImageBitmap(state.capturedImageBitmap)
            binding.txtProteinCapturedPlaceholder.visibility = View.GONE
        } else {
            binding.imgProteinCaptured.setImageResource(android.R.color.transparent)
            binding.txtProteinCapturedPlaceholder.visibility = View.VISIBLE
        }

        // --- 结果显示 ---
        if (state.analysisResult != null) {
            binding.proteinResultContainer.visibility = View.VISIBLE
            binding.txtProteinTestItem.text = state.analysisResult.item
            binding.txtProteinTestMethod.text = state.analysisResult.method
            binding.txtProteinResultValue.text = state.analysisResult.result
            binding.txtProteinConcentration.text = state.analysisResult.concentration
        } else {
            binding.proteinResultContainer.visibility = View.GONE
        }
    }

    override fun onDestroyView() {
        val webView = _binding?.imgProteinLiveFeed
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
    }
}