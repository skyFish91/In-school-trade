package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 评价（t_review）
 */
@Data
@TableName("t_review")
public class Review {

    /** 评价主键 */
    @TableId(value = "review_id", type = IdType.AUTO)
    private Long reviewId;

    /** 被评价订单 */
    private Long orderId;

    /** 评价人 */
    private Long fromUserId;

    /** 被评价人 */
    private Long toUserId;

    /** 评分 1-5 */
    private Integer score;

    /** 评价内容 */
    private String content;

    /** 是否可见：0 隐藏 1 可见 */
    private Integer visible;

    /** 创建时间 */
    private LocalDateTime createdAt;

}