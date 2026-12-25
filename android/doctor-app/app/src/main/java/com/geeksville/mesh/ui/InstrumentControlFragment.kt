package com.geeksville.mesh.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.google.android.material.tabs.TabLayoutMediator
import com.geeksville.mesh.R
import com.geeksville.mesh.databinding.FragmentInstrumentControlBinding // 确保 Binding 类名正确

class InstrumentControlFragment : Fragment() {

    private var _binding: FragmentInstrumentControlBinding? = null
    private val binding get() = _binding!! // 安全访问 binding

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        // 使用 View Binding 加载布局
        _binding = FragmentInstrumentControlBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 创建 ViewPager Adapter 实例
        val pagerAdapter = InstrumentPagerAdapter(this) // Pass the fragment instance
        // 将 Adapter 设置给 ViewPager2
        binding.instrumentViewPager.adapter = pagerAdapter

        // 定义标签页的标题
        val tabTitles = listOf(
            getString(R.string.tab_title_pcr),      // "核酸检测"
            getString(R.string.tab_title_protein),  // "蛋白质检测"
            getString(R.string.tab_title_ctc),      // "液体活检"
            getString(R.string.tab_title_vaginal)   // "阴道分泌物"
        )


        // 使用 TabLayoutMediator 将 TabLayout 和 ViewPager2 关联起来
        TabLayoutMediator(binding.instrumentTabLayout, binding.instrumentViewPager) { tab, position ->
            // 设置每个标签页的文本
            tab.text = tabTitles[position]
            // 设置每个标签页的图标 (可选)
        }.attach() // 必须调用 attach() 来完成关联

        // (可选) 如果你想阻止用户滑动切换页面，可以禁用滑动
        // binding.instrumentViewPager.isUserInputEnabled = false
    }

    // 在视图销毁时清理 Binding，防止内存泄漏
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

