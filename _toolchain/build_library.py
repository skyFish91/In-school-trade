# -*- coding: utf-8 -*-
"""把主人找到的图按商品 slug 裁成 4:3 并生成预览"""
import os, glob
from PIL import Image, ImageDraw, ImageFont

SRC = r"D:/学习/大三上/专业综合设计/系统开发/图片"
OUT = r"D:/学习/大三上/专业综合设计/系统开发/_toolchain/library"
os.makedirs(OUT, exist_ok=True)

MAP = {
    "高等数学(第七版)上下册": "math",
    "数据结构与算法分析(C语言版)": "book-ds",
    "索尼WH-1000XM4头戴降噪耳机": "headphone",
    "iPad第9代64GWiFi版": "ipad",
    "宿舍小冰箱海尔50L": "fridge",
    "李宁羽毛球拍双拍套装": "badminton",
    "捷安特ATX山地车": "bike",
    "宿舍折叠收纳箱三件套": "storage",
    "考研英语真题解析(2010-2023)": "kaoyan",
    "辉柏嘉48色水溶彩铅": "pencil",
    "耐克运动鞋42码": "shoes",
    "洗衣液2L未开封": "detergent",
    "雅马哈F310民谣吉他": "guitar",
    "护眼台灯": "lamp",
    "迷你风扇": "fan",
    "电磁炉": "induction",
    "桌面收纳架": "rack",
    "篮球": "basketball",
    "瑜伽垫": "yogamat",
    "蓝牙音箱": "speaker",
    "机械键盘": "keyboard",
    "显示器": "monitor",
    "保温杯": "bottle",
    "插排": "powerstrip",
    "折叠衣架": "hanger",
    "线性代数": "linalg",
    "大学物理": "physics",
    "罗技M170无线鼠标": "mouse",
}
# 个别图主体位置偏，单独指定裁切重心（0=顶, 0.5=居中, 1=底）
ANCHOR = {"罗技M170无线鼠标": 0.6, "机械键盘": 0.72, "折叠衣架": 0.28,
          "保温杯": 0.5, "李宁羽毛球拍双拍套装": 0.78, "雅马哈F310民谣吉他": 0.55}

TW, TH = 1000, 750


def crop43(im, anchor=0.5):
    w, h = im.size
    if w * 3 / 4 <= h:
        ch = int(w * 3 / 4)
        top = int((h - ch) * anchor)
        return im.crop((0, top, w, top + ch))
    cw = int(h * 4 / 3)
    left = (w - cw) // 2
    return im.crop((left, 0, left + cw, h))


preview = []
for f in sorted(glob.glob(os.path.join(SRC, "*.jpg"))):
    key = os.path.splitext(os.path.basename(f))[0]
    if key not in MAP:
        continue
    slug = MAP[key]
    im = Image.open(f).convert("RGB")
    im = crop43(im, ANCHOR.get(key, 0.5)).resize((TW, TH), Image.LANCZOS)
    im.save(os.path.join(OUT, slug + ".jpg"), quality=86, optimize=True)
    preview.append((slug, key))

preview.sort()
COLS, PW, PH, PAD, CAP = 4, 260, 195, 10, 24
rows = (len(preview) + COLS - 1) // COLS
W = COLS * (PW + PAD) + PAD
H = rows * (PH + CAP + PAD) + PAD
sheet = Image.new("RGB", (W, H), (248, 246, 242))
d = ImageDraw.Draw(sheet)
font = ImageFont.truetype("C:/Windows/Fonts/msyh.ttc", 13)
for i, (slug, key) in enumerate(preview):
    r, c = divmod(i, COLS)
    x = PAD + c * (PW + PAD)
    y = PAD + r * (PH + CAP + PAD)
    im = Image.open(os.path.join(OUT, slug + ".jpg")).resize((PW, PH), Image.LANCZOS)
    sheet.paste(im, (x, y))
    d.text((x + 1, y + PH + 4), f"{slug} · {key[:12]}", font=font, fill=(45, 45, 45))
sheet.save(r"D:/学习/大三上/专业综合设计/系统开发/_toolchain/library_sheet.jpg", quality=88)
print(f"处理 {len(preview)} 张 -> {OUT}")
print("预览 ->", r"D:/学习/大三上/专业综合设计/系统开发/_toolchain/library_sheet.jpg")
