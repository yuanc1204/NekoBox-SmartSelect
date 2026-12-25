# NekoBox Auto 1.4.3

[下载 1.4.3 APK（arm64-v8a）](https://github.com/yuanc1204/NekoBoxForAndroid-AutoDetect/releases/download/v1.4.3/NekoBox-1.4.3-AutoDetect-arm64-v8a.apk) · [查看发布说明](https://github.com/yuanc1204/NekoBoxForAndroid-AutoDetect/releases/tag/v1.4.3)

基于 [MatsuriDayo/NekoBoxForAndroid](https://github.com/MatsuriDayo/NekoBoxForAndroid) v1.4.2 的个人定制版。包名为 `moe.nb4a.autodetect`，可与官方版共存。

## 手动选择需要代理的应用

1. 打开 **设置 → 路由设置 → 分应用代理**，选择代理或绕过模式。
2. 点击 **自动选择需要代理的应用** 并确认。每次都会重新读取已安装应用，并用本次结果替换原有勾选。搜索条件和系统应用的显示开关只影响列表显示。
3. 检查结果，手动补选或取消个别应用。如果 VPN 正在运行，返回主界面后点击 **应用**，或重新连接 VPN。

代理模式会勾选需要代理的应用，绕过模式会勾选其余应用。共用同一 UID 的应用统一处理。

匹配依据包括[内置名单](app/src/main/assets/proxy_packagename.txt)、包名前缀和安装来源，涵盖 Google Play、Google 服务、Grok、ChatGPT 和 Claude 等。未命中明确规则且来自 Google Play 的普通应用按海外应用处理，部分国内应用可能需要手动调整。通过 APK 安装且未命中名单或包名前缀的应用可能需要手动补选。

安装、更新或卸载应用时不会自动修改分应用名单，也不会发出询问通知。安装新应用后可再次点击按钮。

## 安装与升级

本次发布的显示版本为 **1.4.3**，内部版本号高于 1.4.6 测试版，支持同签名覆盖安装。若应用列表为空，请到系统设置中允许读取应用列表。

## 从官方原版导入数据

1. 打开官方原版 **NekoBox**，打开 **左侧菜单**，进入 **「工具」→「备份」**。
2. 勾选 **分组和配置**、**路由规则**、**设置**，点击导出，将生成的 `.json` 备份文件保存到手机本地。
3. 直接安装本定制版 **NekoBox Auto**（与官方版共存，**无需卸载官方版**）。
4. 打开 **NekoBox Auto**，打开 **左侧菜单**，进入 **「工具」→「备份」**，点击 **导入**，选择刚才导出的 `.json` 文件即可恢复全部节点、路由规则和分应用设置。
5. （可选）进入 **设置 → 路由设置 → 分应用代理** 检查导入后的列表。

> 注意：Android 系统同一时间只能启用一个 VPN 连接，切换使用时请先断开另一个。

## 上游项目与许可

* 上游仓库：[MatsuriDayo/NekoBoxForAndroid](https://github.com/MatsuriDayo/NekoBoxForAndroid)（v1.4.2）
* 许可证：GPL-3.0（详见 [LICENSE](LICENSE)）
