# -*- coding: utf-8 -*-
"""UI 效果图收尾：去 AI 水印 / 去站名水印，输出 1x 与 2x 交付图

做法要点（踩过的坑）：
  · 不能整块 inpaint —— 会把页面卡片的圆角一起抹掉，留下灰糊。
  · 水印是 4% 左右的白，与背景对比只有 2~10 灰度，所以先取局部中值作背景，
    按「明显比背景亮」生成笔画蒙版，只补笔画本身，卡片边缘与价格文字不受影响。
  · 蒙版区域必须收紧到水印所在范围，否则会把旁边的价格数字一起吞进去。
"""
import os
import cv2
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "deliver")
os.makedirs(OUT, exist_ok=True)

SRC = {
    "A": os.path.join(HERE, "High_fidelity_UI_design_mockup_2026-11-16T17-13-14.png"),
    "B": os.path.join(HERE, "High_fidelity_UI_design_mockup_2026-11-16T17-12-35.png"),
}


def load(p):
    return cv2.imdecode(np.fromfile(p, np.uint8), cv2.IMREAD_COLOR)


def erase_light(img, rect, thr=2.4, dilate=2, radius=4):
    """把 rect 内明显亮于局部背景的笔画当成水印抹掉，其余像素保持原样"""
    x0, y0, x1, y1 = rect
    sub = img[y0:y1, x0:x1]
    bg = cv2.medianBlur(sub, 31)
    diff = (sub.astype(np.int16) - bg.astype(np.int16)).mean(2)
    mask = (diff > thr).astype(np.uint8) * 255
    mask = cv2.dilate(mask, np.ones((3, 3), np.uint8), iterations=dilate)
    out = img.copy()
    out[y0:y1, x0:x1] = cv2.inpaint(sub, mask, radius, cv2.INPAINT_TELEA)
    return out


DASHES = [(579, 607), (664, 691), (750, 777), (834, 862), (916, 945)]
NAV_LABELS = ["首页", "闲置集市", "我的订单", "消息", "我的"]
FONT = "C:/Windows/Fonts/msyh.ttc"


def fix_nav(img):
    """方案 B 的导航项被画成了 5 条横线，按原位补写等宽的中文菜单"""
    from PIL import ImageDraw, ImageFont
    pil = Image.fromarray(cv2.cvtColor(img, cv2.COLOR_BGR2RGB))
    d = ImageDraw.Draw(pil)
    bg = pil.getpixel((545, 65))
    for x0, x1 in DASHES:
        d.rectangle([x0 - 2, 63, x1 + 2, 68], fill=bg)
    f = ImageFont.truetype(FONT, 16)
    for (x0, x1), t in zip(DASHES, NAV_LABELS):
        d.text(((x0 + x1) / 2, 66), t, font=f, fill=(39, 50, 44), anchor="mm")
    return cv2.cvtColor(np.array(pil), cv2.COLOR_RGB2BGR)


def save(img, name):
    cv2.imencode(".png", img)[1].tofile(os.path.join(OUT, name))
    h, w = img.shape[:2]
    pil = Image.fromarray(cv2.cvtColor(img, cv2.COLOR_BGR2RGB))
    pil.resize((w * 2, h * 2), Image.LANCZOS).save(
        os.path.join(OUT, name.replace(".png", "@2x.png")), optimize=True)
    print(f"  {name}  {w}x{h} / @2x {w*2}x{h*2}")


# 方案 A（四列网格）：右下 AI 水印 + 页面底部中间站名
a = load(SRC["A"])
a = erase_light(a, (1408, 930, 1536, 1024))
a = erase_light(a, (690, 978, 850, 1018))
save(a, "01-首页效果图-四列网格.png")

# 方案 B（大标题单行、八卡紧凑）：右下 AI 水印，另外补上被画成横线的导航项
b = load(SRC["B"])
b = erase_light(b, (1408, 930, 1536, 1024))
b = fix_nav(b)
save(b, "02-首页效果图-紧凑网格.png")

print("done ->", OUT)
