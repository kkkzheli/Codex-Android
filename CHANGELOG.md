# Changelog

本项目所有值得记录的变更都写在这里。格式参考 Keep a Changelog，版本号遵循设计文档 §5.10（`0.x.y`，`versionCode` 单调递增）。

## 未发布（Unreleased）

Phase 0 全分支代码审查后的修复（不改变已发布的 0.1.0 APK 内容；尚未推送/发版）。

### Fixed

- **引擎启动中停止/重启的竞态**：在 `initialize`/`account/read` 期间按“停止引擎”会挂起最长 60 秒，且旧启动协程超时后可能销毁刚重启的新引擎并误报失败。`CodexEngine.stop()` 现在会立即失败所有挂起请求，退出/错误回调按每次启动的 generation 与本轮局部变量隔离，旧启动不再触碰新引擎状态或进程；新增 `EngineLauncher`/`EngineProcess` 接缝用于 JVM 测试。
- **`error` / `warning` 通知被丢弃**：可重试的 `error` 与 `warning` 通知现在记入回合警告并写入引擎日志（界面可见）；不可重试的 `error` 会作为失败原因保留到回合结束。
- **回合进行中引擎退出要等 180 秒**：引擎进程退出会立刻以 `Codex engine exited (code=…)` 结束等待，不再等满超时；用户停止引擎时同样立即结束进行中的回合。
- **切换网络后 DNS 不刷新**：已引导的快速路径与每次启动引擎都会按当前网络重写 rootfs 内 `/etc/resolv.conf`（`getprop net.dns1/2/3`，无效时回退 8.8.8.8 / 1.1.1.1）。
- **升级运行时版本会清掉登录与工作区**：重解压 rootfs 前把 `/root/.codex` 与 `/root/workspace` 移到暂存目录，解压后恢复到新 rootfs，避免升级后掉登录或丢工作区文件（`RootfsPreserve`）。
- 引擎启动时重置运行环境步骤，避免重复步骤文案。

### 验证

- 单元测试 41 个全部通过（新增 `TurnReducerTest` 3、`CodexEngineLifecycleTest` 2、`ResolvConfTest` 3、`RootfsPreserveTest` 2）。
- 真机复验（Android 测试机）：冷启动 `am start -W` TotalTime 1052 ms，引擎就绪 2211 ms，账号显示 `ChatGPT · free`，流式测试回合返回 `CODEX_ANDROID_OK`（16 字符，`turn.status=completed`）。

## 0.1.0 — 2026-12-26

**Phase 0：手机独立运行官方 Codex 引擎可行性验证（首个可安装版本，Pre-release）。**

内嵌运行时版本：Debian GNU/Linux 13 (trixie) 精简 arm64 根文件系统、PRoot 5.1.107.105（Termux）、Codex CLI 0.180.0（`linux-arm64` musl）、Mozilla CA 证书包（2026-12-03）。APK 体积 256,169,873 字节（约 256 MB / 244 MiB）。

### Added

- 原生 Android 应用骨架：Kotlin 2.0.21、Jetpack Compose（BOM 2024.09.02）、Material 3，包名 `com.kkkzheli.codexandroid`，应用名 `Codex`，`minSdk 29`、`targetSdk 28`、仅 `arm64-v8a`。
- 运行时引导 `RuntimeBootstrap`：把 APK 内嵌的 Debian 根文件系统与 Codex 0.180.0 解压到应用私有目录，复制 PRoot 所需 native 库（`libtalloc.so.2`、`libandroid-shmem.so`），写入 DNS 配置与完成标记；已完成引导时走快速路径。
- PRoot 命令封装 `ProotCommand` / `ProcessRunner`：`proot --link2symlink -0 -r <rootfs> -b /dev -b /proc -b /sys -b <workspace>:/root/workspace`，`SSL_CERT_FILE=/etc/ssl/certs/ca-certificates.crt`、`CODEX_HOME=/root/.codex`。
- Codex app-server JSON-RPC 客户端 `JsonRpcClient` / `AppServerClient` / `ProcessCodexTransport`：JSONL over stdio、请求/通知/服务端请求分流、超时与错误处理、`initialize` 握手、`account/read`、`account/login/start`（`chatgpt` 浏览器登录 / `chatgptDeviceCode` 设备码）、`model/list`、`thread/start`、`turn/start`。
- 流式回合聚合 `TurnReducer`：处理 `item/agentMessage/delta`、`item/completed`、`turn/completed`。
- 引擎管理 `CodexEngine`：子进程生命周期、状态机（未启动/启动中/就绪/失败）、日志脱敏（Bearer、`access_token`、`refresh_token`、`id_token`、`api_key`、`authorization`、`password`）、自动拒绝 Phase 0 尚不支持的服务端审批请求。
- 诊断页 `DiagnosticsScreen`：运行环境步骤、PRoot 自检输出、引擎状态与模型列表、账号与登录（浏览器/设备码、重新打开登录页）、最小对话测试（流式显示）、最近 60 条引擎日志、重新自检与清除环境重建。
- 自动读取 Android 系统 WiFi HTTP 代理（`ConnectivityManager` 的 `LinkProperties.httpProxy`），仅在系统存在代理时把 `HTTPS_PROXY`/`HTTP_PROXY`/`ALL_PROXY`/`NO_PROXY` 传给 PRoot 内引擎；界面不显示代理地址，APK 不内置任何网络地址。
- Mozilla CA 证书包随 APK 打包（`assets/runtime/cacert.pem`，SHA-256 锁定），引导时写入 `rootfs/etc/ssl/certs/ca-certificates.crt`，让引擎的 HTTPS 请求（含 OAuth token 交换）正常工作。
- 启动图标：使用官方 Codex 包内的白色 OpenAI 结形标志生成 Android 自适应图标（黑色 `#000000` 背景 + 432×432 前景 + monochrome 层；`scripts/make_icons.py`、`mipmap-anydpi-v26/ic_launcher.xml`、`ic_launcher_round.xml`）。
- 构建脚本 `scripts/fetch_runtime.py`：只依赖 Python 标准库；校验 Debian arm64 manifest digest、layer/Codex/Termux deb/CA 证书包的大小与 SHA-256，支持断点续传与重试；把 Debian 根文件系统里唯一的硬链接实体化后重新压缩；从 Termux deb 中提取 PRoot 及其依赖并改名放入 `jniLibs`；输出 `runtime.json` 与 `--verify-only` 校验。
- 文档：README（中文）、CHANGELOG、THIRD_PARTY_NOTICES、GPL-3.0-or-later LICENSE、设计文档、Phase 0 实施计划、脱敏截图 `docs/screenshots/0.1.0/`。

### Changed

- Debian 根文件系统资产命名为 `debian-rootfs.tgz`（原 `debian-rootfs.tar.gz` 会被 Android Gradle 插件自动解压成 103 MB 的 `.tar`），`noCompress` 增加 `tgz`。
- 根文件系统解压时接受 toybox tar 因无 chown 权限产生的退出码 1（仅当 stderr 全部是 `tar: chown ...: Operation not permitted|Permission denied` 警告），其他错误仍然失败。
- 引导未完成时会清空并重新解压 rootfs，避免在残缺目录上二次解压触发硬链接失败。

### Fixed

- **CA 证书缺失导致 OAuth 失败**：Debian `trixie-slim` 不含 `ca-certificates`，浏览器回调到达后 token 交换报 `Failed to read CA certificate file /etc/ssl/certs/ca-certificates.crt`。已在 APK 内打包 Mozilla CA 证书包并在引导/快速路径自动写入。
- **地区 403**：WiFi 代理只对 Android 系统网络栈生效，PRoot 内引擎不读取系统代理而直连，OpenAI 返回 `403 Country, region, or territory not supported`。应用现自动检测系统 WiFi 代理并传给引擎。
- **Codex 0.180.0 拒绝缺少 `params` 的请求**：`Invalid request: missing field 'params'`。`JsonRpcClient.request` 现在始终发送 `params`（缺省为 `{}`）。
- **引擎重启竞态**：旧进程晚到的退出/stderr 回调会把刚重启的新引擎判为失败。新增 `StartGeneration` 令牌，过期回调一律忽略。
- **冷启动账号显示“未登录”**：`refreshAccount`/`refreshModels` 依赖异步更新的 `engineReady` 界面状态而被跳过；改为直接检查引擎实际状态。
- **硬链接解压失败**：Android SELinux 拒绝应用数据目录内的 `link(2)`，toybox tar 解压 Debian 硬链接报错。构建脚本在打包 rootfs 时把硬链接实体化为普通文件。

### Known issues

- 仅提供 Phase 0 诊断页，**尚无完整会话 UI**（线程列表、流式对话界面、推理/工具调用/审批交互、Markdown 渲染、图片附件等均未实现）。
- 工作区文件浏览/编辑、git 状态与 diff、PTY 终端、工具链（git/Node/Python）安装均未实现；工作目录固定为 rootfs 内 `/root/workspace`，未接入外部存储。
- 无前台服务/保活：应用切到后台后，系统（尤其 部分系统）可能冻结或回收进程，引擎会断开；回到应用需重启引擎。
- 审批 UI 未实现：Phase 0 会以错误响应拒绝所有服务端审批/交互请求（例如要求运行命令、文件修改确认），因此只能完成无需审批的最小对话。
- 未实现应用内代理设置；应用只自动沿用 Android 系统的 WiFi HTTP 代理。若使用系统级 VPN、全局透明代理或系统不暴露代理信息，引擎可能无法联网（后续阶段视需要补充）。
- 设备码登录流程已实现 UI 与协议调用，但尚未在真机上完成端到端验证（浏览器登录已验证）。
- API Key 登录尚未在 UI 中提供。
- 非官方应用，未上架任何应用商店；`targetSdk 28` 基于 PRoot 兼容性取舍；`gpt-6-luna` 等模型可用性取决于账号与 OpenAI 服务端。

### 验证

- 单元测试：`./gradlew.bat :app:testDebugUnitTest` 全部通过（31 个 JVM 测试用例：`JsonRpcClientTest` 9、`ProotCommandTest` 6、`AppServerClientTest` 5、`TurnReducerTest` 4、`BootstrapMarkerTest` 2、`CaCertificatesTest` 2、`SystemProxyTest` 2、`StartGenerationTest` 1）。
- 真机：Android 测试机，Android 10（API 29），arm64，1080×2310，SELinux Enforcing，Wi-Fi 系统 HTTP 代理指向本机 系统代理。
  - 首次引导：解压 Debian + Codex 成功，`PRoot 自检完成`（`exit=0 / PROOT_OK / 0 / aarch64 / CODEX_BIN_OK`），runtime 目录约 525 MB。
  - 登录：应用内点击“浏览器登录”→ 手机默认浏览器打开 `auth.openai.com/log-in` 并完成 ChatGPT 登录 → 本地回调 `127.0.0.1:1455/auth/callback` → `account/login/completed` 成功 → 账号显示 `ChatGPT · free`。
  - 流式回合：新线程使用默认模型 `gpt-6-luna`，提示词“请只回复：CODEX_ANDROID_OK”，流式返回并完成，回复 `CODEX_ANDROID_OK`（16 字符，`turn.status=completed`）。
  - 冷启动（先强杀应用再启动）：`am start -W` TotalTime 1013–1064 ms；引擎就绪 2370–2610 ms；登录态保留，账号自动显示 `ChatGPT · free`，模型列表 `GPT-6-Luna（gpt-6-luna），可用 2 个`；再次发送测试消息成功。
  - 应用内重启引擎：166–816 ms（含 `initialize` 与 `account/read`）。
  - 引擎 stderr 中的 `bubblewrap not on PATH` 为提示性警告（Codex 会使用内置 bwrap），不影响 `danger-full-access` 运行。
  - 截图：`docs/screenshots/0.1.0/phase0-runtime.png`、`phase0-turn.png`、`launcher-icon.png`（均已确认不含邮箱、token、个人路径）。
- 应用安装后桌面图标显示正常（黑底白色 OpenAI 结形标志，名称 `Codex`）。
