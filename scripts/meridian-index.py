#!/usr/bin/env python3
"""Regenerate the APK listing page for the self-hosted update directory.

    python3 meridian-index.py /var/www/typecho/meridian

Scans the directory for ``meridian-<major>.<minor>.<patch>.apk``, reads ``update.json`` when it is
present to mark the current release and show its notes, and writes ``index.html`` next to the APKs.
The page is static and mobile-first: nginx serves it with ``index index.html`` and no PHP is
involved. Everything is inlined, so the page is a single request.

Run it after every publish (release.sh does), and by hand after deleting old APKs. Only the Python
standard library is used, so it runs on the bare server interpreter.
"""

import html
import json
import os
import re
import sys
from datetime import datetime, timezone

NAME = re.compile(r"^meridian-(\d+)\.(\d+)\.(\d+)\.apk$")

STYLE = """
:root{
  --bg:#ffffff;--surface:#f6f6f6;--ink:#171717;--muted:#666;--faint:#9a9a9a;
  --line:#e8e8e8;--accent:#171717;--accent-ink:#ffffff;--badge:#171717;--badge-ink:#ffffff;
  --radius:14px;
  --sans:-apple-system,BlinkMacSystemFont,"Segoe UI","PingFang SC","Hiragino Sans GB","Microsoft YaHei","Source Han Sans SC","Noto Sans CJK SC",sans-serif;
  color-scheme:light dark;
}
@media (prefers-color-scheme:dark){
  :root{
    --bg:#121212;--surface:#1c1c1c;--ink:#ededed;--muted:#a0a0a0;--faint:#767676;
    --line:#2a2a2a;--accent:#ededed;--accent-ink:#121212;--badge:#ededed;--badge-ink:#121212;
  }
}
*,*::before,*::after{box-sizing:border-box}
html{-webkit-text-size-adjust:100%}
body{
  margin:0;background:var(--bg);color:var(--ink);
  font:16px/1.6 var(--sans);
  -webkit-font-smoothing:antialiased;text-rendering:optimizeLegibility;
  -webkit-tap-highlight-color:transparent;
}
.wrap{
  max-width:560px;margin:0 auto;
  padding:calc(28px + env(safe-area-inset-top)) calc(20px + env(safe-area-inset-right))
          calc(40px + env(safe-area-inset-bottom)) calc(20px + env(safe-area-inset-left));
}
header{display:flex;align-items:baseline;gap:10px;flex-wrap:wrap}
h1{margin:0;font-size:26px;font-weight:650;letter-spacing:-.02em}
.tagline{margin:0;color:var(--faint);font-size:14px}
h2{margin:0 0 10px;font-size:13px;font-weight:600;color:var(--muted);letter-spacing:.04em}
section{margin-top:28px}
.cta{
  display:flex;align-items:center;gap:14px;min-height:68px;padding:16px 18px;
  border-radius:var(--radius);background:var(--accent);color:var(--accent-ink);
  text-decoration:none;touch-action:manipulation;transition:opacity .15s;
}
.cta:active{opacity:.82}
.cta-text{display:flex;flex-direction:column;gap:2px;min-width:0;flex:1}
.cta-title{font-size:17px;font-weight:600;letter-spacing:-.01em}
.cta-sub{font-size:13.5px;opacity:.72;font-variant-numeric:tabular-nums}
.cta-icon{
  flex:none;width:24px;height:24px;display:block;opacity:.92;
}
.notes{
  margin-top:14px;padding:16px 18px;border-radius:var(--radius);background:var(--surface);
}
.notes p{margin:0;color:var(--muted);font-size:14.5px;line-height:1.72;white-space:pre-wrap;
  word-break:break-word}
.list{
  border:1px solid var(--line);border-radius:var(--radius);overflow:hidden;
}
.row{
  display:flex;align-items:center;gap:12px;min-height:60px;padding:13px 16px;
  text-decoration:none;color:inherit;touch-action:manipulation;
}
.row+.row{border-top:1px solid var(--line)}
.row:active{background:var(--surface)}
.row-main{display:flex;flex-direction:column;gap:1px;min-width:0;flex:1}
.ver{display:flex;align-items:center;gap:8px;font-size:16px;font-weight:600;
  font-variant-numeric:tabular-nums;letter-spacing:-.01em}
.badge{
  font-size:11px;font-weight:600;padding:2px 7px;border-radius:99px;letter-spacing:.02em;
  background:var(--badge);color:var(--badge-ink);
}
.meta{color:var(--faint);font-size:13px;font-variant-numeric:tabular-nums}
.row-icon{flex:none;width:22px;height:22px;color:var(--faint)}
.empty{margin:0;padding:22px 18px;color:var(--faint);font-size:14.5px}
details{
  margin-top:32px;padding-top:18px;border-top:1px solid var(--line);
}
summary{
  cursor:pointer;color:var(--muted);font-size:14px;font-weight:500;list-style:none;
  padding:4px 0;touch-action:manipulation;
}
summary::-webkit-details-marker{display:none}
summary::before{content:"▸ ";color:var(--faint)}
details[open] summary::before{content:"▾ "}
details p{margin:10px 0 0;color:var(--muted);font-size:14px;line-height:1.75}
footer{margin-top:20px;color:var(--faint);font-size:12.5px}
"""

DOWNLOAD_ICON = (
    '<svg class="row-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" '
    'stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">'
    '<path d="M12 3v12"/><path d="m7 10 5 5 5-5"/><path d="M5 21h14"/></svg>'
)

ARROW_ICON = (
    '<svg class="cta-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" '
    'stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">'
    '<path d="M12 3v12"/><path d="m7 10 5 5 5-5"/><path d="M5 21h14"/></svg>'
)

PAGE = """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<title>Meridian · 安装包下载</title>
<meta name="robots" content="noindex">
<meta name="theme-color" content="#ffffff" media="(prefers-color-scheme: light)">
<meta name="theme-color" content="#121212" media="(prefers-color-scheme: dark)">
<style>__STYLE__</style>
</head>
<body>
<div class="wrap">
<header>
<h1>Meridian</h1>
<p class="tagline">Android 安装包</p>
</header>
__LATEST__
__HISTORY__
<details>
<summary>安装说明</summary>
<p>点「下载」拿到 APK，下载完成后点开文件安装。若系统提示「不允许安装未知应用」，按提示允许 Meridian 安装应用，再返回重试。</p>
<p>升级会覆盖安装并保留本地数据。只有在签名不变的情况下才能直接覆盖，否则需要先卸载。</p>
</details>
<footer>__GENERATED__ 生成</footer>
</div>
</body>
</html>
"""

LATEST = """<section>
<h2>最新版本</h2>
<a class="cta" href="__FILE__" download>
  <span class="cta-text">
    <span class="cta-title">下载最新版</span>
    <span class="cta-sub">v__VERSION__ · __SIZE__</span>
  </span>
  __ICON__
</a>
__NOTES__
</section>"""

NOTES = """<div class="notes"><p>__TEXT__</p></div>"""

HISTORY = """<section>
<h2>历史版本</h2>
<div class="list">
__ROWS__
</div>
</section>"""

ROW = """<a class="row" href="__FILE__" download>
  <span class="row-main">
    <span class="ver">v__VERSION__</span>
    <span class="meta">__SIZE__ · __DATE__</span>
  </span>
  __ICON__
</a>"""

EMPTY = """<section>
<div class="list"><p class="empty">目录里还没有安装包。</p></div>
</section>"""


def human_size(num):
    if num >= 1024 * 1024:
        return "%.1f MB" % (num / (1024.0 * 1024.0))
    return "%.0f KB" % (num / 1024.0)


def scan(directory):
    entries = []
    for filename in os.listdir(directory):
        match = NAME.match(filename)
        if not match:
            continue
        major, minor, patch = (int(part) for part in match.groups())
        path = os.path.join(directory, filename)
        try:
            stat = os.stat(path)
        except OSError:
            continue
        entries.append({
            "filename": filename,
            "version": "%d.%d.%d" % (major, minor, patch),
            "code": major * 10000 + minor * 100 + patch,
            "size": stat.st_size,
            "date": datetime.fromtimestamp(stat.st_mtime).strftime("%Y-%m-%d"),
        })
    entries.sort(key=lambda entry: (entry["code"], entry["filename"]), reverse=True)
    return entries


def read_manifest(directory):
    """Return (versionName, notes) from update.json, or (None, "") when it is missing or bad."""
    path = os.path.join(directory, "update.json")
    if not os.path.isfile(path):
        return None, ""
    try:
        with open(path, encoding="utf-8") as handle:
            data = json.load(handle)
    except (OSError, ValueError) as error:
        sys.stderr.write("忽略无法解析的 update.json: %s\n" % error)
        return None, ""
    version = str(data.get("versionName", "")).strip() or None
    notes = str(data.get("notes", "")).strip()
    return version, notes


def render(entries, latest_version, notes):
    generated = datetime.now(timezone.utc).astimezone().strftime("%Y-%m-%d %H:%M")

    if not entries:
        return PAGE.replace("__STYLE__", STYLE) \
                   .replace("__LATEST__", EMPTY) \
                   .replace("__HISTORY__", "") \
                   .replace("__GENERATED__", generated)

    # update.json names the version the app will actually update to; fall back to the newest file
    # in the directory when the manifest is missing or points at a file that is not here.
    versions = {entry["version"] for entry in entries}
    latest = latest_version if latest_version in versions else entries[0]["version"]
    top = next(entry for entry in entries if entry["version"] == latest)
    older = [entry for entry in entries if entry["version"] != latest]

    latest_block = (LATEST
                    .replace("__FILE__", html.escape(top["filename"]))
                    .replace("__VERSION__", html.escape(top["version"]))
                    .replace("__SIZE__", human_size(top["size"]))
                    .replace("__ICON__", ARROW_ICON))
    if notes:
        latest_block = latest_block.replace("__NOTES__", NOTES.replace("__TEXT__", html.escape(notes)))
    else:
        latest_block = latest_block.replace("__NOTES__", "")

    if older:
        rows = "\n".join(ROW
                         .replace("__FILE__", html.escape(entry["filename"]))
                         .replace("__VERSION__", html.escape(entry["version"]))
                         .replace("__SIZE__", human_size(entry["size"]))
                         .replace("__DATE__", entry["date"])
                         .replace("__ICON__", DOWNLOAD_ICON)
                         for entry in older)
        history_block = HISTORY.replace("__ROWS__", rows)
    else:
        history_block = ""

    return (PAGE.replace("__STYLE__", STYLE)
                .replace("__LATEST__", latest_block)
                .replace("__HISTORY__", history_block)
                .replace("__GENERATED__", generated))


def main(argv):
    if len(argv) != 2:
        sys.stderr.write("用法: meridian-index.py <目录>\n")
        return 2
    directory = os.path.abspath(argv[1])
    if not os.path.isdir(directory):
        sys.stderr.write("不是目录: %s\n" % directory)
        return 2

    entries = scan(directory)
    latest_version, notes = read_manifest(directory)
    page = render(entries, latest_version, notes)

    target = os.path.join(directory, "index.html")
    temporary = target + ".tmp"
    with open(temporary, "w", encoding="utf-8") as handle:
        handle.write(page)
    os.replace(temporary, target)
    sys.stdout.write("已生成 %s（%d 个安装包）\n" % (target, len(entries)))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
