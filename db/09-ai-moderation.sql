-- ============================================================================
--  AI 智能审核增量迁移（可重复执行）
--  变更：
--    1) t_item 追加 ai_audit_status / ai_risk_score / ai_audit_reason / ai_audit_at
--    2) t_realname_auth 追加 ai_result / ai_risk_score / ai_reason / card_hash
--    3) 新建 t_ai_audit（AI 审核流水：物品合规 + 实名审核）
--  用法：mysql -uroot -p campus_transactions < 09-ai-moderation.sql
-- ============================================================================
USE `campus_transactions`;
SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `sp_add_col`;
DELIMITER $$
CREATE PROCEDURE `sp_add_col`(IN p_table VARCHAR(64), IN p_col VARCHAR(64), IN p_ddl VARCHAR(255))
BEGIN
    IF NOT EXISTS(SELECT 1 FROM information_schema.columns
                  WHERE table_schema = DATABASE() AND table_name = p_table AND column_name = p_col) THEN
        SET @s = CONCAT('ALTER TABLE `', p_table, '` ADD COLUMN `', p_col, '` ', p_ddl);
        PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
    END IF;
END$$
DROP PROCEDURE IF EXISTS `sp_add_idx`;
CREATE PROCEDURE `sp_add_idx`(IN p_table VARCHAR(64), IN p_idx VARCHAR(64), IN p_cols VARCHAR(128))
BEGIN
    IF NOT EXISTS(SELECT 1 FROM information_schema.statistics
                  WHERE table_schema = DATABASE() AND table_name = p_table AND index_name = p_idx) THEN
        SET @s = CONCAT('ALTER TABLE `', p_table, '` ADD INDEX `', p_idx, '` (', p_cols, ')');
        PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
    END IF;
END$$
DELIMITER ;

-- 物品 AI 审核：1 通过 2 驳回 3 转人工复核
CALL sp_add_col('t_item', 'ai_audit_status', 'TINYINT NOT NULL DEFAULT 0 COMMENT ''AI审核结果：0 未审 1 通过 2 驳回 3 转人工''');
CALL sp_add_col('t_item', 'ai_risk_score', 'INT NULL DEFAULT NULL COMMENT ''AI风险分 0-100''');
CALL sp_add_col('t_item', 'ai_audit_reason', 'VARCHAR(500) NULL DEFAULT NULL COMMENT ''AI审核说明/驳回原因''');
CALL sp_add_col('t_item', 'ai_audit_at', 'DATETIME NULL DEFAULT NULL COMMENT ''AI审核时间''');

-- 实名 AI 审核：1 通过 2 驳回 3 转人工复核
CALL sp_add_col('t_realname_auth', 'ai_result', 'TINYINT NULL DEFAULT NULL COMMENT ''AI审核结果：1 通过 2 驳回 3 转人工''');
CALL sp_add_col('t_realname_auth', 'ai_risk_score', 'INT NULL DEFAULT NULL COMMENT ''AI风险分 0-100''');
CALL sp_add_col('t_realname_auth', 'ai_reason', 'VARCHAR(500) NULL DEFAULT NULL COMMENT ''AI审核说明''');
CALL sp_add_col('t_realname_auth', 'card_hash', 'VARCHAR(64) NULL DEFAULT NULL COMMENT ''证件照文件 SHA-256（用于同图多账号检测）''');
CALL sp_add_idx('t_realname_auth', 'idx_card_hash', '`card_hash`');

DROP PROCEDURE IF EXISTS `sp_add_col`;
DROP PROCEDURE IF EXISTS `sp_add_idx`;

CREATE TABLE IF NOT EXISTS `t_ai_audit` (
  `audit_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '审核流水主键',
  `biz_type` VARCHAR(16) NOT NULL COMMENT '业务类型：ITEM 物品合规 / REALNAME 实名审核',
  `biz_id` BIGINT NULL DEFAULT NULL COMMENT '业务主键（item_id 或 auth_id）',
  `target_user_id` BIGINT NULL DEFAULT NULL COMMENT '被审核用户（卖家/注册人）',
  `result` TINYINT NOT NULL COMMENT '结论：1 通过 2 驳回 3 转人工复核',
  `risk_score` INT NOT NULL DEFAULT 0 COMMENT '风险分 0-100',
  `risk_level` VARCHAR(8) NOT NULL DEFAULT 'LOW' COMMENT '风险等级 LOW/MID/HIGH',
  `engine` VARCHAR(32) NOT NULL DEFAULT 'local-rule-v1' COMMENT '审核引擎及版本',
  `hit_rules` TEXT NULL COMMENT '命中规则明细（JSON 数组）',
  `summary` VARCHAR(500) NULL DEFAULT NULL COMMENT '结论摘要',
  `snapshot` VARCHAR(500) NULL DEFAULT NULL COMMENT '被审核内容摘要（留存可追溯）',
  `cost_ms` INT NOT NULL DEFAULT 0 COMMENT '审核耗时（毫秒）',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '审核时间',
  PRIMARY KEY (`audit_id`),
  KEY `idx_biz` (`biz_type`,`biz_id`),
  KEY `idx_user` (`target_user_id`),
  KEY `idx_result_created` (`biz_type`,`result`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='AI 智能审核流水';
