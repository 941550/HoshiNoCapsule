#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把编译好的 classes.dex 与手写的 Android 清单打成 LSPosed 模块 APK。

不依赖 aapt2：直接按 AXML 格式写出二进制 AndroidManifest.xml，并自动从 IslandModule.java 读取版本号。
"""
import binascii
import os
import re
import struct
import sys
import zlib

ROOT = os.path.dirname(os.path.abspath(__file__))
MODULE_JAVA = os.path.join(ROOT, "src", "com", "hoshinocapsule", "IslandModule.java")
DEX = os.path.join(ROOT, "build", "dex", "classes.dex")
ARSC = os.path.join(ROOT, "build", "resources.arsc")
RES_DIR = os.path.join(ROOT, "build", "res")

ANDROID_NS = "http://schemas.android.com/apk/res/android"

ATTR_RES = [
    ("label", 0x01010001),
    ("icon", 0x01010002),
    ("name", 0x01010003),
    ("exported", 0x01010010),
    ("authorities", 0x01010018),
    ("grantUriPermissions", 0x0101001B),
    ("value", 0x01010024),
    ("minSdkVersion", 0x0101020C),
    ("versionCode", 0x0101021B),
    ("versionName", 0x0101021C),
    ("targetSdkVersion", 0x01010270),
    ("allowBackup", 0x01010280),
]


def read_version():
    code = 26
    name = "26"
    if os.path.exists(MODULE_JAVA):
        with open(MODULE_JAVA, "r", encoding="utf-8") as f:
            src = f.read()
        m_code = re.search(r"VERSION_CODE\s*=\s*(\d+)", src)
        m_name = re.search(r'VERSION_NAME\s*=\s*"([^"]+)"', src)
        if m_code:
            code = int(m_code.group(1))
        if m_name:
            name = m_name.group(1)
    return code, name


POOL = []
POOL_IDX = {}


def intern(s):
    idx = POOL_IDX.get(s)
    if idx is None:
        idx = len(POOL)
        POOL.append(s)
        POOL_IDX[s] = idx
    return idx


def u16(v):
    return struct.pack("<H", v & 0xFFFF)


def u32(v):
    return struct.pack("<I", v & 0xFFFFFFFF)


class Attr:
    def __init__(self, name, dtype, data, raw=None, ns=ANDROID_NS):
        self.name = name
        self.dtype = dtype
        self.data = data
        self.raw = raw
        self.ns = ns


def str_attr(name, value):
    return Attr(name, 0x03, None, raw=value)


def int_attr(name, value):
    return Attr(name, 0x10, value)


def bool_attr(name, value):
    return Attr(name, 0x12, 0xFFFFFFFF if value else 0)


def ref_attr(name, res_id):
    return Attr(name, 0x01, res_id)


class Node:
    def __init__(self, name, attrs=(), children=()):
        self.name = name
        self.attrs = list(attrs)
        self.children = list(children)


def encode_node(node):
    out = b""
    attrs = sorted(node.attrs, key=lambda a: intern(a.name))
    body = u32(0xFFFFFFFF)
    body += u32(intern(node.name))
    body += u16(0x14)
    body += u16(0x14)
    body += u16(len(attrs))
    body += u16(0) + u16(0) + u16(0)
    for a in attrs:
        ns_idx = 0xFFFFFFFF if a.ns is None else intern(a.ns)
        if a.dtype == 0x03:
            raw_idx = intern(a.raw)
            data = raw_idx
        else:
            raw_idx = 0xFFFFFFFF
            data = a.data
        body += u32(ns_idx)
        body += u32(intern(a.name))
        body += u32(raw_idx)
        body += u16(8)
        body += b"\x00"
        body += bytes([a.dtype])
        body += u32(data)
    header = u32(0) + u32(0xFFFFFFFF)
    out += u16(0x0102) + u16(0x0010) + u32(0x0010 + len(body)) + header + body
    for child in node.children:
        out += encode_node(child)
    end_body = u32(0xFFFFFFFF) + u32(intern(node.name))
    out += u16(0x0103) + u16(0x0010) + u32(0x0010 + len(end_body)) + u32(0) + u32(0xFFFFFFFF) + end_body
    return out


def build_manifest_tree(ver_code, ver_name):
    app = Node("application", [
        str_attr("label", "Hoshi no Capsule"),
        ref_attr("icon", 0x7F010000),
        bool_attr("allowBackup", False),
    ], [
        Node("activity", [
            str_attr("name", ".MainActivity"),
            bool_attr("exported", True),
        ], [
            Node("intent-filter", [], [
                Node("action", [str_attr("name", "android.intent.action.MAIN")]),
                Node("category", [str_attr("name", "android.intent.category.LAUNCHER")]),
            ]),
        ]),
        Node("activity", [
            str_attr("name", ".SettingsActivity"),
            bool_attr("exported", False),
        ]),
        Node("provider", [
            str_attr("name", ".ApkProvider"),
            str_attr("authorities", "com.hoshinocapsule.files"),
            bool_attr("exported", False),
            bool_attr("grantUriPermissions", True),
        ]),
        Node("meta-data", [
            str_attr("name", "xposedmodule"),
            bool_attr("value", True),
        ]),
        Node("meta-data", [
            str_attr("name", "xposeddescription"),
            str_attr("value", "把 FlClash 的实时网速送上星河岛胶囊与卡片"),
        ]),
        Node("meta-data", [
            str_attr("name", "xposedminversion"),
            int_attr("value", 102),
        ]),
    ])
    uses_sdk = Node("uses-sdk", [
        int_attr("minSdkVersion", 26),
        int_attr("targetSdkVersion", 36),
    ])
    permission = Node("uses-permission", [
        str_attr("name", "android.permission.INTERNET"),
    ])
    install_perm = Node("uses-permission", [
        str_attr("name", "android.permission.REQUEST_INSTALL_PACKAGES"),
    ])
    queries = Node("queries", [], [
        Node("package", [str_attr("name", "com.astraflow.tool")]),
        Node("package", [str_attr("name", "com.follow.clash")]),
    ])
    manifest = Node("manifest", [
        int_attr("versionCode", ver_code),
        str_attr("versionName", ver_name),
        Attr("package", 0x03, None, raw="com.hoshinocapsule", ns=None),
    ], [uses_sdk, permission, install_perm, queries, app])
    return manifest


def build_axml(ver_code, ver_name):
    for name, _ in ATTR_RES:
        intern(name)
    intern("android")
    intern(ANDROID_NS)
    intern("package")
    tree = build_manifest_tree(ver_code, ver_name)

    def prewalk(n):
        intern(n.name)
        for a in n.attrs:
            intern(a.name)
            if a.raw is not None:
                intern(a.raw)
            if a.ns is not None:
                intern(a.ns)
        for c in n.children:
            prewalk(c)

    prewalk(tree)

    blob = b""
    offsets = []
    for s in POOL:
        offsets.append(len(blob))
        blob += u16(len(s)) + s.encode("utf-16-le") + u16(0)
    blob += b"\x00" * ((4 - len(blob) % 4) % 4)
    header_size = 28
    strings_start = header_size + 4 * len(POOL)
    pool = u16(0x0001) + u16(header_size) + u32(strings_start + len(blob))
    pool += u32(len(POOL)) + u32(0) + u32(0) + u32(strings_start) + u32(0)
    for off in offsets:
        pool += u32(off)
    pool += blob

    res = u16(0x0180) + u16(0x0008) + u32(8 + 4 * len(ATTR_RES))
    for _, rid in ATTR_RES:
        res += u32(rid)

    ns_body = u32(0) + u32(0xFFFFFFFF) + u32(intern("android")) + u32(intern(ANDROID_NS))
    ns_start = u16(0x0100) + u16(0x0010) + u32(8 + len(ns_body)) + ns_body
    ns_end = u16(0x0101) + u16(0x0010) + u32(8 + len(ns_body)) + ns_body

    nodes = encode_node(tree)
    body = pool + res + ns_start + nodes + ns_end
    return u16(0x0003) + u16(0x0008) + u32(8 + len(body)) + body


def write_zip(path, entries):
    """entries: list of (name, data, compress). Stored entries are 4-byte aligned."""
    out = []
    cd = []
    offset = 0
    # 固定合法 DOS 日期（2026-01-01 00:00:00），避免 1980-00-00 在部分解压器中报警告
    dos_time = 0
    dos_date = ((2026 - 1980) << 9) | (1 << 5) | 1
    for name, data, compress in entries:
        name_b = name.encode("utf-8")
        if compress:
            co = zlib.compressobj(9, zlib.DEFLATED, -15)
            body = co.compress(data) + co.flush()
            method = 8
        else:
            body = data
            method = 0
        crc = binascii.crc32(data) & 0xFFFFFFFF
        extra = b""
        if not compress:
            pad = (4 - ((offset + 30 + len(name_b)) % 4)) % 4
            extra = b"\x00" * pad
        lh = struct.pack("<IHHHHHIIIHH", 0x04034B50, 20, 0, method, dos_time, dos_date,
                         crc, len(body), len(data), len(name_b), len(extra))
        out.append(lh)
        out.append(name_b)
        out.append(extra)
        out.append(body)
        cd_entry = struct.pack("<IHHHHHHIIIHHHHHII", 0x02014B50, 20, 20, 0, method, dos_time, dos_date,
                               crc, len(body), len(data), len(name_b), 0, 0, 0, 0, 0,
                               offset)
        cd.append(cd_entry + name_b)
        offset += 30 + len(name_b) + len(extra) + len(body)
    cd_data = b"".join(cd)
    eocd = struct.pack("<IHHHHIIH", 0x06054B50, 0, 0, len(entries), len(entries),
                       len(cd_data), offset, 0)
    with open(path, "wb") as f:
        f.write(b"".join(out))
        f.write(cd_data)
        f.write(eocd)


def main():
    ver_code, ver_name = read_version()
    out_apk = os.path.join(ROOT, "dist", f"HoshiNoCapsule-{ver_name}-unsigned.apk")
    xml = build_axml(ver_code, ver_name)
    os.makedirs(os.path.dirname(out_apk), exist_ok=True)
    entries = [("AndroidManifest.xml", xml, True)]
    if os.path.exists(ARSC):
        with open(ARSC, "rb") as f:
            entries.append(("resources.arsc", f.read(), False))
    with open(DEX, "rb") as f:
        entries.append(("classes.dex", f.read(), True))
    for dirpath, _, filenames in os.walk(RES_DIR):
        for fn in sorted(filenames):
            full = os.path.join(dirpath, fn)
            rel = os.path.relpath(full, RES_DIR).replace(os.sep, "/")
            with open(full, "rb") as f:
                entries.append((rel, f.read(), False))
    entries.append(("META-INF/xposed/module.prop",
                    b"minApiVersion=102\ntargetApiVersion=102\nstaticScope=true\nexceptionMode=protective\n",
                    True))
    entries.append(("META-INF/xposed/scope.list",
                    b"com.android.systemui\ncom.follow.clash\n", True))
    entries.append(("META-INF/xposed/java_init.list",
                    b"com.hoshinocapsule.IslandModule\n", True))
    write_zip(out_apk, entries)
    print(f"wrote {out_apk} ({os.path.getsize(out_apk)} bytes, versionCode={ver_code})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
