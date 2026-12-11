# Mika 与 Waku Agent 参考项目调研

核查日期为 2026 年 12 月 11 日。本文以两个上游仓库的固定提交为准，核对了公开文档和关键源码。结论来自静态阅读，语音识别效果、Android 真机兼容性和跨设备恢复需要实际设备验证。

- Mika，Android 端任务助手，提交 [8a51398e](https://github.com/wangzan101/Mika/tree/8a51398e1916fe77242ace146a85368802615e5f)。
- Waku Agent，Python Agent 运行框架，提交 [a59bbc4d](https://github.com/ShenSeanChen/waku-agent/tree/a59bbc4d350715a6acf6363352ef7215fa047acb)。

| 问题 | Mika | Waku Agent |
| --- | --- | --- |
| 任务在哪里运行 | Kotlin 核心负责模型循环、工具和运行记录，Android 层接入语音和手机能力 | Python 运行时部署在电脑或服务端，终端、浏览器、语音和聊天渠道接入同一套任务逻辑 |
| 跨端任务的方向 | 自带电脑发任务、Mika 在手机规划和执行、结果回电脑的链路。手机作为 MCP 客户端也能接外部工具 | 手机可经 Telegram 等渠道向运行 Waku 的主机发消息。Waku 另有实验性本机代码子代理 |
| 怎么排查过程 | 手机端任务步骤、运行记录和用量。电脑工作台可以追进度并拉取符合权限的记录 | 每轮 JSONL、可选 OpenTelemetry、浏览器时间瀑布、工具失败和用量汇总、逐轮评估 |
| 对 LocalMobileAgent 的参考 | 语音交互、Android 能力适配、任务生命周期与授权、跨端回执 | 统一的运行事件、调试界面、自动检查、任务执行与投递分开 |

## Mika

### Android 语音与任务执行

Mika 把循环、上下文、工具定义和运行记录放在纯 Kotlin 的 `:core`，Android 的 `:app` 负责语音、界面、任务装配和系统调用。普通聊天长按说话时，松手先把文本放回输入框，用户可以修订再发送。手势也可以直接发送或取消。悬浮胶囊提供跨应用入口。默认使用系统语音识别，可切换语音服务或安装离线语音包。源码把语音源和输入调度分别放在 `VoiceInput.kt`，手势状态放在 `HoldToTalk.kt`。首版可沿用草稿、确认发送、取消的交互，以及语音识别与任务入口之间的接口。 [架构](https://github.com/wangzan101/Mika/blob/8a51398e1916fe77242ace146a85368802615e5f/docs/dev/architecture.md) · [语音交互](https://github.com/wangzan101/Mika/blob/8a51398e1916fe77242ace146a85368802615e5f/docs/features.en.md#hold-to-talk) · [VoiceInput.kt](https://github.com/wangzan101/Mika/blob/8a51398e1916fe77242ace146a85368802615e5f/app/src/main/java/com/wangzan101/mika/voice/VoiceInput.kt)

手机界面操作使用独立虚拟屏幕、手机助手与界面结构读取，必要时补截图。助手涉及无线调试配对，官方文档也按 Android 版本区分聊天与操作应用的要求。对于已有稳定系统接口、应用提供的深链或明确 API 的动作，可以优先封装成独立能力；真机验证后再决定首版是否需要通用界面操作。Mika 的 `ActionExecutor` 和来源能力表可以参考，执行层按动作的来源、实际权限和检查结果决定是否放行。 [手机操作说明](https://github.com/wangzan101/Mika/blob/8a51398e1916fe77242ace146a85368802615e5f/docs/features.en.md#operates-any-app-without-taking-over-your-screen) · [ActionExecutor.kt](https://github.com/wangzan101/Mika/blob/8a51398e1916fe77242ace146a85368802615e5f/core/src/main/kotlin/com/wangzan101/mika/core/action/ActionExecutor.kt) · [OriginCapabilities.kt](https://github.com/wangzan101/Mika/blob/8a51398e1916fe77242ace146a85368802615e5f/app/src/main/java/com/wangzan101/mika/task/OriginCapabilities.kt)

### 电脑连接和工作台

电脑上的终端、Skill 或 MCP 客户端发目标给 Android 端。CLI 与 MCP 共用手机任务服务，手机进行规划、执行和记录。电脑可查询、等待、补充要求和取消。USB、私有网络以及可选的自托管中继各有适用条件。中继模式由手机主动发起连接，请求仍由手机验证。上游区分配对、设备通道、请求访问权限以及来源允许的工具。初次提交可带请求编号，任务回执丢失时按编号找原任务。已接收但结果一时拿不到，和确认离线是两种状态。 [电脑连接](https://github.com/wangzan101/Mika/blob/8a51398e1916fe77242ace146a85368802615e5f/docs/computer.en.md) · [CLI 和 HTTP 契约](https://github.com/wangzan101/Mika/blob/8a51398e1916fe77242ace146a85368802615e5f/docs/cli.en.md#http-contract) · [中继设计](https://github.com/wangzan101/Mika/blob/8a51398e1916fe77242ace146a85368802615e5f/docs/dev/remote-mcp.md)

`mika ui` 在电脑回环地址提供网页工作台，可提交任务、查看步骤、答问题和取消。支持任务恢复的手机允许工作台用原提交编号找回回执；暂时找不到时可以用同一编号重试。电脑查看手机保存的历史是单独的授权，默认关闭。普通远程任务记录导出按远程任务归属找对应运行，可读已落盘的步骤，并区分进行中、找不到和记录已清理。导出会再次脱敏，截图文件不随普通任务记录一起导出。 [桌面工作台与导出](https://github.com/wangzan101/Mika/blob/8a51398e1916fe77242ace146a85368802615e5f/docs/computer.en.md#task-desk-mika-ui) · [RemoteRunExport.kt](https://github.com/wangzan101/Mika/blob/8a51398e1916fe77242ace146a85368802615e5f/app/src/main/java/com/wangzan101/mika/task/RemoteRunExport.kt)

Mika 自带的是电脑委托手机的完整产品流程。反向可以利用 Mika 自己的 MCP 客户端，接一个单独开发的桌面分析服务。查阅范围内没找到 Mika 自带的桌面仓库登记、只读文件授权、桌面任务管理和回执协议。把模型提供方配置为电脑上的地址，也只会把推理请求交给该地址。 [MCP 客户端](https://github.com/wangzan101/Mika/blob/8a51398e1916fe77242ace146a85368802615e5f/core/src/main/kotlin/com/wangzan101/mika/core/assembly/McpClientProvider.kt) · [模型配置与局域网](https://github.com/wangzan101/Mika/blob/8a51398e1916fe77242ace146a85368802615e5f/README.md#faq)

### 普通运行记录与详细 Trace

`RunStore` 按运行保存 `run.json`、`events.jsonl` 和画面文件。用户能实时看步骤、耗时和最终结果；用量摘要与详细记录可以按不同周期保留。另有详细 Trace，在调试版和性能测试版可配置，覆盖模型请求、重试和顶层工具调用，支持查看耗时和输入、输出、缓存 token 等字段。上游也有归档体积、单次运行正文大小和 span 数的上限。Mika 文档中另有成功操作路线的“回放”，会真的执行动作。LocalMobileAgent 的运行过程查看可以先做成纯读取的时间线。 [运行记录与 Trace](https://github.com/wangzan101/Mika/blob/8a51398e1916fe77242ace146a85368802615e5f/docs/dev/architecture.md#13-运行记录) · [DetailedTraces.kt](https://github.com/wangzan101/Mika/blob/8a51398e1916fe77242ace146a85368802615e5f/app/src/main/java/com/wangzan101/mika/record/DetailedTraces.kt)

## Waku Agent

### 运行框架和桌面子代理

Waku 的终端、浏览器、桌面语音和聊天渠道把用户输入交给同一套任务逻辑。模型适配层统一调用形式，工具注册表负责调用，观察回调把进度分发给入口和跟踪组件。循环有步数上限，到限后最多再调用一次模型以现有证据收尾，同时禁用工具。桌面语音网关有本地 Whisper 转写、按键输入和唤醒词模式。可借鉴把语音和文本汇入同一入口，以及在循环之外订阅进度。 [架构](https://github.com/ShenSeanChen/waku-agent/blob/a59bbc4d350715a6acf6363352ef7215fa047acb/docs/architecture.md) · [Agent 循环](https://github.com/ShenSeanChen/waku-agent/blob/a59bbc4d350715a6acf6363352ef7215fa047acb/waku/loop/agent.py) · [语音网关文档](https://github.com/ShenSeanChen/waku-agent/blob/a59bbc4d350715a6acf6363352ef7215fa047acb/docs/integrations.md)

实验工具 `delegate_task` 已接通运行于同一台电脑的 pi 编码代理，接受任务描述、工作目录和超时，回传实时事件和结果。项目目录中的任务可修改代码；临时工作区会记录产出，并可运行产出的脚本。若手机通过 Telegram 等聊天入口驱动电脑上的 Waku，这条链路提供了跨渠道发指令的基础。源码中的实验性委托是通用编码能力，LocalMobileAgent 的只读分析需要独立的工具和执行权限。 [实验委托源码](https://github.com/ShenSeanChen/waku-agent/blob/a59bbc4d350715a6acf6363352ef7215fa047acb/waku/tools/experimental.py) · [委托工作区](https://github.com/ShenSeanChen/waku-agent/blob/a59bbc4d350715a6acf6363352ef7215fa047acb/waku/tools/workspace.py) · [注册规则](https://github.com/ShenSeanChen/waku-agent/blob/a59bbc4d350715a6acf6363352ef7215fa047acb/waku/tools/__init__.py)

### Trace、调试页和评估

Waku 默认写按日分割的 JSONL，用 `turn_id` 把一轮的模型调用、工具、检索和用量关联起来。事件可带相对时间、耗时、工具来源、成败和 token 或费用数据。启用 OpenTelemetry 后可将同一批事件映射为 spans。回复下方的摘要直接从该轮事件生成，可用于展示有限的统计信息。日志会保留完整工具输出，部分参数做脱敏和截断，因此传输和持久化策略要根据 LocalMobileAgent 的数据重新定义。 [追踪源码](https://github.com/ShenSeanChen/waku-agent/blob/a59bbc4d350715a6acf6363352ef7215fa047acb/waku/ops/tracing.py) · [回合摘要与 Trace schema](https://github.com/ShenSeanChen/waku-agent/blob/a59bbc4d350715a6acf6363352ef7215fa047acb/docs/architecture.md#the-turn-receipt)

本地网页的运行详情可展开时间瀑布、工具失败和检索，另有用量和评估视图。逐轮检查直接读跟踪记录，模型评审可以另外触发。网页默认监听回环地址，包含聊天、设置及数据界面，无内置访问认证。适合借鉴的是信息布局和聚合逻辑，跨端接入需要专用凭证和 API。 [调试页](https://github.com/ShenSeanChen/waku-agent/blob/a59bbc4d350715a6acf6363352ef7215fa047acb/docs/tour.md#the-dashboard) · [Dashboard 服务](https://github.com/ShenSeanChen/waku-agent/blob/a59bbc4d350715a6acf6363352ef7215fa047acb/waku/ops/dashboard.py) · [评估和追踪](https://github.com/ShenSeanChen/waku-agent/blob/a59bbc4d350715a6acf6363352ef7215fa047acb/docs/evals.md)

常驻模式把事件先写入 SQLite，按来源和外部编号去重，重启时可恢复已领取的事件。运行结果先入等待投递队列，再由独立分发器发送。运行重放会复用回复的幂等键；如果消息渠道已经收到而本地状态还没提交，部分渠道仍可能收到重复消息。可以借鉴入站事件和出站结果都先持久化，不过重连时应该按任务编号查询和恢复展示。 [常驻模式](https://github.com/ShenSeanChen/waku-agent/blob/a59bbc4d350715a6acf6363352ef7215fa047acb/docs/architecture.md#the-always-on-path) · [入站事件源码](https://github.com/ShenSeanChen/waku-agent/blob/a59bbc4d350715a6acf6363352ef7215fa047acb/waku/alwayson/events.py) · [出站队列源码](https://github.com/ShenSeanChen/waku-agent/blob/a59bbc4d350715a6acf6363352ef7215fa047acb/waku/alwayson/outbox.py)

## 对 LocalMobileAgent 的设计建议

### 手机语音到动作

语音识别先产生转写结果，确认提交后，经与文本相同的入口建立运行。注册表集中管理受支持的动作及其权限，执行层负责参数检查、系统调用、结果读取和记录。手机任务先用实际返回值判断成功，界面显示可核对的进度。跟踪首版可记录一份按序追加的本地事件流，字段覆盖运行编号、事件序号、阶段、来源、耗时、状态、错误码和结果摘要。语音识别、动作执行和用户看见反馈是不同阶段，分别计时。日常记录默认用结构化字段，收起工具细节，在用户主动导出时复核任务和权限。

调试页可从三件事开始。首页按来源、状态和近几次运行筛选；详情定位耗时、失败步骤及相应证据；齿轮配置控制保留和手动导出。最低限度的确定性检查覆盖身份和权限拒绝、语音取消后无任务、执行结果缺失时不能显示成功、重试请求不会创建第二个任务。

### 手机委托电脑做只读分析

手机继续负责发起、显示进度和接收结果。桌面端登记用户明确选中的仓库，并向这台已配对手机公开仓库标识。手机任务只提交仓库标识、目标和请求编号。桌面执行端按标识查本地授权目录，拒绝越过目录边界的路径和链接，把能力限制在列目录、搜索和读取允许的文本。模型可收到这些能力的结果，命令执行、修改文件、读取凭证和外发内容均在该任务权限之外。为文件大小、搜索结果、运行时长和输出设立上限。桌面端需要调用外部模型时，代码出机权限独立配置。

桌面接收后先持久化请求编号和任务状态，重复提交时返回原任务。手机按编号查状态，可在断线后接回同一运行。区分未连接、已接收、运行中、取消中和结束；取消需要桌面确认，网络错误可以先显示状态待核实。用同一任务编号关联两端日志，各端另有运行编号和事件序号。最终结果回传简短结论、仓库内相对路径和行号、检查范围以及尚未验证的项，手机可直接展示。调试所需的详细输入留在桌面侧，另行授权导出。
