# Fastboot Tool

一个运行在 Android 手机上的 Fastboot 工具，通过 USB OTG 直接识别并控制处于 fastboot 模式的设备，无需电脑。

## ✨ 功能特性

- 🔍 **设备识别** — 自动检测 USB 连接的 fastboot 设备（覆盖 Google Pixel/Nexus、华为、一加、高通、HTC、Sony、Motorola 等 30+ 种已知 VID/PID，并支持 vendor-specific class 通用识别）
- 🔄 **A/B 槽位切换** — 一键切换活动槽位（`set_active:a` / `set_active:b`），连接后自动显示当前槽位
- 🔁 **重启指令** — 支持重启到系统（`reboot`）和重启到 bootloader（`reboot-bootloader`）
- ⌨️ **自定义命令** — 可发送任意 fastboot 命令（如 `getvar:all`、`getvar:current-slot` 等）
- 📋 **操作日志** — 实时彩色日志，区分信息/成功/错误/警告/命令类型
- 📡 **热插拔监听** — USB 设备插入/拔出自动响应

## 📱 使用方法

1. 将处于 fastboot 模式的设备通过 USB 线连接到本机（需要 OTG 支持）
2. 打开 App，点击刷新按钮扫描设备
3. 点击"连接"并授予 USB 权限
4. 连接成功后即可进行槽位切换、重启等操作

## 🛠️ 构建

### 环境要求

- JDK 17+
- Android SDK（platform 35, build-tools 35.0.0）
- Gradle 9.x（已包含 Wrapper）

### 快速开始

```bash
# 一键配置构建环境（安装 JDK、Android SDK、Gradle，并处理 ARM64 环境下的 aapt2 兼容性）
chmod +x setup_android_env.sh
./setup_android_env.sh

# 构建 Debug APK
./gradlew assembleDebug
```

生成的 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`

## 📁 项目结构

```
app/src/main/java/com/java/myapplication/
├── FastbootManager.kt      # USB 通信核心：设备检测、连接、fastboot 协议
├── FastbootViewModel.kt    # 状态管理：扫描、权限、命令执行、日志
├── FastbootScreen.kt       # Jetpack Compose UI
├── MainActivity.kt         # 入口 Activity
└── ui/theme/               # Material3 主题
```

## 🔧 技术要点

- 基于 Android USB Host API（`android.hardware.usb`），通过 Bulk Transfer 实现标准 fastboot 协议
- 响应解析支持 `OKAY` / `FAIL` / `INFO` / `DATA` 四种协议前缀
- `device_filter.xml` 注册已知 fastboot 设备，支持插入时自动拉起 App
- 所有 USB I/O 在后台线程执行，UI 通过 Compose State 自动更新

## 📦 技术栈

- Kotlin + Jetpack Compose
- Material Design 3
- Gradle Version Catalog

## ⚠️ 注意事项

- 需要设备支持 USB OTG（Host 模式）
- Debug 版本使用调试签名
- 操作 fastboot 设备存在一定风险，请谨慎使用

## 📄 License

MIT
