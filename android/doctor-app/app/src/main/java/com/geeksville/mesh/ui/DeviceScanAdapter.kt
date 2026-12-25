package com.geeksville.mesh.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.geeksville.mesh.R
import com.geeksville.mesh.databinding.ListItemDeviceScanBinding

class DeviceScanAdapter(
    private val onConnectClick: (DiscoveredDevice) -> Unit
) : ListAdapter<DiscoveredDevice, DeviceScanAdapter.DeviceViewHolder>(DeviceDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DeviceViewHolder {
        val binding = ListItemDeviceScanBinding.inflate(
            LayoutInflater.from(parent.context), parent, false)
        return DeviceViewHolder(binding, onConnectClick)
    }

    override fun onBindViewHolder(holder: DeviceViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class DeviceViewHolder(
        private val binding: ListItemDeviceScanBinding,
        private val onConnectClick: (DiscoveredDevice) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(device: DiscoveredDevice) {
            binding.tvDeviceName.text = device.name
            binding.tvDeviceIp.text = device.ipAddress

            val context = binding.root.context
            when (device.status) {
                DeviceStatus.DISCONNECTED -> {
                    binding.btnConnectDevice.text = "连接"
                    binding.btnConnectDevice.isEnabled = true
                    binding.btnConnectDevice.setTextColor(ContextCompat.getColor(context, R.color.design_default_color_primary))
                }
                DeviceStatus.CONNECTING -> {
                    binding.btnConnectDevice.text = "连接中..."
                    binding.btnConnectDevice.isEnabled = false
                }
                DeviceStatus.CONNECTED -> {
                    binding.btnConnectDevice.text = "断开"
                    binding.btnConnectDevice.isEnabled = true
                    binding.btnConnectDevice.setTextColor(ContextCompat.getColor(context, R.color.design_default_color_error))
                }
            }

            binding.btnConnectDevice.setOnClickListener { onConnectClick(device) }
        }
    }

    class DeviceDiffCallback : DiffUtil.ItemCallback<DiscoveredDevice>() {
        override fun areItemsTheSame(oldItem: DiscoveredDevice, newItem: DiscoveredDevice): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: DiscoveredDevice, newItem: DiscoveredDevice): Boolean = oldItem == newItem
    }
}