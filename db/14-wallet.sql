-- ============================================================================
--  钱包余额与租借线上结算增量迁移（可重复执行）
--  规则：
--    1) 每个用户在 t_user.balance 拥有账户余额，可在「我的钱包」在线充值（课程设计为模拟支付通道，
--       充值即时到账并记流水）。
--    2) 买家提交租借申请时，系统从买家余额一次性在线支付「租金合计 + 押金」：
--       支付成功才生成订单（订单 pay_status = 1 已支付）；余额不足则拦截并提示先充值。
--    3) 订单在待确认/已预定阶段被取消，或当面验货拒收时，已支付的预付款全额原路退回买家余额
--       （订单 pay_status = 2 已退款）。
--    4) 卖家确认收回（租借完成）时线上结算：
--       买家余额 += 押金 - 逾期费；卖家余额 += 租金 - 平台服务费 + 逾期费；
--       平台服务费按租金合计 × 费率计算（押金不计入抽成），记录在订单 commission_amount。
--  变更：t_user 追加 balance
--        新增 t_wallet_record 钱包流水表
--  用法：mysql -uroot -p campus_transactions < 14-wallet.sql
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

-- 用户钱包余额
CALL sp_add_col('t_user', 'balance',
    'DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT ''钱包余额（元），用于租借租金与押金在线结算''');

-- 钱包流水
CREATE TABLE IF NOT EXISTS `t_wallet_record` (
    `record_id`     BIGINT        NOT NULL AUTO_INCREMENT COMMENT '流水主键',
    `user_id`       BIGINT        NOT NULL COMMENT '用户ID',
    `type`          VARCHAR(32)   NOT NULL COMMENT '类型：RECHARGE 充值 / RENT_PAY 租借支付 / RENT_REFUND 预付款退回 / DEPOSIT_REFUND 押金退回 / RENT_INCOME 租金收入 / OVERDUE_INCOME 逾期费收入',
    `amount`        DECIMAL(12,2) NOT NULL COMMENT '变动金额：正数入账，负数出账',
    `balance_after` DECIMAL(12,2) NOT NULL COMMENT '变动后余额',
    `biz_id`        BIGINT        NULL DEFAULT NULL COMMENT '关联业务ID（订单ID等）',
    `remark`        VARCHAR(255)  NULL DEFAULT NULL COMMENT '说明',
    `created_at`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`record_id`),
    KEY `idx_wallet_user` (`user_id`, `record_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='钱包流水';

DROP PROCEDURE IF EXISTS `sp_add_col`;
SELECT '14-wallet applied' AS result;
