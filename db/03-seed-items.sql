USE campus_transactions;
SET NAMES utf8mb4;

INSERT INTO t_item (seller_id, category_id, title, description, price, condition_level, status, view_count, published_at)
SELECT 2, 31, '护眼台灯', '大二买的，三档亮度可调，宿舍断电前一直用。灯管无频闪，看书写字不刺眼。', 45, 2, 2, 18, '2026-11-09 20:10:00'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM t_item WHERE title = '护眼台灯');
INSERT INTO t_item_image (item_id, url, sort_no, cover_flag)
SELECT i.item_id, '/uploads/item-lamp.jpg', 0, 1 FROM t_item i
WHERE i.title = '护眼台灯'
  AND NOT EXISTS (SELECT 1 FROM t_item_image g WHERE g.item_id = i.item_id);

INSERT INTO t_item (seller_id, category_id, title, description, price, condition_level, status, view_count, published_at)
SELECT 3, 31, '迷你风扇', '静音小风扇，插充电宝就能用，夏天床头必备。用了两个月，一切正常。', 25, 2, 2, 25, '2026-11-09 19:33:00'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM t_item WHERE title = '迷你风扇');
INSERT INTO t_item_image (item_id, url, sort_no, cover_flag)
SELECT i.item_id, '/uploads/item-fan.jpg', 0, 1 FROM t_item i
WHERE i.title = '迷你风扇'
  AND NOT EXISTS (SELECT 1 FROM t_item_image g WHERE g.item_id = i.item_id);

INSERT INTO t_item (seller_id, category_id, title, description, price, condition_level, status, view_count, published_at)
SELECT 2, 31, '电磁炉', '宿舍小锅配套的电磁炉，火力够煮火锅。毕业带不走，转给需要的同学。', 89, 3, 2, 32, '2026-11-09 18:56:00'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM t_item WHERE title = '电磁炉');
INSERT INTO t_item_image (item_id, url, sort_no, cover_flag)
SELECT i.item_id, '/uploads/item-induction.jpg', 0, 1 FROM t_item i
WHERE i.title = '电磁炉'
  AND NOT EXISTS (SELECT 1 FROM t_item_image g WHERE g.item_id = i.item_id);

INSERT INTO t_item (seller_id, category_id, title, description, price, condition_level, status, view_count, published_at)
SELECT 4, 32, '桌面收纳架', '桌面增高架，下面能塞键盘，上面放显示器或书。白色，无磕碰。', 28, 2, 2, 39, '2026-11-09 18:19:00'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM t_item WHERE title = '桌面收纳架');
INSERT INTO t_item_image (item_id, url, sort_no, cover_flag)
SELECT i.item_id, '/uploads/item-rack.jpg', 0, 1 FROM t_item i
WHERE i.title = '桌面收纳架'
  AND NOT EXISTS (SELECT 1 FROM t_item_image g WHERE g.item_id = i.item_id);

INSERT INTO t_item (seller_id, category_id, title, description, price, condition_level, status, view_count, published_at)
SELECT 3, 41, '篮球', '斯伯丁 7 号球，打了一学期，气足，表皮没磨穿。', 55, 3, 2, 46, '2026-11-09 17:42:00'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM t_item WHERE title = '篮球');
INSERT INTO t_item_image (item_id, url, sort_no, cover_flag)
SELECT i.item_id, '/uploads/item-basketball.jpg', 0, 1 FROM t_item i
WHERE i.title = '篮球'
  AND NOT EXISTS (SELECT 1 FROM t_item_image g WHERE g.item_id = i.item_id);

INSERT INTO t_item (seller_id, category_id, title, description, price, condition_level, status, view_count, published_at)
SELECT 5, 42, '瑜伽垫', '加厚防滑垫，只铺开用过几次，附赠绑带和背包。', 38, 2, 2, 53, '2026-11-09 17:05:00'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM t_item WHERE title = '瑜伽垫');
INSERT INTO t_item_image (item_id, url, sort_no, cover_flag)
SELECT i.item_id, '/uploads/item-yogamat.jpg', 0, 1 FROM t_item i
WHERE i.title = '瑜伽垫'
  AND NOT EXISTS (SELECT 1 FROM t_item_image g WHERE g.item_id = i.item_id);

INSERT INTO t_item (seller_id, category_id, title, description, price, condition_level, status, view_count, published_at)
SELECT 2, 23, '蓝牙音箱', '续航 10 小时左右，洗澡放歌用，防水没问题。音质在这个价位算好。', 78, 2, 2, 60, '2026-11-09 16:28:00'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM t_item WHERE title = '蓝牙音箱');
INSERT INTO t_item_image (item_id, url, sort_no, cover_flag)
SELECT i.item_id, '/uploads/item-speaker.jpg', 0, 1 FROM t_item i
WHERE i.title = '蓝牙音箱'
  AND NOT EXISTS (SELECT 1 FROM t_item_image g WHERE g.item_id = i.item_id);

INSERT INTO t_item (seller_id, category_id, title, description, price, condition_level, status, view_count, published_at)
SELECT 3, 22, '机械键盘', '87 键青轴，打字手感清脆。键帽未打油，送拔键器和备用轴。', 168, 2, 2, 67, '2026-11-09 15:51:00'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM t_item WHERE title = '机械键盘');
INSERT INTO t_item_image (item_id, url, sort_no, cover_flag)
SELECT i.item_id, '/uploads/item-keyboard.jpg', 0, 1 FROM t_item i
WHERE i.title = '机械键盘'
  AND NOT EXISTS (SELECT 1 FROM t_item_image g WHERE g.item_id = i.item_id);

INSERT INTO t_item (seller_id, category_id, title, description, price, condition_level, status, view_count, published_at)
SELECT 4, 22, '显示器', '24 寸 IPS，1080P，HDMI 接口。屏幕无坏点，支架可升降。宿舍桌够放。', 420, 2, 2, 74, '2026-11-09 15:14:00'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM t_item WHERE title = '显示器');
INSERT INTO t_item_image (item_id, url, sort_no, cover_flag)
SELECT i.item_id, '/uploads/item-monitor.jpg', 0, 1 FROM t_item i
WHERE i.title = '显示器'
  AND NOT EXISTS (SELECT 1 FROM t_item_image g WHERE g.item_id = i.item_id);

INSERT INTO t_item (seller_id, category_id, title, description, price, condition_level, status, view_count, published_at)
SELECT 5, 33, '保温杯', '全新未拆封，别人送的颜色不喜欢。保温 12 小时，500ml。', 42, 1, 2, 81, '2026-11-09 14:37:00'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM t_item WHERE title = '保温杯');
INSERT INTO t_item_image (item_id, url, sort_no, cover_flag)
SELECT i.item_id, '/uploads/item-bottle.jpg', 0, 1 FROM t_item i
WHERE i.title = '保温杯'
  AND NOT EXISTS (SELECT 1 FROM t_item_image g WHERE g.item_id = i.item_id);

INSERT INTO t_item (seller_id, category_id, title, description, price, condition_level, status, view_count, published_at)
SELECT 2, 33, '插排', '六位插排，3 米线，带独立开关。宿舍床头必备，出掉一个多余的。', 19, 2, 2, 88, '2026-11-09 14:00:00'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM t_item WHERE title = '插排');
INSERT INTO t_item_image (item_id, url, sort_no, cover_flag)
SELECT i.item_id, '/uploads/item-powerstrip.jpg', 0, 1 FROM t_item i
WHERE i.title = '插排'
  AND NOT EXISTS (SELECT 1 FROM t_item_image g WHERE g.item_id = i.item_id);

INSERT INTO t_item (seller_id, category_id, title, description, price, condition_level, status, view_count, published_at)
SELECT 3, 33, '折叠衣架', '防滑折叠衣架十只，晒衣服不占地方，收起来能塞进抽屉。', 12, 2, 2, 95, '2026-11-09 13:23:00'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM t_item WHERE title = '折叠衣架');
INSERT INTO t_item_image (item_id, url, sort_no, cover_flag)
SELECT i.item_id, '/uploads/item-hanger.jpg', 0, 1 FROM t_item i
WHERE i.title = '折叠衣架'
  AND NOT EXISTS (SELECT 1 FROM t_item_image g WHERE g.item_id = i.item_id);

INSERT INTO t_item (seller_id, category_id, title, description, price, condition_level, status, view_count, published_at)
SELECT 4, 11, '线性代数', '同济第七版，内页干净，只有前三章有少量铅笔笔记，可擦。', 15, 2, 2, 102, '2026-11-09 12:46:00'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM t_item WHERE title = '线性代数');
INSERT INTO t_item_image (item_id, url, sort_no, cover_flag)
SELECT i.item_id, '/uploads/item-linalg.jpg', 0, 1 FROM t_item i
WHERE i.title = '线性代数'
  AND NOT EXISTS (SELECT 1 FROM t_item_image g WHERE g.item_id = i.item_id);

INSERT INTO t_item (seller_id, category_id, title, description, price, condition_level, status, view_count, published_at)
SELECT 5, 11, '大学物理', '大学物理上册，配套习题册一起送。书角有轻微卷边，不影响阅读。', 18, 3, 2, 109, '2026-11-09 12:09:00'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM t_item WHERE title = '大学物理');
INSERT INTO t_item_image (item_id, url, sort_no, cover_flag)
SELECT i.item_id, '/uploads/item-physics.jpg', 0, 1 FROM t_item i
WHERE i.title = '大学物理'
  AND NOT EXISTS (SELECT 1 FROM t_item_image g WHERE g.item_id = i.item_id);
