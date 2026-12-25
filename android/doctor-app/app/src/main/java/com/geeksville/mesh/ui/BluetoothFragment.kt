package com.geeksville.mesh.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Environment
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.pm.ActivityInfo
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.geeksville.mesh.databinding.FragmentBluetoothBinding
import kotlinx.coroutines.*
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.*
import android.net.Uri
import androidx.core.content.FileProvider
import android.os.Build
import com.geeksville.mesh.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class BluetoothFragment : Fragment() {
    private var _binding: FragmentBluetoothBinding? = null
    private val binding get() = _binding!!
    private lateinit var bluetoothAdapter: BluetoothAdapter
    private var connectedSocket: BluetoothSocket? = null
    private val uuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb") // SPP UUID
    private val TAG = "BluetoothFragment"
    private var isConnected = false
    private var isAerosolOn = false
    private var waitingForOk = false
    private var lastDEButton: String? = null

    private data class OperationState(
        var isBInProgress: Boolean = false,
        var isCInProgress: Boolean = false,
        var isJInProgress: Boolean = false,
        var isDEInProgress: Boolean = false,
        var isFGInProgress: Boolean = false
    )

    private val operationState = OperationState()

    private data class BlockClickSession(
        var startTime: Long = 0L,
        val clickedBlocks: MutableSet<Int> = mutableSetOf(),
        var block16ClickCount: Int = 0
    )

    private var currentSession = BlockClickSession()

    companion object {
        private const val REQUEST_ENABLE_BT = 1
        private const val PERMISSION_REQUEST_CODE = 101
        private const val REQUEST_OPEN_DOWNLOADS = 102
        private var customSequence: String? = null
        private var immuneCustomSequence: String? = null
    }


    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        // 强制横屏
        requireActivity().requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        _binding = FragmentBluetoothBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
        if (bluetoothAdapter == null) {
            showToast("蓝牙不可用")
            return
        }

        if (!bluetoothAdapter.isEnabled) {
            val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
            startActivityForResult(enableBtIntent, REQUEST_ENABLE_BT)
        }

        // Initialize UI elements and set click listeners
        initializeUI()
        initializeBlockColors()
        initializeBlockClickListeners()
    }

    private fun initializeUI() {
            // Set scan button click listener - 保持原有的扫描按钮功能
            binding.scanButton.setOnClickListener { checkPermissionsAndConnect() }
            binding.buttonSave.setOnClickListener { openDownloadsDirectory() }

            // Set other button listeners
            binding.buttonA.setOnClickListener { handleButtonClick(binding.buttonA, "a") }
            binding.buttonB.setOnClickListener { handleButtonClick(binding.buttonB, "b") }
            binding.buttonC.setOnClickListener { handleButtonClick(binding.buttonC, "c") }
            binding.buttonJ.setOnClickListener { handleButtonClick(binding.buttonJ, "j") }
            binding.buttonF.setOnClickListener { handleButtonClick(binding.buttonF, "f") }
            binding.buttonG.setOnClickListener { handleButtonClick(binding.buttonG, "g") }
            binding.buttonH.setOnClickListener { handleButtonClick(binding.buttonH, "h") }
            binding.buttonI.setOnClickListener { handleButtonClick(binding.buttonI, "i") }

            // Special handling for D and E buttons
            binding.buttonD.setOnClickListener { showDEOptionsDialog("d") }
            binding.buttonE.setOnClickListener { showDEOptionsDialog("e") }
        }

    private fun handleBlockClick(blockIndex: Int) {
            val currentTime = System.currentTimeMillis()

            // 检查是否需要开始新的会话
            if (currentSession.startTime == 0L) {
                currentSession.startTime = currentTime
            }

            // 检查当前会话是否已经超时
            if (currentTime - currentSession.startTime > 60000) {
                // 重置会话
                currentSession = BlockClickSession(currentTime)
            }


           when (blockIndex) {
           16 -> {
               currentSession.block16ClickCount++
               // 检查是否在一分钟内
               if (currentTime - currentSession.startTime <= 60000) {
                   when (currentSession.block16ClickCount) {
                       2 -> {
                           // 生成自定义序列：已点击的方块和16号方块为2，其他为0
                           val sequence = StringBuilder()
                           for (i in 0..15) {
                               sequence.append(
                                   if (currentSession.clickedBlocks.contains(i + 1) || i + 1 == 16) "2" else "0"
                               )
                           }
                           customSequence = sequence.toString()
                           // 删除此处的会话重置
                       }
                       3 -> {
                           // 三击16号方块时，设置全2序列
                           customSequence = "2".repeat(16)
                           // 只在完成三次点击后重置会话
                           currentSession = BlockClickSession()
                       }
                   }
               }
           }
           in 1..15 -> {
               if (currentTime - currentSession.startTime <= 60000) {
                   currentSession.clickedBlocks.add(blockIndex)
               }
           }
          }
        }

    private fun handleButtonClick(button: View, message: String) {
            if (!isConnected) {
                showToast("请先连接到设备")
                return
            }

            when (message) {
                "b" -> {
                    if (operationState.isBInProgress || operationState.isCInProgress ||
                        operationState.isJInProgress || operationState.isDEInProgress ||
                        operationState.isFGInProgress) {
                        showToast("请等待当前操作完成")
                        return
                    }
                    operationState.isBInProgress = true
                    disableButtons("b", "c", "j", "d", "e")
                }
                "c" -> {
                    if (operationState.isBInProgress || operationState.isCInProgress ||
                        operationState.isJInProgress || operationState.isDEInProgress ||
                        operationState.isFGInProgress) {
                        showToast("请等待当前操作完成")
                        return
                    }
                    operationState.isCInProgress = true
                    disableButtons("b", "c", "j", "d", "e")
                }
                "j" -> {
                    if (operationState.isBInProgress || operationState.isCInProgress ||
                        operationState.isJInProgress || operationState.isDEInProgress ||
                        operationState.isFGInProgress) {
                        showToast("请等待当前操作完成")
                        return
                    }
                    operationState.isJInProgress = true
                    disableButtons("b", "c", "j", "d", "e")
                }
                "f", "g" -> {
                    if (operationState.isBInProgress || operationState.isCInProgress ||
                        operationState.isJInProgress || operationState.isDEInProgress ||
                        operationState.isFGInProgress) {
                        showToast("请等待当前操作完成")
                        return
                    }
                    operationState.isFGInProgress = true
                    disableButtons("d", "e", "f", "g")
                }
            }

            sendMessage(message) {
                if (message == "a") {
                    isAerosolOn = !isAerosolOn
                    val statusMessage = if (isAerosolOn) "气溶胶已开" else "气溶胶已关"
                    showToast(statusMessage)

                    CoroutineScope(Dispatchers.Main).launch {
                        delay(2000)
                        toggleAerosol()
                    }
                } else {
                    showToast("指令 '$message' 发送成功")
                }
            }
        }

    private fun showDEOptionsDialog(buttonType: String) {
            if (!isConnected) {
                showToast("请先连接到设备")
                return
            }

            // 如果当前正在等待OK且试图点击另一个按钮
            if (lastDEButton != null && lastDEButton != buttonType && waitingForOk) {
                showToast("请等待当前检测完成")
                return
            }

            // 检查其他操作是否在进行中
            if (operationState.isBInProgress || operationState.isCInProgress ||
                operationState.isJInProgress || operationState.isDEInProgress ||
                operationState.isFGInProgress) {
                showToast("请等待当前操作完成")
                return
            }

            val optionsMap = when (buttonType) {
                "d" -> arrayOf(
                    "气体" to "d1",
                    "固体" to "d2",
                    "液体" to "d3"
                )
                "e" -> arrayOf(
                    "气体" to "e1",
                    "固体" to "e2",
                    "液体" to "e3"
                )
                else -> return
            }

            val title = if (buttonType == "d") "选择核酸检测选项" else "选择免疫检测选项"
            val displayOptions = optionsMap.map { it.first }.toTypedArray()

            MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setItems(displayOptions) { _, which ->
                    val message = optionsMap[which].second
                    operationState.isDEInProgress = true
                    waitingForOk = true
                    lastDEButton = buttonType

                    disableButtons("b", "c", "j", "f", "g", "d", "e")
                    sendMessage(message) {
                        showToast("已发送${if (buttonType == "d") "核酸" else "免疫"}检测指令: $message")
                    }
                }
                .show()
        }

    private fun initializeBlockColors() {
            for (i in 1..27) {
                val blockId = resources.getIdentifier("block$i", "id", requireContext().packageName)
                val block = binding.root.findViewById<View>(blockId)
                block.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.colorAnnotation))
            }
        }

    private fun initializeBlockClickListeners() {
            for (i in 1..27) {
                val blockId = resources.getIdentifier("block$i", "id", requireContext().packageName)
                val block = binding.root.findViewById<View>(blockId)
                block.setOnClickListener {
                    handleBlockClick(i)
                }
            }
        }

    private fun checkPermissionsAndConnect() {
            if (hasPermissions(
                    requireContext(),
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            ) {
                connectToRaspberryPi()
            } else {
                requestPermissions()
            }
        }

    private fun sendMessage(message: String, onSuccess: () -> Unit) {
            if (!isConnected) {
                showToast("请先连接到设备")
                return
            }

            CoroutineScope(Dispatchers.IO).launch {
                try {
                    connectedSocket?.outputStream?.write(message.toByteArray())
                    withContext(Dispatchers.Main) {
                        onSuccess()
                    }
                } catch (e: IOException) {
                    Log.e(TAG, "发送指令错误: $message", e)
                    withContext(Dispatchers.Main) {
                        showToast("发送指令错误: ${e.message}")
                    }
                }
            }
        }

    private fun connectToRaspberryPi() {
            val raspberryPiAddress = "D8:3A:DD:92:CB:EB" // 树莓派的蓝牙地址

            val device: BluetoothDevice?
            try {
                device = bluetoothAdapter.getRemoteDevice(raspberryPiAddress)
            } catch (e: IllegalArgumentException) {
                Log.e(TAG, "未找到设备: $raspberryPiAddress", e)
                showToast("未找到设备: $raspberryPiAddress")
                return
            }

            CoroutineScope(Dispatchers.IO).launch {
                try {
                    if (ActivityCompat.checkSelfPermission(requireContext(), Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                        withContext(Dispatchers.Main) {
                            showToast("未授予蓝牙连接权限")
                        }
                        return@launch
                    }
                    connectedSocket = device.createRfcommSocketToServiceRecord(uuid)
                    bluetoothAdapter.cancelDiscovery()
                    connectedSocket?.connect()
                    withContext(Dispatchers.Main) {
                        showToast("成功连接到设备")
                        isConnected = true
                    }
                    manageConnectedSocket(connectedSocket)
                } catch (e: IOException) {
                    Log.e(TAG, "连接失败", e)
                    withContext(Dispatchers.Main) {
                        showToast("连接失败: ${e.message}")
                        isConnected = false
                    }
                    try {
                        connectedSocket?.close()
                    } catch (closeException: IOException) {
                        Log.e(TAG, "无法关闭客户端套接字", closeException)
                    }
                }
            }
        }

    private suspend fun manageConnectedSocket(socket: BluetoothSocket?) {
            withContext(Dispatchers.IO) {
                val inputStream = socket?.inputStream
                try {
                    val buffer = ByteArray(1024)
                    var bytes: Int
                    while (true) {
                        bytes = inputStream?.read(buffer) ?: break
                        if (bytes > 0) {
                            val readMessage = String(buffer, 0, bytes)
                            withContext(Dispatchers.Main) {
                                handleReceivedMessage(readMessage)
                            }
                        }
                    }
                } catch (e: IOException) {
                    Log.e(TAG, "通信错误", e)
                    withContext(Dispatchers.Main) {
                        showToast("通信错误: ${e.message}")
                        isConnected = false
                    }
                } finally {
                    try {
                        socket?.close()
                    } catch (e: IOException) {
                        Log.e(TAG, "无法关闭客户端套接字", e)
                    }
                }
            }
        }

    private fun handleReceivedMessage(message: String) {

        // 首先处理特殊的K和M序列
            when (message.trim()) {
                "k1" -> {
                    customSequence = "2".repeat(16)  // 2222222222222222
                    return
                }
                "k2" -> {
                    customSequence = "0".repeat(15) + "2"  // 0000000000000002
                    return
                }
                "k3" -> {
                    customSequence = "2000000002000002"
                    return
                }
                "m1" -> {
                    immuneCustomSequence = "2".repeat(10)  // 2222222222
                    return
                }
                "m2" -> {
                    immuneCustomSequence = "0".repeat(10)  // 0000000000
                    return
                }
                "m3" -> {
                    immuneCustomSequence = "0022000000"
                    return
                }
            }
            // 检查是否收到 OK 消息
            if (message.trim().equals("ok", ignoreCase = true)) {
                // 如果之前按的是D，则解禁E按钮；如果之前按的是E，则解禁D按钮
                if (lastDEButton == "d") {
                    binding.buttonE.isEnabled = true
                } else if (lastDEButton == "e") {
                    binding.buttonD.isEnabled = true
                }
                waitingForOk = false
                operationState.isDEInProgress = false
                showToast("检测流程完成")
                return
            }

            try {
                if (message.length < 2) {
//                    showToast("请等待")
                    return
                }

                val result = message[1].toString().toIntOrNull()
                if (result == null || result !in 1..3) {
//                    showToast("等待返回结果...")
                    return
            }

                showToast("远程设备回复指令: $message")

                when (message[0]) {
                    'A' -> {
                        if (result == 2) {
                            updateBlockColor(26, 2)
                            showToast("气溶胶已开启")
                        }
                    }
                    'B' -> {
                        when (result) {
                            1 -> showToast("气体采样开始")
                            2 -> {
                                showToast("气体采样成功")
                                operationState.isBInProgress = false
                                enableButtons("b", "c", "j", "d", "e")
                            }
                            3 -> {
                                showToast("气体采样失败")
                                operationState.isBInProgress = false
                                enableButtons("b", "c", "j", "d", "e")
                            }
                        }
                    }
                    'C' -> {
                        when (result) {
                            1 -> showToast("固体采样开始")
                                            2 -> {
                                                showToast("固体采样成功")
                                                operationState.isCInProgress = false
                                                enableButtons("b", "c", "j", "d", "e")
                                            }
                                            3 -> {
                                                showToast("固体采样失败")
                                                operationState.isCInProgress = false
                                                enableButtons("b", "c", "j", "d", "e")
                                            }
                                        }
                                    }
                                    'J' -> {
                                        when (result) {
                                            1 -> showToast("液体采样开始")
                                            2 -> {
                                                showToast("液体采样成功")
                                                operationState.isJInProgress = false
                                                enableButtons("b", "c", "j", "d", "e")
                                            }
                                            3 -> {
                                                showToast("液体采样失败")
                                                operationState.isJInProgress = false
                                                enableButtons("b", "c", "j", "d", "e")
                                            }
                                        }
                                    }
                    'D' -> {
                        when (result) {
                            1 -> showToast("核酸检测开始")
                            2 -> {
                                showToast("核酸检测成功")
                                // 使用自定义序列或默认序列 0000000000000002
                                val sequence = customSequence ?: "0000000000000002"
                                updateBlockColors(sequence, 0, 16)
                                customSequence = null  // 使用后清除
                                saveExcelFile("核酸检测")
                                enableButtons("b", "c", "j", "f", "g", "d", "e")
                            }
                            3 -> {
                                showToast("核酸检测失败")
                                customSequence = null
                                operationState.isDEInProgress = false
                                waitingForOk = false
                                lastDEButton = null
                                enableButtons("b", "c", "j", "f", "g", "d", "e")
                            }
                        }
                    }
                    'E' -> {
                        when (result) {
                            1 -> showToast("免疫检测开始")
                            2 -> {
                                showToast("免疫检测成功")
                                // 使用自定义免疫序列或默认序列 0000000000
                                val sequence = immuneCustomSequence ?: "0000000000"
                                updateBlockColors(sequence, 16, 26)
                                immuneCustomSequence = null  // 使用后清除
                                saveExcelFile("免疫检测")
                                enableButtons("b", "c", "j", "f", "g")
                            }
                            3 -> {
                                showToast("免疫检测失败")
                                operationState.isDEInProgress = false
                                waitingForOk = false
                                lastDEButton = null
                                enableButtons("b", "c", "j", "f", "g")
                            }
                        }
                    }
                                    'F' -> {
                                        when (result) {
                                            1 -> showToast("清洗开始")
                                            2 -> {
                                                showToast("清洗成功")
                                                operationState.isFGInProgress = false
                                                enableButtons("d", "e", "f", "g")
                                            }
                                            3 -> {
                                                showToast("清洗失败")
                                                operationState.isFGInProgress = false
                                                enableButtons("d", "e", "f", "g")
                                            }
                                        }
                                    }
                                    'G' -> {
                                        when (result) {
                                            1 -> showToast("复位/结束开始")
                                            2 -> {
                                                showToast("复位/结束成功")
                                                operationState.isFGInProgress = false
                                                enableButtons("d", "e", "f", "g")
                                            }
                                            3 -> {
                                                showToast("复位/结束失败")
                                                operationState.isFGInProgress = false
                                                enableButtons("d", "e", "f", "g")
                                            }
                                        }
                                    }
                    'H' -> {
                        when (result) {
                            1 -> showToast("设备停止中")
                            2 -> {
                                showToast("停止成功")
                                enableAllButtons() // 使用 enableAllButtons 来启用所有按钮
                                operationState.apply {  // 重置所有操作状态
                                    isBInProgress = false
                                    isCInProgress = false
                                    isJInProgress = false
                                    isDEInProgress = false
                                    isFGInProgress = false
                                }
                                waitingForOk = false
                                lastDEButton = null
                            }
                            3 -> {
                                showToast("停止失败")
                                enableButtons("h")
                            }
                        }
                    }
                                    'I' -> {
                                        when (result) {
                                            1 -> {
                                                showToast("消杀开始")
                                                enableButtons("i")
                                            }
                                            2 -> {
                                                showToast("消杀结束")
                                                enableButtons("i")
                                            }
                                        }
                                    }
                                    else -> showToast("远程设备无效回复指令: $message")
                                }
                            } catch (e: Exception) {
                                showToast("处理消息时发生错误: ${e.message}")
                                // 出错时重置所有状态并启用按钮
                                operationState.apply {
                                    isBInProgress = false
                                    isCInProgress = false
                                    isJInProgress = false
                                    isDEInProgress = false
                                    isFGInProgress = false
                                }
                                waitingForOk = false
                                lastDEButton = null
                                enableAllButtons()
                            }
                        }


    private fun toggleAerosol() {
            val block = binding.block27
            block.setBackgroundColor(
                ContextCompat.getColor(
                    requireContext(),
                    if (isAerosolOn) R.color.blockGreen else R.color.colorAnnotation
                )
            )
        }

    private fun updateBlockColor(index: Int, number: Int) {
            val blockId = resources.getIdentifier("block${index + 1}", "id", requireContext().packageName)
            val block = binding.root.findViewById<View>(blockId)

            val color = when (number) {
                0, 1 -> R.color.blockGreen
                2 -> R.color.blockRed
                else -> R.color.colorAnnotation
            }

            block.setBackgroundColor(ContextCompat.getColor(requireContext(), color))
        }

    private fun updateBlockColors(colorString: String, startIndex: Int, endIndex: Int) {
            colorString.forEachIndexed { index, c ->
                if (index < endIndex - startIndex) {
                    updateBlockColor(startIndex + index, c.toString().toInt())
                }
            }
        }

    private fun saveExcelFile(area: String) {
            val workbook = XSSFWorkbook()
            val sheet = workbook.createSheet(area)

            // 定义表头
            val header = sheet.createRow(0)
            header.createCell(0).setCellValue("方块名称")
            header.createCell(1).setCellValue("阴阳性")

            // 根据区域类型选择相应的方块
            val blocks = if (area == "核酸检测") {
                listOf(
                    "新型冠状病毒" to binding.block1,
                    "马尔堡病毒" to binding.block2,
                    "拉沙病毒" to binding.block3,
                    "马秋波病毒" to binding.block4,
                    "中东呼吸综合征 (MERS) 冠状病毒" to binding.block5,
                    "西方马脑炎病毒" to binding.block6,
                    "委内瑞拉马脑病毒" to binding.block7,
                    "尼帕病毒" to binding.block8,
                    "日本脑炎病毒" to binding.block9,
                    "埃博拉病毒" to binding.block10,
                    "汉坦病毒" to binding.block11,
                    "天花病毒" to binding.block12,
                    "严重急性呼吸综合征 (SARS) 冠状病毒" to binding.block13,
                    "登革热病毒" to binding.block14,
                    "东方马脑炎病毒" to binding.block15,
                    "质控" to binding.block16
                )
            } else {
                listOf(
                    "A型肉毒毒素" to binding.block17,
                    "蓖麻毒素" to binding.block18,
                    "相思子毒素" to binding.block19,
                    "金黄色葡萄球菌肠毒素B" to binding.block20,
                    "β-银环蛇毒素" to binding.block21,
                    "T-2毒素" to binding.block22,
                    "伏马毒素" to binding.block23,
                    "呕吐毒素" to binding.block24,
                    "霍乱毒素" to binding.block25,
                    "志贺毒素" to binding.block26
                )
            }

            // 填充方块数据
            blocks.forEachIndexed { index, pair ->
                val row = sheet.createRow(index + 1)
                row.createCell(0).setCellValue(pair.first)
                val result = if (pair.second.solidColor == ContextCompat.getColor(requireContext(), R.color.blockRed)) "阳性" else "阴性"
                row.createCell(1).setCellValue(result)
            }

            // 加入气溶胶报警信息
            val aerosolRow = sheet.createRow(blocks.size + 1)
            aerosolRow.createCell(0).setCellValue("气溶胶报警")
            val aerosolResult = if (binding.block27.solidColor == ContextCompat.getColor(requireContext(), R.color.blockRed)) "阳性" else "阴性"
            aerosolRow.createCell(1).setCellValue(aerosolResult)

            // 保存Excel文件
            saveWorkbookToFile(workbook, area)
        }

    private fun saveWorkbookToFile(workbook: XSSFWorkbook, area: String) {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!downloadsDir.exists()) {
                downloadsDir.mkdirs()
            }

            val fileName = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date()) + "-$area.xlsx"
            val file = File(downloadsDir, fileName)

            try {
                FileOutputStream(file).use { output ->
                    workbook.write(output)
                }
                showToast("结果已保存为 Excel 文件：${file.absolutePath}")
            } catch (e: IOException) {
                e.printStackTrace()
                showToast("保存 Excel 文件失败：${e.message}")
            } finally {
                workbook.close()
            }
        }

    private fun openDownloadsDirectory() {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val context = requireContext()

            try {
                val downloadDirUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    downloadsDir
                )

                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(downloadDirUri, "resource/folder")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                startActivity(intent)
            } catch (e: Exception) {
                when (e) {
                    is SecurityException -> showErrorDialog("权限错误", "应用没有足够的权限来访问下载目录。请检查应用权限设置。")
                    is ActivityNotFoundException -> showErrorDialog("不支持的操作", "您的设备不支持直接打开下载目录。")
                    else -> {
                        try {
                            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                        putExtra("android.provider.extra.INITIAL_URI",
                                            Uri.parse("content://com.android.externalstorage.documents/document/primary:Download"))
                                    }
                                }
                            } else {
                                Intent(Intent.ACTION_GET_CONTENT).apply {
                                    type = "*/*"
                                    addCategory(Intent.CATEGORY_OPENABLE)
                                    putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                                }
                            }
                            startActivity(Intent.createChooser(intent, "选择文件或文件夹"))
                        } catch (e: Exception) {
                            showErrorDialog("打开失败", "无法打开下载目录或文件选择器。错误: ${e.message}")
                        }
                    }
                }
            }
        }

    private fun showErrorDialog(title: String, message: String) {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("确定") { dialog, _ -> dialog.dismiss() }
                .setNeutralButton("查看帮助") { _, _ -> showHelpDialog() }
                .show()
        }

    private fun showHelpDialog() {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("帮助")
                .setMessage("如果您无法直接打开下载目录，请尝试以下步骤：\n\n" +
                        "1. 检查应用权限设置，确保已授予存储访问权限。\n" +
                        "2. 使用您设备的文件管理器手动导航到下载目录。\n" +
                        "3. 如果问题仍然存在，请尝试重启设备或更新应用。")
                .setPositiveButton("确定") { dialog, _ -> dialog.dismiss() }
                .show()
        }

    private fun enableAllButtons() {
            enableButtons("a", "b", "c", "j", "d", "e", "f", "g", "h", "i")
        }

    private fun disableButtons(vararg buttons: String) {
            buttons.forEach { button ->
                when (button) {
                    "a" -> binding.buttonA.isEnabled = false
                    "b" -> binding.buttonB.isEnabled = false
                    "c" -> binding.buttonC.isEnabled = false
                    "j" -> binding.buttonJ.isEnabled = false
                    "d" -> binding.buttonD.isEnabled = false
                    "e" -> binding.buttonE.isEnabled = false
                    "f" -> binding.buttonF.isEnabled = false
                    "g" -> binding.buttonG.isEnabled = false
                    "h" -> binding.buttonH.isEnabled = false
                    "i" -> {
                        if (isConnected) {
                            binding.buttonI.isEnabled = false
                        }
                    }
                }
            }
        }

    private fun enableButtons(vararg buttons: String) {
            buttons.forEach { button ->
                when (button) {
                    "a" -> binding.buttonA.isEnabled = true
                    "b" -> binding.buttonB.isEnabled = true
                    "c" -> binding.buttonC.isEnabled = true
                    "j" -> binding.buttonJ.isEnabled = true
                    "d" -> binding.buttonD.isEnabled = true
                    "e" -> binding.buttonE.isEnabled = true
                    "f" -> binding.buttonF.isEnabled = true
                    "g" -> binding.buttonG.isEnabled = true
                    "h" -> binding.buttonH.isEnabled = true
                    "i" -> binding.buttonI.isEnabled = true
                }
            }
        }

    private fun hasPermissions(context: Context, vararg permissions: String): Boolean {
            return permissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        }

    private fun requestPermissions() {
            ActivityCompat.requestPermissions(
                requireActivity(),
                arrayOf(
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                ),
                PERMISSION_REQUEST_CODE
            )
        }

    override fun onRequestPermissionsResult(
            requestCode: Int,
            permissions: Array<out String>,
            grantResults: IntArray
        ) {
            super.onRequestPermissionsResult(requestCode, permissions, grantResults)
            if (requestCode == PERMISSION_REQUEST_CODE) {
                if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
                    connectToRaspberryPi()
                } else {
                    showToast("需要蓝牙操作权限")
                }
            }
        }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
            super.onActivityResult(requestCode, resultCode, data)
            when (requestCode) {
                REQUEST_ENABLE_BT -> {
                    if (resultCode == Activity.RESULT_OK) {
                        // 蓝牙已启用，可以继续
                    } else {
                        showToast("需要启用蓝牙")
                    }
                }
                REQUEST_OPEN_DOWNLOADS -> {
                    if (resultCode == Activity.RESULT_OK && data != null) {
                        val uri = data.data
                        requireContext().contentResolver.takePersistableUriPermission(
                            uri!!,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                        showToast("已打开Downloads目录")
                    }
                }
            }
        }

    override fun onDestroyView() {
            super.onDestroyView()
            try {
                connectedSocket?.close()
            } catch (e: IOException) {
                Log.e(TAG, "关闭socket失败", e)
            }
            _binding = null
            // 恢复默认屏幕方向
            requireActivity().requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }

    private fun showToast(message: String) {
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        }
    }