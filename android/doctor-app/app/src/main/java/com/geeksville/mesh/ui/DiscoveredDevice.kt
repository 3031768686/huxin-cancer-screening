package com.geeksville.mesh.ui

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/**
 * 定义设备连接状态的枚举，用于UI显示
 */
enum class DeviceStatus {
    DISCONNECTED, // 未连接
    CONNECTING,   // 连接中
    CONNECTED     // 已连接
}

/**
 * 代表一个被发现的设备的数据模型。
 * 实现 Parcelable 接口，以便通过 Navigation Component 的 Safe Args 传递。
 */
@Parcelize
data class DiscoveredDevice(
    val id: String, // 设备的唯一标识符，例如 MAC 地址或服务名
    val name: String, // 设备名称，例如 "树莓派-PCR-01"
    val ipAddress: String, // 设备的 IP 地址
    val port: Int, // 设备的端口号
    var status: DeviceStatus = DeviceStatus.DISCONNECTED // 当前与此设备的连接状态
) : Parcelable