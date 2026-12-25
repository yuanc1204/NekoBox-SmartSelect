# NekoBox-SmartSelect

[下载 1.4.3 APK（arm64-v8a）](https://github.com/yuanc1204/NekoBox-SmartSelect/releases/download/v1.4.3/NekoBox-1.4.3-AutoDetect-arm64-v8a.apk) · [查看发布说明](https://github.com/yuanc1204/NekoBox-SmartSelect/releases/tag/v1.4.3)

基于 [MatsuriDayo/NekoBoxForAndroid](https://github.com/MatsuriDayo/NekoBoxForAndroid) v1.4.2 的个人定制版，支持在分应用代理中一键勾选需要代理的应用。安装后桌面名称为 **NekoBox Auto**，包名为 `moe.nb4a.autodetect`，可与官方版共存。

## 新增的自动勾选规则

相比上游 v1.4.2，[内置代理名单](app/src/main/assets/proxy_packagename.txt)新增了 **27 个 Android 包名**。下表列出部分常用服务，方便按域名查找对应的应用。

| 服务 | 常用域名 | 自动勾选的 Android 包名 |
| --- | --- | --- |
| Claude | [claude.ai](https://claude.ai/) | `com.anthropic.claude`、`com.anthropic.claude.beta` |
| Gemini | [gemini.google.com](https://gemini.google.com/) | `com.google.android.apps.bard` |
| Perplexity | [perplexity.ai](https://www.perplexity.ai/) | `ai.perplexity.app.android` |
| Poe | [poe.com](https://poe.com/) | `com.poe.android` |
| Notion | [notion.com](https://www.notion.com/) | `notion.id` |
| Obsidian | [obsidian.md](https://obsidian.md/) | `md.obsidian` |
| Bluesky | [bsky.app](https://bsky.app/) | `xyz.blueskyweb.app` |
| Signal | [signal.org](https://signal.org/) | `org.thoughtcrime.securesms` |
| Canva | [canva.com](https://www.canva.com/) | `com.canva.editor` |

另有 [21 条包名前缀规则](app/src/main/java/io/nekohasekai/sagernet/utils/AppRegionClassifier.kt)，可匹配 `com.google.android.apps.*`、`com.openai.*`、`org.telegram.*`、`com.github.*` 等系列应用。

> 域名仅供对照。分应用代理勾选的是 Android 应用，浏览器访问上述网站时仍遵循浏览器自身的代理设置和路由规则。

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
