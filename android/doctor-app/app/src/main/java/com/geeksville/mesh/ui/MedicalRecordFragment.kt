package com.geeksville.mesh.ui

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.LayoutInflater // 新增导入
import android.view.View          // 新增导入
import android.view.ViewGroup     // 新增导入
import androidx.fragment.app.Fragment
import com.geeksville.mesh.R

class MedicalRecordFragment : Fragment() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 可以在这里处理 Fragment 的 arguments 或进行其他非视图初始化
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // 使用 inflater 加载 Fragment 的布局文件
        // 建议将 R.layout.activity_medical_record 重命名为 R.layout.fragment_medical_record
        val view = inflater.inflate(R.layout.activity_medical_record, container, false)
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 设置屏幕方向 (通过宿主 Activity)
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        // 或者 requireActivity().requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE

        // "// 这里可以添加界面元素的点击事件等逻辑"
        // "// 但根据要求不需要实现功能，所以保持为空"
        // 你的 UI 元素初始化和事件监听器应该放在这里
    }

    // 可选: 如果需要，重写 onDestroyView 来释放视图资源
    // override fun onDestroyView() {
    //     super.onDestroyView()
    // }
}