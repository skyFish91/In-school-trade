package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 闲置物品（t_item）
 */
@Data
@TableName("t_item")
public class Item {

    /** 物品主键 */
    @TableId(value = "item_id", type = IdType.AUTO)
    private Long itemId;

    /** 发布卖家 */
    private Long sellerId;

    /** 所属分类 */
    private Long categoryId;

    /** 标题 */
    private String title;

    /** 描述 */
    private String description;

    /** 售价（换物时表示差价基准） */
    private BigDecimal price;

    /** 成色：1 全新 2 九成新 3 八成新 4 七成新及以下 */
    private Integer conditionLevel;

    /** 状态：0 草稿 1 待审核 2 在售 3 已预定 4 已下架 5 已售出 6 审核不通过 */
    private Integer status;

    /** 浏览量 */
    private Integer viewCount;

    /** 上架时间 */
    private LocalDateTime publishedAt;

    /** AI 审核结果：0 未审 1 通过 2 驳回 3 转人工复核 */
    private Integer aiAuditStatus;

    /** AI 风险分 0-100 */
    private Integer aiRiskScore;

    /** AI 审核说明 / 驳回原因 */
    private String aiAuditReason;

    /** AI 审核时间 */
    private LocalDateTime aiAuditAt;

    /** 是否支持租借：0 否 1 是 */
    private Integer rentEnabled;

    /** 日租金（元/天） */
    private BigDecimal rentPrice;

    /** 租借押金（元） */
    private BigDecimal depositAmount;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 最后修改时间 */
    private LocalDateTime updatedAt;

}