-- ============================================================================
--  取件验货闭环增量迁移（可重复执行）
--  变更：
--    1) t_delivery_record 追加 seal_no / photos / condition_declare（投放留证）
--    2) t_order 追加 accept_status / accept_remark / accepted_at（取件验收）
--    3) t_pickup_code 追加 used_by / used_way（核销留痕）
--    4) 新建 t_ticket_evidence（验货异常工单证据附件）
--  用法：mysql -uroot -p campus_transactions < 08-verify.sql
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
DELIMITER ;

-- 投放凭证：封条编号 / 多图（JSON 数组）/ 卖家完好承诺
CALL sp_add_col('t_delivery_record', 'seal_no', 'VARCHAR(32) NULL DEFAULT NULL COMMENT ''封条编号''');
CALL sp_add_col('t_delivery_record', 'photos', 'TEXT NULL COMMENT ''投放凭证多图（JSON 数组）''');
CALL sp_add_col('t_delivery_record', 'condition_declare', 'TINYINT NOT NULL DEFAULT 0 COMMENT ''卖家承诺物品与描述一致且无破损：0 否 1 是''');

-- 取件验收：0 未验收 1 验收完好 2 验收异常（冻结）
CALL sp_add_col('t_order', 'accept_status', 'TINYINT NOT NULL DEFAULT 0 COMMENT ''验收结果：0 未验收 1 完好 2 异常''');
CALL sp_add_col('t_order', 'accept_remark', 'VARCHAR(255) NULL DEFAULT NULL COMMENT ''验收说明''');
CALL sp_add_col('t_order', 'accepted_at', 'DATETIME NULL DEFAULT NULL COMMENT ''验收时间''');

-- 取件码核销留痕
CALL sp_add_col('t_pickup_code', 'used_by', 'BIGINT NULL DEFAULT NULL COMMENT ''核销操作人''');
CALL sp_add_col('t_pickup_code', 'used_way', 'TINYINT NULL DEFAULT NULL COMMENT ''核销方式：1 买家自助验货签收（历史兼容，2 管理员核销已停用）''');

DROP PROCEDURE IF EXISTS `sp_add_col`;

CREATE TABLE IF NOT EXISTS `t_ticket_evidence` (
  `evidence_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '证据主键',
  `ticket_id` BIGINT NOT NULL COMMENT '所属工单',
  `url` VARCHAR(255) NOT NULL COMMENT '证据图片地址',
  `uploader_id` BIGINT NULL DEFAULT NULL COMMENT '上传人',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
  PRIMARY KEY (`evidence_id`),
  KEY `idx_ticket` (`ticket_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='工单证据附件';
