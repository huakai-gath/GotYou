#!/bin/sh
# 编译 + 签名 GotYou APK
set -e
cd "$(dirname "$0")"

# 下面三个路径按你的构建环境改成实际位置：
SDK_JAR=/root/workspace/GitHub数据抓取/gh-rank/apk/build/android-34/android.jar
R8_JAR=/root/workspace/GitHub数据抓取/gh-rank/apk/build/r8.jar
KS=/root/workspace/GitHub数据抓取/gh-rank/apk/build/mykey.keystore

# 签名密码走环境变量，不要写死在仓库里：
#   export KS_PASS=你的密钥库密码
#   export KEY_ALIAS=ghrank        # 密钥别名，默认 ghrank
#   export KEY_PASS=你的别名密码   # 默认同 KS_PASS
: "${KS_PASS:?请先 export KS_PASS=密钥库密码}"
KEY_ALIAS=${KEY_ALIAS:-ghrank}
KEY_PASS=${KEY_PASS:-$KS_PASS}

[ -f "$SDK_JAR" ] || { echo "缺 $SDK_JAR"; exit 1; }
[ -f "$R8_JAR" ] || { echo "缺 $R8_JAR"; exit 1; }
[ -f "$KS" ] || { echo "缺 $KS"; exit 1; }

rm -rf build/classes build/dex build/res.apk build/unsigned.apk build/aligned.apk
mkdir -p build/classes build/dex

echo "== 1/5 javac =="
javac -source 8 -target 8 -cp "$SDK_JAR" -d build/classes \
    src/com/princess/ghfetch/*.java src/com/princess/ghfetch/ui/*.java 2>&1 \
    | grep -viE "obsolete|bootstrap|^[0-9]+ warning|已过时" || true

echo "== 2/5 D8 =="
java -cp "$R8_JAR" com.android.tools.r8.D8 --min-api 24 --lib "$SDK_JAR" \
     --output build/dex build/classes/com/princess/ghfetch/*.class \
     build/classes/com/princess/ghfetch/ui/*.class

echo "== 3/5 aapt =="
aapt package -f -M AndroidManifest.xml -S res -A assets -I "$SDK_JAR" -F build/res.apk

echo "== 4/5 zip dex =="
cp build/res.apk build/unsigned.apk
(cd build && zip -q -j unsigned.apk dex/classes.dex)

echo "== 5/5 对齐签名 =="
zipalign -f 4 build/unsigned.apk build/aligned.apk
apksigner sign --ks "$KS" --ks-pass "pass:$KS_PASS" \
    --key-pass "pass:$KEY_PASS" --ks-key-alias "$KEY_ALIAS" \
    --out GotYou.apk build/aligned.apk
apksigner verify GotYou.apk

echo "OK -> $(pwd)/GotYou.apk"
ls -lh GotYou.apk
