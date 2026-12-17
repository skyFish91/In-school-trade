-- ============================================================================
--  面对面签收增量迁移（可重复执行）
--  规则：买家当面验货后给出结论
--    1 完好签收  -> 订单完成，取件码消耗，双方加信用
--    2 质量拒收  -> 买家无影响，取件码不消耗（可再次验货），订单退回卖家重新上架
--    3 不想要拒收 -> 同 2 退回卖家，且卖家可对买家评价一次差评（扣买家信用）
--  复用 08-verify.sql 已建的列：
--    t_order.accept_status / accept_remark / accepted_at
--    t_pickup_code.used_by / used_way
--  变更：
--    1) t_order 追加 refuse_reason（拒收原因 text）/ reviewed_by_seller（卖家是否已差评）
--  用法：mysql -uroot -p campus_transactions < 11-face-sign.sql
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

-- accept_status 语义扩展注释：0 未验货 1 完好签收 2 质量拒收(无影响) 3 不想要拒收(可差评)
CALL sp_add_col('t_order', 'refuse_reason',
    'VARCHAR(255) NULL DEFAULT NULL COMMENT ''拒收原因说明（accept_status=2/3 时填写）''');
CALL sp_add_col('t_order', 'reviewed_by_seller',
    'TINYINT NOT NULL DEFAULT 0 COMMENT ''卖家是否已对拒收买家评价：0 否 1 是''');

DROP PROCEDURE IF EXISTS `sp_add_col`;
SELECT '11-face-sign applied' AS result;
