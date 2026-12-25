# NekoBox for Android

[![API](https://img.shields.io/badge/API-21%2B-brightgreen.svg?style=flat)](https://android-arsenal.com/api?level=21)
[![Releases](https://img.shields.io/github/v/release/MatsuriDayo/NekoBoxForAndroid)](https://github.com/MatsuriDayo/NekoBoxForAndroid/releases)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-orange.svg)](https://www.gnu.org/licenses/gpl-3.0)

sing-box / universal proxy toolchain for Android.

一款使用 sing-box 的 Android 通用代理软件.

## 定制版说明（NekoBox Auto）

本分支基于 **NekoBoxForAndroid v1.4.2** 定制构建，重点优化了分应用代理的自动识别与新装应用提醒：

* **独立包名可共存**：包名为 `moe.nb4a.autodetect`，桌面名称为 **NekoBox Auto**，可与官方原版（`moe.nb4a`）**同时安装、无需卸载原版**，方便直接对比体验。
  > 注意：Android 系统同一时间只能启用一个 VPN 连接，切换使用时请先断开另一个。
* **新增功能**：
  * 扩充内置海外应用清单（补齐 `com.anthropic.claude` / Claude、Gemini、Perplexity、Poe、Notion、Obsidian、Bluesky、Signal 等）。
  * **新应用自动检测**：综合海外/国内应用名单、APK 国内 SDK 特征及安装来源（Google Play / 国内应用商店）自动识别新安装应用；自动跳过无联网权限应用、无桌面图标的系统后台组件更新和常规应用覆盖升级。
  * **通知确认与可撤销**：默认弹出通知提供 **「同意加入」 / 「自动(不再问)」 / 「不再询问」** 三个操作；也可在 **设置 → 路由设置 → 新应用自动检测** 中随时切换为 **通知询问（默认） / 自动应用（不再询问） / 关闭**。

### 从官方原版导入数据

1. 打开官方原版 **NekoBox**，点击左上角菜单进入 **「工具」→「备份」**。
2. 勾选 **分组和配置**、**路由规则**、**设置**，点击导出，将生成的 `.json` 备份文件保存到手机本地。
3. 直接安装本定制版 **NekoBox Auto**（与官方版共存，**无需卸载官方版**）。
4. 打开 **NekoBox Auto**，进入 **「工具」→「备份」**，点击 **导入**，选择刚才导出的 `.json` 文件即可恢复全部节点、路由规则和分应用设置。
5. （可选）进入 **设置 → 路由设置 → 分应用代理** 检查导入后的列表，或在 **「新应用自动检测」** 中按需调整模式。

### 小米（MIUI / 澎湃 OS）建议设置

* **通知管理**：允许 **NekoBox Auto** 发送通知，并为「新应用分流检测」渠道开启悬浮通知。
* **权限管理**：开启 **获取应用列表** 权限（保证分应用代理与新应用检测正常读取已安装应用）。
* **省电策略**：设为 **无限制**，并在多任务界面给应用 **加锁**，避免系统反复杀后台重启反而增加耗电。

## 下载 / Downloads

[![GitHub All Releases](https://img.shields.io/github/downloads/Matsuridayo/NekoBoxForAndroid/total?label=downloads-total&logo=github&style=flat-square)](https://github.com/Matsuridayo/NekoBoxForAndroid/releases)

[GitHub Releases 下载](https://github.com/Matsuridayo/NekoBoxForAndroid/releases)

**Google Play 版本自 2024 年 5 月起已被第三方控制，为非开源版本，请不要下载。**

**The Google Play version has been controlled by a third party since May 2024 and is a non-open
source version. Please do not download it.**

## 更新日志 & Telegram 发布频道 / Changelog & Telegram Channel

https://t.me/Matsuridayo

## 项目主页 & 文档 / Homepage & Documents

https://matsuridayo.github.io

## 支持的代理协议 / Supported Proxy Protocols

* SOCKS (4/4a/5)
* HTTP(S)
* SSH
* Shadowsocks
* VMess
* Trojan
* VLESS
* AnyTLS
* ShadowTLS
* TUIC
* Hysteria 1/2
* WireGuard
* Trojan-Go (trojan-go-plugin)
* NaïveProxy (naive-plugin)
* Mieru (mieru-plugin)

请到[这里](https://matsuridayo.github.io/nb4a-plugin/)下载插件以获得完整的代理支持.

Please visit [here](https://matsuridayo.github.io/nb4a-plugin/) to download plugins for full proxy
supports.

## 支持的订阅格式 / Supported Subscription Format

* 一些广泛使用的格式 (如 Shadowsocks, ClashMeta 和 v2rayN)
* sing-box 出站

仅支持解析出站，即节点。分流规则等信息会被忽略。

* Some widely used formats (like Shadowsocks, ClashMeta and v2rayN)
* sing-box outbound

Only resolving outbound, i.e. nodes, is supported. Information such as diversion rules are ignored.

## 捐助 / Donate

<details>

如果这个项目对您有帮助, 可以通过捐赠的方式帮助我们维持这个项目.

捐赠满等额 50 USD 可以在「[捐赠榜](https://mtrdnt.pages.dev/donation_list)」显示头像, 如果您未被添加到这里,
欢迎联系我们补充.

Donations of 50 USD or more can display your avatar on
the [Donation List](https://mtrdnt.pages.dev/donation_list). If you are not added here, please
contact us to add it.

USDT TRC20

`TRhnA7SXE5Sap5gSG3ijxRmdYFiD4KRhPs`

XMR

`49bwESYQjoRL3xmvTcjZKHEKaiGywjLYVQJMUv79bXonGiyDCs8AzE3KiGW2ytTybBCpWJUvov8SjZZEGg66a4e59GXa6k5`

</details>

## Credits

Core:

- [SagerNet/sing-box](https://github.com/SagerNet/sing-box)

Android GUI:

- [shadowsocks/shadowsocks-android](https://github.com/shadowsocks/shadowsocks-android)
- [SagerNet/SagerNet](https://github.com/SagerNet/SagerNet)

Web Dashboard:

- [Yacd-meta](https://github.com/MetaCubeX/Yacd-meta)
