#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
T=tools

# 自动从 IslandModule.java 提取统一版本号
VER=$(python3 -c 'import re; s=open("src/com/hoshinocapsule/IslandModule.java", encoding="utf-8").read(); print(re.search(r"VERSION_NAME\s*=\s*\"([^\"]+)\"", s).group(1))')

# 兼容标准 javac 与内置 jdk.compiler 模块
if command -v javac >/dev/null 2>&1; then
  JAVAC_CMD=(javac)
else
  JAVAC_CMD=(java -m jdk.compiler/com.sun.tools.javac.Main)
fi

rm -rf build dist
mkdir -p build/classes build/dex dist

echo "[1/4] 生成图标与 resources.arsc"
python3 make_res.py

echo "[2/4] 编译 Java 源码 (v${VER})"
"${JAVAC_CMD[@]}" -encoding UTF-8 -source 8 -target 8 -Xlint:-options \
  -cp "$T/android.jar:$T/libxposed-api-102-classes.jar:$T/astraisland-sdk-0.1.3-classes.jar:$T/kotlin-stdlib-2.1.20.jar:$T/annotations-13.0.jar" \
  -d build/classes $(find src -name '*.java' | sort)

echo "[3/4] R8 裁剪冗余标准库并生成 classes.dex"
java -cp "$T/r8.jar" com.android.tools.r8.R8 --release --min-api 26 \
  --lib "$T/android.jar" \
  --lib "$T/libxposed-api-102-classes.jar" \
  --pg-conf r8-rules.pro \
  --output build/dex \
  $(find build/classes -name '*.class' | sort) \
  "$T/astraisland-sdk-0.1.3-classes.jar" \
  "$T/kotlin-stdlib-2.1.20.jar"

echo "[4/4] 打包 AXML 并执行 v2/v3 签名"
python3 pack_apk.py
java -jar "$T/uber-apk-signer.jar" -a "dist/HoshiNoCapsule-${VER}-unsigned.apk" -o dist --allowResign --skipZipAlign
cp -f "dist/HoshiNoCapsule-${VER}-debugSigned.apk" "HoshiNoCapsule-${VER}.apk"
echo "完成: HoshiNoCapsule-${VER}.apk ($(wc -c < "HoshiNoCapsule-${VER}.apk") bytes)"
