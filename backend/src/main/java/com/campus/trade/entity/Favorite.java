package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 收藏（t_favorite）
 */
@Data
@TableName("t_favorite")
public class Favorite {

    /** 收藏主键 */
    @TableId(value = "favorite_id", type = IdType.AUTO)
    private Long favoriteId;

    /** 收藏人 */
    private Long userId;

    /** 被收藏物品 */
    private Long itemId;

    /** 降价提醒：0 关 1 开 */
    private Integer remindFlag;

    /** 创建时间 */
    private LocalDateTime createdAt;

}