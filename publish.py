#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把新版本的 APK 上传到 Cloudflare Worker 并写入带 SHA-256 校验值的更新清单。

用法：
    export HOSHI_BASE_URL="https://stats.anrui33.cc.cd"
    export HOSHI_ADMIN_KEY="你的强随机管理口令"
    python3 publish.py <apk 路径> <versionCode> [versionName] [notes]
"""
import hashlib
import json
import os
import sys
import urllib.request

BASE = os.environ.get("HOSHI_BASE_URL", "https://stats.anrui33.cc.cd").rstrip("/")
ADMIN_KEY = os.environ.get("HOSHI_ADMIN_KEY", "").strip()


def post(path, data, content_type):
    url = f"{BASE}{path}"
    req = urllib.request.Request(
        url,
        data=data,
        headers={
            "Content-Type": content_type,
            "X-Admin-Key": ADMIN_KEY,
            "User-Agent": "HoshiNoCapsule-publisher/37",
        },
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=90) as r:
        return r.status, r.read().decode("utf-8", "replace")


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return 1
    if not ADMIN_KEY:
        print("错误：请先通过环境变量设置管理口令：export HOSHI_ADMIN_KEY=\"...\"", file=sys.stderr)
        return 2

    apk_path = sys.argv[1]
    version_code = int(sys.argv[2])
    version_name = sys.argv[3] if len(sys.argv) > 3 else str(version_code)
    notes = sys.argv[4] if len(sys.argv) > 4 else ""

    with open(apk_path, "rb") as f:
        apk = f.read()
    sha256 = hashlib.sha256(apk).hexdigest()

    print(f"上传 {apk_path}（{len(apk)} 字节，SHA-256: {sha256[:16]}…）…")
    st, body = post("/admin/upload", apk, "application/octet-stream")
    print("  upload ->", st, body)

    info = {
        "versionCode": version_code,
        "versionName": version_name,
        "notes": notes,
        "url": f"{BASE}/dl",
        "sha256": sha256,
    }
    st, body = post("/admin/update", json.dumps(info, ensure_ascii=False).encode("utf-8"),
                    "application/json; charset=utf-8")
    print("  update ->", st, body)
    print(f"发布完成：{BASE}/dl 与 {BASE}/update 已更新（含 SHA-256 校验）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
