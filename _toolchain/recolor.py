# -*- coding: utf-8 -*-
"""把 .vue 里的旧配色硬编码统一映射到釉青/墨青/冷瓷/湖缥/银贝/金色板。"""
import os
import re

ROOT = r"D:\学习\大三上\专业综合设计\系统开发\frontend\src"

# 长色值优先，避免 #fff 抢先匹配
MAP = [
    # 主色：翠绿 -> 釉青
    ("#0ca678", "#4e7b75"),
    ("#20c997", "#7fa8a2"),
    ("#087f5b", "#3a5f5a"),
    ("#0b7a5c", "#2b4744"),
    ("#e6fcf5", "#ebf2f1"),
    ("#eefaf5", "#f0f6f4"),
    ("#cdf0e6", "#dce5e3"),
    ("#b3e6d7", "#cad7d6"),
    ("#7ad4b8", "#a6bdba"),
    ("#3dbf97", "#83a39e"),
    # 中性底
    ("#f6f8fa", "#f1f5f4"),
    ("#f8fafb", "#f8fbfa"),
    ("#f1f3f5", "#edf1f0"),
    ("#e8ecf1", "#e9e9e2"),
    ("#10241f", "#122724"),
    # 文字
    ("#1f2933", "#1a302d"),
    ("#52606d", "#46615e"),
    ("#9aa5b1", "#8a9c99"),
    # 金：价格与星级
    ("#e8590c", "#8c6b2f"),
    ("#f76707", "#b08d57"),
    ("#f59f00", "#c9a86a"),
    ("#fff4e6", "#f6f0e2"),
    ("#fff9f0", "#fbf7ec"),
    ("#fff9e6", "#faf3df"),
    ("#ffe8a3", "#e6d8b8"),
    ("#8a6100", "#7a5c28"),
    # 紫蓝 -> 青蓝（仅作区分色，压低饱和）
    ("#6741d9", "#5e7a96"),
    ("#f3f0ff", "#ecf1f5"),
    ("#1c7ed6", "#4a7c96"),
    ("#e7f5ff", "#eaf1f4"),
    ("#4c6ef5", "#4a7c96"),
    # 辅助语义
    ("#2f9e44", "#4e8c6e"),
    ("#ebfbee", "#eaf2ec"),
    ("#12b886", "#4e8c7e"),
    ("#c2255c", "#9e5a6a"),
    ("#fff0f6", "#f7ecef"),
    ("#e03131", "#a8453e"),
    # 灰阶（银贝调）
    ("#adb5bd", "#a3b0ad"),
    ("#c8cfd6", "#bfcbc8"),
    ("#ced4da", "#c6d0ce"),
    ("#d4dae1", "#cbd3d1"),
    ("#b8c1cb", "#adb9b6"),
    ("#868e96", "#7a8a88"),
]

PATTERNS = [(re.compile(re.escape(old), re.I), new, old) for old, new in MAP]

total = 0
for dirpath, _, files in os.walk(ROOT):
    for fn in files:
        if not fn.endswith(".vue"):
            continue
        p = os.path.join(dirpath, fn)
        s = open(p, encoding="utf-8").read()
        orig = s
        hits = 0
        for pat, new, old in PATTERNS:
            s, n = pat.subn(new, s)
            hits += n
        if s != orig:
            open(p, "w", encoding="utf-8").write(s)
            rel = os.path.relpath(p, ROOT)
            print(f"{rel:42s} {hits:3d} 处")
            total += hits

print(f"\n合计替换 {total} 处")
