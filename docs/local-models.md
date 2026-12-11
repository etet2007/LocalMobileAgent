# 端侧文字与语音验证

Debug APK 内含推理运行时。模型文件单独放在手机的应用专用目录。退出后重新打开应用，文件齐全时会自动选中 Gemma 4，页面也可以切回规则解析做对照。在输入框下按住说话，松手后转写会填入输入框。检查或编辑文字后，再点击「运行指令」。

## 安装模型

先安装并打开一次 Debug APK，系统会为应用创建模型目录。在电脑下载下面的文件，核对 SHA-256。SenseVoice 压缩包里取 `model.int8.onnx` 和 `tokens.txt`。有多台设备时，用 `adb -s <序列号>` 指定测试设备。

| 文件 | 来源 | SHA-256 |
| --- | --- | --- |
| `gemma-4-E2B-it.litertlm` | [Gemma 4 E2B IT 固定版本](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/tree/6e5c4f1e395deb959c494953478fa5cec4b8008f) | `181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c` |
| `model.int8.onnx` | [SenseVoiceSmall INT8](https://k2-fsa.github.io/sherpa/onnx/sense-voice/pretrained.html) | `c71f0ce00bec95b07744e116345e33d8cbbe08cef896382cf907bf4b51a2cd51` |
| `tokens.txt` | 同一个 SenseVoiceSmall 压缩包 | `f449eb28dc567533d7fa59be34e2abca8784f771850c78a47fb731a31429a1dc` |

```sh
model_dir=/sdcard/Android/data/dev.localmobileagent/files/models
adb push gemma-4-E2B-it.litertlm "$model_dir/gemma-4-E2B-it.litertlm"
adb push model.int8.onnx "$model_dir/sensevoice-model.int8.onnx"
adb push tokens.txt "$model_dir/sensevoice-tokens.txt"
```

## 运行离线对照测试

在测试设备开启飞行模式并关闭 Wi-Fi。每个用例运行时都会保持应用在前台。文字用例先比对规则和 Gemma 的动作选择、参数编码及内容、缺参追问与不支持指令。单独启动文字用例时，第一条 Gemma 的耗时包含进程内首次模型初始化，其余使用已加载的模型。逐条结果和耗时在 logcat 的 `LocalModelsTest` 标签下。语音用例读取 16 kHz 单声道的 16 位小端 PCM，内容为「记一下周五带样机」，检查转写能否生成需要用户确认的便签动作。

```sh
say -v Tingting -r 165 -o /tmp/voice-command.aiff '记一下周五带样机'
ffmpeg -i /tmp/voice-command.aiff -ac 1 -ar 16000 -f s16le /tmp/voice-command.pcm
adb push /tmp/voice-command.pcm "$model_dir/voice-command.pcm"
./gradlew :app:assembleDebugAndroidTest
adb install --no-streaming -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w \
    -e class 'dev.localmobileagent.models.LocalModelsTest#reportsTextBaselineWithoutExecutingActions' \
    dev.localmobileagent.test/androidx.test.runner.AndroidJUnitRunner
adb shell am instrument -w \
    -e class 'dev.localmobileagent.models.LocalModelsTest#transcribesPreparedPcmAndRequiresConfirmation' \
    dev.localmobileagent.test/androidx.test.runner.AndroidJUnitRunner
adb logcat -d -s LocalModelsTest
```
