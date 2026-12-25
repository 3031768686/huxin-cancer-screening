package com.geeksville.mesh.ui

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.LayoutInflater // 新增导入
import android.view.View          // 新增导入
import android.view.ViewGroup     // 新增导入
import androidx.fragment.app.Fragment
import com.geeksville.mesh.R

// 1. 建议将类名从 "DiagnosisActivity" 修改为 "DiagnosisFragment" 以符合其功能
class DiagnosisFragment : Fragment() { // 通常命名为 XxxFragment

    // onCreate 方法在 Fragment 中通常用于初始化非视图相关的成员变量，
    // 或者处理通过 arguments 传递过来的数据。
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 可以在这里获取 Fragment 的 arguments (如果设置了的话)
        // arguments?.let { /* ... */ }
    }

    // 2. Fragment 通过 onCreateView 方法来创建和返回其视图层次结构
    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // 使用 inflater 来加载你的布局文件
        // R.layout.activity_diagnosis 这个布局文件名可能也需要更新为 R.layout.fragment_diagnosis
        val view = inflater.inflate(R.layout.activity_diagnosis, container, false)
        return view
    }

    // 3. onViewCreated 方法在 onCreateView 返回视图后被调用
    // 这是进行视图初始化 (findViewById, 设置监听器等) 和其他逻辑处理的推荐位置
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 4. 设置屏幕方向: Fragment 需要通过其宿主 Activity 来设置
        // 注意：通常屏幕方向在 Activity 的 Manifest 文件中声明，或者在 Activity 的 onCreate 中设置。
        // 如果确实需要 Fragment 来控制，可以这样做：
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        // 或者，如果你确定 Fragment 已经附加到 Activity，可以使用 requireActivity()
        // requireActivity().requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE


        // "// 这里可以添加界面元素的点击事件等逻辑"
        // "// 但根据要求不需要实现功能，所以保持为空"
        // 例如:
        // val myButton = view.findViewById<Button>(R.id.my_button_id)
        // myButton.setOnClickListener { /* 处理点击事件 */ }
    }

    // 如果你需要在Fragment销毁时释放资源，可以重写 onDestroyView
    override fun onDestroyView() {
        super.onDestroyView()
        // 释放与视图相关的资源，比如取消监听器，清除引用等
    }
}