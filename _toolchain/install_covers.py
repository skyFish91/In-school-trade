# -*- coding: utf-8 -*-
"""把裁好的商品图与头像落到 backend/uploads，并生成入库 SQL"""
import os, glob, shutil
from PIL import Image

LIB = r"D:/学习/大三上/专业综合设计/系统开发/_toolchain/library"
SRC = r"D:/学习/大三上/专业综合设计/系统开发/图片"
UP = r"D:/学习/大三上/专业综合设计/系统开发/backend/uploads"
SQL = r"D:/学习/大三上/专业综合设计/系统开发/db/07-item-covers.sql"

# 商品 slug -> item_id
ITEM_ID = {
    "math": 1, "book-ds": 2, "headphone": 3, "ipad": 4, "fridge": 5,
    "badminton": 6, "bike": 7, "storage": 8, "kaoyan": 9, "pencil": 10,
    "shoes": 11, "detergent": 12, "guitar": 13, "lamp": 14, "fan": 15,
    "induction": 16, "rack": 17, "basketball": 18, "yogamat": 19, "speaker": 20,
    "keyboard": 21, "monitor": 22, "bottle": 23, "powerstrip": 24, "hanger": 25,
    "linalg": 26, "physics": 27, "mouse": 28,
}
# 头像：源文件 -> (slug, 用户 id)
AVATAR = {
    "admin.jpg": ("admin", 1),
    "chen.jpg": ("chen", 2),
    "1i.jpg": ("li", 3),
    "zhao.jpg": ("zhao", 4),
    "wang..jpg": ("wang", 5),
}

# 个别商品不用主人给的图（原图不合适），走 AI 生成的成品
OVERRIDE = {"hanger": r"D:/学习/大三上/专业综合设计/系统开发/_toolchain/covers_out/hanger.jpg"}

# 1. 商品图
moved = []
for slug in ITEM_ID:
    src = OVERRIDE.get(slug) or os.path.join(LIB, slug + ".jpg")
    if not os.path.exists(src):
        print("!! 缺少商品图", slug)
        continue
    dst = os.path.join(UP, f"item-{slug}.jpg")
    shutil.copyfile(src, dst)
    moved.append((ITEM_ID[slug], f"/uploads/item-{slug}.jpg", slug))

# 2. 头像 400x400
avatars = []
for fn, (slug, uid) in AVATAR.items():
    src = os.path.join(SRC, fn)
    if not os.path.exists(src):
        print("!! 缺少头像", fn)
        continue
    im = Image.open(src).convert("RGB")
    w, h = im.size
    side = min(w, h)
    left = (w - side) // 2
    top = int((h - side) * 0.35)
    im = im.crop((left, top, left + side, top + side)).resize((400, 400), Image.LANCZOS)
    im.save(os.path.join(UP, f"avatar-{slug}.jpg"), quality=88, optimize=True)
    avatars.append((uid, f"/uploads/avatar-{slug}.jpg", slug))

# 3. SQL
ids = ", ".join(str(i) for i, _, _ in sorted(moved))
lines = [
    "-- 07-item-covers.sql  ·  商品封面与用户头像换为实拍图",
    "-- 由 _toolchain/build_library.py 生成，可重复执行",
    "USE campus_transactions;",
    "",
    "START TRANSACTION;",
    "",
    f"DELETE FROM t_item_image WHERE item_id IN ({ids});",
    "INSERT INTO t_item_image (item_id, url, sort_no, cover_flag) VALUES",
]
vals = ",\n".join(f"  ({iid}, '{url}', 0, 1)" for iid, url, _ in sorted(moved))
lines.append(vals + ";")
lines.append("")
for uid, url, _ in sorted(avatars):
    lines.append(f"UPDATE t_user SET avatar_url = '{url}' WHERE user_id = {uid};")
lines += [
    "",
    "-- 实名认证证件照：只替换仍是占位 SVG 的记录",
    "UPDATE t_realname_auth SET card_image_url = '/uploads/idcard-demo.jpg'",
    "  WHERE card_image_url LIKE '%idcard-demo.svg';",
    "",
    "-- 自提点投放现场照：替换所有仍指向旧 SVG 的记录",
    "UPDATE t_delivery_record SET photo_url = '/uploads/delivery-demo.jpg'",
    "  WHERE photo_url LIKE '/uploads/%.svg';",
]
lines += ["", "COMMIT;", ""]
with open(SQL, "w", encoding="utf-8") as f:
    f.write("\n".join(lines))

print(f"商品图 {len(moved)} 张、头像 {len(avatars)} 张 -> {UP}")
print("SQL ->", SQL)
