#!/bin/bash
# Install the companion and its model files on the single selected ADB device.
set -eu
cd "$(dirname "$0")"
cache="${DOBBY_MODELS:-$HOME/Library/Caches/Dobby}"
mkdir -p "$cache"
function fetch_model() {
    local name="$1" url="$2" digest="$3"
    if [ ! -f "$cache/$name" ]; then
        curl -fsSL --retry 3 "$url" -o "$cache/$name.part"
        mv "$cache/$name.part" "$cache/$name"
    fi
    echo "$digest  $cache/$name" | shasum -a 256 -c -
}
whisper=https://huggingface.co/csukuangfj/sherpa-onnx-whisper-small/resolve/main
voice=https://huggingface.co/Maximilian228/Geode-TTS-Indic/resolve/main
fetch_model qwen.litertlm 'https://huggingface.co/litert-community/Qwen3-0.6B/resolve/8414150f2e9dcc82449bcc9c5abc404b399a4d06/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm?download=true' e3e290109da4388d65a17510a0c66af91c8039f52d2c465868dbc43c09a776cf
base=https://huggingface.co/csukuangfj/sherpa-onnx-whisper-base/resolve/main
fetch_model base-encoder.int8.onnx "$base/base-encoder.int8.onnx" 0b8fb1304b6109976038efff5ace81720e00386f3ff6b54ee8c75291ca0a1e11
fetch_model base-decoder.int8.onnx "$base/base-decoder.int8.onnx" 9759d217388a01b3a4c7c15533201067b48ae819c4daafc8624e64b9409dc02d
fetch_model base-tokens.txt "$base/base-tokens.txt" b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126
fetch_model gemma.litertlm 'https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/6e5c4f1/gemma-4-E2B-it.litertlm?download=true' 181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c
fetch_model small-encoder.int8.onnx "$whisper/small-encoder.int8.onnx" 4cbe7b22fa9026b843b60a68640c747de05bafb1a11b57edc0e66c232d9f33a9
fetch_model small-decoder.int8.onnx "$whisper/small-decoder.int8.onnx" acad50b5c782696e91b55914cc5ab4f756f1532f76e22aa6fc615f39fb69a8ee
fetch_model small-tokens.txt "$whisper/small-tokens.txt" b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126
fetch_model model.onnx "$voice/ta/model.onnx" aecdb373aec98e0c1c7d457f6bf3f9056b8b9ab1c6cd5c14015aa0a041cd0b65
fetch_model tokens.txt "$voice/ta/tokens.txt" 96708822cbcb17ea335107e6615406df77993dbab5b00bb2b5c5baf59089cb67
fetch_model vocos.onnx "$voice/vocos.onnx" e3a4e56ea8821e351cdadc77dec8817863c50334f32d9680caac201be03abc27
for speaker in lessac ryan; do
    pack="vits-piper-en_US-$speaker-low"
    if [ ! -f "$cache/$pack/tokens.txt" ] || [ ! -d "$cache/$pack/espeak-ng-data" ]; then
        curl -fsSL --retry 3 "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$pack.tar.bz2" -o "$cache/$pack.tar.bz2"
        tar -xjf "$cache/$pack.tar.bz2" -C "$cache"
    fi
done
adb install --no-incremental -r --user 0 Dobby.apk
adb shell am start --user 0 -W -n app.uprex.dobby/.MainActivity
adb push --sync "$cache"/{base-encoder.int8.onnx,base-decoder.int8.onnx,base-tokens.txt,qwen.litertlm} /sdcard/Android/data/app.uprex.dobby/files/
adb push --sync "$cache"/vits-piper-en_US-{lessac,ryan}-low /sdcard/Android/data/app.uprex.dobby/files/
adb push --sync "$cache"/{small-encoder.int8.onnx,small-decoder.int8.onnx,small-tokens.txt,model.onnx,tokens.txt,vocos.onnx,gemma.litertlm} licenses/TAMIL_VOICE.md /sdcard/Android/data/app.uprex.dobby/files/
