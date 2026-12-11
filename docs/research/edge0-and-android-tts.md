# Edge0、Google AI Edge Gallery 与 Android 中文播报

核对日期为 2026-12-11。Edge0 指 [edge0.ai](https://edge0.ai/#top)，其语音合成模型叫 Audio8 TTS。Google AI Edge Gallery 是 Google 的端侧模型体验应用。两边可以放到同一项目中评估，语言模型负责理解指令，TTS 负责读出结果。

## 先怎么选

- **意图解析与工具调用**先用 Gallery 上的 Gemma 4 E2B 验证，接入应用时用 LiteRT-LM。Gallery 也有工具调用和语音输入示例，适合拿来比较结构化输出质量。
- **首版普通话播报**优先试当前手机的系统离线声音，同时用 Gallery 的 MediaPipe Kokoro-82M 做开权重基线。若系统声音不满足自然度要求，Kokoro 是有官方 Android 接入说明的替代。
- **Edge0 的高音质对照**用 Audio8-TTS-Realistic-Air 0.6B。手机端 Audio8 实验优先看 Preview 0.1B INT8，但应先验证起声延迟和连续播放。将 TTS 做成独立适配器，同一条动作回执可以在各引擎间切换比较。

本次阅读了两家官方资料与固定版本源码，并只读检查了 OPPO PLJ110（Android 17、MT6993）。系统只返回了 OPlus 的 TTS 服务，Gallery 与 Google Speech Recognition & Synthesis 的包路径未找到。尚未安装应用、确认 OPlus 音色及其离线状态、生成同文对照音频或测量手机端性能。

## 1. Google AI Edge Gallery 的效果能确认到哪一步

| 能力 | 有哪些证据 | 放到本项目怎么用 |
| --- | --- | --- |
| Gemma 4 E2B 离线推理 | Google 在 S26 Ultra 上报告 GPU 首 token 约 0.3 s、解码 52 token/s，CPU 约 1.8 s、47 token/s。E4B 在相同官方表里，GPU 约 0.8 s、22 token/s。 | E2B 更值得先上手测短指令。上述是模型推理指标。用户松手到工具回执还要算转写、完整参数生成、校验和执行，PLJ110 不能直接套用这些数字。 [Gemma 4 官方性能数据](https://developers.google.com/edge/litert-lm/models/gemma-4#performance_summary) |
| 应用动作 | Gallery Mobile Actions 提供固定工具表的端侧演示，工具通过回调交给应用。 | 可借鉴工具声明与参数传递。对自己应用的中文语音任务，需要单独跑正确率、缺参行为和执行回执。 [Gallery 1.0.24 动作源码](https://github.com/google-ai-edge/gallery/blob/1.0.24/Android/src/app/src/main/java/com/google/ai/edge/gallery/customtasks/mobileactions/MobileActionsTools.kt) |
| ML Kit GenAI TTS | Google 报告受支持配置约 100 ms 起声，24 kHz。Android API 公开列出 21 个 locale，其中没有普通话或粤语。设备、Google 语音服务及音色下载状态都会影响可用性。 | 对英文语音体验可取样。普通话首版优先对比下一行或 Android 系统声音。 [Google 的语音功能说明](https://developers.googleblog.com/en/on-device-speech-recognition-and-text-to-speech-in-google-ai-edge-gallery/) · [ML Kit 官方语言与状态](https://developers.google.com/ml-kit/genai/text-to-speech/android#supported-languages) |
| MediaPipe Kokoro-82M | Gallery 1.0.24 源码列出 zh-CN 音色，官方 MediaPipe 包约 295 MB，声学模型 INT8、GPU vocoder FP16，输出 24 kHz。MediaPipe 文档提供 Android Kotlin 接口与流式 PCM。Gallery 同时包含平台 TTS、PocketTTS 和 Phonon 路线。 | 可用自己的中文短句试听，并验证 MT6993 后端。记录实际引擎和音色，避免平台回退时误以为在测 Kokoro。 [Gallery 1.0.24 模型清单](https://github.com/google-ai-edge/gallery/blob/1.0.24/Android/src/app/src/main/java/com/google/ai/edge/gallery/services/tts/MediaPipeTtsModels.kt#L247) · [MediaPipe TTS](https://developers.google.cn/edge/mediapipe/solutions/audio/text_to_speech?tab=Android+(Kotlin)) |

Gallery 适合做同一台手机上的第一轮试验。建议分别选定 Gemma 与 TTS 音色，准备好权重后在飞行模式运行，分别记录语音识别、生成、播报表现。模型性能、播报自然度、系统权限状态要各自测量。

## 2. Audio8 的普通话音质

**Realistic Air 0.6B 的卖点是韵律与表达。** 官方试听按相同文本和参考音色对照五个模型，共有 24 条，其中 8 条中文。作者的预印本中，加入自然度优化的训练阶段在其盲听研究里优于同系列早期训练阶段。试听是挑选过的参考样本，盲听研究也没有对比 Gallery 的 Kokoro。[Realistic Air 官方中文试听](https://edge0-ai.github.io/Audio8_TTS/realistic-0.6b/) · [Audio8 论文 §5.3](https://arxiv.org/html/2610.14776v1#S5.SS3)

**自然度、字读得准、音色像参考人是三个维度。** 官方 Seed-TTS 中文 CER 从 Preview 0.6B 的 0.950% 到 Realistic Air 的 1.029%，难中文从 11.510% 到 12.797%，而普通中文的音色相似度由 0.731 升至 0.745。模型版本升级后，音色相似度和中文字符错误率的变化方向不同。另一组作者的 M5-TTS 报告在各自的固定音色与克隆设置下，测得 Kokoro 固定音色的难中文 CER 6.33%、Audio8 Preview 0.1B 克隆音色为 19.63%。这里的任务设置有差异，后者也不是 Realistic Air，因此可用于安排难词测试，无法据此给两家当前 Android 版本排音质名次。[Realistic Air 模型卡](https://huggingface.co/Edge0/Audio8-TTS-Realistic-Air#seed-tts-detail) · [M5-TTS 预印本表 2](https://aslp-lab.github.io/M5-TTS-Demo-Page/m5-tts-v3.pdf#page=9)

【可试听】[Realistic Air 0.6B 同文对照](https://edge0-ai.github.io/Audio8_TTS/realistic-0.6b/) · [Preview 0.1B 日常中英短句](https://edge0-ai.github.io/Audio8_TTS/0.1B/) · [Google MediaPipe TTS 交互入口](https://developers.google.cn/edge/mediapipe/solutions/audio/text_to_speech)。Audio8 的在线生成入口可用同一组中文文案试听，Hugging Face 的 GPU 与排队耗时不适用于端上性能评估。[Preview 0.1B 在线生成](https://huggingface.co/spaces/Edge0/audio8-tts-preview-0-1b) · [Realistic Air 模型卡](https://huggingface.co/Edge0/Audio8-TTS-Realistic-Air)

## 3. Audio8 接进 Android 的成本

| 模型 | 已公开的部署路径 | 项目价值与限制 |
| --- | --- | --- |
| Realistic Air 0.6B | Transformers、SGLang Omni 或官方打补丁的 llama.cpp，后者公开 F32 包约 3.76 GB。其原生手册覆盖桌面路由和流式推理，暂无官方 ONNX 导出。代码与权重采用 Apache 2.0。 | 先作为电脑端音质对照。官方手册没有现成 Android TTS SDK 或真机时延数据。若做手机移植，要验证 NDK 集成、CPU/GPU 性能与 LLM 同驻峰值。 [模型卡](https://huggingface.co/Edge0/Audio8-TTS-Realistic-Air) · [原生部署手册](https://github.com/Edge0-AI/Audio8_TTS/blob/master/guides/llama-cpp.md) |
| Preview 0.6B | 有 CPU ONNX INT4。官方 M2 MacBook Air 测得加载后约 1004 MiB，合成峰值约 1.1–1.2 GiB。代码与权重采用 Apache 2.0。 | 愿意自做 JNI 或 Kotlin 移植且偏好 Apache 2.0 时可对照，Mac 数据仅用于资源量级估计。 [INT4 运行时](https://github.com/Edge0-AI/Audio8_TTS/blob/master/onnx_runtime/README.md) · [权重模型卡](https://huggingface.co/Edge0/Audio8-TTS-Preview-0.6B-ONNX-INT4) |
| Preview 0.1B | 有官方 ONNX INT8，现存权重仓总量约 858 MB，文档估计常规合成所需文件约 0.6 GB。CPU 运行不需要 PyTorch 或联网。0.1B 及 INT8 权重由 Audio8 Community License v1.0 授权，学习研究可用，商业条款按主体营收设门槛。 | 最适合先做 Audio8 手机移植实验。公开参考实现是 Python，Android 版 ONNX Runtime 是底层库，需要接上 tokenizer、生成循环、状态缓存、编解码和播放器，并验证算子及后端。 [0.1B INT8 文件](https://huggingface.co/Edge0/audio8-TTS-0.1B-ONNX-INT8/tree/main) · [参考运行时](https://github.com/Edge0-AI/Audio8_TTS/tree/master/onnx_runtime_0_1b_int8) · [Android ONNX Runtime](https://onnxruntime.ai/docs/get-started/with-mobile.html) · [0.1B 权重许可](https://huggingface.co/Edge0/Audio8-TTS-Preview-0.1b/blob/main/LICENSE) |

最值得提前验证的是 **说第一句话要等多久**。Audio8 上游用 Jetson AGX Thor 的 14 核 Arm 平台测四段长约 6–9 秒的文本。0.1B 默认 CPU 路径平均首音为 20.2 秒，启用 CPU 流式后首音约 2.7 秒，整段合成 RTF 仍为 3.03。RTF 是计算时间除以生成音频时长，低于 1 才能在该测试下持续生成得比播放快。这批数据不是手机实测，但表明只看低内存或能流式输出，无法判断手机 Agent 能否快速搭话。[上游 Arm 实测](https://github.com/Edge0-AI/Audio8_TTS/blob/master/onnx_runtime_0_1b_int8/README.md#speed-options)

Edge0 还有 35B 与 8B 语言模型，可单列测意图解析。35B 的官方 native engine 已在 Android 的 PKR110 CPU 上验证。8B 权重已公开，统一 native engine 的 8B 支持仍列为计划，旧版 Android 应用另有可导入格式。TTS 自己的运行时、权重和性能数据要独立看。[Edge0 平台矩阵](https://edge0.ai/specs) · [Edge0 Native 接入与验证设备](https://github.com/Edge0-AI/Edge0/blob/main/edge0-infer/docs/getting-started.md) · [Edge0 Android 客户端](https://github.com/Edge0-AI/Edge0/blob/main/android/README.md)

## 4. 项目里的对照办法

1. **同文盲听。** 固定 12 条应用回执，覆盖短确认、追问、否定、时间数字、中英混读、专有名词和两句以上的播报。例如「已记下，周五 14:05 带 OPPO 样机」「我找到了 3 条备忘，你想打开哪一条」「我没听清，明早八点半还是今晚八点半？」以各引擎预设或已准备好的音色为起点，分别评分为听清、读对、自然与否。
2. **分阶段计时。** 用同一份文本分别合成，记录初始化、到第一块 PCM、到播放开始、完整合成时间、断音、PSS 和热状态。冷启动、已加载时与连续 10 次分开。另测模型仍驻留时的峰值内存。若先试用公开试听，可以选择音质目标，速度仍要上机。
3. **保证动作结果可靠。** Harness 收到实际执行回执后再生成播报文案，保留精确数字和否定词。将播报作为独立阶段，记录开始、结束、取消与错误；TTS 无法播放时，界面仍展示已经成功提交的动作。点击重新录音时可停止播报，避免把助手自己的声音录成新指令。
