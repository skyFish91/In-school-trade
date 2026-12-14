package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 物品分类（t_category）
 */
@Data
@TableName("t_category")
public class Category {

    /** 分类主键 */
    @TableId(value = "category_id", type = IdType.AUTO)
    private Long categoryId;

    /** 父分类，NULL 为一级 */
    private Long parentId;

    /** 分类名称 */
    private String name;

    /** 排序号，越小越靠前 */
    private Integer sortNo;

    /** 是否启用：0 停用 1 启用 */
    private Integer enabled;

    /** 创建时间 */
    private LocalDateTime createdAt;

}