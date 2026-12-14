# -*- coding: utf-8 -*-
"""批量处理 AI 生成封面：去 AI 水印 -> 裁 4:3 -> 压缩 jpg -> 拼检查图"""
import os, glob
import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

RAW = r"D:/学习/大三上/专业综合设计/系统开发/_toolchain/covers_raw"
OUT = r"D:/学习/大三上/专业综合设计/系统开发/_toolchain/covers_out"
os.makedirs(OUT, exist_ok=True)

# 按生成顺序对应的商品 slug
ORDER = ["fan", "rack", "basketball", "yogamat", "speaker", "keyboard", "monitor",
         "powerstrip", "hanger", "linalg", "physics", "ipad"]
LABEL = {"fan": "迷你风扇", "rack": "桌面收纳架", "basketball": "篮球", "yogamat": "瑜伽垫",
         "speaker": "蓝牙音箱", "keyboard": "机械键盘", "monitor": "显示器",
         "powerstrip": "插排", "hanger": "折叠衣架", "linalg": "线性代数",
         "physics": "大学物理", "ipad": "iPad 第 9 代"}

WATERMARK = (892, 688, 1024, 768)   # x0,y0,x1,y1


def unwm(bgr):
    h, w = bgr.shape[:2]
    x0, y0, x1, y1 = WATERMARK
    bh = y1 - y0
    src = bgr[y0 - bh:y0, x0:x1].copy()
    src = cv2.flip(src, 0)
    mask = np.full(src.shape[:2], 255, np.uint8)
    center = ((x0 + x1) // 2, (y0 + y1) // 2)
    out = cv2.seamlessClone(src, bgr, mask, center, cv2.NORMAL_CLONE)
    # 轻微降噪，掩盖翻转纹理
    out = cv2.GaussianBlur(out, (3, 3), 0.6)
    return out


files = sorted(glob.glob(os.path.join(RAW, "*.png")), key=os.path.getmtime)
print(f"共 {len(files)} 张原始图")

processed = []
for i, f in enumerate(files):
    slug = ORDER[i] if i < len(ORDER) else f"extra{i}"
    bgr = cv2.imdecode(np.fromfile(f, dtype=np.uint8), cv2.IMREAD_COLOR)
    bgr = unwm(bgr)
    h, w = bgr.shape[:2]
    nw = int(h * 4 / 3)
    if nw <= w:
        x = (w - nw) // 2
        bgr = bgr[:, x:x + nw]
    dst = os.path.join(OUT, slug + ".jpg")
    ok, buf = cv2.imencode(".jpg", bgr, [cv2.IMWRITE_JPEG_QUALITY, 88])
    buf.tofile(dst)
    processed.append((slug, dst))
    print(f"  {slug:<12} {bgr.shape[1]}x{bgr.shape[0]}  <- {os.path.basename(f)}")

# 拼 4 列检查图
COLS, TW, TH, PAD, CAP = 4, 300, 225, 14, 30
rows = (len(processed) + COLS - 1) // COLS
W = COLS * (TW + PAD) + PAD
H = rows * (TH + CAP + PAD) + PAD
sheet = Image.new("RGB", (W, H), (245, 243, 238))
draw = ImageDraw.Draw(sheet)
try:
    font = ImageFont.truetype("C:/Windows/Fonts/msyh.ttc", 15)
except Exception:
    font = ImageFont.load_default()

for idx, (slug, path) in enumerate(processed):
    r, c = divmod(idx, COLS)
    x = PAD + c * (TW + PAD)
    y = PAD + r * (TH + CAP + PAD)
    im = Image.open(path).convert("RGB").resize((TW, TH), Image.LANCZOS)
    sheet.paste(im, (x, y))
    draw.text((x + 2, y + TH + 6), f"{slug}  {LABEL.get(slug,'')}", font=font, fill=(40, 50, 48))

out_sheet = r"D:/学习/大三上/专业综合设计/系统开发/_toolchain/check_sheet.jpg"
sheet.save(out_sheet, quality=90)
print("检查图 ->", out_sheet)
