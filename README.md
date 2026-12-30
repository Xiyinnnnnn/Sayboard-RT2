# Sayboard-RT2

Sayboard 语音键盘的 sherpa-onnx 版：底层运行时从 Vosk 换成 **sherpa-onnx**，并支持把流式模型（默认 X-ASR 480ms int8，中英标点）随 APK 预置，装完即离线可用。

键盘界面保持与上游一致；设置页为 Material 3。

## 构建

1. `app/libs/` 放入 `sherpa-onnx-1.13.8.aar`（<https://github.com/k2-fsa/sherpa-onnx/releases>）
2. 解包 `sherpa-onnx-x-asr-480ms-streaming-zipformer-transducer-zh-en-punct-int8-2026-06-05.tar.bz2`，
   取 `encoder.int8.onnx`、`decoder.onnx`、`joiner.int8.onnx`、`tokens.txt`
   放入 `app/src/main/assets/bundled_models/zh/x-asr-480ms-int8/`
3. `./gradlew assembleRelease` → `app/build/outputs/apk/release/Sayboard_arm64-v8a.apk`（仅 arm64-v8a）

首次启动会把预置模型释放到 `Android/data/com.elishaazaria.sayboard/files/Models/zh/x-asr-480ms-int8/` 并设为默认模型。长按模型卡片可调参数（线程数、解码方式、断句阈值等）。

## 与上游的差别

- 识别引擎：Vosk/JNA → sherpa-onnx（流式 transducer）
- 模型管理：支持导入 `.zip` / `.tar.bz2`，内置模型随包预置
- 设置页 UI：Material 3（动态取色）

## 致谢

- [Sayboard](https://github.com/elishaazaria/Sayboard) — 原项目，本仓库由其改造而来
- [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) — 语音识别运行时与 X-ASR 模型

## 许可

GPL-3.0，见 [LICENSE.txt](LICENSE.txt)。
