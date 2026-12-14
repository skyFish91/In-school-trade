-- ============================================================================
--  迭代 2 / 迭代 3 演示数据（可重复执行）
--  覆盖：聊天议价、自提时段占用、换物请求、求购、工单、举报、滞留分级
--  前置：先执行 01-schema.sql、02-seed-dict.sql、03-seed-items.sql、04-migrate-v2.sql
-- ============================================================================
USE `campus_transactions`;
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1) 给买家「王同学(5)」补一件在售物品，便于演示「用我的闲置去换物」
-- ---------------------------------------------------------------------------
INSERT INTO `t_item` (`seller_id`, `category_id`, `title`, `description`, `price`, `condition_level`,
                      `status`, `view_count`, `published_at`, `created_at`, `updated_at`)
SELECT 5, 2, '罗技 M170 无线鼠标', '自用半年，功能一切正常，附赠一节新电池。换物优先，也可直接购买。',
       45.00, 2, 2, 36, NOW(), NOW(), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `t_item` WHERE `title` = '罗技 M170 无线鼠标');

SET @mouse_id := (SELECT `item_id` FROM `t_item` WHERE `title` = '罗技 M170 无线鼠标' LIMIT 1);

INSERT INTO `t_item_image` (`item_id`, `url`, `sort_no`, `cover_flag`, `created_at`)
SELECT @mouse_id, '/uploads/item-mouse.jpg', 0, 1, NOW()
WHERE NOT EXISTS (SELECT 1 FROM `t_item_image` WHERE `item_id` = @mouse_id);

-- ---------------------------------------------------------------------------
-- 2) 聊天 + 议价：王同学(5) 咨询 陈同学(2) 的高等数学（item 1）
-- ---------------------------------------------------------------------------
INSERT INTO `t_chat_session` (`item_id`, `buyer_id`, `seller_id`, `last_msg_at`, `unread_num`, `created_at`)
SELECT 1, 5, 2, NOW(), 0, NOW()
WHERE NOT EXISTS (SELECT 1 FROM `t_chat_session` WHERE `item_id` = 1 AND `buyer_id` = 5);

SET @sid := (SELECT `session_id` FROM `t_chat_session` WHERE `item_id` = 1 AND `buyer_id` = 5 LIMIT 1);

INSERT INTO `t_message` (`session_id`, `sender_id`, `msg_type`, `content`, `read_flag`, `sent_at`)
SELECT @sid, 5, 1, '同学你好，这套高数划线多吗？想拿来复习。', 1, DATE_SUB(NOW(), INTERVAL 42 MINUTE)
WHERE NOT EXISTS (SELECT 1 FROM `t_message` WHERE `session_id` = @sid);

INSERT INTO `t_message` (`session_id`, `sender_id`, `msg_type`, `content`, `read_flag`, `sent_at`)
SELECT @sid, 2, 1, '只有前两章有少量铅笔笔记，其余很干净，可以擦掉。', 1, DATE_SUB(NOW(), INTERVAL 38 MINUTE)
WHERE (SELECT COUNT(*) FROM `t_message` WHERE `session_id` = @sid) = 1;

INSERT INTO `t_message` (`session_id`, `sender_id`, `msg_type`, `content`, `read_flag`, `sent_at`)
SELECT @sid, 5, 1, '那 15 元能出吗？我今天下午就能去图书馆取。', 1, DATE_SUB(NOW(), INTERVAL 34 MINUTE)
WHERE (SELECT COUNT(*) FROM `t_message` WHERE `session_id` = @sid) = 2;

-- 议价记录（已接受）
INSERT INTO `t_bargain` (`session_id`, `proposer_id`, `price`, `status`, `expire_at`, `created_at`)
SELECT @sid, 5, 15.00, 1, DATE_ADD(NOW(), INTERVAL 24 HOUR), DATE_SUB(NOW(), INTERVAL 34 MINUTE)
WHERE NOT EXISTS (SELECT 1 FROM `t_bargain` WHERE `session_id` = @sid);

SET @bid := (SELECT `bargain_id` FROM `t_bargain` WHERE `session_id` = @sid ORDER BY `bargain_id` DESC LIMIT 1);

INSERT INTO `t_message` (`session_id`, `sender_id`, `msg_type`, `content`, `read_flag`, `sent_at`)
SELECT @sid, 5, 3, CONCAT('{"bargainId":', @bid, ',"price":15.00,"status":0,"proposerId":5}'),
       1, DATE_SUB(NOW(), INTERVAL 34 MINUTE)
WHERE (SELECT COUNT(*) FROM `t_message` WHERE `session_id` = @sid) = 3;

INSERT INTO `t_message` (`session_id`, `sender_id`, `msg_type`, `content`, `read_flag`, `sent_at`)
SELECT @sid, 2, 1, '可以，15 就 15，你按这个价下单吧。', 1, DATE_SUB(NOW(), INTERVAL 30 MINUTE)
WHERE (SELECT COUNT(*) FROM `t_message` WHERE `session_id` = @sid) = 4;

INSERT INTO `t_message` (`session_id`, `sender_id`, `msg_type`, `content`, `read_flag`, `sent_at`)
SELECT @sid, 2, 3, CONCAT('{"bargainId":', @bid, ',"price":15.00,"status":1,"proposerId":5}'),
       0, DATE_SUB(NOW(), INTERVAL 29 MINUTE)
WHERE (SELECT COUNT(*) FROM `t_message` WHERE `session_id` = @sid) = 5;

INSERT INTO `t_message` (`session_id`, `sender_id`, `msg_type`, `content`, `read_flag`, `sent_at`)
SELECT @sid, 2, 5, '卖家已接受报价 ¥15.00，买家可凭此价下单', 0, DATE_SUB(NOW(), INTERVAL 29 MINUTE)
WHERE (SELECT COUNT(*) FROM `t_message` WHERE `session_id` = @sid) = 6;

UPDATE `t_chat_session` SET `last_msg_at` = DATE_SUB(NOW(), INTERVAL 29 MINUTE) WHERE `session_id` = @sid;

-- ---------------------------------------------------------------------------
-- 3) 第二个会话：李同学(3) 咨询王同学的鼠标，制造未读
-- ---------------------------------------------------------------------------
INSERT INTO `t_chat_session` (`item_id`, `buyer_id`, `seller_id`, `last_msg_at`, `unread_num`, `created_at`)
SELECT @mouse_id, 3, 5, NOW(), 2, NOW()
WHERE NOT EXISTS (SELECT 1 FROM `t_chat_session` WHERE `item_id` = @mouse_id AND `buyer_id` = 3);

SET @sid2 := (SELECT `session_id` FROM `t_chat_session` WHERE `item_id` = @mouse_id AND `buyer_id` = 3 LIMIT 1);

INSERT INTO `t_message` (`session_id`, `sender_id`, `msg_type`, `content`, `read_flag`, `sent_at`)
SELECT @sid2, 3, 1, '鼠标还在吗？想用我的彩铅跟你换。', 0, DATE_SUB(NOW(), INTERVAL 12 MINUTE)
WHERE NOT EXISTS (SELECT 1 FROM `t_message` WHERE `session_id` = @sid2);

INSERT INTO `t_message` (`session_id`, `sender_id`, `msg_type`, `content`, `read_flag`, `sent_at`)
SELECT @sid2, 3, 1, '差价我可以补一点，你看着给个方案？', 0, DATE_SUB(NOW(), INTERVAL 9 MINUTE)
WHERE (SELECT COUNT(*) FROM `t_message` WHERE `session_id` = @sid2) = 1;

-- ---------------------------------------------------------------------------
-- 4) 换物意向：两条待回应（一条来自买家 5，一条来自卖家 3）
-- ---------------------------------------------------------------------------
INSERT INTO `t_swap_intent` (`user_id`, `give_item_id`, `want_item_id`, `price_diff`, `status`, `created_at`)
SELECT 5, @mouse_id, 8, 10.00, 0, DATE_SUB(NOW(), INTERVAL 20 MINUTE)
WHERE NOT EXISTS (SELECT 1 FROM `t_swap_intent` WHERE `user_id` = 5 AND `want_item_id` = 8);

INSERT INTO `t_swap_intent` (`user_id`, `give_item_id`, `want_item_id`, `price_diff`, `status`, `created_at`)
SELECT 3, 10, @mouse_id, -23.00, 0, DATE_SUB(NOW(), INTERVAL 8 MINUTE)
WHERE NOT EXISTS (SELECT 1 FROM `t_swap_intent` WHERE `user_id` = 3 AND `want_item_id` = @mouse_id);

-- ---------------------------------------------------------------------------
-- 5) 求购需求
-- ---------------------------------------------------------------------------
INSERT INTO `t_demand` (`buyer_id`, `category_id`, `title`, `description`, `budget_min`, `budget_max`,
                        `status`, `created_at`, `updated_at`)
SELECT 5, 1, '求《计算机网络：自顶向下方法》第 8 版',
       '要第 8 版，笔记少一点没关系，最好带课后习题答案册。周末可在图书馆自提。',
       25.00, 45.00, 0, DATE_SUB(NOW(), INTERVAL 3 HOUR), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `t_demand` WHERE `title` LIKE '求《计算机网络%');

INSERT INTO `t_demand` (`buyer_id`, `category_id`, `title`, `description`, `budget_min`, `budget_max`,
                        `status`, `created_at`, `updated_at`)
SELECT 4, 4, '收一个宿舍用小台灯', '晚上断电后还能用，最好是充电款，亮度可调。', 20.00, 50.00, 0,
       DATE_SUB(NOW(), INTERVAL 1 DAY), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `t_demand` WHERE `title` = '收一个宿舍用小台灯');

-- ---------------------------------------------------------------------------
-- 6) 工单与举报（管理员待办）
-- ---------------------------------------------------------------------------
INSERT INTO `t_ticket` (`ticket_no`, `order_id`, `applicant_id`, `ticket_type`, `title`, `content`,
                        `status`, `created_at`, `updated_at`)
SELECT CONCAT('T', DATE_FORMAT(NOW(), '%Y%m%d%H%i%s'), '007'), 4, 5, 1,
       '取件码显示已投放，但货架上没找到物品',
       '按取件码 405318 到图书馆智能柜找过两次都没找到，柜子编号和系统显示不一致，麻烦核实一下。',
       0, DATE_SUB(NOW(), INTERVAL 5 HOUR), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `t_ticket` WHERE `order_id` = 4);

INSERT INTO `t_ticket_log` (`ticket_id`, `action`, `operator_id`, `remark`, `created_at`)
SELECT `ticket_id`, 'CREATE', 5, '提交工单：取件码显示已投放，但货架上没找到物品', DATE_SUB(NOW(), INTERVAL 5 HOUR)
FROM `t_ticket` WHERE `order_id` = 4
  AND NOT EXISTS (SELECT 1 FROM `t_ticket_log` l WHERE l.`ticket_id` = `t_ticket`.`ticket_id`);

INSERT INTO `t_report` (`reporter_id`, `target_type`, `target_id`, `reason`, `status`, `created_at`)
SELECT 5, 'ITEM', 6, '描述写九成新，实际拍子掉漆明显，怀疑图文不符', 0, DATE_SUB(NOW(), INTERVAL 2 HOUR)
WHERE NOT EXISTS (SELECT 1 FROM `t_report` WHERE `target_type` = 'ITEM' AND `target_id` = 6);

-- ---------------------------------------------------------------------------
-- 7) 滞留分级演示：订单 4 拉到 62 小时前投放；再造一单 80 小时（严重）
-- ---------------------------------------------------------------------------
UPDATE `t_delivery_record`
SET `delivered_at` = DATE_SUB(NOW(), INTERVAL 62 HOUR)
WHERE `order_id` = 4;

UPDATE `t_pickup_code`
SET `expire_at` = DATE_ADD(NOW(), INTERVAL 10 HOUR),
    `issued_at` = DATE_SUB(NOW(), INTERVAL 62 HOUR),
    `status` = 0
WHERE `order_id` = 4;

INSERT INTO `t_order` (`order_no`, `item_id`, `buyer_id`, `seller_id`, `trade_type`, `amount`, `status`,
                       `point_id`, `pay_status`, `confirmed_at`, `created_at`, `updated_at`)
SELECT CONCAT('2026110', '900001'), 16, 3, 2, 1, 129.00, 2, 2, 0,
       DATE_SUB(NOW(), INTERVAL 90 HOUR), DATE_SUB(NOW(), INTERVAL 92 HOUR), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `t_order` WHERE `order_no` = '2026110900001');

SET @oid := (SELECT `order_id` FROM `t_order` WHERE `order_no` = '2026110900001' LIMIT 1);

INSERT INTO `t_delivery_record` (`order_id`, `point_id`, `photo_url`, `watermark_time`, `watermark_lbs`,
                                 `delivered_at`, `created_at`)
SELECT @oid, 2, '/uploads/item-storage.jpg', DATE_SUB(NOW(), INTERVAL 80 HOUR), '西区宿舍 5 栋架空层',
       DATE_SUB(NOW(), INTERVAL 80 HOUR), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `t_delivery_record` WHERE `order_id` = @oid);

INSERT INTO `t_pickup_code` (`order_id`, `code`, `status`, `issued_at`, `expire_at`, `created_at`)
SELECT @oid, '771204', 0, DATE_SUB(NOW(), INTERVAL 80 HOUR), DATE_SUB(NOW(), INTERVAL 8 HOUR), NOW()
WHERE NOT EXISTS (SELECT 1 FROM `t_pickup_code` WHERE `order_id` = @oid);

INSERT INTO `t_order_log` (`order_id`, `from_status`, `to_status`, `operator_id`, `remark`, `created_at`)
SELECT @oid, 1, 2, 2, '卖家投放至「西区宿舍 5 栋驿站」，取件码已下发', DATE_SUB(NOW(), INTERVAL 80 HOUR)
WHERE NOT EXISTS (SELECT 1 FROM `t_order_log` WHERE `order_id` = @oid);

-- 被投放的物品从「在售」改为「已预定」，与订单状态保持一致
UPDATE `t_item` SET `status` = 3 WHERE `item_id` = 16 AND `status` = 2;

-- ---------------------------------------------------------------------------
-- 8) 站内通知（给买家 5 制造几条未读）
-- ---------------------------------------------------------------------------
INSERT INTO `t_notification` (`user_id`, `type`, `title`, `content`, `link`, `read_flag`, `created_at`)
SELECT 5, 'PICKUP', '自提点提醒取件', '你的「高等数学（第七版）上下册」已在图书馆智能柜滞留 62 小时（取件码 405318），请尽快取件。',
       '/order/4', 0, DATE_SUB(NOW(), INTERVAL 1 HOUR)
WHERE NOT EXISTS (SELECT 1 FROM `t_notification` WHERE `user_id` = 5 AND `title` = '自提点提醒取件');

INSERT INTO `t_notification` (`user_id`, `type`, `title`, `content`, `link`, `read_flag`, `created_at`)
SELECT 5, 'SWAP', '收到换物请求', '有人想用「辉柏嘉 48 色水溶彩铅」换你的「罗技 M170 无线鼠标」，差价 ¥23.00（对方补）。',
       '/swap', 0, DATE_SUB(NOW(), INTERVAL 8 MINUTE)
WHERE NOT EXISTS (SELECT 1 FROM `t_notification` WHERE `user_id` = 5 AND `title` = '收到换物请求');

INSERT INTO `t_notification` (`user_id`, `type`, `title`, `content`, `link`, `read_flag`, `created_at`)
SELECT 2, 'TICKET', '对方提交了异常反馈', '订单 20261030xxxx：取件码显示已投放，但货架上没找到物品', '/tickets', 0,
       DATE_SUB(NOW(), INTERVAL 5 HOUR)
WHERE NOT EXISTS (SELECT 1 FROM `t_notification` WHERE `user_id` = 2 AND `type` = 'TICKET');

-- ---------------------------------------------------------------------------
-- 9) 买家 5 的收藏（「我的收藏」页面需要非空数据）
-- ---------------------------------------------------------------------------
INSERT INTO `t_favorite` (`user_id`, `item_id`, `remind_flag`, `created_at`)
SELECT 5, x.item_id, 1, DATE_SUB(NOW(), INTERVAL x.h HOUR)
FROM (
  SELECT 5 AS item_id, 30 AS h
  UNION ALL SELECT 9, 26
  UNION ALL SELECT 18, 20
  UNION ALL SELECT 20, 12
  UNION ALL SELECT 21, 6
) x
WHERE NOT EXISTS (
  SELECT 1 FROM `t_favorite` f WHERE f.user_id = 5 AND f.item_id = x.item_id
);

SELECT '迭代 2/3 演示数据就绪' AS msg,
       (SELECT COUNT(*) FROM `t_message`) AS msgs,
       (SELECT COUNT(*) FROM `t_swap_intent`) AS swaps,
       (SELECT COUNT(*) FROM `t_demand`) AS demands,
       (SELECT COUNT(*) FROM `t_notification`) AS notifs;
