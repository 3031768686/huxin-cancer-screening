package com.geeksville.mesh.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.geeksville.mesh.R
import com.geeksville.mesh.databinding.FragmentCtcControlBinding
import com.geeksville.mesh.net.ConnectionState
import kotlinx.coroutines.launch
import android.webkit.WebViewClient

/**
 * CTC检测控制Fragment。
 * 它不处理任何业务逻辑，只负责UI展示和用户交互。
 * 所有状态和逻辑都由 CtcControlViewModel 管理。
 */
class CtcControlFragment : Fragment() {

    private var _binding: FragmentCtcControlBinding? = null
    private val binding get() = _binding!!

    private val viewModel: CtcControlViewModel by viewModels()

    private val SERVER_IP = "10.55.235.210"
    private val STREAM_URL = "http://${SERVER_IP}:8000/stream.mjpg"

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCtcControlBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.webViewCtcLiveFeed.webViewClient = WebViewClient()

        binding.webViewCtcLiveFeed.settings.apply {
            javaScriptEnabled = false
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = false
            displayZoomControls = false
        }

        setupClickListeners()
        observeViewModel()
    }

    /**
     * 设置所有UI控件的点击事件监听器。
     */
    private fun setupClickListeners() {
        // “开始检测” / “关闭设备” 按钮
        binding.startCtcButton.setOnClickListener {
            // 防抖动：点击后立即禁用按钮 1.5 秒
            it.isEnabled = false
            it.postDelayed({ it.isEnabled = true }, 1500)
            viewModel.toggleCtcDevices()
        }

        // “开始录像” / “停止并分析” 按钮
        binding.captureCtcButton.setOnClickListener { viewModel.toggleRecordingAndAnalysis() }
    }

    /**
     * 订阅ViewModel中的UI状态流。
     */
    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    updateUi(state)
                }
            }
        }
    }

    /**
     * 根据最新的UI状态更新整个界面的显示。
     * @param state 最新的 CtcUiState
     */
    private fun updateUi(state: CtcUiState) {
        val isConnected = state.connectionState is ConnectionState.Connected

        // 1. 更新设备状态（LED, 相机, 泵）
        val indicatorRes = if (state.areDevicesOn) R.drawable.status_indicator_active else R.drawable.status_indicator_inactive
        val statusTextSuffix = if (state.areDevicesOn) ": 运行中" else ": 待机"
        binding.ctcLedStatusText.text = "LED光源${statusTextSuffix}"
        binding.ctcCameraStatusText.text = "相机${statusTextSuffix}"
        binding.ctcPumpStatusText.text = "注射泵${statusTextSuffix}"
        binding.ctcLedStatusIndicator.setImageResource(indicatorRes)
        binding.ctcCameraStatusIndicator.setImageResource(indicatorRes)
        binding.ctcPumpStatusIndicator.setImageResource(indicatorRes)

        // 2. 更新主控制按钮 (“开始检测”)
        binding.startCtcButton.text = if (state.areDevicesOn) "停止检测" else "开始检测"
        binding.startCtcButton.isEnabled = isConnected

        // 3. 更新实时图像预览
        if (state.areDevicesOn) {
            binding.webViewCtcLiveFeed.visibility = View.VISIBLE
            binding.txtCtcLiveFeedPlaceholder.visibility = View.GONE
            if (binding.webViewCtcLiveFeed.url != STREAM_URL) {
                binding.webViewCtcLiveFeed.loadUrl(STREAM_URL)
            }
        } else {
            if (binding.webViewCtcLiveFeed.visibility == View.VISIBLE) {
                binding.webViewCtcLiveFeed.stopLoading()
                binding.webViewCtcLiveFeed.loadUrl("about:blank")
            }
            binding.webViewCtcLiveFeed.visibility = View.GONE
            binding.txtCtcLiveFeedPlaceholder.visibility = View.VISIBLE
        }

        // 4. ★★★★★ 更新录像/分析按钮的核心UI逻辑 ★★★★★
        // 按钮的可用性：在设备连接并开启，且不处于“分析中”状态时可用。
        binding.captureCtcButton.isEnabled = isConnected && state.areDevicesOn && !state.isAnalyzing

        // 按钮的文本：根据不同状态显示不同内容
        binding.captureCtcButton.text = when {
            state.isAnalyzing -> "分析中..."
            state.isRecording -> "停止并分析"
            else -> "开始录像"
        }

        // 5. 更新分析结果区域
        val result = state.analysisResult
        binding.ctcResultContainer.visibility = if (result != null) View.VISIBLE else View.GONE
        if (result != null) {
            binding.txtCtcTestItem.text = result.item
            binding.txtCtcTestMethod.text = result.method
            binding.txtCtcCount.text = result.count
            binding.txtCtcTime.text = result.time
        }

        // 6. 显示连接状态提示
        if (state.connectionState is ConnectionState.Failed) {
            Toast.makeText(context, "连接已断开", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onPause() {
        super.onPause()
        binding.webViewCtcLiveFeed.onPause()
    }

    override fun onResume() {
        super.onResume()
        binding.webViewCtcLiveFeed.onResume()
    }

    override fun onDestroyView() {
        // 安全地销毁WebView，防止内存泄漏
        _binding?.webViewCtcLiveFeed?.destroy()
        _binding = null
        super.onDestroyView()
    }
}