# -*- coding: utf-8 -*-
"""生成示例物品 SVG 封面（v4）

v3 的问题：水印字只有 86px、白色 13% 透明度，缩到卡片里几乎看不见，
整张图读起来像"图片加载失败"。

v4 改成"图录版式"：特大宋体幽灵字作为肌理（300px，贴右下出血），
左下角配金色短横 + 英文小标，形成统一编排感 —— 每张图不再是"缺图"，
而像一套设计好的占位封面。
"""
import os

OUT = r"D:/学习/大三上/专业综合设计/系统开发/backend/uploads"
os.makedirs(OUT, exist_ok=True)

# (文件名, 幽灵字, 英文小标, 深色, 浅色)
ITEMS = [
    ("math.svg",        "高数",   "MATH",         "#2B4744", "#4E7B75"),
    ("book-ds.svg",     "算法",   "ALGORITHM",    "#31514C", "#6E9992"),
    ("headphone.svg",   "耳机",   "AUDIO",        "#1F3835", "#4E7871"),
    ("ipad.svg",        "平板",   "TABLET",       "#33505E", "#6E93A4"),
    ("fridge.svg",      "冰箱",   "FRIDGE",       "#3F4E52", "#7A8A8E"),
    ("badminton.svg",   "球拍",   "RACKET",       "#3C6257", "#78998C"),
    ("bike.svg",        "单车",   "BICYCLE",      "#2F5A54", "#6B948D"),
    ("storage.svg",     "收纳",   "STORAGE",      "#565E58", "#8A928A"),
    ("kaoyan.svg",      "考研",   "EXAM PREP",    "#3A4C57", "#7B8E99"),
    ("pencil.svg",      "彩铅",   "PASTEL",       "#6B5B45", "#9A8B70"),
    ("shoes.svg",       "球鞋",   "SNEAKER",      "#5E4C52", "#877780"),
    ("detergent.svg",   "洗护",   "DETERGENT",    "#3F6B75", "#7FA3AC"),
    ("guitar.svg",      "吉他",   "GUITAR",       "#6A4F3C", "#A08064"),
    ("lamp.svg",        "台灯",   "LAMP",         "#4A5B4E", "#83977F"),
    ("fan.svg",         "风扇",   "FAN",          "#436773", "#88A6AF"),
    ("induction.svg",   "电磁炉", "COOKER",       "#6B5B45", "#9A8B70"),
    ("rack.svg",        "置物架", "SHELF",        "#4E5A4A", "#87947E"),
    ("basketball.svg",  "篮球",   "BASKETBALL",   "#6A4A3C", "#A47C63"),
    ("yogamat.svg",     "瑜伽垫", "YOGA MAT",     "#6E5058", "#A0838C"),
    ("speaker.svg",     "音箱",   "SPEAKER",      "#2A4340", "#5A827B"),
    ("keyboard.svg",    "键盘",   "KEYBOARD",     "#1F3835", "#4E7871"),
    ("monitor.svg",     "显示器", "MONITOR",      "#33505E", "#6E93A4"),
    ("bottle.svg",      "保温杯", "BOTTLE",       "#6E5C38", "#A39065"),
    ("powerstrip.svg",  "插排",   "POWER STRIP",  "#545C59", "#8A928E"),
    ("hanger.svg",      "衣架",   "HANGER",       "#5E4E54", "#92838A"),
    ("linalg.svg",      "线代",   "LINEAR ALG.",  "#2B4744", "#4E7B75"),
    ("physics.svg",     "大物",   "PHYSICS",      "#3F5B66", "#88A7B0"),
    ("mouse.svg",       "鼠标",   "MOUSE",        "#33505E", "#6E93A4"),
    ("idcard-demo.svg", "证件",   "ID CARD",      "#7A8C89", "#AEBBB8"),
]

TPL = """<svg xmlns="http://www.w3.org/2000/svg" width="600" height="450" viewBox="0 0 600 450">
  <defs>
    <linearGradient id="bg" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0%" stop-color="{c1}"/>
      <stop offset="100%" stop-color="{c2}"/>
    </linearGradient>
    <radialGradient id="bloom" cx="0.18" cy="0.12" r="0.95">
      <stop offset="0%" stop-color="#ffffff" stop-opacity="0.17"/>
      <stop offset="55%" stop-color="#ffffff" stop-opacity="0.04"/>
      <stop offset="100%" stop-color="#ffffff" stop-opacity="0"/>
    </radialGradient>
    <linearGradient id="scrim" x1="0" y1="0" x2="0" y2="1">
      <stop offset="46%" stop-color="#04100e" stop-opacity="0"/>
      <stop offset="100%" stop-color="#04100e" stop-opacity="0.34"/>
    </linearGradient>
    <filter id="grain">
      <feTurbulence type="fractalNoise" baseFrequency="0.85" numOctaves="4" stitchTiles="stitch"/>
      <feColorMatrix type="saturate" values="0"/>
      <feComponentTransfer>
        <feFuncA type="linear" slope="0.13"/>
      </feComponentTransfer>
    </filter>
  </defs>

  <rect width="600" height="450" fill="url(#bg)"/>
  <rect width="600" height="450" fill="url(#bloom)"/>

  <g stroke="#ffffff" stroke-opacity="0.11" fill="none">
    <circle cx="596" cy="64" r="128" stroke-width="1.2"/>
    <circle cx="596" cy="64" r="88" stroke-width="1"/>
  </g>
  <circle cx="508" cy="152" r="74" fill="#ffffff" fill-opacity="0.035"/>

  <path d="M-40 450 L240 0" stroke="#ffffff" stroke-opacity="0.05" stroke-width="1"/>
  <path d="M40 450 L320 0" stroke="#ffffff" stroke-opacity="0.04" stroke-width="1"/>

  <rect width="600" height="450" fill="url(#scrim)"/>

  <!-- 居中印章：圆角方框 + 宋体单字，像图录里的藏书印 -->
  <rect x="252" y="146" width="96" height="96" rx="30"
        fill="#ffffff" fill-opacity="0.07"
        stroke="#E4D2AD" stroke-opacity="0.42" stroke-width="1.2"/>
  <text x="300" y="216" text-anchor="middle"
        font-family="Songti SC, SimSun, Source Han Serif SC, Noto Serif SC, serif"
        font-size="{gsize}" font-weight="700"
        fill="#ffffff" fill-opacity="0.88">{glyph}</text>

  <text x="300" y="292" text-anchor="middle"
        font-family="Helvetica Neue, Arial, PingFang SC, Microsoft YaHei, sans-serif"
        font-size="11.5" font-weight="600" letter-spacing="4.2"
        fill="#ffffff" fill-opacity="0.5">{label}</text>

  <rect width="600" height="450" filter="url(#grain)"/>
</svg>
"""


def gsize_of(glyph):
    n = len(glyph)
    if n <= 1:
        return 46
    if n == 2:
        return 36
    if n == 3:
        return 26
    return 22


n = 0
for fn, glyph, label, c1, c2 in ITEMS:
    svg = TPL.format(glyph=glyph, label=label, c1=c1, c2=c2, gsize=gsize_of(glyph))
    with open(os.path.join(OUT, fn), "w", encoding="utf-8") as f:
        f.write(svg)
    n += 1
    print(f"  ok {fn:<18} {glyph:<4} {label}")

print(f"\n共生成 {n} 张封面 -> {OUT}")
