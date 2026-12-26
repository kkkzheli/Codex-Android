# Codex Android（非官方独立运行版）

> **非官方应用，与 OpenAI 无关联。** OpenAI、Codex 名称与图标归 OpenAI 所有。
> 本应用由个人发起，不是 OpenAI 官方产品，未获 OpenAI 认可或支持。

一个原生 Android 应用（Kotlin + Jetpack Compose + Material 3），在手机本地通过 PRoot 运行**官方 OpenAI Codex 引擎**（Codex CLI 0.180.0 `app-server`），直接在手机上登录 ChatGPT 并对话，不依赖电脑。APK 内嵌全部运行时：Debian 13 精简根文件系统、PRoot 5.1.107.105、Codex 0.180.0 arm64 二进制与 Mozilla CA 证书包。

当前版本 **v0.1.0（Phase 0：独立运行可行性验证）**，目标是先证明“手机本地跑官方 Codex 引擎 + 手机登录 + 在线流式对话”整条链路可行，已全部通过真机验证；完整会话界面从 Phase 1 开始实现。

## 当前状态：Phase 0 通过 ✅

真机：Android 测试机（Android 10 / API 29，arm64，1080×2310，Wi-Fi 经系统 HTTP 代理连接 OpenAI）。

| 通过标准 | 结果 | 实测 |
|---|---|---|
| 引擎在手机上启动 | ✅ | `codex app-server` 在 PRoot + Debian 13 内启动，`initialize` 握手成功；冷启动引擎就绪约 2.4–2.6 s，应用内重启引擎 166–816 ms |
| 手机完成 ChatGPT 登录 | ✅ | 浏览器 OAuth 回调 `127.0.0.1:1455/auth/callback` 成功；`account/read` 返回 `ChatGPT · free`（未复制电脑凭据） |
| 在线流式回合结束于 `turn/completed` 且内容非空 | ✅ | 模型 `gpt-6-luna`，收到流式 delta，最终回复 `CODEX_ANDROID_OK`（16 字符），`turn.status=completed` |
| 引导后热启动 ≤ 30 s | ✅ | 引导后重启引擎 0.17–2.6 s；登录态持久化在应用私有目录 |

APK：`Codex-Android-0.1.0-debug.apk`，约 256 MB（244 MiB），包含全部离线运行时（Debian 根文件系统、PRoot、Codex 0.180.0、CA 证书）。

### 截图

| 运行环境与 PRoot 自检 | 账号、流式测试回合与引擎日志 | 桌面图标 |
|---|---|---|
| ![runtime](docs/screenshots/0.1.0/phase0-runtime.png) | ![turn](docs/screenshots/0.1.0/phase0-turn.png) | ![icon](docs/screenshots/0.1.0/launcher-icon.png) |

## 功能矩阵（如实标注）

对照设计文档 §2《桌面能力对照》。当前只有 Phase 0 验证页，其余能力按阶段实现：

| 能力 | 状态 |
|---|---|
| 本地运行官方 Codex 引擎（PRoot + Debian + `codex app-server`） | ✅ Phase 0 已验证 |
| 手机 ChatGPT 登录（浏览器 OAuth；设备码回退） | ✅ Phase 0 已验证（浏览器登录）；设备码 UI 已接，待真机复测 |
| 在线模型列表与流式最小回合 | ✅ Phase 0 已验证 |
| 引擎日志脱敏（Bearer / access_token / refresh_token / id_token / api_key / authorization / password） | ✅ 已实现 |
| 自动沿用 Android 系统 WiFi HTTP 代理（传给引擎 `HTTPS_PROXY`） | ✅ 已实现（无需应用内填写，APK 不含任何网络地址） |
| 完整会话 UI：线程列表、搜索、新建/继续/分叉/归档、Markdown 渲染 | 🚧 Phase 1 |
| 推理摘要、计划、工具调用、命令输出、文件 diff、图片附件、停止/追加/排队 | 🚧 Phase 1 |
| 审批交互（命令、文件修改、额外权限、用户提问） | 🚧 Phase 1（Phase 0 会拒绝所有服务端审批请求） |
| 模型/推理强度/审批与沙箱策略设置 | 🚧 Phase 1 |
| 工作区文件浏览/编辑、git 状态与 diff、PTY 终端、工具链安装（git/Node/Python） | 🚧 Phase 1–2 |
| Skills、Plugins、MCP、Hooks、代码审查、compact、用量展示 | 🚧 Phase 2 |
| 前台服务保活、后台完成通知、外部存储工作区 | 🚧 Phase 2 |
| API Key 登录 | 🚧 协议已封装，UI 未接 |
| Automations（定时任务）、Cloud 任务、图像生成、语音 | 路线图 |
| Computer Use、桌面内置浏览器、Appshots、桌面原生沙箱、IDE 同步 | 桌面专有，独立版不做（未来可选“远程主机”后端） |

## 安装与首次启动

1. 安装 APK（需要 Android 10 / API 29 及以上，arm64 设备）：
   ```powershell
   adb install -r Codex-Android-0.1.0-debug.apk
   ```
2. 首次打开会自动引导（解压 Debian 根文件系统与 Codex 到应用私有目录；需要约 600 MB 可用空间与数十秒，之后启动很快）。
3. 进入“运行环境”卡片，等待显示“PRoot 自检完成”；引擎会自动启动并显示“状态：就绪”。
4. 若所在网络需要代理才能访问 OpenAI：在手机 **Wi-Fi 设置里配置 HTTP 代理**即可，应用启动引擎时会自动读取系统代理并传给引擎（应用内没有任何代理输入项，也不内置任何网络地址）。
5. 在“OpenAI 账号”卡片点 **浏览器登录**，在手机浏览器中完成 ChatGPT 登录；回到应用后账号会显示 `ChatGPT · <套餐>`。
6. 在“最小对话测试”点 **发送测试消息**，应流式收到 `CODEX_ANDROID_OK` 并显示“完成”。

## 构建步骤

环境：JDK 21（Android Studio 自带 JBR 可用）、Android SDK（platform 34、build-tools）、Python 3.9+（仅标准库；生成图标需要 Pillow）。

```powershell
# 1. 拉取并校验运行时（约 200 MB 下载，写入 git-ignored 的 assets/jniLibs 目录）
python scripts/fetch_runtime.py
python scripts/fetch_runtime.py --verify-only

# （可选）重新生成启动图标——从官方 Codex Windows 包提取 OpenAI 结形图标
python -m pip install --user pillow
python scripts/make_icons.py --source <white-openai-knot.png>

# 2. 跑单元测试并构建 Debug APK
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
./gradlew.bat :app:testDebugUnitTest :app:assembleDebug --console=plain
```

产物：`app/build/outputs/apk/debug/app-debug.apk`。运行时版本与 SHA-256 全部锁定在 `scripts/runtime.lock.json`，`fetch_runtime.py` 校验失败会拒绝继续；`preBuild` 会检查运行时资产是否齐全。

### 为什么是 `targetSdk 28` 和仅 arm64

- Codex 引擎二进制是 `aarch64-unknown-linux-musl`，所以只打包 `arm64-v8a`（Android 10+ 的主流设备均为 arm64）。
- PRoot 需要在应用私有目录里执行解压出的 Linux 程序；`targetSdk 28` 让 Android 10 上的 W^X / 执行限制保持兼容（与 Termux 等同类方案的通行做法一致）。

## 安全与隐私

- `android:allowBackup="false"`，不参与系统备份；不使用 WebView；`usesCleartextTraffic="false"`，仅 HTTPS。
- 登录凭据（`/root/.codex/auth.json`）只保存在应用私有目录的 Debian rootfs 内，其他应用无法读取；不复制电脑上的 Codex 登录态。
- 引擎日志在写入界面前做脱敏（Bearer token、`access_token`/`refresh_token`/`id_token`/`api_key`/`authorization`/`password` 等字段）。
- PRoot 内无法使用 Codex 的 Landlock/seccomp 系统沙箱，引擎以 `danger-full-access` 运行，审批策略取最严格档 `untrusted`；Phase 0 尚无审批 UI，所有服务端审批请求会被自动拒绝。后续版本会在界面上明确告知“Android 版没有系统沙箱，命令由你审批”。
- 本项目不绕过 OpenAI 的地区、账号或付费限制，只使用标准 HTTPS 访问 OpenAI；网络是否可达取决于你的网络环境（应用只沿用手机系统代理设置）。

## 许可证

- 本项目代码：**GNU GPL v3.0 或更高版本**（见 [LICENSE](LICENSE)）。
- 第三方组件与商标说明：见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
- 版本变更：见 [CHANGELOG.md](CHANGELOG.md)。
- 设计文档：[docs/superpowers/specs/2026-12-26-codex-android-design.md](docs/superpowers/specs/2026-12-26-codex-android-design.md)（中文）。

> 再次声明：本项目为非官方个人项目，与 OpenAI 无关联；OpenAI、Codex 名称与图标归 OpenAI 所有。OpenAI 品牌规范。
