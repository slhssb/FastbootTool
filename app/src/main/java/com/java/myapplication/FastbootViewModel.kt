package com.java.myapplication

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

/**
 * Fastboot 工具 App 的 ViewModel
 * 管理设备扫描、连接状态、命令执行和日志
 */
class FastbootViewModel(private val context: Context) : ViewModel() {

    companion object {
        const val ACTION_USB_PERMISSION = "com.java.myapplication.USB_PERMISSION"
        const val ACTION_USB_ATTACHED = "android.hardware.usb.action.USB_DEVICE_ATTACHED"
        const val ACTION_USB_DETACHED = "android.hardware.usb.action.USB_DEVICE_DETACHED"
    }

    // 设备列表
    var deviceList by mutableStateOf<List<UsbDevice>>(emptyList())
        private set

    // 当前连接的设备
    var connectedDevice by mutableStateOf<UsbDevice?>(null)
        private set

    // 连接状态
    var isConnected by mutableStateOf(false)
        private set

    // 当前槽位信息
    var currentSlot by mutableStateOf<String?>(null)
        private set

    // 设备信息（getvar 结果）
    var deviceInfo by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    // 日志列表
    val logMessages = mutableStateListOf<LogEntry>()

    // 是否正在执行命令
    var isBusy by mutableStateOf(false)
        private set

    // USB权限请求状态
    var pendingPermissionDevice by mutableStateOf<UsbDevice?>(null)
        private set

    private val fastbootManager = FastbootManager(context)

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_USB_ATTACHED -> {
                    addLog("USB 设备已连接", LogType.INFO)
                    scanDevices()
                }
                ACTION_USB_DETACHED -> {
                    addLog("USB 设备已断开", LogType.INFO)
                    handleDeviceDisconnected()
                }
                ACTION_USB_PERMISSION -> {
                    val granted = intent.getBooleanExtra(
                        UsbManager.EXTRA_PERMISSION_GRANTED, false
                    )
                    val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                    }
                    if (granted && device != null) {
                        addLog("已获得 USB 权限: ${device.deviceName}", LogType.SUCCESS)
                        connectToDevice(device)
                    } else {
                        addLog("USB 权限被拒绝", LogType.ERROR)
                    }
                    pendingPermissionDevice = null
                }
            }
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_ATTACHED)
            addAction(ACTION_USB_DETACHED)
            addAction(ACTION_USB_PERMISSION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(usbReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(usbReceiver, filter)
        }
        scanDevices()
    }

    /**
     * 扫描 fastboot 设备
     */
    fun scanDevices() {
        deviceList = fastbootManager.findFastbootDevices()
        if (deviceList.isEmpty()) {
            addLog("未检测到 fastboot 设备", LogType.WARNING)
        } else {
            deviceList.forEach { device ->
                addLog(
                    "发现设备: VID=0x${device.vendorId.toString(16).uppercase()}, " +
                    "PID=0x${device.productId.toString(16).uppercase()} [${device.deviceName}]",
                    LogType.INFO
                )
            }
        }
    }

    /**
     * 请求 USB 权限并连接
     */
    fun requestPermissionAndConnect(device: UsbDevice) {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        if (usbManager.hasPermission(device)) {
            connectToDevice(device)
        } else {
            pendingPermissionDevice = device
            val permissionIntent = PendingIntent.getBroadcast(
                context, 0,
                Intent(ACTION_USB_PERMISSION),
                PendingIntent.FLAG_IMMUTABLE
            )
            usbManager.requestPermission(device, permissionIntent)
            addLog("正在请求 USB 权限...", LogType.INFO)
        }
    }

    /**
     * 连接到设备
     */
    private fun connectToDevice(device: UsbDevice) {
        isBusy = true
        Thread {
            try {
                if (fastbootManager.connect(device)) {
                    connectedDevice = device
                    isConnected = true
                    addLog("✅ 已连接到设备: ${device.deviceName}", LogType.SUCCESS)
                    // 连接后自动获取当前槽位
                    fetchCurrentSlot()
                } else {
                    addLog("❌ 连接失败", LogType.ERROR)
                }
            } catch (e: Exception) {
                addLog("❌ 连接异常: ${e.message}", LogType.ERROR)
            } finally {
                isBusy = false
            }
        }.start()
    }

    /**
     * 断开连接
     */
    fun disconnect() {
        fastbootManager.disconnect()
        isConnected = false
        connectedDevice = null
        currentSlot = null
        deviceInfo = emptyMap()
        addLog("已断开连接", LogType.INFO)
    }

    /**
     * 获取当前活动槽位
     */
    fun fetchCurrentSlot() {
        executeCommand("获取当前槽位") {
            val result = fastbootManager.getCurrentSlot()
            if (result.success) {
                currentSlot = result.message
                addLog("当前活动槽位: ${result.message}", LogType.SUCCESS)
            } else {
                addLog("获取槽位失败: ${result.message}", LogType.ERROR)
            }
            result
        }
    }

    /**
     * 获取设备信息 (getvar:all)
     */
    fun fetchDeviceInfo() {
        executeCommand("获取设备信息") {
            val result = fastbootManager.getAllVars()
            if (result.success) {
                // 解析 getvar:all 的响应
                val infoMap = mutableMapOf<String, String>()
                val lines = result.message.split("\n")
                for (line in lines) {
                    val trimmed = line.trim()
                    if (trimmed.contains(":")) {
                        val key = trimmed.substringBefore(":").trim()
                        val value = trimmed.substringAfter(":").trim()
                        if (key.isNotEmpty() && value.isNotEmpty()) {
                            infoMap[key] = value
                        }
                    }
                }
                deviceInfo = infoMap
                addLog("已获取 ${infoMap.size} 项设备信息", LogType.SUCCESS)
            } else {
                addLog("获取设备信息失败: ${result.message}", LogType.ERROR)
            }
            result
        }
    }

    /**
     * 切换槽位
     */
    fun switchSlot(slot: String) {
        executeCommand("切换槽位到 $slot") {
            val result = fastbootManager.setActiveSlot(slot)
            if (result.success) {
                currentSlot = slot
                addLog("✅ 槽位已切换到: $slot", LogType.SUCCESS)
            } else {
                addLog("❌ 槽位切换失败: ${result.message}", LogType.ERROR)
            }
            result
        }
    }

    /**
     * 重启设备
     */
    fun rebootDevice() {
        executeCommand("重启设备") {
            val result = fastbootManager.reboot()
            if (result.success) {
                addLog("✅ 重启命令已发送", LogType.SUCCESS)
                // 设备即将断开
                handleDeviceDisconnected()
            } else {
                addLog("❌ 重启失败: ${result.message}", LogType.ERROR)
            }
            result
        }
    }

    /**
     * 重启到 bootloader
     */
    fun rebootToBootloader() {
        executeCommand("重启到 Bootloader") {
            val result = fastbootManager.rebootBootloader()
            if (result.success) {
                addLog("✅ 重启到 Bootloader 命令已发送", LogType.SUCCESS)
            } else {
                addLog("❌ 重启到 Bootloader 失败: ${result.message}", LogType.ERROR)
            }
            result
        }
    }

    /**
     * 执行自定义命令
     */
    fun executeCustomCommand(command: String) {
        executeCommand("自定义命令: $command") {
            val result = fastbootManager.sendCommand(command)
            if (result.success) {
                addLog("响应: ${result.message}", LogType.SUCCESS)
            } else {
                addLog("失败: ${result.message}", LogType.ERROR)
            }
            result
        }
    }

    /**
     * 通用命令执行包装（在后台线程执行）
     */
    private fun executeCommand(
        description: String,
        block: () -> FastbootManager.CommandResult
    ) {
        if (!isConnected) {
            addLog("请先连接设备", LogType.WARNING)
            return
        }
        isBusy = true
        addLog("▶ 执行: $description", LogType.COMMAND)
        Thread {
            try {
                block()
            } catch (e: Exception) {
                addLog("❌ 异常: ${e.message}", LogType.ERROR)
            } finally {
                isBusy = false
            }
        }.start()
    }

    /**
     * 处理设备断开
     */
    private fun handleDeviceDisconnected() {
        if (isConnected) {
            fastbootManager.disconnect()
            isConnected = false
            connectedDevice = null
            currentSlot = null
            addLog("设备已断开", LogType.INFO)
        }
    }

    /**
     * 添加日志
     */
    private fun addLog(message: String, type: LogType) {
        val timestamp = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
            .format(java.util.Date())
        logMessages.add(0, LogEntry(timestamp, message, type))
        // 限制日志数量
        if (logMessages.size > 200) {
            logMessages.removeAt(logMessages.size - 1)
        }
    }

    /**
     * 清除日志
     */
    fun clearLog() {
        logMessages.clear()
    }

    override fun onCleared() {
        super.onCleared()
        try {
            context.unregisterReceiver(usbReceiver)
        } catch (_: Exception) {}
        fastbootManager.disconnect()
    }

    /**
     * 日志条目
     */
    data class LogEntry(
        val timestamp: String,
        val message: String,
        val type: LogType
    )

    enum class LogType {
        INFO, SUCCESS, ERROR, WARNING, COMMAND
    }

    /**
     * ViewModel 工厂
     */
    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FastbootViewModel(context.applicationContext) as T
        }
    }
}
