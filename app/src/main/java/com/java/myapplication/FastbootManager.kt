package com.java.myapplication

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbManager
import java.nio.charset.StandardCharsets

/**
 * Fastboot USB 通信管理器
 * 负责检测 fastboot 设备、建立连接、发送 fastboot 协议命令
 */
class FastbootManager(private val context: Context) {

    companion object {
        /** 已知的 fastboot 设备 VID/PID 列表 */
        val KNOWN_FASTBOOT_DEVICES = listOf(
            Pair(0x18d1, 0x4ee0), // Google Nexus/Pixel fastboot
            Pair(0x18d1, 0x4ee2), // Google fastboot (unlocked)
            Pair(0x18d1, 0x4ee4), // Google fastboot
            Pair(0x18d1, 0x4ee6), // Google fastboot
            Pair(0x18d1, 0x4ee8), // Google fastboot
            Pair(0x18d1, 0x4eea), // Google fastboot
            Pair(0x18d1, 0x4eec), // Google fastboot
            Pair(0x18d1, 0x4eee), // Google fastboot
            Pair(0x18d1, 0xd00d), // Google fastboot (Pixel)
            Pair(0x18d1, 0x2d00), // Google fastboot
            Pair(0x0bb4, 0x0fff), // HTC fastboot
            Pair(0x12d1, 0x107e), // Huawei fastboot
            Pair(0x12d1, 0x1057), // Huawei fastboot
            Pair(0x0fce, 0x0dde), // Sony fastboot
            Pair(0x0fce, 0x0dfe), // Sony fastboot
            Pair(0x0489, 0xc001), // LG fastboot
            Pair(0x1004, 0x61a6), // LG fastboot
            Pair(0x22b8, 0x2e80), // Motorola fastboot
            Pair(0x22b8, 0x2e82), // Motorola fastboot
            Pair(0x0955, 0x701a), // NVIDIA fastboot
            Pair(0x0955, 0xb400), // NVIDIA fastboot
            Pair(0x17ef, 0x7520), // Lenovo fastboot
            Pair(0x0409, 0x0240), // NEC fastboot
            Pair(0x054c, 0x0568), // Sony fastboot
            Pair(0x2916, 0x9025), // Yulong fastboot
            Pair(0x0b05, 0x4d00), // Asus fastboot
            Pair(0x1949, 0x0006), // Amazon fastboot
            Pair(0x2a70, 0x9006), // OnePlus fastboot
            Pair(0x2a70, 0xf003), // OnePlus fastboot
            Pair(0x05c6, 0x9006), // Qualcomm fastboot
            Pair(0x05c6, 0x9008), // Qualcomm fastboot
        )

        private const val USB_CLASS_VENDOR_SPEC = 0xFF
        private const val TIMEOUT = 5000
        private const val BUFFER_SIZE = 512
    }

    private var usbConnection: UsbDeviceConnection? = null
    private var bulkOutEndpoint: UsbEndpoint? = null
    private var bulkInEndpoint: UsbEndpoint? = null
    private var connectedDevice: UsbDevice? = null

    /**
     * 扫描所有已连接的 fastboot 设备
     */
    fun findFastbootDevices(): List<UsbDevice> {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        return usbManager.deviceList.values.filter { isFastbootDevice(it) }
    }

    /**
     * 判断设备是否为 fastboot 设备
     */
    private fun isFastbootDevice(device: UsbDevice): Boolean {
        // 方式1：通过已知 VID/PID 匹配
        if (KNOWN_FASTBOOT_DEVICES.any {
                it.first == device.vendorId && it.second == device.productId
            }) {
            return true
        }
        // 方式2：通过接口类判断（vendor specific class + bulk endpoints）
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            if (intf.interfaceClass == USB_CLASS_VENDOR_SPEC) {
                for (j in 0 until intf.endpointCount) {
                    val ep = intf.getEndpoint(j)
                    if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                        return true
                    }
                }
            }
        }
        return false
    }

    /**
     * 连接到指定的 fastboot 设备
     * @return true 表示连接成功
     */
    fun connect(device: UsbDevice): Boolean {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager

        // 检查权限
        if (!usbManager.hasPermission(device)) {
            return false
        }

        val connection = usbManager.openDevice(device) ?: return false

        // 查找带有 bulk 端点的接口
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            var outEp: UsbEndpoint? = null
            var inEp: UsbEndpoint? = null

            for (j in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(j)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.direction == UsbConstants.USB_DIR_OUT) {
                        outEp = ep
                    } else if (ep.direction == UsbConstants.USB_DIR_IN) {
                        inEp = ep
                    }
                }
            }

            if (outEp != null && inEp != null) {
                if (connection.claimInterface(intf, true)) {
                    usbConnection = connection
                    bulkOutEndpoint = outEp
                    bulkInEndpoint = inEp
                    connectedDevice = device
                    return true
                }
            }
        }

        connection.close()
        return false
    }

    /**
     * 断开连接
     */
    fun disconnect() {
        usbConnection?.close()
        usbConnection = null
        bulkOutEndpoint = null
        bulkInEndpoint = null
        connectedDevice = null
    }

    fun isConnected(): Boolean = usbConnection != null

    fun getConnectedDevice(): UsbDevice? = connectedDevice

    /**
     * 发送 fastboot 命令并返回原始响应
     */
    fun sendCommand(command: String): CommandResult {
        val conn = usbConnection ?: return CommandResult(false, "未连接到设备")
        val outEp = bulkOutEndpoint ?: return CommandResult(false, "无输出端点")
        val inEp = bulkInEndpoint ?: return CommandResult(false, "无输入端点")

        // 发送命令
        val cmdBytes = command.toByteArray(StandardCharsets.UTF_8)
        val sent = conn.bulkTransfer(outEp, cmdBytes, cmdBytes.size, TIMEOUT)
        if (sent < 0) {
            return CommandResult(false, "发送命令失败")
        }

        // 读取响应（可能需要读取多次）
        val responseBuilder = StringBuilder()
        val buffer = ByteArray(BUFFER_SIZE)

        // 第一次读取
        val received = conn.bulkTransfer(inEp, buffer, buffer.size, TIMEOUT)
        if (received < 0) {
            return CommandResult(false, "读取响应超时或失败")
        }
        responseBuilder.append(String(buffer, 0, received, StandardCharsets.UTF_8))

        // 检查是否需要继续读取（INFO 消息可能有多条）
        var currentResponse = responseBuilder.toString()
        while (currentResponse.startsWith("INFO") && currentResponse.length < 4) {
            val moreReceived = conn.bulkTransfer(inEp, buffer, buffer.size, 1000)
            if (moreReceived > 0) {
                responseBuilder.append(String(buffer, 0, moreReceived, StandardCharsets.UTF_8))
                currentResponse = responseBuilder.toString()
            } else {
                break
            }
        }

        return parseFastbootResponse(responseBuilder.toString())
    }

    /**
     * 解析 fastboot 协议响应
     */
    private fun parseFastbootResponse(raw: String): CommandResult {
        return when {
            raw.startsWith("OKAY") -> {
                val data = raw.substring(4).trim()
                CommandResult(true, data.ifEmpty { "OK" })
            }
            raw.startsWith("FAIL") -> {
                val error = raw.substring(4).trim()
                CommandResult(false, "FAIL: ${error.ifEmpty { "未知错误" }}")
            }
            raw.startsWith("INFO") -> {
                val info = raw.substring(4).trim()
                CommandResult(true, "INFO: $info")
            }
            raw.startsWith("DATA") -> {
                val data = raw.substring(4).trim()
                CommandResult(true, "DATA: $data")
            }
            else -> CommandResult(true, raw)
        }
    }

    /**
     * 获取 getvar 值
     */
    fun getvar(name: String): CommandResult {
        return sendCommand("getvar:$name")
    }

    /**
     * 获取当前活动槽位
     */
    fun getCurrentSlot(): CommandResult {
        return sendCommand("getvar:current-slot")
    }

    /**
     * 获取所有变量
     */
    fun getAllVars(): CommandResult {
        return sendCommand("getvar:all")
    }

    /**
     * 切换活动槽位
     * @param slot "a" 或 "b"
     */
    fun setActiveSlot(slot: String): CommandResult {
        return sendCommand("set_active:$slot")
    }

    /**
     * 重启设备
     */
    fun reboot(): CommandResult {
        return sendCommand("reboot")
    }

    /**
     * 重启到 bootloader
     */
    fun rebootBootloader(): CommandResult {
        return sendCommand("reboot-bootloader")
    }

    /**
     * 数据类：命令执行结果
     */
    data class CommandResult(
        val success: Boolean,
        val message: String
    )
}
