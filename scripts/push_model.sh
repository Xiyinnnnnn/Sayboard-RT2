#!/usr/bin/env bash
set -euo pipefail

LOCAL_MODEL_DIR="${1:-}"
MODEL_NAME="$(basename "${LOCAL_MODEL_DIR%/}")"
REMOTE_DIR="/sdcard/Android/data/com.elishaazaria.sayboard/files/models/zh/${MODEL_NAME}"

if [[ -z "$LOCAL_MODEL_DIR" || ! -d "$LOCAL_MODEL_DIR" ]]; then
  echo "用法: $0 <解压后的X-ASR模型目录>"
  exit 1
fi

adb shell mkdir -p "$REMOTE_DIR"
adb push "${LOCAL_MODEL_DIR}/." "$REMOTE_DIR/"
adb shell ls -lh "$REMOTE_DIR"
echo "完成！打开 Sayboard 设置页即可看到已识别的模型。"
