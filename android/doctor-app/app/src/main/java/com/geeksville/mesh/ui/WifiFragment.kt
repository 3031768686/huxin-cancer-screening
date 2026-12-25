package com.geeksville.mesh.ui

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.geeksville.mesh.databinding.FragmentWifiBinding
import com.geeksville.mesh.net.ConnectionState
import com.geeksville.mesh.net.WifiConnectionManager
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class WifiFragment : Fragment() {

    private var _binding: FragmentWifiBinding? = null
    private val binding get() = _binding!!

    // --- 【已移除】不再需要设备列表和扫描相关的变量 ---
    // private lateinit var deviceAdapter: DeviceScanAdapter
    // private val discoveredDevices = mutableMapOf<String, DiscoveredDevice>()
    // private lateinit var nsdManager: NsdManager
    // private var targetDevice: DiscoveredDevice? = null

    companion object {
        private const val TAG = "WifiFragment_FixedIP" // 使用新的Tag，方便日志区分

        // ★★★ 在这里填入你树莓派的固定IP地址 ★★★
        private const val RASPBERRY_PI_IP = "10.55.235.210"

        // ★★★ 端口号 ★★★
        private const val RASPBERRY_PI_PORT = 8888
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentWifiBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 【修改】简化UI设置，隐藏不需要的元素
        setupSimplifiedUI()

        // 【修改】设置新的点击监听器
        setupClickListeners()

        // 【保留】观察连接状态的逻辑依然重要
        observeConnectionStateManager()
    }

    // 【新增】一个方法来设置简化的UI状态
    private fun setupSimplifiedUI() {
        // 隐藏所有扫描和列表相关的UI元素
//        binding.rvDevicesList.isVisible = false
//        binding.progressBarScanning.isVisible = false
//        binding.tvInfoMessage.isVisible = false
//        binding.frameDeviceList.isVisible = false
//        binding.divider.isVisible = false

        // 确保我们的“连接”按钮是可见的（假设你的 btnScanDevices 现在用作连接按钮）
        binding.cardScanAction.isVisible = true
        // 你可以修改按钮的文本，让它更直观
        binding.btnScanDevices.text = "连接到树莓派"
    }

    // 【修改】setupClickListeners 现在用于直接连接
    private fun setupClickListeners() {
        binding.btnScanDevices.setOnClickListener {
            // 如果当前已连接，则断开；否则，进行连接
            if (WifiConnectionManager.connectionState.value is ConnectionState.Connected) {
                Log.d(TAG, "请求断开连接")
                WifiConnectionManager.disconnect()
            } else {
                Log.d(TAG, "正在尝试连接到固定IP: $RASPBERRY_PI_IP")
                Toast.makeText(context, "正在连接...", Toast.LENGTH_SHORT).show()

                // 直接调用全局连接管理器进行连接
                WifiConnectionManager.connect(RASPBERRY_PI_IP, RASPBERRY_PI_PORT)
            }
        }
    }

    // 【修改】观察连接状态的逻辑，现在用于更新单个按钮的状态
    private fun observeConnectionStateManager() {
        viewLifecycleOwner.lifecycleScope.launch {
            WifiConnectionManager.connectionState.collect { state ->
                when (state) {
                    is ConnectionState.Connected -> {
                        binding.btnScanDevices.text = "已连接 (点击断开)"
                        binding.btnScanDevices.isEnabled = true
                        Toast.makeText(context, "已连接到树莓派", Toast.LENGTH_SHORT).show()
                    }
                    is ConnectionState.Connecting -> {
                        binding.btnScanDevices.text = "连接中..."
                        binding.btnScanDevices.isEnabled = false // 防止重复点击
                    }
                    is ConnectionState.Disconnected -> {
                        binding.btnScanDevices.text = "连接到树莓派"
                        binding.btnScanDevices.isEnabled = true
                    }
                    is ConnectionState.Failed -> {
                        binding.btnScanDevices.text = "连接失败 (重试)"
                        binding.btnScanDevices.isEnabled = true
                        Toast.makeText(context, "连接失败: ${state.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    // --- 【已移除】所有与 NSD (Network Service Discovery) 相关的方法 ---
    // discoveryListener, createResolveListener, startDeviceDiscovery, stopDeviceDiscovery
    // handleDeviceConnection, updateDeviceList, updateDeviceStatus
    // 以及所有 show...State 方法，因为我们已经有了一个简化的UI逻辑

    // --- Fragment 生命周期管理 ---
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null // 防止内存泄漏
        // 注意：我们在这里不调用 disconnect()，以便在页面切换后保持连接。
        // 如果你需要离开页面就断开，可以在这里加上 WifiConnectionManager.disconnect()
    }
}