#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""从源图生成模块图标，并写出只含 drawable/ic_launcher 的 resources.arsc。"""
import os
import struct

from PIL import Image

ROOT = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(
    ROOT, "assets", "ic_launcher_src.png"
)
RES_DIR = os.path.join(ROOT, "build", "res")
ARSC = os.path.join(ROOT, "build", "resources.arsc")

# density dpi -> 像素尺寸（48dp 图标，Android 8.0+ minSdk 26 原生支持高画质透明 WebP，体积直降 ~85%）
DENSITIES = [
    (160, 48, "res/drawable-mdpi/ic_launcher.webp"),
    (240, 72, "res/drawable-hdpi/ic_launcher.webp"),
    (320, 96, "res/drawable-xhdpi/ic_launcher.webp"),
    (480, 144, "res/drawable-xxhdpi/ic_launcher.webp"),
    (640, 192, "res/drawable-xxxhdpi/ic_launcher.webp"),
]

PACKAGE_ID = 0x7F
TYPE_ID = 1


def u16(v):
    return struct.pack("<H", v & 0xFFFF)


def u32(v):
    return struct.pack("<I", v & 0xFFFFFFFF)


def pad4(b):
    return b + bytes((4 - len(b) % 4) % 4)


def string_pool(strings):
    blob = b""
    offsets = []
    for s in strings:
        offsets.append(len(blob))
        blob += u16(len(s)) + s.encode("utf-16-le") + u16(0)
    blob = pad4(blob)
    header_size = 28
    strings_start = header_size + 4 * len(strings)
    size = strings_start + len(blob)
    out = u16(0x0001) + u16(header_size) + u32(size)
    out += u32(len(strings)) + u32(0) + u32(0) + u32(strings_start) + u32(0)
    for off in offsets:
        out += u32(off)
    return out + blob


def type_spec(entry_count):
    size = 0x0010 + 4 * entry_count
    out = u16(0x0202) + u16(0x0010) + u32(size)
    out += bytes((TYPE_ID, 0)) + u16(0) + u32(entry_count)
    out += bytes(4 * entry_count)
    return out


def type_chunk(density, entry_count, entries):
    """entries: [(key_index, value_string_index)]，config 为 64 字节的现代 ResTable_config。"""
    config = u32(64)                      # config.size
    config += u16(0) + u16(0)             # mcc, mnc
    config += bytes(4)                    # language[2], country[2]
    config += bytes(2) + u16(density)     # orientation, touchscreen, density
    config += bytes(4)                    # keyboard, navigation, inputFlags, inputPad0
    config += u16(0) + u16(0)             # screenWidth, screenHeight
    config += u16(0) + u16(0)             # sdkVersion, minorVersion
    config += u16(0) + u16(0)             # screenLayout2 相关填充
    config += u16(0) + u16(0)             # screenConfigPad2
    config += bytes(28)                   # localeScript/localeVariant 等尾部填充
    assert len(config) == 64, len(config)

    header_size = 84  # 8(chunk) + 2+2+4(typeId/flags/reserved) + 4+4(count/start) + 64(config)
    pad = 4          # 与 aapt2 产物一致：entriesStart 比 headerSize 多 4 字节填充
    entries_start = header_size + pad
    entries_blob = b""
    for key_idx, value_idx in entries:
        entries_blob += u16(8) + u16(0) + u32(key_idx)
        entries_blob += u16(8) + bytes((0, 0x03)) + u32(value_idx)
    size = entries_start + len(entries_blob)
    out = u16(0x0201) + u16(header_size) + u32(size)
    out += bytes((TYPE_ID, 0)) + u16(0)
    out += u32(entry_count) + u32(entries_start)
    out += config + bytes(pad) + entries_blob
    return out


def build_table():
    paths = [p for _, _, p in DENSITIES]
    value_pool = string_pool(paths)
    type_pool = string_pool(["drawable"])
    key_pool = string_pool(["ic_launcher"])

    chunks = type_spec(1)
    for idx, (density, _, _) in enumerate(DENSITIES):
        chunks += type_chunk(density, 1, [(0, idx)])

    header_size = 288
    type_strings_off = header_size
    key_strings_off = type_strings_off + len(type_pool)
    pkg_size = header_size + len(type_pool) + len(key_pool) + len(chunks)

    pkg = u16(0x0200) + u16(header_size) + u32(pkg_size)
    pkg += u32(PACKAGE_ID)
    name = "com.hoshinocapsule".encode("utf-16-le")
    pkg += name + bytes(256 - len(name))
    pkg += u32(type_strings_off) + u32(1)
    pkg += u32(key_strings_off) + u32(1)
    pkg += u32(0)
    assert len(pkg) == 288, len(pkg)
    pkg += type_pool + key_pool + chunks

    total = 12 + len(value_pool) + len(pkg)
    table = u16(0x0002) + u16(12) + u32(total) + u32(1)
    return table + value_pool + pkg


def make_icons():
    im = Image.open(SRC).convert("RGBA")
    w, h = im.size
    side = min(w, h)
    left = (w - side) // 2
    top = (h - side) // 2
    sq = im.crop((left, top, left + side, top + side))
    os.makedirs(RES_DIR, exist_ok=True)
    for _, px, rel in DENSITIES:
        out = os.path.join(RES_DIR, rel)
        os.makedirs(os.path.dirname(out), exist_ok=True)
        sq.resize((px, px), Image.LANCZOS).save(out, "WEBP", quality=92, method=6)
        print("icon", rel, px)


def copy_badge_assets():
    b_src = os.path.join(ROOT, "assets", "badges")
    if not os.path.isdir(b_src):
        return
    b_dst = os.path.join(RES_DIR, "assets", "badges")
    os.makedirs(b_dst, exist_ok=True)
    for fn in sorted(os.listdir(b_src)):
        if fn.endswith((".webp", ".png")):
            src_fp = os.path.join(b_src, fn)
            dst_fp = os.path.join(b_dst, fn)
            with open(src_fp, "rb") as fi, open(dst_fp, "wb") as fo:
                data = fi.read()
                fo.write(data)
            print("badge", f"assets/badges/{fn}", len(data))


def main():
    make_icons()
    copy_badge_assets()
    table = build_table()
    with open(ARSC, "wb") as f:
        f.write(table)
    print("wrote", ARSC, len(table))


if __name__ == "__main__":
    main()
