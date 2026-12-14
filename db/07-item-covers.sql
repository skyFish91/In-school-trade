-- 07-item-covers.sql  ·  商品封面与用户头像换为实拍图
-- 由 _toolchain/build_library.py 生成，可重复执行
USE campus_transactions;

START TRANSACTION;

DELETE FROM t_item_image WHERE item_id IN (1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28);
INSERT INTO t_item_image (item_id, url, sort_no, cover_flag) VALUES
  (1, '/uploads/item-math.jpg', 0, 1),
  (2, '/uploads/item-book-ds.jpg', 0, 1),
  (3, '/uploads/item-headphone.jpg', 0, 1),
  (4, '/uploads/item-ipad.jpg', 0, 1),
  (5, '/uploads/item-fridge.jpg', 0, 1),
  (6, '/uploads/item-badminton.jpg', 0, 1),
  (7, '/uploads/item-bike.jpg', 0, 1),
  (8, '/uploads/item-storage.jpg', 0, 1),
  (9, '/uploads/item-kaoyan.jpg', 0, 1),
  (10, '/uploads/item-pencil.jpg', 0, 1),
  (11, '/uploads/item-shoes.jpg', 0, 1),
  (12, '/uploads/item-detergent.jpg', 0, 1),
  (13, '/uploads/item-guitar.jpg', 0, 1),
  (14, '/uploads/item-lamp.jpg', 0, 1),
  (15, '/uploads/item-fan.jpg', 0, 1),
  (16, '/uploads/item-induction.jpg', 0, 1),
  (17, '/uploads/item-rack.jpg', 0, 1),
  (18, '/uploads/item-basketball.jpg', 0, 1),
  (19, '/uploads/item-yogamat.jpg', 0, 1),
  (20, '/uploads/item-speaker.jpg', 0, 1),
  (21, '/uploads/item-keyboard.jpg', 0, 1),
  (22, '/uploads/item-monitor.jpg', 0, 1),
  (23, '/uploads/item-bottle.jpg', 0, 1),
  (24, '/uploads/item-powerstrip.jpg', 0, 1),
  (25, '/uploads/item-hanger.jpg', 0, 1),
  (26, '/uploads/item-linalg.jpg', 0, 1),
  (27, '/uploads/item-physics.jpg', 0, 1),
  (28, '/uploads/item-mouse.jpg', 0, 1);

UPDATE t_user SET avatar_url = '/uploads/avatar-admin.jpg' WHERE user_id = 1;
UPDATE t_user SET avatar_url = '/uploads/avatar-chen.jpg' WHERE user_id = 2;
UPDATE t_user SET avatar_url = '/uploads/avatar-li.jpg' WHERE user_id = 3;
UPDATE t_user SET avatar_url = '/uploads/avatar-zhao.jpg' WHERE user_id = 4;
UPDATE t_user SET avatar_url = '/uploads/avatar-wang.jpg' WHERE user_id = 5;

-- 实名认证证件照：只替换仍是占位 SVG 的记录
UPDATE t_realname_auth SET card_image_url = '/uploads/idcard-demo.jpg'
  WHERE card_image_url LIKE '%idcard-demo.svg';

-- 自提点投放现场照：替换所有仍指向旧 SVG 的记录
UPDATE t_delivery_record SET photo_url = '/uploads/delivery-demo.jpg'
  WHERE photo_url LIKE '/uploads/%.svg';

COMMIT;
