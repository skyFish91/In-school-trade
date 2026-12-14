package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 校园自提点（t_pickup_point）
 */
@Data
@TableName("t_pickup_point")
public class PickupPoint {

    /** 自提点主键 */
    @TableId(value = "point_id", type = IdType.AUTO)
    private Long pointId;

    /** 点位名称 */
    private String name;

    /** 所在楼栋 / 区域 */
    private String building;

    /** 经度 */
    private BigDecimal longitude;

    /** 纬度 */
    private BigDecimal latitude;

    /** 开放时段摘要，便于列表展示 */
    private String openSlots;

    /** 推荐权重，越小越优先 */
    private Integer priority;

    /** 状态：0 停用 1 启用 */
    private Integer status;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 最后修改时间 */
    private LocalDateTime updatedAt;

}