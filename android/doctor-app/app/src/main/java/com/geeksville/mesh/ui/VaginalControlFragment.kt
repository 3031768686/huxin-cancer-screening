package com.geeksville.mesh.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.geeksville.mesh.R
import com.geeksville.mesh.databinding.FragmentVaginalControlBinding
import com.geeksville.mesh.net.ConnectionState
import kotlinx.coroutines.launch

/**
 * 阴道分泌物检测控制Fragment。
 * 它不处理任何业务逻辑，只负责UI展示和用户交互。
 * 所有状态和逻辑都由 VaginalControlViewModel 管理。
 */
class VaginalControlFragment : Fragment() {

    private var _binding: FragmentVaginalControlBinding? = null
    private val binding get() = _binding!!

    private val viewModel: VaginalControlViewModel by viewModels()

    private val SERVER_IP = "10.55.235.210"
    private val STREAM_URL = "http://${SERVER_IP}:8000/stream.mjpg"


    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentVaginalControlBinding.inflate(inflater, container, false)
        return binding.root
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.webViewVaginalLiveFeed.webViewClient = WebViewClient()

        binding.webViewVaginalLiveFeed.settings.apply {
            javaScriptEnabled = false
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = false
            displayZoomControls = false
        }

        setupClickListeners()
        observeViewModel()
    }

    private fun setupClickListeners() {
        binding.startVaginalButton.setOnClickListener {
            viewModel.toggleVaginalDevices()
        }
        binding.captureVaginalButton.setOnClickListener {
            viewModel.captureImageAndAnalyze()
        }
    }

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
     * 根据ViewModel的最新状态，一次性更新所有相关的UI组件。
     */
    private fun updateUi(state: VaginalUiState) {
        Log.d("UI_UPDATE_DEBUG", "updateUi函数被调用。isLiveStreamActive = ${state.isLiveStreamActive}")
        val isConnected = state.connectionState is ConnectionState.Connected

        // 1. 更新设备状态（相机和LED）
        val indicatorRes = if (state.isLiveStreamActive) R.drawable.status_indicator_active else R.drawable.status_indicator_inactive
        val statusTextSuffix = if (state.isLiveStreamActive) ": 运行中" else ": 待机"

        binding.vaginalCameraStatusIndicator.setImageResource(indicatorRes)
        binding.vaginalCameraStatusText.text = "相机${statusTextSuffix}"
        binding.vaginalLedStatusIndicator.setImageResource(indicatorRes)
        binding.vaginalLedStatusText.text = "LED光源${statusTextSuffix}"

        // 2. 更新主控制按钮
        binding.startVaginalButton.text = if (state.isLiveStreamActive) "停止检测" else "开始检测"
        binding.startVaginalButton.isEnabled = isConnected && !state.isAnalyzing

        // 3. 更新实时图像预览
        if (state.isLiveStreamActive) {
            binding.webViewVaginalLiveFeed.visibility = View.VISIBLE
            binding.txtVaginalLiveFeedPlaceholder.visibility = View.GONE
            // 避免重复加载
            if (binding.webViewVaginalLiveFeed.url != STREAM_URL) {
                binding.webViewVaginalLiveFeed.loadUrl(STREAM_URL)
            }
        } else {
            if (binding.webViewVaginalLiveFeed.visibility == View.VISIBLE) {
                binding.webViewVaginalLiveFeed.stopLoading()
                binding.webViewVaginalLiveFeed.loadUrl("about:blank")
            }
            binding.webViewVaginalLiveFeed.visibility = View.GONE
            binding.txtVaginalLiveFeedPlaceholder.visibility = View.VISIBLE
        }

        // 4. 更新拍照分析按钮
        binding.captureVaginalButton.isEnabled = isConnected && state.isLiveStreamActive && !state.isAnalyzing
        binding.captureVaginalButton.text = if (state.isAnalyzing) "分析中..." else "拍照分析"

        // 5. 更新最终图像 (逻辑不变)
        if (state.capturedImage != null) {
            binding.imgVaginalCaptured.setImageBitmap(state.capturedImage)
            binding.txtVaginalCapturedPlaceholder.visibility = View.GONE
        } else {
            binding.imgVaginalCaptured.setImageDrawable(null)
            binding.txtVaginalCapturedPlaceholder.visibility = View.VISIBLE
        }

        // 6. 更新分析结果 (逻辑不变)
        binding.vaginalResultContainer.visibility = if (state.analysisResult != null) View.VISIBLE else View.GONE
        binding.txtVaginalResultDetails.text = state.analysisResult

        // 7. 连接失败提示 (逻辑不变)
        if (state.connectionState is ConnectionState.Failed) {
            Toast.makeText(context, "连接已断开", Toast.LENGTH_SHORT).show()
        }
    }

        override fun onPause() {
            super.onPause()
            binding.webViewVaginalLiveFeed.onPause()
        }

        override fun onResume() {
            super.onResume()
            binding.webViewVaginalLiveFeed.onResume()
        }

        override fun onDestroyView() {
            binding.webViewVaginalLiveFeed.destroy()
            super.onDestroyView()
            _binding = null
        }
    }