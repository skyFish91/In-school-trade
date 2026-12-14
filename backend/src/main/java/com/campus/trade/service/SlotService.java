package com.campus.trade.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.trade.common.BizException;
import com.campus.trade.entity.PickupPoint;
import com.campus.trade.entity.PickupSlot;
import com.campus.trade.mapper.PickupPointMapper;
import com.campus.trade.mapper.PickupSlotMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 自提时段（S07 卖家设置可交付时段 / B09 买家选时段）。
 * 容量用条件更新抢占，避免超卖（与抢单同一套乐观思路）。
 */
@Service
@RequiredArgsConstructor
public class SlotService {

    private final PickupSlotMapper slotMapper;
    private final PickupPointMapper pointMapper;

    /** 某个自提点未来 N 天的可约时段，按日期分组 */
    public Map<String, Object> listByPoint(Long pointId, int days) {
        PickupPoint p = pointMapper.selectById(pointId);
        if (p == null) throw BizException.notFound("自提点不存在");
        LocalDate today = LocalDate.now();
        List<PickupSlot> slots = slotMapper.selectList(Wrappers.<PickupSlot>lambdaQuery()
                .eq(PickupSlot::getPointId, pointId)
                .ge(PickupSlot::getSlotDate, today)
                .le(PickupSlot::getSlotDate, today.plusDays(Math.max(days, 1) - 1))
                .orderByAsc(PickupSlot::getSlotDate)
                .orderByAsc(PickupSlot::getStartTime));

        List<Map<String, Object>> out = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (PickupSlot s : slots) {
            // 今天已结束的场次不再放出，避免约到过去的时间
            if (s.getSlotDate().isEqual(today) && s.getEndTime() != null
                    && s.getEndTime().isBefore(now.toLocalTime())) {
                continue;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("slotId", s.getSlotId());
            m.put("pointId", s.getPointId());
            m.put("date", s.getSlotDate());
            m.put("start", s.getStartTime() == null ? null : s.getStartTime().toString());
            m.put("end", s.getEndTime() == null ? null : s.getEndTime().toString());
            m.put("capacity", s.getCapacity());
            m.put("used", s.getUsedCount());
            m.put("available", Math.max(0, (s.getCapacity() == null ? 0 : s.getCapacity())
                    - (s.getUsedCount() == null ? 0 : s.getUsedCount())));
            out.add(m);
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("pointId", pointId);
        r.put("pointName", p.getName());
        r.put("building", p.getBuilding());
        r.put("slots", out);
        return r;
    }

    /** 原子占用一个时段名额 */
    @Transactional
    public void acquire(Long slotId) {
        if (slotId == null) return;
        int rows = slotMapper.update(null, Wrappers.<PickupSlot>lambdaUpdate()
                .eq(PickupSlot::getSlotId, slotId)
                .apply("used_count < capacity")
                .setSql("used_count = used_count + 1, version = version + 1"));
        if (rows == 0) {
            throw new BizException("该时段已约满，请换一个时段");
        }
    }

    /** 释放名额（取消、改期、清退时调用） */
    @Transactional
    public void release(Long slotId) {
        if (slotId == null) return;
        slotMapper.update(null, Wrappers.<PickupSlot>lambdaUpdate()
                .eq(PickupSlot::getSlotId, slotId)
                .gt(PickupSlot::getUsedCount, 0)
                .setSql("used_count = used_count - 1, version = version + 1"));
    }

    public PickupSlot get(Long slotId) {
        return slotId == null ? null : slotMapper.selectById(slotId);
    }

    // -------------------------------------------------- 管理端（A05 点位维护附带）

    public List<PickupSlot> adminList(Long pointId, LocalDate from, LocalDate to) {
        return slotMapper.selectList(Wrappers.<PickupSlot>lambdaQuery()
                .eq(pointId != null, PickupSlot::getPointId, pointId)
                .ge(from != null, PickupSlot::getSlotDate, from)
                .le(to != null, PickupSlot::getSlotDate, to)
                .orderByAsc(PickupSlot::getSlotDate)
                .orderByAsc(PickupSlot::getStartTime)
                .last("limit 500"));
    }

    /** 新增时段（重复则忽略，唯一键兜底） */
    @Transactional
    public int batchCreate(Long pointId, LocalDate from, LocalDate to, int capacity) {
        PickupPoint p = pointMapper.selectById(pointId);
        if (p == null) throw BizException.notFound("自提点不存在");
        if (from == null || to == null || to.isBefore(from)) {
            throw BizException.param("日期区间不合法");
        }
        if (to.toEpochDay() - from.toEpochDay() > 31) {
            throw BizException.param("一次最多生成 31 天");
        }
        int created = 0;
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            for (String[] t : new String[][]{{"10:00:00", "12:00:00"}, {"14:00:00", "16:00:00"}, {"18:00:00", "20:00:00"}}) {
                Long dup = slotMapper.selectCount(Wrappers.<PickupSlot>lambdaQuery()
                        .eq(PickupSlot::getPointId, pointId)
                        .eq(PickupSlot::getSlotDate, d)
                        .eq(PickupSlot::getStartTime, java.time.LocalTime.parse(t[0])));
                if (dup > 0) continue;
                PickupSlot s = new PickupSlot();
                s.setPointId(pointId);
                s.setSlotDate(d);
                s.setStartTime(java.time.LocalTime.parse(t[0]));
                s.setEndTime(java.time.LocalTime.parse(t[1]));
                s.setCapacity(capacity <= 0 ? 8 : capacity);
                s.setUsedCount(0);
                s.setVersion(0);
                s.setCreatedAt(LocalDateTime.now());
                slotMapper.insert(s);
                created++;
            }
        }
        return created;
    }

    public void delete(Long slotId) {
        PickupSlot s = slotMapper.selectById(slotId);
        if (s == null) throw BizException.notFound("时段不存在");
        if (s.getUsedCount() != null && s.getUsedCount() > 0) {
            throw new BizException("该时段已有预约，不能删除");
        }
        slotMapper.deleteById(slotId);
    }
}
