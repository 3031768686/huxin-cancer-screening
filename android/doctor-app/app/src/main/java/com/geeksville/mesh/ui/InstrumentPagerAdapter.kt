package com.geeksville.mesh.ui


import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter

// 这个 Adapter 负责为 ViewPager2 提供每个标签页对应的 Fragment
class InstrumentPagerAdapter(fragment: Fragment) : FragmentStateAdapter(fragment) { // Use Fragment lifecycle

    // 定义标签页的数量
    override fun getItemCount(): Int = 4 // 总共 4 个标签页

    // 根据位置创建对应的 Fragment 实例
    override fun createFragment(position: Int): Fragment {
        return when (position) {
            0 -> PcrControlFragment()       // 第一个标签页显示 PCR Fragment
            1 -> ProteinControlFragment() // 第二个标签页显示 Protein Fragment
            2 -> CtcControlFragment()      // 第三个标签页显示 CTC Fragment
            3 -> VaginalControlFragment()  // 第四个标签页显示 Vaginal Fragment
            else -> throw IllegalStateException("Invalid position: $position") // 处理无效位置
        }
    }
}