# -*- coding: utf-8 -*-
"""生成 MyBatis-Plus Mapper 接口"""
import os

ENTS = ["User", "RealnameAuth", "BanRecord", "Favorite", "Category", "Item", "Demand",
        "ItemImage", "Tag", "ItemTag", "Order", "OrderLog", "ChatSession", "Message",
        "Bargain", "SwapIntent", "PickupPoint", "PickupSlot", "DeliveryRecord",
        "PickupCode", "Review", "CreditRecord", "CreditRule", "Ticket", "TicketLog",
        "Report", "Announcement"]

OUT = r"D:/学习/大三上/专业综合设计/系统开发/backend/src/main/java/com/campus/trade/mapper"
os.makedirs(OUT, exist_ok=True)

tpl = """package com.campus.trade.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.trade.entity.{cls};
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface {cls}Mapper extends BaseMapper<{cls}> {{
}}
"""

for c in ENTS:
    open(os.path.join(OUT, c + "Mapper.java"), "w", encoding="utf-8").write(tpl.format(cls=c))

print("mappers:", len(ENTS))
