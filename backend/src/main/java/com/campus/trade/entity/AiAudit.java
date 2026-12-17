package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 智能审核流水（t_ai_audit）：物品合规审核与实名审核各留一条记录，可追溯、可统计。
 */
@Data
@TableName("t_ai_audit")
public class AiAudit {

    @TableId(value = "audit_id", type = IdType.AUTO)
    private Long auditId;

    /** 业务类型：ITEM 物品合规 / REALNAME 实名审核 */
    private String bizType;

    /** 业务主键：item_id 或 auth_id */
    private Long bizId;

    /** 被审核用户（卖家 / 注册人） */
    private Long targetUserId;

    /** 结论：1 通过 2 驳回 3 转人工复核 */
    private Integer result;

    /** 风险分 0-100 */
    private Integer riskScore;

    /** 风险等级 LOW / MID / HIGH */
    private String riskLevel;

    /** 审核引擎及版本 */
    private String engine;

    /** 命中规则明细（JSON 数组） */
    private String hitRules;

    /** 结论摘要 */
    private String summary;

    /** 被审核内容摘要（截断留痕） */
    private String snapshot;

    /** 审核耗时（毫秒） */
    private Integer costMs;

    /** 审核时间 */
    private LocalDateTime createdAt;
}
