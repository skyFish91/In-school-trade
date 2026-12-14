# -*- coding: utf-8 -*-
"""补充示例物品：生成 SVG 占位图 + 输出 SQL（status=2 直接上架）"""
import os
from datetime import datetime, timedelta

OUT = r"D:/学习/大三上/专业综合设计/系统开发/backend/uploads"
SQL = r"D:/学习/大三上/专业综合设计/系统开发/db/03-seed-items.sql"
os.makedirs(OUT, exist_ok=True)

# (文件名, 名称, 副标题, 色1, 色2, 分类, 卖家, 价格, 成色, 描述)
ITEMS = [
    ("lamp.svg",      "护眼台灯",   "三档调光",      "#3A5F5A", "#7FA8A2", 31, 2, 45,  2, "大二买的，三档亮度可调，宿舍断电前一直用。灯管无频闪，看书写字不刺眼。"),
    ("fan.svg",       "迷你风扇",   "USB 供电",      "#4A6E7A", "#8FAEB8", 31, 3, 25,  2, "静音小风扇，插充电宝就能用，夏天床头必备。用了两个月，一切正常。"),
    ("induction.svg", "电磁炉",     "2200W",         "#6E5E48", "#96866E", 31, 2, 89,  3, "宿舍小锅配套的电磁炉，火力够煮火锅。毕业带不走，转给需要的同学。"),
    ("rack.svg",      "桌面收纳架", "三层",          "#5E6660", "#8C948C", 32, 4, 28,  2, "桌面增高架，下面能塞键盘，上面放显示器或书。白色，无磕碰。"),
    ("basketball.svg","篮球",       "7 号标准",      "#2F5A54", "#6B948D", 41, 3, 55,  3, "斯伯丁 7 号球，打了一学期，气足，表皮没磨穿。"),
    ("yogamat.svg",   "瑜伽垫",     "10mm 加厚",     "#7A5A62", "#A98B92", 42, 5, 38,  2, "加厚防滑垫，只铺开用过几次，附赠绑带和背包。"),
    ("speaker.svg",   "蓝牙音箱",   "便携防水",      "#35505E", "#7C9AA6", 23, 2, 78,  2, "续航 10 小时左右，洗澡放歌用，防水没问题。音质在这个价位算好。"),
    ("keyboard.svg",  "机械键盘",   "87 键青轴",     "#23403C", "#5E8A83", 22, 3, 168, 2, "87 键青轴，打字手感清脆。键帽未打油，送拔键器和备用轴。"),
    ("monitor.svg",   "显示器",     "24 寸 1080P",   "#43707B", "#7FA3AC", 22, 4, 420, 2, "24 寸 IPS，1080P，HDMI 接口。屏幕无坏点，支架可升降。宿舍桌够放。"),
    ("bottle.svg",    "保温杯",     "500ml",         "#8A7040", "#B5A174", 33, 5, 42,  1, "全新未拆封，别人送的颜色不喜欢。保温 12 小时，500ml。"),
    ("powerstrip.svg","插排",       "6 位 3 米",     "#5B6360", "#8D9590", 33, 2, 19,  2, "六位插排，3 米线，带独立开关。宿舍床头必备，出掉一个多余的。"),
    ("hanger.svg",    "折叠衣架",   "十只装",        "#6B585E", "#97878D", 33, 3, 12,  2, "防滑折叠衣架十只，晒衣服不占地方，收起来能塞进抽屉。"),
    ("linalg.svg",    "线性代数",   "同济第七版",    "#2B4744", "#4E7B75", 11, 4, 15,  2, "同济第七版，内页干净，只有前三章有少量铅笔笔记，可擦。"),
    ("physics.svg",   "大学物理",   "上册",          "#3F5B66", "#88A7B0", 11, 5, 18,  3, "大学物理上册，配套习题册一起送。书角有轻微卷边，不影响阅读。"),
]

TPL = """<svg xmlns="http://www.w3.org/2000/svg" width="600" height="450" viewBox="0 0 600 450">
  <defs>
    <linearGradient id="g" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0%" stop-color="{c1}"/>
      <stop offset="100%" stop-color="{c2}"/>
    </linearGradient>
  </defs>
  <rect width="600" height="450" fill="url(#g)"/>
  <circle cx="520" cy="60" r="150" fill="#ffffff" opacity="0.10"/>
  <circle cx="70" cy="420" r="110" fill="#ffffff" opacity="0.08"/>
  <rect x="36" y="60" width="528" height="330" rx="26" fill="#ffffff" opacity="0.13"/>
  <text x="300" y="232" text-anchor="middle" font-family="Microsoft YaHei, PingFang SC, sans-serif"
        font-size="76" font-weight="700" fill="#ffffff" letter-spacing="2">{title}</text>
  <text x="300" y="292" text-anchor="middle" font-family="Microsoft YaHei, PingFang SC, sans-serif"
        font-size="34" fill="#ffffff" opacity="0.88">{sub}</text>
</svg>
"""

esc = lambda s: s.replace("'", "''")

lines = ["USE campus_transactions;", "SET NAMES utf8mb4;", ""]
base = datetime(2026, 11, 9, 20, 10, 0)

for i, (fn, title, sub, c1, c2, cat, seller, price, cond, desc) in enumerate(ITEMS):
    # SVG 由 gen_img.py 统一生成，这里只出 SQL
    pub = (base + timedelta(minutes=-37 * i)).strftime("%Y-%m-%d %H:%M:%S")
    lines.append(
        f"INSERT INTO t_item (seller_id, category_id, title, description, price, condition_level, status, view_count, published_at)\n"
        f"SELECT {seller}, {cat}, '{esc(title)}', '{esc(desc)}', {price}, {cond}, 2, {18 + i * 7}, '{pub}'\n"
        f"FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM t_item WHERE title = '{esc(title)}');"
    )
    lines.append(
        f"INSERT INTO t_item_image (item_id, url, sort_no, cover_flag)\n"
        f"SELECT i.item_id, '/uploads/{fn}', 0, 1 FROM t_item i\n"
        f"WHERE i.title = '{esc(title)}'\n"
        f"  AND NOT EXISTS (SELECT 1 FROM t_item_image g WHERE g.item_id = i.item_id);"
    )
    lines.append("")

open(SQL, "w", encoding="utf-8").write("\n".join(lines))
print(f"生成 {len(ITEMS)} 件物品，SQL -> {SQL}")
