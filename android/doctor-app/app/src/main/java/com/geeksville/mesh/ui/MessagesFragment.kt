package com.geeksville.mesh.ui

import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Environment
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.view.ActionMode
import androidx.cardview.widget.CardView
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.asLiveData
import androidx.lifecycle.lifecycleScope
import android.net.Uri
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.geeksville.mesh.DataPacket
import com.geeksville.mesh.MessageStatus
import com.geeksville.mesh.NodeInfo
import com.geeksville.mesh.R
import com.geeksville.mesh.database.entity.Packet
import com.geeksville.mesh.database.entity.QuickChatAction
import com.geeksville.mesh.databinding.AdapterMessageLayoutBinding
import com.geeksville.mesh.databinding.MessagesFragmentBinding
import com.geeksville.mesh.model.UIViewModel
import com.geeksville.mesh.model.getChannel
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.DateFormat
import java.text.SimpleDateFormat
import android.content.ActivityNotFoundException
import androidx.core.content.FileProvider
import android.os.Build
import java.util.*

internal fun getShortDateTime(date: Date): String {
    val isWithin24Hours = System.currentTimeMillis() - date.time <= 24 * 60 * 60 * 1000L
    return if (isWithin24Hours) {
        DateFormat.getTimeInstance(DateFormat.SHORT).format(date)
    } else {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(date)
    }
}

internal fun FragmentManager.navigateToMessages(contactKey: String, contactName: String) {
    val messagesFragment = MessagesFragment().apply {
        arguments = bundleOf("contactKey" to contactKey, "contactName" to contactName)
    }
    beginTransaction()
        .add(R.id.mainActivityLayout, messagesFragment)
        .addToBackStack(null)
        .commit()
}

@AndroidEntryPoint
class MessagesFragment : Fragment() {
    private var isFirstLaunch = true
    private val actionModeCallback: ActionModeCallback = ActionModeCallback()
    private var actionMode: ActionMode? = null

    private var _binding: MessagesFragmentBinding? = null
    private var waitingForOk = false
    private var lastDEButton: String? = null
    private val binding get() = _binding!!

    private val model: UIViewModel by activityViewModels()

    private lateinit var blocks: List<View>
    private val messagesAdapter = MessagesAdapter()

    private var isOperationInProgress = false
    private var lastButtonClicked: String? = null
    private var lastProcessedMessageTime: Long = 0
    private var isAerosolOn = false

    // 更新操作状态数据类
    private data class OperationState(
        var isBInProgress: Boolean = false,
        var isCInProgress: Boolean = false,
        var isJInProgress: Boolean = false,
        var isDEInProgress: Boolean = false,
        var isFGInProgress: Boolean = false
    )

    private val operationState = OperationState()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        // 强制横屏
        requireActivity().requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        _binding = MessagesFragmentBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        isFirstLaunch = true


        binding.toolbar.setNavigationOnClickListener {
            parentFragmentManager.popBackStack()
        }

        // Initialize blocks
        blocks = (1..27).map { id ->
            binding.root.findViewById<View>(
                resources.getIdentifier("block$id", "id", requireContext().packageName)
            )
        }

        // Initialize message list and adapter
        binding.messageListView.adapter = messagesAdapter
        val layoutManager = LinearLayoutManager(requireContext()).apply {
            stackFromEnd = true
        }
        binding.messageListView.layoutManager = layoutManager

        // Add scroll listener to clear unread count
        binding.messageListView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                super.onScrollStateChanged(recyclerView, newState)
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    messagesAdapter.clearUnreadCount()
                }
            }

            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)
                if (dy == 0) {
                    messagesAdapter.clearUnreadCount()
                }
            }
        })

        initializeBlockColors()

        // Observe message updates
         val contactKey = arguments?.getString("contactKey").orEmpty()
            // 下面这行应该与前一行保持相同的缩进级别
         model.getMessagesFrom(contactKey).asLiveData().observe(viewLifecycleOwner) { messages ->
                if (isFirstLaunch && messages.isNotEmpty()) {
                    lastProcessedMessageTime = messages.last().received_time
                    isFirstLaunch = false
                }
                messagesAdapter.onMessagesChanged(messages)
                handleReceivedMessage(messages.lastOrNull())
            }

        // Set button click listeners
        val buttons = listOf(
            binding.buttonA to "a",
            binding.buttonB to "b",
            binding.buttonC to "c",
            binding.buttonJ to "j", // 添加J按钮
            binding.buttonD to "d",
            binding.buttonE to "e",
            binding.buttonF to "f",
            binding.buttonG to "g",
            binding.buttonH to "h",
            binding.buttonI to "i"
        )

        // 为普通按钮设置监听器
        buttons.forEach { (button, message) ->
            button.setOnClickListener {
                handleButtonClick(button, message, contactKey)
            }
        }

        // 为D和E按钮设置特殊的监听器
        binding.buttonD.setOnClickListener {
            val contactKey = arguments?.getString("contactKey").orEmpty()
            showDEOptionsDialog("d", contactKey)
        }

        binding.buttonE.setOnClickListener {
            val contactKey = arguments?.getString("contactKey").orEmpty()
            showDEOptionsDialog("e", contactKey)
        }



        binding.buttonSave.setOnClickListener { openDownloadsDirectory() }

        // Observe quick chat actions
        model.quickChatActions.asLiveData().observe(viewLifecycleOwner) { actions ->
            actions?.let {
                binding.quickChatLayout.removeAllViews()
                for (action in actions) {
                    val button = Button(context).apply {
                        text = action.name
                        isEnabled = !isOperationInProgress
                        if (action.mode == QuickChatAction.Mode.Instant) {
                            backgroundTintList = ContextCompat.getColorStateList(
                                requireActivity(),
                                R.color.colorMyMsg
                            )
                        }
                        setOnClickListener {
                            handleQuickChatActionClick(action, contactKey)
                        }
                    }
                    binding.quickChatLayout.addView(button)
                }
            }
        }

        // Lifecycle and channel information
        if (contactKey.isNotEmpty() && contactKey[1] == '!') {
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    val channelNumber = contactKey[0].digitToIntOrNull()
                    channelNumber?.let {
                        model.channels.collect { channels ->
                            val channelName = channels.getChannel(channelNumber)?.name
                                ?: "Unknown Channel"
                            val subtitle = "(ch: $channelNumber - $channelName)"
                            binding.toolbar.subtitle = subtitle
                        }
                    }
                }
            }
        }
    }

    private fun showDEOptionsDialog(buttonType: String, contactKey: String) {
            // 如果当前正在等待OK且试图点击另一个按钮
            if (lastDEButton != null && lastDEButton != buttonType && waitingForOk) {
                showToast("请等待当前检测完成")
                return
            }

            // 检查其他操作是否在进行中
            if (operationState.isBInProgress || operationState.isCInProgress ||
                operationState.isJInProgress || operationState.isFGInProgress ||
                operationState.isDEInProgress) {
                showToast("请等待当前操作完成")
                return
            }

            // 定义显示名称和实际发送的消息的映射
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

            // 提取显示名称用于对话框显示
            val displayOptions = optionsMap.map { it.first }.toTypedArray()

            MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setItems(displayOptions) { _, which ->
                    val message = optionsMap[which].second  // 获取实际要发送的消息
                    // 设置状态
                    operationState.isDEInProgress = true
                    waitingForOk = true
                    lastDEButton = buttonType

                    // 禁用相关按钮
                    disableButtons("b", "c", "j", "f", "g", "d", "e")

                    // 发送消息
                    model.sendMessage(message, contactKey)
                    messagesAdapter.scrollToBottom()
                    showToast("已发送${if (buttonType == "d") "核酸" else "免疫"}检测指令: $message")
                }
                .show()
        }

    private fun initializeBlockColors() {
            blocks.forEach { block ->
                block.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.colorAnnotation))
            }
        }

    private fun handleButtonClick(button: Button, message: String, contactKey: String) {
        when (message) {
            "b" -> {
                if (operationState.isCInProgress || operationState.isDEInProgress || operationState.isJInProgress || operationState.isBInProgress) {
                    showToast("请等待当前操作完成")
                    return
                }
                operationState.isBInProgress = true
                disableButtons("b", "c", "d", "e", "j")
            }
            "c" -> {
                if (operationState.isBInProgress || operationState.isDEInProgress || operationState.isJInProgress || operationState.isCInProgress) {
                    showToast("请等待当前操作完成")
                    return
                }
                operationState.isCInProgress = true
                disableButtons("b", "c", "d", "e", "j")
            }
            "j" -> {
                if (operationState.isBInProgress || operationState.isCInProgress || operationState.isDEInProgress || operationState.isJInProgress) {
                    showToast("请等待当前操作完成")
                    return
                }
                operationState.isJInProgress = true
                disableButtons("b", "c", "d", "e", "j")
            }
            "d", "e" -> {
                if (operationState.isBInProgress || operationState.isCInProgress ||
                    operationState.isJInProgress || operationState.isFGInProgress || operationState.isDEInProgress) {
                    showToast("请等待当前操作完成")
                    return
                }
                operationState.isDEInProgress = true
                disableButtons("b", "c", "j", "f", "g", "d", "e") // 点击后禁用所有相关按钮，包括D和E
            }
            "f", "g" -> {
                if (operationState.isDEInProgress || operationState.isFGInProgress) {
                    showToast("请等待当前操作完成")
                    return
                }
                operationState.isFGInProgress = true
                disableButtons("d", "e", "f", "g") // 点击后禁用所有相关按钮，包括F和G
            }
            "h" -> {
//                disableButtons("h")
            }
            "i" -> {
                disableButtons("i")
            }
        }

        // 发送消息并滚动到底部
        model.sendMessage(message, contactKey)
        messagesAdapter.scrollToBottom()

        // 特殊处理气溶胶开关
        if (message == "a") {
            isAerosolOn = !isAerosolOn
            val statusMessage = if (isAerosolOn) "气溶胶已开" else "气溶胶已关"
            showToast(statusMessage)

            lifecycleScope.launch {
                delay(2000)
                toggleAerosol()
            }
        } else {
            showToast("指令 $message 发送成功")
        }

        lastButtonClicked = message
    }

    private fun handleReceivedMessage(packet: Packet?) {
        packet?.let {
            val message = it.data.bytes?.toString(Charsets.UTF_8).orEmpty()

            if (it.received_time > lastProcessedMessageTime && message[0] !in "abcdefghij") {
                lastProcessedMessageTime = it.received_time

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
                        showToast("请等待")
                        return
                    }

                    val result = message[1].toString().toIntOrNull()
                    if (result == null || result !in 1..3) {
                        showToast("请等待")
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
                                    if (message.length >= 18) {
                                        updateBlockColors(message.substring(2, 18), 0, 16)
                                    }
                                    saveExcelFile("核酸检测")
                                    enableButtons("b", "c", "j", "f", "g", "d", "e")
                                }
                                3 -> {
                                    showToast("核酸检测失败")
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
                                    if (message.length >= 12) {
                                        updateBlockColors(message.substring(2, 12), 16, 26)
                                    }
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
                                    enableButtons("d", "e", "f", "g") // 成功后启用所有相关按钮
                                }
                                3 -> {
                                    showToast("清洗失败")
                                    operationState.isFGInProgress = false
                                    enableButtons("d", "e", "f", "g") // 失败后也启用所有相关按钮
                                }
                            }
                        }
                        'G' -> {
                            when (result) {
                                1 -> showToast("复位/结束开始")
                                2 -> {
                                    showToast("复位/结束成功")
                                    operationState.isFGInProgress = false
                                    enableButtons("d", "e", "f", "g") // 成功后启用所有相关按钮
                                }
                                3 -> {
                                    showToast("复位/结束失败")
                                    operationState.isFGInProgress = false
                                    enableButtons("d", "e", "f", "g") // 失败后也启用所有相关按钮
                                }
                            }
                        }
                        'H' -> {
                            when (result) {
                                1 -> {
                                    showToast("设备停止中")
                                }
                                2 -> {
                                    showToast("停止成功")
                                    enableButtons("b", "c", "j", "d", "e", "f", "g", "H", "I") // Enable H button after success
                                }
                                3 -> {
                                    showToast("停止失败")
                                    enableButtons("h") // Enable H button after failure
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
                                    enableButtons("i") // Enable I button after success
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
        }
    }

    private fun enableAllButtons() {
        enableButtons("a", "b", "c", "j", "d", "e", "f", "g", "h", "i")
    }


    private fun toggleAerosol() {
        updateBlockColor(26, if (isAerosolOn) 1 else 5)
    }

    private fun updateBlockColors(colorString: String, startIndex: Int, endIndex: Int) {
        colorString.forEachIndexed { index, c ->
            if (index < endIndex - startIndex) {
                updateBlockColor(startIndex + index, c.toString().toInt())
            }
        }
    }

    private fun updateBlockColor(index: Int, number: Int) {
        val block = blocks.getOrNull(index) ?: return

        val color = when (number) {
            0, 1 -> ContextCompat.getColor(requireContext(), R.color.blockGreen)
            2 -> ContextCompat.getColor(requireContext(), R.color.blockRed)
            else -> ContextCompat.getColor(requireContext(), R.color.colorAnnotation)
        }

        block.setBackgroundColor(color)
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
                    "新型冠状病毒" to binding.block1, "马尔堡病毒" to binding.block2, "拉沙病毒" to binding.block3,
                    "马秋波病毒" to binding.block4, "中东呼吸综合征 (MERS) 冠状病毒" to binding.block5,
                    "西方马脑炎病毒" to binding.block6, "委内瑞拉马脑病毒" to binding.block7,
                    "尼帕病毒" to binding.block8, "日本脑炎病毒" to binding.block9, "埃博拉病毒" to binding.block10,
                    "汉坦病毒" to binding.block11, "天花病毒" to binding.block12,
                    "严重急性呼吸综合征 (SARS) 冠状病毒" to binding.block13, "登革热病毒" to binding.block14,
                    "东方马脑炎病毒" to binding.block15, "质控" to binding.block16
                )
            } else {
                listOf(
                    "A型肉毒毒素" to binding.block17, "蓖麻毒素" to binding.block18, "相思子毒素" to binding.block19,
                    "金黄色葡萄球菌肠毒素B" to binding.block20, "β-银环蛇毒素" to binding.block21,
                    "T-2毒素" to binding.block22, "伏马毒素" to binding.block23, "呕吐毒素" to binding.block24,
                    "霍乱毒素" to binding.block25, "志贺毒素" to binding.block26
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

            // 保存 Excel 文件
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
                    // 如果上述方法失败，使用备选方法
                    try {
                        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    putExtra("android.provider.extra.INITIAL_URI", Uri.parse("content://com.android.externalstorage.documents/document/primary:Download"))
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

    private fun handleQuickChatActionClick(action: QuickChatAction, contactKey: String) {
        if (!binding.buttonB.isEnabled || !binding.buttonC.isEnabled ||
            !binding.buttonD.isEnabled || !binding.buttonE.isEnabled) {
            showToast("等待上一个操作完成")
            return
        }

        // 发送快速聊天消息
        model.sendMessage(action.message, contactKey)
        messagesAdapter.scrollToBottom()
        showToast("消息 '${action.message}' 已发送")

//        disableButtons("b", "c", "d", "e")
    }

    private fun showToast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    private fun disableButtons(vararg buttons: String) {
        buttons.forEach { button ->
            when (button) {
                "a" -> binding.buttonA.isEnabled = false
                "b" -> binding.buttonB.isEnabled = false
                "c" -> binding.buttonC.isEnabled = false
                "j" -> binding.buttonJ.isEnabled = false  // 添加J按钮
                "d" -> binding.buttonD.isEnabled = false
                "e" -> binding.buttonE.isEnabled = false
                "f" -> binding.buttonF.isEnabled = false
                "g" -> binding.buttonG.isEnabled = false
                "h" -> binding.buttonH.isEnabled = false
                "i" -> binding.buttonI.isEnabled = false
            }
        }
    }

    private fun enableButtons(vararg buttons: String) {
        buttons.forEach { button ->
            when (button) {
                "a" -> binding.buttonA.isEnabled = true
                "b" -> binding.buttonB.isEnabled = true
                "c" -> binding.buttonC.isEnabled = true
                "j" -> binding.buttonJ.isEnabled = true  // 添加J按钮
                "d" -> binding.buttonD.isEnabled = true
                "e" -> binding.buttonE.isEnabled = true
                "f" -> binding.buttonF.isEnabled = true
                "g" -> binding.buttonG.isEnabled = true
                "h" -> binding.buttonH.isEnabled = true
                "i" -> binding.buttonI.isEnabled = true
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        actionMode?.finish()
        actionMode = null
        _binding = null
        // 恢复默认屏幕方向
        requireActivity().requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    private inner class ActionModeCallback : ActionMode.Callback {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            mode.menuInflater.inflate(R.menu.menu_messages, menu)
            menu.findItem(R.id.muteButton).isVisible = false
            mode.title = "1"
            return true
        }

        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
            return false
        }

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
            when (item.itemId) {
                R.id.deleteButton -> {
                    val selectedList = messagesAdapter.selectedList
                    val deleteMessagesString = resources.getQuantityString(
                        R.plurals.delete_messages,
                        selectedList.size,
                        selectedList.size
                    )
                    MaterialAlertDialogBuilder(requireContext())
                        .setMessage(deleteMessagesString)
                        .setPositiveButton(getString(R.string.delete)) { _, _ ->
                            model.deleteMessages(selectedList.map { it.uuid })
                            mode.finish()
                        }
                        .setNeutralButton(R.string.cancel, null)
                        .show()
                    return true
                }
                R.id.selectAllButton -> {
                    if (messagesAdapter.selectedList.size == messagesAdapter.messages.size) {
                        messagesAdapter.selectedList.clear()
                        mode.finish()
                    } else {
                        messagesAdapter.selectedList.clear()
                        messagesAdapter.selectedList.addAll(messagesAdapter.messages)
                    }
                    actionMode?.title = messagesAdapter.selectedList.size.toString()
                    messagesAdapter.notifyDataSetChanged()
                    return true
                }
                R.id.resendButton -> {
                    val selectedList = messagesAdapter.selectedList
                    val resendText = selectedList.joinToString("\n") { it.data.text.orEmpty() }
                    Toast.makeText(context, resendText, Toast.LENGTH_SHORT).show()
                    mode.finish()
                    return true
                }
            }
            return false
        }

        override fun onDestroyActionMode(mode: ActionMode) {
            messagesAdapter.selectedList.clear()
            messagesAdapter.notifyDataSetChanged()
            actionMode = null
        }
    }

    private fun openNodeInfo(node: NodeInfo) {
        parentFragmentManager.popBackStack()
        model.focusUserNode(node)
    }

    // RecyclerView Adapter and ViewHolder implementation
    private inner class MessagesAdapter : RecyclerView.Adapter<MessagesAdapter.ViewHolder>() {

        var messages = listOf<Packet>()
        var selectedList = ArrayList<Packet>()
        val layoutManager get() = binding.messageListView.layoutManager as LinearLayoutManager

        inner class ViewHolder(val binding: AdapterMessageLayoutBinding) : RecyclerView.ViewHolder(binding.root) {
            val username: Chip = binding.username
            val messageText: TextView = binding.messageText
            val messageTime: TextView = binding.messageTime
            val messageStatusIcon: ImageView = binding.messageStatusIcon
            val card: CardView = binding.Card
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val inflater = LayoutInflater.from(requireContext())
            val binding = AdapterMessageLayoutBinding.inflate(inflater, parent, false)
            return ViewHolder(binding)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val packet = messages[position]
            val msg = packet.data
            val nodes = model.nodeDB.nodes.value
            val node = nodes?.get(msg.from)
            val isLocal = msg.from == DataPacket.ID_LOCAL

            val marginParams = holder.card.layoutParams as ViewGroup.MarginLayoutParams
            val messageOffset = resources.getDimensionPixelOffset(R.dimen.message_offset)
            if (isLocal) {
                marginParams.leftMargin = messageOffset
                marginParams.rightMargin = 0
                holder.messageText.textAlignment = View.TEXT_ALIGNMENT_TEXT_END
                context?.let {
                    holder.card.setCardBackgroundColor(
                        ContextCompat.getColor(it, R.color.colorMyMsg)
                    )
                }
            } else {
                marginParams.rightMargin = messageOffset
                marginParams.leftMargin = 0
                holder.messageText.textAlignment = View.TEXT_ALIGNMENT_TEXT_START
                context?.let {
                    holder.card.setCardBackgroundColor(
                        ContextCompat.getColor(it, R.color.colorMsg)
                    )
                }
            }

            holder.username.visibility = if (isLocal) View.GONE else View.VISIBLE
            holder.username.text = node?.user?.shortName ?: msg.from
            holder.username.setOnClickListener {
                node?.let { openNodeInfo(it) }
            }

            holder.messageText.text = msg.errorMessage ?: msg.text.orEmpty()
            holder.messageTime.text = getShortDateTime(Date(msg.time))

            val icon = when (msg.status) {
                MessageStatus.RECEIVED -> R.drawable.ic_twotone_how_to_reg_24
                MessageStatus.QUEUED -> R.drawable.ic_twotone_cloud_upload_24
                MessageStatus.DELIVERED -> R.drawable.cloud_on
                MessageStatus.ENROUTE -> R.drawable.ic_twotone_cloud_24
                MessageStatus.ERROR -> R.drawable.cloud_off
                else -> null
            }

            if (icon != null && isLocal) {
                holder.messageStatusIcon.setImageResource(icon)
                holder.messageStatusIcon.visibility = View.VISIBLE
            } else {
                holder.messageStatusIcon.visibility = View.GONE
            }

            holder.messageStatusIcon.setOnClickListener {
                if (isAdded) {
                    Toast.makeText(context, "${msg.status}", Toast.LENGTH_SHORT).show()
                }
            }

            holder.itemView.setOnLongClickListener {
                clickItem(position)
                if (actionMode == null) {
                    actionMode = (activity as AppCompatActivity).startSupportActionMode(actionModeCallback)
                }
                true
            }
            holder.itemView.setOnClickListener {
                if (actionMode != null) clickItem(position)
            }

            val backgroundColor = if (selectedList.contains(packet)) {
                ContextCompat.getColor(holder.itemView.context, R.color.selectedItemColor)
            } else {
                ContextCompat.getColor(holder.itemView.context, R.color.colorAdvancedBackground)
            }
            holder.itemView.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 32f
                setColor(backgroundColor)
            }
        }

        private fun clickItem(position: Int) {
            val message = messages[position]
            selectedList.apply {
                if (contains(message)) remove(message) else add(message)
            }
            if (selectedList.isEmpty()) {
                actionMode?.finish()
            } else {
                actionMode?.title = selectedList.size.toString()
            }
            notifyItemChanged(position)
        }

        fun onMessagesChanged(messages: List<Packet>) {
            val lastVisibleItemPosition = layoutManager.findLastVisibleItemPosition()
            val shouldScrollToUnread = lastVisibleItemPosition <= 0
            val shouldScrollToBottom = lastVisibleItemPosition == itemCount - 1

            this.messages = messages
            notifyDataSetChanged()

            if (shouldScrollToBottom) scrollToBottom()
            if (shouldScrollToUnread) scrollToFirstUnreadMessage()
        }

        fun scrollToBottom() {
            if (itemCount > 0) layoutManager.scrollToPosition(itemCount - 1)
        }

        fun scrollToFirstUnreadMessage() {
            val position = messages.indexOfFirst { !it.read }
            if (position >= 0) {
                val rect = Rect()
                binding.toolbar.getGlobalVisibleRect(rect)
                val toolbarOffset = rect.bottom
                val offset = binding.messageListView.height - toolbarOffset
                layoutManager.scrollToPositionWithOffset(position, offset)
            } else {
                scrollToBottom()
            }
        }

        fun clearUnreadCount() {
            val firstUnreadItem = messages.firstOrNull { !it.read } ?: return
            val lastVisibleItemPosition = layoutManager.findLastVisibleItemPosition()
            if (lastVisibleItemPosition != RecyclerView.NO_POSITION) {
                val lastVisibleItem = messages[lastVisibleItemPosition]
                val contactKey = lastVisibleItem.contact_key
                val timestamp = lastVisibleItem.received_time

                if (timestamp >= firstUnreadItem.received_time) {
                    model.clearUnreadCount(contactKey, timestamp)
                }
            }
        }

        override fun getItemCount(): Int = messages.size
    }
}
