<!-- © 2026 kkkzheli — Codex for Android (kkkzheli) -->
# Codex Android（非官方 · kkkzheli）

> **非官方应用，与 OpenAI 无关联。** OpenAI、Codex 名称与图标归 OpenAI 所有。
> 本应用由个人（kkkzheli）发起，不是 OpenAI 官方产品，未获 OpenAI 认可或支持。

一个原生 Android 应用（Kotlin + Jetpack Compose + Material 3）：在手机本地通过 PRoot 运行**官方 OpenAI Codex 引擎**（Codex CLI 0.180.0 `app-server`），同时内置一套桌面风格 **ChatGPT / Codex 桌面端**的界面，直接连接 OpenAI 云端获取实时模型目录、账户资料、额度与用量。

当前版本 **v0.2.4**：新增 **11 个主流厂商一键模板**（OpenAI API、Anthropic Claude、DeepSeek、Google Gemini、Kimi、Qwen、智谱 GLM、MiniMax、xAI Grok、OpenRouter、Mistral）与 3 个自定义模板，**各厂商推理强度档位与默认值按官方文档逐一匹配**（移除「关闭」档，DeepSeek / Kimi / GLM 为官方低 / 高 / 最高，Anthropic / OpenAI / MiniMax / OpenRouter 为低 / 中 / 高 / 超高 / 最高，Gemini 含官方 minimal，Grok 为低 / 中 / 高 / 超高，Mistral 为低 / 中 / 高）；模型 ID 支持**一键联网填入**（自动调用厂商模型列表接口、过滤非对话模型并更新模型名）；在原有 Responses 直连之外，新增 **Anthropic Messages** 与 **OpenAI 兼容 Chat Completions** 两种格式的**本机桥接**（自动转换为 Codex Responses，支持流式文本、思考链、工具调用、图片与推理强度；只需填写 API Key 与模型名）；并修复自定义模型元数据缺失警告、bubblewrap PATH 报错、模型目录刷新超时、思考事件顺序错误与自定义厂商线程不出现在历史列表等问题；模型菜单彻底区分「模型类型 / 模型来源」，自定义模型支持推理强度滑块，底部模型标签实时跟随所选模型而不再固定显示「自定义」。延续 v0.2.3 的完整日期 / 时段日志筛选与 v0.2.2 的 Fast 提速、思考链、手机操控 MCP 与桌面端界面桌面风格。

**下一版本（开发中）**：附件改为输入框内联卡片（图片缩略图 / 文档类型徽标、可删除，支持仅附件发送）；录音时波形铺满输入框、仅麦克风变红、发送键淡出，并加入过渡动画；`android_phone` 升级为 **kzlphoneuse** 无障碍操控 MCP（点击 / 长按 / 滑动 / 输入 / 返回 / 读屏 + 无障碍授权引导弹窗与设置跳转）；新增 **kzldive v2** 实时监听 MCP（MediaProjection 持续抓屏 + 麦克风 VAD 断句转写 + 长轮询语音事件 + 实时循环操控）；新增 **GPT Image 2.6 生图**（`image_capability` 检查当前模型是否支持，OpenAI GPT 模型下生成并在对话工具卡片内联显示大图，Codex 接口 403 时自动回退 ChatGPT 网页 Images 2.6 链路）；修复上下文压缩后占用比例不下降、新会话不显示上下文芯片与压缩提示卡住的问题；厂商配置新增「支持 1M 上下文」开关；修复 kzldive MCP 工具名到桥接端点的映射；启动图标留白调整（外层缩放 0.62 → 0.45）；系统悬浮窗支持拖动并自动贴近屏幕边界、显示当前对话累计 Token、提供 `■` 紧急停止按钮（立即中断当前回合并停止 kzldive 服务），仅 kzldive 模式显示波动监听图标，任务概要刷新时固定尺寸淡入不闪跳；修复从首页新会话进入设置再返回时对话内容消失的问题；修复 `/kzlphoneuse` 无参数发送被误判为 `/goal` 提示的问题，以及新建对话后上下文统计仍残留上一对话的问题；Token 监测重做（新增输入/缓存命中/缓存写入/输出含推理/推理/合计与缓存命中率拆分、模型窗口与引擎有效上限分别显示、每轮明细、Token 统计页上下文改按最近一次请求计算）；自定义厂商自动关闭 `codex_apps` 云端应用工具以移除约 190K Token 的固定前缀（DeepSeek 新对话首请求约 190K → 14.5K）；修复切换对话时旧 phone-use 任务在后台继续操控、紧急停止误停/停不到、悬浮窗旋转后按钮出屏、斜杠命令全角空格/参数保留/任务中误注入、首页发起对话删除归档不退出、繁体压缩提示不消失、`kzldive 停止` 被误判为启动等问题。

## 功能一览

| 模块 | 能力 |
|---|---|
| 运行环境 | APK 内嵌 Debian 13 (trixie) 工具根文件系统（git、python3、curl、wget、openssl、nano、jq、less、file、procps、patch、bzip2、xz、zip/unzip、ca-certificates）、PRoot 5.1.107.105、Codex 0.180.0 arm64 与 Mozilla CA 证书包；首次启动自动引导，升级保留登录态与工作区；已登录启动时显示构建环境过渡页（进度环 + 步骤列表 + 流光），引擎就绪后淡出，避免误以为卡死 |
| 登录 | 手机内完成 ChatGPT 登录（浏览器 OAuth 回调；设备码回退）；登录凭据只保存在应用私有目录的 rootfs 中 |
| 网络 | 自动读取 Android 系统 WiFi HTTP 代理并传给引擎（`HTTPS_PROXY`）；应用内没有任何代理输入项，APK 不内置网络地址 |
| ChatGPT 模式 | 聊天 / 工作分段；实时 SSE 流式回复；实时模型目录（Auto / 6 Instant / 6 Thinking 等，名称由服务器下发）；思考过程（流光「正在思考」→ 可展开思考内容）；回答操作（复制 / 朗读 / 赞 / 踩 / 分享）；文件附件；语音输入（录音 → ChatGPT 后端转写，无需系统语音服务）；加号菜单（添加照片和文件）；会话标题菜单（重命名 / 分享 / 删除）、对话信息；**临时聊天**（多轮、不保留历史） |
| 绘图等待 | 识别绘图类请求后显示带流光扫光的「正在创建图片…」占位卡片；普通等待为桌面同款蓝色脉动圆点 |
| 内容渲染 | Markdown 列表、表格、行内代码、粗体等；**代码块语法高亮**（Kotlin / Java / JS / TS / Python / C / C++ / C# / Go / Rust / Swift / Dart / Ruby / PHP / Shell / PowerShell / SQL / JSON / YAML / TOML / HTML / XML / CSS / Lua / R / Scala / Haskell / Dockerfile / Makefile / diff 等 30+ 语言与格式） |
| 数学公式 | 内嵌 KaTeX 0.19.2：`$$…$$` / `\[…\]` 独立公式与 `$…$` / `\(…\)` 行内公式（流式期间纯文本回退） |
| 图片生成 | **GPT Image 2.6 生图**：`kzlphoneuse.image_capability` 先检查当前文本模型（OpenAI GPT 模型支持；DeepSeek 等文本模型明确提示切换）；`kzlphoneuse.generate_image` 调用 ChatGPT 托管生图（`gpt-image-2.6-sunburst` / `-flare`），免费账号在 Codex 接口 403 时自动回退 ChatGPT 网页 Images 2.6 链路；生成图直接内联显示在对话窗口的工具卡片中；原生 `imageGeneration` 仍有流光扫光占位面板与失败原因横幅 |
| MCP 交互窗 | `mcpToolCall` 卡片：应用徽标、应用名 / 工具名、运行中 / 成功 / 失败状态、可展开详情（服务、状态、参数、进度记录、结果输出、耗时）、错误横幅与重新连接 / 重新认证按钮、折叠时结果摘要 |
| Codex 模式 | 完整会话界面（**思考链卡片默认折叠**：思考中仅显示星芒图标与「正在思考…」流光波光动画，完成后显示「思考过程」，点击才展开摘要与详细推理，无摘要时展开提示加密推理；计划、命令卡片、文件变更 diff、审批底部弹层、停止 / 追加）；线程新建 / 重命名 / 归档 / 删除；模型、推理强度与**官方 Fast 速度档位**（模型菜单「速度」区块，按官方 `model/list` 下发档位显示，`/fast` 切换，开启后显示「… Fast」）；**模型类型与模型来源分离**（主菜单第一行显示当前实际模型并可进入该来源的模型列表，第二行显示模型来源并可切换 ChatGPT / 已配置厂商；底栏显示真实模型名而不再写死「自定义」）；**自定义模型推理强度**（按各厂商官方档位显示滑块，例如 DeepSeek 低 / 高 / 最高、OpenAI / Anthropic 低 / 中 / 高 / 超高 / 最高，默认档位与官方一致）；三种运行模式（手动审批 / 自动审批 / 完全访问）；**附件内联卡片**（图片显示缩略图、文档显示类型徽标与文件名、可删除，支持仅附件发送，发送时自动合并 `@uploads/…` 引用）；**上下文**（按最近一次请求的 `last` token 计算占用比例，压缩后正确回落与刷新；压缩进行中显示进度条与百分比，完成后才显示已压缩）；渲染协议全部 item 类型（MCP 工具调用及进度 / 动态工具 / 网络搜索 / 图片生成与查看 / 上下文压缩 / 代码审查 / 多代理协作）；圆形发送 / 停止按钮在文字过长时不变形 |
| 手机操控 | 自动注册 **kzlphoneuse** MCP（仅 127.0.0.1 + 随机令牌）：打开网址、网页搜索、启动应用、列出应用、回桌面、读写剪贴板、系统分享、打开系统设置；无障碍服务支持 `tap` / `long_press` / `swipe` / `type_text` / `back` / `recents` / `read_screen`（读屏文本树）；未授权时弹出应用内引导（可一键跳转系统无障碍设置、申请忽略电池优化/打开应用信息做后台保活，并说明清除后台会掉权限的原因）；**kzlphoneuse 专用系统悬浮气泡**：`TYPE_APPLICATION_OVERLAY` 系统级置顶、独立于 Activity，切到计算器等任意应用仍常驻显示任务概要（正在检查无障碍权限 / 正在读取屏幕 / 正在操作手机：tap 等）、运行计时器（`mm:ss`）与当前对话累计 Token；支持触摸拖动并自动夹紧屏幕边界，带红色 `■` 紧急停止按钮（点击立即中断当前回合并停止任务）；无前置图标，概要文字固定行数淡入刷新不闪跳；无障碍未开启或操作失败时显示「需要你的协助：请开启 Codex 无障碍权限」或「遇到问题：…，请指示」向用户请示，结束时显示「✓ 当前任务已完成」及总用时，紧急停止后显示「⏹ 已紧急停止」；首次需要气泡时自动请求悬浮窗权限；聊天里说“帮我打开浏览器访问 baidu.com”或“点击屏幕上的设置”即可直接操作手机；加号菜单中的插件来自引擎 `plugin/installed` 已安装项（如 Browser Use 需在 ChatGPT 插件页重新连接） |
| kzldive 实时模式 | 内置 **kzldive** MCP（）：前台服务经 MediaProjection 持续抓屏（约 2.5 fps JPEG）并持续监听麦克风（能量 VAD 断句 → ChatGPT 转写为 `voice` 事件）；`start_session` 弹出系统录屏授权（首次自动请求悬浮窗权限），`next_event` 长轮询语音指令，`get_frame` 获取最新屏幕帧（限 64KB 内嵌 JPEG），`status` / `stop_session`；模型在会话激活期间持续执行「听指令 → 看屏幕/读屏 → kzlphoneuse 操作 → 继续监听」循环；输入框上方显示实时监听状态条与停止按钮，前台通知可随时停止；**悬浮窗进度气泡**显示当前任务概要 + 工作波动监听图标 + 计时与当前对话累计 Token，支持拖动与 `■` 紧急停止，结束时提示「✓ 当前任务已完成」（紧急停止显示「⏹ 已紧急停止」） |
| 语音输入 | 录音（16 kHz WAV）→ ChatGPT 后端转写并写入输入框；录音时**声纹波形铺满输入框**、仅麦克风变红、发送键淡出，停止后波形淡出文字恢复，带过渡动画；首次使用申请麦克风权限 |
| 上下文与用量 | 每轮对话状态行常驻显示开始时间、耗时与本轮 Token 消耗及缓存命中率（运行中耗时按秒实时跳动、Token 随每次请求实时累计，完成后展示服务端耗时；展开显示新增输入 / 缓存命中 / 缓存写入 / 输出含推理 / 推理 / 合计，本地持久化，重开线程仍保留，用户消息气泡下也显示时间）；输入框上方「● 上下文 N%」胶囊（按模型上下文窗口与最近一次请求 `last` token 计算当前占用，压缩后正确下降；新会话同样显示）→ 上下文占用弹窗（模型上下文窗口、引擎有效上限如 950,000 (95%)、已用、比例、最近一次请求与对话累计计费明细：新增输入、缓存命中与命中率、缓存写入、输出含推理、推理、合计，以及压缩上下文并清理进行中提示）；剩余用量弹窗（额度窗口、剩余比例、重置时间、进度条、积分、升级链接）；Token 统计（今日 / 累计 / 单日峰值 / 连续天数 / 最长回合时长 + 本对话拆分）；自定义厂商下自动关闭无法使用的 ChatGPT 云端 Apps 工具（`codex_apps`）以大幅减少固定上下文前缀 |
| 斜杠命令 | `/model` `/fast` `/plan` `/goal` `/review` `/compact` `/status` `/usage` `/mcp` **`/kzldive`** **`/kzlphoneuse`** `/new` `/clear` `/settings` `/help`（输入 `/` 弹出面板，发送时同样生效；`/kzldive` 一键启动实时监听、再次执行停止；`/kzlphoneuse 任务` 使用无障碍操控手机；两个内置 MCP 以紫色高亮且无背景框，用途说明为灰色小字；也支持自然语言触发：`开启实时监听` / `开启 kzldive` / `start live listening`、`停止实时监听`、`帮我操作手机：…` / `用手机打开设置` / `use my phone to …` / `kzlphoneuse` 等无需完整命令；新会话可直接 `/goal`、`/review`；`/compact` 进行中显示进度百分比，完成后显示“上下文已压缩”卡片；`/fast` 切换官方 Fast 提速档位；`/mcp` 显示工具数、认证与运行时状态并可重新认证） |
| 模型路由 | 设置 → 模型路由：**11 个主流厂商一键模板**（OpenAI API、Anthropic Claude、DeepSeek、Google Gemini、Kimi、Qwen、智谱 GLM、MiniMax、xAI Grok、OpenRouter、Mistral）+ 3 个自定义模板，点选后自动填入名称、Base URL、接口格式、模型示例、**与官方一致的推理档位 / 默认档位**与上下文窗口，通常只需再填 API Key；**模型 ID「一键填入」**：联网请求厂商模型列表（OpenAI 兼容 `GET {base}/models`、Anthropic 分页 `GET /v1/models`，兼容智谱 `models[].slug` 与 DashScope `output.models[].model`，并识别 OpenRouter 输出模态），自动过滤 embedding / 图片 / 视频 / 音频 / TTS / 重排等非对话模型，优先保留模板与当前模型后填入最多 30 个对话模型 ID；支持 **Responses 直连**、**Anthropic Messages 本机桥接**（`/v1/messages` ↔ Codex Responses）与 **OpenAI 兼容 Chat 本机桥接**（`/chat/completions` ↔ Codex Responses），桥接仅监听 `127.0.0.1` 并双向转换流式文本、思考链、工具调用、图片与推理强度；自定义模型可设置推理档位 / 默认档位 / 上下文窗口；**所有模板与自定义模板均提供「支持 1M 上下文」复选框**，勾选后上下文窗口写入 1,000,000（1M），不勾选沿用模板默认值；写入受管的 `[model_providers.<id>]` 与静态模型目录（`model_catalog_json`），API Key 仅保存在本机私有 SharedPreferences 并经进程环境变量传入，不写入 `config.toml` 或日志；保存后自动重启引擎生效；自定义厂商线程同样显示在侧边栏历史中 |
| 日志 | 设置 → 运行日志：读取所有历史日期的 Codex app-server 日志（`logs_*.sqlite`，全部条目）与应用日志（`files/applogs/app-YYYY-MM-DD.log`）；「选择日期…」日历弹窗 + 全部有日志日期芯片（显示当日错误数，如「错 75」）；时段筛选（全天 / 凌晨 0–6 / 上午 6–12 / 下午 12–18 / 晚上 18–24）；级别筛选（全部 / 警告与错误 / 仅错误）；顶部红色错误标注条「本时段标注错误 N 条」，点击只看错误；ERROR 红色、WARN 橙色带浅色背景与左侧色条，中文级别徽标（错误 / 警告 / 信息 / 调试 / 追踪），自动清除 ANSI 控制符，长消息可展开全文 |
| 设置 | 账户、退出登录、模型路由、运行日志、关于、**GitHub 仓库**（<https://github.com/kkkzheli/Codex-Android>）、**个人主页**（<https://github.com/kkkzheli>）、诊断与引擎自检 |
| 侧边栏 | ChatGPT / Codex 模式切换；新聊天、资料库（搜索全部对话与任务）、代码审查（未提交 / 基础分支 / 提交 / 自定义）、插件、财务（剩余用量）、更多（帮助文档 / 检查更新 / 关于 / 退出登录）；项目分组线程、最近列表、账户头像与菜单 |
| 更新 | 启动自动检查 + 手动检查：GitHub Releases 最新 APK 版本、npm `@openai/codex` 最新引擎版本；发现更新弹窗展示说明与下载入口；模型目录与额度始终实时来自 OpenAI 云端 |
| 多语言 | 英文（默认）、简体中文、繁体中文；资源文件 + 运行时文案全部三语 |
| 安全 | release 签名密钥保存在仓库之外（`../Codex-Android-keys/`）；release 构建 `debuggable=false`、R8 压缩与资源收缩；运行时校验签名证书 SHA-256，被二次打包时显示篡改警告页；引擎日志脱敏；`allowBackup=false`、仅 HTTPS；源文件与文档带 kkkzheli 水印 |

### 已知限制

- ChatGPT 模式里模型返回的图片资产（`image_asset_pointer`）暂未渲染为图片，仅显示文本回复；Codex 模式经 kzlphoneuse `generate_image` 生成的图片已内联显示。
- `/plan` 以提示词预填实现（Codex app-server 0.180.0 的 `thread/start`、`turn/start` 不接受 `collaborationMode` 参数）。
- 代码审查 / 压缩 / 设置目标等依赖运行中的 Codex 引擎；引擎未就绪时会给出明确错误提示。
- Computer Use、桌面内置浏览器、桌面原生沙箱、IDE 同步等桌面专有功能不包含在独立版中；手机上的网页操作通过 `kzlphoneuse` MCP 与 `kzldive` 实时模式调用系统浏览器、无障碍服务与应用实现。
- 云端 Browser Use 等 ChatGPT 应用（`codex_apps`）的授权与重新连接在 ChatGPT 网页（`chatgpt.com/plugins`）完成，应用内 `/mcp` 与工具卡片的“重新连接应用”会打开对应页面。
- 语音转文字需要已登录 ChatGPT 且网络可访问 `chatgpt.com`；不依赖设备自带语音识别服务。
- Fast / Ultrafast 提速档位由 OpenAI 模型目录与账号权限决定（模型菜单「速度」区块只显示官方下发的档位）；当前账号目录未下发档位时显示「未提供提速档位」，可改用较低推理强度提速，Fast 会消耗更多额度。
- 当前 Codex 模型目录的 `default_reasoning_summary = none`，官方接口只返回加密推理内容而不提供可读思考摘要；应用在思考阶段始终显示带星芒图标的「思考中」卡片，模型返回可读摘要时完整展示，无摘要时明确提示，不伪造思考链。
- 自定义模型厂商支持 **Responses 直连**、**Anthropic Messages 本机桥接**与 **OpenAI 兼容 Chat 本机桥接**；模型 ID、可用推理档位与上下文窗口以模板和厂商官方文档为准，可手动修改。推理强度档位按各厂商官方 API 匹配，不提供「关闭 / Off」档（如需关闭思考请由厂商控制台或官方参数控制）：OpenAI API / Anthropic / MiniMax 为低 / 中 / 高 / 超高 / 最高，DeepSeek / Kimi K3 / 智谱 GLM-5.3+ 为低 / 高 / 最高，Google Gemini 为极低(minimal) / 低 / 中 / 高，xAI Grok 4.6 为低 / 中 / 高 / 超高，Qwen3.8 为低 / 中 / 超高，Mistral Large 4 为低 / 中 / 高，OpenRouter 为低 / 中 / 高 / 超高 / 最高；厂商更新档位后可在模板基础上按官方文档调整。Anthropic Messages 桥接需要厂商支持标准 `tool_use` / `thinking` 流式协议与足够大的工具列表（Codex 会发送约 300+ 工具定义）；Chat 桥接的思维链与工具调用能力取决于厂商是否返回 `reasoning_content` 与 `tool_calls`。
- 模型 ID「一键填入」需要厂商提供模型列表接口且 API Key 有权限；若厂商未开放 `/models`（或返回格式特殊）会显示错误信息，仍可手动填写模型 ID。填入结果最多保留 30 个对话模型（优先模板与当前模型），其余可在字段中手动增删。
- 配置自定义厂商后会写入显式静态模型目录（本机 `models_cache.json` 优先，缺失时回退到 APK 内嵌的 Codex 0.180.0 官方目录），因此自定义模型不再触发「Model metadata not found」警告，同时引擎不再联网刷新模型目录；官方内置来源的模型列表可能停留在本机缓存 / 内嵌 0.180.0 目录。
- 设备码登录 UI 已接入，主要验证路径为浏览器 OAuth。

## 安装

需要 Android 10（API 29）及以上、arm64 设备。

```powershell
adb install -r Codex-Android-0.2.4-release.apk
```

- Debug 包：`Codex-Android-0.2.4-debug.apk`（与 release 包签名不同，二者互相覆盖安装前需先卸载）。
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
- 离线模型目录与基础指令资源位于 `app/src/main/assets/model_catalog/`（来自 Codex 0.180.0，Apache-2.0，见 `THIRD_PARTY_NOTICES.md`）。
- Release 签名：`keystore.properties`（`storeFile`、`storePassword`、`keyAlias`、`keyPassword`、`certSha256`）放在仓库外；未提供时 release 会回退到 debug 签名，仅供本地验证，请勿分发。

### 为什么是 `targetSdk 28` 和仅 arm64

- Codex 引擎二进制是 `aarch64-unknown-linux-musl`，所以只打包 `arm64-v8a`。
- PRoot 需要在应用私有目录里执行解压出的 Linux 程序；`targetSdk 28` 让 Android 10 上的 W^X / 执行限制保持兼容（与 Termux 等同类方案的通行做法一致）。

## 安全与隐私

- 签名密钥（`.p12` 与 `keystore.properties`）**不在仓库内**，由项目所有者 kkkzheli 单独保管；泄漏密钥或篡改包的说明见 `docs/`。
- `KkkzheliIntegrity` 在启动时校验 APK 签名证书 SHA-256，不一致时进入 `KkkzheliTamperedScreen` 并禁用功能。
- 登录凭据只保存在应用私有目录的 rootfs 内（`/root/.codex/auth.json`）；自定义厂商 API Key 仅保存在应用私有 SharedPreferences（`allowBackup=false`），启动引擎时通过进程环境变量传入，不写入 `config.toml`、日志或仓库；仓库与 APK 中不包含任何账号 token、聊天记录、家庭网络地址。
- 引擎日志在写入界面前做脱敏（Bearer、`access_token`、`refresh_token`、`id_token`、`api_key`、`authorization`、`password` 等）。
- `android:allowBackup="false"`；`usesCleartextTraffic="false"`，仅通过 `network_security_config` 对回环地址 `localhost` / `127.0.0.1` 放行明文（供本机桥接与测试使用），其余网络一律 HTTPS。
- 本项目不绕过 OpenAI 的地区、账号或付费限制，只使用标准 HTTPS 访问 OpenAI；网络可达性取决于你的网络环境（应用只沿用手机系统代理设置）。

## 许可证

- 本项目代码：**GNU GPL v3.0 或更高版本**（见 [LICENSE](LICENSE)）。
- 第三方组件与商标说明：见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
- 版本变更：见 [CHANGELOG.md](CHANGELOG.md)。
- 仓库：<https://github.com/kkkzheli/Codex-Android>（完善前保持 Private）。

> 再次声明：本项目为非官方个人项目，与 OpenAI 无关联；OpenAI、Codex 名称与图标归 OpenAI 所有。OpenAI 品牌规范。
