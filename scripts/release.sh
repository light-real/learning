#!/usr/bin/env bash
# 构建、签名并发布 Meridian 正式包，同时生成自托管更新清单。
#
#   ./scripts/release.sh "更新说明"            # 构建并发布到服务器
#   ./scripts/release.sh "更新说明" --no-publish  # 只构建并写入 dist/
#
# 需要 android-native/keystore.properties（已被 git 忽略）。没有它时 Gradle 会退回 debug 签名，
# 脚本会拒绝发布：不同签名的 APK 无法覆盖安装。
set -euo pipefail
cd "$(dirname "$0")/.."
# Windows Python 重定向 stdout 默认走 ANSI 代码页；清单是 UTF-8。
export PYTHONUTF8=1

NOTES="${1:-常规更新}"
PUBLISH=1
if [ "${2:-}" = "--no-publish" ]; then PUBLISH=0; fi

if [ ! -f android-native/keystore.properties ]; then
  echo "缺少 android-native/keystore.properties，拒绝发布 debug 签名包。" >&2
  exit 1
fi

# Windows 自带一个会打开商店的 python3 别名，先探测再决定。
PY=python3
if ! "$PY" -c 'import sys' >/dev/null 2>&1; then PY=python; fi
if ! "$PY" -c 'import sys' >/dev/null 2>&1; then
  echo "需要 Python 3 来生成更新清单" >&2
  exit 1
fi

SDK="$(sed -n 's/^sdk.dir=//p' android-native/local.properties | tr -d '\r' | head -1)"
if [ -z "$SDK" ]; then
  echo "android-native/local.properties 缺少 sdk.dir" >&2
  exit 1
fi
APKSIGNER="$(ls "$SDK"/build-tools/*/apksigner* 2>/dev/null | sort | tail -1)"
if [ -z "$APKSIGNER" ]; then
  echo "找不到 apksigner（$SDK/build-tools）" >&2
  exit 1
fi

(cd android-native && sh ./gradlew :app:assembleRelease)

APK=android-native/app/build/outputs/apk/release/app-release.apk
META=android-native/app/build/outputs/apk/release/output-metadata.json
[ -f "$APK" ] || { echo "未找到 release APK" >&2; exit 1; }

VERSION_LINE="$("$PY" - "$META" <<'PY'
import json, sys
element = json.load(open(sys.argv[1], encoding="utf-8"))["elements"][0]
print(element["versionCode"], element["versionName"])
PY
)"
VERSION_CODE="${VERSION_LINE%% *}"
VERSION_NAME="${VERSION_LINE#* }"

# 当前正式证书是 CN=TradeSim（App 早期叫 TradeSim）。换证书后这里要同步改。
"$APKSIGNER" verify --print-certs "$APK" | grep -q "CN=TradeSim" || {
  echo "APK 不是正式 release 证书签名，停止发布。" >&2
  exit 1
}

mkdir -p dist
DIST_APK="dist/meridian-${VERSION_NAME}.apk"
cp "$APK" "$DIST_APK"
cp "$APK" "Meridian-${VERSION_NAME}-release.apk"
SHA="$(sha256sum "$DIST_APK" | cut -d' ' -f1)"
SIZE="$(stat -c%s "$DIST_APK")"
URL="https://gbrilliant.xyz/meridian/meridian-${VERSION_NAME}.apk"

"$PY" - "$VERSION_CODE" "$VERSION_NAME" "$URL" "$SHA" "$SIZE" "$NOTES" > dist/update.json <<'PY'
import json, sys
code, name, url, sha, size, notes = sys.argv[1:7]
print(json.dumps({
    "versionCode": int(code),
    "versionName": name,
    "url": url,
    "sha256": sha,
    "size": int(size),
    "notes": notes,
}, ensure_ascii=True, indent=2))
PY

echo "APK: $DIST_APK ($SIZE bytes)"
echo "SHA-256: $SHA"
echo "版本: $VERSION_NAME ($VERSION_CODE)"

if [ "$PUBLISH" = 1 ]; then
  REMOTE=/var/www/typecho/meridian
  ssh vita "mkdir -p $REMOTE"
  scp "$DIST_APK" "vita:$REMOTE/.meridian-${VERSION_NAME}.apk.tmp"
  ssh vita "mv $REMOTE/.meridian-${VERSION_NAME}.apk.tmp $REMOTE/meridian-${VERSION_NAME}.apk"
  scp dist/update.json "vita:$REMOTE/.update.json.tmp"
  ssh vita "mv $REMOTE/.update.json.tmp $REMOTE/update.json"
  # 下载页由服务器上的 Python 脚本按实际目录生成。
  scp scripts/meridian-index.py vita:/usr/local/bin/meridian-index.py
  ssh vita "chmod +x /usr/local/bin/meridian-index.py && python3 /usr/local/bin/meridian-index.py $REMOTE"
  ssh vita "chown -R www-data:www-data $REMOTE && chmod 644 $REMOTE/*"
  echo "已发布: https://gbrilliant.xyz/meridian/update.json"
  echo "下载页: https://gbrilliant.xyz/meridian/"
fi
