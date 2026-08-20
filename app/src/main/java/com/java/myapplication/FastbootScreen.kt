package com.java.myapplication

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Fastboot 工具主界面
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FastbootScreen(viewModel: FastbootViewModel) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text("Fastboot 工具", fontWeight = FontWeight.Bold)
                },
                actions = {
                    IconButton(onClick = { viewModel.scanDevices() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "扫描设备")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
    ) { padding ->
        // 外层 Column 添加 verticalScroll，使整个页面可以滚动
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 连接状态卡片
            ConnectionStatusCard(viewModel)

            // 设备列表
            DeviceListCard(viewModel)

            // 槽位操作卡片
            SlotControlCard(viewModel)

            // 重启操作卡片
            RebootCard(viewModel)

            // 自定义命令
            CustomCommandCard(viewModel)

            // 日志区域（使用普通 Column 替代 LazyColumn，因为外层已经可滚动）
            LogCard(viewModel)
        }
    }
}

/**
 * 连接状态卡片
 */
@Composable
fun ConnectionStatusCard(viewModel: FastbootViewModel) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (viewModel.isConnected)
                MaterialTheme.colorScheme.primaryContainer
            else
                MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .background(
                        if (viewModel.isConnected) Color(0xFF4CAF50) else Color(0xFF9E9E9E),
                        CircleShape
                    )
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    if (viewModel.isConnected) "已连接" else "未连接",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (viewModel.isConnected) {
                    Text(
                        viewModel.connectedDevice?.deviceName ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            if (viewModel.isConnected) {
                OutlinedButton(onClick = { viewModel.disconnect() }) {
                    Text("断开")
                }
            }
        }
    }
}

/**
 * 设备列表卡片
 */
@Composable
fun DeviceListCard(viewModel: FastbootViewModel) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "检测到的 Fastboot 设备",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (viewModel.deviceList.isEmpty()) {
                Text(
                    "未发现设备。请确保设备处于 fastboot 模式并通过 USB 连接。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                viewModel.deviceList.forEach { device ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "VID: 0x${device.vendorId.toString(16).uppercase().padStart(4, '0')}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                "PID: 0x${device.productId.toString(16).uppercase().padStart(4, '0')}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Button(
                            onClick = { viewModel.requestPermissionAndConnect(device) },
                            enabled = !viewModel.isBusy
                        ) {
                            Text("连接")
                        }
                    }
                    if (device != viewModel.deviceList.last()) {
                        Divider()
                    }
                }
            }
        }
    }
}

/**
 * 槽位控制卡片
 */
@Composable
fun SlotControlCard(viewModel: FastbootViewModel) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "A/B 槽位控制",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            // 当前槽位显示
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "当前活动槽位: ",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    viewModel.currentSlot?.uppercase() ?: "未知",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 切换按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { viewModel.switchSlot("a") },
                    modifier = Modifier.weight(1f),
                    enabled = viewModel.isConnected && !viewModel.isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (viewModel.currentSlot == "a")
                            MaterialTheme.colorScheme.primary
                        else
                            MaterialTheme.colorScheme.secondary
                    )
                ) {
                    Text("切换到 Slot A")
                }
                Button(
                    onClick = { viewModel.switchSlot("b") },
                    modifier = Modifier.weight(1f),
                    enabled = viewModel.isConnected && !viewModel.isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (viewModel.currentSlot == "b")
                            MaterialTheme.colorScheme.primary
                        else
                            MaterialTheme.colorScheme.secondary
                    )
                ) {
                    Text("切换到 Slot B")
                }
            }
        }
    }
}

/**
 * 重启操作卡片
 */
@Composable
fun RebootCard(viewModel: FastbootViewModel) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "重启操作",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { viewModel.rebootDevice() },
                    modifier = Modifier.weight(1f),
                    enabled = viewModel.isConnected && !viewModel.isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFE53935)
                    )
                ) {
                    Text("重启设备")
                }
                OutlinedButton(
                    onClick = { viewModel.rebootToBootloader() },
                    modifier = Modifier.weight(1f),
                    enabled = viewModel.isConnected && !viewModel.isBusy
                ) {
                    Text("重启到 Bootloader")
                }
            }
        }
    }
}

/**
 * 自定义命令卡片
 */
@Composable
fun CustomCommandCard(viewModel: FastbootViewModel) {
    var commandInput by remember { mutableStateOf("") }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "自定义命令",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("输入 fastboot 命令，如 getvar:all") },
                    singleLine = true
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (commandInput.isNotBlank()) {
                            viewModel.executeCustomCommand(commandInput.trim())
                            commandInput = ""
                        }
                    },
                    enabled = viewModel.isConnected && !viewModel.isBusy
                ) {
                    Text("执行")
                }
            }
        }
    }
}

/**
 * 日志卡片
 * 使用普通 Column 替代 LazyColumn，避免嵌套滚动冲突
 * 日志区域不设固定高度，随内容自然展开，跟随外层滚动
 */
@Composable
fun LogCard(viewModel: FastbootViewModel) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF1E1E1E)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "操作日志",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                IconButton(onClick = { viewModel.clearLog() }) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "清除日志",
                        tint = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 使用普通 Column，日志随内容展开，外层页面可滚动查看
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                viewModel.logMessages.forEach { entry ->
                    Row {
                        Text(
                            "[${entry.timestamp}]",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = Color(0xFF888888)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            entry.message,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = when (entry.type) {
                                FastbootViewModel.LogType.INFO -> Color(0xFFBBDEFB)
                                FastbootViewModel.LogType.SUCCESS -> Color(0xFFA5D6A7)
                                FastbootViewModel.LogType.ERROR -> Color(0xFFEF9A9A)
                                FastbootViewModel.LogType.WARNING -> Color(0xFFFFE082)
                                FastbootViewModel.LogType.COMMAND -> Color(0xFFCE93D8)
                            }
                        )
                    }
                }
            }
        }
    }
}