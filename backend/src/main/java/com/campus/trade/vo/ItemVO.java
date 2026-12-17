package com.campus.trade.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class ItemVO {

    private Long itemId;
    private Long sellerId;
    private Long categoryId;
    private String title;
    private String description;
    private java.math.BigDecimal price;
    private Integer conditionLevel;
    private Integer status;
    private Integer viewCount;
    private LocalDateTime publishedAt;
    private LocalDateTime createdAt;
    /** AI 审核：0 未审 1 通过 2 驳回 3 转人工复核 */
    private Integer aiAuditStatus;
    private Integer aiRiskScore;
    private String aiAuditReason;
    private LocalDateTime aiAuditAt;
    /** 是否支持租借：0 否 1 是 */
    private Integer rentEnabled;
    /** 日租金（元/天） */
    private java.math.BigDecimal rentPrice;
    /** 租借押金（元） */
    private java.math.BigDecimal depositAmount;

    // ---- 聚合展示字段 ----
    private String categoryName;
    private String sellerNickname;
    private Integer sellerCredit;
    private String coverUrl;
    private List<String> images;
    private List<String> tags;
    /** 当前登录用户是否已收藏 */
    private Boolean favorited;
    /** 是否本人发布 */
    private Boolean mine;
    /** 该卖家成单数 */
    private Long sellerDealCount;
    /** 当前用户与该物品已谈拢的议价（仅详情接口返回，列表为 null） */
    private Long bargainId;
    private java.math.BigDecimal bargainPrice;
}
