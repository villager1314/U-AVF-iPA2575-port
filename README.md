# U-AVF iPA2575 / Android 16 排障记录

测试设备为 iPA2575，Android 16（API 36）。以下是本分支实际遇到的问题、处理方式和验证结果。

| 问题 | 处理与验证 |
| --- | --- |
| 兼容性报告触发 `Files.writeString()` 的 `NoSuchMethodError` | 改用设备运行库支持的文件写入方式。对可能不可用的 AVF `setOsName()` 和 `inputDevices` 加了兼容处理。 |
| Windows VM 创建时反射找不到 `rawConfig()`，旧诊断又无法打开双向串口 | 真机日志确认 ART 拒绝访问隐藏接口。测试时通过 ADB 将 `hidden_api_policy` 临时设为 `1`。启用 VM 串口输入后，独立探针成功回传了 4096 字节，内容完全一致。此结果依赖测试设备的系统设置。 |
| Windows 自动安装或已安装系统启动时停在 UEFI | 原 V24 wrapper 未能完成该设备的 PCI 枚举。P5 wrapper 在匹配设备树布局时修正低地址 MMIO 窗口的类型标记。自动安装换用 P5 后进入 WinPE。test14 为已安装系统增加 V24/P5 选择，实测 P5 可进入 Windows 首次配置。 |
| 再次自动安装时报 `Windows install approval could not be updated (8)` | 旧的 `INSTALL.OK` 残留导致重复创建失败。恢复先清理旧授权、再写入本轮授权的顺序，随后自动安装成功进入镜像展开阶段。 |
| DISM 镜像展开长时间停在 72% | 首轮磁盘长时间无新写入，提取的 `uavf-apply.log` 没有错误码，也没有找到退出标记。另一次使用 `Windows11_Client_arm64_zh-cn_26300_9457.iso` 在新盘完成安装。首次停滞的根因仍未确定。 |
| Windows 完成 OOBE 附近断流，之后无法重连 `vsock 4055` | Windows 事件日志记录显示服务启动失败（事件 7000、错误 2）。在测试盘上离线修改 `UAVFWindowsDisplay` 的 `ImagePath` 为带引号的 `"%SystemRoot%\System32\uavf-display-broker.exe" --display-service`，并修复 NTFS 状态，重新用 P5 启动后恢复画面。两项改动在同一轮完成，尚未分离验证。这次离线修复未包含在 test14 APK 中。 |
| Ubuntu 工作区停在「正在启动 UEFI」 | 串口显示 PCI 主桥发现失败，UEFI 未枚举到块设备。准备了将工作区 wrapper 从 V24 换成 P5 的 test15 测试补丁，等待真机验证。 |
