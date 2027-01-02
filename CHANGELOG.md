<!-- © 2026 kkkzheli — Codex for Android (kkkzheli) -->
# Changelog

本项目所有值得记录的变更都写在这里。格式参考 Keep a Changelog，版本号采用 `0.x.y`，`versionCode` 单调递增。

## 0.2.13 — 2027-01-02

**修复未连接代理或跳过 ChatGPT 登录时，自定义模型来源无法输入和发送消息的问题：引擎启动不再等待 ChatGPT 账户状态查询，自定义模型可立即就绪。** `versionCode 15`，`versionName 0.2.13`。

### Fixed — 离线或未登录时可正常使用自定义模型

- 引擎启动在 `initialize` 成功并完成本地初始化后立即进入就绪状态，不再等待 `account/read`；此前在代理不可用、未登录或残留旧 ChatGPT 凭证时，该查询会因 `workspace routing discovery timed out` 超时并导致整个引擎启动失败、输入框保持禁用。
- 账户状态改为后台异步刷新：查询失败只记录警告日志，不影响引擎就绪与会话输入；成功时仍照常更新登录状态、账户标签、用量与 ChatGPT 模式。
- 跳过登录与已保存 ChatGPT 凭证但未连接代理两种场景下，均可直接选择已配置的自定义模型来源输入并发送消息，无需先登录 ChatGPT。

### Tests

- 单元测试 428 项全部通过，新增覆盖：引擎启动不等待未返回的 `account/read` 请求，仍能成功进入就绪状态。

## 0.2.12 — 2027-01-01

**修复重新登录 ChatGPT 后模型列表显示「暂无可用模型」：自定义来源的静态模型目录不再覆盖官方云端目录，ChatGPT / OpenAI 模式恢复实时云端模型列表；内置 gzip 模型快照正确解压。** `versionCode 14`，`versionName 0.2.12`。

### Fixed — ChatGPT / OpenAI 模型列表为空

- 仅在当前模型来源为自定义厂商时写入 `model_catalog_json` 静态目录；当前来源为 ChatGPT / OpenAI 时从 `config.toml` 移除该配置并清理静态目录文件，让 Codex 重新使用按账号套餐下发的实时云端模型目录，免费/付费套餐变化与模型增删继续实时同步。
- 修复生成自定义来源静态目录时未解压 gzip 压缩的内置官方模型快照的问题：现在按文件头识别并解压 gzip 资源，静态目录同时包含官方模型元数据与隐藏的自定义模型元数据，自定义模型不再缺少基础指令与元数据。
- 启动引擎、保存或删除自定义来源、在 ChatGPT / OpenAI 与自定义来源之间切换时，均按当前来源更新配置；自定义来源继续使用静态目录避免「Model metadata not found」警告，切回 ChatGPT / OpenAI 后恢复云端目录。

### Fixed — 界面自检

- 输入框底部的权限模式与模型标签改为按可用宽度弹性分配并收紧内边距，修复系统字体放大（如 1.15 倍）时「完全访问权限」「6 Luna 中」等标签被截断为省略号的问题。

### Tests

- 单元测试 427 项全部通过，新增覆盖：ChatGPT 为当前来源时不写入静态目录并清理旧目录文件、保留自定义来源定义；gzip 压缩模型资源正确解码。

## 0.2.11 — 2027-01-01

**斜杠命令改为真实执行并支持原生计划模式；更新下载支持断点续传、缓存复用与速度/剩余时间显示；输入框命令颜色与命令面板统一；更多弹性动画。** `versionCode 13`，`versionName 0.2.11`。

### Changed — 斜杠命令真实执行

- 斜杠命令不再把占位提示词预填进输入框：从命令面板点选或直接发送命令都会执行对应操作，已输入的参数原样传给命令；生成回复期间也可通过发送/追加按钮直接执行命令，不会被当作普通内容发送。
- `/plan` 接入 app-server 原生协作模式：无参数时切换计划/默认模式，附带说明时进入计划模式并立即发送说明，支持 `on` / `off` / `exit` / `default` 等控制词；计划模式期间输入框显示可点击退出的状态条，重开线程会从恢复结果还原计划模式状态；普通回合会随当前模式携带 `collaborationMode` 参数。
- `/model` 无参数打开模型选择面板；`/model <名称或 ID>` 直接匹配当前来源模型并切换，未找到时给出提示并说明可用 `/model` 打开模型列表。
- `/goal`、`/kzlphoneuse`、`/loop` 缺少参数时弹出参数输入框，带校验错误提示与执行按钮；`/loop` 额外提供「停止循环」「循环状态」快捷按钮；`/goal`、`/kzlphoneuse` 发送空参数时给出用法提示而不再静默或预填。
- `/kzlphoneuse` 与 `/kzldive` 在无障碍未开启时记住待执行任务并弹出权限引导，开启无障碍或回到应用后自动继续执行，不再把整段提示词塞进输入框；紧急停止会清除待执行任务。
- 加号菜单中的「目标」改为打开目标输入框，「计划模式」改为直接切换原生计划模式；不再向输入框插入前缀文案。

### Fixed — 输入框命令高亮颜色

- 输入框斜杠命令高亮颜色与命令面板保持一致：普通命令为蓝色、两个内置 MCP 命令（`/kzldive`、`/kzlphoneuse`）为紫色，共用同一套紫色常量；输入中的部分命令名也会根据匹配结果选择对应颜色，正文中出现的已知命令同样按类型着色。

### Changed — 一键更新体验

- 重写应用内 APK 下载核心：保留 `dest.part` 临时文件，重试或重新下载时发送 `Range: bytes=N-` 并通过 `Content-Range` 校验续传起点；服务端忽略 Range 返回 200 时自动从头重写，返回 416 时若残留文件已是完整 APK 则直接复用；瞬时网络/服务端错误（408、429、5xx、IO 中断、未完成下载）自动退避重试，永久错误（无效 APK、非法地址等）不重试。
- 已下载完成的 APK 会在重新检查更新或重启应用后直接复用，更新弹窗主按钮显示「安装」而无需重新下载；新版本发布时自动清理旧版本的 `.apk` / `.part` 残留文件；安装包校验失败时删除无效文件。
- 更新弹窗新增实时下载速度与剩余时间显示，进度条改为弹簧动画；下载/完成/错误区块使用展开淡入动画，进入下载或出错状态时自动滚动到进度区域；中断提示会说明已保留进度并可从断点继续，重试按钮相应显示「继续下载并安装」。

### Changed — 弹性动效与交互细节

- 错误提示条与信息提示条改为弹簧展开/收起并淡入；滚动到底部胶囊使用缩放淡入淡出；回合状态箭头弹性旋转、详情区域弹簧展开。
- 命令面板改用 `LazyColumn` 并为条目添加弹簧重排与淡入淡出；计划模式状态条、附件行使用弹簧展开/收起；输入框容器随内容高度平滑变化；圆形发送/停止按钮背景色与图标色使用弹簧色彩过渡。
- 侧边栏导航、线程与会话列表条目添加弹簧重排动画和按压缩放反馈；代码审查弹窗的可选输入框、更多弹窗操作行、上下文占用进度条与更新弹窗按钮均加入相应动画反馈。

### Tests

- 单元测试 425 项全部通过，新增覆盖：斜杠命令参数分类与真实分派、参数校验、碰撞与模糊匹配、`collaborationMode` 请求与响应通知解析、断点续传/重试/永久错误/416 恢复/Content-Range 解析、输入框普通命令与内置 MCP 命令高亮类型。

## 0.2.10 — 2027-01-01

**检查更新后直接在应用内从 GitHub 下载 APK 并自动调起系统安装器；修复斜杠命令选择后的光标位置，并为命令、链接、行内代码与提及增加输入高亮。** `versionCode 12`，`versionName 0.2.10`。

### Changed — 应用内直接下载并安装更新

- 更新弹窗的主操作改为「直接下载并安装」：点击后在应用内从 GitHub 直接下载 Release APK，下载完成后自动打开系统安装器，无需访问浏览器或 GitHub 官网；已下载完成或中断后可再次点击「安装」重试。
- Release 资产选择优先匹配 `Codex-Android-<版本>.apk` 标准安装包，其次排除名称含 `debug` 的包，最后回退任意 `.apk`；Atom 回退路径复用统一的标准 APK 地址构造。
- 下载过程校验最终字节数与 `Content-Length`，发现截断时提示下载未完成并删除临时文件；未找到可直连 APK 时不再自动跳转浏览器，改为在弹窗内提示稍后重新检查。
- 手动检查发现更新后自动关闭「更多」弹窗并展示更新弹窗；仅检测到新提交、尚无 Release 安装包时主按钮改为「重新检查」，并明确提示发布 Release 后可在应用内直接下载并自动安装。
- 存在可直连 APK 时隐藏“在浏览器查看发布页”的次要链接，仅在没有直接安装包时保留。

### Fixed — 斜杠命令选择后的光标位置

- 输入框改用带选择范围的 `TextFieldValue` 管理文本：从命令面板选择命令后，输入光标自动移动到整条命令（含参数或末尾空格）之后，不再停留在斜杠或旧位置；面板选择同时发送显式的光标置尾请求，即使命令文本未变化（例如已有参数时再次点选）也会把光标移到末尾；发送清空、语音转写等其他程序化改写同样落到文本末尾，同时保留输入法组词状态。

### Added — 输入框特殊文本高亮

- 输入框实时高亮特殊内容：斜杠命令为淡紫色加粗（开头正在输入的查询与正文中已知命令均可识别），HTTP(S) / www 链接为蓝色下划线（自动排除中文标点与多余尾随标点），`行内代码` 为金色等宽并带轻微底色，`@uploads/…` 等 `@` 提及为橙色；普通路径如 `/root/workspace` 与邮箱地址不会被误判。

## 0.2.9 — 2027-01-01

**斜杠命令模糊搜索、kzldive 悬浮窗目标/阶段摘要、分段时间思考统计、精简 Token 显示、真实麦克风音量声纹、Android 17 SDK 兼容与弹性动效。** `versionCode 11`，`versionName 0.2.9`。

### Added — 交互与显示

- 斜杠命令面板支持模糊搜索：除前缀外，还能命中命令任意位置的子串（例如 `/dive` 命中 `/kzldive`）与乱序字符；匹配结果按精确 > 前缀 > 子串 > 顺序子序列 > 乱序字符排序，同级保持面板原有顺序；发送时仍只执行精确命令，未改变命令语义。
- 思考链卡片按段统计耗时并实时显示，保留一位小数：思考中显示「正在思考 X.X秒」并每 100ms 刷新，完成后显示「已思考 X.X秒」；协议层记录推理段开始时间、完成时间与可选显式耗时，兼容流式增量创建与中途补全。
- Token 消耗统一精简显示：达到 1,000 后使用 `k`，达到 1,000,000 后使用 `M`，达到 1,000,000,000 后使用 `B`，保留一位小数并省略末尾 `.0`；覆盖回合状态行、上下文与用量弹窗、财务日志及系统悬浮窗。
- 语音输入声纹波形改为由真实麦克风音量驱动：每块录音计算 RMS，归一化后按起音快、释放慢平滑，再叠加居中包络与流动相位驱动 28 根条纹，安静时收缩、大声时明显起伏。

### Changed — 悬浮窗与动效

- kzldive / kzlphoneuse 系统悬浮窗改为概括句子展示当前目标与正在完成的阶段（如「正在完成：整理相册 · 读取屏幕确认下一步」）；仅响应回合/条目等结构性事件，忽略高频 `next_event` 监听轮询工具、流式增量与进度刷新，不再被原始工具名或监听事件覆盖；语音转写更新目标，阶段只在存在可执行工具时推进，摘要未变化时不重复写入。
- 新增弹簧按压缩放反馈，覆盖输入框按钮、模型/权限标签、项目与上下文胶囊、会话头部按钮、滚动到底部按钮、菜单项与斜杠面板条目。
- 弹出菜单与斜杠面板入场加入弹性缩放、淡入与内容尺寸过渡；会话消息列表加入淡入、淡出与弹性重排；思考卡片展开/收起、箭头旋转与发送按钮切换使用弹簧动画。

### Changed — Android 17 与构建工具链

- 构建工具链升级至 Android 17 SDK（`compileSdk = 37`）、Android Gradle Plugin 9.1.1、Gradle 9.3.1、Kotlin 2.2.10，启用 AGP 内置 Kotlin 支持并移除旧 `kotlinOptions` DSL。
- 最低系统要求保持 Android 10（API 29），`targetSdk = 28` 继续用于保持 PRoot 在应用私有目录执行 Linux 程序的兼容性；应用可运行于 Android 10–17，仅打包 `arm64-v8a`。

## 0.2.8 — 2027-01-01

**登录页支持跳过登录并直接使用自定义模型来源；更新弹窗只显示提交标题，且不再提示当前构建已包含的提交。** `versionCode 10`，`versionName 0.2.8`。

### Added — 跳过登录，使用其他模型

- 登录页新增「跳过登录，使用其他模型」按钮与说明：不登录 ChatGPT / OpenAI 即可进入会话，直接使用已配置的 DeepSeek、Claude、Gemini 等自定义模型来源；跳过选择保存在本机，重启后直接进入会话。
- 跳过登录时自动沿用上次选择的自定义来源；尚未配置任何自定义来源时自动进入「模型路由」引导添加，保存首个自定义来源后自动设为当前来源。
- 未登录状态下禁用 ChatGPT 模式并提示先登录；设置页账户区提供「登录 ChatGPT / OpenAI」入口，可随时返回登录页；登录成功后自动退出跳过模式。

### Fixed — 更新提示

- 更新弹窗中的 GitHub 提交更新只显示提交标题（首行），避免多行提交说明撑满弹窗。
- 更早的提交不会在升级后重复弹出更新提示：只有提交时间晚于当前构建时间的更新才会通知。

## 0.2.7 — 2026-12-31

**新增模型调用日志与费用估算（含 DeepSeek 峰谷计价、缓存输入构成、估算速度）；检查更新新增 GitHub main 推送检测、Atom 回退与 GitHub APK 应用内直接下载/安装。** `versionCode 9`，`versionName 0.2.7`。

### Added — 模型调用日志与费用估算

- 每次 Codex 模型请求（`thread/tokenUsage/updated` 的 `last` 用量）自动记录一条日志：模型名、供应商、推理强度、新增输入 / 缓存读 / 缓存写 / 输出（含推理子集）、真实消耗 Token、请求耗时与估算输出速度（tok/s，输出 ≥ 200 且耗时 ≥ 1 秒时计算，按回合/工具事件间隔估算并明确标注为估算）、时间与线程。
- 内置 285 个模型价格表（包含 Claude / GPT / DeepSeek / Gemini / GLM / Kimi 等）与多级匹配回退（精确 → 去掉供应商前缀 → 去掉 `-pro/-flash/-high` 等变体后缀 → 去掉日期后缀 → 关键词）；按百万 Token 单价拆分输入、输出、缓存读、缓存写四项估算费用（USD）。
- DeepSeek 峰谷计价：识别 `deepseek-v4+` / `deepseek-flash` / `deepseek-pro` 系列，已知官方及中转地址（`api.deepseek.com`、`aliyuncs.com` 等）在高峰时段（北京时间周一至周五 09:00–12:00、14:00–18:00，排除 2026–2027 法定节假日）按 2 倍、空闲时段按官方价 5 折计价；每条日志标注「高峰 / 空闲」，详情展示时段说明与当前生效单价。
- 「剩余用量 / 财务」弹窗新增「模型调用日志」入口：汇总请求数、估算总费用、缓存命中率、真实消耗 Token、平均速度；支持「请求日志 / 模型 / 供应商」三个标签与点击聚合行筛选；单条详情展示 Token 用量构成（缓存输入占比、推理输出占比）、费用明细与单价、耗时、估算速度与价格表匹配项；日志持久化最多 500 条，支持一键清空。
- 费用仅为估算，不是供应商实际账单；第三方数据许可声明见 `THIRD_PARTY_NOTICES.md`。

### Added — GitHub 更新检测与 APK 应用内下载安装

- 检查更新不再只查 Release 且不再依赖 ChatGPT 登录：应用启动、回到前台与每 10 分钟自动检查 GitHub `kkkzheli/Codex-Android` 最新 Release、GitHub `main` 最新提交（识别新推送）及 npm `@openai/codex` 引擎版本；手动「检查更新」始终显示结果。
- GitHub API 匿名限流（403）时自动回退到 `releases.atom` 与 `commits/main.atom` 订阅源，仍能检测新提交与新版本，并按 Release 资产命名规则生成 APK 直链。
- 检测到新 Release 时可在应用内直接下载 APK：仅允许 HTTPS GitHub 域名、逐跳校验重定向、校验 ZIP/APK 文件头与最小体积、支持进度显示与后台下载；下载完成后通过 FileProvider 调起系统安装器，未授予「安装未知应用」权限时先跳转授权页并在返回前台后自动继续安装。
- 新推送但尚未发布 Release 时，「更新」弹窗展示提交 SHA、时间与提交说明，并可跳转 GitHub 查看；已忽略的 Release 版本不会每 10 分钟重复弹窗，手动检查仍可再次看到。

### Added — 自定义供应商模型同步与余额

- 每次 Codex 启动时并行联网拉取每个自定义供应商的 `/models`，与已保存列表合并（保留仍在线的已有模型、追加新模型、保底保留手动添加的模型），仅在有变化时写回本地并记录脱敏日志；查询失败保留原列表。
- 新增 `ProviderBalanceFetcher` 与多厂商余额 / 订阅额度解析：DeepSeek、Moonshot / Kimi、Kimi Code（订阅窗口 + 到期/重置时间）、MiniMax 余额与 Token Plan、智谱 GLM 配额与订阅、OpenRouter、OpenAI（旧版 credit grants 与 Admin Key 组织成本）、Anthropic Admin Key 成本报表及通用中转站 billing 接口；不支持的厂商给出明确说明，普通按量计费只显示官方接口提供的余额并注明不提供累计消耗。
- 模型选择弹窗的供应商行 / 当前自定义模型页显示紧凑余额行（支持手动刷新）；「剩余用量」弹窗新增「模型供应商余额」分节，展示余额 / 已消耗 / 套餐各时间窗口剩余额度、重置时间与到期时间，并随启动、回前台、保存供应商与每 5 分钟自动刷新（60 秒节流）。

### Added — 无障碍保活与斜杠命令 / 技能

- 新增 `AccessibilityKeeper`、前台守护服务 `AccessibilityGuardService`、开机/覆盖安装/唤醒广播接收器：一次性 ADB 授予 `WRITE_SECURE_SETTINGS` 后，清理后台或强行停止后数秒内自动把 Codex 无障碍服务写回系统列表并恢复守护。
- 无障碍权限弹窗改为按需：仅当调用 `/kzlphoneuse` 或 `/kzldive` 且尚未开启无障碍时弹出，授权成功后自动关闭；不再在进入应用时索取。无障碍引导页补充自动恢复说明、ADB 授权命令复制与守护开关。
- 斜杠命令新增循环执行 `/loop <间隔> <任务>` / `/loop stop` / `/loop status`、技能 `/skills`、`/init`、`/fork`、`/diff`、`/permissions`、`/approvals`、`/apps`、`/copy`、`/feedback`、`/plugins`、`/resume`。
- 新增技能面板：查看引擎技能列表与作用域、通过 `$skill-creator` 创建技能、`$skill-installer` 或 GitHub 仓库 / 子目录链接一键安装技能（`main` / `master` 自动回退），点击技能插入到输入框。

## 0.2.6 — 2026-12-31

**模型列表改为跟随 OpenAI 云端账号 / 订阅套餐实时同步（不再写死）：登录 / 登出、回到前台、每 5 分钟、`account/updated` / `model/rerouted` 通知与模型不可用报错都会触发刷新；ChatGPT 模式模型列表独立刷新；模型选择弹窗新增 ⟳ 手动刷新与「套餐 · 已同步云端 HH:mm」状态行；修复切换模型来源（ChatGPT/OpenAI ↔ 自定义厂商）时重新弹出全屏启动过渡界面，改为静默重启且不再闪现空模型列表；README 新增英文版。** `versionCode 8`，`versionName 0.2.6`。

### Added — 模型目录实时云端同步

- 模型选择器不再使用写死的模型清单：`model/list` 返回的按账号套餐（free / plus / pro）过滤的云端目录即列表来源，套餐升级、模型新增 / 更名 / 下线会随云端同步出现在列表或消失。
- 新增同步时机：引擎就绪与登录成功后、登出后、应用回到前台（ON_RESUME）、每 5 分钟自动同步（对齐 codex-rs `models-manager` 的 300s 云端目录 TTL）、引擎 `account/updated` 通知（套餐/工作区变更）、`model/rerouted` 通知、以及发送/回合报错指向「模型不可用 / 套餐不含 / 需升级」时自动刷新；并发去重，通知与报错触发有 30 秒节流。
- 模型选择弹窗新增 ⟳ 手动刷新按钮与一行三语状态（如「套餐 free · 已同步云端 20:08」「正在从 OpenAI 云端同步模型列表…」）。
- ChatGPT 模式（`/backend-api/models`）新增轻量模型刷新，不在通知/定时触发时整页重载会话列表。
- 新增 `ModelSyncRules` 及其单元测试；模型目录同步逻辑补齐日志（不记录任何凭据）。

### Fixed — 切换模型来源不再重弹启动界面

- 修复在会话中切换模型来源（ChatGPT/OpenAI ↔ 自定义厂商）时重启引擎导致 `bootStage=EngineStarting`、全屏启动过渡界面重新盖住当前会话的问题：此类会话内重启（切换来源、保存/删除来源）改为静默重启（`silentEngineRestart`），启动过渡屏不再出现，仅保留顶部的「已切换模型来源」提示；真正的冷启动与失败重试仍显示启动过渡屏。
- 修复切换来源时提前刷新模型与引擎关闭竞态而短暂显示「暂无可用模型 / 未选择」的问题：需要重启时由重启完成后的引擎统一刷新模型目录。

### Docs

- README 新增完整英文版 `README.en.md`，中英文首页顶部均有 `简体中文 | English` 切换链接；GitHub 仓库 About 更新为中英双语简介。

## 0.2.5 — 2026-12-27

**重做 Token 监测与上下文统计（多厂商计费拆分、1M 模型窗口与 95% 引擎有效上限分别显示、每轮缓存/推理明细），自定义厂商关闭 `codex_apps` 云端应用工具（DeepSeek 新对话首请求约 190K → 14.5K Token）；新增附件内联卡片、录音波形、kzlphoneuse 无障碍操控与 kzldive v2 实时监听、GPT Image 2.6 生图、系统悬浮窗（拖动 / Token / 紧急停止 / 防闪跳）与每轮时间 Token 统计；启动图标留白调整（0.62 → 0.45）；修复切换对话旧 phone-use 任务继续后台操控、紧急停止、上下文统计残留等问题。** `versionCode 7`，`versionName 0.2.5`。

### Added — 多厂商 Token 计费拆分与上下文监测重做

- 新增 `TokenAccounting` / `TokenBreakdown`：按 Codex/OpenAI Responses 语义统一拆分为**新增输入（fresh）= 输入 − 缓存命中 − 缓存写入**、**缓存命中（cache read）**、**缓存写入（cache write）**、**输出（含推理）**、**推理（输出子集，不重复计费）**、**合计 Token** 与**缓存命中率**；兼容 `cachedInputTokens` / `cacheWriteInputTokens` / `cacheCreationInputTokens`、snake_case 与 Anthropic 风格字段别名。
- 上下文占用改为按「模型窗口（自定义厂商配置，例如 DeepSeek 1,000,000）」计算比例，弹窗同时注明「引擎有效上限 950,000 (95%)」及引擎预留说明，不再把 1M 模型显示成 950K。
- 上下文弹窗重做：模型窗口 / 引擎有效上限 / 当前已用 / 占用比例与进度条 / **最近一次请求明细**（新增输入、缓存命中及命中率、缓存写入、输出含推理、推理、合计）/ **本对话累计明细** / 固定系统提示与工具前缀说明；Token 统计页的上下文占用改按最近一次请求 `last` 而非累计 `total` 计算，并展示同样的计费拆分。
- 每轮对话状态行显示「Token · 缓存 N%」，展开后显示新增输入 / 缓存命中（含命中率）/ 缓存写入 / 输出（含推理）/ 推理 / 合计；`TurnMetricsStore` 持久化缓存与推理字段并向下兼容旧数据；补齐 `TokenAccountingTest`、解析/Reducer/存储单测。
- 修复每轮 Token 差值在未预置累计基线时（加载的非首轮线程）首个事件丢失的问题：改用「累计 − 本次请求」推导基线，并同步计算缓存/推理差值。
- **自定义厂商启用 `-c features.apps=false`**：自定义（第三方）模型来源下自动关闭 ChatGPT 云端 Apps（`codex_apps`，原会注入约 330 个工具定义、约 190K Token 的固定提示前缀），真机 DeepSeek 新对话首请求由 `190,370` Token / 占 950K 窗口 20% 降至约 `14,525` Token / 占 1M 窗口 1%；切换到 ChatGPT 官方来源时自动恢复并重启引擎生效。

### Fixed — 发现的问题修复

- 切换到新对话/其他线程时，若存在由悬浮窗跟踪的 kzlphoneuse/kzldive 回合，会先中断该旧回合并清理悬浮窗请求再切换，避免旧回合继续在后台操控手机而悬浮窗不再更新（真机验证：切到新聊天后日志记录停止并中断，旧线程不再产生请求）。
- 紧急停止改为优先中断当前可见回合，否则回退到跟踪中的悬浮窗回合，避免切换对话后无法停止旧任务或误停新对话的回合；`remember` 改为 `rememberSaveable` 保留悬浮窗授权→录屏授权链路。
- 修复悬浮窗完成提示的会话计时恒为 0（`lastVisible` 在渲染前被覆盖）、新会话在 4 秒完成提示期间启动被旧提示遮挡、服务未真正启动/失败启动时误显示「当前任务已完成」并清空 phone-use 悬浮窗状态的问题。
- 悬浮窗监听显示变化（旋转/分辨率变化）重新夹紧屏幕范围，避免紧急停止按钮被挤出屏幕。
- `/kzlphoneuse` / `/kzldive` 等斜杠命令支持全角空格（U+3000）与制表符分隔；命令面板点选保留已输入参数；有任务进行中时拒绝注入新的 phone-use/kzldive 提示；发送提前返回不再泄漏 `pendingPhoneUsePrompt`。
- 删除/归档从首页发起的对话时正确回到首页（同时比较 `threadView.threadId`）。
- 修复繁体中文界面「正在壓縮上下文…」提示在压缩完成后不自动清除。
- 修复自然语言「kzldive 停止 / kzldive stop」被误判为启动 kzldive。

### Fixed — `/kzlphoneuse` 被误判为 `/goal` 与新对话上下文统计残留

- 修复输入 `/kzlphoneuse`（无参数）发送时弹出「用法：/goal 目标描述」提示、无法进入手机操控的问题：补参数提示仅针对 `/goal`，`/kzlphoneuse` 无参数时正常预填手机操控提示语并可继续发送。
- 修复在首页输入区发起的对话中点击「新聊天」后，输入框上方仍保留上一对话的上下文占用统计且不更新的问题：新建对话/返回空白首页时统一清空当前会话视图、上下文统计与悬浮窗 Token，并仅在当前存在会话视图时显示上下文芯片。

### Changed — 悬浮窗交互升级（可拖动 / Token / 紧急停止 / 无缩放刷新）

- 悬浮窗按模式区分：仅 kzldive 实时模式显示波动监听图标；kzlphoneuse 模式不显示任何前置图标。
- 悬浮窗支持触摸拖动（移动后自动夹紧在屏幕可见范围内，位置跨显示保留），窗口尺寸变化/刷新时自动重算边界，紧急停止按钮不会再被挤出屏幕。
- 悬浮窗底部实时显示当前对话累计 Token（如 `00:07 · 190,319 tokens`，随 `thread/tokenUsage/updated` 更新）。
- 新增红色圆形 `■` 紧急停止按钮：点击立即中断当前回合（`engine.interrupt`），若 kzldive 正在运行则同时停止前台服务，悬浮窗/提示显示「⏹ 已紧急停止」。
- 悬浮窗改为固定宽度 + 固定行数布局，任务概要文字更新使用 160ms 透明度淡入而非重建布局，刷新概要时不再出现缩放/闪跳。
- 修复从首页发起的新会话切到设置或其他页面再返回时对话内容消失（上下文统计仍在）的问题：从非会话页面返回首页输入区时保留当前会话。

### Changed — 系统悬浮窗常驻进度与计时 + 每轮对话时间 / Token 实时统计

- 悬浮窗使用系统级 `TYPE_APPLICATION_OVERLAY`（`SYSTEM_ALERT_WINDOW`，独立于 Activity），kzlphoneuse 打开其他应用时仍置顶常驻：真机实测在计算器中执行 `1+2` 与 `9×9` 全程悬浮窗不消失，仅任务完成/停止后收起；系统安全页面（如无障碍设置）按 Android 策略自动隐藏。
- 悬浮窗新增计时器（`mm:ss`，每秒刷新，完成时冻结为总耗时），工作/监听期间波动动画持续；任务结束显示「✓ 当前任务已完成」及用时。
- 每轮对话状态行新增常驻元信息：开始时间（当天 `HH:mm`，跨天带日期）、耗时（运行中按秒实时跳动，完成后显示服务端耗时）、本轮 Token 消耗（按 `thread/tokenUsage/updated` 的累计 `total` 相对本轮基线逐请求实时计算差值）；用户消息气泡下方同步显示时间。
- 新增 `TurnMetricsStore` 持久化每轮时间/耗时/Token 到应用私有 SharedPreferences，重开线程后仍可恢复；补齐 reducer、格式化和存储单测。

### Added — 附件在输入框内联显示（文档类型 / 图片缩略图）

- 新增 `ComposerAttachment` 数据模型与纯函数 `composeMessageText`：附件从「在输入框插入 `@uploads/xxx` 纯文本」改为独立附件列表，发送时再把 `@uploads/<name>` 引用合并进消息文本，引擎解析方式不变。
- 输入框上方渲染附件卡片：图片显示缩略图（从已复制到工作区的本地文件按比例降采样解码，不新增图片加载库依赖），文档显示类型徽标（扩展名大写）+ 文件名，均可点击删除。
- `attachWorkspaceFile` 复制文件后记录 mimeType、显示名与本地路径，不再污染输入文本；`send()` 允许「仅附件、无文字」发送，发送成功后清空附件、失败时保留以便重试。
- 新增 `ComposerAttachmentTest`：覆盖消息文本合并（空文本 / 纯附件 / 文本+附件）与图片识别、扩展名徽标逻辑。

### Changed — 麦克风录音行为与过渡动画

- 录音激活时：声纹波形铺满输入框（替代文字输入区），仅麦克风按钮变红作为唯一录音指示；发送键整体淡出消失（不再变成红色暂停键）。
- 录音结束：波形淡出、文字输入区淡入恢复，发送键淡入回来；麦克风颜色用 `animateColorAsState` 平滑过渡。
- 输入区用 `AnimatedContent`（淡入淡出）在「文字框 ↔ 波形」间切换，发送键用 `AnimatedVisibility` 过渡。
- 新增 `androidx.compose.animation:animation` 依赖。

### Added — kzlphoneuse 无障碍手机操控 MCP（phone use）

- 新增 `CodexAccessibilityService`（无障碍服务）：`tap` / `long_press` / `swipe`（手势）、`type_text`（写入聚焦输入框）、`back` / `recents`（全局导航）、`read_screen`（把当前屏幕 UI 层级转成文本：文本/类名/坐标/可点可滚标记，供模型决定点哪里）。需用户在「设置 → 无障碍」开启一次。
- `android_phone` MCP 升级并更名为 `kzlphoneuse`：`PhoneBridgeServer` 桥接新增上述工具；Python stdio MCP 脚本同步暴露 `tap/long_press/swipe/type_text/back/recents/read_screen/accessibility_status`，并保留原 open_url / open_app / clipboard / share / settings 等工具。
- 新增 `accessibility_status` 工具：无障碍未开启时返回 `enabled:false` 并提示用户开启，模型据此引导而非直接失败。
- Manifest 声明无障碍服务 + `codex_accessibility_config.xml`（可手势 / 可读窗口 / 上报 view id）；三语新增无障碍服务描述文案。
- 更新 `AndroidPhoneMcpTest`：断言新脚本含 tap / read_screen / type_text，并覆盖 kzlphoneuse 更名。

### Added — 无障碍授权引导（一键跳转系统授权页）

- 应用内新增无障碍授权引导弹窗：登录后若检测到 Codex 无障碍服务未开启，会说明 kzlphoneuse 需要该权限来点击/滑动/输入/读屏，并提供「去开启」一键跳转系统无障碍设置（华为机型直达 Codex 授权页）与「稍后」。
- 新增 `AccessibilityStatus`：解析 `enabled_accessibility_services`（兼容完整/短组件名），并在 `ON_RESUME` 时自动刷新授权状态；用户在系统页开启后返回，弹窗自动消失。
- kzlphoneuse MCP 新增 `open_accessibility_settings` 工具：模型调用 `accessibility_status` 得到 `enabled=false` 时可直接拉起系统无障碍设置页并提示用户授权。
- 新增 `AccessibilityStatusTest` 覆盖服务列表解析。
- 「去开启」优先跳转 Codex 专属无障碍详情页（`android.settings.ACCESSIBILITY_DETAILS_SETTINGS` + 组件 extra，Android 13+ 及部分厂商机型支持），不支持时自动回退系统无障碍列表页。

### Added — GPT Image 2.6 内置生图（含免费账号回退与对话内联显示）

- 修复「不具备生图能力 / 无法调用 gpt-image-2-6」：
  - 新增 `kzlphoneuse.image_capability` 工具：生图前检查当前文本模型/来源是否具备生图能力（OpenAI GPT 模型可用；DeepSeek 等自定义纯文本模型返回 `supported:false` 并提示切换 GPT 模型），`generate_image` 内部再次校验，避免纯文本模型被要求生图时静默返回文字。
  - 新增 `kzlphoneuse.generate_image` 工具与 `ImageGenerationClient`：优先调用 ChatGPT 托管的 Codex 图片接口（`/backend-api/codex/images/generations`，默认 `gpt-image-2.6-sunburst`，可选 `gpt-image-2.6-flare`、尺寸、质量、透明背景），生成结果保存到 `/root/workspace/generated/`。
  - 免费 ChatGPT 账号在 Codex 图片接口会固定返回 403 `Forbidden`（Codex 生图按套餐限制）；遇到 403/404 时自动回退到 ChatGPT 网页端 Images 2.6 生图链路（`/backend-api/f/conversation` + `system_hints:["picture_v2"]`、Sentinel/PoW、conduit token、`image_asset_pointer` 解析与签名下载），真机免费账号实测可成功生成 PNG（约 14 秒 / 685KB）。
  - 对话窗口内联显示生成图：MCP 工具结果只返回图片路径（此前 base64 会被 Codex app-server 当文本截断），App 在 `kzlphoneuse · generate_image` 工具卡片里直接读取本地文件并渲染大图（兼容旧版转义 JSON 结果），无需点开折叠详情。
  - 新增 `ImageGenerationClientTest`、`ImageCapabilityTest`、`ChatGptImageParsingTest`、`GeneratedImageNameTest` 覆盖模型别名、能力判定、资产指针解析、路径安全与旧结果兼容。

### Added — kzldive v2 实时监听 + 屏幕流 + 实时操控

- 新增前台服务 `KzlDiveService`：通过 MediaProjection 持续捕获屏幕（约 2.5 fps、最长边 720px JPEG，原子写入 `/root/workspace/kzldive/latest.jpg`）并持续监听麦克风（16kHz PCM、能量 VAD 自适应噪声底、0.7 秒静音断句、最长 15 秒），每段语音经 ChatGPT `/backend-api/transcribe` 转写后写入实时事件流。
- 新增 `KzlDiveState` 事件/帧状态机：语音转写 `voice` 事件、转写失败 `voice_error` 事件、最新帧序号/时间、错误与语音活跃状态；支持按事件 id 长轮询（`waitForEvent`）。
- 新增内置 `kzldive` MCP（`KzlDiveMcp` + `kzldive_mcp.py`）：`start_session`（自动弹出系统屏幕录制授权框并等待用户允许）、`status`、`next_event`（长轮询语音指令）、`get_frame`（最新帧 JSON + 压缩到 64KB 限额内的 JPEG 图片）、`stop_session`；`AGENTS.md` 指导模型在会话激活期间持续「听指令 → 读屏/看图 → 用 kzlphoneuse 操作 → 继续监听」的实时循环。
- 新增 `KzlDiveConsentHost`（运行时麦克风权限 + MediaProjection 授权回调）与会话输入框上方的实时监听状态条（脉冲红点 +「kzldive 实时监听中」+ 停止按钮）；前台通知含停止操作。
- Manifest 增加前台服务/媒体投影/麦克风/通知权限与 `KzlDiveService` 声明。
- 真机验证（旧设备 Android 10）：授权后 `active=true`、`audio_active=true`、屏幕帧持续刷新（13KB JPEG，`get_frame` 回传 17.5KB base64）；播放测试语音「Open settings please」后成功产生 `voice` 事件 `"Open settings please."`；`stop_session` 后服务与音频线程正常停止。
- 新增 `KzlDiveStateTest`、`KzlDiveMcpTest` 覆盖事件环、长轮询、帧元数据与 MCP 配置合并。

### Fixed — 上下文压缩后占用比例不下降 / 压缩提示卡住

- 根因：`thread/tokenUsage/updated` 同时带 `total`（整条线程累计 token）与 `last`（最近一次请求的 token），原实现用累计 `total` 计算上下文占用并使 `thread/compacted` 后的刷新带「只增不减」保护，导致压缩成功后比例不会下降。
- `ThreadTokenUsage` 新增 `lastTotalTokens` 等最近一次请求字段与 `contextTokens`（优先用 `last`，回退 `total`）；上下文菜单、状态对话框与顶栏「上下文 N%」全部改用 `contextTokens`。
- 修复新会话创建后 `screen.threadId` 仍为 `null` 导致 `thread/tokenUsage/updated` 被过滤、不显示上下文芯片的问题（按 `threadView.threadId` 匹配当前线程）。
- 压缩完成提示不再卡在「正在压缩上下文…」：`thread/compacted`、`item/completed` 或 `turn/completed` 时清理提示并刷新用量；`turn/completed` 后的单轮用量也改用 `last`（最近请求）而非累计 `total`。
- 实测：同一旧线程上下文占用由错误的 39%（累计 379k / 950k）修正为真实 20%（最近请求 190k / 950k）；新 GPT 线程压缩前后均正确刷新（13k→15k/258k≈5%），压缩提示正常消失且不再残留。
- 更新 `UsageParsingTest`、`SessionReducerTest` 覆盖 `last` 用量与压缩后上下文缩小场景。

### Fixed — kzldive MCP 工具无法启动 / 1M 上下文开关 / 压缩实测

- **kzldive 无法启动**：`kzldive_mcp.py` 将 MCP 工具名 `start_session` / `status` / `next_event` / `get_frame` / `stop_session` 原样发给手机桥接，而桥接端点为 `kzldive_*`，导致引擎始终收到 `unknown tool: start_session`。现已加入工具名到桥接端点的映射；MCP 端到端实测 `start_session` 弹出系统录屏授权并返回 `active=true`、`status` 显示 `audio_active=true`、`get_frame` 返回文本+JPEG 图片内容、`stop_session` 正常停止。
- **1M 上下文开关**：模型厂商编辑弹窗新增「支持 1M 上下文」复选框（所有模板与自定义模板均显示）；勾选后上下文窗口写入 `1,000,000`（1M，模板默认更高如 1,048,576 时保留更高值），不勾选恢复模板默认值；摘要实时显示 `272K → 1M`。真机实测选择 OpenAI API 模板（默认 272K）勾选后保存，静态模型目录中 `gpt-6.3-astra` / `gpt-6.2-sol` 等 `context_window` 写为 `1000000`。
- **上下文压缩实测与百分比显示**：在 235,278 Token（24%）的大线程执行压缩后，用量事件更新为 50,858 → 8,166 Token（约 1%），压缩真实生效；上下文百分比改为四舍五入且非零时至少显示 1%（避免 0.86% 显示成 0%）。小线程压缩后上下文会停在约 12–15K 的 Codex 工具/系统提示基线，属于引擎行为。
- 新增 `ProviderTemplatesTest.one_million_context_toggle_enables_at_least_1m_for_all_templates`，并加强 `KzlDiveMcpTest` 断言 MCP 工具到桥接端点的映射。

### Changed — 压缩真实性、斜杠 MCP 命令、悬浮窗气泡、思考默认折叠

- **压缩不再提前显示「已压缩」**：`contextCompaction` 条目新增进行中 / 完成 / 失败状态；`item/started` 时显示「正在压缩上下文…」进度卡片（流光文字 + 百分比进度条 + 动态推进，直到 92% 等待真正完成），只有 `item/completed`、压缩轮 `turn/completed` 或 `thread/compacted` 之后才切换为「上下文已压缩」，失败时显示「上下文压缩失败」；「正在压缩上下文…」顶部提示也只在真实完成事件后清除。
- **斜杠命令新增两个内置 MCP**：`/kzldive` 与 `/kzlphoneuse`（面板与 `/help` 中显示，灰色两行小字说明用途）。`/kzldive` 直接发送启动实时监听的指令（再次执行可停止当前实时监听）；`/kzlphoneuse 任务描述` 发送无障碍手机操控指令（未授权时模型会调用 `open_accessibility_settings` 引导授权）。
- **kzldive 悬浮窗进度气泡**：开启 kzldive 时自动检查并跳转系统「显示在其他应用的上层」授权页（未授权返回会 Toast 提示）；授权后屏幕右上角显示深色圆角气泡，工作中显示波动的竖条动画与简短的当前任务概要（例如「kzldive 正在监听语音指令…」「正在执行 kzlphoneuse · tap」「正在生成图片…」，不包含思考过程），任务完成或停止监听时气泡显示「✓ 当前任务已完成」约 4 秒后消失/恢复监听文案。
- **思考过程默认折叠 + 桌面同款波光动画**：Codex 模式思考卡片与 ChatGPT 模式思考行默认折叠，隐藏思考内容，点击标题行才展开；思考中只显示星芒图标 +「正在思考…」流光波光动画（与桌面 Codex 相同的 ShimmerText 扫光效果），完成后显示「思考过程」可展开查看。
- 真机验证：`/kz` 弹窗正确展示两个命令与灰色说明；`/kzldive` 执行后自动弹出悬浮窗权限页 → 返回后弹出录屏授权 → 悬浮窗气泡显示实时任务概要与波动动画；停止监听后气泡显示「✓ 当前任务已完成」；压缩过程中显示「正在压缩上下文… 16%」进度卡片且思考默认折叠显示「正在思考…」，完成后才显示「上下文已压缩」。
- 无障碍引导弹窗补充提示：Android 会在「强行停止」应用、安装更新或部分厂商清理后台时自动关闭无障碍权限；建议允许 Codex 自启动、省电策略设为「无限制」并避免从最近任务划掉应用。实测普通返回/重新打开/后台被杀不会掉权限，`am force-stop`（等同于设置里的强行停止）会清零无障碍设置。
- **启动过渡页恢复**：已登录启动时若运行环境/引擎仍在准备，会全屏显示构建环境过渡页（Codex 标志 + 旋转进度环 +「正在准备运行环境」+ 已完成步骤与当前步骤流光 + 提示语），引擎就绪后淡出进入会话，避免输入框暂不可用时看起来像卡死。
- **无障碍防掉权限增强**：无障碍引导弹窗新增「后台保活」按钮，点击申请忽略电池优化（设备已豁免时打开应用信息页，便于设置自启动/省电策略）；应用存活期间若系统撤销无障碍，会自动重新弹出引导；Manifest 增加 `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`。

### Changed — 内置 MCP 高亮、kzlphoneuse 浮动气泡与自然语言触发

- **内置 MCP 紫色高亮**：`/kzldive` 与 `/kzlphoneuse` 在斜杠命令面板和 `/help` 中使用紫色（`#C792EA`）命令名与标题高亮，面板行不加背景框，用途说明保持灰色小字。
- **kzlphoneuse 同款悬浮窗气泡**：把悬浮气泡抽成 `KzlOverlayCoordinator`，由 kzldive 与 kzlphoneuse 共用；kzlphoneuse 工作回合（无需开启 kzldive）也会显示右上角进度气泡（波动竖条动画 + 简短任务概要，如「正在检查无障碍权限…」「正在操作手机：tap」「正在读取屏幕内容…」），结束时显示「✓ 当前任务已完成」约 4.5 秒。首次需要 kzlphoneuse 气泡且未授权悬浮窗时自动请求一次悬浮窗权限；kzldive 停止时仍显示完成提醒。
- **遇到问题向用户请示**：kzlphoneuse 无障碍未开启、`accessibility_status` 返回 `enabled:false`、`open_accessibility_settings` 或工具返回失败时，气泡显示「需要你的协助：请开启 Codex 无障碍权限」「请在系统设置中开启 Codex 无障碍权限」或「遇到问题：…，请指示」，并停留约 6 秒；实测无障碍关闭时发送自然语言「use my phone to go home」，气泡正确显示「需要你的协助：请开启 Codex 无障碍权限」。
- **自然语言触发两个内置 MCP**：无需输入完整斜杠命令，普通聊天句子也会被 `NaturalLanguageTriggers` 识别并走对应内置 MCP 流程：`开启/启动/进入实时监听`、`开启 kzldive`、`start live listening` 等触发 kzldive；`停止/关闭实时监听`、`stop live listening` 停止；`帮我操作手机：…`、`用手机打开设置`、`帮我点击屏幕上的…`、`use/control my phone`、`kzlphoneuse` 等触发 kzlphoneuse。程序内部生成的提示词加 bypass 标记避免递归触发。
- 真机验证：`/kz` 面板中两个内置 MCP 呈紫色高亮且无背景框；发送自然语言「use my phone to go home」自动转为 kzlphoneuse 任务，悬浮气泡显示「需要你的协助：请开启 Codex 无障碍权限」并带波动动画，同时系统自动打开无障碍设置页。
- 新增 `NaturalLanguageTriggersTest`，更新 `KzlDiveStateTest`（overlayRequested）与 `SlashCommandTest`（isBuiltInMcp）。

## 0.2.4 — 2026-12-26

**修复屏幕上的模型元数据警告、bubblewrap 报错、模型目录刷新超时与桥接思考事件顺序错误；新增 11 个主流厂商一键模板与 Anthropic Messages / OpenAI 兼容 Chat 本机桥接；各厂商推理强度档位与默认值按官方文档逐一匹配并移除「关闭」档；模型 ID 支持一键联网查询并自动填入；模型菜单彻底区分「模型类型」与「模型来源」，自定义模型支持推理强度；修复自定义厂商线程不显示在历史列表的问题。** `versionCode 6`，`versionName 0.2.4`。

### Fixed — 当前错误提示与日志问题

- **黄色警告 `Model metadata for deepseek-flash not found …`**：配置自定义厂商时由应用生成显式静态模型目录 `kkkzheli-model-catalog.json`，并在 `config.toml` 顶层写入 `model_catalog_json` 指向它；目录合并本机 `/root/.codex/models_cache.json`（缺失时回退到 APK 内嵌的 Codex 0.180.0 官方目录）与全部自定义模型（含推理档位、默认档位、上下文窗口、`instructions_template` 等完整 ModelInfo 字段）。自定义模型以 `visibility = "none"` 写入目录，只通过模型来源选择，不再触发引擎的 Synthetic 回退警告；同时保留对同类回退警告的日志降级兜底。
- **`ERROR … could not find bubblewrap on path`**：`ProotCommand` 的 guest `PATH` 增加 `$CODEX_DIR/bin`、`$CODEX_DIR/codex-path` 与 `$CODEX_DIR/codex-resources`，Codex 0.180.0 自带的 bubblewrap 可被正常发现；真机日志中该 ERROR 已消失。
- **`ERROR … failed to refresh available models` / `model catalog refresh after auth change failed or timed out`**：显式静态模型目录后不再回退到联网刷新模型目录，真机启动与长时间运行未再出现刷新超时错误；`classifyEngineLogLevel` 同时把可恢复的 bubblewrap / 模型刷新 / fallback metadata 提示归类为 WARN（除非包含启动失败），避免误导为致命错误。
- **`ERROR codex_core::util: ReasoningSummaryPartAdded without active item`**：Anthropic 与 Chat 桥接器改为先发送 `response.output_item.added`（reasoning item），再发送 `response.reasoning_summary_part.added`；新增单测断言事件顺序，真机流式思考 + 回复正常且日志不再出现该错误。
- **自定义厂商线程不出现在侧边栏 / 最近列表**：`thread/list` 请求显式携带空的 `modelProviders: []`（Codex 协议语义为包含全部来源）。此前该筛选项缺省时只返回默认来源线程，导致 DeepSeek / Anthropic / Chat 厂商创建的对话在重启后无法从历史中打开；修复后真机侧边栏立即列出自定义来源线程，并可正常打开、重命名、归档与删除。

### Added — 模型 ID 一键联网查询并填入

- 厂商编辑弹窗的模型 ID 字段新增「一键填入」按钮：填写 Base URL 与 API Key 后点击，应用在 IO 线程联网请求厂商的模型列表接口并自动回填当前可用的对话模型 ID，不再依赖模板里的示例模型名。
- 新增纯 JVM 的 `ProviderModelFetcher`：
  - 按接口格式解析地址：Anthropic 使用 `GET {root}/v1/models?limit=1000`（`x-api-key` + `anthropic-version: 2023-06-01`，按 `has_more` / `last_id` 自动翻页最多 8 页）；其余格式使用 `GET {base}/models`（`Authorization: Bearer`，并自动去掉用户误填的 `/chat/completions`、`/responses` 后缀）。
  - 兼容多种厂商返回结构：OpenAI 兼容 `data[].id`、Anthropic `data[].id` + `display_name`、智谱 `models[].slug`、DashScope 原生 `output.models[].model`、Gemini `models/` 前缀自动剥离，以及 OpenRouter `architecture.output_modalities` / `output_modalities` 输出模态识别；同时解析 DeepSeek / OpenRouter 返回的 `supported_levels`、`context_window` 等元数据供后续使用。
  - 自动过滤非对话模型：embedding / image / imagen / video / veo / sora / audio / speech / tts / whisper / realtime / rerank / moderation / OCR / guard / safety 等（OpenRouter 额外按输出模态过滤非 text 模型），避免把生图、向量、语音模型写入模型选择器。
  - 填充策略：优先保留模板中厂商仍提供的模型与当前已填模型，再按厂商返回顺序补充新模型，去重后最多填入 30 个（防止把 OpenRouter / Qwen 的数百个模型一次性写入静态目录导致体积与选择器膨胀）；界面提示查询到的总数与填入数量。
  - 网络与安全：沿用系统 Wi-Fi 代理，回环地址（`127.0.0.1` / `localhost` / `::1`）强制直连；不跟随重定向；超时 15s 连接 / 30s 读取；非 2xx 提取厂商错误消息并自动把 API Key 替换为 `***` 后显示；Base URL 为空、格式错误或 API Key 为空时给出明确中文 / 繁体 / 英文错误提示。
- 真机验证（本机 mock 模型列表上游）：`GET /v1/models` 返回 5 个模型（含 embedding / image / tts），点击「一键填入」后模型 ID 字段更新为 `mock-chat, mock-chat-pro`，非对话模型全部被过滤；保存后厂商卡片显示「2 个模型」与「推理：低 / 中 / 高（默认 中）」，模型目录与桥接来源正确生成。

### Changed — 推理强度档位按厂商官方规则匹配

- 移除自定义厂商的「关闭 / 關閉 / Off」推理档位：`KNOWN_PROVIDER_EFFORTS` 不再包含 `none`；旧版已保存的 DeepSeek 等包含 `none` 的配置在解码时自动过滤，默认档位自动回退到官方默认值，无需重新添加。
- 按各厂商 2026 年官方文档逐一校准模板档位与默认值：
  - **OpenAI API**（gpt-6.3-astra 等）：低 / 中 / 高 / 超高 / 最高，默认中（官方 `low`–`max`，`medium` 为默认）；
  - **Anthropic Claude**（Opus / Sonnet / Haiku 5.6/5.5）：低 / 中 / 高 / 超高 / 最高，默认中（`output_config.effort`）；
  - **DeepSeek**（V4 系列 Responses API）：低 / 高 / 最高，默认高（官方有效档位 `low` / `high` / `max`；原「关闭」与不存在的「中 / 超高」移除）；
  - **Google Gemini**（OpenAI 兼容 `reasoning_effort`）：极低(minimal) / 低 / 中 / 高，默认中；
  - **Kimi / Moonshot**（K3）：低 / 高 / 最高，默认最高（官方直连仅接受 `low` / `high` / `max`，原模板误配为低 / 中 / 高、默认中，已修正）；
  - **Qwen / 通义千问**（Qwen3.8 系列）：低 / 中 / 超高，默认超高（`low` / `medium` / `xhigh`）；
  - **智谱 GLM**（GLM-5.4 / 5.3+）：低 / 高 / 最高，默认最高（官方 API 仅接受 `low` / `high` / `max`，原模板误含「中」且默认高，已修正）；
  - **MiniMax M4**：低 / 中 / 高 / 超高 / 最高，默认最高；
  - **xAI Grok 4.6**：低 / 中 / 高 / 超高，默认高（原默认中已修正为官方默认 `high`）；
  - **OpenRouter**：低 / 中 / 高 / 超高 / 最高，默认中（网关按模型映射到最近档位）；
  - **Mistral Large 4**：低 / 中 / 高，默认高（原默认中已修正为官方默认 `high`）。
- 推理强度中文标签统一为：极低(minimal，仅官方需要的厂商) / 低 / 中 / 高 / 超高 / 最高（英文 Minimal / Low / Medium / High / Extra high / Max）；真机验证 DeepSeek 厂商卡片显示「推理：低 / 高 / 最高（默认 高）」，不再出现「关闭」。

### Added — 主流厂商一键模板

- 设置 → 模型路由 → 添加厂商新增 **11 个主流厂商模板**，点选后一键填入显示名称、标识 ID、Base URL、接口格式、模型示例、推理强度档位、默认档位、上下文窗口与接入说明，通常只需再填写 API Key，模型名可按需修改：
  - **OpenAI API**（Responses 直连）：`gpt-6.3-astra` / `gpt-6.2-sol` / `gpt-6-luna`；
  - **Anthropic Claude**（Anthropic Messages）：`claude-opus-5-6` / `claude-sonnet-5-6` / `claude-haiku-5-5`，推理档位 low / medium / high / xhigh / max；
  - **DeepSeek**（Responses 直连）：`deepseek-flash` / `deepseek-v4-pro`，档位 关闭 / 低 / 高 / 最高（默认高）；
  - **Google Gemini**（Chat 桥接）：`gemini-3.5-flash` / `gemini-3.1-pro-preview`；
  - **Kimi (Moonshot)**（Responses 直连）：`kimi-k3.1-pro` / `kimi-k3`，档位 低 / 高 / 最高（默认最高）；
  - **Qwen / 通义千问**（Responses 直连）：`qwen3.8-max` / `qwen3.8-flash` / `qwen4-max`；
  - **智谱 GLM**（Responses 直连）：`glm-5.4` / `glm-5`，档位 低 / 高 / 最高（默认最高）；
  - **MiniMax**（Responses 直连）：`MiniMax-M4`；
  - **xAI Grok**（Chat 桥接）：`grok-4.6`；
  - **OpenRouter**（Chat 桥接）：`anthropic/claude-opus-5-6` / `openai/gpt-6.1-sol` / `google/gemini-3.5-flash` / `deepseek/deepseek-v4-pro`；
  - **Mistral AI**（Chat 桥接）：`mistral-large-latest` / `mistral-5-flash`。
- 另提供 **Custom · Responses**、**Custom · Anthropic**、**Custom · OpenAI-compatible** 三个空白自定义模板，全部字段可手动编辑。
- 旧版已保存的自定义厂商自动按内置模板迁移推理档位、默认档位与上下文窗口（例如旧 DeepSeek 配置迁移为 关闭 / 低 / 高 / 最高，默认高，上下文 1,000,000），无需重新添加。

### Added — 本机桥接（Anthropic Messages / OpenAI 兼容 Chat → Codex Responses）

- 新增纯 JVM 的本机回环 HTTP 服务 `ProviderBridgeServer`（仅绑定 `127.0.0.1` 随机端口）与三个桥接模块：
  - `AnthropicBridge`：把 Codex Responses 请求转换为 Anthropic `POST {base}/v1/messages`（`x-api-key`、`anthropic-version: 2023-06-01`、`stream: true`、`max_tokens: 32000`、`system`、`messages`、`tools`、`tool_choice`、`output_config.effort`），并把 Anthropic SSE 转回 Codex Responses 事件（文本增量、思考摘要增量、带签名的 thinking / redacted_thinking 通过 `encrypted_content` 往返、`tool_use` 映射为 function_call / custom_tool_call、MCP namespace 工具、用量与缓存 Token）。推理强度映射：minimal / low → low，medium → medium，high → high，xhigh → xhigh，max / ultra → max，none 时省略。
  - `ChatCompletionsBridge`：把 Codex Responses 请求转换为 OpenAI 兼容 `POST {base}/chat/completions`（system / developer 合并为 system 消息、图片为 `image_url`、assistant `tool_calls` 合并、`role: tool` 结果、function + custom 工具 schema、顶层 `reasoning_effort`），并把流式 `content` / `reasoning_content` / `reasoning` / `tool_calls` / `usage` / `error` / `[DONE]` 转回 Codex Responses 事件；默认不发送 `stream_options` 与 `parallel_tool_calls` 以兼容更多厂商。
  - `ProviderBridgeServer`：路径 `/proxy/{providerId}/responses`，Bearer 令牌与厂商 API Key 常量时间校验；上游连接读取系统代理但**回环地址强制 `Proxy.NO_PROXY`**，避免本机测试与本地网关被 Wi-Fi 代理劫持；非 2xx 响应把状态码与提取后的厂商错误消息原样转发给 Codex（日志与响应中的 API Key 自动脱敏）；支持 `Expect: 100-continue`、Content-Length 与 chunked、长流式读取与取消。
- 新增 `network_security_config.xml`：在保持 `usesCleartextTraffic="false"` 的前提下，仅对 `localhost` 与 `127.0.0.1` 放行明文 HTTP，用于本机桥接；第三方厂商连接仍只走 HTTPS。
- API Key 只在启动引擎时通过进程环境变量传入，桥接与上游请求均不把 Key 写入 `config.toml`、应用日志或异常文本。

### Changed — 模型选择菜单与推理强度

- 修复底栏与菜单固定显示「自定义 / Custom」的误导：新增 `modelPickerLabel`，按当前模型来源显示真实模型名（自定义来源显示模型 ID，官方来源显示桌面端模型名，未选择时显示「未选择模型」），底部模型标签随所选模型实时变化；真机验证选择 `mock-claude` / `mock-chat` 时分别显示 `mock-claude 中` / `mock-chat 中`，不再出现「自定义」。
- 模型菜单主页面重构为清晰的层级：
  - **模型类型**：显示当前来源下选中的模型名与箭头，点击进入该来源的模型列表（标题如「模型类型 · DeepSeek」）；
  - **模型来源**：显示当前来源名称与箭头，点击进入来源列表（官方内置、各自定义厂商及其 Base URL 与接口格式）；
  - **推理强度**：对官方与自定义模型均显示滑块（使用该模型声明的 `supportedReasoningEfforts` 档位，并标注默认档位；`none` 显示为 关闭 / 關閉 / Off）；
  - **速度**：保留官方 Fast / Ultrafast 档位区块。
- 自定义模型不再被当作「无推理强度」：`ModelProviders.syntheticModels`、静态目录与编码 / 解码均支持推理档位与默认档位；真机验证自定义模型滑块可从「高」调到「低」并立即生效。
- 来源列表、模型列表与编辑弹窗全部三语（英文默认 / 简体中文 / 繁体中文）。

### Testing

- 单元测试 270 个全部通过（新增 `ProviderTemplatesTest`、`ProviderModelFetcherTest`、`EngineLogLevelTest`、`BridgeTestSupport`、`AnthropicBridgeTest`、`ChatCompletionsBridgeTest`、`ProviderBridgeServerTest`，并扩展 `ModelProvidersTest`、`DesktopCopyTest`、`ProotCommandTest`、`ThreadApiTest`；覆盖模板完整性 / 各厂商官方档位 / 校验 / 迁移、模型列表地址与鉴权头、OpenAI / Anthropic / 智谱 / DashScope / OpenRouter 返回解析、Anthropic 分页、非对话模型过滤与填充优先级、错误脱敏、静态目录生成与写入 / 清理、配置顺序与桥接地址、Anthropic 与 Chat 请求映射、思考签名与 redacted thinking 往返、工具与 MCP namespace、推理强度映射、SSE 翻译与事件顺序、回环代理旁路、鉴权失败与上游 4xx/5xx 转发、线程列表 `modelProviders: []` 等）。
- 真机验证（Android 10 测试机，debug 覆盖安装）：冷启动日志无模型元数据警告、无 bubblewrap ERROR、无模型刷新超时 ERROR；模型路由页 14 个模板全部可见；添加 Anthropic 桥接来源（本机 mock 上游）后完成完整对话，思考链与回复正常渲染且日志无 `ReasoningSummaryPartAdded without active item`；再添加 OpenAI 兼容 Chat 桥接来源完成完整对话，请求命中 `/v1/chat/completions`（Bearer 鉴权、`reasoning_effort` 正确、无 `parallel_tool_calls` / `stream_options`），思考链与回复正常渲染；验证菜单「模型类型 / 模型来源」分离、底栏模型名跟随、推理强度滑块可用；修复后侧边栏历史立即显示自定义来源线程；新增「一键填入」后使用本机 mock 上游验证联网查询并回填模型 ID（`mock-chat, mock-chat-pro`，过滤 embedding / image / tts）、保存后卡片与静态目录正确；DeepSeek 卡片显示「推理：低 / 高 / 最高（默认 高）」；已删除全部测试厂商与测试线程、恢复 DeepSeek 来源，移除临时 `adb reverse` 端口与 mock 上游。

## 0.2.3 — 2026-12-26

**日志页新增完整日期筛选、时段筛选与错误标注，读取全部历史日期与全部条目。** `versionCode 5`，`versionName 0.2.3`。

### Added — 日志日期 / 时段筛选

- 日期栏新增「选择日期…」日历弹窗（`DatePickerDialog`，不可选未来日期），可直接跳转到任意日期；存在日志的日期全部列在横向日期栏中，选中「无日志日期」时也会作为日期芯片显示并给出「当前日期与筛选条件下没有日志」提示。
- 新增时段筛选：全天 / 凌晨 0–6 / 上午 6–12 / 下午 12–18 / 晚上 18–24，与日期、级别筛选组合生效。
- 新增「仅错误」筛选（与「全部」「警告与错误」并列）；筛选条件组合无结果时显示明确空状态。
- 日期芯片显示当日错误计数红色徽标（如「错 75」）；顶部计数随当前日期与时段实时更新（共 N 条 · 警告 W · 错误 E）。
- 日志列表上方新增红色错误标注条「本时段标注错误 N 条」，点击可直接切换「只看错误 / 取消筛选」。
- 日志级别徽标本地化：错误 / 警告 / 信息 / 调试 / 追踪（英文为 ERROR / WARN / INFO / DEBUG / TRACE）；未展开的长消息仍支持点击展开全文。

### Fixed — 读取全部日期与全部日志

- 移除 Codex 日志日期查询的 `LIMIT 90`，列出日志数据库中存在的全部日期。
- 移除单日最多 3000 条的限制，当日日志全部加载（真机验证单日 11834 条全部可见）。
- 新增 `LogRepository.availableDays`，按日期合并应用日志与 Codex 数据库，返回每日错误 / 警告计数；`AppLog.countLevels` 仅扫描级别字段，避免为统计而构造完整日志对象。
- 新增 `LogFilter`（`LogSeverityFilter` / `LogTimeSlot` / `filterLogRecords`）纯函数与单测，覆盖严重级别、时段边界和全部日期计数。

### Testing

- 单元测试增至 236 个，全部通过（新增全部日期计数、严重级别与时段筛选测试）。
- 真机验证（Android 10 测试机，升级安装 v0.2.3 debug 覆盖 0.2.2）：日志页显示当日共 11834 条（警告 132、错误 75），日期芯片「错 75」、顶部错误标注条、中文级别徽标正常；「仅错误」筛选只显示错误；选择「上午 6–12」后共 6336 条（警告 10、错误 28）；打开日历弹窗选择 2026-12-25 后显示选中日期芯片与空状态提示；应用冷启动无闪退、无异常。

## 0.2.2 — 2026-12-26

**修复启动约 10 秒必现的闪退与登录按钮闪现，新增官方 Fast 提速档位、自定义模型厂商路由（DeepSeek 等 Responses API）、桌面端风格默认展开思考链、按日期分色高亮日志页与设置页 GitHub 链接。** `versionCode 4`，`versionName 0.2.2`。

### Fixed — 启动闪退（OutOfMemoryError）

- 根因：0.2.1 在引擎就绪后自动调用 `plugin/list` 读取已安装插件，而 Codex app-server 0.180.0 的 `plugin/list` 会返回整份远程插件目录（本机缓存 `remote_plugin_catalog/*.json` 达 **338 MB** 单行 JSON），`JsonRpcClient` 把这一整行读进 `StringBuilder`，约 10 秒内耗尽 384 MB 堆并闪退（设备日志：`OutOfMemoryError at JsonRpcClient.feed`）。
- 改用官方轻量接口 `plugin/installed`（仅返回已安装插件；真机探测响应仅 64 字节），不再拉取整份目录。
- `JsonRpcClient` 增加单行上限（默认 1600 万字符），超限后丢弃该行直到换行并上报 `oversized message dropped` 协议错误，不再无限制占用内存；`ProcessCodexTransport` 输出通道由无界改为 256 块有界队列，对子进程输出施加背压。
- 新增单测：超长行跨块/同块丢弃后仍能正确解析后续 JSON-RPC 消息；`plugin/installed` 请求参数校验。

### Fixed — 启动时登录按钮一闪而过

- 启动时若本地已存在有效 ChatGPT 凭据（`/root/.codex/auth.json` 中有 token），直接进入会话界面启动引擎，不再先停在带「浏览器登录 / 设备码登录」按钮的引导页等 `account/read` 返回后再跳走。
- `refreshAccount()` 仅在 `account/read` 成功且确实未登录时才切回引导页；调用失败不会误判为未登录。

### Added — 官方 Fast / Ultrafast 提速档位

- 依据 OpenAI 官方配置文档（`service_tier`、`features.fast_mode`、`features.ultrafast_mode`）与 Codex app-server 0.180.0 协议（`model/list` 的 `serviceTiers` / `defaultServiceTier`，`thread/start`、`thread/resume` 的 `serviceTier`，`turn/start` 的 `serviceTierForTurn`）实现提速：
  - 模型菜单新增「速度」区块：标准 + 当前模型/账号由官方 `model/list` 下发的全部档位（如 `priority` / Fast：消耗更多额度换更快的生成速度；不同模型与账号目录不同）。
  - 选中后新线程、恢复线程与每一轮对话都会携带对应 `serviceTier`，切回标准时显式发送 `serviceTierForTurn: "default"`；选择会被持久化，模型切换时自动校验可用档位。
  - 新增 `/fast` 斜杠命令切换加速档位；不可用时给出明确提示，并提示可降低推理强度来提速。
  - 输入框模型标签显示当前档位（如 `… Fast`），切换时给出「速度更快，会消耗更多额度」提示。Fast 档位是否可用完全取决于官方模型目录与账号权限，应用不会伪造或强制下发未声明的档位。
  - 真机自动测试时该账号目录仅返回 2 个可见模型（GPT-6-Luna、GPT-5.6-Luna）且 `serviceTiers` 为空，界面据此正确显示「当前模型/账号未提供提速档位」；付费/开放档位的账号目录下发档位后会自动出现可选项。

### Added — 自定义模型厂商路由（DeepSeek 及更多）

- 设置 → 模型路由：通过通用方式接入任意兼容 OpenAI **Responses API** 的厂商（DeepSeek、各类网关、自建服务等）。可添加 / 编辑 / 删除厂商，字段包括显示名称、标识 ID、Base URL、API Key、模型 ID 列表；内置「填入 DeepSeek 示例」（`https://api.deepseek.com/`，`deepseek-flash, deepseek-v4-pro`，以官方文档为准）。
- 原理与官方一致：把 `[model_providers.<id>]`（`name`、`base_url`、`env_key`、`wire_api = "responses"`、`requires_openai_auth = false`）写入 `/root/.codex/config.toml` 的受管区块（`kkkzheli-model-providers` 标记，保留其它配置）；启动引擎时通过进程环境变量传入 API Key（不写入 `config.toml`，不进入日志、不进备份，`allowBackup=false`）；创建/恢复线程时携带 `modelProvider`。
- 输入框模型菜单新增「模型来源」页：可在 ChatGPT / OpenAI 与已配置厂商之间切换；模型列表页按当前来源过滤；切换到自定义来源后自动开始新对话，避免跨厂商复用旧线程。
- 保存或删除厂商后自动重启引擎使配置生效；新增厂商配置合并/幂等/转义/校验/编解码/环境变量单测。真机用临时配置探测验证：`[model_providers.probe]` 能被 0.180.0 解析，`thread/start` 携带 `modelProvider` 与自定义模型名成功。
- 说明：Codex 0.180 已移除旧版 `wire_api = "chat"`，只接受 `responses`，因此仅支持 Responses 兼容端点；DeepSeek 官方现已提供 Responses API 接入方式。

### Added — 思考链展示（桌面端 Codex 风格）

- 会话中的 `reasoning` 推理项改为**默认展开**的思考卡片，实时展示完整思考链：流式阶段显示脉动的简约星芒 SVG 矢量图标与「思考中…」shimmer 动效，过程文本随 `item/reasoning/summaryTextDelta` 与 `item/reasoning/textDelta` 增量刷新；完成后显示「思考过程」与思考摘要，若同时存在详细推理内容则以「详细内容」分隔展示，全部可选中复制。
- 回合进行期间若模型尚未返回 `reasoning` 项，聊天流中固定显示同款星芒图标的「思考中… / 正在生成思考过程…」流式占位卡片（模型直接输出回答或开始工具调用后自动让位），确保思考阶段始终可见。
- 思考卡片左侧增加细竖线引导，沿用桌面端 Codex 的低对比次要文字样式；点击标题行可折叠 / 展开；流式开始尚无内容时提示「正在生成思考过程…」，模型未返回时明确提示「模型未返回可读思考内容（官方接口可能仅提供加密推理）」。真机探测确认当前模型目录 `default_reasoning_summary = none`，官方接口对 Codex 模型只返回 `encrypted_content`（即使配置 `model_reasoning_summary = detailed` 与 `summary: detailed` 也不下发可读摘要），应用不伪造思考内容。
- 去重：摘要与详细内容相同时只显示一次；`item/completed` 若未携带文本则保留已流式累计的思考链，避免收尾时内容被清空。
- ChatGPT 模式的思考行同步使用同款星芒图标并默认展开。
- 新增 `ReasoningDisplayTest` 与 reducer 回归测试，覆盖空白裁剪、摘要/详情去重与完成事件保留流式内容。

### Added — 运行日志界面（按日期、分级着色）

- 设置 → 运行日志：可查看 Codex app-server 持久化日志（`/root/.codex/logs_*.sqlite`）与应用层按日写入的 `files/applogs/app-YYYY-MM-DD.log`，按本地日期分组切换（默认今天），支持「全部 / 仅警告与错误」筛选与刷新。
- 级别着色：ERROR 红色、WARN 橙色（均带浅色背景与左侧色条高亮，正文加亮），INFO 蓝色、DEBUG / TRACE 灰色；每条显示时间、级别徽标、来源、目标模块与可展开全文的等宽消息。
- 应用日志持久化：引擎启动/停止/失败、运行环境检查、模型来源、速度档位等关键事件按日期落盘；引擎日志自动按错误/警告/信息分级写入。读取/写入时清除引擎 stderr 的 ANSI 颜色转义序列（`ESC[2m`、`ESC[31m` 等），避免日志界面出现乱码控制符。

### Added — 设置页简介优化

- 设置页「关于」下方新增「GitHub 仓库」（`https://github.com/kkkzheli/Codex-Android`）与「个人主页」（`https://github.com/kkkzheli`）入口，点击直接用系统浏览器打开；新增「模型路由」「运行日志」入口行。

### Testing

- 单元测试增至 234 个，全部通过（新增 JSON-RPC 超长行丢弃、`plugin/installed`、`serviceTiers` 解析、速度档位/厂商参数透传、厂商配置合并与校验、日志分级/按日读写/ANSI 清理、思考链去重与流式保留等测试）。
- 真机自动测试（Android 10 测试机，升级安装 v0.2.2 debug，保留登录态与工作区）：冷启动连续截屏与 logcat 监控 93 秒，进程存活、无 `FATAL EXCEPTION` / `OutOfMemoryError`；从 1 秒到 93 秒各帧均无登录按钮闪现；设置页、模型路由页（DeepSeek 示例正确填入名称/ID/Base URL/模型 ID）、运行日志页（今日 3007 条、警告 17、错误 19，仅警告与错误筛选正常，WARN 橙色/ERROR 红色高亮，ANSI 控制符已清除）、历史思考卡片（3 条默认展开）与流式「思考中」占位卡片均正常。真机探测确认当前账号 `model/list` 返回 2 个可见模型且 `serviceTiers` 为空、`default_reasoning_summary = none`，探测用临时配置与脚本已还原并清理。

## 0.2.1 — 2026-12-26

**修复失效命令与“未支持的项目类型”，新增真正的手机操控（android_phone MCP）和可用的语音转文字。** `versionCode 3`，`versionName 0.2.1`。

### Added — 手机操控（android_phone MCP 服务）

- 应用内新增仅监听 `127.0.0.1` 的本地桥接服务（`PhoneBridgeServer`，随机端口 + 每次启动随机 Bearer 令牌），Codex 引擎每次启动时自动把 `android_phone` MCP 服务写入 `/root/.codex/config.toml`（带 `kkkzheli-android-phone` 标记的受管区块，保留用户已有配置）和全局指令 `/root/.codex/AGENTS.md`。
- 新增 9 个可直接操控本机的工具：`open_url`（默认浏览器打开网址，自动补全 `https://`）、`search_web`（浏览器必应搜索）、`open_app`（按中英文应用名或包名启动已安装应用，未匹配时返回候选）、`list_apps`、`go_home`、`get_clipboard`、`set_clipboard`、`share_text`（系统分享面板）、`open_settings`（wifi / 蓝牙 / 应用 / 显示 / 声音 / 电池 / 定位 / 无障碍）。
- 实测：在聊天里输入「帮我打开浏览器访问 baidu.com」，模型会调用 `android_phone.open_url`，手机默认浏览器直接打开百度首页，聊天中显示工具调用卡片（参数、结果、耗时）。

### Fixed — 修复“未支持的项目类型”

- 补全 Codex app-server 0.180.0 协议中所有线程 item 类型的解析与卡片渲染：`mcpToolCall`（服务/工具名、应用名、参数、进度消息、结果、错误、耗时，支持 `item/mcpToolCall/progress` 实时进度）、`dynamicToolCall`、`webSearch`、`imageGeneration`（内联图片/已保存图片渲染、失败原因）、`imageView`、`contextCompaction`、`enteredReviewMode` / `exitedReviewMode`、`collabAgentToolCall`；`sleep` / `hookPrompt` / `functionCallOutput` / `subAgentActivity` 作为内部项隐藏；只有真正未知的类型才显示“未支持的项目类型”。
- 从 `mcpToolCall` 结果的 `_meta._codex_apps.connector_auth_failure` 提取重连链接（仅允许 `https://chatgpt.com/...`），并在卡片上显示“重新连接应用”按钮；`codex_apps` 的重新认证改为打开 ChatGPT 应用连接页面（`https://chatgpt.com/plugins`），不再走必然返回 405 的 MCP 动态注册流程。
- `/mcp` 弹窗修复：`tools` 为对象映射时工具数统计为 0 的问题（`codex_apps` 现在正确显示 330 个工具、`android_phone` 显示 9 个）；`runtimeStatus` / `pluginId` 为 `null` 时不再显示“null”；`unsupported` 显示为“本地工具”；`mcpServer/oauthLogin/completed` 与 `mcpServer/startupStatus/updated` 通知接入，授权完成后自动刷新并提示；OAuth 登录增加 25 秒超时与 HTML 错误页清理（不再把整页 HTML 显示在弹窗里）。

### Fixed — 斜杠命令

- `/compact`：压缩时在输入框上方显示“正在压缩上下文…”提示，完成后对话流中显示“上下文已压缩”胶囊（此前引擎实际已压缩但界面什么都不显示）。
- `/goal`、`/review`：在新会话中不再因为新线程尚无 rollout 文件而弹出“加载会话失败：no rollout found for thread id”，改为直接创建线程并挂载空对话视图；设置目标成功显示“已设置目标：…”，代码审查启动显示“代码审查已开始”。
- 错误与提示条在所有会话状态下都可见（此前新会话里的斜杠命令失败信息被隐藏，看起来像“点了没反应”）。
- 点击发送/停止/语音按钮在底部文字过长时不再被压缩成椭球：所有圆形按钮改用 `requiredSize` 固定为圆形；权限标签与模型标签设置了最大宽度并自动省略。

### Added — 语音转文字（无需系统语音识别服务）

- 新录音器 `VoiceRecorder` 使用 `AudioRecord` 录制 16 kHz 单声道 16-bit PCM 并封装为 WAV（最长 2 分钟）；新增 `RECORD_AUDIO` 权限与运行时申请流程。
- 转写走 ChatGPT 后端 `POST /backend-api/transcribe`（复用现有 ChatGPT 登录态与系统代理），识别结果自动追加到输入框；录音中麦克风图标与发送按钮变为红色圆形停止按钮，转写中显示进度指示。
- 适用于没有 Google 语音服务、系统无可用 `RecognizerIntent` 的设备（如部分 Android 10 设备）。

### Changed — 插件与加号菜单

- Codex / ChatGPT 工作模式加号菜单中的插件改为从引擎 `plugin/list` 动态读取“已安装且启用”的插件（引擎就绪后自动加载），不再硬编码 Canva / Browser Use / Google Calendar / Outlook Email / Hugging Face 等未安装的占位项。
- ChatGPT 模式加号菜单移除无实际功能的“创建图片 / 深度研究 / 网络搜索”占位项，仅保留“添加照片和文件”。

### Added — 代码高亮、生图动画与 MCP 交互卡片

- **代码语法高亮**（`CodeSyntax`，无第三方依赖）：代码块按语言着色关键字、字符串、数字、注释、函数名、类型、注解与变量；覆盖 Kotlin、Java、JavaScript/TypeScript、Python、C/C++/Objective-C、C#、Go、Rust、Swift、Dart、Ruby、PHP、Shell、PowerShell、SQL、JSON、YAML/TOML/INI、XML/HTML、CSS/SCSS、Lua、R、Scala、Haskell、Dockerfile、Makefile 与 diff（增删行着色）；未知语言仍高亮字符串、数字与注释。
- **图片生成卡片动画**：Codex 模式的 `imageGeneration` 进行中显示桌面同款流光扫光占位面板（绘图图标 + 「正在生成图片…」流光文字），完成后图片淡入并缩放出现；折叠/展开使用 `animateContentSize` 过渡。
- **MCP 工具调用交互窗**：`mcpToolCall` 卡片改为桌面风格的交互卡片——应用图标徽标、应用名与工具标签、运行中转圈 / 成功 / 失败状态、可点击展开箭头；折叠时显示结果摘要，展开后显示服务/状态元信息、参数（可展开）、全部进度记录、结果输出（超长可展开）与耗时；执行中显示最新进度或「正在执行…」流光文字；错误横幅与重新连接按钮始终可见。
- 语音输入状态机加固：录音时只有发送位置的圆钮变为红色停止圆钮，麦克风保持麦克风图标（录音中变红），不再出现两个停止符号；停止录音后在 `finally` 中复位转写状态并加 60 秒转写超时，录音满 2 分钟自动停止并转写，离开界面时自动取消并复位，发送键不会再停留在停止图标。

### Testing

- 单元测试增至 212 个，全部通过（新增协议 item 解析、MCP 状态解析与错误清理、`android_phone` 配置/指令/脚本写入、代码语法高亮等测试）。
- 真机验证：`android_phone` 实际拉起华为浏览器打开百度；`/goal`、`/compact`、`/mcp` 正常；`codex_apps` 重新认证按钮打开 ChatGPT 插件连接页；录音 → 转写链路返回正确文本。

## 0.2.0 — 2026-12-26

**桌面风格界面 + 实时 OpenAI 云端同步 + 多语言 + 发布签名。** 内嵌 Codex 引擎 0.180.0；Debian 根文件系统升级为带常用开发工具的 `trixie` 版本（git、python3、curl、wget、openssl、nano、jq、less、file、procps、patch、bzip2、xz、zip/unzip、ca-certificates），并修复了 toybox tar 在 部分系统 上解压硬链接失败的问题。`versionCode 2`，`versionName 0.2.0`。

### Added — 桌面风格界面

- **侧边栏**：ChatGPT / Codex 模式切换（带副标题说明）；导航项「新聊天 / 资料库 / 代码审查（Codex 模式）/ 插件 / 财务 / 更多」全部为真实功能；「项目」按工作区分组线程、「最近」列表、搜索框、展开/收起、置顶分组；账户行显示真实头像与昵称，账户菜单含「剩余用量 / 个人资料 / 个性化 / 设置 / 升级至 Plus / 了解更多 / 退出登录」。
- **ChatGPT 模式**：顶部分段「聊天 | 工作」；标题下拉菜单（重命名 / 分享对话 / 删除）；对话信息弹窗（消息数量、当前模型、重命名）；分享（系统分享面板）、复制、朗读（TTS）、赞/踩（反馈提示）、更多；输入框加号菜单（添加照片和文件 / 创建图片 / 深度研究 / 网络搜索）；语音输入（系统语音识别）；文件选择并把文本内容作为附件发送；空聊天欢迎语与占位文案与桌面一致。
- **临时聊天（Incognito）**：首次进入的说明弹窗（继续按钮 + 30 天保留提示）、标题「临时聊天」、顶部副标题、输入框下方脚注；请求携带 `history_and_training_disabled`，不进入历史记录；**支持多轮追问**（使用服务端返回的临时 `conversation_id` + 上一条 `parent_message_id`，修复了追问 HTTP 400 `message_id_is_root_node_id`）。
- **思考过程**：解析 SSE `thoughts` 与 `reasoning_recap`，流式显示「正在思考」流光渐变文字（CSS 式 2 秒渐变扫光，无旋转图标），完成后变为可展开的「思考了 Ns / 思考过程」行，展开查看真实思考内容；历史对话同样解析并展示思考摘要（挂在紧随其后的助手回复上）。
- **等待动画**：普通等待为桌面同款蓝色脉动圆点（#2C67C5）；**绘图请求**（如“创建/生成/画…图片/image/picture…”）在回复开始前显示带流光扫光的图片生成占位卡片「正在创建图片…」。
- **LaTeX / KaTeX**：内嵌 KaTeX 0.19.2（JS/CSS/20 个 woff2 字体，MIT），WebView 渲染 `$$…$$` / `\[…\]` 独立公式与 `$…$` / `\(…\)` 行内公式；流式输出期间回退为纯文本，完成后再异步测量高度并渲染；支持行内公式与粗体/行内代码混排。
- **内容渲染**：Markdown 列表、表格、代码块（复制按钮）、行内代码、粗体等。
- **动态模型目录**：模型选择完全由服务器 `/backend-api/models` 分类驱动（Auto 优先，随后按 Instant/Thinking/其他排序，名称直接使用服务器的 `human_category_short_name`，例如「6 Instant」「6 Thinking」）；服务器改名或新增可用模型时无需更新应用即可实时出现；模型目录不可读时回退到内置列表。
- **实时账户数据**：`/backend-api/me` 获取昵称、邮箱、头像 URL（下载并缓存为 Bitmap，失败回退首字母头像）；`/backend-api/wham/usage` 获取套餐、额度窗口、剩余比例与重置时间。

### Added — 配额、Token 与上下文

- **剩余用量弹窗**（侧边栏账户菜单 / `/usage`）：按桌面行展示额度窗口（如「5 小时」「每周」「1 个月」）、剩余百分比、重置日期（同日显示 `HH:mm`，否则 `M月D日`）、渐变进度条、「已使用 N%」、积分、升级至 Plus 与了解更多链接。
- **Token 使用统计**：今日已用、累计已用、单日峰值、连续使用（当前/最长天数）、最长回合时长；数据来自 Codex 引擎 `account/usage/read`，ChatGPT 模式优先展示 ChatGPT 额度、Codex 模式优先展示引擎额度。
- **会话状态弹窗**（`/status`）：线程 ID、模型、审批模式、上下文占用比例、本对话 Token、剩余用量与 Token 统计。
- **上下文占用**：解析 `thread/tokenUsage/updated` 通知（以及加载线程时的 `account/usage/read threadUsage`），输入/输出/推理/缓存 Token 与上下文窗口大小；输入框上方显示可点击的「● 上下文 N%」胶囊（无窗口数据时显示本对话 Token 数），点击打开「上下文占用」弹窗（窗口大小、已用、比例、进度条、四类 Token 明细、「压缩上下文」按钮）。
- **压缩上下文**：`thread/compact/start`。

### Added — 斜杠命令（桌面全部命令）

- 输入 `/` 弹出命令面板（等宽命令名 + 标题 + 说明，可继续输入过滤），发送时也可直接输入命令：
  - `/model` 打开模型与推理强度选择
  - `/plan [说明]` 预填“先制定详细计划再执行”提示（Codex app-server 0.180.0 的 `thread/start`、`turn/start` 不接受 `collaborationMode` 参数，因此以提示词方式实现）
  - `/goal <目标>` 调用 `thread/goal/set` 为当前/新对话设置持续目标
  - `/review` 打开代码审查弹窗（未提交更改 / 与基础分支比较 / 指定提交 SHA / 自定义说明），调用 `review/start`
  - `/compact` 压缩当前对话上下文
  - `/status` 会话状态弹窗
  - `/usage` 剩余用量弹窗
  - `/mcp` 调用 `mcpServerStatus/list` 展示 MCP 服务、工具数与认证方式
  - `/new` 新对话、`/clear` 清空输入、`/settings` 设置、`/help` 斜杠命令帮助

### Added — 侧边栏功能与更新

- **资料库**：搜索并打开全部 Codex 任务与 ChatGPT 对话（含加载中/空结果/错误状态）。
- **代码审查**：支持 `uncommittedChanges`、`baseBranch`、`commit`、`custom` 四种目标并调用真实 `review/start`。
- **插件**：`plugin/list` 真实数据，区分已安装/可安装，展示描述与开发者，点击在浏览器打开详情。
- **更多**：帮助与文档（developers.openai.com/codex）、检查更新、关于（版本 + 内置引擎版本 + 作者 kkkzheli）、退出登录。
- **更新检查** `UpdateChecker`：启动时与手动检查；对比 GitHub Releases 最新 APK 版本与 npm registry `@openai/codex/latest` 引擎版本；有更新时弹窗展示版本/说明/引擎更新提示，可打开发布页下载；已是最新时提示当前版本。
- **工作区文件附件**：选择任意文件，复制到 rootfs `/root/workspace/uploads/` 并在输入框插入 `@uploads/<文件名>`。
- **ChatGPT 侧栏最近对话**：真实会话列表、打开历史对话（服务端保存消息历史）、重命名、删除、分享、标题展示与实时更新。

### Added — 多语言与适配

- 全部界面文案三语化：默认 `values/strings.xml` 为英文，`values-zh-rCN` 为简体中文，`values-zh-rTW` 为繁体中文；代码中的动态文案（错误提示、斜杠命令、运行模式、时间/额度格式、思考标题等）通过 `L10n` 按设备语言选择（简体 / 繁体 / 英文，其他语言回退英文）。
- 响应式布局：手机竖屏与平板/横屏自适应边距、抽屉与分栏；字体缩放（1.15× 手写字体实测）。

### Added — 安全、水印与发布

- **发布签名**：release 签名使用仓库外保存的 `kkkzheli-release.p12`（`../Codex-Android-keys/keystore.properties`），`assembleRelease` 开启 R8 代码压缩与资源收缩、`debuggable=false`；apksigner 验证证书 SHA-256 `2499aacf…bdab5c4`（CN/OU/O=kkkzheli）。
- **防篡改**：运行时校验签名证书 SHA-256（`KkkzheliIntegrity`），不一致时显示专用篡改警告页（`KkkzheliTamperedScreen`）。
- **水印**：所有 Kotlin/XML/Gradle/Markdown/脚本源文件头部带 `© 2026 kkkzheli — Codex for Android (kkkzheli)` 水印；应用名、包名、关于页与 API 均带 kkkzheli 标识。
- **单元测试**：185 个测试全部通过（新增 `UsageParsingTest`、`SlashCommandTest`、`UpdateCheckerTest`、`ChatGptParsingTest` +6、`MarkdownParserTest` +4 等）。

### Fixed

- 临时聊天追问 HTTP 400 `message_id_is_root_node_id`（见上）。
- 新 Debian 工具 rootfs 在部分系统上解压失败：`toybox tar` 无法创建硬链接（`link(2)` EPERM）。重新打包 rootfs 时把硬链接实体化为普通文件；新资产 SHA-256 `5bdeca80…6da257`，`BootstrapMarker.REVISION = codex-0.180.0-debian-trixie-tools-3`。
- ChatGPT 对话详情中思考摘要与回复错位：现在把待处理思考/recap 精确附加到紧随其后的助手文本消息。
- SSE `error` / `detail` 对象格式解析（`{"detail":{"message","code"}}`）。
- 模型目录只显示内置列表：现在每次刷新都重新拉取服务器目录。
- 长按/分享/语音等交互中的多处空实现改为真实行为。

### Known issues

- 模型生成的图片资产（`image_asset_pointer`）暂未在客户端渲染为图片，仅显示文本回复；绘图请求期间会显示「正在创建图片…」等待卡片。
- `/plan` 为提示词预填，无法通过 app-server 协议强制切换协作模式。
- 代码审查、压缩、设置目标等依赖运行中的 Codex 引擎，引擎未就绪时会给出明确错误提示。
- Computer Use、桌面内置浏览器、桌面原生沙箱、IDE 同步等桌面专有功能不包含在独立版中。

### Phase 0 代码审查修复（此前未发布，随 0.2.0 一并发布）

### Fixed

- **引擎启动中停止/重启的竞态**：在 `initialize`/`account/read` 期间按“停止引擎”会挂起最长 60 秒，且旧启动协程超时后可能销毁刚重启的新引擎并误报失败。`CodexEngine.stop()` 现在会立即失败所有挂起请求，退出/错误回调按每次启动的 generation 与本轮局部变量隔离，旧启动不再触碰新引擎状态或进程；新增 `EngineLauncher`/`EngineProcess` 接缝用于 JVM 测试。
- **`error` / `warning` 通知被丢弃**：可重试的 `error` 与 `warning` 通知现在记入回合警告并写入引擎日志（界面可见）；不可重试的 `error` 会作为失败原因保留到回合结束。
- **回合进行中引擎退出要等 180 秒**：引擎进程退出会立刻以 `Codex engine exited (code=…)` 结束等待，不再等满超时；用户停止引擎时同样立即结束进行中的回合。
- **切换网络后 DNS 不刷新**：已引导的快速路径与每次启动引擎都会按当前网络重写 rootfs 内 `/etc/resolv.conf`（`getprop net.dns1/2/3`，无效时回退 8.8.8.8 / 1.1.1.1）。
- **升级运行时版本会清掉登录与工作区**：重解压 rootfs 前把 `/root/.codex` 与 `/root/workspace` 移到暂存目录，解压后恢复到新 rootfs，避免升级后掉登录或丢工作区文件（`RootfsPreserve`）。
- 引擎启动时重置运行环境步骤，避免重复步骤文案。

### 验证

- 单元测试 41 个全部通过（新增 `TurnReducerTest` 3、`CodexEngineLifecycleTest` 2、`ResolvConfTest` 3、`RootfsPreserveTest` 2）。
- 真机复验（Android 10 测试机）：冷启动 `am start -W` TotalTime 1052 ms，引擎就绪 2211 ms，账号显示 `ChatGPT · free`，流式测试回合返回 `CODEX_ANDROID_OK`（16 字符，`turn.status=completed`）。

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
- 无前台服务/保活：应用切到后台后，部分系统可能冻结或回收进程，引擎会断开；回到应用需重启引擎。
- 审批 UI 未实现：Phase 0 会以错误响应拒绝所有服务端审批/交互请求（例如要求运行命令、文件修改确认），因此只能完成无需审批的最小对话。
- 未实现应用内代理设置；应用只自动沿用 Android 系统的 WiFi HTTP 代理。若使用系统级 VPN、全局透明代理或系统不暴露代理信息，引擎可能无法联网（后续阶段视需要补充）。
- 设备码登录流程已实现 UI 与协议调用，但尚未在真机上完成端到端验证（浏览器登录已验证）。
- API Key 登录尚未在 UI 中提供。
- 非官方应用，未上架任何应用商店；`targetSdk 28` 基于 PRoot 兼容性取舍；`gpt-6-luna` 等模型可用性取决于账号与 OpenAI 服务端。

### 验证

- 单元测试：`./gradlew.bat :app:testDebugUnitTest` 全部通过（31 个 JVM 测试用例：`JsonRpcClientTest` 9、`ProotCommandTest` 6、`AppServerClientTest` 5、`TurnReducerTest` 4、`BootstrapMarkerTest` 2、`CaCertificatesTest` 2、`SystemProxyTest` 2、`StartGenerationTest` 1）。
- 真机：Android 10（API 29），arm64，1080×2310，SELinux Enforcing，系统 HTTP 代理指向本地代理端口。
  - 首次引导：解压 Debian + Codex 成功，`PRoot 自检完成`（`exit=0 / PROOT_OK / 0 / aarch64 / CODEX_BIN_OK`），runtime 目录约 525 MB。
  - 登录：应用内点击“浏览器登录”→ 手机默认浏览器打开 `auth.openai.com/log-in` 并完成 ChatGPT 登录 → 本地回调 `127.0.0.1:1455/auth/callback` → `account/login/completed` 成功 → 账号显示 `ChatGPT · free`。
  - 流式回合：新线程使用默认模型 `gpt-6-luna`，提示词“请只回复：CODEX_ANDROID_OK”，流式返回并完成，回复 `CODEX_ANDROID_OK`（16 字符，`turn.status=completed`）。
  - 冷启动（先强杀应用再启动）：`am start -W` TotalTime 1013–1064 ms；引擎就绪 2370–2610 ms；登录态保留，账号自动显示 `ChatGPT · free`，模型列表 `GPT-6-Luna（gpt-6-luna），可用 2 个`；再次发送测试消息成功。
  - 应用内重启引擎：166–816 ms（含 `initialize` 与 `account/read`）。
  - 引擎 stderr 中的 `bubblewrap not on PATH` 为提示性警告（Codex 会使用内置 bwrap），不影响 `danger-full-access` 运行。
- 应用安装后桌面图标显示正常（黑底白色 OpenAI 结形标志，名称 `Codex`）。
