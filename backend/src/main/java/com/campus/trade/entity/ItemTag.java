package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 物品—标签关联（t_item_tag）
 */
@Data
@TableName("t_item_tag")
public class ItemTag {

    /** 关联主键 */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 物品 */
    private Long itemId;

    /** 标签 */
    private Long tagId;

    /** 创建时间 */
    private LocalDateTime createdAt;

}