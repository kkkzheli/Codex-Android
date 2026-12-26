<!-- © 2026 kkkzheli — Codex for Android (kkkzheli) -->
# Codex Android（非官方 · kkkzheli）

> **非官方应用，与 OpenAI 无关联。** OpenAI、Codex 名称与图标归 OpenAI 所有。
> 本应用由个人（kkkzheli）发起，不是 OpenAI 官方产品，未获 OpenAI 认可或支持。

一个原生 Android 应用（Kotlin + Jetpack Compose + Material 3）：在手机本地通过 PRoot 运行**官方 OpenAI Codex 引擎**（Codex CLI 0.180.0 `app-server`），同时内置一套桌面风格 **ChatGPT / Codex 桌面端**的界面，直接连接 OpenAI 云端获取实时模型目录、账户资料、额度与用量。

当前版本 **v0.2.0**：桌面端界面与功能桌面风格、实时云端同步、配额 / Token / 上下文占用、斜杠命令、KaTeX 公式、临时聊天、三语界面、release 签名与完整性校验。

## 功能一览

| 模块 | 能力 |
|---|---|
| 运行环境 | APK 内嵌 Debian 13 (trixie) 工具根文件系统（git、python3、curl、wget、openssl、nano、jq、less、file、procps、patch、bzip2、xz、zip/unzip、ca-certificates）、PRoot 5.1.107.105、Codex 0.180.0 arm64 与 Mozilla CA 证书包；首次启动自动引导，升级保留登录态与工作区 |
| 登录 | 手机内完成 ChatGPT 登录（浏览器 OAuth 回调；设备码回退）；登录凭据只保存在应用私有目录的 rootfs 中 |
| 网络 | 自动读取 Android 系统 WiFi HTTP 代理并传给引擎（`HTTPS_PROXY`）；应用内没有任何代理输入项，APK 不内置网络地址 |
| ChatGPT 模式 | 聊天 / 工作分段；实时 SSE 流式回复；实时模型目录（Auto / 6 Instant / 6 Thinking 等，名称由服务器下发）；思考过程（流光「正在思考」→ 可展开思考内容）；回答操作（复制 / 朗读 / 赞 / 踩 / 分享）；文件附件；语音输入；加号菜单（文件、创建图片、深度研究、网络搜索）；会话标题菜单（重命名 / 分享 / 删除）、对话信息；**临时聊天**（多轮、不保留历史） |
| 绘图等待 | 识别绘图类请求后显示带流光扫光的「正在创建图片…」占位卡片；普通等待为桌面同款蓝色脉动圆点 |
| 数学公式 | 内嵌 KaTeX 0.19.2：`$$…$$` / `\[…\]` 独立公式与 `$…$` / `\(…\)` 行内公式（流式期间纯文本回退） |
| Codex 模式 | 完整会话界面（思考卡片、计划、命令卡片、文件变更 diff、审批底部弹层、停止 / 追加）；线程新建 / 重命名 / 归档 / 删除；模型与推理强度；三种运行模式（手动审批 / 自动审批 / 完全访问）；工作区文件附件（`@uploads/…`） |
| 上下文与用量 | 输入框上方「● 上下文 N%」胶囊 → 上下文占用弹窗（窗口、已用、比例、输入/输出/推理/缓存 Token、压缩上下文）；剩余用量弹窗（额度窗口、剩余比例、重置时间、进度条、积分、升级链接）；Token 统计（今日 / 累计 / 单日峰值 / 连续天数 / 最长回合时长） |
| 斜杠命令 | `/model` `/plan` `/goal` `/review` `/compact` `/status` `/usage` `/mcp` `/new` `/clear` `/settings` `/help`（输入 `/` 弹出面板，发送时同样生效） |
| 侧边栏 | ChatGPT / Codex 模式切换；新聊天、资料库（搜索全部对话与任务）、代码审查（未提交 / 基础分支 / 提交 / 自定义）、插件、财务（剩余用量）、更多（帮助文档 / 检查更新 / 关于 / 退出登录）；项目分组线程、最近列表、账户头像与菜单 |
| 更新 | 启动自动检查 + 手动检查：GitHub Releases 最新 APK 版本、npm `@openai/codex` 最新引擎版本；发现更新弹窗展示说明与下载入口；模型目录与额度始终实时来自 OpenAI 云端 |
| 多语言 | 英文（默认）、简体中文、繁体中文；资源文件 + 运行时文案全部三语 |
| 安全 | release 签名密钥保存在仓库之外（`../Codex-Android-keys/`）；release 构建 `debuggable=false`、R8 压缩与资源收缩；运行时校验签名证书 SHA-256，被二次打包时显示篡改警告页；引擎日志脱敏；`allowBackup=false`、仅 HTTPS；源文件与文档带 kkkzheli 水印 |

### 已知限制

- 模型返回的图片资产（`image_asset_pointer`）暂未渲染为图片，仅显示文本回复。
- `/plan` 以提示词预填实现（Codex app-server 0.180.0 的 `thread/start`、`turn/start` 不接受 `collaborationMode` 参数）。
- 代码审查 / 压缩 / 设置目标等依赖运行中的 Codex 引擎；引擎未就绪时会给出明确错误提示。
- Computer Use、桌面内置浏览器、桌面原生沙箱、IDE 同步等桌面专有功能不包含在独立版中。
- 设备码登录 UI 已接入，主要验证路径为浏览器 OAuth。

## 安装

需要 Android 10（API 29）及以上、arm64 设备。

```powershell
adb install -r Codex-Android-0.2.0-release.apk
```

- Debug 包：`Codex-Android-0.2.0-debug.apk`（与 release 包签名不同，二者互相覆盖安装前需先卸载）。
- 首次打开会自动解压运行环境（需要约 700 MB 可用空间与数十秒），之后启动很快。
- 若网络需要代理才能访问 OpenAI：在手机 **Wi-Fi 设置中配置 HTTP 代理**即可，应用会自动读取系统代理并传给引擎。
- 在登录页选择「登录 ChatGPT」完成登录后即可使用；侧边栏「更多 → 检查更新」可随时检查新版本。

## 构建

环境：JDK 21（Android Studio 自带 JBR 可用）、Android SDK（platform 34、build-tools 36）、Python 3.9+（仅标准库）。

```powershell
# 1. 准备内嵌运行时（写入 git-ignored 的 assets/runtime 与 jniLibs，并校验 SHA-256）
python scripts/fetch_runtime.py
python scripts/fetch_runtime.py --verify-only

# 2. 单元测试 + Debug APK
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
./gradlew.bat :app:testDebugUnitTest :app:assembleDebug --console=plain

# 3. Release APK（需要仓库外的签名配置 ../Codex-Android-keys/keystore.properties 与 .p12）
./gradlew.bat :app:assembleRelease --console=plain
```

产物：`app/build/outputs/apk/debug/app-debug.apk`、`app/build/outputs/apk/release/app-release.apk`。

- 运行时版本与 SHA-256 锁定在 `scripts/runtime.lock.json`；`preBuild` 会校验运行时资产是否齐全。
- KaTeX 0.19.2 资源随仓库提交在 `app/src/main/assets/katex/`（MIT，见 `THIRD_PARTY_NOTICES.md`）。
- Release 签名：`keystore.properties`（`storeFile`、`storePassword`、`keyAlias`、`keyPassword`、`certSha256`）放在仓库外；未提供时 release 会回退到 debug 签名，仅供本地验证，请勿分发。

### 为什么是 `targetSdk 28` 和仅 arm64

- Codex 引擎二进制是 `aarch64-unknown-linux-musl`，所以只打包 `arm64-v8a`。
- PRoot 需要在应用私有目录里执行解压出的 Linux 程序；`targetSdk 28` 让 Android 10 上的 W^X / 执行限制保持兼容（与 Termux 等同类方案的通行做法一致）。

## 安全与隐私

- 签名密钥（`.p12` 与 `keystore.properties`）**不在仓库内**，由项目所有者 kkkzheli 单独保管；泄漏密钥或篡改包的说明见 `docs/`。
- `KkkzheliIntegrity` 在启动时校验 APK 签名证书 SHA-256，不一致时进入 `KkkzheliTamperedScreen` 并禁用功能。
- 登录凭据只保存在应用私有目录的 rootfs 内（`/root/.codex/auth.json`）；仓库与 APK 中不包含任何账号 token、聊天记录、家庭网络地址。
- 引擎日志在写入界面前做脱敏（Bearer、`access_token`、`refresh_token`、`id_token`、`api_key`、`authorization`、`password` 等）。
- `android:allowBackup="false"`；`usesCleartextTraffic="false"`，仅 HTTPS。
- 本项目不绕过 OpenAI 的地区、账号或付费限制，只使用标准 HTTPS 访问 OpenAI；网络可达性取决于你的网络环境（应用只沿用手机系统代理设置）。

## 许可证

- 本项目代码：**GNU GPL v3.0 或更高版本**（见 [LICENSE](LICENSE)）。
- 第三方组件与商标说明：见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
- 版本变更：见 [CHANGELOG.md](CHANGELOG.md)。
- 仓库：<https://github.com/kkkzheli/Codex-Android>（完善前保持 Private）。

> 再次声明：本项目为非官方个人项目，与 OpenAI 无关联；OpenAI、Codex 名称与图标归 OpenAI 所有。OpenAI 品牌规范。
