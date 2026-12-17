-- ============================================================================
--  校园闲置交易平台 · 基础字典数据
--  说明：账号与示例物品由后端 DataSeeder 写入（密码需 BCrypt 加密），本脚本只放静态字典
-- ============================================================================
USE `campus_transactions`;
SET NAMES utf8mb4;

-- ---------- 物品分类：一级 ----------
INSERT INTO `t_category` (`category_id`, `parent_id`, `name`, `sort_no`, `enabled`) VALUES
  (1, NULL, '教材书籍', 10, 1),
  (2, NULL, '电子数码', 20, 1),
  (3, NULL, '生活用品', 30, 1),
  (4, NULL, '运动户外', 40, 1),
  (5, NULL, '服饰鞋包', 50, 1),
  (6, NULL, '文具办公', 60, 1)
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`);

-- ---------- 物品分类：二级 ----------
INSERT INTO `t_category` (`category_id`, `parent_id`, `name`, `sort_no`, `enabled`) VALUES
  (11, 1, '公共课教材', 10, 1),
  (12, 1, '专业课教材', 20, 1),
  (13, 1, '考研考证', 30, 1),
  (14, 1, '课外读物', 40, 1),
  (21, 2, '手机平板', 10, 1),
  (22, 2, '电脑配件', 20, 1),
  (23, 2, '耳机音响', 30, 1),
  (24, 2, '智能设备', 40, 1),
  (31, 3, '宿舍电器', 10, 1),
  (32, 3, '收纳整理', 20, 1),
  (33, 3, '清洁日用', 30, 1),
  (41, 4, '球类器材', 10, 1),
  (42, 4, '健身器材', 20, 1),
  (43, 4, '骑行滑板', 30, 1),
  (51, 5, '男装', 10, 1),
  (52, 5, '女装', 20, 1),
  (53, 5, '鞋靴', 30, 1),
  (54, 5, '箱包', 40, 1),
  (61, 6, '文具耗材', 10, 1),
  (62, 6, '绘图工具', 20, 1)
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`);

-- ---------- 校园自提点 ----------
INSERT INTO `t_pickup_point` (`point_id`, `name`, `building`, `longitude`, `latitude`, `open_slots`, `priority`, `status`) VALUES
  (1, '图书馆一楼智能柜', '图书馆', 113.398200, 23.043100, '08:00-22:00', 10, 1),
  (2, '东区食堂门口自提架', '东区食堂', 113.400100, 23.044500, '10:00-20:00', 20, 1),
  (3, '6 号宿舍楼下快递驿站', '6 号宿舍楼', 113.396800, 23.041900, '09:00-21:30', 30, 1),
  (4, '教学楼 A 栋大厅寄存点', '教学楼 A', 113.397500, 23.042700, '07:30-22:30', 40, 1)
ON DUPLICATE KEY UPDATE `name` = VALUES(`name`);

-- ---------- 信用规则 ----------
INSERT INTO `t_credit_rule` (`rule_id`, `scene`, `weight`, `max_delta`, `level_json`, `enabled`) VALUES
  (1, 'ORDER_FINISH', 1.50, 5, '{"excellent":90,"good":75,"normal":60,"limited":0}', 1),
  (2, 'REVIEW_FIVE_STAR', 2.00, 10, '{"excellent":90,"good":75,"normal":60,"limited":0}', 1),
  (3, 'ORDER_CANCEL', 1.00, 5, '{"excellent":90,"good":75,"normal":60,"limited":0}', 1),
  (4, 'PICKUP_TIMEOUT', 1.20, 8, '{"excellent":90,"good":75,"normal":60,"limited":0}', 1)
ON DUPLICATE KEY UPDATE `scene` = VALUES(`scene`);

-- ---------- 公告 ----------
INSERT INTO `t_announcement` (`ann_id`, `title`, `content`, `scope`, `top_flag`, `status`) VALUES
  (1, '平台试运行公告', '校园闲置交易平台正式上线试运行。所有交易请在平台内完成预定，买卖双方自行约定地点当面验货、凭码签收，切勿私下转账。',
   'ALL', 1, 1),
  (2, '当面交易安全提示', '交易地点由买卖双方自行约定，校内任意地点均可碰头。请当面验货后再凭取件码签收。', 'ALL', 0, 1)
ON DUPLICATE KEY UPDATE `title` = VALUES(`title`);
