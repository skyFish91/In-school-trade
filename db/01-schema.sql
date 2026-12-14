-- ============================================================================
--  校园闲置交易平台 · 数据库建库脚本
--  DBMS   : MySQL 8.0       字符集 : utf8mb4 / utf8mb4_general_ci
--  引擎   : InnoDB          共 28 张表，分 6 个限界上下文
--  说明   : 1) 本脚本幂等，可重复执行（含 DROP TABLE IF EXISTS）
--          2) 外键统一用 ALTER TABLE 追加，便于调整建表顺序
--          3) 生产环境如追求写入性能，可将物理外键改为逻辑外键
--             （仅保留索引，由应用层保证引用完整性）
-- ============================================================================

-- 说明：不再 DROP DATABASE，避免重跑脚本误删数据；各表均先 DROP 再建，脚本可重复执行
CREATE DATABASE IF NOT EXISTS `campus_transactions` DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_general_ci;
USE `campus_transactions`;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;


-- ---------------------------------------------------------------------------
-- 域一 · 用户与准入（USER）
-- ---------------------------------------------------------------------------

DROP TABLE IF EXISTS `t_user`;
CREATE TABLE `t_user` (
  `user_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '用户主键，自增',
  `student_no` VARCHAR(32) NOT NULL COMMENT '学号，实名认证后唯一',
  `nickname` VARCHAR(32) NOT NULL COMMENT '昵称，可重复',
  `phone` VARCHAR(20) NOT NULL COMMENT '手机号',
  `avatar_url` VARCHAR(255) NULL DEFAULT NULL COMMENT '头像 OSS 地址',
  `password_hash` CHAR(60) NOT NULL COMMENT '口令摘要（BCrypt），不存明文',
  `role` TINYINT NOT NULL DEFAULT 1 COMMENT '角色：1 买家 2 卖家 9 管理员',
  `credit_score` INT NOT NULL DEFAULT 100 COMMENT '当前信用分，初值 100',
  `credit_level` TINYINT NOT NULL DEFAULT 3 COMMENT '信用等级：1 优秀 2 良好 3 一般 4 受限',
  `auth_status` TINYINT NOT NULL DEFAULT 0 COMMENT '实名状态：0 未认证 1 审核中 2 已通过 3 已驳回',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '账号状态：0 正常 1 已封禁 2 已注销',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  PRIMARY KEY (`user_id`),
  UNIQUE KEY `uk_student_no` (`student_no`),
  UNIQUE KEY `uk_phone` (`phone`),
  KEY `idx_role_status` (`role`,`status`),
  KEY `idx_credit_score` (`credit_score`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户';

DROP TABLE IF EXISTS `t_realname_auth`;
CREATE TABLE `t_realname_auth` (
  `auth_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '认证申请主键',
  `user_id` BIGINT NOT NULL COMMENT '申请用户',
  `student_no` VARCHAR(32) NOT NULL COMMENT '申请学号',
  `real_name` VARCHAR(32) NOT NULL COMMENT '真实姓名',
  `card_image_url` VARCHAR(255) NOT NULL COMMENT '证件照 OSS 地址',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0 待审核 1 已通过 2 已驳回',
  `reject_reason` VARCHAR(100) NULL DEFAULT NULL COMMENT '驳回原因',
  `auditor_id` BIGINT NULL DEFAULT NULL COMMENT '审核管理员',
  `audited_at` DATETIME NULL DEFAULT NULL COMMENT '审核时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`auth_id`),
  UNIQUE KEY `uk_student_no` (`student_no`),
  KEY `idx_user_status` (`user_id`,`status`),
  KEY `idx_status_created` (`status`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='实名认证申请';

DROP TABLE IF EXISTS `t_ban_record`;
CREATE TABLE `t_ban_record` (
  `ban_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '封禁记录主键',
  `user_id` BIGINT NOT NULL COMMENT '被封禁用户',
  `ban_type` TINYINT NOT NULL COMMENT '类型：1 发布限制 2 交易限制 3 全站封禁',
  `reason` VARCHAR(100) NOT NULL COMMENT '封禁原因',
  `operator_id` BIGINT NOT NULL COMMENT '操作管理员',
  `expire_at` DATETIME NULL DEFAULT NULL COMMENT '解封时间，NULL 表示永久',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0 生效中 1 已解除 2 已过期',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`ban_id`),
  KEY `idx_user_status` (`user_id`,`status`),
  KEY `idx_expire_at` (`expire_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='封禁记录';

DROP TABLE IF EXISTS `t_favorite`;
CREATE TABLE `t_favorite` (
  `favorite_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '收藏主键',
  `user_id` BIGINT NOT NULL COMMENT '收藏人',
  `item_id` BIGINT NOT NULL COMMENT '被收藏物品',
  `remind_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '降价提醒：0 关 1 开',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`favorite_id`),
  UNIQUE KEY `uk_user_item` (`user_id`,`item_id`),
  KEY `idx_user_created` (`user_id`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='收藏';

-- ---------------------------------------------------------------------------
-- 域二 · 商品与需求（CATALOG）
-- ---------------------------------------------------------------------------

DROP TABLE IF EXISTS `t_category`;
CREATE TABLE `t_category` (
  `category_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '分类主键',
  `parent_id` BIGINT NULL DEFAULT NULL COMMENT '父分类，NULL 为一级',
  `name` VARCHAR(32) NOT NULL COMMENT '分类名称',
  `sort_no` INT NOT NULL DEFAULT 0 COMMENT '排序号，越小越靠前',
  `enabled` TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用：0 停用 1 启用',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`category_id`),
  UNIQUE KEY `uk_parent_name` (`parent_id`,`name`),
  KEY `idx_enabled_sort` (`enabled`,`sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='物品分类';

DROP TABLE IF EXISTS `t_item`;
CREATE TABLE `t_item` (
  `item_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '物品主键',
  `seller_id` BIGINT NOT NULL COMMENT '发布卖家',
  `category_id` BIGINT NOT NULL COMMENT '所属分类',
  `title` VARCHAR(64) NOT NULL COMMENT '标题',
  `description` VARCHAR(1000) NULL DEFAULT NULL COMMENT '描述',
  `price` DECIMAL(10,2) NOT NULL COMMENT '售价（换物时表示差价基准）',
  `condition_level` TINYINT NOT NULL COMMENT '成色：1 全新 2 九成新 3 八成新 4 七成新及以下',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0 草稿 1 待审核 2 在售 3 已预定 4 已下架 5 已售出 6 审核不通过',
  `view_count` INT NOT NULL DEFAULT 0 COMMENT '浏览量',
  `published_at` DATETIME NULL DEFAULT NULL COMMENT '上架时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  PRIMARY KEY (`item_id`),
  KEY `idx_seller_status` (`seller_id`,`status`),
  KEY `idx_category_status` (`category_id`,`status`),
  KEY `idx_status_published` (`status`,`published_at`),
  FULLTEXT KEY `ft_title_desc` (`title`,`description`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='闲置物品';

DROP TABLE IF EXISTS `t_demand`;
CREATE TABLE `t_demand` (
  `demand_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '求购主键',
  `buyer_id` BIGINT NOT NULL COMMENT '求购买家',
  `category_id` BIGINT NOT NULL COMMENT '期望分类',
  `title` VARCHAR(64) NOT NULL COMMENT '需求标题',
  `description` VARCHAR(1000) NULL DEFAULT NULL COMMENT '需求说明',
  `budget_min` DECIMAL(10,2) NULL DEFAULT NULL COMMENT '预算下限',
  `budget_max` DECIMAL(10,2) NULL DEFAULT NULL COMMENT '预算上限',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0 已发布 1 已满足 2 已关闭',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  PRIMARY KEY (`demand_id`),
  KEY `idx_buyer_status` (`buyer_id`,`status`),
  KEY `idx_category_status` (`category_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='求购需求';

DROP TABLE IF EXISTS `t_item_image`;
CREATE TABLE `t_item_image` (
  `image_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '图片主键',
  `item_id` BIGINT NOT NULL COMMENT '所属物品',
  `url` VARCHAR(255) NOT NULL COMMENT 'OSS 图片地址',
  `sort_no` INT NOT NULL DEFAULT 0 COMMENT '展示顺序',
  `cover_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '是否封面：0 否 1 是',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`image_id`),
  KEY `idx_item_sort` (`item_id`,`sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='物品图片';

DROP TABLE IF EXISTS `t_tag`;
CREATE TABLE `t_tag` (
  `tag_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '标签主键',
  `name` VARCHAR(32) NOT NULL COMMENT '标签名',
  `ref_count` INT NOT NULL DEFAULT 0 COMMENT '被引用次数，用于热词排序',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`tag_id`),
  KEY `idx_ref_count` (`ref_count`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='标签字典';

DROP TABLE IF EXISTS `t_item_tag`;
CREATE TABLE `t_item_tag` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '关联主键',
  `item_id` BIGINT NOT NULL COMMENT '物品',
  `tag_id` BIGINT NOT NULL COMMENT '标签',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_item_tag` (`item_id`,`tag_id`),
  KEY `idx_tag` (`tag_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='物品—标签关联';

-- ---------------------------------------------------------------------------
-- 域三 · 交易与议价（TRADE）
-- ---------------------------------------------------------------------------

DROP TABLE IF EXISTS `t_order`;
CREATE TABLE `t_order` (
  `order_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '订单主键',
  `order_no` VARCHAR(32) NOT NULL COMMENT '订单号，业务唯一',
  `item_id` BIGINT NOT NULL COMMENT '交易物品',
  `buyer_id` BIGINT NOT NULL COMMENT '买家',
  `seller_id` BIGINT NOT NULL COMMENT '卖家',
  `session_id` BIGINT NULL DEFAULT NULL COMMENT '来源会话',
  `trade_type` TINYINT NOT NULL COMMENT '交易类型：1 现金购买 2 以物换物 3 换物+差价',
  `amount` DECIMAL(10,2) NOT NULL COMMENT '成交金额（差价），纯换物为 0',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0 待卖家确认 1 已预定 2 已投放 3 已完成 4 已取消 5 异常冻结',
  `point_id` BIGINT NULL DEFAULT NULL COMMENT '约定自提点（下单时选定，S07）',
  `slot_id` BIGINT NULL DEFAULT NULL COMMENT '约定自提时段（S07）',
  `bargain_id` BIGINT NULL DEFAULT NULL COMMENT '议价成交来源（B06）',
  `swap_intent_id` BIGINT NULL DEFAULT NULL COMMENT '换物意向来源（B18）',
  `give_item_id` BIGINT NULL DEFAULT NULL COMMENT '换物单中买家拿出的物品（B18）',
  `pay_status` TINYINT NOT NULL DEFAULT 0 COMMENT '差价结算状态：0 无差价/未结算 1 已结算',
  `confirmed_at` DATETIME NULL DEFAULT NULL COMMENT '卖家确认预定时间',
  `finished_at` DATETIME NULL DEFAULT NULL COMMENT '订单完成时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  PRIMARY KEY (`order_id`),
  UNIQUE KEY `uk_order_no` (`order_no`),
  KEY `idx_buyer_status` (`buyer_id`,`status`),
  KEY `idx_seller_status` (`seller_id`,`status`),
  KEY `idx_status_created` (`status`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='订单';

DROP TABLE IF EXISTS `t_order_log`;
CREATE TABLE `t_order_log` (
  `log_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '记录主键',
  `order_id` BIGINT NOT NULL COMMENT '所属订单',
  `from_status` TINYINT NOT NULL COMMENT '原状态',
  `to_status` TINYINT NOT NULL COMMENT '新状态',
  `operator_id` BIGINT NULL DEFAULT NULL COMMENT '操作人，系统触发为 NULL',
  `remark` VARCHAR(100) NULL DEFAULT NULL COMMENT '备注 / 触发来源',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`log_id`),
  KEY `idx_order_created` (`order_id`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='订单流转记录';

DROP TABLE IF EXISTS `t_chat_session`;
CREATE TABLE `t_chat_session` (
  `session_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '会话主键',
  `item_id` BIGINT NOT NULL COMMENT '关联物品',
  `buyer_id` BIGINT NOT NULL COMMENT '买家',
  `seller_id` BIGINT NOT NULL COMMENT '卖家',
  `last_msg_at` DATETIME NULL DEFAULT NULL COMMENT '最后消息时间，列表排序用',
  `unread_num` INT NOT NULL DEFAULT 0 COMMENT '买家侧未读数（快照）',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`session_id`),
  UNIQUE KEY `uk_item_buyer` (`item_id`,`buyer_id`),
  KEY `idx_buyer_lastmsg` (`buyer_id`,`last_msg_at`),
  KEY `idx_seller_lastmsg` (`seller_id`,`last_msg_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='会话';

DROP TABLE IF EXISTS `t_message`;
CREATE TABLE `t_message` (
  `msg_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '消息主键',
  `session_id` BIGINT NOT NULL COMMENT '所属会话',
  `sender_id` BIGINT NOT NULL COMMENT '发送人',
  `msg_type` TINYINT NOT NULL COMMENT '类型：1 文本 2 图片 3 议价卡 4 订单卡 5 系统提示',
  `content` VARCHAR(500) NOT NULL COMMENT '内容，图片存地址',
  `read_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '已读标记：0 未读 1 已读',
  `sent_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发送时间',
  PRIMARY KEY (`msg_id`),
  KEY `idx_session_sent` (`session_id`,`sent_at`),
  KEY `idx_sender` (`sender_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='消息';

DROP TABLE IF EXISTS `t_bargain`;
CREATE TABLE `t_bargain` (
  `bargain_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '议价主键',
  `session_id` BIGINT NOT NULL COMMENT '所属会话',
  `proposer_id` BIGINT NOT NULL COMMENT '报价发起人',
  `price` DECIMAL(10,2) NOT NULL COMMENT '报价金额',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0 待回应 1 已接受 2 已拒绝 3 已失效',
  `expire_at` DATETIME NULL DEFAULT NULL COMMENT '报价有效期，超时自动失效',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`bargain_id`),
  KEY `idx_session_status` (`session_id`,`status`),
  KEY `idx_proposer` (`proposer_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='议价记录';

DROP TABLE IF EXISTS `t_swap_intent`;
CREATE TABLE `t_swap_intent` (
  `intent_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '换物意向主键',
  `user_id` BIGINT NOT NULL COMMENT '发起人',
  `give_item_id` BIGINT NOT NULL COMMENT '我拿出的物品',
  `want_item_id` BIGINT NOT NULL COMMENT '我想换的物品',
  `price_diff` DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '差价：正数我方补，负数对方补',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0 待回应 1 已接受 2 已拒绝 3 已转订单 4 已失效',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`intent_id`),
  KEY `idx_want_status` (`want_item_id`,`status`),
  KEY `idx_user_status` (`user_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='换物意向';

-- ---------------------------------------------------------------------------
-- 域四 · 交付与自提（DELIVERY）
-- ---------------------------------------------------------------------------

DROP TABLE IF EXISTS `t_pickup_point`;
CREATE TABLE `t_pickup_point` (
  `point_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自提点主键',
  `name` VARCHAR(32) NOT NULL COMMENT '点位名称',
  `building` VARCHAR(32) NOT NULL COMMENT '所在楼栋 / 区域',
  `longitude` DECIMAL(10,6) NOT NULL COMMENT '经度',
  `latitude` DECIMAL(10,6) NOT NULL COMMENT '纬度',
  `open_slots` VARCHAR(64) NOT NULL COMMENT '开放时段摘要，便于列表展示',
  `priority` INT NOT NULL DEFAULT 0 COMMENT '推荐权重，越小越优先',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0 停用 1 启用',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  PRIMARY KEY (`point_id`),
  KEY `idx_status_priority` (`status`,`priority`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='校园自提点';

DROP TABLE IF EXISTS `t_pickup_slot`;
CREATE TABLE `t_pickup_slot` (
  `slot_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '时段主键',
  `point_id` BIGINT NOT NULL COMMENT '所属点位',
  `slot_date` DATE NOT NULL COMMENT '时段日期',
  `start_time` TIME NOT NULL COMMENT '开始时间',
  `end_time` TIME NOT NULL COMMENT '结束时间',
  `capacity` INT NOT NULL COMMENT '容量上限',
  `used_count` INT NOT NULL DEFAULT 0 COMMENT '已占用数',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`slot_id`),
  UNIQUE KEY `uk_point_date_start` (`point_id`,`slot_date`,`start_time`),
  KEY `idx_date` (`slot_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='自提时段';

DROP TABLE IF EXISTS `t_delivery_record`;
CREATE TABLE `t_delivery_record` (
  `record_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '凭证主键',
  `order_id` BIGINT NOT NULL COMMENT '一单一凭证',
  `point_id` BIGINT NOT NULL COMMENT '投放点位',
  `photo_url` VARCHAR(255) NOT NULL COMMENT '现场照片 OSS 地址',
  `watermark_time` DATETIME NOT NULL COMMENT '照片水印时间',
  `watermark_lbs` VARCHAR(64) NOT NULL COMMENT '照片水印定位',
  `delivered_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '投放完成时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`record_id`),
  UNIQUE KEY `uk_order_id` (`order_id`),
  KEY `idx_point_delivered` (`point_id`,`delivered_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='投放凭证';

DROP TABLE IF EXISTS `t_pickup_code`;
CREATE TABLE `t_pickup_code` (
  `code_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '取件码主键',
  `order_id` BIGINT NOT NULL COMMENT '一单一个取件码',
  `code` VARCHAR(12) NOT NULL COMMENT '6-8 位取件码，全局唯一',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0 未使用 1 已核销 2 已过期 3 已作废',
  `issued_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '下发时间',
  `expire_at` DATETIME NOT NULL COMMENT '过期时间，默认 72 小时',
  `used_at` DATETIME NULL DEFAULT NULL COMMENT '核销时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`code_id`),
  UNIQUE KEY `uk_order_id` (`order_id`),
  UNIQUE KEY `uk_code` (`code`),
  KEY `idx_status_expire` (`status`,`expire_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='取件码';

-- ---------------------------------------------------------------------------
-- 域五 · 信用与评价（CREDIT）
-- ---------------------------------------------------------------------------

DROP TABLE IF EXISTS `t_review`;
CREATE TABLE `t_review` (
  `review_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '评价主键',
  `order_id` BIGINT NOT NULL COMMENT '被评价订单',
  `from_user_id` BIGINT NOT NULL COMMENT '评价人',
  `to_user_id` BIGINT NOT NULL COMMENT '被评价人',
  `score` TINYINT NOT NULL COMMENT '评分 1-5',
  `content` VARCHAR(300) NULL DEFAULT NULL COMMENT '评价内容',
  `visible` TINYINT NOT NULL DEFAULT 0 COMMENT '是否可见：0 隐藏 1 可见',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`review_id`),
  UNIQUE KEY `uk_order_from` (`order_id`,`from_user_id`),
  KEY `idx_to_user` (`to_user_id`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='评价';

DROP TABLE IF EXISTS `t_credit_record`;
CREATE TABLE `t_credit_record` (
  `record_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '流水主键',
  `user_id` BIGINT NOT NULL COMMENT '用户',
  `source_type` VARCHAR(20) NOT NULL COMMENT '来源类型：REVIEW / ORDER / TICKET / ADMIN',
  `source_id` BIGINT NOT NULL COMMENT '来源业务主键',
  `rule_id` BIGINT NULL DEFAULT NULL COMMENT '适用规则',
  `delta` INT NOT NULL COMMENT '分值变动，可正可负',
  `score_after` INT NOT NULL COMMENT '变动后分值，冗余快照',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`record_id`),
  KEY `idx_user_created` (`user_id`,`created_at`),
  KEY `idx_source` (`source_type`,`source_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='信用分变动流水';

DROP TABLE IF EXISTS `t_credit_rule`;
CREATE TABLE `t_credit_rule` (
  `rule_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '规则主键',
  `scene` VARCHAR(32) NOT NULL COMMENT '场景标识，如 ORDER_FINISH',
  `weight` DECIMAL(5,2) NOT NULL COMMENT '权重系数',
  `max_delta` INT NOT NULL COMMENT '单次最大变动',
  `level_json` VARCHAR(500) NOT NULL COMMENT '等级阈值配置 JSON',
  `enabled` TINYINT NOT NULL DEFAULT 0 COMMENT '是否启用：0 否 1 是',
  `updated_by` BIGINT NULL DEFAULT NULL COMMENT '最后修改管理员',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  PRIMARY KEY (`rule_id`),
  UNIQUE KEY `uk_scene` (`scene`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='信用规则';

-- ---------------------------------------------------------------------------
-- 域六 · 治理与运营（GOVERN）
-- ---------------------------------------------------------------------------

DROP TABLE IF EXISTS `t_ticket`;
CREATE TABLE `t_ticket` (
  `ticket_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '工单主键',
  `ticket_no` VARCHAR(32) NOT NULL COMMENT '工单号',
  `order_id` BIGINT NOT NULL COMMENT '关联订单',
  `applicant_id` BIGINT NOT NULL COMMENT '申请人',
  `ticket_type` TINYINT NOT NULL COMMENT '类型：1 取件异常 2 物品不符 3 交易纠纷 4 其他',
  `title` VARCHAR(64) NOT NULL COMMENT '工单标题',
  `content` VARCHAR(1000) NULL DEFAULT NULL COMMENT '问题描述（Sprint 2 追加）',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0 待受理 1 处理中 2 已解决 3 已驳回 4 已关闭',
  `handler_id` BIGINT NULL DEFAULT NULL COMMENT '受理管理员',
  `closed_at` DATETIME NULL DEFAULT NULL COMMENT '关闭时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  PRIMARY KEY (`ticket_id`),
  UNIQUE KEY `uk_ticket_no` (`ticket_no`),
  KEY `idx_status_created` (`status`,`created_at`),
  KEY `idx_handler_status` (`handler_id`,`status`),
  KEY `idx_order` (`order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='异常 / 纠纷工单';

DROP TABLE IF EXISTS `t_ticket_log`;
CREATE TABLE `t_ticket_log` (
  `log_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '记录主键',
  `ticket_id` BIGINT NOT NULL COMMENT '所属工单',
  `action` VARCHAR(32) NOT NULL COMMENT '动作：CREATE / ASSIGN / REPLY / RESOLVE / CLOSE',
  `operator_id` BIGINT NULL DEFAULT NULL COMMENT '操作人',
  `remark` VARCHAR(100) NULL DEFAULT NULL COMMENT '处理说明',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`log_id`),
  KEY `idx_ticket_created` (`ticket_id`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='工单流转记录';

DROP TABLE IF EXISTS `t_report`;
CREATE TABLE `t_report` (
  `report_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '举报主键',
  `reporter_id` BIGINT NOT NULL COMMENT '举报人',
  `target_type` VARCHAR(16) NOT NULL COMMENT '对象类型：ITEM / USER / MESSAGE',
  `target_id` BIGINT NOT NULL COMMENT '对象主键',
  `reason` VARCHAR(200) NOT NULL COMMENT '举报理由',
  `status` TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0 待处理 1 已受理 2 已驳回',
  `handled_at` DATETIME NULL DEFAULT NULL COMMENT '处理时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`report_id`),
  KEY `idx_target` (`target_type`,`target_id`),
  KEY `idx_status_created` (`status`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='举报 / 申诉';

DROP TABLE IF EXISTS `t_announcement`;
CREATE TABLE `t_announcement` (
  `ann_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '公告主键',
  `title` VARCHAR(64) NOT NULL COMMENT '标题',
  `content` VARCHAR(1000) NOT NULL COMMENT '正文',
  `scope` VARCHAR(32) NOT NULL COMMENT '投放范围：ALL / BUYER / SELLER',
  `top_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '是否置顶：0 否 1 是',
  `publish_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发布时间',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0 草稿 1 已发布 2 已下架',
  `publisher_id` BIGINT NULL DEFAULT NULL COMMENT '发布管理员',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  PRIMARY KEY (`ann_id`),
  KEY `idx_status_publish` (`status`,`publish_at`),
  KEY `idx_top` (`top_flag`,`publish_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='系统公告';

-- ---------------------------------------------------------------------------
-- 域六 附录 · 站内通知（Sprint 2 追加，服务于议价、催取、滞留、工单等触达）
-- ---------------------------------------------------------------------------

DROP TABLE IF EXISTS `t_notification`;
CREATE TABLE `t_notification` (
  `notif_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '通知主键',
  `user_id` BIGINT NOT NULL COMMENT '接收人',
  `type` VARCHAR(24) NOT NULL COMMENT '类型：CHAT/BARGAIN/SWAP/TICKET/PICKUP/ORDER/SYSTEM',
  `title` VARCHAR(64) NOT NULL COMMENT '标题',
  `content` VARCHAR(300) NOT NULL COMMENT '正文',
  `link` VARCHAR(120) NULL DEFAULT NULL COMMENT '前端跳转地址，如 /order/4',
  `read_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '已读标记：0 未读 1 已读',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`notif_id`),
  KEY `idx_user_read` (`user_id`,`read_flag`),
  KEY `idx_user_created` (`user_id`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='站内通知';

-- ---------------------------------------------------------------------------
-- 外键约束（引用完整性）
-- ---------------------------------------------------------------------------

ALTER TABLE `t_realname_auth` ADD CONSTRAINT `fk_realname_auth_user_id`
  FOREIGN KEY (`user_id`) REFERENCES `t_user` (`user_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_realname_auth` ADD CONSTRAINT `fk_realname_auth_auditor_id`
  FOREIGN KEY (`auditor_id`) REFERENCES `t_user` (`user_id`) ON DELETE SET NULL ON UPDATE CASCADE;
ALTER TABLE `t_ban_record` ADD CONSTRAINT `fk_ban_record_user_id`
  FOREIGN KEY (`user_id`) REFERENCES `t_user` (`user_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_ban_record` ADD CONSTRAINT `fk_ban_record_operator_id`
  FOREIGN KEY (`operator_id`) REFERENCES `t_user` (`user_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_favorite` ADD CONSTRAINT `fk_favorite_user_id`
  FOREIGN KEY (`user_id`) REFERENCES `t_user` (`user_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_favorite` ADD CONSTRAINT `fk_favorite_item_id`
  FOREIGN KEY (`item_id`) REFERENCES `t_item` (`item_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_category` ADD CONSTRAINT `fk_category_parent_id`
  FOREIGN KEY (`parent_id`) REFERENCES `t_category` (`category_id`) ON DELETE SET NULL ON UPDATE CASCADE;
ALTER TABLE `t_item` ADD CONSTRAINT `fk_item_seller_id`
  FOREIGN KEY (`seller_id`) REFERENCES `t_user` (`user_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_item` ADD CONSTRAINT `fk_item_category_id`
  FOREIGN KEY (`category_id`) REFERENCES `t_category` (`category_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_demand` ADD CONSTRAINT `fk_demand_buyer_id`
  FOREIGN KEY (`buyer_id`) REFERENCES `t_user` (`user_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_demand` ADD CONSTRAINT `fk_demand_category_id`
  FOREIGN KEY (`category_id`) REFERENCES `t_category` (`category_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_item_image` ADD CONSTRAINT `fk_item_image_item_id`
  FOREIGN KEY (`item_id`) REFERENCES `t_item` (`item_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_item_tag` ADD CONSTRAINT `fk_item_tag_item_id`
  FOREIGN KEY (`item_id`) REFERENCES `t_item` (`item_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_item_tag` ADD CONSTRAINT `fk_item_tag_tag_id`
  FOREIGN KEY (`tag_id`) REFERENCES `t_tag` (`tag_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_order` ADD CONSTRAINT `fk_order_item_id`
  FOREIGN KEY (`item_id`) REFERENCES `t_item` (`item_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_order` ADD CONSTRAINT `fk_order_buyer_id`
  FOREIGN KEY (`buyer_id`) REFERENCES `t_user` (`user_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_order` ADD CONSTRAINT `fk_order_seller_id`
  FOREIGN KEY (`seller_id`) REFERENCES `t_user` (`user_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_order` ADD CONSTRAINT `fk_order_session_id`
  FOREIGN KEY (`session_id`) REFERENCES `t_chat_session` (`session_id`) ON DELETE SET NULL ON UPDATE CASCADE;
ALTER TABLE `t_order_log` ADD CONSTRAINT `fk_order_log_order_id`
  FOREIGN KEY (`order_id`) REFERENCES `t_order` (`order_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_order_log` ADD CONSTRAINT `fk_order_log_operator_id`
  FOREIGN KEY (`operator_id`) REFERENCES `t_user` (`user_id`) ON DELETE SET NULL ON UPDATE CASCADE;
ALTER TABLE `t_chat_session` ADD CONSTRAINT `fk_chat_session_item_id`
  FOREIGN KEY (`item_id`) REFERENCES `t_item` (`item_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_chat_session` ADD CONSTRAINT `fk_chat_session_buyer_id`
  FOREIGN KEY (`buyer_id`) REFERENCES `t_user` (`user_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_chat_session` ADD CONSTRAINT `fk_chat_session_seller_id`
  FOREIGN KEY (`seller_id`) REFERENCES `t_user` (`user_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_message` ADD CONSTRAINT `fk_message_session_id`
  FOREIGN KEY (`session_id`) REFERENCES `t_chat_session` (`session_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_message` ADD CONSTRAINT `fk_message_sender_id`
  FOREIGN KEY (`sender_id`) REFERENCES `t_user` (`user_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_bargain` ADD CONSTRAINT `fk_bargain_session_id`
  FOREIGN KEY (`session_id`) REFERENCES `t_chat_session` (`session_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_bargain` ADD CONSTRAINT `fk_bargain_proposer_id`
  FOREIGN KEY (`proposer_id`) REFERENCES `t_user` (`user_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_swap_intent` ADD CONSTRAINT `fk_swap_intent_user_id`
  FOREIGN KEY (`user_id`) REFERENCES `t_user` (`user_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_swap_intent` ADD CONSTRAINT `fk_swap_intent_give_item_id`
  FOREIGN KEY (`give_item_id`) REFERENCES `t_item` (`item_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_swap_intent` ADD CONSTRAINT `fk_swap_intent_want_item_id`
  FOREIGN KEY (`want_item_id`) REFERENCES `t_item` (`item_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_pickup_slot` ADD CONSTRAINT `fk_pickup_slot_point_id`
  FOREIGN KEY (`point_id`) REFERENCES `t_pickup_point` (`point_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_delivery_record` ADD CONSTRAINT `fk_delivery_record_order_id`
  FOREIGN KEY (`order_id`) REFERENCES `t_order` (`order_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_delivery_record` ADD CONSTRAINT `fk_delivery_record_point_id`
  FOREIGN KEY (`point_id`) REFERENCES `t_pickup_point` (`point_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_pickup_code` ADD CONSTRAINT `fk_pickup_code_order_id`
  FOREIGN KEY (`order_id`) REFERENCES `t_order` (`order_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_review` ADD CONSTRAINT `fk_review_order_id`
  FOREIGN KEY (`order_id`) REFERENCES `t_order` (`order_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_review` ADD CONSTRAINT `fk_review_from_user_id`
  FOREIGN KEY (`from_user_id`) REFERENCES `t_user` (`user_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_review` ADD CONSTRAINT `fk_review_to_user_id`
  FOREIGN KEY (`to_user_id`) REFERENCES `t_user` (`user_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_credit_record` ADD CONSTRAINT `fk_credit_record_user_id`
  FOREIGN KEY (`user_id`) REFERENCES `t_user` (`user_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_credit_record` ADD CONSTRAINT `fk_credit_record_rule_id`
  FOREIGN KEY (`rule_id`) REFERENCES `t_credit_rule` (`rule_id`) ON DELETE SET NULL ON UPDATE CASCADE;
ALTER TABLE `t_credit_rule` ADD CONSTRAINT `fk_credit_rule_updated_by`
  FOREIGN KEY (`updated_by`) REFERENCES `t_user` (`user_id`) ON DELETE SET NULL ON UPDATE CASCADE;
ALTER TABLE `t_ticket` ADD CONSTRAINT `fk_ticket_order_id`
  FOREIGN KEY (`order_id`) REFERENCES `t_order` (`order_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_ticket` ADD CONSTRAINT `fk_ticket_applicant_id`
  FOREIGN KEY (`applicant_id`) REFERENCES `t_user` (`user_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_ticket` ADD CONSTRAINT `fk_ticket_handler_id`
  FOREIGN KEY (`handler_id`) REFERENCES `t_user` (`user_id`) ON DELETE SET NULL ON UPDATE CASCADE;
ALTER TABLE `t_ticket_log` ADD CONSTRAINT `fk_ticket_log_ticket_id`
  FOREIGN KEY (`ticket_id`) REFERENCES `t_ticket` (`ticket_id`) ON DELETE CASCADE ON UPDATE CASCADE;
ALTER TABLE `t_ticket_log` ADD CONSTRAINT `fk_ticket_log_operator_id`
  FOREIGN KEY (`operator_id`) REFERENCES `t_user` (`user_id`) ON DELETE SET NULL ON UPDATE CASCADE;
ALTER TABLE `t_report` ADD CONSTRAINT `fk_report_reporter_id`
  FOREIGN KEY (`reporter_id`) REFERENCES `t_user` (`user_id`) ON DELETE RESTRICT ON UPDATE CASCADE;
ALTER TABLE `t_announcement` ADD CONSTRAINT `fk_announcement_publisher_id`
  FOREIGN KEY (`publisher_id`) REFERENCES `t_user` (`user_id`) ON DELETE SET NULL ON UPDATE CASCADE;

SET FOREIGN_KEY_CHECKS = 1;
